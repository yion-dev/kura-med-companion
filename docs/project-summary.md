# Kura: Project Summary

*YAI "AI for Good" (University) · Deadline: Sat 9 Jan 2027, 23:59 SGT*

---

## The Problem

Seniors in Singapore often take several medicines a day, and many get it wrong.

- **60%** of seniors with a chronic disease don't take their medicines as prescribed, mostly because their routines are complicated.
- **Only 2.6%** of older adults use, or plan to use, a medication reminder app.

There's no shortage of apps. Seniors just don't use them, and none of them checks the moment that matters: **"Am I holding the right pill right now?"**

---

## Our Solution

**Kura** is a 100% on-device, voice-first Android medication companion that **reads your labels & blister packs, reminds you with lock-screen alarms, checks allergy/G6PD/duplicate risks offline, and visually verifies your own pills before you swallow them.**

1. **Set up once.** A senior or caregiver photographs a medicine bottle, blister pack, or prescription sheet (or scans its barcode). Kura reads it offline across **English, Chinese, Malay, and Thai**, enriches it from our **7,448-drug Southeast Asian catalog** (Singapore HSA, Malaysia NPRA, Thailand NLEM & MoPH OTC), flags any **WHO ATC allergy cross-reactivity, G6PD, or duplicate-ingredient risks**, and lets the user confirm every field.
2. **Enrol each pill.** Capture 3–5 photos of each pill. Kura's on-device vision stack isolates the pill and learns its visual fingerprint + debossed imprint.
3. **Get reminded.** At the scheduled time, Kura rings with a Doze-safe lock-screen alarm and speaks in **English, Mandarin (`中文`), Malay (`Bahasa Melayu`), or Tamil (`தமிழ்`)**: *"Time for your morning medicine."*
4. **Check before swallowing.** Hold the pill in your palm or on a table under the camera and Kura speaks the verdict:
   - ✅ **Match:** *"Confirmed. Metformin 500 mg, take 1 tablet after food."*
   - 🚨 **Wrong Medicine:** *"Stop — this looks like Amlodipine, not your scheduled Metformin."*
   - ❓ **Not Sure / No Match:** *"I'm not sure. Please check your bottle label or ask a pharmacist."*

---

## Why It's Different

| Other apps | Kura |
|---|---|
| Only remind you | Remind you **and visually verify the pill in your hand** |
| Try to identify any pill in the world (unreliable) | Compares against **your own enrolled cabinet** with open-set margin rejection |
| Text-heavy, English-only, US drug lists | **Voice-first**, 4-language UI & TTS (`EN/中文/BM/தமிழ்`), EN/ZH/MS/TH label parser, **7,448-drug SEA catalog** |
| Send health data to cloud servers / LLMs | **Zero `INTERNET` permission** & **zero generative LLMs (`0%` hallucination rate)** |

---

## How the AI Works (Implemented, 100% On-Device)

| Step | Model / Engine | Size & Latency | Runs Where |
|---|---|---|---|
| Read labels, blister packs & barcodes | **ML Kit Text Recognition** (Latin + opt-in Chinese) + **ML Kit Barcode Scanning** + `4×4` CLAHE foil enhancer + deterministic `LabelParser.kt` & `7,448`-drug SEA catalog | Bundled · `< 1 ms` parse | On the phone |
| Segment pill from palm / tabletop | **Neural Pill Segmenter v2** (`pill_segmenter_224.onnx`, MobileNetV3-Large + Lite-ASPP + FPN, `224×224`, FP16-weights) + bilinear soft rim feathering | `1.93 MB` · `5.9 ms` | On the phone |
| Verify pill identity & calibrate open-set safety | **MobileNetV3-Large (`v6_dinob_kd`, 288px CNN)** (`3.8 ms` live hover, `40%` shutter) + **Dual-Teacher `DINOv2-Small v2` (`280px` INT8 ViT)** (`60%` shutter, 4-thread) + FG Gray-World + `4×6×6` Lab color + PCA shape + `75/25` prototype centroid + **AS-Norm 256-pill INT8 cohort (`369 KB`)** + multi-pill spotlight | `32.2 MB` · `3.8 ms` hover / `~340 ms` shutter | On the phone |
| Read debossed / printed pill imprints | **Dedicated `PP-OCRv4` Mobile CTC ONNX** (`pill_imprint_ocr_v4.onnx`, FP16-weights, PCA-aligned `5×5` relief + 1-line/2-line strips) + ML Kit fallback | `3.89 MB` · `28 ms` bs4 | On the phone |
| Speak results & alarms | **Android On-Device Text-to-Speech** (`EN / 中文 / BM / தமிழ்`) | System | On the phone |

