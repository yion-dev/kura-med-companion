#!/usr/bin/env python3
"""Train Kura's tiny on-device neural pill segmenter (v2: 224x224, Lite-ASPP, FP16w ~1.8 MB).

Upgrades over v1 (160x160):
  - Real-phone multi-scale pill sampling (0.16-0.88, covering 15-25 cm hand/table distance)
  - Lightweight Lite-ASPP global context module at stride 16 (separates pills from coins/fingertips/glare)
  - Hard negative empty/distractor frames (~15% -> all-zero mask)
  - Partial finger-pinch occlusions (~18%) & translucent/glossy gelcaps (~15%)
  - Boundary-weighted BCE + positive-only Dice + negative max-prob suppression + Model EMA
  - 3-suite validation (standard+small-pill IoU, occluded/translucent IoU, empty-frame FP rate)
  - Optional FP16-weight ONNX export (~1.8 MB, full FP32 CPU/XNNPACK speed)

Exports ONNX inside `--output-dir` ONLY (never touches Android assets directly).
"""

from __future__ import annotations

import argparse
import copy
import io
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
    def __init__(self, in_ch: int, out_ch: int, k: int = 3, dilation: int = 1) -> None:
        super().__init__()
        pad = (k // 2) * dilation
        self.block = nn.Sequential(
            nn.Conv2d(in_ch, in_ch, kernel_size=k, padding=pad, dilation=dilation, groups=in_ch, bias=False),
            nn.BatchNorm2d(in_ch),
            nn.SiLU(inplace=True),
            nn.Conv2d(in_ch, out_ch, kernel_size=1, bias=False),
            nn.BatchNorm2d(out_ch),
            nn.SiLU(inplace=True),
        )

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return self.block(x)


class LiteASPP(nn.Module):
    """Lightweight multi-scale + global context block at stride 16 (~0.04M params, ~0.2 ms CPU)."""

    def __init__(self, in_ch: int, out_ch: int) -> None:
        super().__init__()
        self.b1 = nn.Sequential(nn.Conv2d(in_ch, out_ch, 1, bias=False), nn.BatchNorm2d(out_ch), nn.SiLU(inplace=True))
        self.b2 = ConvBNAct(in_ch, out_ch, k=3, dilation=2)
        self.b3 = ConvBNAct(in_ch, out_ch, k=3, dilation=4)
        self.pool = nn.Sequential(
            nn.AdaptiveAvgPool2d(1),
            nn.Conv2d(in_ch, out_ch, 1, bias=False),
            nn.BatchNorm2d(out_ch),
            nn.SiLU(inplace=True),
        )
        self.fuse = nn.Sequential(
            nn.Conv2d(out_ch * 4, out_ch, 1, bias=False),
            nn.BatchNorm2d(out_ch),
            nn.SiLU(inplace=True),
        )

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        g = F.interpolate(self.pool(x), size=x.shape[-2:], mode="bilinear", align_corners=False)
        return self.fuse(torch.cat([self.b1(x), self.b2(x), self.b3(x), g], dim=1))


class TinyPillSegmenter(nn.Module):
    """Truncated ImageNet-pretrained MobileNetV3-Large (features[:13], stride 16) + Lite-ASPP + FPN decoder."""

    def __init__(self, pretrained: bool = True, decoder_ch: int = 32, use_aspp: bool = True) -> None:
        super().__init__()
        weights = MobileNet_V3_Large_Weights.DEFAULT if pretrained else None
        feats = mobilenet_v3_large(weights=weights).features
        self.enc1 = nn.Sequential(*feats[:2])    # stride 2,  16 ch
        self.enc2 = nn.Sequential(*feats[2:4])   # stride 4,  24 ch
        self.enc3 = nn.Sequential(*feats[4:7])   # stride 8,  40 ch
        self.enc4 = nn.Sequential(*feats[7:13])  # stride 16, 112 ch

        self.use_aspp = use_aspp
        self.lat4: nn.Module = LiteASPP(112, decoder_ch) if use_aspp else nn.Conv2d(112, decoder_ch, 1, bias=False)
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
        c1 = self.enc1(image)
        c2 = self.enc2(c1)
        c3 = self.enc3(c2)
        c4 = self.enc4(c3)

        p4 = self.lat4(c4)
        p3 = self.smooth3(self.lat3(c3) + F.interpolate(p4, size=c3.shape[-2:], mode="bilinear", align_corners=False))
        p2 = self.smooth2(self.lat2(c2) + F.interpolate(p3, size=c2.shape[-2:], mode="bilinear", align_corners=False))
        p1 = self.smooth1(self.lat1(c1) + F.interpolate(p2, size=c1.shape[-2:], mode="bilinear", align_corners=False))
        logits = self.head(F.interpolate(p1, size=image.shape[-2:], mode="bilinear", align_corners=False))
        return logits


class ModelEMA:
    def __init__(self, model: nn.Module, decay: float = 0.996) -> None:
        self.decay = decay
        self.ema = copy.deepcopy(model).eval()
        for p in self.ema.parameters():
            p.requires_grad_(False)

    @torch.no_grad()
    def update(self, model: nn.Module) -> None:
        msd = model.state_dict()
        for k, v in self.ema.state_dict().items():
            src = msd[k]
            if v.dtype.is_floating_point:
                v.mul_(self.decay).add_(src.detach(), alpha=1.0 - self.decay)
            else:
                v.copy_(src)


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
    mask = mask.filter(ImageFilter.MinFilter(size=3)).filter(ImageFilter.GaussianBlur(radius=0.8))
    return rgb, mask


def _collect_real_bg_patches(raw_cure_dir: Path | None, max_files: int = 400) -> list[Path]:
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
    if real_bgs and mode < 0.25:
        try:
            with Image.open(rng.choice(real_bgs)) as raw:
                raw_rgb = raw.convert("RGB")
                rw, rh = raw_rgb.size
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
    grad = 0.78 + 0.38 * np.clip(xx_n * math.cos(angle) + yy_n * math.sin(angle) + 0.5, 0.0, 1.0)

    if mode < 0.52:
        base = np.array(rng.choice([
            (204.0, 162.0, 134.0),
            (184.0, 138.0, 108.0),
            (152.0, 106.0, 80.0),
            (118.0, 78.0, 58.0),
        ]), dtype=np.float32)
    elif mode < 0.74:
        v = rng.uniform(212.0, 248.0)
        base = np.array([v + rng.uniform(-6, 6), v + rng.uniform(-6, 6), v + rng.uniform(-8, 6)], dtype=np.float32)
    elif mode < 0.89:
        base = np.array(rng.choice([
            (166.0, 126.0, 84.0),
            (122.0, 88.0, 58.0),
            (72.0, 76.0, 82.0),
            (44.0, 48.0, 54.0),
            (120.0, 134.0, 148.0),
        ]), dtype=np.float32)
    else:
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

    if rng.random() < 0.48:
        draw = ImageDraw.Draw(bg_img)
        if mode < 0.52:
            for _ in range(rng.randint(2, 6)):
                x0, y0 = rng.randint(0, size), rng.randint(0, size)
                x1, y1 = rng.randint(0, size), rng.randint(0, size)
                col = tuple(int(max(0, c - rng.randint(14, 34))) for c in base)
                draw.line([(x0, y0), (x1, y1)], fill=col, width=rng.randint(1, 2))
        else:
            step = rng.randint(14, 34)
            col = tuple(int(np.clip(c + rng.choice([-28, 28]), 0, 255)) for c in base)
            for pos in range(0, size, step):
                draw.line([(pos, 0), (pos, size)], fill=col, width=rng.randint(1, 3))
                if rng.random() < 0.5:
                    draw.line([(0, pos), (size, pos)], fill=col, width=rng.randint(1, 3))
        bg_img = bg_img.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.4, 1.2)))
    return bg_img


