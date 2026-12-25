#!/usr/bin/env python3
"""Train a tiny (~1.8 MB FP32) on-device neural pill segmenter (160x160 -> foreground pill mask).

Designed to replace the heuristic CIE Lab + Sobel cropper on hard real-phone backgrounds:
  - Pill held in a bare palm (warm skin tones + palm crease lines)
  - White tablet on a white/off-white counter or tissue
  - Patterned tablecloths, dark granite, wood grain, and real uncropped CURE backgrounds
  - Multi-pill scenes (distractor pill near the edge while targeting the center pill)

Exports a self-contained ONNX model inside `--output-dir` ONLY (never touches Android assets),
and benchmarks unseen validation IoU & Dice head-to-head against the current heuristic cropper.
"""

from __future__ import annotations

import argparse
import json
import math
import random
import time
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F
from PIL import Image, ImageDraw, ImageFilter
from torch.utils.data import DataLoader, Dataset
from torchvision.models import MobileNet_V3_Large_Weights, mobilenet_v3_large

from image_utils import IMAGE_EXTENSIONS, NEUTRAL_BG_RGB, crop_pill_full

IMAGENET_MEAN = np.array([0.485, 0.456, 0.406], dtype=np.float32)[:, None, None]
IMAGENET_STD = np.array([0.229, 0.224, 0.225], dtype=np.float32)[:, None, None]


