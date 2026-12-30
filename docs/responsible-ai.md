# Responsible-AI Check

## 1. Why AI is the right tool — and where it isn't
- **Where AI is genuinely needed:**
  - Reading messy, curved, glared pharmacy bottles and foil blister strips (`ML Kit Text Recognition` + `4×4` CLAHE foil enhancement).
  - Segmenting a loose pill held in a bare palm, between fingers, or on a white/patterned table (`pill_segmenter_224.onnx`, `1.93 MB` FP16-weights, `97.7%` IoU, `97.0%` occluded/translucent IoU, `0.0%` empty-frame FP, `0/232` CURE border leaks vs `40.6%` heuristic).
  - Visually distinguishing a user's own enrolled tablets/capsules by fine shape, color, texture, and debossed imprint (`40% MobileNetV3-Large v6_dinob_kd 288px CNN + 60% Dual-Teacher DINOv2-Small v2 280px INT8 ViT` shutter ensemble + `369 KB` AS-Norm cohort calibration + `3.89 MB` dedicated `PP-OCRv4` CTC debossed imprint recognizer).
- **Where AI is deliberately NOT used (100% deterministic code):**
  - No generative LLM is ever used to summarize drugs, invent schedules, or give clinical advice — eliminating hallucination risk.
  - Dosage parsing (`LabelParser.kt`), barcode verification (`PackScannerHelper.kt`), WHO ATC allergy cross-reactivity & G6PD checks (`DrugCatalog.kt`), reminder scheduling (`AlarmManager`), and open-set safety gating (`PillMatcher.decideMatch`) are 100% deterministic, unit-tested code.
  - The user always reviews and confirms every extracted label field before saving.

## 2. What happens when the AI is wrong (Failure Modes & Mitigations)
| Failure Mode | Potential Harm | Built-In Safeguard |
| :--- | :--- | :--- |
| Visually similar plain white tablets | Confusing two medications | **Open-set margin rejection (`MIN_MARGIN = 0.07`) + AS-Norm 256-pill cohort Z-score gate (`z ≥ 4.6` multi / `z ≥ 5.0` single)** + foreground Gray-World color/shape conflict dampening + dedicated `PP-OCRv4` debossed imprint OCR with dose-strength conflict protection → defaults to **"Not Sure"** instead of guessing. |
| Scanning a pill not in the user's cabinet | False reassurance on an unknown tablet | Dual-Teacher CNN + DINOv2-Small v2 shutter ensemble (`40% v6_dinob_kd + 60% DINOv2-Small v2 280px INT8`) + Segmenter v2 + AS-Norm achieves **`98.67%` Top-1**, **`85.50%` Auto-Match**, **`0.00%` wrong-pill auto-match rate (0/600)**, **`3.00%` unknown-impostor FA**, and **`0.34%` 1-pill FA** on real uncropped CURE cabinets. |
| Holding the wrong scheduled pill during an alarm | Taking the wrong dose at that time slot | **Wrong Medicine** red alert explicitly names the pill held vs. the medicine scheduled for that reminder slot. |
| Blurry, dark, or glared photo | Unreliable matching or misread OCR | Live CameraX quality gates reject blurry/dark/glared frames before enrollment; `4×4` CLAHE + unsharp mask + `0/90/180/270°` imprint OCR; deterministic barcode scanning bypasses OCR errors completely when a barcode is present. |
| Misread OCR drug name (e.g. `Buprofenn`) | Missing allergy or duplicate-ingredient alert | 3-tier `DrugCatalog` resolution with 1-edit OCR fuzzy repair + combo-drug splitting (`+`/`/`) checks every active ingredient against 88 allergies and 90 conditions (including `G6PD Deficiency`). |
| Unsaved bottle/blister scanned by mistake | User doesn't know what a loose pack is | `identifyUnenrolledPack` shows **`NOT IN YOUR CABINET · IDENTIFIED`** with offline drug purpose, allergy/duplicate warnings, and spoken summary — never pretending it is an enrolled prescription. |

## 3. Privacy & Data Protection
- **Zero network capability by architecture:** `android/app/src/main/AndroidManifest.xml` declares **no `INTERNET` permission** at all and sets **`android:allowBackup="false"`**. Even a future code bug cannot accidentally upload patient names, NRIC/clinic labels, pill photos, or Medical ID to any server or cloud backup.
- **Private local storage only:** Medicines, embeddings, captured label/pill photos, and Medical ID live strictly in Android's sandboxed `filesDir`. Deleting a medicine or tapping **Erase all local data & reset** permanently deletes all associated files.
- **No external APIs / no third-party telemetry:** Zero analytics SDKs, zero ad SDKs, zero cloud LLM/vision APIs. Sharing a Medical ID summary only happens when the user explicitly taps **Share** via Android's native Share Sheet.

## 4. Fairness & Accessibility
- **Skin tone & real-home surfaces:** Neural Pill Segmenter v2 (`pill_segmenter_224.onnx`, `1.93 MB`) was explicitly trained across light, medium, and deep palm skin tones (with palm crease lines and finger-pinch occlusions), white-on-white counters, translucent gelcaps, patterned cloth, empty-frame hard negatives, and real CURE backgrounds — achieving `97.7%` IoU (`97.0%` occluded/translucent, `0.0%` empty-frame FP) so seniors who hold pills in their hand are served equally well regardless of skin tone or tabletop.
- **Language inclusivity (Singapore & SEA):** Voice guidance (TTS) and opt-in on-screen UI support **English, Mandarin (`中文`), Malay (`Bahasa Melayu`), and Tamil (`தமிழ்`)**. Label parsing supports **English, Chinese, Malay, and Thai** dosing instructions, backed by official Singapore HSA, Malaysia NPRA, and Thailand NLEM/MoPH drug databases (`7,448` entries).
- **Low vision & outdoor legibility:** Opt-in **Large (`1.18×`) / Extra-Large (`1.35×`)** text scaling, **High-Contrast Dark**, and **Warm Paper Editorial Daylight Light** (`16.8:1` WCAG AAA ink contrast without harsh blue-white glare), plus large `≥ 48 dp` touch targets and voice-first confirmation on every verdict.
- **Known fairness gap (disclosed honestly):** Vision training data (`ePillID` + `CURE`) is US-sourced; local Singapore/SEA generic tablets are represented in the text/drug catalog (`7,448` entries) and multi-modal color/shape/imprint pipeline, and collecting local SEA pill photos is our top post-hackathon dataset priority.

## 5. Preventing Over-Reliance
- Kura explicitly states in onboarding, Terms & Conditions, and low-confidence verdicts that it is an **experimental visual aid, not a certified medical device**.
- It **never** says `"safe to take"`, never diagnoses conditions, and never alters dosages.
- Every enrolled pill requires user-captured reference photos and user-confirmed label fields; whenever confidence or margin is borderline, Kura defaults to **"Not Sure — check your bottle label or ask a pharmacist/caregiver"**.

## 6. Sustainability, Cost & Maintenance
- **Operating cost = `$0 / month`:** Because all inference (ONNX Runtime + ML Kit + TTS) and drug lookups (`623 KB` TSV) run 100% on-device, Kura incurs **zero cloud GPU, API, or server hosting costs** regardless of user count, and works in offline environments (HDB lifts, clinics, rural areas).
- **Maintenance:** Updating the offline SEA drug catalog is a single reproducible script (`ml/build_sea_drug_catalog.py`) pulling open government datasets (SG `data.gov.sg`, MY `data.gov.my`, TH NLEM/TMT). Model upgrades migrate existing users' saved pill embeddings automatically on-device via `CURRENT_FEATURE_VERSION`.
