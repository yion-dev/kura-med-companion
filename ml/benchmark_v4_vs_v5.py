#!/usr/bin/env python3
"""Head-to-head benchmark: current deployed pill_288_v4 vs new ConvNeXt-Femto checkpoints.

Evaluates every available checkpoint on:
  1. Clean unseen validation set (data/processed_288/val: 165 pills, 1,060 photos)
  2. Messy palm/table/border-leakage unseen validation set (deterministic seed)
  3. Raw uncropped CURE 10-pill home cabinet simulation (Top-1, GenAcc, Wrong%)
  4. ONNX file size & CPU inference speed (batch=1 and batch=4)
  5. Tiny Pill Segmenter IoU/Dice vs heuristic Lab+Sobel cropper (if trained)

Never modifies Android assets — writes a clean report to checkpoints/morning_benchmark_report.md.
"""

from __future__ import annotations

import json
import random
import time
from pathlib import Path

import numpy as np
import torch
import torch.nn.functional as F
from PIL import Image
from torch.utils.data import DataLoader
from torchvision import transforms

from image_utils import IMAGE_EXTENSIONS, NEUTRAL_BG_RGB, crop_pill_full, load_image
from pill_matching import PillMatcher, decide_match, extract_color_histogram
from train_pill_embedder import (
    IMAGENET_MEAN,
    IMAGENET_STD,
    PillFolderDataset,
    PillMaskBackgroundAugment,
    build_eval_transform,
    evaluate_open_set,
    load_backbone_from_checkpoint,
)


def build_messy_eval_transform(image_size: int = 288) -> transforms.Compose:
    resize_to = int(round(image_size * 232.0 / 224.0))
    return transforms.Compose(
        [
            PillMaskBackgroundAugment(prob=1.0),
            transforms.Resize(resize_to, interpolation=transforms.InterpolationMode.BILINEAR),
            transforms.CenterCrop(image_size),
            transforms.ToTensor(),
            transforms.Normalize(mean=IMAGENET_MEAN, std=IMAGENET_STD),
        ]
    )


def neural_crop_pill(image: Image.Image, seg_session, image_size: int = 160) -> tuple[Image.Image, Image.Image, np.ndarray, float]:
    """Run the 3.36 MB neural pill segmenter on a raw phone photo to produce clean unmasked/masked crops."""
    w, h = image.size
    resized = image.resize((image_size, image_size), Image.Resampling.BILINEAR)
    arr = np.asarray(resized, dtype=np.float32).transpose(2, 0, 1) / 255.0
    mean = np.array(IMAGENET_MEAN, dtype=np.float32)[:, None, None]
    std = np.array(IMAGENET_STD, dtype=np.float32)[:, None, None]
    inp = ((arr - mean) / std)[None, :, :, :]
    prob = seg_session.run(["mask"], {"image": inp})[0][0, 0]
    mask_small = (prob >= 0.45).astype(np.uint8) * 255
    mask_full = np.asarray(Image.fromarray(mask_small, mode="L").resize((w, h), Image.Resampling.BILINEAR)) > 127

    ys, xs = np.where(mask_full)
    if xs.size < max(16, int(0.004 * w * h)):
        # Safe fallback to heuristic cropper if neural mask is empty
        u, m, fg, info = crop_pill_full(image)
        return u, m, fg, float(info.get("aspect_ratio", 1.0))

    x0, x1 = int(xs.min()), int(xs.max()) + 1
    y0, y1 = int(ys.min()), int(ys.max()) + 1
    bw, bh = max(1, x1 - x0), max(1, y1 - y0)
    # PCA-like aspect ratio from foreground pixel covariance
    pts = np.stack([xs.astype(np.float32), ys.astype(np.float32)], axis=1)
    pts -= pts.mean(axis=0, keepdims=True)
    cov = (pts.T @ pts) / max(1, len(pts))
    eigvals = np.linalg.eigvalsh(cov)
    aspect_ratio = float(np.sqrt(max(eigvals[1], 1e-4) / max(eigvals[0], 1e-4)))

    # Square padded crop matching Android/Python cropper geometry
    side = int(round(max(bw, bh) * 1.18))
    cx, cy = 0.5 * (x0 + x1), 0.5 * (y0 + y1)
    sx0 = max(0, int(round(cx - side / 2)))
    sy0 = max(0, int(round(cy - side / 2)))
    sx1 = min(w, sx0 + side)
    sy1 = min(h, sy0 + side)
    unmasked = image.crop((sx0, sy0, sx1, sy1))
    fg_crop = mask_full[sy0:sy1, sx0:sx1]
    u_arr = np.asarray(unmasked, dtype=np.uint8).copy()
    u_arr[~fg_crop] = np.array(NEUTRAL_BG_RGB, dtype=np.uint8)
    masked = Image.fromarray(u_arr, mode="RGB")
    return unmasked, masked, fg_crop, aspect_ratio


