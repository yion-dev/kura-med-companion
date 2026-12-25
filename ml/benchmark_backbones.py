#!/usr/bin/env python3
"""Head-to-head benchmark: MobileNetV3-Large vs DINOv2-Small (vits14) on pill matching.

Supports two modes:
  1. Synthetic stress test (default):
       .venv/bin/python benchmark_backbones.py
  2. Real-photo folder benchmark:
       .venv/bin/python benchmark_backbones.py --data-dir ./my_pill_photos

Real-photo folder layout:
  my_pill_photos/
    enroll/
      paracetamol/     # 3-5 reference photos per pill
      amlodipine/
    query/
      paracetamol/     # test photos in different rooms / lighting / angles
      amlodipine/
      _unknown/        # optional: unenrolled or look-alike impostor pills

Does NOT modify the Android app.
"""

from __future__ import annotations

import argparse
import tempfile
import time
from pathlib import Path

import numpy as np
import torch
from PIL import Image, ImageDraw
from torchvision import transforms

import pill_matching

UNKNOWN_DIR_NAMES = {"_unknown", "unknown", "impostor", "impostors"}


def make_pill(
    path: Path,
    bg: tuple[int, int, int],
    pill: tuple[int, int, int],
    *,
    rx: int = 42,
    ry: int = 24,
    angle: int = 0,
    brightness_delta: int = 0,
    score_line: bool = False,
    imprint: str | None = None,
) -> Path:
    rng = np.random.default_rng(1)
    arr = np.full((320, 320, 3), bg, dtype=np.int16) + rng.integers(-5, 6, (320, 320, 3))
    img = Image.fromarray(np.clip(arr + brightness_delta, 0, 255).astype(np.uint8))
    overlay = Image.new("RGBA", (320, 320), (0, 0, 0, 0))
    d = ImageDraw.Draw(overlay)
    pc = tuple(int(np.clip(c + brightness_delta, 0, 255)) for c in pill)
    d.ellipse([160 - rx, 160 - ry, 160 + rx, 160 + ry], fill=pc + (255,))
    if score_line:
        d.line([(160, 160 - ry + 3), (160, 160 + ry - 3)], fill=(120, 120, 120, 255), width=2)
    if imprint:
        d.text((160 - 12, 160 - 6), imprint, fill=(90, 90, 90, 255))
    if angle:
        overlay = overlay.rotate(angle, resample=Image.Resampling.BICUBIC)
    img.paste(overlay, (0, 0), overlay)
    img.save(path)
    return path


def load_finetuned_mobilenet(checkpoint_path: Path):
    _, model, tf = pill_matching._load_torch_and_model(checkpoint_path)
    return model, tf


def load_dinov2_small():
    model = torch.hub.load("facebookresearch/dinov2", "dinov2_vits14", trust_repo=True)
    model.eval()
    tf = transforms.Compose(
        [
            transforms.Resize(232, interpolation=transforms.InterpolationMode.BICUBIC),
            transforms.CenterCrop(224),
            transforms.ToTensor(),
            transforms.Normalize(mean=(0.485, 0.456, 0.406), std=(0.229, 0.224, 0.225)),
        ]
    )
    return model, tf


