# Kura ML Pipeline & Benchmarks

On-device model training, ONNX export, SEA drug catalog compilation, and open-set evaluation harness for **Kura**'s two computer-vision pipelines: **medicine label / blister OCR** and **visual pill verification**.

Use Python 3.10–3.12 (3.11 recommended).

## Install

Run the setup script (works from inside `ml/` or from a parent repository):

```bash
./setup.sh
source .venv/bin/activate       # Windows: .venv\Scripts\activate
```

`setup.sh` creates `.venv` and installs **CPU-only PyTorch wheels** before installing `requirements.txt`, avoiding the much larger CUDA build. The first run downloads EasyOCR and MobileNetV3 weights and caches them locally. For NVIDIA GPU support, install `torch` and `torchvision` from [pytorch.org](https://pytorch.org/get-started/locally/) before running `pip install -r requirements.txt`.

## 1. Read a Medicine Label

Take a sharp, well-lit photo with the label filling the frame:

```bash
python label_reading.py path/to/label.jpg
python label_reading.py path/to/label.jpg --json
python label_reading.py path/to/label.jpg --enhance --try-all-rotations
python label_reading.py path/to/label.jpg --languages en,ch_sim
```

Features:
- Applies EXIF auto-orientation and warns on blur, poor lighting, or strong glare.
- Automatically checks `90° / 180° / 270°` rotations when upright text confidence is low (disable with `--no-auto-rotate`, or always check all 4 with `--try-all-rotations`).
- Optional `--enhance` (CLAHE contrast enhancement) for low-contrast bottles.
- Returns bounding boxes, reading-order lines, and unverified regex hints for dosages, timing, and expiry/lot codes.
- `--json` writes **strictly valid JSON** to `stdout` (warnings and disclaimers go to `stderr`).

## 2. Compare Pill Photos

Put several photos of each physical pill in a folder (different angles, lighting, and backgrounds) and enroll with a distinct name:

```bash
python pill_matching.py enroll --name vitamin_a path/to/vitamin_a_photos/
python pill_matching.py enroll --name tablet_b path/to/tablet_b_photos/
python pill_matching.py enroll --name vitamin_a extra_photo.jpg --append
python pill_matching.py list
python pill_matching.py match path/to/held_out_photo.jpg
python pill_matching.py remove --name tablet_b
```

Features:
- Automatically detects, square-crops, and neutral-masks (`(124, 116, 104)`) the pill foreground before feature extraction so background tables/hands don't dominate (use `--no-crop` to compare against raw full-frame matching).
- Combines 4-rotation `288×288` neural embeddings (`70%`, supporting `--checkpoint` for fine-tuned checkpoints such as `checkpoints/pill_288_v5_dinokd/best_pill_embedder.pt` and `checkpoints/convnext_femto_288_v6/best_pill_embedder.pt`) with a foreground-masked `4×6×6` soft trilinear CIE Lab color histogram (`20%`) and PCA shape ratio (`10%`) — matching the Android app's exact scoring weights and thresholds so `evaluate.py` calibration carries over directly.
- Classifies each query as `match`, `uncertain` (top-1 and top-2 margin `< 0.05`, color/shape mismatch, or a single-pill gallery scoring below the stricter `0.62` combined / `0.50` neural / `0.65` color gates), or `no_match` (below `0.54` combined or `0.42` neural floor) instead of blindly forcing a match.
- Stores embeddings in `gallery/` next to `pill_matching.py` by default (override with `--gallery`).
- Prevents accidental overwrites on re-enrollment (requires `--append` or `--overwrite`).
- `match` outputs strictly valid JSON to `stdout` (warnings and disclaimers go to `stderr`).

## 3. Batch Evaluation & Threshold Calibration

Measure accuracy, false-accept rate, and genuine vs. impostor score separation automatically instead of logging photos by hand:

```bash
# Folder layout:
#   data/enroll/<pill_name>/*.jpg
#   data/test/<pill_name>/*.jpg
#   data/test/_unknown/*.jpg      (optional distractors / look-alikes)
python evaluate.py pills \
  --enroll-dir data/enroll \
  --test-dir data/test \
  --checkpoint checkpoints/pill_288_v5_dinokd/best_pill_embedder.pt \
  --compare-no-crop \
  --markdown-out test-results.md
```

For label OCR evaluation, create a JSON manifest (`[{"image": "label1.jpg", "expected_terms": ["ibuprofen", "200 mg"]}]`) and run:

```bash
python evaluate.py labels --manifest data/labels_manifest.json
```

## 4. Run Tests

```bash
python -m unittest discover -s tests -v
```

## Known Limitations & Safety Notice

- These scripts are **research prototypes**, not medical devices. Always verify labels and pills against original packaging or pharmacist instructions.
- Cover personal names and prescription identifiers before sharing label photos.
- Default matching thresholds (`--threshold 0.72`, `--min-margin 0.04`) are starting heuristics; calibrate them on your own test photos (including look-alike pills on varied backgrounds) using `evaluate.py`.
- Visually identical white/round tablets differentiated only by debossed imprints cannot be reliably separated by generic ImageNet embeddings alone; that requires high-resolution imprint OCR or specialized metric-learning models.
- EasyOCR is convenient on a laptop but heavy for Android; once feasibility is validated, benchmark on-device alternatives (e.g., Google ML Kit Text Recognition, PaddleOCR mobile, or TFLite/ONNX models).