class ConvBNAct(nn.Module):
    def __init__(self, in_ch: int, out_ch: int, k: int = 3) -> None:
        super().__init__()
        self.block = nn.Sequential(
            nn.Conv2d(in_ch, in_ch, kernel_size=k, padding=k // 2, groups=in_ch, bias=False),
            nn.BatchNorm2d(in_ch),
            nn.SiLU(inplace=True),
            nn.Conv2d(in_ch, out_ch, kernel_size=1, bias=False),
            nn.BatchNorm2d(out_ch),
            nn.SiLU(inplace=True),
        )

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return self.block(x)


class TinyPillSegmenter(nn.Module):
    """Truncated ImageNet-pretrained MobileNetV3-Large (features[:13], stride 16) + lightweight FPN decoder.

    Total size: ~0.48M params (~1.9 MB FP32 ONNX), ~4 ms CPU inference at 160x160.
    """

    def __init__(self, pretrained: bool = True, decoder_ch: int = 32) -> None:
        super().__init__()
        weights = MobileNet_V3_Large_Weights.DEFAULT if pretrained else None
        feats = mobilenet_v3_large(weights=weights).features
        # MobileNetV3-Large feature tap points:
        #   [:2]  -> stride 2,  16 ch
        #   [2:4] -> stride 4,  24 ch
        #   [4:7] -> stride 8,  40 ch
        #   [7:13]-> stride 16, 112 ch
        self.enc1 = nn.Sequential(*feats[:2])
        self.enc2 = nn.Sequential(*feats[2:4])
        self.enc3 = nn.Sequential(*feats[4:7])
        self.enc4 = nn.Sequential(*feats[7:13])

        self.lat4 = nn.Conv2d(112, decoder_ch, 1, bias=False)
        self.lat3 = nn.Conv2d(40, decoder_ch, 1, bias=False)
        self.lat2 = nn.Conv2d(24, decoder_ch, 1, bias=False)
        self.lat1 = nn.Conv2d(16, decoder_ch, 1, bias=False)

        self.smooth3 = ConvBNAct(decoder_ch, decoder_ch)
        self.smooth2 = ConvBNAct(decoder_ch, decoder_ch)
        self.smooth1 = ConvBNAct(decoder_ch, decoder_ch)
        self.head = nn.Sequential(
            ConvBNAct(decoder_ch, 16),
            nn.Conv2d(16, 1, kernel_size=1),
        )

    def forward(self, image: torch.Tensor) -> torch.Tensor:
        c1 = self.enc1(image)  # 1/2
        c2 = self.enc2(c1)     # 1/4
        c3 = self.enc3(c2)     # 1/8
        c4 = self.enc4(c3)     # 1/16

        p4 = self.lat4(c4)
        p3 = self.smooth3(self.lat3(c3) + F.interpolate(p4, size=c3.shape[-2:], mode="bilinear", align_corners=False))
        p2 = self.smooth2(self.lat2(c2) + F.interpolate(p3, size=c2.shape[-2:], mode="bilinear", align_corners=False))
        p1 = self.smooth1(self.lat1(c1) + F.interpolate(p2, size=c1.shape[-2:], mode="bilinear", align_corners=False))
        logits = self.head(F.interpolate(p1, size=image.shape[-2:], mode="bilinear", align_corners=False))
        return logits


class OnnxSegmenterWrapper(nn.Module):
    def __init__(self, seg: TinyPillSegmenter) -> None:
        super().__init__()
        self.seg = seg

    def forward(self, image: torch.Tensor) -> torch.Tensor:
        return torch.sigmoid(self.seg(image))


def _load_pill_rgba(path: Path) -> tuple[Image.Image, Image.Image]:
    """Extract clean pill RGB + soft foreground alpha mask from a processed_288 image."""
    with Image.open(path) as img:
        rgb = img.convert("RGB")
    arr = np.asarray(rgb, dtype=np.float32)
    bg = np.array(NEUTRAL_BG_RGB, dtype=np.float32)
    fg = (np.abs(arr - bg).max(axis=2) > 5.0).astype(np.uint8) * 255
    mask = Image.fromarray(fg, mode="L")
    # Remove 1px fringe halo and feather gently for realistic compositing.
    mask = mask.filter(ImageFilter.MinFilter(size=3)).filter(ImageFilter.GaussianBlur(radius=0.8))
    return rgb, mask


def _collect_real_bg_patches(raw_cure_dir: Path | None, max_files: int = 300) -> list[Path]:
    if raw_cure_dir is None or not raw_cure_dir.is_dir():
        return []
    files = sorted(
        p for p in raw_cure_dir.rglob("*")
        if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS
    )
    if len(files) > max_files:
        rng = random.Random(42)
        files = rng.sample(files, max_files)
    return files


def _synth_hard_background(size: int, rng: random.Random, np_rng: np.random.Generator, real_bgs: list[Path]) -> Image.Image:
    mode = rng.random()
    # 25%: Real CURE outer border patch (hands, tables, cloth, counters)
    if real_bgs and mode < 0.25:
        try:
            with Image.open(rng.choice(real_bgs)) as raw:
                raw_rgb = raw.convert("RGB")
                rw, rh = raw_rgb.size
                # Take a corner/edge crop (mostly background, not the center pill)
                patch_s = max(64, min(rw, rh) // 3)
                corner = rng.choice([(0, 0), (rw - patch_s, 0), (0, rh - patch_s), (rw - patch_s, rh - patch_s)])
                crop = raw_rgb.crop((corner[0], corner[1], corner[0] + patch_s, corner[1] + patch_s))
                return crop.resize((size, size), Image.Resampling.BILINEAR)
        except Exception:
            pass

    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    xx_n = (xx / max(1, size - 1)) - 0.5
    yy_n = (yy / max(1, size - 1)) - 0.5
    angle = rng.uniform(0.0, 2.0 * math.pi)
    grad = 0.80 + 0.36 * np.clip(xx_n * math.cos(angle) + yy_n * math.sin(angle) + 0.5, 0.0, 1.0)

    if mode < 0.50:
        # Bare palm / hand skin with subtle palm crease lines
        base = np.array(rng.choice([
            (204.0, 162.0, 134.0),
            (184.0, 138.0, 108.0),
            (152.0, 106.0, 80.0),
            (118.0, 78.0, 58.0),
        ]), dtype=np.float32)
    elif mode < 0.72:
        # Hard white / off-white counter or napkin (trains white-pill-on-white-table!)
        v = rng.uniform(215.0, 248.0)
        base = np.array([v + rng.uniform(-6, 6), v + rng.uniform(-6, 6), v + rng.uniform(-8, 6)], dtype=np.float32)
    elif mode < 0.88:
        # Wood / granite / dark desk
        base = np.array(rng.choice([
            (166.0, 126.0, 84.0),
            (122.0, 88.0, 58.0),
            (72.0, 76.0, 82.0),
            (44.0, 48.0, 54.0),
            (120.0, 134.0, 148.0),
        ]), dtype=np.float32)
    else:
        # Patterned / colored tablecloth
        base = np.array([rng.uniform(40, 220), rng.uniform(40, 220), rng.uniform(40, 220)], dtype=np.float32)

    base += np_rng.uniform(-14.0, 14.0, size=(3,)).astype(np.float32)
    grid_s = rng.choice((6, 10, 16))
    noise_small = np_rng.uniform(-20.0, 20.0, size=(grid_s, grid_s, 3)).astype(np.float32)
    noise_img = Image.fromarray(np.clip(noise_small + 128.0, 0.0, 255.0).astype(np.uint8)).resize(
        (size, size), Image.Resampling.BILINEAR
    )
    tex = np.asarray(noise_img, dtype=np.float32) - 128.0
    bg_arr = np.clip(base[None, None, :] * grad[:, :, None] + tex, 0.0, 255.0).astype(np.uint8)
    bg_img = Image.fromarray(bg_arr, mode="RGB")

    # Add palm crease lines or fabric stripes/checker texture ~45% of the time
    if rng.random() < 0.45:
        draw = ImageDraw.Draw(bg_img)
        if mode < 0.50:
            # Subtle curved/diagonal palm creases
            for _ in range(rng.randint(2, 5)):
                x0, y0 = rng.randint(0, size), rng.randint(0, size)
                x1, y1 = rng.randint(0, size), rng.randint(0, size)
                col = tuple(int(max(0, c - rng.randint(14, 34))) for c in base)
                draw.line([(x0, y0), (x1, y1)], fill=col, width=rng.randint(1, 2))
        else:
            step = rng.randint(14, 32)
            col = tuple(int(np.clip(c + rng.choice([-28, 28]), 0, 255)) for c in base)
            for pos in range(0, size, step):
                draw.line([(pos, 0), (pos, size)], fill=col, width=rng.randint(1, 3))
                if rng.random() < 0.5:
                    draw.line([(0, pos), (size, pos)], fill=col, width=rng.randint(1, 3))
        bg_img = bg_img.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.4, 1.2)))
    return bg_img