def _add_negative_distractors(bg_img: Image.Image, rng: random.Random) -> Image.Image:
    """Add realistic non-pill clutter to empty frames (fingertips, blister-foil lines, paper/text strips)."""
    size = bg_img.size[0]
    out = bg_img.copy()
    draw = ImageDraw.Draw(out)
    kind = rng.random()
    if kind < 0.35:
        # Fingertip poking in from an edge
        skin = rng.choice([(198, 152, 124), (172, 126, 98), (138, 94, 70)])
        r = int(size * rng.uniform(0.14, 0.28))
        side = rng.choice(["left", "right", "bottom"])
        if side == "left":
            cy = rng.randint(size // 4, 3 * size // 4)
            draw.ellipse([-r, cy - r, int(r * 1.4), cy + r], fill=skin)
        elif side == "right":
            cy = rng.randint(size // 4, 3 * size // 4)
            draw.ellipse([size - int(r * 1.4), cy - r, size + r, cy + r], fill=skin)
        else:
            cx = rng.randint(size // 4, 3 * size // 4)
            draw.ellipse([cx - r, size - int(r * 1.4), cx + r, size + r], fill=skin)
        out = out.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.6, 1.4)))
    elif kind < 0.65:
        # Shiny foil / packaging corner with printed text lines
        x0, y0 = rng.randint(0, size // 3), rng.randint(0, size // 3)
        x1, y1 = min(size, x0 + rng.randint(size // 2, size)), min(size, y0 + rng.randint(size // 2, size))
        foil = rng.choice([(206, 210, 214), (235, 232, 224), (185, 192, 198)])
        draw.rectangle([x0, y0, x1, y1], fill=foil)
        for k in range(3, 8):
            ly = y0 + k * max(8, (y1 - y0) // 10)
            if ly < y1 - 6:
                draw.line([(x0 + 8, ly), (x1 - rng.randint(8, 36), ly)], fill=(60, 66, 74), width=2)
        out = out.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.4, 1.0)))
    elif kind < 0.85:
        # Soft cast shadow / harsh lighting spot on empty palm/table
        cx, cy = rng.randint(size // 4, 3 * size // 4), rng.randint(size // 4, 3 * size // 4)
        rx, ry = rng.randint(size // 6, size // 3), rng.randint(size // 6, size // 3)
        shade = rng.choice([(245, 244, 238), (50, 52, 56)])
        overlay = Image.new("RGB", (size, size), (0, 0, 0))
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=rng.randint(35, 85))
        mask = mask.filter(ImageFilter.GaussianBlur(radius=rng.uniform(8.0, 16.0)))
        overlay_full = Image.new("RGB", (size, size), shade)
        out = Image.composite(overlay_full, out, mask)
    return out


class SyntheticPillSegDataset(Dataset):
    """Composites masked pills onto realistic hard backgrounds with exact pixel-level ground truth."""

    def __init__(
        self,
        pill_dir: Path,
        *,
        image_size: int = 224,
        real_bgs: list[Path] | None = None,
        deterministic: bool = False,
        max_samples: int = 0,
        mode: str = "train",  # "train", "val_std", "val_hard", "val_neg"
        neg_prob: float = 0.15,
        occ_prob: float = 0.18,
        translucent_prob: float = 0.15,
    ) -> None:
        self.image_size = image_size
        self.real_bgs = real_bgs or []
        self.deterministic = deterministic
        self.mode = mode
        self.neg_prob = neg_prob
        self.occ_prob = occ_prob
        self.translucent_prob = translucent_prob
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

    def _sample_scale(self, rng: random.Random) -> float:
        # 35% real-phone small/medium distance (0.16-0.38, matches CURE p5=3.4%/med=7.7% area),
        # 65% standard medium/close distance (0.38-0.88).
        if rng.random() < 0.35:
            return rng.uniform(0.16, 0.38)
        return rng.uniform(0.38, 0.88)

    def _compose_sample(
        self,
        idx: int,
        rng: random.Random,
        np_rng: np.random.Generator,
    ) -> tuple[Image.Image, np.ndarray, float]:
        size = self.image_size
        bg = _synth_hard_background(size, rng, np_rng, self.real_bgs)

        is_neg = self.mode == "val_neg" or (self.mode == "train" and rng.random() < self.neg_prob)
        if is_neg:
            if rng.random() < 0.70:
                bg = _add_negative_distractors(bg, rng)
            if rng.random() < 0.25:
                bg = bg.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.3, 1.0)))
            return bg, np.zeros((size, size), dtype=np.float32), 0.0

        bg_arr = np.asarray(bg, dtype=np.float32)

        # Optional edge distractor pill (20% of training scenes) so model focuses on center pill
        if self.mode == "train" and rng.random() < 0.20:
            d_rgb, d_mask = _load_pill_rgba(self.paths[rng.randrange(len(self.paths))])
            ds = int(size * rng.uniform(0.24, 0.50))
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

        scale = self._sample_scale(rng)
        ps = max(20, int(round(size * scale)))
        rgb_s = rgb.resize((ps, ps), Image.Resampling.BILINEAR)
        mask_s = mask.resize((ps, ps), Image.Resampling.BILINEAR)

        max_shift = max(2, int((size - ps) * 0.34))
        ox = (size - ps) // 2 + rng.randint(-max_shift, max_shift)
        oy = (size - ps) // 2 + rng.randint(-max_shift, max_shift)

        pill_canvas = Image.new("RGB", (size, size), NEUTRAL_BG_RGB)
        mask_canvas = Image.new("L", (size, size), 0)
        pill_canvas.paste(rgb_s, (ox, oy))
        mask_canvas.paste(mask_s, (ox, oy))

        # Cast a realistic soft drop shadow onto the background surface
        shadow_dx = rng.randint(-6, 6)
        shadow_dy = rng.randint(2, 9)
        shadow_canvas = Image.new("L", (size, size), 0)
        shadow_canvas.paste(mask_s, (ox + shadow_dx, oy + shadow_dy))
        shadow_blur = np.asarray(
            shadow_canvas.filter(ImageFilter.GaussianBlur(radius=rng.uniform(2.0, 5.5))), dtype=np.float32
        ) / 255.0
        shadow_strength = rng.uniform(0.16, 0.45)
        bg_arr *= (1.0 - shadow_strength * shadow_blur[:, :, None])

        p_arr = np.asarray(pill_canvas, dtype=np.float32)
        gain = np.array([rng.uniform(0.84, 1.16), rng.uniform(0.88, 1.12), rng.uniform(0.84, 1.16)], dtype=np.float32)
        p_arr = np.clip(p_arr * gain[None, None, :], 0.0, 255.0)

        alpha = np.asarray(mask_canvas, dtype=np.float32) / 255.0

        # Translucent / glossy gelcap augmentation (soft interior translucency + specular glint)
        do_translucent = (self.mode == "val_hard" and idx % 2 == 0) or (
            self.mode == "train" and rng.random() < self.translucent_prob
        )
        if do_translucent:
            trans = rng.uniform(0.16, 0.36)
            p_arr = p_arr * (1.0 - trans) + bg_arr * trans
            # Add bright specular highlight streak inside the pill
            glint_m = Image.new("L", (size, size), 0)
            gx = ox + int(ps * rng.uniform(0.28, 0.65))
            gy = oy + int(ps * rng.uniform(0.24, 0.55))
            grx = max(2, int(ps * rng.uniform(0.08, 0.20)))
            gry = max(2, int(ps * rng.uniform(0.04, 0.10)))
            ImageDraw.Draw(glint_m).ellipse([gx - grx, gy - gry, gx + grx, gy + gry], fill=255)
            glint = (np.asarray(glint_m.filter(ImageFilter.GaussianBlur(radius=1.5)), dtype=np.float32) / 255.0) * alpha
            p_arr = np.clip(p_arr + rng.uniform(55.0, 110.0) * glint[:, :, None], 0.0, 255.0)

        comp = bg_arr * (1.0 - alpha[:, :, None]) + p_arr * alpha[:, :, None]
        gt_mask = (alpha > 0.35).astype(np.float32)

        # Partial finger-pinch occlusion (skin finger overlapping 10-22% of pill edge -> subtracted from gt_mask!)
        do_occ = (self.mode == "val_hard" and idx % 2 == 1) or (
            self.mode == "train" and rng.random() < self.occ_prob
        )
        if do_occ and ps >= 28:
            skin = np.array(rng.choice([
                (204.0, 158.0, 130.0),
                (180.0, 134.0, 106.0),
                (148.0, 102.0, 76.0),
                (116.0, 76.0, 56.0),
            ]), dtype=np.float32)
            skin += np_rng.uniform(-10.0, 10.0, size=(3,)).astype(np.float32)
            finger_m = Image.new("L", (size, size), 0)
            # Place fingertip coming from left, right, top, or bottom edge just onto the pill rim
            fr = max(12, int(ps * rng.uniform(0.28, 0.48)))
            edge = rng.choice(["left", "right", "bottom"])
            if edge == "left":
                fx = ox + int(ps * rng.uniform(0.08, 0.24))
                fy = oy + int(ps * rng.uniform(0.30, 0.70))
                ImageDraw.Draw(finger_m).ellipse([fx - 2 * fr, fy - fr, fx, fy + fr], fill=255)
            elif edge == "right":
                fx = ox + ps - int(ps * rng.uniform(0.08, 0.24))
                fy = oy + int(ps * rng.uniform(0.30, 0.70))
                ImageDraw.Draw(finger_m).ellipse([fx, fy - fr, fx + 2 * fr, fy + fr], fill=255)
            else:
                fx = ox + int(ps * rng.uniform(0.30, 0.70))
                fy = oy + ps - int(ps * rng.uniform(0.08, 0.24))
                ImageDraw.Draw(finger_m).ellipse([fx - fr, fy, fx + fr, fy + 2 * fr], fill=255)
            f_alpha = np.asarray(finger_m.filter(ImageFilter.GaussianBlur(radius=1.2)), dtype=np.float32) / 255.0
            # Keep occlusion reasonable (<35% of pill) so the pill remains clearly visible
            overlap = float(((f_alpha > 0.4) & (gt_mask > 0.5)).sum()) / max(1.0, float(gt_mask.sum()))
            if 0.03 <= overlap <= 0.35:
                f_grad = 0.88 + 0.22 * np.clip(np.linspace(0, 1, size, dtype=np.float32)[None, :], 0, 1)
                finger_rgb = np.clip(skin[None, None, :] * f_grad[:, :, None], 0.0, 255.0)
                comp = comp * (1.0 - f_alpha[:, :, None]) + finger_rgb * f_alpha[:, :, None]
                gt_mask = gt_mask * (f_alpha < 0.45).astype(np.float32)

        comp_img = Image.fromarray(np.clip(comp, 0.0, 255.0).astype(np.uint8), mode="RGB")

        if rng.random() < 0.25:
            comp_img = comp_img.filter(ImageFilter.GaussianBlur(radius=rng.uniform(0.3, 1.0)))
        if self.mode == "train" and rng.random() < 0.20:
            # Mild smartphone JPEG compression artifact
            buf = io.BytesIO()
            comp_img.save(buf, format="JPEG", quality=rng.randint(60, 88))
            buf.seek(0)
            comp_img = Image.open(buf).convert("RGB")

        return comp_img, gt_mask, scale

    def __getitem__(self, index: int) -> tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        if self.deterministic:
            seed_offset = {"val_std": 10000, "val_hard": 20000, "val_neg": 30000}.get(self.mode, 10000)
            rng = random.Random(seed_offset + index)
            np_rng = np.random.default_rng(seed_offset + index)
        else:
            rng = random.Random(random.randrange(1 << 30))
            np_rng = np.random.default_rng(random.randrange(1 << 30))
        img, gt_mask, scale = self._compose_sample(index, rng, np_rng)
        arr = np.asarray(img, dtype=np.float32).transpose(2, 0, 1) / 255.0
        arr = (arr - IMAGENET_MEAN) / IMAGENET_STD
        return torch.from_numpy(arr), torch.from_numpy(gt_mask[None, :, :]), torch.tensor(scale, dtype=torch.float32)


