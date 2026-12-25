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
| **`65% v5_dinokd + 35% ConvNeXt v6` Ensemble (Deployed)** | **`84.91%` / `0.9744`** *(70/30: `85.19%`)* | **`84.66%` / `0.9880`** | **`85.78%` / `0.9250`** | **`84.34%` / `0.9716`** *(CURE `84.05%`/`0.9154`)* | `-0.0034` | **`16.38 MB` (-5.6 MB!)** · **`4.2 ms`** hover / `104 ms` shutter |

### 1B. Tiny Neural Pill Segmenter (`pill_segmenter_160.onnx`) vs. Heuristic Lab+Sobel Cropper

| Cropper | Hard-Scene Mean IoU (400 unseen pills) | Mean Dice | Worst-10% IoU | Pass Rate (`IoU >= 0.70`) | ONNX Size / CPU |
| :--- | :---: | :---: | :---: | :---: | :---: |
| Heuristic CIE Lab + Sobel *(before)* | `0.4059` | `0.5469` | `0.1725` | `8.8%` | `0 MB` |
| **Tiny Neural Pill Segmenter (`160×160`, Deployed)** | **`0.9792`** | **`0.9892`** | **`0.9521`** | **`100.0%`** | **`3.36 MB` · `2.3 ms`** |

### 1C. End-to-End Real Uncropped Smartphone 10-Pill Cabinet Test (29 Unseen CURE Classes)

| Pipeline | Queries (In-Cabinet / Unknown Impostors) | Top-1 Accuracy | Auto-Match (`GenAcc`) | Wrong-Pill Rate | Unknown Impostor False Accept |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `pill_288_v4` + Lab+Sobel *(before)* | `500` / — | `81.4%` | `52.2%` | `2.80%` | — |
| `pill_288_v4` + Neural Segmenter *(500q)* | `500` / — | `95.2%` | `67.0%` | `0.20%` | — |
| `pill_288_v4` + Neural Segmenter *(open-set)* | `600` / `300` | `92.0%` | `66.3%` | `0.83%` | `4.00%` *(single-pill: `0.34%`)* |
| `pill_288_v5_dinokd` solo + Neural Seg *(live hover)* | `600` / `300` | **`94.3%`** | **`68.3%`** | `0.83%` | `4.00%` |
| `v4 + ConvNeXt v6` Ensemble + Neural Seg *(previous)* | `600` / `300` | `94.5%` | `71.5%` | `0.83%` | `2.67%` |
| **`v5_dinokd + ConvNeXt v6` Ensemble + Neural Seg (Deployed)** | **`600` / `300`** | **`95.3%`** | **`72.7%`** | **`0.83%`** | **`2.67%` (-33% fewer false accepts)** |

### 1D. Automated Unit Test Suites
- **Python ML pipeline (`ml/tests/test_pipeline.py`):** `21 / 21` passing (`make ml-test`).
- **Android JVM unit tests (`testDebugUnitTest`):** `8 / 8` test suites (`55` tests) passing (`LabelParserTest`, `BlisterPackAndBarcodeTest` incl. English/Chinese/Malay/Thai, `SeaDrugCatalogTest` covering 7,448 drugs & WHO ATC/G6PD checks, `PillMatcherDecisionTest`, `OnnxPillSegmenterLogicTest` incl. PCA OCR derotation, `DualModelEnsembleTest`, `DoseHistoryGroupingTest`, `AccessibilityAndLocalizationTest`).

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
