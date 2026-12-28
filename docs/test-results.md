# Test Results

## 1. Automated ML & Software Verification (Measured)

### 1A. Pill Embedder & Dual-Model Ensemble (165 Strictly Unseen Pill Classes, 1,060 Images)

| Model / Stage | Clean Unseen R@1 / AUC | ePillID R@1 / AUC | CURE (Wild) R@1 / AUC | Messy Palm/Table R@1 / AUC | Gap (`p10−p95`) | ONNX Size / CPU (`bs1 / bs4`) |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| MobileNetV3-L ImageNet Baseline | `52.36%` / `0.8412` | `52.05%` / `0.8965` | `53.45%` / `0.6949` | — | — | `11.3 MB` · `13.9 ms` |
| `epillid_v1` (224px, ePillID only) | `78.74%` / `0.9778` | `78.74%` / `0.9778` | — | — | `-0.0055` | `11.7 MB` |
| `pill_288_v2` (288px, unweighted CURE) | `80.09%` / `0.9640` | — | `68.53%` / `0.8205` | — | `-0.0376` | `11.7 MB` |
| `pill_288_v3` (+30% CURE + XBM=1024) | `83.40%` / `0.9706` | `82.97%` / `0.9822` | `84.91%` / `0.9014` | `78.30%` / `0.9528` | `-0.0219` | `12.2 MB` |
| `pill_288_v4` (No flips + Mask Aug + `ResidualGeM2d`) | `83.49%` / `0.9726` | `83.33%` / `0.9844` | `84.05%` / `0.9070` | `82.74%` / `0.9707` | `-0.0118` | `11.69 MB` · `4.4 / 16.8 ms` |
| `DINOv2-Small` Teacher (`252px`, top-6 ViT + `[CLS+Patch]`) | `79.81%` / `0.9670` | `78.74%` / `0.9720` | `85.78%` / `0.9432` | — | `-0.0497` | *Teacher only (not shipped)* |
| `pill_288_v5_dinokd` (**DINOv2-distilled MobileNetV3**, FP16-wt) | **`84.34%` / `0.9729`** | **`84.06%` / `0.9865`** | **`85.34%` / `0.9166`** | **`83.68%` / `0.9706`** | `-0.0090` | **`6.09 MB`** · **`4.2 / 15.7 ms`** |
| `ConvNeXt-Femto v6` (Multi-Scale + EMA + LLRD + `m=0.45`) | `81.98%` / `0.9645` | `82.37%` / `0.9832` | `80.60%` / `0.9055` | `81.23%` / `0.9595` | `-0.0412` | `10.29 MB` (FP16-wt) · `15.8 / 88.2 ms` |
| `65% v4 + 35% ConvNeXt v6` Ensemble *(previous)* | `84.91%` / `0.9750` | `84.66%` / `0.9873` | `85.78%` / `0.9203` | `84.15%` / `0.9725` | `+0.0001` | `21.98 MB` · `4.4 ms` hover / `105 ms` shutter |
| `65% v5_dinokd + 35% ConvNeXt v6` Ensemble *(v0.1.0)* | `84.91%` / `0.9744` | `84.66%` / `0.9880` | `85.78%` / `0.9250` | `84.34%` / `0.9727` | `-0.0034` | `16.38 MB` · `4.2 ms` hover / `104 ms` shutter |
| `DINOv2-Base` Teacher (`308px`, `87.4M`, Colab L4) | **`90.47%` / `0.9814`** | **`89.98%` / `0.9905`** | **`92.24%` / `0.9482`** *(peak `0.9548`)* | — | — | *Teacher only (not shipped)* |
| `pill_288_v6_dinob_kd` (**DINOv2-Base-distilled MobileNetV3**, FP16-wt) | **`85.09%` / `0.9777`** | **`85.02%` / `0.9888`** | **`85.34%` / `0.9232`** | **`84.34%` / `0.9748`** | **`+0.0179`** | **`6.06 MB`** · **`3.8 / 18.3 ms`** |
| `ConvNeXt-Femto v7_dinob_kd` (**DINOv2-Base-distilled**, Multi-Scale FP16-wt) | `84.53%` / `0.9764` | `84.78%` / `0.9856` | `83.62%` / `0.9124` | `83.40%` / `0.9753` | `+0.0043` | `10.26 MB` · `16.0 / 98.5 ms` |
| `EVA-02-Tiny 336px` (**DINOv2-Base Feature+Rel KD**, ViT FP16-wt) | `82.17%` / `0.9677` | `81.64%` / `0.9840` | `84.05%` / `0.9306` | `81.60%` / `0.9653` | `-0.0307` | `12.35 MB` · `267 ms` bs4 |
| `55% v6_dinob_kd + 45% ConvNeXt v7_dinob_kd` *(CNN+CNN ablation)* | `85.94%` / `0.9807` | `85.99%` / `0.9896` | `85.78%` / `0.9287` | `85.57%` / `0.9792` *(CURE `84.05%`/`0.9255`)* | `+0.0254` *(messy `+0.0219`)* | `16.32 MB` · `3.8 ms` hover / `~117 ms` shutter |
| `65% v6_dinob_kd + 35% EVA-02-Tiny 336px` *(v0.2.0 CNN+ViT)* | `86.04%` / `0.9783` | `85.39%` / `0.9895` | `88.36%` / `0.9390` | `85.38%` / `0.9759` *(CURE `86.21%`/`0.9328`)* | `+0.0193` *(messy `+0.0138`)* | `18.41 MB` · `3.8 ms` hover / `~284 ms` shutter |
| `DINOv2-Small 280px` (**DINOv2-Base Feature+Rel KD**, EMA + `XBM=4096`) | `86.98%` / `0.9800` | `86.47%` / `0.9893` | `89.22%` / `0.9505` | `86.60%` / `0.9801` *(CURE `88.79%`/`0.9512`)* | `+0.0393` *(messy `+0.0315`)* | `25.77 MB` (INT8) · `314 ms` bs4 |
| `40% v6_dinob_kd + 60% DINOv2-Small v1 INT8` *(v0.3.0)* | `87.36%` / `0.9822` | `86.84%` / `0.9909` | `89.22%` / `0.9510` | `87.45%` / `0.9819` *(CURE `89.22%`/`0.9512`)* | `+0.0511` *(messy `+0.0468`)* | `31.83 MB` · `3.8 ms` hover / `~331 ms` shutter |
| `0.6×DINOv2-Base + 0.4×DINOv2-Large-Reg` Dual Teacher (`308px`, `391M`, Colab L4) | **`91.04%` / `0.9832`** | **`90.94%` / `0.9917`** | **`91.38%` / `0.9558`** | — | — | *Teacher only (not shipped)* |
| `DINOv2-Small 280px v2` (**Dual-Teacher KD + `res_gem` + `2.24×` Seg-v2 CURE train**) | **`88.96%` / `0.9699`** *(SegV2 CURE **`98.28%`**)* | **`90.10%` / `0.9919`** | `84.91%` *(SegV1 val)* / **`98.28%`** *(real SegV2)* | — | `+0.0162` | `25.78 MB` (INT8, `cos=0.9977`) · `~314 ms` bs4 |
| **`40% v6_dinob_kd + 60% DINOv2-Small v2 INT8` (Deployed v0.4.0)** | **`88.02%` / `0.9762`** *(SegV2 CURE **`98.28%`**)* | **`88.65%` / `0.9927`** | **`98.28%`** *(real SegV2 CURE)* | — | `+0.0362` | **`31.84 MB`** · **`3.8 ms`** hover / `~340 ms` shutter |

