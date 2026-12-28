#!/usr/bin/env python3
"""Metric-learning trainer for Kura's on-device MobileNetV3-Large pill embedder.

Trains the exact MobileNetV3-Large (960-d L2-normalized embedding) backbone used by Android
OnnxPillEmbedder.kt using:
  - Sub-Center ArcFace loss (K=2 sub-centers/class so front & back pill sides don't conflict)
  - Batch-Hard Cosine Triplet loss with PK batch sampling (forces hard look-alike separation)
  - Pill-safe augmentations (360-deg rotation with neutral gray fill, strong lighting/shadow
    jitter, blur/scale jitter, and tiny hue shift so pill colors remain accurate)
  - Open-set validation every epoch on UNSEEN pill classes (Recall@1, ROC-AUC, Genuine-Impostor gap)

Checkpoints are 100% drop-in compatible with `export_android_model.py --checkpoint ...`
and `benchmark_backbones.py --checkpoint ...`.

Example:
  .venv/bin/python train_pill_embedder.py \
      --data-dir ./data/processed \
      --output-dir ./checkpoints/pill_v1 \
      --epochs 20 --p-classes 12 --k-views 3 --export-onnx
"""

from __future__ import annotations

import argparse
import json
import math
import random
import time
from collections import defaultdict
from pathlib import Path
from typing import Iterator

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F
from PIL import Image, ImageFilter
from torch.utils.data import DataLoader, Dataset, Sampler
from torchvision import transforms
from torchvision.models import MobileNet_V3_Large_Weights, mobilenet_v3_large

from image_utils import IMAGE_EXTENSIONS, NEUTRAL_BG_RGB

IMAGENET_MEAN = (0.485, 0.456, 0.406)
IMAGENET_STD = (0.229, 0.224, 0.225)


class ResidualGeM2d(nn.Module):
    """Hardswish-safe Residual Generalized Mean Pooling for MobileNetV3.

    Preserves standard global average pooling (including negative Hardswish activations)
    and adds a learnable residual spotlight on peak positive imprint/edge activations:
        out = avgpool(x) + alpha * (GeM(relu(x), p) - avgpool(relu(x)))
    Initialized at alpha=0 so warm-starting from an AvgPool checkpoint starts with zero degradation.
    """

    def __init__(self, p: float = 3.0, init_alpha: float = 0.0, eps: float = 1e-6) -> None:
        super().__init__()
        self.p = nn.Parameter(torch.tensor([p], dtype=torch.float32))
        self.alpha = nn.Parameter(torch.tensor([init_alpha], dtype=torch.float32))
        self.eps = eps

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        avg = F.adaptive_avg_pool2d(x, (1, 1))
        pos = F.relu(x)
        pos_avg = F.adaptive_avg_pool2d(pos, (1, 1))
        p = self.p.clamp(1.5, 5.0)
        # Cast to float32 for pow stability under CUDA AMP, then cast back to match input dtype.
        pos_f = pos.float().clamp(min=self.eps)
        gem = F.adaptive_avg_pool2d(pos_f.pow(p.float()), (1, 1)).pow(1.0 / p.float()).to(x.dtype)
        alpha = self.alpha.clamp(-0.25, 1.0).to(x.dtype)
        return avg + alpha * (gem - pos_avg)


def apply_pooling_head(model: nn.Module, pooling: str = "avg") -> nn.Module:
    if pooling == "res_gem":
        model.avgpool = ResidualGeM2d(p=3.0, init_alpha=0.0)
    elif pooling != "avg":
        raise ValueError(f"Unsupported pooling mode: {pooling!r} (expected 'avg' or 'res_gem')")
    return model


class TimmBNNeckBackbone(nn.Module):
    """Wraps a timm vision backbone with an optional BNNeck projection and Stage-3/4 multi-scale fusion."""

    def __init__(
        self,
        backbone_name: str,
        *,
        pretrained: bool = True,
        embed_dim: int = 512,
        drop_path_rate: float = 0.10,
        neck_dropout: float = 0.15,
        multiscale: bool = False,
        image_size: int | None = None,
    ) -> None:
        super().__init__()
        import timm

        self.backbone_name = backbone_name
        self.multiscale = multiscale
        create_kwargs: dict = {
            "pretrained": pretrained,
            "num_classes": 0,
            "drop_path_rate": drop_path_rate,
        }
        if image_size is not None and any(k in backbone_name.lower() for k in ("eva", "vit", "deit", "swin")):
            create_kwargs["img_size"] = int(image_size)
        self.encoder = timm.create_model(backbone_name, **create_kwargs)
        in_features = int(self.encoder.num_features)
        if embed_dim > 0:
            bn = nn.BatchNorm1d(embed_dim)
            # Standard BNNeck: zero-centered embeddings around the L2 hypersphere origin.
            nn.init.constant_(bn.bias, 0.0)
            bn.bias.requires_grad_(False)
            self.neck: nn.Module = nn.Sequential(
                nn.Dropout(p=neck_dropout),
                nn.Linear(in_features, embed_dim, bias=False),
                bn,
            )
            self.embedding_dim = embed_dim
        else:
            self.neck = nn.Identity()
            self.embedding_dim = in_features

        # Zero-initialized residual Stage-3 (18x18) imprint branch for ConvNeXt backbones.
        # Starts at exact identity when warm-starting from a single-scale checkpoint!
        if self.multiscale and hasattr(self.encoder, "stages") and len(self.encoder.stages) >= 4 and embed_dim > 0:
            stage3_ch = int(self.encoder.feature_info[-2]["num_chs"])
            self.stage3_norm: nn.Module | None = nn.LayerNorm(stage3_ch)
            self.stage3_proj: nn.Module | None = nn.Linear(stage3_ch, embed_dim, bias=False)
            nn.init.zeros_(self.stage3_proj.weight)
        else:
            self.multiscale = False
            self.stage3_norm = None
            self.stage3_proj = None

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        if self.multiscale and self.stage3_norm is not None and self.stage3_proj is not None:
            y = self.encoder.stem(x)
            y = self.encoder.stages[0](y)
            y = self.encoder.stages[1](y)
            f3_map = self.encoder.stages[2](y)
            f4_map = self.encoder.stages[3](f3_map)
            f4 = self.encoder.head(f4_map)
            f3 = self.stage3_norm(f3_map.mean(dim=(2, 3)))
            # neck = [Dropout, Linear, BatchNorm1d]
            z = self.neck[1](self.neck[0](f4)) + self.stage3_proj(f3)
            return self.neck[2](z)
        return self.neck(self.encoder(x))