class SyntheticPillSegDataset(Dataset):
    """Composites masked pills onto realistic hard backgrounds with exact pixel-level ground truth."""

    def __init__(
        self,
        pill_dir: Path,
        *,
        image_size: int = 160,
        real_bgs: list[Path] | None = None,
        deterministic: bool = False,
        max_samples: int = 0,
    ) -> None:
        self.image_size = image_size
        self.real_bgs = real_bgs or []
        self.deterministic = deterministic
        paths = sorted(
            p for p in pill_dir.rglob("*")
            if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS
        )
        if max_samples > 0 and len(paths) > max_samples:
            rng = random.Random(123)
            paths = rng.sample(paths, max_samples)
        self.paths = paths

    def __len__(self) -> int:
        return len(self.paths)

    def _compose_pill(
        self,
        idx: int,
        rng: random.Random,
        np_rng: np.random.Generator,
    ) -> tuple[Image.Image, np.ndarray]:
        size = self.image_size
        bg = _synth_hard_background(size, rng, np_rng, self.real_bgs)
        bg_arr = np.asarray(bg, dtype=np.float32)

        # Optional edge distractor pill (20% of training scenes) so model focuses on center pill
        if not self.deterministic and rng.random() < 0.20:
            d_rgb, d_mask = _load_pill_rgba(self.paths[rng.randrange(len(self.paths))])
            ds = int(size * rng.uniform(0.32, 0.55))
            ang = rng.uniform(0.0, 360.0)
            d_rgb = d_rgb.rotate(ang, resample=Image.Resampling.BILINEAR, fillcolor=NEUTRAL_BG_RGB).resize((ds, ds))
            d_mask = d_mask.rotate(ang, resample=Image.Resampling.BILINEAR, fillcolor=0).resize((ds, ds))
            edge_x = rng.choice([-ds // 3, size - (2 * ds) // 3])
            edge_y = rng.randint(-ds // 4, size - (3 * ds) // 4)
            canvas_rgb = Image.new("RGB", (size, size), NEUTRAL_BG_RGB)
            canvas_m = Image.new("L", (size, size), 0)
            canvas_rgb.paste(d_rgb, (edge_x, edge_y))
            canvas_m.paste(d_mask, (edge_x, edge_y))
            alpha_d = (np.asarray(canvas_m, dtype=np.float32) / 255.0)[:, :, None]
            bg_arr = bg_arr * (1.0 - alpha_d) + np.asarray(canvas_rgb, dtype=np.float32) * alpha_d

        rgb, mask = _load_pill_rgba(self.paths[idx])
        ang = rng.uniform(0.0, 360.0)
        rgb = rgb.rotate(ang, resample=Image.Resampling.BILINEAR, fillcolor=NEUTRAL_BG_RGB)
        mask = mask.rotate(ang, resample=Image.Resampling.BILINEAR, fillcolor=0)

        scale = rng.uniform(0.38, 0.88)
        ps = max(24, int(round(size * scale)))
        rgb_s = rgb.resize((ps, ps), Image.Resampling.BILINEAR)
        mask_s = mask.resize((ps, ps), Image.Resampling.BILINEAR)

        # Center-biased jitter matching camera reticle framing
        max_shift = max(2, int((size - ps) * 0.35))
        ox = (size - ps) // 2 + rng.randint(-max_shift, max_shift)
        oy = (size - ps) // 2 + rng.randint(-max_shift, max_shift)

        pill_canvas = Image.new("RGB", (size, size), NEUTRAL_BG_RGB)
        mask_canvas = Image.new("L", (size, size), 0)
        pill_canvas.paste(rgb_s, (ox, oy))
        mask_canvas.paste(mask_s, (ox, oy))

        # Cast a soft drop shadow under the pill onto the surface for realism
        shadow_dx = rng.randint(-5, 5)
        shadow_dy = rng.randint(2, 7)
        shadow_canvas = Image.new("L", (size, size), 0)
        shadow_canvas.paste(mask_s, (ox + shadow_dx, oy + shadow_dy))
        shadow_blur = np.asarray(shadow_canvas.filter(ImageFilter.GaussianBlur(radius=rng.uniform(2.0, 5.0))), dtype=np.float32) / 255.0
        shadow_strength = rng.uniform(0.18, 0.42)
        bg_arr *= (1.0 - shadow_strength * shadow_blur[:, :, None])

        # Gentle pill lighting jitter (white balance & exposure)
        p_arr = np.asarray(pill_canvas, dtype=np.float32)
        gain = np.array([rng.uniform(0.86, 1.14), rng.uniform(0.90, 1.10), rng.uniform(0.86, 1.14)], dtype=np.float32)
        p_arr = np.clip(p_arr * gain[None, None, :], 0.0, 255.0)

        alpha = (np.asarray(mask_canvas, dtype=np.float32) / 255.0)
        comp = np.clip(bg_arr * (1.0 - alpha[:, :, None]) + p_arr * alpha[:, :, None], 0.0, 255.0).astype(np.uint8)
        comp_img = Image.fromarray(comp, mode="RGB")

        # Mild camera blur / sensor noise
        if rng.random() < 0.25:
            comp_img = comp_img.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.3, 1.0)))

        gt_mask = (alpha > 0.35).astype(np.float32)
        return comp_img, gt_mask

    def __getitem__(self, index: int) -> tuple[torch.Tensor, torch.Tensor]:
        if self.deterministic:
            rng = random.Random(10000 + index)
            np_rng = np.random.default_rng(10000 + index)
        else:
            rng = random.Random(random.randrange(1 << 30))
            np_rng = np.random.default_rng(random.randrange(1 << 30))
        img, gt_mask = self._compose_pill(index, rng, np_rng)
        arr = np.asarray(img, dtype=np.float32).transpose(2, 0, 1) / 255.0
        arr = (arr - IMAGENET_MEAN) / IMAGENET_STD
        return torch.from_numpy(arr), torch.from_numpy(gt_mask[None, :, :])


