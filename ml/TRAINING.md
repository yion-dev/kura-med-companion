# Training Kura's On-Device Pill Vision Models

This pipeline trains Kura's 3-model on-device vision stack (`19.74 MB` ONNX total):
1. **Tiny Neural Pill Segmenter (`train_pill_segmenter.py` → `pill_segmenter_160.onnx`, `3.36 MB`, `2.3 ms`):** Truncated MobileNetV3-Large FPN (`160×160`).
2. **Primary Pill Embedder (`train_pill_embedder.py` → `mobilenet_v3_large_embedder.onnx`, `6.09 MB` FP16-wt, `4.2 ms` hover):** `288×288` MobileNetV3-Large (`960-d`, `ResidualGeM2d`) trained with Sub-Center ArcFace (`K=2`) + Batch-Hard Cosine Triplet + XBM + DINOv2-Small knowledge distillation (`pill_288_v5_dinokd`).
3. **Secondary Shutter Embedder (`convnext_femto_v6_embedder.onnx`, `10.29 MB` FP16-wt):** `288×288` Multi-Scale `ConvNeXt-Femto` (`512-d`, EMA, LLRD, `m=0.45`, `XBM=4096`) fused `65% / 35%` on shutter into a `1,472-d` L2-normalized vector.

---

## 0. Hardware Setup (Optional: Enable Your Local GTX 1650 GPU)

Your laptop has an **NVIDIA GeForce GTX 1650 (4 GB VRAM)**, while `.venv` currently has CPU-only PyTorch. To train locally on your GPU (much faster than CPU), swap to CUDA PyTorch inside `ml/.venv`:

```bash
uv pip install --python .venv/bin/python --reinstall \
  torch torchvision --index-url https://download.pytorch.org/whl/cu124
```

Verify CUDA is active:
```bash
.venv/bin/python -c "import torch; print(torch.cuda.is_available(), torch.cuda.get_device_name(0))"
```

*(Alternatively, run the exact same scripts on a free Google Colab T4 GPU — just upload `image_utils.py`, `pill_matching.py`, `prepare_pill_dataset.py`, `train_pill_embedder.py`, and `export_android_model.py`.)*

---

## 1. Download a Pill Dataset

Recommended datasets (you can combine them using `--prefix` + `--append`):

1. **ePillID** (~13k images, ~9.8k pill classes — reference + consumer phone photos):
   - Official repo: https://github.com/usuyama/ePillID-benchmark
   - Kaggle mirror: search `ePillID_data_v1.0`
2. **CURE** (unconstrained multi-background consumer pill photos):
   - Official repo & Google Drive link: https://github.com/suiyiling/Few-shot-pill-recognition
3. **Your own local SG/SEA generic pills** (recommended to mix in 50–100 phone photos arranged as `my_raw_pills/<pill_name>/*.jpg`).

---

## 2. Prepare & Pre-Crop the Dataset

Pre-cropping once with Kura's exact pill cropper + ImageNet-mean neutral background mask `(124, 116, 104)` matches Android inference and makes training ~10× faster. Validation classes are strictly **disjoint** (unseen pill identities):

```bash
# Option A: ePillID
.venv/bin/python prepare_pill_dataset.py \
  --format epillid \
  --input ./data/raw/epillid/classification_data \
  --csv ./data/raw/epillid/all_labels.csv \
  --output ./data/processed

# Option B: CURE or your own folder (<raw_dir>/<pill_name>/*.jpg)
.venv/bin/python prepare_pill_dataset.py \
  --format folder \
  --input ./data/raw/cure \
  --output ./data/processed \
  --prefix cure --append
```

---

## 3. Train MobileNetV3-Large with Sub-Center ArcFace + Triplet Loss

Default PK batch (`12 classes × 3 views = 36`) is sized to fit comfortably in **4 GB VRAM** (GTX 1650) with AMP mixed precision:

```bash
.venv/bin/python train_pill_embedder.py \
  --data-dir ./data/processed \
  --output-dir ./checkpoints/pill_v1 \
  --epochs 25 \
  --warmup-epochs 2 \
  --p-classes 12 --k-views 3 \
  --export-onnx
```

Every epoch reports **open-set metrics on unseen pills**:
- `R@1`: Leave-one-out top-1 retrieval accuracy
- `AUC`: Genuine vs. impostor ROC-AUC
- `sep`: Mean genuine similarity minus mean impostor similarity

---

## 4. Benchmark Baseline vs. Fine-Tuned on Real Phone Photos

```bash
.venv/bin/python benchmark_backbones.py \
  --data-dir ./my_real_pills \
  --checkpoint ./checkpoints/pill_v1/best_pill_embedder.pt \
  --skip-dinov2
```

---

## 5. Deploy Directly to Android

When your fine-tuned checkpoint beats the baseline on real phone photos, export it directly into the Android assets folder:

```bash
.venv/bin/python export_android_model.py \
  --checkpoint ./checkpoints/pill_v1/best_pill_embedder.pt \
  --output ../android/app/src/main/assets/mobilenet_v3_large_embedder.onnx
```

Then bump `CURRENT_FEATURE_VERSION` in `android/app/src/main/java/com/medassist/app/PillMatcher.kt` (currently `11`) and rebuild the APK — Kura will automatically re-embed any already-saved pills on next launch!
