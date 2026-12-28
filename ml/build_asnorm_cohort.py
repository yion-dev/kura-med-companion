#!/usr/bin/env python3
"""Build Kura's compact INT8 AS-Norm reference impostor cohort bank for Android.

Samples a domain-balanced set of strictly TRAINING-ONLY pill classes (128 CURE + 128 ePillID = 256)
with zero overlap against validation classes, extracts exact deployed 1,472-d fused embeddings
(40% MobileNetV3 v6 + 60% DINOv2-Small 280px INT8, with neural segmentation + FG Gray-World for CURE),
and writes a compact per-row symmetric INT8 binary file (~369 KB):

  Header (12 bytes):
    4 bytes ASCII magic: "ASNC"
    int32 little-endian: count (256)
    int32 little-endian: dim (1472)
  Body (count * (4 + dim) bytes):
    float32 little-endian: scale (max_abs / 127.0)
    int8[dim]: quantized embedding components
"""
from __future__ import annotations

import argparse
import math
import random
import struct
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(REPO_ROOT / "ml"))

from image_utils import IMAGE_EXTENSIONS, NEUTRAL_BG_RGB, crop_pill_full

IMAGENET_MEAN = np.array([0.485, 0.456, 0.406], dtype=np.float32)[:, None, None]
IMAGENET_STD = np.array([0.229, 0.224, 0.225], dtype=np.float32)[:, None, None]
PRIMARY_SCALE = math.sqrt(0.40)
SECONDARY_SCALE = math.sqrt(0.60)
MAGIC = b"ASNC"


def l2_norm(v: np.ndarray, axis: int = -1) -> np.ndarray:
    n = np.linalg.norm(v, axis=axis, keepdims=True)
    return v / np.maximum(n, 1e-6)


def compute_gray_world_gains(rgb_arr: np.ndarray) -> tuple[float, float, float]:
    mean_r = float(rgb_arr[..., 0].mean())
    mean_g = float(rgb_arr[..., 1].mean())
    mean_b = float(rgb_arr[..., 2].mean())
    mean_gray = (mean_r + mean_g + mean_b) / 3.0
    if mean_gray < 10.0:
        return 1.0, 1.0, 1.0
    gR = 0.40 + 0.60 * min(1.25, max(0.80, mean_gray / max(1.0, mean_r)))
    gG = 0.40 + 0.60 * min(1.25, max(0.80, mean_gray / max(1.0, mean_g)))
    gB = 0.40 + 0.60 * min(1.25, max(0.80, mean_gray / max(1.0, mean_b)))
    return gR, gG, gB


def fg_gray_world_bitmap(unmasked: Image.Image, masked: Image.Image, fg_mask: np.ndarray | None) -> Image.Image:
    small = np.asarray(unmasked.resize((64, 64), Image.Resampling.BILINEAR), dtype=np.float32)
    gR, gG, gB = compute_gray_world_gains(small)
    if abs(gR - 1.0) < 0.005 and abs(gG - 1.0) < 0.005 and abs(gB - 1.0) < 0.005:
        return masked
    arr = np.asarray(masked, dtype=np.float32).copy()
    if fg_mask is not None and fg_mask.shape[:2] == arr.shape[:2]:
        fg = fg_mask
    else:
        bg = np.array(NEUTRAL_BG_RGB, dtype=np.float32)
        fg = np.abs(arr - bg).max(axis=2) > 4.0
    arr[fg, 0] = np.clip(np.rint(arr[fg, 0] * gR), 0, 255)
    arr[fg, 1] = np.clip(np.rint(arr[fg, 1] * gG), 0, 255)
    arr[fg, 2] = np.clip(np.rint(arr[fg, 2] * gB), 0, 255)
    return Image.fromarray(arr.astype(np.uint8), mode="RGB")


