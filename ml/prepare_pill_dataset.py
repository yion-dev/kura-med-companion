#!/usr/bin/env python3
"""Prepare pill datasets (ePillID, CURE, or custom folders) for metric-learning training.

Pre-crops every pill with Kura's exact foreground cropper + ImageNet-mean neutral background mask
and splits into DISJOINT train / val pill identities (open-set evaluation: validation pills are
never seen during training).

Examples:
  # 1) Custom folder or CURE dataset (<input>/<pill_class>/*.jpg)
  .venv/bin/python prepare_pill_dataset.py --format folder --input ./raw_pills --output ./data/processed

  # 2) Official ePillID dataset (CSV + images root)
  .venv/bin/python prepare_pill_dataset.py --format epillid \
      --input ./ePillID_data/classification_data \
      --csv ./ePillID_data/all_labels.csv \
      --output ./data/processed

  # 3) Combine multiple datasets into one output folder (run with --prefix to avoid class collisions)
  .venv/bin/python prepare_pill_dataset.py --format folder --input ./cure_raw --output ./data/processed --prefix cure --append
"""

from __future__ import annotations

import argparse
import csv
import json
import random
from collections import defaultdict
from pathlib import Path

from image_utils import IMAGE_EXTENSIONS, crop_pill_masked, load_image
from pill_matching import sanitize_name


def scan_folder_dataset(input_dir: Path, prefix: str = "") -> dict[str, list[Path]]:
    """Scan `<input>/<class_name>/**.<ext>` (works for custom folders and CURE)."""
    classes: dict[str, list[Path]] = defaultdict(list)
    if not input_dir.is_dir():
        raise SystemExit(f"Input directory not found: {input_dir}")

    # Support either 1-level (<input>/<class>/*.jpg) or nested CURE-like (<input>/<split>/<class>/*.jpg).
    direct_subdirs = sorted(p for p in input_dir.iterdir() if p.is_dir())
    for sub in direct_subdirs:
        imgs = [p for p in sorted(sub.rglob("*")) if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS]
        if imgs:
            slug = sanitize_name(f"{prefix}_{sub.name}" if prefix else sub.name)
            classes[slug].extend(imgs)
    return dict(classes)


def scan_epillid_dataset(
    image_root: Path,
    csv_path: Path,
    prefix: str = "epillid",
) -> dict[str, list[Path]]:
    """Parse ePillID CSV (supports all_labels.csv / folds CSV columns)."""
    if not csv_path.is_file():
        raise SystemExit(f"ePillID CSV not found: {csv_path}")

    classes: dict[str, list[Path]] = defaultdict(list)
    missing = 0
    with csv_path.open("r", encoding="utf-8-sig", newline="") as f:
        reader = csv.DictReader(f)
        if not reader.fieldnames:
            raise SystemExit(f"Empty CSV: {csv_path}")
        cols = {c.strip().lower(): c for c in reader.fieldnames}

        # Common ePillID column names across official repo & Kaggle mirrors
        # IMPORTANT: use pilltype_id / label (unique pill), NOT label_code_id (manufacturer code).
        path_col = next(
            (cols[k] for k in ("image_path", "images", "filename", "file", "path", "img_path") if k in cols),
            None,
        )
        label_col = next(
            (cols[k] for k in ("pilltype_id", "label", "class_id", "ndc", "pill_id") if k in cols),
            None,
        )
        if path_col is None or label_col is None:
            raise SystemExit(
                f"Could not locate image/label columns in {csv_path}. Found columns: {reader.fieldnames}"
            )

        for row in reader:
            rel = (row.get(path_col) or "").strip()
            lbl = (row.get(label_col) or "").strip()
            if not rel or not lbl:
                continue
            cand = Path(rel)
            if not cand.is_file():
                cand = image_root / rel
            if not cand.is_file():
                cand = image_root / Path(rel).name
            if not cand.is_file():
                missing += 1
                continue
            if cand.suffix.lower() not in IMAGE_EXTENSIONS:
                continue
            slug = sanitize_name(f"{prefix}_{lbl}" if prefix else lbl)
            classes[slug].append(cand)

    if missing:
        print(f"[warn] Skipped {missing} CSV row(s) whose image file was not found under {image_root}")
    return dict(classes)


