"""Shared image loading, quality assessment, and pill-cropping utilities."""

from __future__ import annotations

from pathlib import Path
from typing import Any

import cv2
import numpy as np
from PIL import Image, ImageOps, UnidentifiedImageError

IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}


def load_image(path: Path) -> Image.Image:
    """Open an image file, apply EXIF orientation, and convert to RGB."""
    if not path.is_file():
        raise FileNotFoundError(f"Image not found: {path}")
    try:
        with Image.open(path) as img:
            img = ImageOps.exif_transpose(img)
            return img.convert("RGB")
    except (OSError, UnidentifiedImageError) as exc:
        raise ValueError(f"Cannot read image {path}: {exc}") from exc


def assess_image_quality(image: Image.Image) -> dict[str, Any]:
    """Estimate blur, brightness, and glare to warn about capture issues.

    Normalized to 320px max side to match Android PillMatcher.assessQuality.
    """
    rgb = np.asarray(image)
    h, w = rgb.shape[:2]
    max_dim = max(h, w)
    if max_dim > 320:
        scale = 320.0 / max_dim
        rgb_small = cv2.resize(
            rgb,
            (max(3, int(round(w * scale))), max(3, int(round(h * scale)))),
            interpolation=cv2.INTER_AREA,
        )
    else:
        rgb_small = rgb

    gray = cv2.cvtColor(rgb_small, cv2.COLOR_RGB2GRAY)
    sharpness = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    brightness = float(gray.mean())
    glare_ratio = float((gray >= 248).mean())

    warnings: list[str] = []
    if sharpness < 35.0:
        warnings.append("Image appears blurry; hold the camera steady and refocus.")
    if brightness < 55.0:
        warnings.append("Image is dark; move to brighter lighting.")
    elif brightness > 230.0:
        warnings.append("Image is overexposed; reduce direct light.")
    if glare_ratio > 0.18:
        warnings.append("Strong glare detected; tilt the bottle or pill slightly.")

    return {
        "width": w,
        "height": h,
        "sharpness": round(sharpness, 2),
        "brightness": round(brightness, 2),
        "glare_ratio": round(glare_ratio, 4),
        "warnings": warnings,
    }


def _border_distance_mask(rgb: np.ndarray) -> np.ndarray:
    """Segment foreground objects whose CIE Lab color differs from the image border."""
    h, w = rgb.shape[:2]
    lab = cv2.cvtColor(rgb, cv2.COLOR_RGB2LAB).astype(np.float32)

    margin_y = max(2, int(round(h * 0.06)))
    margin_x = max(2, int(round(w * 0.06)))
    border_pixels = np.concatenate(
        [
            lab[:margin_y, :, :].reshape(-1, 3),
            lab[-margin_y:, :, :].reshape(-1, 3),
            lab[:, :margin_x, :].reshape(-1, 3),
            lab[:, -margin_x:, :].reshape(-1, 3),
        ],
        axis=0,
    )
    bg_median = np.median(border_pixels, axis=0)
    dist = np.linalg.norm(lab - bg_median, axis=2)

    max_dist = float(dist.max())
    if max_dist < 8.0:
        return np.zeros((h, w), dtype=np.uint8)

    dist_u8 = np.clip((dist / max_dist) * 255.0, 0, 255).astype(np.uint8)
    dist_blur = cv2.GaussianBlur(dist_u8, (5, 5), 0)
    otsu_thresh, mask = cv2.threshold(dist_blur, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)

    # Require a meaningful absolute Lab distance so flat backgrounds aren't split on noise.
    min_abs_dist = 14.0
    abs_mask = (dist >= min_abs_dist).astype(np.uint8) * 255
    if otsu_thresh < 20:
        mask = abs_mask
    else:
        mask = cv2.bitwise_and(mask, abs_mask)
    return mask