def build_synthetic_dataset(root: Path) -> tuple[dict[str, list[Path]], list[tuple[str | None, str, Path]]]:
    enrolled = {
        "metformin_white_oval": [
            make_pill(root / "m1.png", (95, 72, 50), (238, 238, 236), rx=44, ry=26, angle=0, score_line=True),
            make_pill(root / "m2.png", (105, 80, 55), (235, 235, 232), rx=42, ry=25, angle=15, score_line=True),
            make_pill(root / "m3.png", (88, 65, 45), (242, 240, 238), rx=45, ry=27, angle=-10, score_line=True),
        ],
        "amlodipine_yellow_round": [
            make_pill(root / "a1.png", (95, 72, 50), (242, 216, 80), rx=34, ry=34),
            make_pill(root / "a2.png", (110, 85, 60), (236, 210, 72), rx=33, ry=33),
            make_pill(root / "a3.png", (85, 62, 42), (245, 222, 90), rx=35, ry=35),
        ],
        "atorvastatin_pink_oval": [
            make_pill(root / "p1.png", (95, 72, 50), (235, 165, 175), rx=40, ry=26),
            make_pill(root / "p2.png", (108, 82, 58), (230, 158, 168), rx=39, ry=25),
        ],
    }
    queries: list[tuple[str | None, str, Path]] = [
        ("metformin_white_oval", "Same Metformin, rotated 90 deg", make_pill(root / "q1.png", (95, 72, 50), (238, 238, 236), rx=44, ry=26, angle=90, score_line=True)),
        ("metformin_white_oval", "Same Metformin, +18 light table 180 deg", make_pill(root / "q2.png", (185, 185, 185), (238, 238, 236), rx=44, ry=26, angle=180, brightness_delta=18, score_line=True)),
        ("metformin_white_oval", "Same Metformin, -25 dark table 270 deg", make_pill(root / "q3.png", (40, 40, 45), (238, 238, 236), rx=44, ry=26, angle=270, brightness_delta=-25, score_line=True)),
        ("metformin_white_oval", "Same Metformin, 45 deg oblique + closer", make_pill(root / "q3b.png", (95, 72, 50), (238, 238, 236), rx=52, ry=31, angle=45, score_line=True)),
        ("amlodipine_yellow_round", "Same Amlodipine, dark blue cloth 90 deg", make_pill(root / "q4.png", (35, 55, 85), (242, 216, 80), rx=34, ry=34, angle=90)),
        (None, "LOOK-ALIKE white ROUND tablet (impostor)", make_pill(root / "q5.png", (95, 72, 50), (238, 238, 236), rx=32, ry=32)),
        (None, "LOOK-ALIKE white OVAL no score (impostor)", make_pill(root / "q5b.png", (95, 72, 50), (238, 238, 236), rx=44, ry=26, angle=20, score_line=False)),
        (None, "UNKNOWN blue capsule (impostor)", make_pill(root / "q6.png", (95, 72, 50), (50, 120, 230), rx=48, ry=20, angle=30)),
        (None, "UNKNOWN green round pill (impostor)", make_pill(root / "q7.png", (180, 180, 180), (65, 175, 95), rx=34, ry=34)),
    ]
    return enrolled, queries


def load_real_photo_dataset(data_dir: Path) -> tuple[dict[str, list[Path]], list[tuple[str | None, str, Path]]]:
    enroll_root = data_dir / "enroll"
    query_root = data_dir / "query"
    if not enroll_root.is_dir() or not query_root.is_dir():
        raise SystemExit(
            f"Expected '{enroll_root}' and '{query_root}' directories.\n"
            "Layout:\n"
            "  <data-dir>/enroll/<pill_name>/*.jpg\n"
            "  <data-dir>/query/<pill_name>/*.jpg\n"
            "  <data-dir>/query/_unknown/*.jpg   (optional impostors)"
        )

    enrolled: dict[str, list[Path]] = {}
    for sub in sorted(p for p in enroll_root.iterdir() if p.is_dir()):
        imgs = pill_matching.collect_image_files([sub])
        if imgs:
            enrolled[sub.name] = imgs

    if not enrolled:
        raise SystemExit(f"No pill subfolders with images found under {enroll_root}")

    queries: list[tuple[str | None, str, Path]] = []
    for sub in sorted(p for p in query_root.iterdir() if p.is_dir()):
        expected = None if sub.name.lower() in UNKNOWN_DIR_NAMES else sub.name
        for img in pill_matching.collect_image_files([sub]):
            tag = "impostor" if expected is None else expected
            queries.append((expected, f"{tag}/{img.name}", img))

    if not queries:
        raise SystemExit(f"No query images found under {query_root}")

    return enrolled, queries