def boundary_bce_dice_loss(logits: torch.Tensor, targets: torch.Tensor) -> torch.Tensor:
    """Boundary-weighted BCE + positive-only Dice + negative empty-frame suppression."""
    # Extract 2px silhouette boundary ring via morphological gradient
    dil = F.max_pool2d(targets, kernel_size=5, stride=1, padding=2)
    ero = -F.max_pool2d(-targets, kernel_size=5, stride=1, padding=2)
    boundary = (dil - ero).clamp(0.0, 1.0)
    pixel_weights = 1.0 + 2.0 * boundary
    bce = (F.binary_cross_entropy_with_logits(logits, targets, reduction="none") * pixel_weights).mean()

    probs = torch.sigmoid(logits)
    pos_mask = targets.sum(dim=(1, 2, 3)) > 10.0
    neg_mask = ~pos_mask

    loss = bce
    if pos_mask.any():
        p_pos = probs[pos_mask]
        y_pos = targets[pos_mask]
        inter = (p_pos * y_pos).sum(dim=(2, 3))
        denom = p_pos.sum(dim=(2, 3)) + y_pos.sum(dim=(2, 3))
        dice = 1.0 - ((2.0 * inter + 1.0) / (denom + 1.0)).mean()
        loss = loss + dice
    if neg_mask.any():
        # Suppress spurious pill hallucinations on empty palms/tables/distractors
        p_neg = probs[neg_mask]
        neg_bce = F.binary_cross_entropy_with_logits(logits[neg_mask], targets[neg_mask])
        neg_peak = p_neg.amax(dim=(1, 2, 3)).mean()
        loss = loss + 0.5 * neg_bce + 0.25 * neg_peak
    return loss


