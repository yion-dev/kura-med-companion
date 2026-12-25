#!/usr/bin/env python3
"""Run OCR on a medicine label photo using EasyOCR (English by default)."""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path
from typing import Any

import cv2
import numpy as np
from PIL import Image

from image_utils import assess_image_quality, load_image

DISCLAIMER = (
    "Review every result against the original package. "
    "OCR is an experimental aid, not a dosing or medication instruction."
)

DOSAGE_RE = re.compile(
    r"\b\d+(?:\.\d+)?\s*(?:mg|mcg|ug|µg|g|ml|mL|iu|IU|%)\b",
    re.IGNORECASE,
)
FREQUENCY_RE = re.compile(
    r"\b(?:"
    r"once|twice|three\s+times|four\s+times|"
    r"every\s+\d+(?:\s*(?:to|-)\s*\d+)?\s*(?:hours?|hrs?|days?|weeks?)|"
    r"take\s+\d+(?:\s*(?:to|-)\s*\d+)?\s*(?:tablets?|capsules?|pills?|drops?|teaspoons?|ml|mL)|"
    r"daily|at\s+bedtime|before\s+meals?|after\s+meals?|with\s+food|as\s+needed"
    r")\b",
    re.IGNORECASE,
)
EXP_LOT_RE = re.compile(
    r"\b(?:exp(?:iry|iration)?|use\s+by|lot|batch)\s*[:#.-]?\s*[A-Z0-9/-]{3,}\b",
    re.IGNORECASE,
)


def parse_languages(languages: str) -> list[str]:
    parsed = [code.strip() for code in languages.split(",") if code.strip()]
    if not parsed:
        raise ValueError("At least one EasyOCR language code must be specified (e.g. 'en').")
    return parsed


def enhance_for_ocr(bgr: np.ndarray) -> np.ndarray:
    """Apply CLAHE on luminance to improve low-contrast or glare-affected label text."""
    lab = cv2.cvtColor(bgr, cv2.COLOR_BGR2LAB)
    l_ch, a_ch, b_ch = cv2.split(lab)
    clahe = cv2.createCLAHE(clipLimit=2.2, tileGridSize=(8, 8))
    l_eq = clahe.apply(l_ch)
    merged = cv2.merge([l_eq, a_ch, b_ch])
    return cv2.cvtColor(merged, cv2.COLOR_LAB2BGR)


def rotate_bgr(bgr: np.ndarray, angle: int) -> np.ndarray:
    if angle == 0:
        return bgr
    if angle == 90:
        return cv2.rotate(bgr, cv2.ROTATE_90_CLOCKWISE)
    if angle == 180:
        return cv2.rotate(bgr, cv2.ROTATE_180)
    if angle == 270:
        return cv2.rotate(bgr, cv2.ROTATE_90_COUNTERCLOCKWISE)
    raise ValueError(f"Unsupported rotation angle: {angle}")


def _normalize_bbox(raw_bbox: Any) -> list[int]:
    xs = [float(pt[0]) for pt in raw_bbox]
    ys = [float(pt[1]) for pt in raw_bbox]
    return [int(round(min(xs))), int(round(min(ys))), int(round(max(xs))), int(round(max(ys)))]


def _format_ocr_lines(raw_lines: list[Any], min_confidence: float = 0.0) -> list[dict[str, Any]]:
    records: list[dict[str, Any]] = []
    for raw_bbox, text, confidence in raw_lines:
        clean_text = str(text).strip()
        conf = float(confidence)
        if not clean_text or conf < min_confidence:
            continue
        bbox = _normalize_bbox(raw_bbox)
        records.append(
            {
                "text": clean_text,
                "confidence": round(conf, 4),
                "bbox": bbox,
            }
        )

    # Sort into natural reading order (top-to-bottom, left-to-right within a line band).
    if records:
        heights = [max(1, r["bbox"][3] - r["bbox"][1]) for r in records]
        band = max(12.0, float(np.median(heights)) * 0.6)
        records.sort(key=lambda r: (int(r["bbox"][1] / band), r["bbox"][0]))
    return records


def _orientation_score(records: list[dict[str, Any]]) -> float:
    """Confidence-weighted character score to pick the upright label orientation."""
    score = 0.0
    for row in records:
        alnum_count = sum(ch.isalnum() for ch in row["text"])
        if alnum_count == 0:
            continue
        score += (row["confidence"] ** 1.5) * min(alnum_count, 32)
    return score


def _is_confident_upright(records: list[dict[str, Any]]) -> bool:
    if len(records) < 2:
        return False
    alnum = sum(sum(ch.isalnum() for ch in r["text"]) for r in records)
    mean_conf = float(np.mean([r["confidence"] for r in records]))
    return alnum >= 10 and mean_conf >= 0.65


def extract_label_hints(records: list[dict[str, Any]]) -> dict[str, list[str]]:
    """Extract unverified dosage, frequency, and expiry/lot pattern hints from OCR text."""
    full_text = " ".join(r["text"] for r in records)

    def unique_matches(pattern: re.Pattern[str]) -> list[str]:
        seen: set[str] = set()
        out: list[str] = []
        for match in pattern.finditer(full_text):
            val = re.sub(r"\s+", " ", match.group(0)).strip()
            key = val.lower()
            if key not in seen:
                seen.add(key)
                out.append(val)
        return out

    return {
        "dosages": unique_matches(DOSAGE_RE),
        "timing_or_frequency": unique_matches(FREQUENCY_RE),
        "expiry_or_lot": unique_matches(EXP_LOT_RE),
    }