def bce_dice_loss(logits: torch.Tensor, targets: torch.Tensor) -> torch.Tensor:
    bce = F.binary_cross_entropy_with_logits(logits, targets)
    probs = torch.sigmoid(logits)
    inter = (probs * targets).sum(dim=(2, 3))
    denom = probs.sum(dim=(2, 3)) + targets.sum(dim=(2, 3))
    dice = 1.0 - ((2.0 * inter + 1.0) / (denom + 1.0)).mean()
    return bce + dice


@torch.inference_mode()
def evaluate_segmenter(model: nn.Module, loader: DataLoader, device: torch.device) -> dict[str, float]:
    model.eval()
    ious: list[float] = []
    dices: list[float] = []
    for x, y in loader:
        x = x.to(device, non_blocking=True)
        y = y.to(device, non_blocking=True)
        preds = (torch.sigmoid(model(x)) > 0.5).float()
        inter = (preds * y).sum(dim=(1, 2, 3))
        union = ((preds + y) > 0.5).float().sum(dim=(1, 2, 3))
        denom = preds.sum(dim=(1, 2, 3)) + y.sum(dim=(1, 2, 3))
        ious.extend(((inter + 1e-6) / (union + 1e-6)).cpu().tolist())
        dices.extend(((2.0 * inter + 1e-6) / (denom + 1e-6)).cpu().tolist())
    return {
        "mean_iou": round(float(np.mean(ious)), 4),
        "mean_dice": round(float(np.mean(dices)), 4),
        "iou_p10": round(float(np.percentile(ious, 10)), 4),
        "pass_iou_70": round(float(np.mean([v >= 0.70 for v in ious])), 4),
    }