def run_benchmark(
    label: str,
    matcher: pill_matching.PillMatcher,
    enrolled: dict[str, list[Path]],
    queries: list[tuple[str | None, str, Path]],
    work_root: Path,
) -> None:
    gal = work_root / f"gal_{pill_matching.sanitize_name(label)}"
    for pill_name, paths in enrolled.items():
        matcher.enroll(pill_name, paths, gal)

    param_count = sum(p.numel() for p in matcher.model.parameters())
    fp32_mb = param_count * 4 / (1024 * 1024)
    fp16_mb = param_count * 2 / (1024 * 1024)
    print(f"\n=== {label} ({param_count / 1e6:.2f}M params | FP32 ~{fp32_mb:.1f} MB | FP16 ~{fp16_mb:.1f} MB) ===")

    gen_emb: list[float] = []
    imp_emb: list[float] = []
    gen_sim: list[float] = []
    imp_sim: list[float] = []
    latencies: list[float] = []

    gen_total = gen_correct = gen_uncertain = gen_wrong = 0
    imp_total = imp_false_accept = imp_uncertain = 0

    for expected, desc, qp in queries:
        t0 = time.perf_counter()
        res = matcher.match(qp, gal)
        dt_ms = (time.perf_counter() - t0) * 1000.0
        latencies.append(dt_ms)
        top = res["nearest"][0]
        shp = top.get("shape_similarity")
        shp_str = f"{shp:.4f}" if shp is not None else " n/a  "

        if expected is not None:
            gen_total += 1
            gen_emb.append(top["embedding_similarity"])
            gen_sim.append(top["similarity"])
            if res["status"] == "match" and res["predicted_name"] == expected:
                gen_correct += 1
                verdict = "OK"
            elif res["status"] == "uncertain":
                gen_uncertain += 1
                verdict = "UNCERTAIN"
            else:
                gen_wrong += 1
                verdict = "MISS"
        else:
            imp_total += 1
            imp_emb.append(top["embedding_similarity"])
            imp_sim.append(top["similarity"])
            if res["status"] == "match":
                imp_false_accept += 1
                verdict = "FALSE_ACCEPT!"
            elif res["status"] == "uncertain":
                imp_uncertain += 1
                verdict = "SAFE_UNCERTAIN"
            else:
                verdict = "REJECTED"

        print(
            f"  {desc[:42]:42s} -> {res['status']:9s} [{verdict:14s}] "
            f"sim={top['similarity']:.4f} (emb={top['embedding_similarity']:.4f}, "
            f"col={top['color_similarity']:.4f}, shp={shp_str}) [{dt_ms:.0f}ms]"
        )

    parts = [f"Avg latency={np.mean(latencies):.0f}ms (4-rot CPU)"]
    if gen_total:
        parts.insert(
            0,
            f"Genuine={gen_correct}/{gen_total} (uncertain={gen_uncertain}, miss={gen_wrong}) "
            f"sim_min={min(gen_sim):.4f} emb_min={min(gen_emb):.4f}",
        )
    if imp_total:
        parts.insert(
            1 if gen_total else 0,
            f"Impostor false_accept={imp_false_accept}/{imp_total} (uncertain={imp_uncertain}) "
            f"sim_max={max(imp_sim):.4f} emb_max={max(imp_emb):.4f}",
        )
    if gen_sim and imp_sim:
        parts.append(f"Combined gap={min(gen_sim) - max(imp_sim):+.4f}")
        parts.append(f"Emb gap={min(gen_emb) - max(imp_emb):+.4f}")
    print("  SUMMARY: " + " | ".join(parts))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--data-dir",
        type=Path,
        default=None,
        help="Optional real-photo benchmark folder containing enroll/<pill>/ and query/<pill>/",
    )
    parser.add_argument(
        "--checkpoint",
        type=Path,
        default=None,
        help="Optional fine-tuned MobileNetV3 .pt checkpoint from train_pill_embedder.py to compare against baseline",
    )
    parser.add_argument(
        "--skip-dinov2",
        action="store_true",
        help="Benchmark MobileNetV3-Large only (useful offline without cached DINOv2 weights)",
    )
    args = parser.parse_args()

    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        if args.data_dir is not None:
            enrolled, queries = load_real_photo_dataset(args.data_dir)
            print(f"Loaded real-photo dataset from {args.data_dir}: {len(enrolled)} pill(s), {len(queries)} query image(s)")
        else:
            enrolled, queries = build_synthetic_dataset(root)
            print("Running built-in synthetic stress test (pass --data-dir to benchmark real phone photos)")

        mnv3 = pill_matching.PillMatcher()
        run_benchmark("MobileNetV3-Large (Baseline)", mnv3, enrolled, queries, root)

        if args.checkpoint is not None:
            ft_model, ft_tf = load_finetuned_mobilenet(args.checkpoint)
            ft_matcher = pill_matching.PillMatcher(model=ft_model, transform=ft_tf)
            run_benchmark(f"MobileNetV3-Large (Fine-Tuned: {args.checkpoint.stem})", ft_matcher, enrolled, queries, root)

        if not args.skip_dinov2:
            dino_model, dino_tf = load_dinov2_small()
            dino = pill_matching.PillMatcher(model=dino_model, transform=dino_tf)
            run_benchmark("DINOv2-Small (vits14)", dino, enrolled, queries, root)


if __name__ == "__main__":
    main()
