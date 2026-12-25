#!/usr/bin/env python3
"""Batch evaluation harness for pill matching and medicine label OCR.

Examples:
    python evaluate.py pills --enroll-dir data/enroll --test-dir data/test --markdown-out test-results.md
    python evaluate.py labels --manifest data/labels_manifest.json
"""

from __future__ import annotations

import argparse
import json
import re
import tempfile
from pathlib import Path
from typing import Any

import numpy as np

from image_utils import IMAGE_EXTENSIONS
from label_reading import create_reader, parse_languages, read_label
from pill_matching import (
    DEFAULT_COLOR_WEIGHT,
    DEFAULT_MIN_MARGIN,
    DEFAULT_SINGLE_PILL_THRESHOLD,
    DEFAULT_THRESHOLD,
    PillMatcher,
    decide_match,
)


def _list_class_dirs(root: Path) -> list[tuple[str, list[Path]]]:
    if not root.is_dir():
        raise FileNotFoundError(f"Directory not found: {root}")
    groups: list[tuple[str, list[Path]]] = []
    for child in sorted(root.iterdir()):
        if not child.is_dir() or child.name.startswith("."):
            continue
        files = [
            p for p in sorted(child.rglob("*")) if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS
        ]
        if files:
            groups.append((child.name, files))
    return groups


def _score_decision(
    nearest: list[dict[str, Any]],
    threshold: float,
    min_margin: float,
    single_pill_threshold: float = DEFAULT_SINGLE_PILL_THRESHOLD,
) -> tuple[str, str | None]:
    status, predicted_name, _ = decide_match(
        nearest,
        threshold=threshold,
        single_pill_threshold=single_pill_threshold,
        min_margin=min_margin,
    )
    return status, predicted_name


def _summarize_stats(values: list[float]) -> dict[str, float] | None:
    if not values:
        return None
    arr = np.asarray(values, dtype=np.float64)
    return {
        "count": int(arr.size),
        "min": round(float(arr.min()), 4),
        "mean": round(float(arr.mean()), 4),
        "max": round(float(arr.max()), 4),
    }