def _edge_foreground_mask(rgb: np.ndarray) -> np.ndarray:
    """Fallback segmentation using local gradients (useful for white-on-white pills)."""
    gray = cv2.cvtColor(rgb, cv2.COLOR_RGB2GRAY)
    blurred = cv2.GaussianBlur(gray, (5, 5), 0)
    edges = cv2.Canny(blurred, 35, 110)
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (9, 9))
    closed = cv2.morphologyEx(edges, cv2.MORPH_CLOSE, kernel, iterations=2)

    contours, _ = cv2.findContours(closed, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    mask = np.zeros_like(gray)
    if contours:
        cv2.drawContours(mask, contours, -1, 255, thickness=cv2.FILLED)
    return mask


def _contour_pca_aspect(cnt: np.ndarray, bw: int, bh: int) -> float:
    """Compute rotation-invariant aspect ratio from contour 2x2 covariance eigenvalues (matching Android)."""
    if len(cnt) >= 5:
        x, y, w, h = cv2.boundingRect(cnt)
        local = np.zeros((h, w), dtype=np.uint8)
        shifted = cnt - np.array([[[x, y]]], dtype=cnt.dtype)
        cv2.drawContours(local, [shifted], -1, 1, thickness=cv2.FILLED)
        ys, xs = np.nonzero(local)
        if xs.size >= 12:
            mx = float(xs.mean())
            my = float(ys.mean())
            dx = xs.astype(np.float64) - mx
            dy = ys.astype(np.float64) - my
            cxx = max(0.0, float((dx * dx).mean()))
            cyy = max(0.0, float((dy * dy).mean()))
            cxy = float((dx * dy).mean())
            trace = cxx + cyy
            disc = float(np.sqrt(max(0.0, (cxx - cyy) ** 2 + 4.0 * cxy * cxy)))
            lmax = max(1e-6, (trace + disc) * 0.5)
            lmin = max(1e-6, (trace - disc) * 0.5)
            return float(np.clip(np.sqrt(lmin / lmax), 0.15, 1.0))
    return float(min(bw, bh) / max(bw, bh)) if max(bw, bh) > 0 else 1.0


def _select_pill_contour(mask: np.ndarray) -> tuple[tuple[int, int, int, int] | None, float, float]:
    """Return ((x, y, w, h), score, pca_aspect) for the best pill-like foreground contour."""
    h, w = mask.shape[:2]
    img_area = float(h * w)
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5))
    cleaned = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, kernel, iterations=2)
    cleaned = cv2.morphologyEx(cleaned, cv2.MORPH_OPEN, kernel, iterations=1)

    contours, _ = cv2.findContours(cleaned, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    best_box: tuple[int, int, int, int] | None = None
    best_score = -1.0
    best_aspect = 1.0

    for cnt in contours:
        area = cv2.contourArea(cnt)
        area_ratio = area / img_area
        if area_ratio < 0.003 or area_ratio > 0.75:
            continue

        x, y, bw, bh = cv2.boundingRect(cnt)
        if bw < 8 or bh < 8:
            continue

        aspect = bw / float(bh)
        if aspect < 0.2 or aspect > 5.0:
            continue

        touches = int(x <= 2) + int(y <= 2) + int(x + bw >= w - 2) + int(y + bh >= h - 2)
        if touches >= 3:
            continue

        hull = cv2.convexHull(cnt)
        hull_area = cv2.contourArea(hull)
        if hull_area <= 0:
            continue
        solidity = area / hull_area
        if solidity < 0.60:
            continue

        # Prefer compact, solid, moderately sized objects near the middle without excluding off-center pills.
        cx = (x + bw / 2.0) / w
        cy = (y + bh / 2.0) / h
        center_dist = float(np.hypot(cx - 0.5, cy - 0.5))
        centrality = max(0.25, 1.0 - center_dist)
        size_weight = min(1.0, np.sqrt(area_ratio / 0.04))
        score = solidity * centrality * size_weight * (0.7 if touches > 0 else 1.0)

        if score > best_score:
            best_score = score
            best_box = (x, y, bw, bh)
            best_aspect = _contour_pca_aspect(cnt, bw, bh)

    return best_box, best_score, best_aspect


def crop_pill(image: Image.Image, pad_ratio: float = 0.22) -> tuple[Image.Image, dict[str, Any]]:
    """Locate the main pill-like foreground object and return a square padded crop.

    Falls back to the original image if no plausible pill contour is detected.
    """
    orig_w, orig_h = image.size
    rgb_full = np.asarray(image)

    max_side = max(orig_w, orig_h)
    if max_side > 512:
        scale = 512.0 / max_side
        work_w = max(1, int(round(orig_w * scale)))
        work_h = max(1, int(round(orig_h * scale)))
        rgb_work = cv2.resize(rgb_full, (work_w, work_h), interpolation=cv2.INTER_AREA)
    else:
        scale = 1.0
        work_w, work_h = orig_w, orig_h
        rgb_work = rgb_full

    box, score, pca_aspect = _select_pill_contour(_border_distance_mask(rgb_work))
    method = "lab_border"
    if box is None:
        box, score, pca_aspect = _select_pill_contour(_edge_foreground_mask(rgb_work))
        method = "edges"

    if box is None:
        return image, {
            "cropped": False,
            "method": "fallback_full_frame",
            "bbox": [0, 0, orig_w, orig_h],
            "area_ratio": 1.0,
            "aspect_ratio": 1.0,
        }

    x, y, bw, bh = box
    inv_scale = 1.0 / scale
    fx = x * inv_scale
    fy = y * inv_scale
    fbw = bw * inv_scale
    fbh = bh * inv_scale

    # Create a square crop centered on the pill so downstream 224x224 center-crops don't clip it.
    side = max(fbw, fbh) * (1.0 + 2.0 * pad_ratio)
    side = min(side, float(min(orig_w, orig_h)))
    cx = fx + fbw / 2.0
    cy = fy + fbh / 2.0

    x1 = int(round(cx - side / 2.0))
    y1 = int(round(cy - side / 2.0))
    x1 = max(0, min(x1, orig_w - max(1, int(round(side)))))
    y1 = max(0, min(y1, orig_h - max(1, int(round(side)))))
    x2 = min(orig_w, x1 + max(1, int(round(side))))
    y2 = min(orig_h, y1 + max(1, int(round(side))))

    area_ratio = (fbw * fbh) / float(orig_w * orig_h)
    cropped = image.crop((x1, y1, x2, y2))
    return cropped, {
        "cropped": True,
        "method": method,
        "score": round(float(score), 4),
        "bbox": [x1, y1, x2, y2],
        "area_ratio": round(float(area_ratio), 4),
        "aspect_ratio": round(float(pca_aspect), 4),
    }


NEUTRAL_BG_RGB = (124, 116, 104)


def crop_pill_full(
    image: Image.Image,
    pad_ratio: float = 0.22,
    output_size: int | None = None,
) -> tuple[Image.Image, Image.Image, np.ndarray | None, dict[str, Any]]:
    """Crop the pill and produce both unmasked and neutral-masked crops plus a 96x96 foreground mask.

    Matches Android PillMatcher.cropPillForeground + applyNeutralBackgroundMask so neural embeddings
    use the dilated neutral-gray background mask while Lab color histograms sample tight foreground pixels.
    """
    unmasked, info = crop_pill(image, pad_ratio=pad_ratio)
    masked = unmasked
    fg_mask_96: np.ndarray | None = None

    if info["cropped"]:
        rgb = np.asarray(unmasked)
        mask = _border_distance_mask(rgb)
        box, _, _ = _select_pill_contour(mask)
        if box is None:
            mask = _edge_foreground_mask(rgb)
            box, _, _ = _select_pill_contour(mask)
        if box is not None:
            kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (7, 7))
            closed = cv2.morphologyEx(mask, cv2.MORPH_CLOSE, kernel, iterations=2)
            tight_contours, _ = cv2.findContours(closed, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
            if tight_contours:
                largest_tight = max(tight_contours, key=cv2.contourArea)
                tight_filled = np.zeros_like(closed)
                cv2.drawContours(tight_filled, [largest_tight], -1, 255, thickness=cv2.FILLED)

                # Tight 96x96 foreground mask for Lab color histogram (matching Android fgCount >= 40).
                fg_small = cv2.resize(tight_filled, (96, 96), interpolation=cv2.INTER_NEAREST) > 0
                if int(fg_small.sum()) >= 40:
                    fg_mask_96 = fg_small

                # Dilated silhouette rim for neutral-gray neural input (keeps pill edge cues intact).
                dilated = cv2.dilate(tight_filled, kernel, iterations=1)
                out = np.full_like(rgb, NEUTRAL_BG_RGB, dtype=np.uint8)
                out[dilated > 0] = rgb[dilated > 0]
                masked = Image.fromarray(out)

    if output_size is not None:
        unmasked = unmasked.resize((output_size, output_size), Image.Resampling.BICUBIC)
        masked = masked.resize((output_size, output_size), Image.Resampling.BICUBIC)
    return unmasked, masked, fg_mask_96, info


def crop_pill_masked(
    image: Image.Image,
    pad_ratio: float = 0.22,
    output_size: int | None = 256,
) -> tuple[Image.Image, dict[str, Any]]:
    """Crop the pill and replace non-pill background with ImageNet-mean neutral gray (124, 116, 104).

    Matches Android PillMatcher.applyNeutralBackgroundMask so training images align with phone inference.
    """
    _, masked, _, info = crop_pill_full(image, pad_ratio=pad_ratio, output_size=output_size)
    return masked, info


def extract_color_histogram(
    image: Image.Image,
    bins: tuple[int, int, int] = (4, 6, 6),
    foreground_mask: np.ndarray | None = None,
) -> np.ndarray:
    """Compute an L2-normalized shadow-resistant 4x6x6 soft trilinear CIE Lab color histogram.

    Uses coarser L (4 bins) to tolerate room shadows while keeping 6x6 chromaticity sharp,
    sampling strictly foreground pill pixels when a valid 96x96 mask is available (matching Android).
    """
    size = 96
    resized = image.resize((size, size), Image.Resampling.BILINEAR)
    rgb_f32 = np.asarray(resized, dtype=np.float32) / 255.0
    lab = cv2.cvtColor(rgb_f32, cv2.COLOR_RGB2LAB)

    if (
        foreground_mask is not None
        and foreground_mask.shape == (size, size)
        and int(foreground_mask.sum()) >= 40
    ):
        mask = foreground_mask.astype(bool)
    else:
        yy, xx = np.ogrid[:size, :size]
        cx = cy = size / 2.0
        max_r = size * 0.34
        mask = ((xx - cx) ** 2 + (yy - cy) ** 2) <= (max_r**2)

    pts = lab[mask]
    bl_n, ba_n, bb_n = bins
    cl = np.clip((pts[:, 0] / 100.0) * (bl_n - 1), 0.0, bl_n - 1.0)
    ca = np.clip(((pts[:, 1] + 100.0) / 200.0) * (ba_n - 1), 0.0, ba_n - 1.0)
    cb = np.clip(((pts[:, 2] + 100.0) / 200.0) * (bb_n - 1), 0.0, bb_n - 1.0)

    l0 = np.floor(cl).astype(np.int32)
    a0 = np.floor(ca).astype(np.int32)
    b0 = np.floor(cb).astype(np.int32)
    l1 = np.minimum(bl_n - 1, l0 + 1)
    a1 = np.minimum(ba_n - 1, a0 + 1)
    b1 = np.minimum(bb_n - 1, b0 + 1)

    fl = cl - l0
    fa = ca - a0
    fb = cb - b0

    hist = np.zeros(bl_n * ba_n * bb_n, dtype=np.float32)
    for dl, wl in ((l0, 1.0 - fl), (l1, fl)):
        for da, wa in ((a0, 1.0 - fa), (a1, fa)):
            for db, wb in ((b0, 1.0 - fb), (b1, fb)):
                flat_idx = (dl * ba_n + da) * bb_n + db
                np.add.at(hist, flat_idx, (wl * wa * wb).astype(np.float32))

    norm = float(np.linalg.norm(hist))
    if norm > 0:
        hist /= norm
    return hist