### 1B. Tiny Neural Pill Segmenter v2 (`pill_segmenter_224.onnx`) vs. v1 & Heuristic Lab+Sobel

| Cropper | Std + Small-Pill IoU | Small-Pill IoU (`0.16–0.35`) | Occluded + Translucent IoU (`p10`) | Empty / Distractor FP | Raw CURE Border Leaks | ONNX Size / CPU |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| Heuristic CIE Lab + Sobel *(before)* | `0.4059` | — | — | — | — | `0 MB` |
| Neural Segmenter v1 (`160×160` FP32) | `0.9654` | `0.9469` | `0.9236` (`0.7661`) | `28.33%` | `8 / 232` | `3.36 MB` · `3.2 ms` |
| **Neural Segmenter v2 (`224×224` Lite-ASPP FP16w, Deployed)** | **`0.9768`** | **`0.9704`** | **`0.9703` (`0.9298`)** | **`0.00%`** | **`0 / 232`** | **`1.93 MB` (-43%) · `5.9 ms`** |

### 1C. End-to-End Real Uncropped Smartphone 10-Pill Cabinet Test (29 Unseen CURE Classes)

| Pipeline | Queries (In-Cabinet / Unknown Impostors) | Top-1 Accuracy | Auto-Match (`GenAcc`) | Wrong-Pill Rate | Unknown Impostor False Accept |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `pill_288_v4` + Lab+Sobel *(before)* | `500` / — | `81.4%` | `52.2%` | `2.80%` | — |
| `pill_288_v4` + Neural Segmenter *(500q)* | `500` / — | `95.2%` | `67.0%` | `0.20%` | — |
| `pill_288_v4` + Neural Segmenter *(open-set)* | `600` / `300` | `92.0%` | `66.3%` | `0.83%` | `4.00%` *(single-pill: `0.34%`)* |
| `pill_288_v5_dinokd` solo + Neural Seg *(live hover)* | `600` / `300` | **`94.3%`** | **`68.3%`** | `0.83%` | `4.00%` |
| `v4 + ConvNeXt v6` Ensemble + Neural Seg *(previous)* | `600` / `300` | `94.5%` | `71.5%` | `0.83%` | `2.67%` |
| `v5_dinokd + ConvNeXt v6` Ensemble + Neural Seg *(v0.1.0, seed A)* | `600` / `300` | `95.3%` | `72.7%` | `0.83%` | `2.67%` |
| `v5_dinokd` solo vs **`v6_dinob_kd` solo** *(paired seed B, live hover)* | `600` / `300` | `90.50%` → **`93.17%`** | `65.00%` → **`66.17%`** | `0.67%` → **`0.00%`** | `4.67%` / `5.00%` |
| `v5 + cx6 (65/35)` vs `v6 + cx7 (55/45)` *(paired seed B, pre-v12 scorer)* | `600` / `300` | `92.17%` → `93.00%` | `66.83%` → `70.00%` | `0.67%` | `5.00%` → `4.67%` |
| `v6 + cx7 (55/45)` *(exact Android v12 scorer: Gray-World + Proto + `78/14/08`, `th=0.54`)* | `600` / `300` | `95.00%` | `66.50%` | `0.83%` | `4.00%` |
| `v6 + EVA-02-Tiny 336px (65/35)` *(exact Android v12 scorer, `th=0.54`)* | `600` / `300` | **`95.83%`** | **`71.50%`** | **`0.00%`** | `4.67%` |
| `v6 + EVA-02-Tiny 336px (65/35)` *(v0.2.0, `th=0.52 / n=0.45 / m=0.045`)* | `600` / `300` | `95.83%` | `73.50%` | `0.00%` (0/600) | `4.33%` |
| `v6 + DINOv2-Small 280px INT8 (50/50 raw)` *(`th=0.54 / n=0.48 / m=0.05`)* | `600` / `300` | `94.83%` | `71.67%` | `0.00%` (0/600) | **`2.33%`** |
| **`v6 + DINOv2-Small 280px INT8 (40/60 + FG Gray-World)` (v0.3.0, `th=0.55 / n=0.48 / m=0.07`)** | `600` / `300` | `96.83%` | `72.83%` | `0.00%` (0/600) | `3.67%` |
| `+ Phase 1 AS-Norm Bal256 INT8 (Seg v1, z≥4.2/4.5)` *(4-enr / 5-enr)* | `600` / `300` | `96.67%` / `97.83%` | `79.33%` / `82.00%` *(1-Pill: `64.37%` / `70.11%`)* | `0.67%` / `0.17%` | `2.33%` / `3.00%` |
| `v6 + DINOv2-Small v1 INT8` + **Segmenter v2** + AS-Norm (`z≥4.2/4.5`) *(paired baseline)* | `600` / `300` | `98.00%` | `82.67%` *(1-Pill: `65.52%`, FA `0.34%`)* | **`0.00%`** (0/600) | `3.33%` |
| **`v6 + DINOv2-Small v2 INT8` + Segmenter v2 + AS-Norm (`z≥4.6/5.0`, Deployed v0.4.0)** | `600` / `300` | **`98.67%`** *(solo s2: `99.17%`)* | **`85.50%`** *(at `z=4.2/4.5`: **`89.83%`**; 1-Pill: `65.52%` / `73.56%`)* | **`0.00%`** (0/600) | **`3.00%`** *(1-Pill FA: **`0.34%`**)* |