def evaluate_pills(
    enroll_dir: Path,
    test_dir: Path,
    matcher: PillMatcher,
    *,
    crop: bool = True,
    color_weight: float = DEFAULT_COLOR_WEIGHT,
    threshold: float = DEFAULT_THRESHOLD,
    min_margin: float = DEFAULT_MIN_MARGIN,
    unknown_dir_name: str = "_unknown",
) -> dict[str, Any]:
    """Enroll classes from enroll_dir and evaluate held-out photos in test_dir."""
    enroll_groups = _list_class_dirs(enroll_dir)
    if not enroll_groups:
        raise ValueError(f"No enrollment class folders with images found in {enroll_dir}")

    test_groups = _list_class_dirs(test_dir)
    if not test_groups:
        raise ValueError(f"No test class folders with images found in {test_dir}")

    enrolled_names = {name for name, _ in enroll_groups}
    records: list[dict[str, Any]] = []
    genuine_scores: list[float] = []
    impostor_scores: list[float] = []

    with tempfile.TemporaryDirectory(prefix="pill_eval_gallery_") as tmp_dir:
        gallery = Path(tmp_dir)
        enrolled_summary: list[dict[str, Any]] = []
        for name, files in enroll_groups:
            enrolled_summary.append(matcher.enroll(name, files, gallery, crop=crop))

        for folder_name, files in test_groups:
            expected = None if (folder_name == unknown_dir_name or folder_name not in enrolled_names) else folder_name
            for img_path in files:
                res = matcher.match(
                    img_path,
                    gallery,
                    top=len(enroll_groups),
                    crop=crop,
                    color_weight=color_weight,
                    threshold=threshold,
                    min_margin=min_margin,
                )
                nearest = res["nearest"]
                if expected is not None:
                    for cand in nearest:
                        if cand["name"] == expected:
                            genuine_scores.append(cand["similarity"])
                        else:
                            impostor_scores.append(cand["similarity"])
                else:
                    impostor_scores.append(nearest[0]["similarity"])

                records.append(
                    {
                        "image": str(img_path),
                        "expected": expected,
                        "status": res["status"],
                        "predicted_name": res["predicted_name"],
                        "top1_name": nearest[0]["name"],
                        "top1_similarity": nearest[0]["similarity"],
                        "margin": res["margin"],
                        "cropped": res["crop"]["cropped"],
                        "quality_warnings": res["quality"]["warnings"],
                        "nearest": nearest,
                    }
                )

    known_records = [r for r in records if r["expected"] is not None]
    unknown_records = [r for r in records if r["expected"] is None]

    closed_set_correct = sum(1 for r in known_records if r["top1_name"] == r["expected"])
    accepted_correct = sum(
        1 for r in known_records if r["status"] == "match" and r["predicted_name"] == r["expected"]
    )
    false_accepts = sum(
        1 for r in records if r["status"] == "match" and r["predicted_name"] != r["expected"]
    )
    false_rejects = sum(1 for r in known_records if r["status"] != "match")
    unknown_rejected = sum(1 for r in unknown_records if r["status"] != "match")

    sweep_thresholds = [0.55, 0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90]
    threshold_sweep: list[dict[str, Any]] = []
    for t in sweep_thresholds:
        k_acc = 0
        f_acc = 0
        f_rej = 0
        for r in records:
            st, pred = _score_decision(r["nearest"], t, min_margin)
            if r["expected"] is not None:
                if st == "match" and pred == r["expected"]:
                    k_acc += 1
                elif st == "match" and pred != r["expected"]:
                    f_acc += 1
                else:
                    f_rej += 1
            elif st == "match":
                f_acc += 1
        threshold_sweep.append(
            {
                "threshold": t,
                "accepted_correct_rate": round(k_acc / len(known_records), 4) if known_records else None,
                "false_accept_rate": round(f_acc / len(records), 4) if records else 0.0,
                "false_reject_rate": round(f_rej / len(known_records), 4) if known_records else None,
            }
        )

    return {
        "config": {
            "crop": crop,
            "color_weight": color_weight,
            "threshold": threshold,
            "min_margin": min_margin,
            "checkpoint": str(matcher.checkpoint) if getattr(matcher, "checkpoint", None) else None,
            "secondary_checkpoint": str(matcher.secondary_checkpoint) if getattr(matcher, "secondary_checkpoint", None) else None,
            "segmenter_onnx": str(matcher.segmenter_onnx) if getattr(matcher, "segmenter_onnx", None) else None,
        },
        "enrolled_classes": len(enrolled_summary),
        "total_test_images": len(records),
        "known_test_images": len(known_records),
        "unknown_test_images": len(unknown_records),
        "metrics": {
            "closed_set_top1_accuracy": (
                round(closed_set_correct / len(known_records), 4) if known_records else None
            ),
            "accepted_correct_rate": (
                round(accepted_correct / len(known_records), 4) if known_records else None
            ),
            "false_accept_rate": round(false_accepts / len(records), 4) if records else 0.0,
            "false_reject_rate": (
                round(false_rejects / len(known_records), 4) if known_records else None
            ),
            "unknown_reject_rate": (
                round(unknown_rejected / len(unknown_records), 4) if unknown_records else None
            ),
        },
        "similarity_distributions": {
            "genuine": _summarize_stats(genuine_scores),
            "impostor": _summarize_stats(impostor_scores),
        },
        "threshold_sweep": threshold_sweep,
        "results": [
            {k: v for k, v in r.items() if k != "nearest"} for r in records
        ],
    }