@torch.inference_mode()
def evaluate_segmenter(model: nn.Module, loader: DataLoader, device: torch.device) -> dict[str, float]:
    model.eval()
    ious: list[float] = []
    small_ious: list[float] = []
    dices: list[float] = []
    for x, y, scales in loader:
        x = x.to(device, non_blocking=True)
        y = y.to(device, non_blocking=True)
        preds = (torch.sigmoid(model(x)) > 0.5).float()
        inter = (preds * y).sum(dim=(1, 2, 3))
        union = ((preds + y) > 0.5).float().sum(dim=(1, 2, 3))
        denom = preds.sum(dim=(1, 2, 3)) + y.sum(dim=(1, 2, 3))
        b_ious = ((inter + 1e-6) / (union + 1e-6)).cpu().tolist()
        b_dices = ((2.0 * inter + 1e-6) / (denom + 1e-6)).cpu().tolist()
        ious.extend(b_ious)
        dices.extend(b_dices)
        for v_iou, sc in zip(b_ious, scales.tolist()):
            if 0.0 < sc < 0.35:
                small_ious.append(v_iou)
    out = {
        "mean_iou": round(float(np.mean(ious)), 4),
        "mean_dice": round(float(np.mean(dices)), 4),
        "iou_p10": round(float(np.percentile(ious, 10)), 4),
        "pass_iou_70": round(float(np.mean([v >= 0.70 for v in ious])), 4),
    }
    if small_ious:
        out["small_iou"] = round(float(np.mean(small_ious)), 4)
    return out


