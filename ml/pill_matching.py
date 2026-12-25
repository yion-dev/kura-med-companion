#!/usr/bin/env python3
"""Compare pill photos with cropped MobileNetV3 embeddings + Lab color histograms.

Examples:
    python pill_matching.py enroll --name vitamin_a photos/vitamin_a/
    python pill_matching.py match photos/new_photo.jpg
    python pill_matching.py list
"""

from __future__ import annotations

import argparse
import json
import math
import re
import sys
from pathlib import Path
from typing import Any, Iterable, Sequence

import numpy as np
from PIL import Image

from image_utils import (
    IMAGE_EXTENSIONS,
    NEUTRAL_BG_RGB,
    assess_image_quality,
    crop_pill_full,
    extract_color_histogram,
    load_image,
)

DEFAULT_GALLERY = Path(__file__).resolve().parent / "gallery"
DEFAULT_THRESHOLD = 0.54
DEFAULT_SINGLE_PILL_THRESHOLD = 0.62
DEFAULT_SINGLE_PILL_MIN_COLOR = 0.65
DEFAULT_MIN_MATCH_NEURAL = 0.42
DEFAULT_SINGLE_PILL_MIN_NEURAL = 0.50
DEFAULT_MIN_MATCH_COLOR = 0.42
DEFAULT_MIN_MATCH_SHAPE = 0.74
DEFAULT_SHAPE_DAMPEN_START = 0.80
DEFAULT_MIN_MARGIN = 0.05
DEFAULT_COLOR_WEIGHT = 0.20
DEFAULT_SHAPE_WEIGHT = 0.10

DISCLAIMER = (
    "Similarity is an experimental visual score, not pill identification or proof of a safe dose. "
    "Always verify medication against original packaging or pharmacist instructions."
)

_SAFE_SLUG_RE = re.compile(r"[^a-zA-Z0-9_-]+")


def sanitize_name(name: str) -> str:
    """Convert a user-supplied pill label into a safe gallery filename slug."""
    cleaned = name.strip()
    if not cleaned:
        raise ValueError("Pill --name must not be empty.")
    if "/" in cleaned or "\\" in cleaned or ".." in cleaned:
        raise ValueError(f"Invalid --name {name!r}: must not contain path separators or '..'.")
    slug = _SAFE_SLUG_RE.sub("_", cleaned).strip("._-").lower()
    if not slug:
        raise ValueError(f"Invalid --name {name!r}: must include letters or digits.")
    return slug


def collect_image_files(paths: Iterable[str | Path]) -> list[Path]:
    """Expand files and directories into a sorted, deduplicated list of image paths."""
    collected: list[Path] = []
    seen: set[Path] = set()
    missing: list[Path] = []

    for item in paths:
        path = Path(item)
        if not path.exists():
            missing.append(path)
            continue
        if path.is_dir():
            for candidate in sorted(path.rglob("*")):
                if candidate.is_file() and candidate.suffix.lower() in IMAGE_EXTENSIONS:
                    resolved = candidate.resolve()
                    if resolved not in seen:
                        seen.add(resolved)
                        collected.append(candidate)
        elif path.is_file() and path.suffix.lower() in IMAGE_EXTENSIONS:
            resolved = path.resolve()
            if resolved not in seen:
                seen.add(resolved)
                collected.append(path)

    if missing:
        missing_str = ", ".join(str(p) for p in missing)
        raise FileNotFoundError(f"Path(s) not found: {missing_str}")
    return collected


def _load_torch_and_model(checkpoint_path: Path | None = None):
    try:
        import torch
        from torchvision import transforms
        from torchvision.models import MobileNet_V3_Large_Weights, mobilenet_v3_large
    except ImportError as exc:
        raise SystemExit("PyTorch/torchvision missing. Run: ./setup.sh") from exc

    if checkpoint_path is not None:
        if not checkpoint_path.is_file():
            raise FileNotFoundError(f"Checkpoint not found: {checkpoint_path}")
        from train_pill_embedder import load_backbone_from_checkpoint

        model, meta = load_backbone_from_checkpoint(checkpoint_path)
        raw_size = meta.get("image_size")
        image_size = int(raw_size) if raw_size else 224
        model.eval()
        resize_to = int(round(image_size * 232.0 / 224.0))
        tf = transforms.Compose(
            [
                transforms.Resize(resize_to, interpolation=transforms.InterpolationMode.BILINEAR),
                transforms.CenterCrop(image_size),
                transforms.ToTensor(),
                transforms.Normalize(mean=(0.485, 0.456, 0.406), std=(0.229, 0.224, 0.225)),
            ]
        )
        return torch, model, tf

    weights = MobileNet_V3_Large_Weights.DEFAULT
    model = mobilenet_v3_large(weights=weights)
    model.classifier = torch.nn.Identity()
    model.eval()
    return torch, model, weights.transforms()