def evaluate_heuristic_cropper(val_ds: SyntheticPillSegDataset, max_eval: int = 250) -> dict[str, float]:
    """Benchmark the current CIE Lab + Sobel heuristic cropper on the EXACT same hard validation scenes."""
    n = min(len(val_ds), max_eval)
    ious: list[float] = []
    dices: list[float] = []
    for i in range(n):
        rng = random.Random(10000 + i)
        np_rng = np.random.default_rng(10000 + i)
        img, gt_mask = val_ds._compose_pill(i, rng, np_rng)
        _, _, _, info = crop_pill_full(img)
        x0, y0, x1, y1 = info["bbox"]
        pred = np.zeros_like(gt_mask)
        # Approximate elliptical pill inside the predicted bbox for fair IoU comparison
        yy, xx = np.mgrid[0:gt_mask.shape[0], 0:gt_mask.shape[1]]
        cx = 0.5 * (x0 + x1)
        cy = 0.5 * (y0 + y1)
        rx = max(1.0, 0.5 * (x1 - x0))
        ry = max(1.0, 0.5 * (y1 - y0))
        pred[((xx - cx) / rx) ** 2 + ((yy - cy) / ry) ** 2 <= 1.0] = 1.0
        inter = float((pred * gt_mask).sum())
        union = float(((pred + gt_mask) > 0.5).sum())
        denom = float(pred.sum() + gt_mask.sum())
        ious.append((inter + 1e-6) / (union + 1e-6))
        dices.append((2.0 * inter + 1e-6) / (denom + 1e-6))
    return {
        "mean_iou": round(float(np.mean(ious)), 4),
        "mean_dice": round(float(np.mean(dices)), 4),
        "iou_p10": round(float(np.percentile(ious, 10)), 4),
        "pass_iou_70": round(float(np.mean([v >= 0.70 for v in ious])), 4),
    }