def format_pill_report_markdown(report: dict[str, Any]) -> str:
    """Render a pill evaluation report as Markdown."""
    m = report["metrics"]
    cfg = report["config"]
    dist = report["similarity_distributions"]

    def pct(val: float | None) -> str:
        return "N/A" if val is None else f"{val:.1%}"

    lines = [
        "# Pill Matching Evaluation Report",
        "",
        f"- **Crop enabled:** `{cfg['crop']}` | **Color weight:** `{cfg['color_weight']}` "
        f"| **Threshold:** `{cfg['threshold']}` | **Min margin:** `{cfg['min_margin']}`",
        f"- **Enrolled classes:** {report['enrolled_classes']} "
        f"| **Test images:** {report['total_test_images']} "
        f"({report['known_test_images']} known, {report['unknown_test_images']} unknown)",
        "",
        "## Summary Metrics",
        "",
        "| Metric | Value |",
        "| --- | --- |",
        f"| Closed-set Top-1 Accuracy | {pct(m['closed_set_top1_accuracy'])} |",
        f"| Accepted Correct Rate (known) | {pct(m['accepted_correct_rate'])} |",
        f"| False Accept Rate (safety-critical) | {pct(m['false_accept_rate'])} |",
        f"| False Reject Rate (known) | {pct(m['false_reject_rate'])} |",
        f"| Unknown Reject Rate | {pct(m['unknown_reject_rate'])} |",
        "",
        "## Similarity Distributions",
        "",
    ]
    for label in ("genuine", "impostor"):
        s = dist[label]
        if s:
            lines.append(
                f"- **{label.capitalize()}** (n={s['count']}): "
                f"min={s['min']:.4f}, mean={s['mean']:.4f}, max={s['max']:.4f}"
            )

    lines.extend(
        [
            "",
            "## Threshold Sweep",
            "",
            "| Threshold | Accepted Correct | False Accept Rate | False Reject Rate |",
            "| --- | --- | --- | --- |",
        ]
    )
    for row in report["threshold_sweep"]:
        lines.append(
            f"| {row['threshold']:.2f} | {pct(row['accepted_correct_rate'])} "
            f"| {pct(row['false_accept_rate'])} | {pct(row['false_reject_rate'])} |"
        )

    lines.extend(
        [
            "",
            "## Per-Image Results",
            "",
            "| Image | Expected | Status | Top-1 | Similarity | Margin | Cropped |",
            "| --- | --- | --- | --- | --- | --- | --- |",
        ]
    )
    for row in report["results"]:
        exp = row["expected"] or "_unknown"
        margin_str = "N/A" if row["margin"] is None else f"{row['margin']:.4f}"
        lines.append(
            f"| `{Path(row['image']).name}` | `{exp}` | `{row['status']}` "
            f"| `{row['top1_name']}` | {row['top1_similarity']:.4f} | {margin_str} | {row['cropped']} |"
        )
    return "\n".join(lines) + "\n"


def _normalize_text(text: str) -> str:
    return re.sub(r"\s+", " ", re.sub(r"[^a-z0-9]+", " ", text.lower())).strip()


def evaluate_labels(
    manifest_path: Path,
    reader: Any,
    *,
    auto_rotate: bool = True,
    try_all_rotations: bool = False,
    enhance: bool = False,
) -> dict[str, Any]:
    """Evaluate EasyOCR label reading against a JSON manifest of expected terms."""
    if not manifest_path.is_file():
        raise FileNotFoundError(f"Manifest not found: {manifest_path}")
    items = json.loads(manifest_path.read_text(encoding="utf-8"))
    if not isinstance(items, list) or not items:
        raise ValueError("Manifest must be a non-empty JSON list of {image, expected_terms} entries.")

    results: list[dict[str, Any]] = []
    total_terms = 0
    matched_terms = 0
    confidences: list[float] = []

    for entry in items:
        raw_img = Path(entry["image"])
        img_path = raw_img if raw_img.is_file() else (manifest_path.parent / raw_img)
        expected_terms = [str(t) for t in entry.get("expected_terms", [])]

        ocr = read_label(
            img_path,
            reader,
            auto_rotate=auto_rotate,
            try_all_rotations=try_all_rotations,
            enhance=enhance,
        )
        norm_text = _normalize_text(ocr["full_text"])
        found: list[str] = []
        missed: list[str] = []
        for term in expected_terms:
            if _normalize_text(term) in norm_text:
                found.append(term)
            else:
                missed.append(term)

        total_terms += len(expected_terms)
        matched_terms += len(found)
        confidences.append(ocr["mean_confidence"])

        results.append(
            {
                "image": str(img_path),
                "rotation_degrees": ocr["rotation_degrees"],
                "mean_confidence": ocr["mean_confidence"],
                "term_recall": round(len(found) / len(expected_terms), 4) if expected_terms else None,
                "found_terms": found,
                "missed_terms": missed,
                "quality_warnings": ocr["quality"]["warnings"],
                "unverified_hints": ocr["unverified_hints"],
            }
        )

    recalls = [r["term_recall"] for r in results if r["term_recall"] is not None]
    return {
        "manifest": str(manifest_path),
        "total_images": len(results),
        "micro_term_recall": round(matched_terms / total_terms, 4) if total_terms else None,
        "macro_term_recall": round(float(np.mean(recalls)), 4) if recalls else None,
        "mean_ocr_confidence": round(float(np.mean(confidences)), 4) if confidences else 0.0,
        "results": results,
    }


