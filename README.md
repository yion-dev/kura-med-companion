# Kura

A private, 100% on-device voice-first Android medication companion that reads seniors' medicine labels & blister packs, reminds them in their preferred language with lock-screen alarms, checks allergy/duplicate-ingredient risks offline, and visually verifies they are holding the right pill.

Built for the YAI "AI for Good" hackathon (University). Submission deadline: **Sat 9 Jan 2027, 23:59 SGT**.

## Folder layout

| Folder | What's in it |
|---|---|
| `android/` | The Android app (**Kura**, Kotlin + Jetpack Compose, ONNX Runtime with XNNPACK, ML Kit Text Recognition Latin + Chinese & Barcode Scanning, CameraX, Android TTS, full-screen Doze-safe `AlarmManager` alarms, Emergency Medical ID card, 3D Pill Studio). |
| `ml/` | Metric-learning embedder trainer (`train_pill_embedder.py`), neural pill segmenter trainer (`train_pill_segmenter.py`), dataset prep (`prepare_pill_dataset.py`), SEA drug catalog compiler (`build_sea_drug_catalog.py`), dynamic-batch & FP16-weight ONNX exporter (`export_android_model.py`), head-to-head benchmark suite (`benchmark_v4_vs_v5.py`, `evaluate.py`), and 21 unit tests. |
| `docs/` | Submission documents: process log, evidence, success measures, test results, responsible-AI check. |
| `reports/`, `research_notes/` | Background research. |
| `ideas.md`, `problem-statements.md` | Idea shortlist and problem research. |

## Build & Run

```bash
# Build universal debug APK (works on both emulator and physical phones)
make build

# Build shrunken R8 split-ABI release APKs for physical phones (arm64-v8a / armeabi-v7a)
make release-phone

# Build, install, and launch on connected device or emulator
make run

# Run Python ML unit tests and Android JVM unit tests
make test
```

## How the AI & Privacy Architecture Works (Implemented)

Everything runs **100% on-device** with **zero `INTERNET` permission** and **`android:allowBackup="false"`** in `AndroidManifest.xml` — medicines, embeddings, photos, and Medical ID stay strictly inside private app storage (`filesDir/medicines.json` + private photo folders).

1. **Read Labels, Blister Packs & Prescriptions (Offline OCR + Barcode + 7,448-Drug SEA Catalog):**
   - Live zero-copy YUV CameraX capture → **ML Kit Barcode Scanning** (`EAN-13/8`, `UPC-A/E`, `DataMatrix`, `Code-128`) + **ML Kit Text Recognition** (Latin by default + opt-in Chinese OCR) + pure-Kotlin `4×4` CLAHE foil glare enhancer (`PackScannerHelper.kt`).
   - Deterministic pharmacy rule parser (`LabelParser.kt`) supporting **English, Chinese, Malay, and Thai** dosing/frequency/meal/PRN wording (e.g. `OD`/`BD`/`TDS`/`PRN`, `每日三次`/`饭后`, `sehari`/`selepas makan`/`apabila perlu`, `วันละ 3 ครั้ง`/`หลังอาหาร`/`เมื่อมีอาการ`) + multi-drug prescription sheets.
   - Compiled **7,448-entry Southeast Asian offline drug catalog** (`sea_drug_catalog.tsv`, `623 KB` from Singapore HSA, Malaysia NPRA, Thailand NLEM 2567 & MoPH OTC) with **2,251 WHO ATC allergy-class tags**, **147 G6PD-deficiency flags**, 1-edit OCR typo repair, combo-drug splitting, duplicate active-ingredient alerts, and **unsaved pack identification** right from the center `SCAN` button.