def eval_raw_cure_cabinet(ckpt_path: Path, raw_cure_dir: Path, device: str, seg_onnx_path: Path | None = None) -> dict[str, float]:
    """10-pill cabinet test on raw uncropped CURE validation classes (4 enroll -> 2 query)."""
    val_dir = Path("data/processed_288/val")
    cure_val_classes = sorted(p.name.removeprefix("cure_") for p in val_dir.iterdir() if p.is_dir() and p.name.startswith("cure_"))
    matcher = PillMatcher(checkpoint=ckpt_path, device=device)

    seg_session = None
    if seg_onnx_path is not None and seg_onnx_path.is_file():
        import onnxruntime as ort

        seg_session = ort.InferenceSession(str(seg_onnx_path), providers=["CPUExecutionProvider"])

    rng = random.Random(42)
    class_feats: dict[str, list[dict]] = {}
    for cls in cure_val_classes:
        cls_dir = raw_cure_dir / cls
        if not cls_dir.is_dir():
            continue
        imgs = sorted(p for p in cls_dir.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS)
        if len(imgs) < 6:
            continue
        chosen = rng.sample(imgs, 6)
        if seg_session is None:
            feats = [matcher.extract_features(p, crop=True, mask_bg=True) for p in chosen]
        else:
            feats = []
            for p in chosen:
                raw_img = load_image(p)
                unmasked, masked, fg_mask, ar = neural_crop_pill(raw_img, seg_session)
                with torch.inference_mode():
                    rotated = [masked.rotate(deg, expand=False) for deg in (0, 90, 180, 270)]
                    batch = torch.stack([matcher.transform(img) for img in rotated], dim=0).to(matcher.device)
                    vecs = F.normalize(matcher.model(batch).float(), dim=1)
                    vec = F.normalize(vecs.mean(dim=0), dim=0).cpu()
                col = torch.from_numpy(extract_color_histogram(unmasked, foreground_mask=fg_mask)).float()
                feats.append({"embedding": vec, "color": col, "aspect_ratio": ar})
        class_feats[cls] = feats

    classes = sorted(class_feats.keys())
    if len(classes) < 10:
        return {}

    trials = 25
    top1_hits = 0
    gen_accepts = 0
    wrong_accepts = 0
    total_queries = 0

    for t in range(trials):
        cab = rng.sample(classes, 10)
        # Build 4-view gallery for each pill in cabinet
        gallery = {c: class_feats[c][:4] for c in cab}
        for target in cab:
            for q in class_feats[target][4:6]:
                total_queries += 1
                results = []
                for name, views in gallery.items():
                    emb_sims = sorted([float(torch.dot(q["embedding"], v["embedding"])) for v in views], reverse=True)
                    emb_sim = (0.70 * emb_sims[0] + 0.30 * emb_sims[1]) if len(emb_sims) > 1 else emb_sims[0]
                    col_sim = max(float(torch.dot(q["color"], v["color"])) for v in views)
                    q_ar = q["aspect_ratio"]
                    shp_sim = max(min(q_ar, v["aspect_ratio"]) / max(q_ar, v["aspect_ratio"]) for v in views)
                    sim = 0.65 * emb_sim + 0.25 * col_sim + 0.10 * shp_sim
                    results.append(
                        {
                            "name": name,
                            "similarity": round(sim, 4),
                            "embedding_similarity": round(emb_sim, 4),
                            "color_similarity": round(col_sim, 4),
                            "shape_similarity": round(shp_sim, 4),
                        }
                    )
                results.sort(key=lambda r: r["similarity"], reverse=True)
                if results[0]["name"] == target:
                    top1_hits += 1
                decision, matched_name, _ = decide_match(results)
                if decision == "match":
                    if matched_name == target:
                        gen_accepts += 1
                    else:
                        wrong_accepts += 1

    return {
        "cure_classes": len(classes),
        "queries": total_queries,
        "top1": round(top1_hits / max(1, total_queries), 4),
        "gen_accept": round(gen_accepts / max(1, total_queries), 4),
        "wrong_accept": round(wrong_accepts / max(1, total_queries), 4),
    }


