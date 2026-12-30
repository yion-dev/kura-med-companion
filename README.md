# Kura

A private, 100% on-device voice-first Android medication companion that reads seniors' medicine labels & blister packs, reminds them in their preferred language with lock-screen alarms, checks allergy/duplicate-ingredient risks offline, and visually verifies they are holding the right pill.

Built for the YAI "AI for Good" hackathon (University). Submission deadline: **Sat 9 Jan 2027, 23:59 SGT**.

## Download & Install (Android 8.0+)

Prebuilt installable release packages are published on **[GitHub Releases (`v0.4.0`)](https://github.com/yion-dev/kura-med-companion/releases/latest)** — no build tools required:

| Package | Best For | Direct Download |
| :--- | :--- | :--- |
| **`kura-v0.4.0-arm64-v8a.apk`** *(recommended)* | Most Android phones (64-bit ARM, Android 8.0+) | [Download `arm64-v8a` APK](https://github.com/yion-dev/kura-med-companion/releases/download/v0.4.0/kura-v0.4.0-arm64-v8a.apk) |
| **`kura-v0.4.0-armeabi-v7a.apk`** | Older 32-bit ARM Android phones | [Download `armeabi-v7a` APK](https://github.com/yion-dev/kura-med-companion/releases/download/v0.4.0/kura-v0.4.0-armeabi-v7a.apk) |
| **`kura-v0.4.0.aab`** | Android App Bundle (Play Store / `bundletool`) | [Download `.aab` Bundle](https://github.com/yion-dev/kura-med-companion/releases/download/v0.4.0/kura-v0.4.0.aab) |
| **`kura-v0.4.0-onnx-models.zip`** | All 4 deployed ONNX models (`v6_dinob_kd` CNN + `DINOv2-Small 280px v2` INT8 ViT + `pill_segmenter_224` + `pill_imprint_ocr_v4`) + AS-Norm cohort + SEA drug catalog | [Download ONNX Models Zip](https://github.com/yion-dev/kura-med-companion/releases/download/v0.4.0/kura-v0.4.0-onnx-models.zip) |
| **`kura-v0.4.0-pytorch-checkpoints.zip`** | Best `.pt` training checkpoints + benchmark histories | [Download PyTorch Checkpoints Zip](https://github.com/yion-dev/kura-med-companion/releases/download/v0.4.0/kura-v0.4.0-pytorch-checkpoints.zip) |

**How to install on an Android phone:**
1. Download **`kura-v0.4.0-arm64-v8a.apk`** from the link above on your Android device (or transfer via USB / `adb install`).
2. Tap the downloaded `.apk` file. If prompted, allow **Install unknown apps** for your browser or Files app.
3. Open **Kura**, grant **Camera** and **Notifications / Alarms** permissions, and start scanning — the app works **100% offline** (it declares no `INTERNET` permission).

> **Note on signing:** Prebuilt hackathon release artifacts are signed with the project debug keystore for direct phone sideloading and evaluation. To verify integrity, check `SHA256SUMS.txt` attached to the GitHub Release.

## Folder Layout

| Folder | What's in it |
|---|---|
| `android/` | The Android app (**Kura**, Kotlin + Jetpack Compose, ONNX Runtime with XNNPACK, ML Kit Text Recognition Latin + Chinese & Barcode Scanning, CameraX, Android TTS, full-screen Doze-safe `AlarmManager` alarms, Emergency Medical ID card, 3D Pill Studio). |
| `ml/` | Metric-learning embedder trainer (`train_pill_embedder.py`), neural pill segmenter trainer (`train_pill_segmenter.py`), dataset prep (`prepare_pill_dataset.py`), SEA drug catalog compiler (`build_sea_drug_catalog.py`), dynamic-batch & FP16-weight ONNX exporter (`export_android_model.py`), head-to-head benchmark suite (`benchmark_v4_vs_v5.py`, `evaluate.py`), and 21 unit tests. |
| `docs/` | Submission documents: project summary, process log, evidence, competitors, research, success measures, test results, responsible-AI check. |
| `research_notes/` | Detailed Kura medication-assistant background research notes. |

## Build & Run from Source

```bash
# Build universal debug APK (works on both emulator and physical phones)
make build

# Build shrunken R8 split-ABI release APKs for physical phones (arm64-v8a / armeabi-v7a)
make release-phone

# Build release Android App Bundle (.aab) for Play Store / bundletool
make bundle

# Build, install, and launch on connected device or emulator
make run

# Run Python ML unit tests and Android JVM unit tests
make test
```

## How the AI & Privacy Architecture Works (Implemented)

Everything runs **100% on-device** with **zero `INTERNET` permission** and **`android:allowBackup="false"`** in `AndroidManifest.xml` — medicines, embeddings, photos, and Medical ID stay strictly inside private app storage (`filesDir/medicines.json` + private photo folders). Kura uses **zero generative LLMs**, giving a **`0%` generative hallucination rate** on drug facts, schedules, and safety warnings.

1. **Read Labels, Blister Packs & Prescriptions (Offline OCR + Barcode + GS1 Expiry + 7,448-Drug SEA Catalog):**
   - Live zero-copy YUV CameraX capture → **ML Kit Barcode Scanning** (`EAN-13/8`, `UPC-A/E`, **GS1 DataMatrix** with deterministic `(01)` GTIN-14 ↔ EAN-13 matching, `(17)` **Expiry Date / EXPIRED warnings**, and `(10)` Lot/Batch, `Code-128`) + **ML Kit Text Recognition** (Latin by default + opt-in Chinese OCR) + pure-Kotlin `4×4` CLAHE foil glare enhancer (`PackScannerHelper.kt`).
   - Deterministic pharmacy rule parser (`LabelParser.kt`) supporting **English, Chinese, Malay, and Thai** dosing/frequency/meal/PRN wording (e.g. `OD`/`BD`/`TDS`/`PRN`, `每日三次`/`饭后`, `sehari`/`selepas makan`/`apabila perlu`, `วันละ 3 ครั้ง`/`หลังอาหาร`/`เมื่อมีอาการ`) + multi-drug prescription sheets.
   - Compiled **7,448-entry Southeast Asian offline drug catalog** (`sea_drug_catalog.tsv`, `623 KB` from Singapore HSA, Malaysia NPRA, Thailand NLEM 2567 & MoPH OTC) with **2,251 WHO ATC allergy-class tags**, **147 G6PD-deficiency flags**, 1-edit OCR typo repair, combo-drug splitting, duplicate active-ingredient alerts, and **unsaved pack identification** right from the center `SCAN` button.
2. **Remind, Speak Aloud & Accessibility (On-Device):**
   - Exact Doze-safe `AlarmManager` routine reminders with CPU/screen `WakeLock`, full-screen lock-screen alarm UI (`AlarmRingingActivity.kt` + `MedicationAlarmService.kt`, looping `USAGE_ALARM` audio, vibration, TTS ducking, 10-min snooze, boot/timezone/package-replace rescheduling, and 10-second lock-screen test tool in Settings).
   - On-device Android `TextToSpeech` + optional 4-language UI (**English, 中文, Bahasa Melayu, தமிழ்**), Large/Extra-Large text scaling, **High-Contrast Dark**, and **Warm Paper Editorial Daylight Light** with organic ambient gradients (default remains Obsidian Dark + Standard text + English).
   - Full-screen **Emergency Medical ID Card** (88 inclusive allergies, 90 medical conditions, 1-tap caregiver dial, read aloud, Android Emergency Info clipboard shortcut & offline share).
3. **Check the Pill (4-Model On-Device Flagship Stack + AS-Norm Calibration + Multi-Pill Spotlight, `37.66 MB` ONNX + `369 KB` INT8 cohort, `CURRENT_FEATURE_VERSION = 14`):**
   - **Stage 1 — Tiny Neural Pill Segmenter v2 (`pill_segmenter_224.onnx`, `1.93 MB` FP16-weights, `5.9 ms` CPU):** Truncated MobileNetV3-Large + Lite-ASPP + FPN (`224×224`) trained on multi-scale (`0.16–0.88`) pills composited onto bare palms (across skin tones), white-on-white counters, patterned cloth, finger-pinch occlusions, translucent gelcaps, and empty/distractor hard negatives (**`0.9768` IoU / `0.9704` small-pill IoU / `0.9703` occluded+translucent IoU / `0.0%` empty-frame FP / `0/232` CURE border leaks**), with bilinear soft-mask rim feathering, single-pill enrollment guard, multi-pill (`2–5` separated pills) full-photo spotlight map, and Lab+Sobel fallback.
   - **Stage 2 — Dual-Teacher (`0.6×DINOv2-Base + 0.4×DINOv2-Large-Reg`, `391M`, `91.04%` R@1 / `0.9558` CURE AUC)-Distilled Flagship CNN + ViT Shutter Ensemble (`31.84 MB`):**
     - **Live CameraX hover (`3.8 ms`):** Runs only fast DINOv2-Base-distilled `288×288` **MobileNetV3-Large (`pill_288_v6_dinob_kd`, `6.06 MB`, `960-d`, `ResidualGeM2d`)** against the primary `960-d` slice of enrolled embeddings (`85.09%` clean R@1 / `+0.0179` gap / `0.00%` wrong-pill rate across 600 raw CURE queries).
     - **Final shutter & enrollment (`~340 ms` CPU bs4, 4-thread ONNX):** Applies **foreground-only Gray-World illuminant normalization** (preserving the exact neutral background), runs 4-rotation TTA across **`pill_288_v6_dinob_kd` (`288px` CNN, `40%`) + Dual-Teacher-distilled `DINOv2-Small v2` ViT (`280px`, `res_gem`, `25.78 MB` INT8, `512-d`, `60%`)**, fused into one L2-normalized `1,472-d` vector, combined with Gray-World `4×6×6` CIE Lab color (`14%`), PCA shape (`8%`), and `75/25` enrolled prototype centroid blending.
   - **Stage 3 — Dedicated Pill Imprint OCR (`pill_imprint_ocr_v4.onnx`, `3.89 MB` FP16-weights, `28 ms` bs4) + ML Kit fallback:** Runs PCA-aligned, `5×5` local relief-enhanced 3-band strip extraction (center + top/bottom halves for split-score two-line stamps like `APO / 500` or `PD / 156`) with CTC decoding and strict OCR-confusion-aware dose-number protection (`+0.10` match / `-0.16` conflict).
   - **Safety-First Open-Set Gating + AS-Norm Calibration (`asnorm_cohort_256.bin`, `369 KB` INT8):** Normalizes every shutter match against a strictly training-only 256-pill reference impostor cohort (`top-50` hardest impostors, `z ≥ 4.6` multi / `z ≥ 5.0` single) alongside strict combined, neural, color, shape, and margin gates (`0.53` combined, `0.45` neural, `0.07` margin; `0.59` / `0.46` / `0.65` color for 1-pill cabinets) — achieving **`98.67%` 10-pill Top-1, `85.50%` Auto-Match, `0.00%` (0/600) Wrong-Pill Rate, `3.00%` Unknown Impostor FA**, and **`0.34%` 1-pill FA** on real uncropped smartphone CURE photos.

## Verified Benchmark Highlights (Unseen Pill Classes)

| Pipeline | Clean Unseen R@1 / AUC | Messy Palm/Table R@1 / AUC | Wild CURE R@1 / AUC | Zero-Overlap Gap (`p10−p95`) |
| :--- | :---: | :---: | :---: | :---: |
| ImageNet MobileNetV3 Baseline | `52.36%` / `0.8412` | — | `53.45%` / `0.6949` | — |
| `pill_288_v4` + Heuristic Lab+Sobel | `83.49%` / `0.9726` | `82.74%` / `0.9707` | `84.05%` / `0.9070` | `-0.0118` |
| `65% v5_dinokd + 35% ConvNeXt v6` *(v0.1.0)* | `84.91%` / `0.9744` | `84.34%` / `0.9727` | `85.78%` / `0.9250` | `-0.0034` / `-0.0103` |
| `pill_288_v6_dinob_kd` solo *(live hover, `3.8 ms`)* | `85.09%` / `0.9777` | `84.34%` / `0.9748` | `85.34%` / `0.9232` | `+0.0179` / `+0.0064` |
| `65% v6_dinob_kd + 35% EVA-02-Tiny 336px` *(v0.2.0)* | `86.04%` / `0.9783` | `85.38%` / `0.9759` | `88.36%` / `0.9390` *(messy `86.21%`)* | `+0.0193` / `+0.0138` |
| `40% v6_dinob_kd + 60% DINOv2-Small v1 INT8` *(v0.3.0)* | `87.36%` / `0.9822` | `87.45%` / `0.9819` | `89.22%` / `0.9510` *(SegV2 real `97.41%`)* | `+0.0511` / `+0.0468` |
| **`40% v6_dinob_kd + 60% DINOv2-Small v2 INT8` (Deployed v0.4.0)** | **`88.02%` / `0.9762`** *(ePillID **`88.65%` / `0.9927`**)* | — | **`98.28%`** *(real SegV2 CURE; 10-pill Top-1 **`98.67%`**, **`0.00%`** wrong)* | `+0.0362` |

Full benchmark tables (including paired 600-query real uncropped CURE cabinet tests, Segmenter v2 edge-case ablations, and AS-Norm cohort calibration) and unit test coverage (`21` Python ML tests + `71` Android JVM tests) are documented in [`docs/test-results.md`](docs/test-results.md).

## Current Limitations & Next Validation Steps

- **Real-phone field & human usability log:** Automated unseen-pill benchmarks are logged in `docs/test-results.md`; next step is logging 20+ real local Singapore/SEA labels, 20+ real phone pill checks, and 8+ usability test sessions before final submission.
- **Safety scope:** Kura is an experimental visual aid, not a certified medical device. Visually identical plain white tablets without readable imprints cannot be separated by vision alone — always verify against original packaging or use the built-in Bottle/Blister OCR & Barcode check.