def decide_match(
    results: Sequence[dict[str, Any]],
    *,
    threshold: float = DEFAULT_THRESHOLD,
    single_pill_threshold: float = DEFAULT_SINGLE_PILL_THRESHOLD,
    min_margin: float = DEFAULT_MIN_MARGIN,
    min_match_neural: float = DEFAULT_MIN_MATCH_NEURAL,
    single_pill_min_neural: float = DEFAULT_SINGLE_PILL_MIN_NEURAL,
    min_match_color: float = DEFAULT_MIN_MATCH_COLOR,
    single_pill_min_color: float = DEFAULT_SINGLE_PILL_MIN_COLOR,
    min_match_shape: float = DEFAULT_MIN_MATCH_SHAPE,
) -> tuple[str, str | None, float | None]:
    """Single-source-of-truth match decision rule aligned with Android PillMatcher.decideMatch."""
    if not results:
        return "no_match", None, None

    top1 = results[0]["similarity"]
    top1_emb = results[0].get("embedding_similarity")
    top1_color = results[0].get("color_similarity")
    top1_shape = results[0].get("shape_similarity")
    margin = round(top1 - results[1]["similarity"], 4) if len(results) > 1 else None

    if top1 < threshold or (top1_emb is not None and top1_emb < min_match_neural):
        return "no_match", None, margin
    if (
        (top1_shape is not None and top1_shape < min_match_shape)
        or (top1_color is not None and top1_color < min_match_color)
    ):
        return "uncertain", None, margin
    if len(results) == 1 and (
        top1 < max(threshold, single_pill_threshold)
        or (top1_emb is not None and top1_emb < single_pill_min_neural)
        or (top1_color is not None and top1_color < single_pill_min_color)
    ):
        return "uncertain", None, margin
    if margin is not None and margin < min_margin:
        return "uncertain", None, margin
    return "match", results[0]["name"], margin