def benchmark_onnx_cpu(onnx_path: Path, image_size: int = 288) -> dict[str, float]:
    if not onnx_path.is_file():
        return {}
    import onnxruntime as ort

    sess = ort.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    out: dict[str, float] = {"size_mb": round(onnx_path.stat().st_size / (1024 * 1024), 2)}
    rng = np.random.default_rng(7)
    for bs in (1, 4):
        x = rng.standard_normal((bs, 3, image_size, image_size)).astype(np.float32)
        for _ in range(2):
            sess.run(["embedding"], {"image": x})
        t0 = time.perf_counter()
        iters = 8 if bs == 1 else 4
        for _ in range(iters):
            sess.run(["embedding"], {"image": x})
        out[f"cpu_ms_bs{bs}"] = round((time.perf_counter() - t0) * 1000.0 / iters, 1)
    return out


def main() -> int:
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    val_dir = Path("data/processed_288/val")
    raw_cure_dir = Path("data/raw/cure")

    candidates = [
        ("pill_288_v4 (Deployed MobileNetV3-L)", Path("checkpoints/pill_288_v4/best_pill_embedder.pt"), Path("checkpoints/pill_288_v4/mobilenet_v3_large_embedder.onnx")),
        ("convnext_femto_288_v5_polish (Stage 2 Polish)", Path("checkpoints/convnext_femto_288_v5_polish/best_pill_embedder.pt"), Path("checkpoints/convnext_femto_288_v5_polish/convnext_femto_embedder.onnx")),
        ("convnext_femto_288_v6 (Multi-Scale+EMA+LLRD+m0.45+XBM4096)", Path("checkpoints/convnext_femto_288_v6/best_pill_embedder.pt"), Path("checkpoints/convnext_femto_288_v6/convnext_femto_v6_embedder.onnx")),
    ]

    clean_ds = PillFolderDataset(val_dir, build_eval_transform(288))
    clean_loader = DataLoader(clean_ds, batch_size=32, shuffle=False, num_workers=2)

    all_results: list[dict] = []
    for label, ckpt_path, onnx_path in candidates:
        if not ckpt_path.is_file():
            print(f"Skipping missing checkpoint: {ckpt_path}")
            continue
        print(f"\n=== Benchmarking: {label} ===", flush=True)
        model, meta = load_backbone_from_checkpoint(ckpt_path)
        model = model.to(device).eval()

        clean_m = evaluate_open_set(model, clean_loader, device, idx_to_class=clean_ds.idx_to_class)

        # Deterministic messy palm/table-leakage validation
        random.seed(2026)
        np.random.seed(2026)
        torch.manual_seed(2026)
        messy_ds = PillFolderDataset(val_dir, build_messy_eval_transform(288))
        messy_loader = DataLoader(messy_ds, batch_size=32, shuffle=False, num_workers=0)
        messy_m = evaluate_open_set(model, messy_loader, device, idx_to_class=messy_ds.idx_to_class)

        seg_onnx = Path("checkpoints/pill_segmenter_160/pill_segmenter_160.onnx")
        cab_m = eval_raw_cure_cabinet(ckpt_path, raw_cure_dir, device=str(device)) if raw_cure_dir.is_dir() else {}
        cab_seg_m = (
            eval_raw_cure_cabinet(ckpt_path, raw_cure_dir, device=str(device), seg_onnx_path=seg_onnx)
            if (raw_cure_dir.is_dir() and seg_onnx.is_file())
            else {}
        )
        onnx_m = benchmark_onnx_cpu(onnx_path, image_size=int(meta.get("image_size", 288)))

        row = {
            "label": label,
            "checkpoint": str(ckpt_path),
            "epoch": meta.get("epoch"),
            "clean": clean_m,
            "messy": messy_m,
            "raw_cure_cabinet": cab_m,
            "raw_cure_cabinet_neural_seg": cab_seg_m,
            "onnx": onnx_m,
        }
        all_results.append(row)
        print(json.dumps(row, indent=2), flush=True)

    seg_report_path = Path("checkpoints/pill_segmenter_160/segmenter_benchmark.json")
    seg_data = json.loads(seg_report_path.read_text(encoding="utf-8")) if seg_report_path.is_file() else None

    out_json = Path("checkpoints/morning_benchmark_report.json")
    out_json.write_text(json.dumps({"embedders": all_results, "segmenter": seg_data}, indent=2), encoding="utf-8")

    lines = [
        "# Kura Overnight Model Benchmark Report",
        "",
        "*(Deployed Android model `pill_288_v4` was NOT modified.)*",
        "",
        "## 1. Pill Embedders — Head-to-Head",
        "",
        "| Model | Clean R@1 / AUC | Clean CURE R@1 / AUC | Messy Palm/Table R@1 / AUC | Messy CURE R@1 / AUC | Gap `p10-p95` | Raw CURE (Lab+Sobel) Top-1 / GenAcc / Wrong% | Raw CURE (+Neural Seg) Top-1 / GenAcc / Wrong% | ONNX Size / CPU (bs1 / bs4) |",
        "| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |",
    ]
    for r in all_results:
        c = r["clean"]
        m = r["messy"]
        cab = r["raw_cure_cabinet"]
        cab_s2 = r.get("raw_cure_cabinet_neural_seg", {})
        ox = r["onnx"]
        cab_s = f"{cab['top1']:.1%} / {cab['gen_accept']:.1%} / {cab['wrong_accept']:.2%}" if cab else "—"
        cab_seg_s = f"{cab_s2['top1']:.1%} / {cab_s2['gen_accept']:.1%} / {cab_s2['wrong_accept']:.2%}" if cab_s2 else "—"
        ox_s = f"{ox.get('size_mb', '?')} MB · {ox.get('cpu_ms_bs1', '?')} / {ox.get('cpu_ms_bs4', '?')} ms" if ox else "—"
        lines.append(
            f"| {r['label']} | `{c['recall_at_1']:.2%}` / `{c['roc_auc']:.4f}` | "
            f"`{c.get('cure_recall_at_1', 0):.2%}` / `{c.get('cure_roc_auc', 0):.4f}` | "
            f"`{m['recall_at_1']:.2%}` / `{m['roc_auc']:.4f}` | "
            f"`{m.get('cure_recall_at_1', 0):.2%}` / `{m.get('cure_roc_auc', 0):.4f}` | "
            f"`{c['separation_p10_p95']:+.4f}` | `{cab_s}` | `{cab_seg_s}` | {ox_s} |"
        )

    if seg_data:
        h = seg_data["heuristic_cropper"]
        n = seg_data["best_neural_segmenter"]
        ox = seg_data["onnx"]
        lines += [
            "",
            "## 2. Tiny On-Device Pill Segmenter (`160x160`) vs. Current Heuristic Lab+Sobel Cropper",
            "",
            "| Cropper | Mean IoU | Mean Dice | Hardest 10% IoU (`p10`) | Pass Rate (`IoU >= 0.70`) | ONNX Size / CPU |",
            "| :--- | :---: | :---: | :---: | :---: | :---: |",
            f"| Current Heuristic Lab+Sobel | `{h['mean_iou']:.4f}` | `{h['mean_dice']:.4f}` | `{h['iou_p10']:.4f}` | `{h['pass_iou_70']:.1%}` | 0 MB |",
            f"| **Tiny Neural Segmenter (`160x160`)** | **`{n['mean_iou']:.4f}`** | **`{n['mean_dice']:.4f}`** | **`{n['iou_p10']:.4f}`** | **`{n['pass_iou_70']:.1%}`** | `{ox['size_mb']} MB · {ox['cpu_ms']} ms` |",
        ]

    out_md = Path("checkpoints/morning_benchmark_report.md")
    out_md.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"\nSaved morning benchmark report to: {out_md}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