def create_reader(languages: list[str], gpu: bool = False):
    try:
        import easyocr
    except ImportError as exc:
        raise SystemExit("EasyOCR is missing. Run: ./setup.sh") from exc
    return easyocr.Reader(languages, gpu=gpu)


def read_label(
    image_path: Path,
    reader: Any,
    *,
    auto_rotate: bool = True,
    try_all_rotations: bool = False,
    enhance: bool = False,
    min_confidence: float = 0.0,
) -> dict[str, Any]:
    """Run OCR on a medicine label image and return structured results."""
    image: Image.Image = load_image(image_path)
    quality = assess_image_quality(image)

    bgr = cv2.cvtColor(np.asarray(image), cv2.COLOR_RGB2BGR)
    if enhance:
        bgr = enhance_for_ocr(bgr)

    angles = [0, 90, 180, 270] if (auto_rotate or try_all_rotations) else [0]
    best_angle = 0
    best_records: list[dict[str, Any]] = []
    best_score = -1.0

    for angle in angles:
        rotated = rotate_bgr(bgr, angle)
        raw_lines = reader.readtext(rotated, detail=1, paragraph=False)
        records = _format_ocr_lines(raw_lines, min_confidence=min_confidence)
        score = _orientation_score(records)
        if score > best_score:
            best_score = score
            best_angle = angle
            best_records = records
        if angle == 0 and not try_all_rotations and _is_confident_upright(records):
            break

    mean_confidence = (
        round(float(np.mean([r["confidence"] for r in best_records])), 4) if best_records else 0.0
    )

    return {
        "image": str(image_path),
        "rotation_degrees": best_angle,
        "enhanced": enhance,
        "quality": quality,
        "mean_confidence": mean_confidence,
        "lines": best_records,
        "full_text": "\n".join(r["text"] for r in best_records),
        "unverified_hints": extract_label_hints(best_records),
        "disclaimer": DISCLAIMER,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("image", type=Path, help="Path to a label photo")
    parser.add_argument(
        "--languages",
        default="en",
        help="Comma-separated EasyOCR language codes (default: en)",
    )
    parser.add_argument("--json", action="store_true", help="Print structured JSON to stdout")
    parser.add_argument("--gpu", action="store_true", help="Use a compatible NVIDIA GPU")
    parser.add_argument(
        "--no-auto-rotate",
        action="store_true",
        help="Only run OCR on the EXIF-oriented image without checking 90/180/270 rotations",
    )
    parser.add_argument(
        "--try-all-rotations",
        action="store_true",
        help="Always test all 4 orientations (0/90/180/270) and pick the highest-scoring one",
    )
    parser.add_argument(
        "--enhance",
        action="store_true",
        help="Apply local contrast enhancement (CLAHE) before OCR",
    )
    parser.add_argument(
        "--min-confidence",
        type=float,
        default=0.0,
        help="Drop OCR lines below this confidence threshold (0.0 to 1.0)",
    )
    args = parser.parse_args(argv)

    if not args.image.is_file():
        parser.error(f"Image not found: {args.image}")
    if not (0.0 <= args.min_confidence <= 1.0):
        parser.error("--min-confidence must be between 0.0 and 1.0")
    try:
        languages = parse_languages(args.languages)
    except ValueError as exc:
        parser.error(str(exc))

    # Validate image readability before paying the EasyOCR model load cost.
    try:
        load_image(args.image)
    except (FileNotFoundError, ValueError) as exc:
        raise SystemExit(str(exc)) from exc

    reader = create_reader(languages, gpu=args.gpu)
    result = read_label(
        args.image,
        reader,
        auto_rotate=not args.no_auto_rotate,
        try_all_rotations=args.try_all_rotations,
        enhance=args.enhance,
        min_confidence=args.min_confidence,
    )

    if args.json:
        print(json.dumps(result, indent=2, ensure_ascii=False))
        print(DISCLAIMER, file=sys.stderr)
    else:
        for warning in result["quality"]["warnings"]:
            print(f"[Quality warning] {warning}", file=sys.stderr)
        if result["rotation_degrees"] != 0:
            print(f"[Auto-rotated {result['rotation_degrees']}° clockwise]", file=sys.stderr)
        if not result["lines"]:
            print("No text detected. Try a sharper, brighter, closer photo.")
        for row in result["lines"]:
            print(f"{row['text']}  [OCR confidence {row['confidence']:.0%}]")
        hints = result["unverified_hints"]
        if any(hints.values()):
            print("\nUnverified pattern hints:")
            if hints["dosages"]:
                print(f"  Dosages: {', '.join(hints['dosages'])}")
            if hints["timing_or_frequency"]:
                print(f"  Timing/frequency: {', '.join(hints['timing_or_frequency'])}")
            if hints["expiry_or_lot"]:
                print(f"  Expiry/lot: {', '.join(hints['expiry_or_lot'])}")
        print(f"\n{DISCLAIMER}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