def _cmd_pills(args: argparse.Namespace) -> int:
    # Validate inputs before loading MobileNetV3.
    try:
        _list_class_dirs(args.enroll_dir)
        _list_class_dirs(args.test_dir)
    except FileNotFoundError as exc:
        raise SystemExit(str(exc)) from exc

    matcher = PillMatcher(
        checkpoint=args.checkpoint,
        secondary_checkpoint=args.secondary_checkpoint,
        secondary_weight=args.secondary_weight,
        segmenter_onnx=args.segmenter_onnx,
    )
    report = evaluate_pills(
        args.enroll_dir,
        args.test_dir,
        matcher,
        crop=not args.no_crop,
        color_weight=args.color_weight,
        threshold=args.threshold,
        min_margin=args.min_margin,
        unknown_dir_name=args.unknown_dir,
    )

    output: dict[str, Any] = {"primary": report}
    if args.compare_no_crop and not args.no_crop:
        output["without_crop"] = evaluate_pills(
            args.enroll_dir,
            args.test_dir,
            matcher,
            crop=False,
            color_weight=args.color_weight,
            threshold=args.threshold,
            min_margin=args.min_margin,
            unknown_dir_name=args.unknown_dir,
        )

    if args.markdown_out:
        md = format_pill_report_markdown(report)
        args.markdown_out.parent.mkdir(parents=True, exist_ok=True)
        args.markdown_out.write_text(md, encoding="utf-8")

    print(json.dumps(output if len(output) > 1 else report, indent=2, ensure_ascii=False))
    return 0


def _cmd_labels(args: argparse.Namespace) -> int:
    try:
        languages = parse_languages(args.languages)
    except ValueError as exc:
        raise SystemExit(str(exc)) from exc
    if not args.manifest.is_file():
        raise SystemExit(f"Manifest not found: {args.manifest}")

    reader = create_reader(languages, gpu=args.gpu)
    report = evaluate_labels(
        args.manifest,
        reader,
        auto_rotate=not args.no_auto_rotate,
        try_all_rotations=args.try_all_rotations,
        enhance=args.enhance,
    )
    print(json.dumps(report, indent=2, ensure_ascii=False))
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="command", required=True)

    pills_p = subs.add_parser("pills", help="Evaluate pill matching on enroll/test folders")
    pills_p.add_argument("--enroll-dir", type=Path, required=True)
    pills_p.add_argument("--test-dir", type=Path, required=True)
    pills_p.add_argument("--unknown-dir", default="_unknown", help="Subdir name in test-dir for impostors")
    pills_p.add_argument(
        "--checkpoint",
        type=Path,
        default=None,
        help="Optional fine-tuned MobileNetV3 .pt checkpoint (defaults to ImageNet baseline)",
    )
    pills_p.add_argument("--secondary-checkpoint", type=Path, default=None, help="Optional secondary ensemble checkpoint (e.g. ConvNeXt v6)")
    pills_p.add_argument("--secondary-weight", type=float, default=0.35, help="Secondary ensemble weight (default: 0.35 matching Android 65/35)")
    pills_p.add_argument("--segmenter-onnx", type=Path, default=None, help="Optional neural pill segmenter ONNX (e.g. pill_segmenter_160.onnx)")
    pills_p.add_argument("--no-crop", action="store_true")
    pills_p.add_argument("--compare-no-crop", action="store_true", help="Also benchmark without cropping")
    pills_p.add_argument("--threshold", type=float, default=DEFAULT_THRESHOLD)
    pills_p.add_argument("--min-margin", type=float, default=DEFAULT_MIN_MARGIN)
    pills_p.add_argument("--color-weight", type=float, default=DEFAULT_COLOR_WEIGHT)
    pills_p.add_argument("--markdown-out", type=Path, help="Optional path to save Markdown report")
    pills_p.set_defaults(run=_cmd_pills)

    labels_p = subs.add_parser("labels", help="Evaluate label OCR against a JSON manifest")
    labels_p.add_argument("--manifest", type=Path, required=True)
    labels_p.add_argument("--languages", default="en")
    labels_p.add_argument("--gpu", action="store_true")
    labels_p.add_argument("--no-auto-rotate", action="store_true")
    labels_p.add_argument("--try-all-rotations", action="store_true")
    labels_p.add_argument("--enhance", action="store_true")
    labels_p.set_defaults(run=_cmd_labels)

    args = parser.parse_args(argv)
    return int(args.run(args))


if __name__ == "__main__":
    raise SystemExit(main())