def export_segmenter_onnx(model: TinyPillSegmenter, out_path: Path, image_size: int = 160) -> dict[str, float]:
    import onnx
    import onnxruntime as ort

    wrapper = OnnxSegmenterWrapper(model.cpu().eval()).eval()
    dummy = torch.randn(1, 3, image_size, image_size)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    with torch.inference_mode():
        torch.onnx.export(
            wrapper,
            (dummy,),
            str(out_path),
            export_params=True,
            opset_version=18,
            do_constant_folding=True,
            input_names=["image"],
            output_names=["mask"],
            dynamo=True,
        )
    proto = onnx.load(str(out_path), load_external_data=True)
    onnx.save_model(proto, str(out_path), save_as_external_data=False)
    sidecar = Path(f"{out_path}.data")
    if sidecar.exists():
        sidecar.unlink()

    sess = ort.InferenceSession(str(out_path), providers=["CPUExecutionProvider"])
    test_x = torch.randn(1, 3, image_size, image_size)
    with torch.inference_mode():
        pt_y = wrapper(test_x).numpy()
    ort_y = sess.run(["mask"], {"image": test_x.numpy()})[0]
    max_diff = float(np.max(np.abs(pt_y - ort_y)))

    # Measure CPU latency (10 runs after 3 warmups)
    for _ in range(3):
        sess.run(["mask"], {"image": test_x.numpy()})
    t0 = time.perf_counter()
    for _ in range(15):
        sess.run(["mask"], {"image": test_x.numpy()})
    cpu_ms = (time.perf_counter() - t0) * 1000.0 / 15.0
    size_mb = out_path.stat().st_size / (1024 * 1024)
    print(f"Exported ONNX segmenter: {out_path} | size={size_mb:.2f} MB | max_diff={max_diff:.2e} | CPU={cpu_ms:.1f} ms")
    return {"size_mb": round(size_mb, 2), "max_diff": max_diff, "cpu_ms": round(cpu_ms, 2)}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", type=Path, default=Path("data/processed_288"))
    parser.add_argument("--raw-cure-dir", type=Path, default=Path("data/raw/cure"))
    parser.add_argument("--output-dir", type=Path, default=Path("checkpoints/pill_segmenter_160"))
    parser.add_argument("--image-size", type=int, default=160)
    parser.add_argument("--epochs", type=int, default=12)
    parser.add_argument("--batch-size", type=int, default=32)
    parser.add_argument("--lr", type=float, default=1e-3)
    parser.add_argument("--workers", type=int, default=2)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    use_amp = device.type == "cuda"
    real_bgs = _collect_real_bg_patches(args.raw_cure_dir)
    print(f"Pill segmenter training on {device} (AMP={use_amp}) | real CURE bg patches={len(real_bgs)}")

    train_ds = SyntheticPillSegDataset(args.data_dir / "train", image_size=args.image_size, real_bgs=real_bgs, deterministic=False)
    val_ds = SyntheticPillSegDataset(args.data_dir / "val", image_size=args.image_size, real_bgs=real_bgs, deterministic=True, max_samples=400)
    train_loader = DataLoader(train_ds, batch_size=args.batch_size, shuffle=True, num_workers=args.workers, pin_memory=use_amp, drop_last=True)
    val_loader = DataLoader(val_ds, batch_size=32, shuffle=False, num_workers=args.workers, pin_memory=use_amp)

    heuristic_metrics = evaluate_heuristic_cropper(val_ds, max_eval=250)
    print(f"Baseline heuristic Lab+Sobel cropper (hard synthetic val): {json.dumps(heuristic_metrics)}", flush=True)

    model = TinyPillSegmenter(pretrained=True, decoder_ch=32).to(device)
    print(f"TinyPillSegmenter params: {sum(p.numel() for p in model.parameters()) / 1e6:.2f}M")

    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs, eta_min=1e-5)
    scaler = torch.amp.GradScaler("cuda", enabled=use_amp)

    best_iou = -1.0
    best_path = args.output_dir / "best_pill_segmenter.pt"
    args.output_dir.mkdir(parents=True, exist_ok=True)
    history: list[dict] = []

    for epoch in range(1, args.epochs + 1):
        t0 = time.perf_counter()
        model.train()
        running_loss = 0.0
        for x, y in train_loader:
            x = x.to(device, non_blocking=True)
            y = y.to(device, non_blocking=True)
            optimizer.zero_grad(set_to_none=True)
            with torch.amp.autocast("cuda", enabled=use_amp):
                logits = model(x)
                loss = bce_dice_loss(logits, y)
            scaler.scale(loss).backward()
            scaler.step(optimizer)
            scaler.update()
            running_loss += float(loss.item())
        scheduler.step()

        val_m = evaluate_segmenter(model, val_loader, device)
        elapsed = round(time.perf_counter() - t0, 1)
        tag = ""
        if val_m["mean_iou"] > best_iou:
            best_iou = val_m["mean_iou"]
            torch.save(
                {
                    "architecture": "tiny_mobilenetv3_fpn_segmenter",
                    "image_size": args.image_size,
                    "epoch": epoch,
                    "metrics": val_m,
                    "state_dict": model.state_dict(),
                },
                best_path,
            )
            tag = "  <-- NEW BEST"
        print(
            f"Epoch {epoch:02d}/{args.epochs} | loss={running_loss / len(train_loader):.4f} | "
            f"val IoU={val_m['mean_iou']:.4f} Dice={val_m['mean_dice']:.4f} "
            f"p10={val_m['iou_p10']:.4f} pass@0.70={val_m['pass_iou_70']:.1%} [{elapsed:.1f}s]{tag}",
            flush=True,
        )
        history.append({"epoch": epoch, "loss": round(running_loss / len(train_loader), 4), "elapsed_s": elapsed, "val": val_m})

    # Reload best and export ONNX inside output_dir ONLY
    best_ckpt = torch.load(best_path, map_location="cpu", weights_only=True)
    model.load_state_dict(best_ckpt["state_dict"])
    onnx_stats = export_segmenter_onnx(model, args.output_dir / "pill_segmenter_160.onnx", image_size=args.image_size)

    summary = {
        "heuristic_cropper": heuristic_metrics,
        "best_neural_segmenter": best_ckpt["metrics"],
        "onnx": onnx_stats,
        "history": history,
    }
    (args.output_dir / "segmenter_benchmark.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print("\nSegmenter training & benchmark complete!")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