class PillMatcher:
    """Extracts pill visual features and matches against a gallery of enrolled pills."""

    def __init__(
        self,
        model: Any = None,
        transform: Any = None,
        *,
        checkpoint: Path | None = None,
        secondary_checkpoint: Path | None = None,
        secondary_weight: float = 0.35,
        segmenter_onnx: Path | None = None,
        device: str = "cpu",
    ):
        import torch

        self.torch = torch
        self.checkpoint = checkpoint
        self.secondary_checkpoint = secondary_checkpoint
        self.secondary_weight = max(0.0, min(0.95, float(secondary_weight)))
        self.segmenter_onnx = segmenter_onnx
        if device == "auto":
            self.device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
        else:
            self.device = torch.device(device)

        if model is None or transform is None:
            _, loaded_model, loaded_transform = _load_torch_and_model(checkpoint)
            self.model = loaded_model
            self.transform = loaded_transform
        else:
            self.model = model
            self.transform = transform
        self.model = self.model.to(self.device)
        self.model.eval()

        self.secondary_model = None
        self.secondary_transform = None
        if secondary_checkpoint is not None:
            _, sec_model, sec_tf = _load_torch_and_model(secondary_checkpoint)
            self.secondary_model = sec_model.to(self.device).eval()
            self.secondary_transform = sec_tf

        self._seg_session = None
        if segmenter_onnx is not None:
            if not segmenter_onnx.is_file():
                raise FileNotFoundError(f"Segmenter ONNX not found: {segmenter_onnx}")
            import onnxruntime as ort

            self._seg_session = ort.InferenceSession(str(segmenter_onnx), providers=["CPUExecutionProvider"])

    def _crop_with_neural_segmenter(self, image: Image.Image) -> tuple[Image.Image, Image.Image, np.ndarray, dict[str, Any]] | None:
        if self._seg_session is None:
            return None
        w, h = image.size
        seg_size = 160
        resized = image.resize((seg_size, seg_size), Image.Resampling.BILINEAR)
        arr = np.asarray(resized, dtype=np.float32).transpose(2, 0, 1) / 255.0
        mean = np.array([0.485, 0.456, 0.406], dtype=np.float32)[:, None, None]
        std = np.array([0.229, 0.224, 0.225], dtype=np.float32)[:, None, None]
        prob = self._seg_session.run(["mask"], {"image": ((arr - mean) / std)[None, :, :, :]})[0][0, 0]
        mask_small = (prob >= 0.45).astype(np.uint8) * 255
        mask_full = np.asarray(Image.fromarray(mask_small, mode="L").resize((w, h), Image.Resampling.BILINEAR)) > 127
        ys, xs = np.where(mask_full)
        if xs.size < max(16, int(0.004 * w * h)):
            return None
        x0, x1 = int(xs.min()), int(xs.max()) + 1
        y0, y1 = int(ys.min()), int(ys.max()) + 1
        bw, bh = max(1, x1 - x0), max(1, y1 - y0)
        pts = np.stack([xs.astype(np.float32), ys.astype(np.float32)], axis=1)
        pts -= pts.mean(axis=0, keepdims=True)
        cov = (pts.T @ pts) / max(1, len(pts))
        eigvals = np.linalg.eigvalsh(cov)
        aspect_ratio = float(np.sqrt(max(eigvals[0], 1e-4) / max(eigvals[1], 1e-4)))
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
        info = {
            "cropped": True,
            "method": "neural_fpn_160",
            "bbox": [sx0, sy0, sx1, sy1],
            "area_ratio": round(float(bw * bh) / float(w * h), 4),
            "aspect_ratio": round(aspect_ratio, 4),
        }
        return unmasked, masked, fg_crop, info

    def extract_features(self, path: Path, *, crop: bool = True, mask_bg: bool = True) -> dict[str, Any]:
        image = load_image(path)
        quality = assess_image_quality(image)
        if crop:
            neural_res = self._crop_with_neural_segmenter(image)
            if neural_res is not None:
                unmasked_crop, masked_crop, fg_mask, crop_info = neural_res
            else:
                unmasked_crop, masked_crop, fg_mask, crop_info = crop_pill_full(image)
            neural_image = masked_crop if mask_bg else unmasked_crop
            color_image = unmasked_crop
        else:
            w, h = image.size
            neural_image = image
            color_image = image
            fg_mask = None
            crop_info = {
                "cropped": False,
                "method": "disabled",
                "bbox": [0, 0, w, h],
                "area_ratio": 1.0,
            }

        with self.torch.inference_mode():
            # 4-way rotation-invariant embedding (0/90/180/270 deg) matching Android OnnxPillEmbedder.
            rotated_imgs = [neural_image.rotate(deg, expand=False) for deg in (0, 90, 180, 270)]
            batch = self.torch.stack([self.transform(img) for img in rotated_imgs], dim=0).to(self.device)
            vecs = self.model(batch).float()
            vecs = self.torch.nn.functional.normalize(vecs, dim=1)
            vector = self.torch.nn.functional.normalize(vecs.mean(dim=0), dim=0).cpu()

            if self.secondary_model is not None and self.secondary_transform is not None:
                sec_batch = self.torch.stack([self.secondary_transform(img) for img in rotated_imgs], dim=0).to(self.device)
                sec_vecs = self.torch.nn.functional.normalize(self.secondary_model(sec_batch).float(), dim=1)
                sec_vec = self.torch.nn.functional.normalize(sec_vecs.mean(dim=0), dim=0).cpu()
                w_sec = self.secondary_weight
                w_pri = 1.0 - w_sec
                vector = self.torch.nn.functional.normalize(
                    self.torch.cat([math.sqrt(w_pri) * vector, math.sqrt(w_sec) * sec_vec], dim=0),
                    dim=0,
                )

        color_np = extract_color_histogram(color_image, foreground_mask=fg_mask)
        color_vec = self.torch.from_numpy(color_np).float()
        return {
            "embedding": vector,
            "color": color_vec,
            "aspect_ratio": float(crop_info.get("aspect_ratio", 1.0)),
            "crop": crop_info,
            "quality": quality,
        }

    def enroll(
        self,
        name: str,
        image_paths: Sequence[Path],
        gallery: Path,
        *,
        crop: bool = True,
        append: bool = False,
        overwrite: bool = False,
    ) -> dict[str, Any]:
        if append and overwrite:
            raise ValueError("Cannot use both --append and --overwrite.")
        if not image_paths:
            raise ValueError("No supported images found. Use JPG, PNG, WebP, or BMP.")

        slug = sanitize_name(name)
        target = gallery / f"{slug}.pt"
        if target.exists() and not (append or overwrite):
            raise FileExistsError(
                f"Pill {name!r} is already enrolled at {target}. "
                "Use --append to add photos or --overwrite to replace it."
            )

        # Validate all images first so partial failures never corrupt gallery state.
        features = [self.extract_features(path, crop=crop) for path in image_paths]
        new_vectors = self.torch.stack([f["embedding"] for f in features])
        new_colors = self.torch.stack([f["color"] for f in features])
        new_aspects = self.torch.tensor([f["aspect_ratio"] for f in features], dtype=self.torch.float32)
        new_sources = [str(p) for p in image_paths]
        cropped_count = sum(1 for f in features if f["crop"]["cropped"])

        if append and target.exists():
            existing = self.torch.load(target, map_location="cpu", weights_only=True)
            vectors = self.torch.cat([existing["vectors"].float(), new_vectors], dim=0)
            if "color_vectors" in existing and existing["color_vectors"] is not None:
                color_vectors = self.torch.cat(
                    [existing["color_vectors"].float(), new_colors], dim=0
                )
            else:
                color_vectors = None
            if "aspect_ratios" in existing and existing["aspect_ratios"] is not None:
                aspect_ratios = self.torch.cat(
                    [existing["aspect_ratios"].float(), new_aspects], dim=0
                )
            else:
                aspect_ratios = None
            sources = list(existing.get("sources", [])) + new_sources
            display_name = existing.get("name", name)
        else:
            vectors = new_vectors
            color_vectors = new_colors
            aspect_ratios = new_aspects
            sources = new_sources
            display_name = name

        gallery.mkdir(parents=True, exist_ok=True)
        payload = {
            "version": 3,
            "name": display_name,
            "slug": slug,
            "vectors": vectors,
            "color_vectors": color_vectors,
            "aspect_ratios": aspect_ratios,
            "sources": sources,
            "cropped": crop,
        }
        self.torch.save(payload, target)

        return {
            "name": display_name,
            "slug": slug,
            "added_images": len(image_paths),
            "total_images": int(vectors.shape[0]),
            "cropped_images": cropped_count,
            "target": str(target),
        }

    def match(
        self,
        image_path: Path,
        gallery: Path,
        *,
        top: int = 5,
        crop: bool = True,
        color_weight: float = DEFAULT_COLOR_WEIGHT,
        threshold: float = DEFAULT_THRESHOLD,
        single_pill_threshold: float = DEFAULT_SINGLE_PILL_THRESHOLD,
        min_margin: float = DEFAULT_MIN_MARGIN,
    ) -> dict[str, Any]:
        if not (0.0 <= color_weight <= 1.0):
            raise ValueError("color_weight must be between 0.0 and 1.0.")
        gallery_files = sorted(gallery.glob("*.pt"))
        if not gallery_files:
            raise FileNotFoundError(
                f"No enrolled pills in {gallery}. Enroll at least one pill first."
            )

        query = self.extract_features(image_path, crop=crop)
        query_emb = query["embedding"]
        query_color = query["color"]
        query_aspect = query["aspect_ratio"]

        results: list[dict[str, Any]] = []
        for file in gallery_files:
            data = self.torch.load(file, map_location="cpu", weights_only=True)
            refs = self.torch.nn.functional.normalize(data["vectors"].float(), dim=1)
            emb_sims = refs @ query_emb

            ref_colors = data.get("color_vectors")
            ref_aspects = data.get("aspect_ratios")
            if ref_colors is not None and color_weight > 0.0:
                ref_colors = self.torch.nn.functional.normalize(ref_colors.float(), dim=1)
                color_sims = ref_colors @ query_color
                if ref_aspects is not None:
                    shape_sims = (1.0 - (ref_aspects.float() - query_aspect).abs()).clamp(0.0, 1.0)
                    shape_w = DEFAULT_SHAPE_WEIGHT
                else:
                    shape_sims = self.torch.ones_like(color_sims)
                    shape_w = 0.0
                emb_w = max(0.0, 1.0 - color_weight - shape_w)
                combined = emb_w * emb_sims + color_weight * color_sims + shape_w * shape_sims
                # Conflict dampening matching Android PillMatcher.combineNeuralScore
                color_damp = self.torch.where(
                    color_sims < DEFAULT_MIN_MATCH_COLOR,
                    0.72 + 0.28 * (color_sims / DEFAULT_MIN_MATCH_COLOR),
                    self.torch.ones_like(color_sims),
                )
                shape_t = (shape_sims / DEFAULT_SHAPE_DAMPEN_START).clamp(0.0, 1.0)
                shape_damp = self.torch.where(
                    shape_sims < DEFAULT_SHAPE_DAMPEN_START,
                    0.48 + 0.52 * shape_t * shape_t,
                    self.torch.ones_like(shape_sims),
                )
                combined = (combined * color_damp * shape_damp).clamp(0.0, 1.0)
                order = self.torch.argsort(combined, descending=True)
                best_idx = int(order[0])
                if int(order.numel()) >= 2:
                    second_idx = int(order[1])
                    agg_sim = 0.70 * float(combined[best_idx]) + 0.30 * float(combined[second_idx])
                    agg_color = 0.70 * float(color_sims[best_idx]) + 0.30 * float(color_sims[second_idx])
                    agg_shape = 0.70 * float(shape_sims[best_idx]) + 0.30 * float(shape_sims[second_idx])
                else:
                    agg_sim = float(combined[best_idx])
                    agg_color = float(color_sims[best_idx])
                    agg_shape = float(shape_sims[best_idx])
                row = {
                    "name": data["name"],
                    "similarity": round(agg_sim, 4),
                    "mean_similarity": round(float(combined.mean()), 4),
                    "embedding_similarity": round(float(emb_sims[best_idx]), 4),
                    "color_similarity": round(agg_color, 4),
                    "shape_similarity": round(agg_shape, 4),
                    "enrolled_views": int(refs.shape[0]),
                }
            else:
                order = self.torch.argsort(emb_sims, descending=True)
                best_idx = int(order[0])
                agg_sim = (
                    0.70 * float(emb_sims[best_idx]) + 0.30 * float(emb_sims[int(order[1])])
                    if int(order.numel()) >= 2
                    else float(emb_sims[best_idx])
                )
                row = {
                    "name": data["name"],
                    "similarity": round(agg_sim, 4),
                    "mean_similarity": round(float(emb_sims.mean()), 4),
                    "embedding_similarity": round(float(emb_sims[best_idx]), 4),
                    "color_similarity": None,
                    "enrolled_views": int(refs.shape[0]),
                }
            results.append(row)

        results.sort(key=lambda r: r["similarity"], reverse=True)
        status, predicted_name, margin = decide_match(
            results,
            threshold=threshold,
            single_pill_threshold=single_pill_threshold,
            min_margin=min_margin,
        )

        return {
            "image": str(image_path),
            "status": status,
            "predicted_name": predicted_name,
            "margin": margin,
            "thresholds": {
                "similarity": threshold,
                "single_pill_similarity": single_pill_threshold,
                "min_margin": min_margin,
                "color_weight": color_weight,
            },
            "crop": query["crop"],
            "quality": query["quality"],
            "nearest": results[: max(1, top)],
            "disclaimer": DISCLAIMER,
        }