def _recolor_black_border_bg(img, target_rgb: tuple[int, int, int]) -> object:
    """Replace ePillID's pre-segmented black border background with Kura's ImageNet-mean neutral gray."""
    import cv2
    import numpy as np
    from PIL import Image

    rgb = np.asarray(img)
    h, w = rgb.shape[:2]
    # Dark pixels near pure black (JPEG artifacts around 0..14) connected to image borders are background.
    dark = (rgb.max(axis=2) <= 14).astype(np.uint8)
    n_labels, labels = cv2.connectedComponents(dark, connectivity=4)
    if n_labels <= 1:
        return img
    border_labels = set(np.unique(labels[0, :]).tolist())
    border_labels.update(np.unique(labels[h - 1, :]).tolist())
    border_labels.update(np.unique(labels[:, 0]).tolist())
    border_labels.update(np.unique(labels[:, w - 1]).tolist())
    border_labels.discard(0)
    if not border_labels:
        return img
    bg_mask = np.isin(labels, list(border_labels))
    out = rgb.copy()
    out[bg_mask] = target_rgb
    return Image.fromarray(out)


def prepare(
    classes: dict[str, list[Path]],
    output_dir: Path,
    *,
    val_ratio: float = 0.15,
    min_images: int = 2,
    val_min_images: int | None = None,
    max_classes: int | None = None,
    size: int = 256,
    mask_bg: bool = True,
    presegmented: bool = False,
    seed: int = 42,
    append: bool = False,
) -> dict:
    from image_utils import NEUTRAL_BG_RGB

    filtered = {k: sorted(set(v)) for k, v in classes.items() if len(set(v)) >= min_images}
    if not filtered:
        raise SystemExit(
            f"No pill classes with at least {min_images} images found. "
            "Metric learning requires >=2 views per pill class."
        )

    rng = random.Random(seed)
    class_names = sorted(filtered.keys())
    rng.shuffle(class_names)
    if max_classes is not None and len(class_names) > max_classes:
        class_names = class_names[:max_classes]

    if len(class_names) < 2:
        val_set: set[str] = set()
    else:
        # Prefer holding out classes with >= val_min_images (e.g. consumer+ref pills) for richer validation.
        val_pool = (
            [c for c in class_names if len(filtered[c]) >= val_min_images]
            if val_min_images is not None
            else class_names
        )
        if len(val_pool) < 2:
            val_pool = class_names
        n_val = max(1, int(round(len(val_pool) * val_ratio)))
        n_val = min(n_val, len(class_names) - 1)
        val_set = set(val_pool[:n_val])

    train_dir = output_dir / "train"
    val_dir = output_dir / "val"
    if not append and output_dir.exists():
        # Only remove train/val if rebuilding clean; never touch unrelated folders.
        import shutil

        shutil.rmtree(train_dir, ignore_errors=True)
        shutil.rmtree(val_dir, ignore_errors=True)
    train_dir.mkdir(parents=True, exist_ok=True)
    val_dir.mkdir(parents=True, exist_ok=True)

    stats = {
        "train_classes": 0,
        "val_classes": 0,
        "train_images": 0,
        "val_images": 0,
        "cropped_images": 0,
        "failed_images": 0,
    }

    total_imgs = sum(len(filtered[c]) for c in class_names)
    done = 0
    for cls in class_names:
        is_val = cls in val_set
        split_dir = (val_dir if is_val else train_dir) / cls
        split_dir.mkdir(parents=True, exist_ok=True)
        saved = 0

        for idx, img_path in enumerate(filtered[cls]):
            done += 1
            try:
                img = load_image(img_path)
                if presegmented:
                    processed = _recolor_black_border_bg(img, NEUTRAL_BG_RGB) if mask_bg else img
                    if size is not None and processed.size != (size, size):
                        from PIL import Image as _PILImage

                        processed = processed.resize((size, size), _PILImage.Resampling.BICUBIC)
                    stats["cropped_images"] += 1
                elif mask_bg:
                    processed, info = crop_pill_masked(img, output_size=size)
                    if info.get("cropped"):
                        stats["cropped_images"] += 1
                else:
                    from image_utils import crop_pill

                    processed, info = crop_pill(img)
                    processed = processed.resize((size, size))
                    if info.get("cropped"):
                        stats["cropped_images"] += 1
                out_file = split_dir / f"{idx:04d}.jpg"
                processed.save(out_file, format="JPEG", quality=93)
                saved += 1
            except Exception:
                stats["failed_images"] += 1

            if done % 1000 == 0 or done == total_imgs:
                print(f"  Processed {done}/{total_imgs} images (cropped={stats['cropped_images']}, failed={stats['failed_images']})")

        if saved >= min_images:
            if is_val:
                stats["val_classes"] += 1
                stats["val_images"] += saved
            else:
                stats["train_classes"] += 1
                stats["train_images"] += saved
        else:
            import shutil

            shutil.rmtree(split_dir, ignore_errors=True)

    summary_path = output_dir / "dataset_summary.json"
    if append and summary_path.is_file():
        try:
            prev = json.loads(summary_path.read_text(encoding="utf-8"))
            if isinstance(prev, dict):
                for k in stats:
                    stats[k] = int(prev.get(k, 0)) + int(stats[k])
        except Exception:
            pass
    summary_path.write_text(json.dumps(stats, indent=2), encoding="utf-8")
    print(f"\nDataset ready at {output_dir}: {json.dumps(stats, indent=2)}")
    return stats


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--format", choices=["folder", "epillid", "cure"], default="folder")
    parser.add_argument("--input", type=Path, required=True, help="Root folder of raw pill images")
    parser.add_argument("--csv", type=Path, default=None, help="Required for --format epillid (path to all_labels.csv)")
    parser.add_argument("--output", type=Path, default=Path("data/processed"))
    parser.add_argument("--prefix", type=str, default="", help="Optional prefix added to class names (useful when merging datasets)")
    parser.add_argument("--val-ratio", type=float, default=0.15, help="Fraction of pill classes held out for unseen validation")
    parser.add_argument("--min-images", type=int, default=2, help="Minimum photos per pill class")
    parser.add_argument("--val-min-images", type=int, default=None, help="Prefer validation classes with at least this many views (default: 4 for epillid)")
    parser.add_argument("--max-classes", type=int, default=None, help="Optional cap on number of classes for fast experiments")
    parser.add_argument("--size", type=int, default=256, help="Output square image size in pixels")
    parser.add_argument("--no-mask-bg", action="store_true", help="Disable ImageNet-mean neutral background masking")
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--append", action="store_true", help="Append classes into an existing output directory")
    args = parser.parse_args()

    is_epillid = args.format == "epillid"
    if is_epillid:
        if args.csv is None:
            raise SystemExit("--csv is required when using --format epillid")
        classes = scan_epillid_dataset(args.input, args.csv, prefix=args.prefix or "epillid")
    else:
        classes = scan_folder_dataset(args.input, prefix=args.prefix)

    print(f"Found {len(classes)} raw pill classes ({sum(len(v) for v in classes.values())} images)")
    prepare(
        classes,
        args.output,
        val_ratio=args.val_ratio,
        min_images=args.min_images,
        val_min_images=args.val_min_images if args.val_min_images is not None else (4 if is_epillid else None),
        max_classes=args.max_classes,
        size=224 if is_epillid and args.size == 256 else args.size,
        mask_bg=not args.no_mask_bg,
        presegmented=is_epillid,
        seed=args.seed,
        append=args.append,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