class _SDPADinoAttention(nn.Module):
    """Drop-in SDPA replacement for DINOv2 Attention (deepcopy/EMA-safe, exact same state_dict keys)."""

    def __init__(self, orig_attn: nn.Module) -> None:
        super().__init__()
        self.num_heads = int(orig_attn.num_heads)
        self.qkv = orig_attn.qkv
        self.proj = orig_attn.proj
        self.proj_drop = orig_attn.proj_drop
        self.attn_drop_p = orig_attn.attn_drop.p if hasattr(orig_attn.attn_drop, "p") else float(orig_attn.attn_drop)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        b, n, c = x.shape
        qkv = self.qkv(x).reshape(b, n, 3, self.num_heads, c // self.num_heads).permute(2, 0, 3, 1, 4)
        out = F.scaled_dot_product_attention(
            qkv[0], qkv[1], qkv[2], dropout_p=self.attn_drop_p if self.training else 0.0
        )
        return self.proj_drop(self.proj(out.transpose(1, 2).reshape(b, n, c)))


class ResidualGeM1d(nn.Module):
    """Residual Generalized Mean Pooling over ViT patch tokens (ONNX-friendly, spotlights debossed imprints)."""

    def __init__(self, p: float = 3.0, init_alpha: float = 0.20, eps: float = 1e-6) -> None:
        super().__init__()
        self.p = nn.Parameter(torch.tensor([p], dtype=torch.float32))
        self.alpha = nn.Parameter(torch.tensor([init_alpha], dtype=torch.float32))
        self.eps = eps

    def forward(self, tokens: torch.Tensor) -> torch.Tensor:
        # tokens: [B, N_patches, C]
        avg = tokens.mean(dim=1)
        pos = F.relu(tokens)
        pos_avg = pos.mean(dim=1)
        p = self.p.clamp(1.5, 5.0)
        pos_f = pos.float().clamp(min=self.eps)
        gem = pos_f.pow(p.float()).mean(dim=1).pow(1.0 / p.float()).to(tokens.dtype)
        alpha = self.alpha.clamp(-0.25, 1.0).to(tokens.dtype)
        return avg + alpha * (gem - pos_avg)


class DinoV2BNNeckBackbone(nn.Module):
    """DINOv2 (standard or *_reg) Vision Transformer with [CLS + Patch-Pool] BNNeck and PyTorch SDPA."""

    def __init__(
        self,
        backbone_name: str = "dinov2_vits14",
        *,
        pretrained: bool = True,
        embed_dim: int = 512,
        neck_dropout: float = 0.15,
        unfreeze_blocks: int = 6,
        patch_pooling: str = "mean",
    ) -> None:
        super().__init__()
        self.backbone_name = backbone_name
        self.multiscale = False
        self.unfreeze_blocks = max(1, int(unfreeze_blocks))
        self.patch_pooling = patch_pooling

        hub_dir = Path.home() / ".cache" / "torch" / "hub" / "facebookresearch_dinov2_main"
        if hub_dir.is_dir():
            self.encoder = torch.hub.load(str(hub_dir), backbone_name, source="local", pretrained=pretrained)
        else:
            self.encoder = torch.hub.load("facebookresearch/dinov2", backbone_name, pretrained=pretrained)

        # Replace attention blocks with deepcopy/EMA-safe PyTorch 2.x SDPA.
        for blk in self.encoder.blocks:
            blk.attn = _SDPADinoAttention(blk.attn)

        self.patch_gem: nn.Module | None = ResidualGeM1d(p=3.0, init_alpha=0.20) if patch_pooling == "res_gem" else None

        in_features = int(self.encoder.embed_dim) * 2  # concat(CLS, pooled(patch_tokens))
        if embed_dim > 0:
            bn = nn.BatchNorm1d(embed_dim)
            nn.init.constant_(bn.bias, 0.0)
            bn.bias.requires_grad_(False)
            self.neck: nn.Module = nn.Sequential(
                nn.Dropout(p=neck_dropout),
                nn.Linear(in_features, embed_dim, bias=False),
                bn,
            )
            self.embedding_dim = embed_dim
        else:
            self.neck = nn.Identity()
            self.embedding_dim = in_features

    def set_encoder_trainable(self, trainable: bool) -> None:
        for p in self.encoder.parameters():
            p.requires_grad_(False)
        if not trainable:
            self.encoder.eval()
            return
        total_blocks = len(self.encoder.blocks)
        start_idx = max(0, total_blocks - self.unfreeze_blocks)
        self.encoder.eval()
        for blk in self.encoder.blocks[start_idx:]:
            blk.train()
            for p in blk.parameters():
                p.requires_grad_(True)
        self.encoder.norm.train()
        for p in self.encoder.norm.parameters():
            p.requires_grad_(True)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        feats = self.encoder.forward_features(x)
        cls_tok = feats["x_norm_clstoken"]
        patches = feats["x_norm_patchtokens"]
        patch_pooled = self.patch_gem(patches) if self.patch_gem is not None else patches.mean(dim=1)
        combined = torch.cat([cls_tok, patch_pooled], dim=1)
        return self.neck(combined)


class ModelEMA:
    """Exponential Moving Average of model weights (free +0.5-1.5% R@1 boost for ConvNeXt)."""

    def __init__(self, model: nn.Module, decay: float = 0.998) -> None:
        import copy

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


def load_backbone_from_checkpoint(checkpoint_path: Path) -> tuple[nn.Module, dict]:
    """Load any Kura pill embedder checkpoint (MobileNetV3-Large or timm BNNeck) into eval-ready nn.Module."""
    ckpt = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
    is_meta = isinstance(ckpt, dict) and "backbone_state_dict" in ckpt
    sd = ckpt["backbone_state_dict"] if is_meta else ckpt
    meta = ckpt if is_meta else {}
    backbone_name = str(meta.get("backbone", "mobilenet_v3_large"))
    pooling = str(meta.get("pooling", "avg"))
    embed_dim = int(meta.get("embed_dim", 960 if backbone_name == "mobilenet_v3_large" else 0))
    multiscale = bool(meta.get("multiscale", False))

    if backbone_name == "mobilenet_v3_large":
        model: nn.Module = mobilenet_v3_large(weights=None)
        model.classifier = nn.Identity()
        apply_pooling_head(model, pooling)
    elif backbone_name.startswith("dinov2_"):
        model = DinoV2BNNeckBackbone(
            backbone_name,
            pretrained=False,
            embed_dim=embed_dim or 512,
            neck_dropout=0.0,
            unfreeze_blocks=int(meta.get("unfreeze_blocks", 6)),
            patch_pooling=str(meta.get("patch_pooling", "mean")),
        )
    else:
        model = TimmBNNeckBackbone(
            backbone_name,
            pretrained=False,
            embed_dim=embed_dim,
            drop_path_rate=0.0,
            neck_dropout=0.0,
            multiscale=multiscale,
            image_size=int(meta["image_size"]) if "image_size" in meta else None,
        )
    model.load_state_dict(sd, strict=True)
    return model, meta


class PillFolderDataset(Dataset):
    """Lightweight image-folder dataset mapping pill class folders to integer IDs."""

    def __init__(self, root: Path, transform: transforms.Compose) -> None:
        self.root = root
        self.transform = transform
        self.samples: list[tuple[Path, int]] = []
        self.class_to_idx: dict[str, int] = {}
        self.idx_to_class: dict[int, str] = {}
        self.indices_by_class: dict[int, list[int]] = defaultdict(list)

        if not root.is_dir():
            raise FileNotFoundError(f"Dataset split directory not found: {root}")

        for cls_idx, cls_dir in enumerate(sorted(p for p in root.iterdir() if p.is_dir())):
            imgs = sorted(p for p in cls_dir.iterdir() if p.is_file() and p.suffix.lower() in IMAGE_EXTENSIONS)
            if not imgs:
                continue
            self.class_to_idx[cls_dir.name] = len(self.class_to_idx)
            mapped_idx = self.class_to_idx[cls_dir.name]
            self.idx_to_class[mapped_idx] = cls_dir.name
            for img_path in imgs:
                self.indices_by_class[mapped_idx].append(len(self.samples))
                self.samples.append((img_path, mapped_idx))

        if not self.samples:
            raise ValueError(f"No images found in {root}")

    @property
    def num_classes(self) -> int:
        return len(self.class_to_idx)

    def __len__(self) -> int:
        return len(self.samples)

    def __getitem__(self, index: int) -> tuple[torch.Tensor, int]:
        path, label = self.samples[index]
        with Image.open(path) as img:
            rgb = img.convert("RGB")
        return self.transform(rgb), label


class PKBatchSampler(Sampler[list[int]]):
    """Samples P distinct pill classes x K views per batch with optional domain-balanced sampling."""

    def __init__(
        self,
        indices_by_class: dict[int, list[int]],
        p_classes: int,
        k_views: int,
        steps_per_epoch: int,
        seed: int = 42,
        minority_classes: list[int] | None = None,
        minority_ratio: float = 0.0,
    ) -> None:
        self.indices_by_class = indices_by_class
        self.classes = sorted(indices_by_class.keys())
        self.p_classes = min(p_classes, len(self.classes))
        self.k_views = k_views
        self.steps_per_epoch = max(1, steps_per_epoch)
        self.seed = seed
        self.epoch = 0

        min_set = set(minority_classes or [])
        self.minority_classes = sorted(c for c in self.classes if c in min_set)
        self.majority_classes = sorted(c for c in self.classes if c not in min_set)
        self.minority_ratio = (
            max(0.0, min(0.8, minority_ratio))
            if (self.minority_classes and self.majority_classes and minority_ratio > 0.0)
            else 0.0
        )

    def __len__(self) -> int:
        return self.steps_per_epoch

    def __iter__(self) -> Iterator[list[int]]:
        rng = random.Random(self.seed + self.epoch)
        self.epoch += 1
        for _ in range(self.steps_per_epoch):
            if self.minority_ratio > 0.0:
                # Stochastic rounding achieves the exact target minority_ratio across steps.
                exact_min = self.p_classes * self.minority_ratio
                base_min = int(math.floor(exact_min))
                p_min = base_min + (1 if rng.random() < (exact_min - base_min) else 0)
                p_min = max(1, min(p_min, len(self.minority_classes), self.p_classes - 1))
                p_maj = min(self.p_classes - p_min, len(self.majority_classes))
                chosen_classes = rng.sample(self.minority_classes, p_min) + rng.sample(
                    self.majority_classes, p_maj
                )
            else:
                chosen_classes = rng.sample(self.classes, self.p_classes)
            batch: list[int] = []
            for c in chosen_classes:
                pool = self.indices_by_class[c]
                if len(pool) >= self.k_views:
                    batch.extend(rng.sample(pool, self.k_views))
                else:
                    batch.extend(rng.choices(pool, k=self.k_views))
            yield batch


class CrossBatchMemory:
    """Lightweight FIFO embedding queue (XBM) for mining hard negatives across batches within 4 GB VRAM."""

    def __init__(self, max_size: int, dim: int, device: torch.device) -> None:
        self.max_size = max(0, max_size)
        self.dim = dim
        self.device = device
        self.embs = torch.empty((0, dim), dtype=torch.float32, device=device)
        self.labels = torch.empty((0,), dtype=torch.long, device=device)

    def enqueue(self, embs: torch.Tensor, labels: torch.Tensor) -> None:
        if self.max_size <= 0:
            return
        with torch.no_grad():
            self.embs = torch.cat([self.embs, embs.detach()], dim=0)
            self.labels = torch.cat([self.labels, labels.detach()], dim=0)
            if self.embs.size(0) > self.max_size:
                self.embs = self.embs[-self.max_size :]
                self.labels = self.labels[-self.max_size :]

    def get(self) -> tuple[torch.Tensor, torch.Tensor] | None:
        if self.max_size <= 0 or self.embs.size(0) == 0:
            return None
        return self.embs, self.labels


class SubCenterArcFace(nn.Module):
    """Sub-Center ArcFace head (K sub-centers per pill class handle front/back pill faces cleanly)."""

    def __init__(
        self,
        in_features: int,
        num_classes: int,
        *,
        sub_centers: int = 2,
        scale: float = 30.0,
        margin: float = 0.35,
    ) -> None:
        super().__init__()
        self.num_classes = num_classes
        self.sub_centers = sub_centers
        self.scale = scale
        self.margin = margin
        self.cos_m = math.cos(margin)
        self.sin_m = math.sin(margin)
        self.th = math.cos(math.pi - margin)
        self.mm = math.sin(math.pi - margin) * margin
        self.weight = nn.Parameter(torch.empty(num_classes * sub_centers, in_features))
        nn.init.xavier_uniform_(self.weight)

    def forward(self, embeddings: torch.Tensor, labels: torch.Tensor) -> torch.Tensor:
        w = F.normalize(self.weight, p=2.0, dim=1)
        cosine_all = F.linear(embeddings, w).view(-1, self.num_classes, self.sub_centers)
        cosine, _ = cosine_all.max(dim=2)
        sine = torch.sqrt((1.0 - cosine.pow(2)).clamp(min=1e-7))
        phi = cosine * self.cos_m - sine * self.sin_m
        phi = torch.where(cosine > self.th, phi, cosine - self.mm)

        one_hot = torch.zeros_like(cosine)
        one_hot.scatter_(1, labels.view(-1, 1), 1.0)
        logits = (one_hot * phi) + ((1.0 - one_hot) * cosine)
        return logits * self.scale


def batch_hard_cosine_triplet_loss(
    embeddings: torch.Tensor,
    labels: torch.Tensor,
    margin: float = 0.25,
    xbm_embs: torch.Tensor | None = None,
    xbm_labels: torch.Tensor | None = None,
    neg_topk: int = 3,
) -> torch.Tensor:
    """Mine hardest positive in-batch and top-k hardest negatives (in-batch + optional XBM queue)."""
    sim = embeddings @ embeddings.T
    dist = (1.0 - sim).clamp(min=0.0)
    labels_col = labels.view(-1, 1)
    same_class = labels_col.eq(labels_col.T)
    eye = torch.eye(labels.size(0), dtype=torch.bool, device=labels.device)
    pos_mask = same_class & ~eye

    if xbm_embs is not None and xbm_labels is not None and xbm_embs.size(0) > 0:
        all_embs = torch.cat([embeddings, xbm_embs], dim=0)
        all_labels = torch.cat([labels, xbm_labels], dim=0)
        sim_all = embeddings @ all_embs.T
        dist_all = (1.0 - sim_all).clamp(min=0.0)
        neg_mask = ~labels_col.eq(all_labels.view(1, -1))
    else:
        dist_all = dist
        neg_mask = ~same_class

    has_pos = pos_mask.any(dim=1)
    has_neg = neg_mask.any(dim=1)
    valid = has_pos & has_neg
    if not valid.any():
        return embeddings.new_tensor(0.0)

    hardest_pos = dist.masked_fill(~pos_mask, -1.0).max(dim=1).values
    masked_neg_dist = dist_all.masked_fill(~neg_mask, 4.0)
    k = min(max(1, neg_topk), int(neg_mask.sum(dim=1).min().item()))
    if k > 1:
        hardest_neg = masked_neg_dist.topk(k, dim=1, largest=False).values.mean(dim=1)
    else:
        hardest_neg = masked_neg_dist.min(dim=1).values
    losses = F.relu(hardest_pos - hardest_neg + margin)
    return losses[valid].mean()


def relational_distillation_loss(
    student_embs: torch.Tensor,
    teacher_embs: torch.Tensor,
    temperature: float = 0.10,
) -> torch.Tensor:
    """Distill pairwise cosine geometry + soft neighbor ranking from a frozen teacher embedder.

    Works across different embedding dimensions (e.g. 960-d MobileNetV3 teacher -> 512-d ConvNeXt student)
    by matching off-diagonal B x B cosine similarity matrices and temperature-scaled neighbor distributions.
    """
    b = student_embs.size(0)
    if b < 3:
        return student_embs.new_tensor(0.0)
    sim_s = student_embs @ student_embs.T
    sim_t = teacher_embs @ teacher_embs.T
    off_diag = ~torch.eye(b, dtype=torch.bool, device=student_embs.device)

    # 1. Calibrated pairwise similarity magnitude MSE
    loss_mse = F.mse_loss(sim_s[off_diag], sim_t[off_diag])

    # 2. Soft neighbor ranking KL divergence (directly transfers Recall@1 & ROC-AUC ordering)
    sim_s_off = sim_s[off_diag].view(b, b - 1) / temperature
    sim_t_off = sim_t[off_diag].view(b, b - 1) / temperature
    p_t = F.softmax(sim_t_off, dim=1)
    log_p_s = F.log_softmax(sim_s_off, dim=1)
    loss_kl = F.kl_div(log_p_s, p_t, reduction="batchmean")
    return 10.0 * loss_mse + loss_kl


class PillLightingAugment:
    """Simulates real-room warm/cool white-balance shifts and soft directional shadows on pills."""

    def __init__(self, wb_prob: float = 0.55, shadow_prob: float = 0.45) -> None:
        self.wb_prob = wb_prob
        self.shadow_prob = shadow_prob

    def __call__(self, img: Image.Image) -> Image.Image:
        do_wb = random.random() < self.wb_prob
        do_shadow = random.random() < self.shadow_prob
        if not (do_wb or do_shadow):
            return img

        arr = np.asarray(img, dtype=np.float32)
        # Preserve neutral background gray pixels so background mask remains clean.
        bg = np.array(NEUTRAL_BG_RGB, dtype=np.float32)
        fg_mask = np.abs(arr - bg).max(axis=2) > 4.0

        if do_wb:
            # Gentle warm/cool tungsten-vs-daylight channel gain jitter (keeps pill hues faithful).
            r_gain = random.uniform(0.91, 1.09)
            g_gain = random.uniform(0.96, 1.04)
            b_gain = random.uniform(0.91, 1.09)
            gains = np.array([r_gain, g_gain, b_gain], dtype=np.float32)
            arr[fg_mask] *= gains

        if do_shadow:
            h, w = arr.shape[:2]
            angle = random.uniform(0.0, 2.0 * math.pi)
            yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
            xx = (xx / max(1, w - 1)) - 0.5
            yy = (yy / max(1, h - 1)) - 0.5
            proj = xx * math.cos(angle) + yy * math.sin(angle) + 0.5  # ~[0, 1]
            strength = random.uniform(0.68, 0.90)
            grad = (strength + (1.0 - strength) * np.clip(proj, 0.0, 1.0))[:, :, None]
            arr[fg_mask] *= grad[fg_mask]

        return Image.fromarray(np.clip(arr, 0.0, 255.0).astype(np.uint8))


class PillMaskBackgroundAugment:
    """Simulates imperfect real-phone segmentation (palm holds, wood/fabric tables, border leakage).

    Applied after PillLightingAugment on ~25-30% of training samples so the embedder stays
    accurate even when the mobile Lab+Sobel cropper leaks surrounding skin or desk textures.
    """

    # Representative realistic background palettes (skin/palm, warm wood, cool stone, cloth, dark desk).
    _PALETTES = (
        (188.0, 145.0, 118.0),  # light/medium palm skin
        (146.0, 102.0, 78.0),   # deeper palm skin
        (168.0, 128.0, 88.0),   # warm wooden table
        (212.0, 208.0, 198.0),  # off-white tablecloth / counter
        (82.0, 86.0, 92.0),     # dark slate / granite desk
        (124.0, 138.0, 152.0),  # denim / blue-gray fabric
    )

    def __init__(self, prob: float = 0.28) -> None:
        self.prob = max(0.0, min(1.0, prob))

    def __call__(self, img: Image.Image) -> Image.Image:
        if self.prob <= 0.0 or random.random() >= self.prob:
            return img

        arr = np.asarray(img, dtype=np.float32)
        h, w = arr.shape[:2]
        bg_neutral = np.array(NEUTRAL_BG_RGB, dtype=np.float32)
        fg_bool = np.abs(arr - bg_neutral).max(axis=2) > 4.5
        fg_frac = float(fg_bool.mean())
        # Skip if image has almost no neutral background left (e.g. tight crop).
        if fg_frac < 0.04 or fg_frac > 0.96:
            return img

        # Slightly jitter the foreground mask boundary (dilate or erode by 1-3 px) to mimic real crop edges.
        mask_img = Image.fromarray((fg_bool.astype(np.uint8)) * 255, mode="L")
        edge_mode = random.random()
        if edge_mode < 0.40:
            mask_img = mask_img.filter(ImageFilter.MaxFilter(size=random.choice((3, 5))))
        elif edge_mode < 0.70:
            mask_img = mask_img.filter(ImageFilter.MinFilter(size=3))
        soft_mask = np.asarray(mask_img.filter(ImageFilter.GaussianBlur(radius=1.0)), dtype=np.float32) / 255.0
        soft_mask = soft_mask[:, :, None]

        # Synthesize a realistic smooth-textured background (base palette + directional gradient + low-freq grain).
        base = np.array(random.choice(self._PALETTES), dtype=np.float32)
        base += np.array([random.uniform(-16, 16) for _ in range(3)], dtype=np.float32)
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        xx = (xx / max(1, w - 1)) - 0.5
        yy = (yy / max(1, h - 1)) - 0.5
        angle = random.uniform(0.0, 2.0 * math.pi)
        grad = 0.80 + 0.35 * np.clip(xx * math.cos(angle) + yy * math.sin(angle) + 0.5, 0.0, 1.0)
        # Cheap low-frequency texture via small random grid upsampled with bilinear interpolation.
        grid_s = random.choice((8, 12, 16))
        noise_small = np.random.uniform(-18.0, 18.0, size=(grid_s, grid_s, 3)).astype(np.float32)
        noise_img = Image.fromarray(np.clip(noise_small + 128.0, 0.0, 255.0).astype(np.uint8)).resize(
            (w, h), Image.Resampling.BILINEAR
        )
        tex = np.asarray(noise_img, dtype=np.float32) - 128.0
        synth_bg = np.clip(base[None, None, :] * grad[:, :, None] + tex, 0.0, 255.0)

        if random.random() < 0.45:
            # Partial leakage mode: blend synthetic background into a random half/corner of the neutral area.
            leak_angle = random.uniform(0.0, 2.0 * math.pi)
            leak = np.clip((xx * math.cos(leak_angle) + yy * math.sin(leak_angle) + 0.15) * 2.5, 0.0, 1.0)[:, :, None]
            synth_bg = bg_neutral[None, None, :] * (1.0 - leak) + synth_bg * leak

        blended = arr * soft_mask + synth_bg * (1.0 - soft_mask)
        return Image.fromarray(np.clip(blended, 0.0, 255.0).astype(np.uint8))


class ForegroundGrayWorldTransform:
    """Exact train/eval match to Android PillMatcher.buildForegroundGrayWorldBitmap.

    Estimates clamped [0.80, 1.25] 60/40 Gray-World channel gains and applies them strictly to
    foreground pill pixels while preserving exact ImageNet-mean neutral gray (124, 116, 104).
    """

    def __call__(self, img: Image.Image) -> Image.Image:
        arr = np.asarray(img, dtype=np.float32)
        bg = np.array(NEUTRAL_BG_RGB, dtype=np.float32)
        fg = np.abs(arr - bg).max(axis=2) > 4.0
        if not fg.any():
            return img
        # Match Android's unmasked/frame-level mean gain estimation (stabilizes tungsten vs LED cast)
        means = arr.mean(axis=(0, 1))
        gray = float(means.mean())
        if gray < 10.0:
            return img
        gains = (0.40 + 0.60 * np.clip(gray / np.maximum(means, 1.0), 0.80, 1.25)).astype(np.float32)
        if np.max(np.abs(gains - 1.0)) < 0.005:
            return img
        out = arr.copy()
        out[fg] = np.clip(np.rint(out[fg] * gains[None, :]), 0.0, 255.0)
        return Image.fromarray(out.astype(np.uint8), mode="RGB")


def build_train_transform(
    image_size: int = 224,
    bg_aug_prob: float = 0.28,
    fg_gray_world: bool = False,
) -> transforms.Compose:
    """Pill-safe augmentations: full 360-deg rotation, lighting, and mask/background robustness.

    Intentionally omits horizontal/vertical flips because real cameras rotate pills without
    mirroring debossed imprints (mirroring turns 'b' into 'd' and '500' backwards).
    """
    ops: list = [
        transforms.RandomRotation(
            degrees=180,
            interpolation=transforms.InterpolationMode.BILINEAR,
            fill=NEUTRAL_BG_RGB,
        ),
        transforms.RandomResizedCrop(
            size=image_size,
            scale=(0.74, 1.0),
            ratio=(0.88, 1.13),
            interpolation=transforms.InterpolationMode.BILINEAR,
        ),
        transforms.RandomApply(
            [transforms.RandomPerspective(distortion_scale=0.16, p=1.0, fill=NEUTRAL_BG_RGB)],
            p=0.35,
        ),
        PillLightingAugment(wb_prob=0.55, shadow_prob=0.45),
        PillMaskBackgroundAugment(prob=bg_aug_prob),
        # Strong brightness/contrast for shadows & harsh room lights; TINY hue jitter so pill colors stay faithful!
        transforms.ColorJitter(brightness=0.38, contrast=0.38, saturation=0.18, hue=0.015),
    ]
    if fg_gray_world:
        ops.append(ForegroundGrayWorldTransform())
    ops.extend(
        [
            transforms.RandomApply([transforms.GaussianBlur(kernel_size=5, sigma=(0.1, 1.8))], p=0.30),
            transforms.ToTensor(),
            transforms.Normalize(mean=IMAGENET_MEAN, std=IMAGENET_STD),
        ]
    )
    return transforms.Compose(ops)


def build_eval_transform(image_size: int = 224, fg_gray_world: bool = False) -> transforms.Compose:
    resize_to = int(round(image_size * 232.0 / 224.0))
    ops: list = []
    if fg_gray_world:
        ops.append(ForegroundGrayWorldTransform())
    ops.extend(
        [
            transforms.Resize(resize_to, interpolation=transforms.InterpolationMode.BILINEAR),
            transforms.CenterCrop(image_size),
            transforms.ToTensor(),
            transforms.Normalize(mean=IMAGENET_MEAN, std=IMAGENET_STD),
        ]
    )
    return transforms.Compose(ops)


def build_backbone(
    backbone_name: str = "mobilenet_v3_large",
    pretrained: bool = True,
    init_checkpoint: Path | None = None,
    pooling: str = "avg",
    embed_dim: int = 0,
    drop_path_rate: float = 0.10,
    multiscale: bool = False,
    unfreeze_blocks: int = 6,
    image_size: int | None = None,
    patch_pooling: str = "mean",
) -> tuple[nn.Module, int]:
    if init_checkpoint is not None:
        ckpt = torch.load(init_checkpoint, map_location="cpu", weights_only=True)
        sd = ckpt["backbone_state_dict"] if isinstance(ckpt, dict) and "backbone_state_dict" in ckpt else ckpt
        ckpt_backbone = ckpt.get("backbone", "mobilenet_v3_large") if isinstance(ckpt, dict) else "mobilenet_v3_large"
        ckpt_pooling = ckpt.get("pooling", "avg") if isinstance(ckpt, dict) else "avg"
        ckpt_embed_dim = int(ckpt.get("embed_dim", 960)) if isinstance(ckpt, dict) else 960
        ckpt_multiscale = bool(ckpt.get("multiscale", False)) if isinstance(ckpt, dict) else False
        ckpt_patch_pooling = str(ckpt.get("patch_pooling", "mean")) if isinstance(ckpt, dict) else "mean"
        if ckpt_backbone == "mobilenet_v3_large":
            model: nn.Module = mobilenet_v3_large(weights=None)
            model.classifier = nn.Identity()
            apply_pooling_head(model, pooling)
            strict_load = pooling == ckpt_pooling
            out_dim = 960
        elif ckpt_backbone.startswith("dinov2_"):
            out_dim = embed_dim or ckpt_embed_dim or 512
            eff_pp = patch_pooling if patch_pooling != "mean" else ckpt_patch_pooling
            model = DinoV2BNNeckBackbone(
                ckpt_backbone,
                pretrained=False,
                embed_dim=out_dim,
                unfreeze_blocks=unfreeze_blocks,
                patch_pooling=eff_pp,
            )
            strict_load = (out_dim == ckpt_embed_dim) and (eff_pp == ckpt_patch_pooling)
            out_dim = model.embedding_dim
        else:
            out_dim = embed_dim or ckpt_embed_dim
            use_ms = multiscale or ckpt_multiscale
            model = TimmBNNeckBackbone(
                ckpt_backbone,
                pretrained=False,
                embed_dim=out_dim,
                drop_path_rate=drop_path_rate,
                multiscale=use_ms,
                image_size=image_size,
            )
            strict_load = (out_dim == ckpt_embed_dim) and (use_ms == ckpt_multiscale)
            out_dim = model.embedding_dim
        missing, unexpected = model.load_state_dict(sd, strict=strict_load)
        print(
            f"Warm-started backbone ({ckpt_backbone}) from checkpoint: {init_checkpoint} "
            f"(ckpt_pooling={ckpt_pooling} -> pooling={pooling}, multiscale={getattr(model, 'multiscale', False)}, "
            f"missing={len(missing)}, unexpected={len(unexpected)})"
        )
        return model, out_dim

    if backbone_name == "mobilenet_v3_large":
        weights = MobileNet_V3_Large_Weights.DEFAULT if pretrained else None
        model = mobilenet_v3_large(weights=weights)
        model.classifier = nn.Identity()
        apply_pooling_head(model, pooling)
        return model, 960

    if backbone_name.startswith("dinov2_"):
        model = DinoV2BNNeckBackbone(
            backbone_name,
            pretrained=pretrained,
            embed_dim=embed_dim or 512,
            unfreeze_blocks=unfreeze_blocks,
            patch_pooling=patch_pooling,
        )
        return model, model.embedding_dim

    model = TimmBNNeckBackbone(
        backbone_name,
        pretrained=pretrained,
        embed_dim=embed_dim,
        drop_path_rate=drop_path_rate,
        multiscale=multiscale,
        image_size=image_size,
    )
    return model, model.embedding_dim


def _roc_auc(pos_scores: np.ndarray, neg_scores: np.ndarray) -> float:
    if pos_scores.size == 0 or neg_scores.size == 0:
        return 0.0
    scores = np.concatenate([pos_scores, neg_scores])
    labels = np.concatenate([np.ones_like(pos_scores), np.zeros_like(neg_scores)])
    order = np.argsort(-scores)
    labels = labels[order]
    tps = np.cumsum(labels)
    fps = np.cumsum(1.0 - labels)
    tpr = tps / max(1.0, float(pos_scores.size))
    fpr = fps / max(1.0, float(neg_scores.size))
    return float(np.trapezoid(tpr, fpr)) if hasattr(np, "trapezoid") else float(np.trapz(tpr, fpr))


def _metrics_from_embeddings(embs: torch.Tensor, labels: torch.Tensor) -> dict[str, float]:
    n = embs.size(0)
    if n < 2:
        return {}
    sim = embs @ embs.T

    # Leave-one-out Recall@1
    sim_no_diag = sim.clone()
    sim_no_diag.fill_diagonal_(-2.0)
    nn_idx = sim_no_diag.argmax(dim=1)
    recall_at_1 = float((labels[nn_idx] == labels).float().mean().item())

    # Pairwise genuine vs impostor distributions (upper triangle)
    tri_i, tri_j = torch.triu_indices(n, n, offset=1)
    pair_sims = sim[tri_i, tri_j].numpy()
    same = (labels[tri_i] == labels[tri_j]).numpy()
    pos_sims = pair_sims[same]
    neg_sims = pair_sims[~same]

    auc = _roc_auc(pos_sims, neg_sims)
    pos_mean = float(pos_sims.mean()) if pos_sims.size else 0.0
    neg_mean = float(neg_sims.mean()) if neg_sims.size else 0.0
    neg_p95 = float(np.percentile(neg_sims, 95)) if neg_sims.size else 0.0
    pos_p10 = float(np.percentile(pos_sims, 10)) if pos_sims.size else 0.0

    return {
        "recall_at_1": round(recall_at_1, 4),
        "roc_auc": round(auc, 4),
        "genuine_mean": round(pos_mean, 4),
        "genuine_p10": round(pos_p10, 4),
        "impostor_mean": round(neg_mean, 4),
        "impostor_p95": round(neg_p95, 4),
        "separation_mean": round(pos_mean - neg_mean, 4),
        "separation_p10_p95": round(pos_p10 - neg_p95, 4),
    }


@torch.inference_mode()
def evaluate_open_set(
    backbone: nn.Module,
    val_loader: DataLoader,
    device: torch.device,
    idx_to_class: dict[int, str] | None = None,
    minority_prefix: str = "cure_",
) -> dict[str, float]:
    """Evaluate on UNSEEN validation pill classes using leave-one-out cosine matching."""
    backbone.eval()
    all_embs: list[torch.Tensor] = []
    all_labels: list[torch.Tensor] = []

    for imgs, labels in val_loader:
        imgs = imgs.to(device, non_blocking=True)
        # 4-rotation average matching Android OnnxPillEmbedder.embedRotationInvariant
        rot_embs = []
        for k in range(4):
            rotated = torch.rot90(imgs, k, dims=(2, 3)) if k else imgs
            rot_embs.append(F.normalize(backbone(rotated).float(), p=2.0, dim=1))
        emb = F.normalize(torch.stack(rot_embs, dim=0).mean(dim=0), p=2.0, dim=1)
        all_embs.append(emb.cpu())
        all_labels.append(labels.cpu())

    embs = torch.cat(all_embs, dim=0)
    labels = torch.cat(all_labels, dim=0)
    metrics = _metrics_from_embeddings(embs, labels)

    if idx_to_class:
        min_mask = torch.tensor(
            [idx_to_class.get(int(lbl), "").startswith(minority_prefix) for lbl in labels.tolist()],
            dtype=torch.bool,
        )
        maj_mask = ~min_mask
        if int(min_mask.sum()) >= 4 and int(maj_mask.sum()) >= 4:
            m_min = _metrics_from_embeddings(embs[min_mask], labels[min_mask])
            m_maj = _metrics_from_embeddings(embs[maj_mask], labels[maj_mask])
            metrics["cure_recall_at_1"] = m_min["recall_at_1"]
            metrics["cure_roc_auc"] = m_min["roc_auc"]
            metrics["cure_genuine_mean"] = m_min["genuine_mean"]
            metrics["epillid_recall_at_1"] = m_maj["recall_at_1"]
            metrics["epillid_roc_auc"] = m_maj["roc_auc"]

    return metrics


def _selection_score(metrics: dict[str, float]) -> float:
    if not metrics:
        return -1.0
    if "cure_roc_auc" in metrics and "epillid_roc_auc" in metrics:
        cure_s = 0.6 * metrics["cure_roc_auc"] + 0.4 * metrics["cure_recall_at_1"]
        epi_s = 0.6 * metrics["epillid_roc_auc"] + 0.4 * metrics["epillid_recall_at_1"]
        return 0.5 * cure_s + 0.5 * epi_s
    return 0.6 * metrics["roc_auc"] + 0.4 * metrics["recall_at_1"]


def save_checkpoint(
    path: Path,
    backbone: nn.Module,
    embedding_dim: int,
    epoch: int,
    metrics: dict[str, float],
    args: argparse.Namespace,
    *,
    extra_state: dict | None = None,
) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    arch_name = (
        "mobilenet_v3_large_embedder"
        if args.backbone == "mobilenet_v3_large"
        else f"{args.backbone}_embedder"
    )
    payload = {
        "architecture": arch_name,
        "backbone": args.backbone,
        "embedding_dim": embedding_dim,
        "embed_dim": embedding_dim,
        "image_size": args.image_size,
        "pooling": args.pooling,
        "patch_pooling": str(getattr(backbone, "patch_pooling", "mean")),
        "multiscale": bool(getattr(backbone, "multiscale", False)),
        "unfreeze_blocks": int(getattr(backbone, "unfreeze_blocks", 0)),
        "fg_gray_world": bool(getattr(args, "fg_gray_world", False)),
        "drop_path_rate": args.drop_path_rate,
        "epoch": epoch,
        "metrics": metrics,
        "backbone_state_dict": backbone.state_dict(),
        "train_args": {k: str(v) if isinstance(v, Path) else v for k, v in vars(args).items()},
    }
    if extra_state:
        payload.update(extra_state)
    torch.save(payload, path)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", type=Path, required=True, help="Prepared dataset dir containing train/ and val/")
    parser.add_argument("--output-dir", type=Path, default=Path("checkpoints/pill_embedder"))
    parser.add_argument("--backbone", type=str, default="mobilenet_v3_large", help="Backbone: 'mobilenet_v3_large' or any timm model (e.g. 'convnext_femto.d1_in1k')")
    parser.add_argument("--embed-dim", type=int, default=0, help="BNNeck embedding dim for timm backbones (e.g. 512; 0 = raw backbone dim)")
    parser.add_argument("--multiscale", action="store_true", help="Enable zero-init residual Stage-3 (18x18) + Stage-4 (9x9) fusion for ConvNeXt")
    parser.add_argument("--unfreeze-blocks", type=int, default=6, help="Number of top ViT blocks to unfreeze for DINOv2 backbones")
    parser.add_argument("--llrd", type=float, default=1.0, help="Layer-wise LR decay per stage/block (e.g. 0.75-0.85; 1.0 = uniform LR)")
    parser.add_argument("--ema-decay", type=float, default=0.0, help="Model EMA decay (e.g. 0.998; 0.0 = disabled)")
    parser.add_argument("--drop-path-rate", type=float, default=0.10, help="Stochastic depth drop_path_rate for timm backbones")
    parser.add_argument("--image-size", type=int, default=224, help="Input square resolution (e.g. 224 or 288 for sharper imprints)")
    parser.add_argument("--init-checkpoint", type=Path, default=None, help="Optional existing pill checkpoint to warm-start from")
    parser.add_argument("--resume", type=Path, default=None, help="Resume full training state (backbone + arcface + optimizer + scheduler) from last_pill_embedder.pt")
    parser.add_argument("--reset-lr", action="store_true", help="With --resume: restore backbone + arcface weights, but start a fresh epoch/LR cosine schedule (ideal for Stage-2 low-LR polish)")
    parser.add_argument("--teacher-checkpoint", type=Path, default=None, help="Optional frozen teacher pill embedder checkpoint for relational similarity distillation")
    parser.add_argument("--secondary-teacher-checkpoint", type=Path, default=None, help="Optional second frozen teacher checkpoint fused with --teacher-checkpoint for dual-teacher ensemble KD")
    parser.add_argument("--secondary-teacher-weight", type=float, default=0.40, help="Ensemble weight for --secondary-teacher-checkpoint (primary gets 1 - weight)")
    parser.add_argument("--distill-weight", type=float, default=3.0, help="Base weight for relational distillation loss when --teacher-checkpoint is set (cosine-decays to 25%)")
    parser.add_argument("--feature-kd-weight", type=float, default=0.0, help="Optional direct feature-alignment cosine KD weight via a train-only linear projector (cosine-decays to 25%; discarded at export)")
    parser.add_argument("--distill-temp", type=float, default=0.10, help="Softmax temperature for relational neighbor KL distillation")
    parser.add_argument("--epochs", type=int, default=20)
    parser.add_argument("--warmup-epochs", type=int, default=2, help="Head-only warmup epochs before unfreezing backbone")
    parser.add_argument("--p-classes", type=int, default=12, help="Distinct pill classes per PK batch (12x3=36 fits 4GB VRAM)")
    parser.add_argument("--k-views", type=int, default=3, help="Views per pill class per PK batch")
    parser.add_argument("--steps-per-epoch", type=int, default=0, help="Override batches/epoch (0 = auto from dataset size)")
    parser.add_argument("--backbone-lr", type=float, default=2e-4)
    parser.add_argument("--head-lr", type=float, default=2e-3)
    parser.add_argument("--weight-decay", type=float, default=1e-4)
    parser.add_argument("--arcface-scale", type=float, default=30.0)
    parser.add_argument("--arcface-margin", type=float, default=0.35)
    parser.add_argument("--sub-centers", type=int, default=2)
    parser.add_argument("--triplet-weight", type=float, default=0.5)
    parser.add_argument("--triplet-margin", type=float, default=0.25)
    parser.add_argument("--cure-ratio", type=float, default=0.0, help="Target fraction of cure_* classes per PK batch (e.g. 0.30 for domain balance)")
    parser.add_argument("--xbm-size", type=int, default=0, help="Cross-Batch Memory queue size for hard-negative mining (e.g. 1024)")
    parser.add_argument("--pooling", type=str, default="avg", choices=["avg", "res_gem"], help="Spatial pooling head ('avg' or Hardswish-safe 'res_gem')")
    parser.add_argument("--patch-pooling", type=str, default="mean", choices=["mean", "res_gem"], help="ViT patch token pooling ('mean' or 'res_gem' for DINOv2)")
    parser.add_argument("--fg-gray-world", action="store_true", help="Align training & validation with Android foreground-only Gray-World color constancy")
    parser.add_argument("--bg-aug-prob", type=float, default=0.28, help="Probability of mask-edge/background substitution augmentation during training")
    parser.add_argument("--workers", type=int, default=2)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--device", type=str, default="auto", choices=["auto", "cuda", "cpu"])
    parser.add_argument("--export-onnx", action="store_true", help="Export best checkpoint to ONNX after training")
    parser.add_argument("--onnx-output", type=Path, default=None, help="Optional custom ONNX output path")
    args = parser.parse_args()

    random.seed(args.seed)
    np.random.seed(args.seed)
    torch.manual_seed(args.seed)

    if args.device == "auto":
        device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    else:
        device = torch.device(args.device)
    use_amp = device.type == "cuda"
    print(f"Training on device={device} (AMP={use_amp})")

    train_ds = PillFolderDataset(
        args.data_dir / "train",
        build_train_transform(args.image_size, bg_aug_prob=args.bg_aug_prob, fg_gray_world=args.fg_gray_world),
    )
    val_dir = args.data_dir / "val"
    val_ds = (
        PillFolderDataset(val_dir, build_eval_transform(args.image_size, fg_gray_world=args.fg_gray_world))
        if val_dir.is_dir() and any(val_dir.iterdir())
        else None
    )

    eff_p = min(args.p_classes, train_ds.num_classes)
    batch_size = eff_p * args.k_views
    steps_per_epoch = args.steps_per_epoch or max(1, math.ceil(len(train_ds) / batch_size))
    print(
        f"Train: {len(train_ds)} images across {train_ds.num_classes} pill classes | "
        f"PK batch={eff_p}x{args.k_views}={batch_size} ({steps_per_epoch} steps/epoch)"
    )
    if val_ds is not None:
        print(f"Val (unseen pills): {len(val_ds)} images across {val_ds.num_classes} pill classes")

    cure_train_classes = [idx for idx, cname in train_ds.idx_to_class.items() if cname.startswith("cure_")]
    sampler = PKBatchSampler(
        train_ds.indices_by_class,
        p_classes=eff_p,
        k_views=args.k_views,
        steps_per_epoch=steps_per_epoch,
        seed=args.seed,
        minority_classes=cure_train_classes,
        minority_ratio=args.cure_ratio,
    )
    if sampler.minority_ratio > 0.0:
        print(
            f"Domain-balanced PK sampling active: {len(cure_train_classes)} cure_* classes targeted at "
            f"{sampler.minority_ratio:.0%} per batch"
        )
    train_loader = DataLoader(
        train_ds,
        batch_sampler=sampler,
        num_workers=args.workers,
        pin_memory=use_amp,
    )
    val_loader = (
        DataLoader(val_ds, batch_size=32, shuffle=False, num_workers=args.workers, pin_memory=use_amp)
        if val_ds is not None
        else None
    )

    init_ckpt = args.resume or args.init_checkpoint
    backbone, embedding_dim = build_backbone(
        backbone_name=args.backbone,
        pretrained=True,
        init_checkpoint=init_ckpt,
        pooling=args.pooling,
        embed_dim=args.embed_dim,
        drop_path_rate=args.drop_path_rate,
        multiscale=args.multiscale,
        unfreeze_blocks=args.unfreeze_blocks,
        image_size=args.image_size,
        patch_pooling=args.patch_pooling,
    )
    backbone = backbone.to(device)
    print(f"Backbone={args.backbone} | embedding_dim={embedding_dim} | multiscale={getattr(backbone, 'multiscale', False)} | params={sum(p.numel() for p in backbone.parameters()) / 1e6:.2f}M")

    teacher: nn.Module | None = None
    teacher_image_size = args.image_size
    teacher_dim = 0
    teacher2: nn.Module | None = None
    teacher2_image_size = args.image_size
    teacher2_dim = 0
    kd_projector: nn.Module | None = None
    if args.teacher_checkpoint is not None:
        teacher, t_meta = load_backbone_from_checkpoint(args.teacher_checkpoint)
        teacher = teacher.to(device).eval()
        teacher_image_size = int(t_meta.get("image_size", args.image_size))
        teacher_dim = int(t_meta.get("embed_dim", 512))
        for p in teacher.parameters():
            p.requires_grad = False
        if args.secondary_teacher_checkpoint is not None:
            teacher2, t2_meta = load_backbone_from_checkpoint(args.secondary_teacher_checkpoint)
            teacher2 = teacher2.to(device).eval()
            teacher2_image_size = int(t2_meta.get("image_size", args.image_size))
            teacher2_dim = int(t2_meta.get("embed_dim", 512))
            for p in teacher2.parameters():
                p.requires_grad = False
            print(
                f"Secondary teacher active (weight={args.secondary_teacher_weight:.2f}): "
                f"{args.secondary_teacher_checkpoint} "
                f"(backbone={t2_meta.get('backbone', 'unknown')}, img_size={teacher2_image_size}, dim={teacher2_dim})"
            )
        total_teacher_dim = teacher_dim + teacher2_dim
        if args.feature_kd_weight > 0.0 and total_teacher_dim > 0:
            kd_projector = nn.Linear(embedding_dim, total_teacher_dim, bias=False).to(device)
            if embedding_dim == total_teacher_dim:
                nn.init.eye_(kd_projector.weight)
            print(f"Direct feature-alignment KD projector active: {embedding_dim}->{total_teacher_dim} (weight={args.feature_kd_weight})")
        print(
            f"Teacher distillation active: {args.teacher_checkpoint} "
            f"(backbone={t_meta.get('backbone', 'mobilenet_v3_large')}, img_size={teacher_image_size}, "
            f"weight={args.distill_weight}, temp={args.distill_temp})"
        )

    arcface = SubCenterArcFace(
        in_features=embedding_dim,
        num_classes=train_ds.num_classes,
        sub_centers=args.sub_centers,
        scale=args.arcface_scale,
        margin=args.arcface_margin,
    ).to(device)
    xbm = CrossBatchMemory(args.xbm_size, dim=embedding_dim, device=device)

    # Evaluate starting point before training so progress is measurable!
    if val_loader is not None:
        base_metrics = evaluate_open_set(backbone, val_loader, device, idx_to_class=val_ds.idx_to_class)
        init_tag = "resume checkpoint" if args.resume is not None else ("warm-start checkpoint" if args.init_checkpoint is not None else "ImageNet baseline")
        print(f"Epoch 00 ({init_tag}) | val: {json.dumps(base_metrics)}")
    else:
        base_metrics = {}

    if isinstance(backbone, DinoV2BNNeckBackbone):
        neck_lr = args.head_lr if init_ckpt is None else args.backbone_lr * 2.5
        neck_params = [p for p in backbone.neck.parameters() if p.requires_grad]
        if backbone.patch_gem is not None:
            neck_params += [p for p in backbone.patch_gem.parameters() if p.requires_grad]
        total_blks = len(backbone.encoder.blocks)
        start_blk = max(0, total_blks - backbone.unfreeze_blocks)
        d = args.llrd
        param_groups = []
        for idx in range(start_blk, total_blks):
            depth_from_top = (total_blks - 1) - idx
            blk_lr = args.backbone_lr * (d ** depth_from_top)
            param_groups.append({"params": backbone.encoder.blocks[idx].parameters(), "lr": blk_lr})
        param_groups.append({"params": backbone.encoder.norm.parameters(), "lr": args.backbone_lr})
        param_groups.append({"params": neck_params, "lr": neck_lr})
        param_groups.append({"params": arcface.parameters(), "lr": args.head_lr})
        print(
            f"DINOv2 partial fine-tune: unfreezing top {backbone.unfreeze_blocks}/{total_blks} blocks "
            f"(blocks[{start_blk}..{total_blks - 1}]) with LLRD={d} "
            f"(lr={args.backbone_lr * (d ** (backbone.unfreeze_blocks - 1)):.2e}..{args.backbone_lr:.2e}, neck={neck_lr:.2e})"
        )
    elif isinstance(backbone, TimmBNNeckBackbone):
        neck_lr = args.head_lr if init_ckpt is None else args.backbone_lr * 2.5
        neck_params = [p for p in backbone.neck.parameters() if p.requires_grad]
        if backbone.stage3_norm is not None:
            neck_params += list(backbone.stage3_norm.parameters())
        if backbone.stage3_proj is not None:
            neck_params += list(backbone.stage3_proj.parameters())

        if args.llrd < 1.0 and hasattr(backbone.encoder, "stages") and len(backbone.encoder.stages) >= 4:
            d = args.llrd
            param_groups = [
                {"params": backbone.encoder.stem.parameters(), "lr": args.backbone_lr * (d ** 4)},
                {"params": backbone.encoder.stages[0].parameters(), "lr": args.backbone_lr * (d ** 3)},
                {"params": backbone.encoder.stages[1].parameters(), "lr": args.backbone_lr * (d ** 2)},
                {"params": backbone.encoder.stages[2].parameters(), "lr": args.backbone_lr * d},
                {"params": list(backbone.encoder.stages[3].parameters()) + list(backbone.encoder.head.parameters()), "lr": args.backbone_lr},
                {"params": neck_params, "lr": neck_lr},
                {"params": arcface.parameters(), "lr": args.head_lr},
            ]
            print(f"Layer-wise LR decay active (llrd={d}): stem={args.backbone_lr*(d**4):.2e} .. stage3={args.backbone_lr:.2e}, neck={neck_lr:.2e}")
        elif args.llrd < 1.0 and hasattr(backbone.encoder, "blocks") and len(backbone.encoder.blocks) >= 4:
            d = args.llrd
            blocks = backbone.encoder.blocks
            num_blocks = len(blocks)
            block_param_ids: set[int] = set()
            param_groups = []
            for idx, blk in enumerate(blocks):
                depth_from_top = (num_blocks - 1) - idx
                blk_params = [p for p in blk.parameters() if p.requires_grad]
                block_param_ids.update(id(p) for p in blk_params)
                param_groups.append({"params": blk_params, "lr": args.backbone_lr * (d ** depth_from_top)})
            other_enc_params = [p for p in backbone.encoder.parameters() if p.requires_grad and id(p) not in block_param_ids]
            if other_enc_params:
                param_groups.append({"params": other_enc_params, "lr": args.backbone_lr * (d ** num_blocks)})
            param_groups.append({"params": neck_params, "lr": neck_lr})
            param_groups.append({"params": arcface.parameters(), "lr": args.head_lr})
            print(
                f"ViT block-wise LLRD active (llrd={d}, {num_blocks} blocks): "
                f"patch/blk0={args.backbone_lr*(d**num_blocks):.2e} .. top_blk={args.backbone_lr:.2e}, neck={neck_lr:.2e}"
            )
        else:
            param_groups = [
                {"params": backbone.encoder.parameters(), "lr": args.backbone_lr},
                {"params": neck_params, "lr": neck_lr},
                {"params": arcface.parameters(), "lr": args.head_lr},
            ]
    else:
        param_groups = [
            {"params": backbone.parameters(), "lr": args.backbone_lr},
            {"params": arcface.parameters(), "lr": args.head_lr},
        ]
    if kd_projector is not None:
        param_groups.append({"params": kd_projector.parameters(), "lr": args.head_lr})
    optimizer = torch.optim.AdamW(param_groups, weight_decay=args.weight_decay)
    finetune_epochs = max(1, args.epochs - args.warmup_epochs)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=finetune_epochs, eta_min=1e-6)
    scaler = torch.amp.GradScaler("cuda", enabled=use_amp)
    model_ema = ModelEMA(backbone, decay=args.ema_decay) if args.ema_decay > 0.0 else None
    if model_ema is not None:
        print(f"Model EMA active (decay={args.ema_decay})")

    start_epoch = 1
    if args.resume is not None:
        resume_ckpt = torch.load(args.resume, map_location="cpu", weights_only=True)
        if isinstance(resume_ckpt, dict):
            if "arcface_state_dict" in resume_ckpt:
                arcface.load_state_dict(resume_ckpt["arcface_state_dict"], strict=True)
                print("Restored Sub-Center ArcFace state from resume checkpoint.")
            if not args.reset_lr:
                if "optimizer_state_dict" in resume_ckpt:
                    optimizer.load_state_dict(resume_ckpt["optimizer_state_dict"])
                    print("Restored AdamW optimizer state from resume checkpoint.")
                if "scheduler_state_dict" in resume_ckpt:
                    scheduler.load_state_dict(resume_ckpt["scheduler_state_dict"])
                if "epoch" in resume_ckpt:
                    start_epoch = int(resume_ckpt["epoch"]) + 1
                    sampler.epoch = start_epoch - 1
                    print(f"Resuming cleanly from Epoch {start_epoch:02d}/{args.epochs}")
            else:
                print(
                    f"Stage-2 polish mode (--reset-lr): restored backbone + ArcFace weights, "
                    f"starting fresh {args.epochs}-epoch cosine schedule at backbone_lr={args.backbone_lr}"
                )

    best_score = _selection_score(base_metrics)
    best_path = args.output_dir / "best_pill_embedder.pt"
    last_path = args.output_dir / "last_pill_embedder.pt"
    history: list[dict] = []

    for epoch in range(start_epoch, args.epochs + 1):
        t0 = time.perf_counter()
        backbone_frozen = epoch <= args.warmup_epochs
        if isinstance(backbone, DinoV2BNNeckBackbone):
            backbone.set_encoder_trainable(not backbone_frozen)
            neck_trainable = (not backbone_frozen) or (init_ckpt is None)
            for name, p in backbone.neck.named_parameters():
                if not name.endswith(".bias") or "2." not in name:
                    p.requires_grad = neck_trainable
            backbone.neck.train(neck_trainable)
        elif isinstance(backbone, TimmBNNeckBackbone):
            for p in backbone.encoder.parameters():
                p.requires_grad = not backbone_frozen
            backbone.encoder.train(not backbone_frozen)
            # When warm-starting an already-trained BNNeck, freeze neck during warmup too so ArcFace aligns first!
            neck_trainable = (not backbone_frozen) or (init_ckpt is None)
            for name, p in backbone.neck.named_parameters():
                if not name.endswith(".bias") or "2." not in name:
                    p.requires_grad = neck_trainable
            backbone.neck.train(neck_trainable)
        else:
            for p in backbone.parameters():
                p.requires_grad = not backbone_frozen
            backbone.train(not backbone_frozen)
        arcface.train()

        running_loss = 0.0
        running_arc = 0.0
        running_tri = 0.0
        running_kd = 0.0

        use_xbm_now = args.xbm_size > 0 and not backbone_frozen
        # Cosine-decay teacher distillation from 100% -> 25% over finetune epochs so student surpasses teacher.
        kd_scale = 0.0
        fkd_scale = 0.0
        if teacher is not None and not backbone_frozen:
            ft_idx = max(0, epoch - args.warmup_epochs - 1)
            progress = min(1.0, ft_idx / max(1, finetune_epochs - 1))
            decay_factor = 0.25 + 0.75 * 0.5 * (1.0 + math.cos(math.pi * progress))
            if args.distill_weight > 0.0:
                kd_scale = args.distill_weight * decay_factor
            if args.feature_kd_weight > 0.0 and kd_projector is not None:
                fkd_scale = args.feature_kd_weight * decay_factor

        for imgs, labels in train_loader:
            imgs = imgs.to(device, non_blocking=True)
            labels = labels.to(device, non_blocking=True)
            optimizer.zero_grad(set_to_none=True)

            with torch.amp.autocast("cuda", enabled=use_amp):
                feats = backbone(imgs)
                if (kd_scale > 0.0 or fkd_scale > 0.0) and teacher is not None:
                    with torch.no_grad():
                        t_in = (
                            F.interpolate(imgs, size=(teacher_image_size, teacher_image_size), mode="bilinear", align_corners=False)
                            if imgs.shape[-1] != teacher_image_size
                            else imgs
                        )
                        t_feats = teacher(t_in)
                        if teacher2 is not None:
                            t2_in = (
                                t_in
                                if teacher2_image_size == teacher_image_size
                                else (
                                    F.interpolate(imgs, size=(teacher2_image_size, teacher2_image_size), mode="bilinear", align_corners=False)
                                    if imgs.shape[-1] != teacher2_image_size
                                    else imgs
                                )
                            )
                            t2_feats = teacher2(t2_in)
                        else:
                            t2_feats = None
                else:
                    t_feats = None
                    t2_feats = None

            # Compute L2 normalization, Sub-Center ArcFace, triplet, and distillation in FP32 for stability.
            embs = F.normalize(feats.float(), p=2.0, dim=1)
            logits = arcface(embs, labels)
            loss_arc = F.cross_entropy(logits, labels, label_smoothing=0.05)
            xbm_pair = xbm.get() if use_xbm_now else None
            loss_tri = batch_hard_cosine_triplet_loss(
                embs,
                labels,
                margin=args.triplet_margin,
                xbm_embs=xbm_pair[0] if xbm_pair else None,
                xbm_labels=xbm_pair[1] if xbm_pair else None,
            )
            loss_kd = embs.new_tensor(0.0)
            loss_fkd = embs.new_tensor(0.0)
            if t_feats is not None:
                t_embs = F.normalize(t_feats.float(), p=2.0, dim=1)
                if t2_feats is not None:
                    t2_embs = F.normalize(t2_feats.float(), p=2.0, dim=1)
                    w2 = min(max(float(args.secondary_teacher_weight), 0.0), 1.0)
                    w1 = 1.0 - w2
                    t_embs = F.normalize(
                        torch.cat([math.sqrt(w1) * t_embs, math.sqrt(w2) * t2_embs], dim=1),
                        p=2.0,
                        dim=1,
                    )
                if kd_scale > 0.0:
                    loss_kd = relational_distillation_loss(embs, t_embs, temperature=args.distill_temp)
                if fkd_scale > 0.0 and kd_projector is not None:
                    proj_embs = F.normalize(kd_projector(embs), p=2.0, dim=1)
                    loss_fkd = (1.0 - (proj_embs * t_embs).sum(dim=1)).mean()
            loss = loss_arc + args.triplet_weight * loss_tri + kd_scale * loss_kd + fkd_scale * loss_fkd

            scaler.scale(loss).backward()
            scaler.unscale_(optimizer)
            clip_params = list(backbone.parameters()) + list(arcface.parameters())
            if kd_projector is not None:
                clip_params += list(kd_projector.parameters())
            torch.nn.utils.clip_grad_norm_(clip_params, 5.0)
            scaler.step(optimizer)
            scaler.update()
            if model_ema is not None and not backbone_frozen:
                model_ema.update(backbone)

            if use_xbm_now:
                xbm.enqueue(embs, labels)

            running_loss += float(loss.item())
            running_arc += float(loss_arc.item())
            running_tri += float(loss_tri.item())
            running_kd += float(loss_kd.item())

        if not backbone_frozen:
            scheduler.step()

        n_steps = len(train_loader)
        train_stats = {
            "epoch": epoch,
            "phase": "warmup" if backbone_frozen else "finetune",
            "loss": round(running_loss / n_steps, 4),
            "arc_loss": round(running_arc / n_steps, 4),
            "tri_loss": round(running_tri / n_steps, 4),
            "kd_loss": round(running_kd / n_steps, 4),
            "elapsed_s": round(time.perf_counter() - t0, 1),
        }

        val_metrics: dict[str, float] = {}
        if val_loader is not None:
            val_metrics = evaluate_open_set(backbone, val_loader, device, idx_to_class=val_ds.idx_to_class)
            score = _selection_score(val_metrics)
            eval_model: nn.Module = backbone
            ema_tag = ""
            if model_ema is not None and not backbone_frozen:
                ema_metrics = evaluate_open_set(model_ema.ema, val_loader, device, idx_to_class=val_ds.idx_to_class)
                ema_score = _selection_score(ema_metrics)
                if ema_score > score:
                    val_metrics = ema_metrics
                    score = ema_score
                    eval_model = model_ema.ema
                    ema_tag = " [EMA]"
            tag = ""
            if score >= best_score or not best_path.exists():
                best_score = score
                save_checkpoint(best_path, eval_model, embedding_dim, epoch, val_metrics, args)
                tag = f"  <-- NEW BEST{ema_tag}"
            split_str = ""
            if "cure_recall_at_1" in val_metrics:
                split_str = (
                    f" | ePillID R@1={val_metrics['epillid_recall_at_1']:.4f} AUC={val_metrics['epillid_roc_auc']:.4f}"
                    f" | CURE R@1={val_metrics['cure_recall_at_1']:.4f} AUC={val_metrics['cure_roc_auc']:.4f}"
                )
            kd_str = f", kd={train_stats['kd_loss']:.3f}" if teacher is not None else ""
            print(
                f"Epoch {epoch:02d}/{args.epochs} [{train_stats['phase']:8s}] "
                f"loss={train_stats['loss']:.4f} (arc={train_stats['arc_loss']:.4f}, tri={train_stats['tri_loss']:.4f}{kd_str}) | "
                f"val R@1={val_metrics['recall_at_1']:.4f} AUC={val_metrics['roc_auc']:.4f} "
                f"sep={val_metrics['separation_mean']:+.4f}{split_str}{ema_tag} [{train_stats['elapsed_s']:.1f}s]{tag}",
                flush=True,
            )
        else:
            save_checkpoint(best_path, backbone, embedding_dim, epoch, train_stats, args)
            print(
                f"Epoch {epoch:02d}/{args.epochs} [{train_stats['phase']:8s}] "
                f"loss={train_stats['loss']:.4f} [{train_stats['elapsed_s']:.1f}s]"
            )

        save_checkpoint(
            last_path,
            backbone,
            embedding_dim,
            epoch,
            val_metrics or train_stats,
            args,
            extra_state={
                "arcface_state_dict": arcface.state_dict(),
                "optimizer_state_dict": optimizer.state_dict(),
                "scheduler_state_dict": scheduler.state_dict(),
            },
        )
        history.append({**train_stats, "val": val_metrics})

    args.output_dir.mkdir(parents=True, exist_ok=True)
    (args.output_dir / "training_history.json").write_text(json.dumps(history, indent=2), encoding="utf-8")
    print(f"\nTraining complete! Best checkpoint saved to: {best_path}")

    if args.export_onnx:
        import export_android_model

        onnx_out = args.onnx_output or (args.output_dir / "mobilenet_v3_large_embedder.onnx")
        export_android_model.export_model(onnx_out, checkpoint_path=best_path, image_size=args.image_size)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