def list_gallery(gallery: Path) -> list[dict[str, Any]]:
    import torch

    if not gallery.exists():
        return []
    entries: list[dict[str, Any]] = []
    for file in sorted(gallery.glob("*.pt")):
        data = torch.load(file, map_location="cpu", weights_only=True)
        vectors = data["vectors"]
        entries.append(
            {
                "name": data.get("name", file.stem),
                "slug": data.get("slug", file.stem),
                "views": int(vectors.shape[0]),
                "has_color": data.get("color_vectors") is not None,
                "file": str(file),
            }
        )
    return entries


def remove_from_gallery(name: str, gallery: Path) -> Path:
    slug = sanitize_name(name)
    target = gallery / f"{slug}.pt"
    if not target.is_file():
        raise FileNotFoundError(f"No enrolled pill found for {name!r} at {target}")
    target.unlink()
    return target


def _cmd_enroll(args: argparse.Namespace) -> int:
    try:
        sanitize_name(args.name)
        files = collect_image_files(args.images)
    except (ValueError, FileNotFoundError) as exc:
        raise SystemExit(str(exc)) from exc
    if not files:
        raise SystemExit("No supported images found. Use JPG, PNG, WebP, or BMP.")

    matcher = PillMatcher(
        checkpoint=getattr(args, "checkpoint", None),
        secondary_checkpoint=getattr(args, "secondary_checkpoint", None),
        secondary_weight=getattr(args, "secondary_weight", 0.35),
        segmenter_onnx=getattr(args, "segmenter_onnx", None),
    )
    try:
        summary = matcher.enroll(
            args.name,
            files,
            args.gallery,
            crop=not args.no_crop,
            append=args.append,
            overwrite=args.overwrite,
        )
    except (ValueError, FileExistsError, FileNotFoundError) as exc:
        raise SystemExit(str(exc)) from exc

    print(
        f"Enrolled {summary['name']}: added {summary['added_images']} image(s) "
        f"(total {summary['total_images']}, cropped {summary['cropped_images']}/{summary['added_images']}) "
        f"-> {summary['target']}"
    )
    return 0