def neural_crop(image: Image.Image, seg_sess: ort.InferenceSession) -> tuple[Image.Image, Image.Image, np.ndarray]:
    w, h = image.size
    side = int(round(min(w, h) * 0.68))
    left, top = (w - side) // 2, (h - side) // 2
    center_roi = image.crop((left, top, left + side, top + side))
    seg_size = int(seg_sess.get_inputs()[0].shape[2])

    def _run(im: Image.Image):
        iw, ih = im.size
        arr = np.asarray(im.resize((seg_size, seg_size), Image.Resampling.BILINEAR), dtype=np.float32).transpose(2, 0, 1) / 255.0
        prob = seg_sess.run(["mask"], {"image": ((arr - IMAGENET_MEAN) / IMAGENET_STD)[None]})[0][0, 0]
        mask_s = (prob >= 0.45).astype(np.uint8) * 255
        mask_f = np.asarray(Image.fromarray(mask_s, mode="L").resize((iw, ih), Image.Resampling.BILINEAR)) > 127
        ys, xs = np.where(mask_f)
        if xs.size < max(16, int(0.005 * iw * ih)):
            return None
        x0, x1, y0, y1 = int(xs.min()), int(xs.max()) + 1, int(ys.min()), int(ys.max()) + 1
        cside = int(round(max(x1 - x0, y1 - y0) * 1.18))
        cx, cy = 0.5 * (x0 + x1), 0.5 * (y0 + y1)
        sx0 = max(0, int(round(cx - cside / 2)))
        sy0 = max(0, int(round(cy - cside / 2)))
        sx1, sy1 = min(iw, sx0 + cside), min(ih, sy0 + cside)
        u = im.crop((sx0, sy0, sx1, sy1))
        fg = mask_f[sy0:sy1, sx0:sx1]
        prob_f = np.asarray(
            Image.fromarray(np.clip(prob * 255.0, 0, 255).astype(np.uint8), mode="L").resize((iw, ih), Image.Resampling.BILINEAR),
            dtype=np.float32,
        ) / 255.0
        alpha = np.clip((prob_f[sy0:sy1, sx0:sx1] - 0.30) / 0.30, 0.0, 1.0)[..., None]
        bg = np.array(NEUTRAL_BG_RGB, dtype=np.float32)[None, None, :]
        m_arr = np.clip(np.rint(np.asarray(u, dtype=np.float32) * alpha + bg * (1.0 - alpha)), 0, 255).astype(np.uint8)
        return u, Image.fromarray(m_arr, mode="RGB"), fg

    res = _run(center_roi) or _run(image)
    if res is not None:
        return res
    u, m, fg, _ = crop_pill_full(image)
    return u, m, fg


def prep_batch4(img: Image.Image, input_size: int) -> np.ndarray:
    rs = int(round(input_size * 232.0 / 224.0))
    im = img.resize((rs, rs), Image.Resampling.BILINEAR)
    off = (rs - input_size) // 2
    crop = im.crop((off, off, off + input_size, off + input_size))
    arr = np.asarray(crop, dtype=np.float32).transpose(2, 0, 1) / 255.0
    base = (arr - IMAGENET_MEAN) / IMAGENET_STD
    rots = [base, np.rot90(base, k=3, axes=(1, 2)), np.rot90(base, k=2, axes=(1, 2)), np.rot90(base, k=1, axes=(1, 2))]
    return np.ascontiguousarray(np.stack(rots, axis=0), dtype=np.float32)


def embed_fused(img: Image.Image, sess_v6: ort.InferenceSession, sess_ds: ort.InferenceSession) -> np.ndarray:
    y_v6 = l2_norm(sess_v6.run(["embedding"], {"image": prep_batch4(img, 288)})[0], axis=1)
    y_ds = l2_norm(sess_ds.run(["embedding"], {"image": prep_batch4(img, 280)})[0], axis=1)
    fused = np.concatenate([PRIMARY_SCALE * l2_norm(y_v6.mean(axis=0)), SECONDARY_SCALE * l2_norm(y_ds.mean(axis=0))], axis=0)
    return l2_norm(fused).astype(np.float32)