### 1D. Automated Unit Test Suites
- **Python ML pipeline (`ml/tests/test_pipeline.py`):** `21 / 21` passing (`make ml-test`).
- **Android JVM unit tests (`testDebugUnitTest`):** `9 / 9` test suites (`71` tests) passing (`LabelParserTest` incl. wrong-strength & expired GS1 guards, `BlisterPackAndBarcodeTest`, `SeaDrugCatalogTest` incl. combo-drug & Tier-1 allergy coverage, `PillMatcherDecisionTest` incl. AS-Norm Z-gate, imprint strength-conflict guard & 4-pill multi-component spotlight extraction, `OnnxPillSegmenterLogicTest` incl. Segmenter v2 `224px` + bilinear soft-mask sampling, `OnnxImprintRecognizerTest` incl. `PP-OCRv4` CTC decoding & 2-line stamp merging, `DualModelEnsembleTest`, `DoseHistoryGroupingTest`, `AccessibilityAndLocalizationTest`).

---

## 2. Manual Real-Phone & Human Usability Tests (To Log During Field Testing)

### Label reading (20+ real phone labels)
| # | Label (anonymised) | Drug ✓/✗ | Dose ✓/✗ | Timing ✓/✗ | Notes |
|---|---|---|---|---|---|
| 1 | | | | | |

### Pill check (20+ real phone cases, incl. bare palm & look-alike white tablets)
| # | Pill shown | Expected | App answer | Confidence | Correct? |
|---|---|---|---|---|---|
| 1 | | | | | |

### User test (8+ users or stand-ins)
| Tester | Group | Task completed without help? | Time | Understood result? | Comments |
|---|---|---|---|---|---|
| 1 | | | | | |