def _cmd_match(args: argparse.Namespace) -> int:
    if not args.image.is_file():
        raise SystemExit(f"Image not found: {args.image}")
    if not list(args.gallery.glob("*.pt")):
        raise SystemExit(f"No enrolled pills in {args.gallery}. Enroll at least one first.")
    try:
        load_image(args.image)
    except (FileNotFoundError, ValueError) as exc:
        raise SystemExit(str(exc)) from exc

    matcher = PillMatcher(
        checkpoint=getattr(args, "checkpoint", None),
        secondary_checkpoint=getattr(args, "secondary_checkpoint", None),
        secondary_weight=getattr(args, "secondary_weight", 0.35),
        segmenter_onnx=getattr(args, "segmenter_onnx", None),
    )
    try:
        result = matcher.match(
            args.image,
            args.gallery,
            top=args.top,
            crop=not args.no_crop,
            color_weight=args.color_weight,
            threshold=args.threshold,
            min_margin=args.min_margin,
        )
    except (ValueError, FileNotFoundError) as exc:
        raise SystemExit(str(exc)) from exc

    print(json.dumps(result, indent=2, ensure_ascii=False))
    for warning in result["quality"]["warnings"]:
        print(f"[Quality warning] {warning}", file=sys.stderr)
    print(DISCLAIMER, file=sys.stderr)
    return 0