def write_int8_cohort(embeddings: np.ndarray, out_path: Path) -> dict[str, float]:
    embs = l2_norm(embeddings.astype(np.float32), axis=1)
    count, dim = embs.shape
    out_path.parent.mkdir(parents=True, exist_ok=True)
    deq_rows = []
    with out_path.open("wb") as f:
        f.write(MAGIC)
        f.write(struct.pack("<ii", count, dim))
        for i in range(count):
            row = embs[i]
            scale = float(np.max(np.abs(row)) / 127.0)
            if scale < 1e-8:
                scale = 1.0
            q = np.clip(np.rint(row / scale), -127, 127).astype(np.int8)
            f.write(struct.pack("<f", scale))
            f.write(q.tobytes())
            deq_rows.append(l2_norm(q.astype(np.float32) * scale))
    deq = np.stack(deq_rows, axis=0)
    min_cos = float(np.sum(embs * deq, axis=1).min())
    size_kb = out_path.stat().st_size / 1024.0
    print(f"Wrote {out_path} ({count}x{dim}, {size_kb:.1f} KB, min_cos={min_cos:.6f})")
    return {"count": count, "dim": dim, "size_kb": round(size_kb, 1), "min_cos": min_cos}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--train-dir", type=Path, default=REPO_ROOT / "ml/data/processed_288/train")
    parser.add_argument("--raw-cure-dir", type=Path, default=REPO_ROOT / "ml/data/raw/cure")
    parser.add_argument("--assets-dir", type=Path, default=REPO_ROOT / "android/app/src/main/assets")
    parser.add_argument("--output", type=Path, default=REPO_ROOT / "android/app/src/main/assets/asnorm_cohort_256.bin")
    parser.add_argument("--n-cure", type=int, default=128)
    parser.add_argument("--n-epillid", type=int, default=128)
    parser.add_argument("--from-cache", type=Path, default=None, help="Optional cached .npz with cohort_embs & cohort_is_cure")
    parser.add_argument("--seed", type=int, default=2026)
    args = parser.parse_args()

    if args.from_cache is not None and args.from_cache.is_file():
        d = np.load(args.from_cache)
        embs = d["cohort_embs"]
        is_cure = d["cohort_is_cure"]
        c_idx = np.where(is_cure == 1)[0][: args.n_cure]
        e_idx = np.where(is_cure == 0)[0][: args.n_epillid]
        chosen = embs[np.concatenate([c_idx, e_idx])]
        write_int8_cohort(chosen, args.output)
        return 0

    so = ort.SessionOptions()
    so.intra_op_num_threads = 4
    so.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
    sess_seg = ort.InferenceSession(str(args.assets_dir / "pill_segmenter_224.onnx"), so, providers=["CPUExecutionProvider"])
    sess_v6 = ort.InferenceSession(str(args.assets_dir / "mobilenet_v3_large_embedder.onnx"), so, providers=["CPUExecutionProvider"])
    sess_ds = ort.InferenceSession(str(args.assets_dir / "dinov2_vits14_280_embedder.onnx"), so, providers=["CPUExecutionProvider"])

    rng = random.Random(args.seed)
    train_dirs = sorted(p for p in args.train_dir.iterdir() if p.is_dir())
    cure_dirs = [p for p in train_dirs if p.name.startswith("cure_")]
    epi_dirs = [p for p in train_dirs if not p.name.startswith("cure_")]
    selected = cure_dirs[: args.n_cure] + rng.sample(epi_dirs, min(args.n_epillid, len(epi_dirs)))

    rows = []
    for idx, d in enumerate(selected):
        rgb = None
        if d.name.startswith("cure_"):
            raw_cls = args.raw_cure_dir / d.name.removeprefix("cure_")
            raw_imgs = sorted(q for q in raw_cls.iterdir() if q.is_file() and q.suffix.lower() in IMAGE_EXTENSIONS) if raw_cls.is_dir() else []
            if raw_imgs:
                try:
                    with Image.open(rng.choice(raw_imgs)) as rim:
                        u, m, fg = neural_crop(rim.convert("RGB"), sess_seg)
                    rgb = fg_gray_world_bitmap(u, m, fg)
                except Exception:
                    rgb = None
        if rgb is None:
            imgs = sorted(q for q in d.iterdir() if q.is_file() and q.suffix.lower() in IMAGE_EXTENSIONS)
            if not imgs:
                continue
            try:
                with Image.open(rng.choice(imgs)) as im:
                    rgb = im.convert("RGB")
            except Exception:
                continue
        rows.append(embed_fused(rgb, sess_v6, sess_ds))
        if (idx + 1) % 64 == 0 or idx + 1 == len(selected):
            print(f"Extracted {idx + 1}/{len(selected)} cohort embeddings", flush=True)

    write_int8_cohort(np.stack(rows, axis=0), args.output)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
