# Training Kura's On-Device Pill Vision Models

This pipeline trains Kura's 3-model on-device CNN + DINOv2-Small ViT vision stack (`35.19 MB` ONNX total):
1. **Tiny Neural Pill Segmenter (`train_pill_segmenter.py` → `pill_segmenter_160.onnx`, `3.36 MB`, `2.3 ms`):** Truncated MobileNetV3-Large FPN (`160×160`).
2. **Primary Pill Embedder (`train_pill_embedder.py` → `mobilenet_v3_large_embedder.onnx`, `6.06 MB` FP16-wt, `3.8 ms` hover):** `288×288` MobileNetV3-Large (`960-d`, `ResidualGeM2d`) distilled from an `87.4M` `DINOv2-Base 308px` teacher (`pill_288_v6_dinob_kd`).
3. **Secondary Shutter Embedder (`dinov2_vits14_280_embedder.onnx`, `25.77 MB` INT8):** `280×280` `DINOv2-Small` Vision Transformer (`512-d`, top 10/12 blocks LLRD, Direct Feature Alignment + Relational KD, EMA, `XBM=4096`) fused `40% / 60%` on shutter into a `1,472-d` L2-normalized vector.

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

Then bump `CURRENT_FEATURE_VERSION` in `android/app/src/main/java/com/medassist/app/PillMatcher.kt` (currently `13`) and rebuild the APK — Kura will automatically re-embed any already-saved pills on next launch!