2. **Remind, Speak Aloud & Accessibility (On-device):**
   - Exact Doze-safe `AlarmManager` routine reminders with CPU/screen `WakeLock`, full-screen lock-screen alarm UI (`AlarmRingingActivity.kt` + `MedicationAlarmService.kt`, looping `USAGE_ALARM` audio, vibration, TTS ducking, 10-min snooze, boot/timezone/package-replace rescheduling, and 10-second lock-screen test tool in Settings).
   - On-device Android `TextToSpeech` + optional 4-language UI (**English, 中文, Bahasa Melayu, தமிழ்**), Large/Extra-Large text scaling, **High-Contrast Dark**, and **Warm Paper Editorial Daylight Light** with organic ambient gradients (default remains Obsidian Dark + Standard text + English).
   - Full-screen **Emergency Medical ID Card** (88 inclusive allergies, 90 medical conditions, 1-tap caregiver dial, read aloud, Android Emergency Info clipboard shortcut & offline share).
3. **Check the Pill (3-Model On-Device Neural Vision Stack, `25.4 MB` total):**
   - **Stage 1 — Tiny Neural Pill Segmenter (`pill_segmenter_160.onnx`, `3.36 MB`, `2.3 ms` CPU):** Truncated MobileNetV3-Large FPN (`160×160`) trained on 14,036 pills composited onto bare palms, white-on-white counters, patterned cloth, and real CURE backgrounds (`0.9792` IoU / `100%` pass vs `0.4059` IoU heuristic Lab+Sobel, with seamless fallback).
   - **Stage 2 — Dual-Model Shutter Ensemble (`CURRENT_FEATURE_VERSION = 10`):**
     - **Live CameraX hover (`4.4 ms`):** Runs only fast fine-tuned `288×288` **MobileNetV3-Large (`pill_288_v4`, `11.69 MB`, `960-d`, `ResidualGeM2d`)** against the primary `960-d` slice of enrolled embeddings.
     - **Final shutter & enrollment (`~105 ms` total):** Reuses the exact normalized `[4, 3, 288, 288]` buffer across **`pill_288_v4` (`65%`) + `ConvNeXt-Femto v6` Multi-Scale FP16-weights (`10.29 MB`, `512-d`, `35%`)**, fused into one L2-normalized `1,472-d` vector, combined with shadow-resistant `4×6×6` CIE Lab color (`20%`), PCA shape (`10%`), and `0/90/180/270°` CLAHE+unsharp imprint OCR.
   - **Safety-First Open-Set Gating:** Classifies as **Match**, **Wrong Medicine**, **Not Sure**, or **No Match** using strict multi-pill margin and single-pill gates (`0.54` combined, `0.42` neural floor, `0.05` margin; `0.62` / `0.50` for single-pill cabinets).

## Verified Benchmark Highlights (Unseen Pill Classes)

| Pipeline | Clean Unseen R@1 / AUC | Gap (`p10−p95`) | Real Uncropped CURE (600q) Top-1 / Auto-Match | Unknown Impostor FA (300q) |
| :--- | :---: | :---: | :---: | :---: |
| ImageNet MobileNetV3 Baseline | `52.4%` / `0.8412` | — | — | — |
| `pill_288_v4` + Heuristic Lab+Sobel | `83.5%` / `0.9726` | `-0.0118` | `81.4%` / `52.2%` *(500q)* | — *(2.80% wrong)* |
| `pill_288_v4` + Neural Segmenter | `83.5%` / `0.9726` | `-0.0118` | `92.0%` / `66.3%` | `4.00%` |
| **`v4 + ConvNeXt v6` Ensemble + Neural Segmenter (Deployed)** | **`84.9%` / `0.9750`** | **`+0.0001`** | **`94.5%` / `71.5%`** | **`2.67%` (-33%)** |

## Current Limitations & Next Validation Steps

- **Real-phone field & human usability log:** Automated unseen-pill benchmarks are logged in `docs/test-results.md`; next step is logging 20+ real local Singapore/SEA labels, 20+ real phone pill checks, and 8+ usability test sessions before final submission.
- **Safety scope:** Kura is an experimental visual aid, not a certified medical device. Visually identical plain white tablets without readable imprints cannot be separated by vision alone — always verify against original packaging or use the built-in Bottle/Blister OCR & Barcode check.