@torch.inference_mode()
def evaluate_empty_negatives(model: nn.Module, loader: DataLoader, device: torch.device) -> dict[str, float]:
    model.eval()
    fp_flags: list[float] = []
    max_probs: list[float] = []
    for x, _, _ in loader:
        x = x.to(device, non_blocking=True)
        probs = torch.sigmoid(model(x))
        areas = (probs >= 0.45).float().mean(dim=(1, 2, 3)).cpu().tolist()
        mprobs = probs.amax(dim=(1, 2, 3)).cpu().tolist()
        fp_flags.extend([1.0 if a >= 0.005 else 0.0 for a in areas])
        max_probs.extend(mprobs)
    return {
        "empty_fp_rate": round(float(np.mean(fp_flags)), 4),
        "empty_mean_max_prob": round(float(np.mean(max_probs)), 4),
    }


def _compress_weights_fp16(onnx_path: Path, min_elements: int = 1024) -> int:
    import onnx
    from onnx import TensorProto, helper, numpy_helper

    model = onnx.load(str(onnx_path))
    graph = model.graph
    cast_nodes = []
    for init in list(graph.initializer):
        if init.data_type == TensorProto.FLOAT:
            arr = numpy_helper.to_array(init)
            if arr.size >= min_elements:
                fp16_name = f"{init.name}__fp16"
                orig_name = init.name
                graph.initializer.remove(init)
                graph.initializer.append(numpy_helper.from_array(arr.astype(np.float16), name=fp16_name))
                cast_nodes.append(helper.make_node("Cast", [fp16_name], [orig_name], to=TensorProto.FLOAT))
    for node in reversed(cast_nodes):
        graph.node.insert(0, node)
    onnx.save(model, str(onnx_path))
    return len(cast_nodes)