def _cmd_list(args: argparse.Namespace) -> int:
    entries = list_gallery(args.gallery)
    if args.json:
        print(json.dumps({"gallery": str(args.gallery), "pills": entries}, indent=2))
        return 0
    if not entries:
        print(f"No enrolled pills in {args.gallery}.")
        return 0
    for entry in entries:
        color_tag = "emb+color" if entry["has_color"] else "emb-only"
        print(f"- {entry['name']} ({entry['views']} view(s), {color_tag}) [{entry['slug']}.pt]")
    return 0


def _cmd_remove(args: argparse.Namespace) -> int:
    try:
        removed = remove_from_gallery(args.name, args.gallery)
    except (ValueError, FileNotFoundError) as exc:
        raise SystemExit(str(exc)) from exc
    print(f"Removed {args.name}: deleted {removed}")
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    subs = parser.add_subparsers(dest="command", required=True)

    enroll_parser = subs.add_parser("enroll", help="Create or update an embedding gallery entry")
    enroll_parser.add_argument("--name", required=True, help="User-chosen label, e.g. vitamin_c")
    enroll_parser.add_argument("images", nargs="+", help="Image files and/or folders")
    enroll_parser.add_argument("--gallery", type=Path, default=DEFAULT_GALLERY)
    enroll_parser.add_argument("--append", action="store_true", help="Append photos to an existing pill")
    enroll_parser.add_argument("--overwrite", action="store_true", help="Overwrite an existing pill entry")
    enroll_parser.add_argument(
        "--checkpoint",
        type=Path,
        default=None,
        help="Optional fine-tuned MobileNetV3 .pt checkpoint (defaults to ImageNet baseline)",
    )
    enroll_parser.add_argument("--secondary-checkpoint", type=Path, default=None, help="Optional secondary ensemble checkpoint (e.g. ConvNeXt v6)")
    enroll_parser.add_argument("--secondary-weight", type=float, default=0.35, help="Secondary ensemble weight (default: 0.35 matching Android 65/35)")
    enroll_parser.add_argument("--segmenter-onnx", type=Path, default=None, help="Optional neural pill segmenter ONNX (e.g. pill_segmenter_160.onnx)")
    enroll_parser.add_argument(
        "--no-crop",
        action="store_true",
        help="Disable automatic pill foreground cropping before embedding",
    )
    enroll_parser.set_defaults(run=_cmd_enroll)

    match_parser = subs.add_parser("match", help="Compare a photo against enrolled examples")
    match_parser.add_argument("image", type=Path)
    match_parser.add_argument("--gallery", type=Path, default=DEFAULT_GALLERY)
    match_parser.add_argument("--top", type=int, default=5)
    match_parser.add_argument(
        "--checkpoint",
        type=Path,
        default=None,
        help="Optional fine-tuned MobileNetV3 .pt checkpoint (must match enrollment checkpoint)",
    )
    match_parser.add_argument("--secondary-checkpoint", type=Path, default=None, help="Optional secondary ensemble checkpoint (must match enrollment)")
    match_parser.add_argument("--secondary-weight", type=float, default=0.35, help="Secondary ensemble weight (default: 0.35 matching Android 65/35)")
    match_parser.add_argument("--segmenter-onnx", type=Path, default=None, help="Optional neural pill segmenter ONNX (e.g. pill_segmenter_160.onnx)")
    match_parser.add_argument(
        "--no-crop",
        action="store_true",
        help="Disable automatic pill foreground cropping before embedding",
    )
    match_parser.add_argument(
        "--threshold",
        type=float,
        default=DEFAULT_THRESHOLD,
        help=f"Minimum combined similarity to accept a match (default: {DEFAULT_THRESHOLD})",
    )
    match_parser.add_argument(
        "--min-margin",
        type=float,
        default=DEFAULT_MIN_MARGIN,
        help=f"Minimum gap between top-1 and top-2 to avoid 'uncertain' (default: {DEFAULT_MIN_MARGIN})",
    )
    match_parser.add_argument(
        "--color-weight",
        type=float,
        default=DEFAULT_COLOR_WEIGHT,
        help=f"Weight on center Lab color similarity vs MobileNetV3 embedding (default: {DEFAULT_COLOR_WEIGHT})",
    )
    match_parser.set_defaults(run=_cmd_match)

    list_parser = subs.add_parser("list", help="List enrolled pills in the gallery")
    list_parser.add_argument("--gallery", type=Path, default=DEFAULT_GALLERY)
    list_parser.add_argument("--json", action="store_true", help="Print gallery entries as JSON")
    list_parser.set_defaults(run=_cmd_list)

    remove_parser = subs.add_parser("remove", help="Remove an enrolled pill from the gallery")
    remove_parser.add_argument("--name", required=True, help="Label of the enrolled pill to remove")
    remove_parser.add_argument("--gallery", type=Path, default=DEFAULT_GALLERY)
    remove_parser.set_defaults(run=_cmd_remove)

    args = parser.parse_args(argv)
    return int(args.run(args))


if __name__ == "__main__":
    raise SystemExit(main())