**Where AI is deliberately *not* used:** No generative LLM is ever used — dosage parsing, WHO ATC allergy & G6PD checks, reminder alarms, and open-set safety gating (`PillMatcher.decideMatch`) are 100% deterministic, unit-tested code. A person always confirms every extracted label field, and Kura never says a pill is "safe to take".

---

## Verified Benchmark Results (Unseen Pill Classes)

- **Neural Pill Segmenter v2 (`224px` Lite-ASPP, `1.93 MB` FP16w):** **`0.9768` Mean IoU**, **`0.9704` small-pill IoU**, **`0.9703` occluded/translucent IoU** (`+16.37%` worst-10% over v1), **`0.0%` empty-frame FP** (down from `28.3%`), and **`0/232` real CURE border leaks** (43% smaller than v1).
- **Dual-Teacher Flagship CNN + DINOv2-Small v2 Shutter Ensemble (`40% v6_dinob_kd + 60% DINOv2-Small v2 280px INT8`, `v0.4.0`):** Distilled from a `391M` Dual-Teacher (`0.6×DINOv2-Base + 0.4×DINOv2-Large-Reg`, `91.04%` R@1 / `0.9558` CURE AUC) on `2.24×` Segmenter-v2 CURE data — achieving **`88.02%` unseen R@1**, **`88.65%` / `0.9927` studio ePillID**, and **`98.28%` real Segmenter-v2 wild CURE R@1**.
- **End-to-End Real Uncropped Smartphone 10-Pill Cabinet + AS-Norm Calibration (`369 KB` INT8, 256 train-only pills, `z ≥ 4.6 / 5.0`):** **`98.67%` Top-1**, **`85.50%` Auto-Match**, **`0.00%` (0/600) wrong-pill rate**, **`3.00%` unknown-impostor FA**, and **`0.34%` 1-pill FA** — with 4-thread shutter (`-31%` latency) and hybrid multi-pill (`2–5` pills) full-photo spotlight verification.
- **Automated Tests:** `21/21` Python ML unit tests + `71/71` Android JVM unit tests passing.
- **Next Validation:** Manual 20+ real local Singapore/SEA labels & pills and 8+ human usability sessions logged in [`docs/test-results.md`](test-results.md).

---

## Responsible AI

- **Zero LLM Hallucinations (`0%`):** Strictly deterministic parsing, verified government drug tables, and mandatory user confirmation.
- **Safety-First Refusal:** Low confidence, color/shape conflicts, or narrow margins (`< 0.07`) default to **"Not Sure"**.
- **Privacy by Architecture:** No `INTERNET` permission and `android:allowBackup="false"` in `AndroidManifest.xml`.
- **Accessibility & Fairness:** Trained across skin tones & surfaces, 4 local languages, Large/Extra-Large text, High-Contrast Dark, and Warm Paper Daylight Light.
- **Zero Running Cost (`$0/month`):** Runs offline with no servers or API keys.

---

## One-Line Pitch

> *"Only 2.6% of Singapore seniors use medication apps, and none of them catches the real danger: taking the wrong pill. Kura reads your local medicine labels, checks allergies offline, reminds you in your language, and visually verifies the pill in your hand — 100% on your phone with zero internet and zero LLM hallucinations."*