def export_segmenter_onnx(
    model: TinyPillSegmenter,
    out_path: Path,
    image_size: int = 224,
    fp16_weights: bool = True,
) -> dict[str, float]:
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

    if fp16_weights:
        n_cast = _compress_weights_fp16(out_path)
        print(f"Compressed {n_cast} FP32 tensors -> FP16 storage in {out_path}")

    sess = ort.InferenceSession(str(out_path), providers=["CPUExecutionProvider"])
    test_x = torch.randn(1, 3, image_size, image_size)
    with torch.inference_mode():
        pt_y = wrapper(test_x).numpy()
    ort_y = sess.run(["mask"], {"image": test_x.numpy()})[0]
    max_diff = float(np.max(np.abs(pt_y - ort_y)))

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
    parser.add_argument("--output-dir", type=Path, default=Path("checkpoints/pill_segmenter_224_v2"))
    parser.add_argument("--image-size", type=int, default=224)
    parser.add_argument("--epochs", type=int, default=18)
    parser.add_argument("--batch-size", type=int, default=48)
    parser.add_argument("--lr", type=float, default=1.2e-3)
    parser.add_argument("--ema-decay", type=float, default=0.996)
    parser.add_argument("--neg-prob", type=float, default=0.15)
    parser.add_argument("--occ-prob", type=float, default=0.18)
    parser.add_argument("--translucent-prob", type=float, default=0.15)
    parser.add_argument("--no-aspp", action="store_true")
    parser.add_argument("--no-fp16-weights", action="store_true")
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    use_amp = device.type == "cuda"
    real_bgs = _collect_real_bg_patches(args.raw_cure_dir)
    print(f"Segmenter v2 training on {device} (AMP={use_amp}, size={args.image_size}) | real CURE bg patches={len(real_bgs)}")

    train_ds = SyntheticPillSegDataset(
        args.data_dir / "train",
        image_size=args.image_size,
        real_bgs=real_bgs,
        deterministic=False,
        mode="train",
        neg_prob=args.neg_prob,
        occ_prob=args.occ_prob,
        translucent_prob=args.translucent_prob,
    )
    val_std_ds = SyntheticPillSegDataset(
        args.data_dir / "val", image_size=args.image_size, real_bgs=real_bgs, deterministic=True, max_samples=400, mode="val_std"
    )
    val_hard_ds = SyntheticPillSegDataset(
        args.data_dir / "val", image_size=args.image_size, real_bgs=real_bgs, deterministic=True, max_samples=200, mode="val_hard"
    )
    val_neg_ds = SyntheticPillSegDataset(
        args.data_dir / "val", image_size=args.image_size, real_bgs=real_bgs, deterministic=True, max_samples=120, mode="val_neg"
    )

    train_loader = DataLoader(train_ds, batch_size=args.batch_size, shuffle=True, num_workers=args.workers, pin_memory=use_amp, drop_last=True)
    val_std_loader = DataLoader(val_std_ds, batch_size=32, shuffle=False, num_workers=args.workers, pin_memory=use_amp)
    val_hard_loader = DataLoader(val_hard_ds, batch_size=32, shuffle=False, num_workers=args.workers, pin_memory=use_amp)
    val_neg_loader = DataLoader(val_neg_ds, batch_size=32, shuffle=False, num_workers=args.workers, pin_memory=use_amp)

    model = TinyPillSegmenter(pretrained=True, decoder_ch=32, use_aspp=not args.no_aspp).to(device)
    print(f"TinyPillSegmenter v2 params: {sum(p.numel() for p in model.parameters()) / 1e6:.2f}M (aspp={not args.no_aspp})")

    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=args.epochs, eta_min=1e-5)
    scaler = torch.amp.GradScaler("cuda", enabled=use_amp)
    ema = ModelEMA(model, decay=args.ema_decay) if args.ema_decay > 0.0 else None

    best_score = -1.0
    best_path = args.output_dir / "best_pill_segmenter.pt"
    args.output_dir.mkdir(parents=True, exist_ok=True)
    history: list[dict] = []

    for epoch in range(1, args.epochs + 1):
        t0 = time.perf_counter()
        model.train()
        running_loss = 0.0
        for x, y, _ in train_loader:
            x = x.to(device, non_blocking=True)
            y = y.to(device, non_blocking=True)
            optimizer.zero_grad(set_to_none=True)
            with torch.amp.autocast("cuda", enabled=use_amp):
                logits = model(x)
                loss = boundary_bce_dice_loss(logits, y)
            scaler.scale(loss).backward()
            scaler.step(optimizer)
            scaler.update()
            if ema is not None:
                ema.update(model)
            running_loss += float(loss.item())
        scheduler.step()

        eval_net = ema.ema if (ema is not None and epoch >= 3) else model
        val_std = evaluate_segmenter(eval_net, val_std_loader, device)
        val_hard = evaluate_segmenter(eval_net, val_hard_loader, device)
        val_neg = evaluate_empty_negatives(eval_net, val_neg_loader, device)
        composite = 0.50 * val_std["mean_iou"] + 0.30 * val_hard["mean_iou"] + 0.20 * (1.0 - val_neg["empty_fp_rate"])
        elapsed = round(time.perf_counter() - t0, 1)

        tag = ""
        if composite > best_score:
            best_score = composite
            torch.save(
                {
                    "architecture": "tiny_mobilenetv3_aspp_fpn_segmenter_v2",
                    "image_size": args.image_size,
                    "use_aspp": not args.no_aspp,
                    "epoch": epoch,
                    "metrics": {"std": val_std, "hard": val_hard, "neg": val_neg, "composite": round(composite, 4)},
                    "state_dict": eval_net.state_dict(),
                },
                best_path,
            )
            tag = "  <-- NEW BEST"

        print(
            f"Epoch {epoch:02d}/{args.epochs} | loss={running_loss / len(train_loader):.4f} | "
            f"std IoU={val_std['mean_iou']:.4f} (small={val_std.get('small_iou', 0):.4f}, p10={val_std['iou_p10']:.4f}) | "
            f"hard IoU={val_hard['mean_iou']:.4f} | emptyFP={val_neg['empty_fp_rate']:.1%} [{elapsed:.1f}s]{tag}",
            flush=True,
        )
        history.append({
            "epoch": epoch,
            "loss": round(running_loss / len(train_loader), 4),
            "elapsed_s": elapsed,
            "val_std": val_std,
            "val_hard": val_hard,
            "val_neg": val_neg,
            "composite": round(composite, 4),
        })

    best_ckpt = torch.load(best_path, map_location="cpu", weights_only=True)
    model.load_state_dict(best_ckpt["state_dict"])
    onnx_name = f"pill_segmenter_{args.image_size}_v2.onnx"
    onnx_stats = export_segmenter_onnx(
        model,
        args.output_dir / onnx_name,
        image_size=args.image_size,
        fp16_weights=not args.no_fp16_weights,
    )

    summary = {
        "best_neural_segmenter": best_ckpt["metrics"],
        "onnx": onnx_stats,
        "history": history,
    }
    (args.output_dir / "segmenter_benchmark.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print("\nSegmenter v2 training & benchmark complete!")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
