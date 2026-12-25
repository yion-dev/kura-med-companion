# Recognising a user's own pills on Android: models, datasets and expected accuracy (DINO embeddings + YOLO)

Research date: 18 Dec 2026. Each number has a source URL. Items marked **[UNVERIFIED]** come from memory or search snippets and were not confirmed against a primary source.

---

## 1. Pill image datasets (size, classes, licence, consumer vs reference photos)

### Takeaway
No public dataset matches "5–10 of my own pills in a weekly pill box under home lighting" exactly. MEDISEG (2026, CC BY 4.0, iPhone photos of dosette-box slots, 32 pill types) comes closest and has a permissive licence. ePillID / NIH C3PI is the standard benchmark for few-shot appearance matching from consumer photos. CURE and VAIPE add variety.

### Cited Findings

Chart-ready table: dataset overview

| Dataset | Year | Images | Classes | Photo type | Multi-pill scenes? | Licence | Source |
|---|---|---|---|---|---|---|---|
| NIH/NLM Pill Image Recognition Challenge (C3PI) | 2016 | 7,000 (2,000 reference + 5,000 consumer) | 1,000 pills | Lab reference + phone consumer photos | No (one pill per image) | US Gov / NLM (public; terms not checked) | [NLM](https://www.nlm.nih.gov/news/nlm-pill-image-challenge-2016.html), [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183) |
| ePillID | 2020 | 13,532 (9,804 reference + 3,728 consumer) | 9,804 appearance classes (2 sides x 4,902 pill types); consumer photos cover 960 pill types | Reference (Pillbox) + consumer (NIH challenge) | No | Not stated in paper; code/data on GitHub usuyama/ePillID-benchmark | [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288) |
| CURE | 2020 | 8,973 | 196 | Varied backgrounds/lighting, ~40–50 instances per class | No (single pill per image, full-image boxes) | Public (licence not checked) | [arXiv 2603.10833](https://arxiv.org/html/2603.10833v1); count conflict, see below |
| MEDISEG | 2026 | 8,262 | 32 (plus a 3-Pills subset) | iPhone 12 Pro Max, varied artificial light, 4x7 dosette box, 640x640 slot crops, 1–13 pills per image | Yes, including cluttered dosette boxes | CC BY 4.0 (Figshare, 419 MB); code github.com/williamcwi/MEDISEG | [arXiv html 2603.10825](https://arxiv.org/html/2603.10825), [Figshare](https://figshare.com/articles/dataset/MEDISEG/28574786) |
| VAIPE (original) | 2022–23 | ~9,426 pill images | 96 | Real-world, unconstrained, 5–10 pills per image | Yes | Check vaipe.org [UNVERIFIED licence] | [arXiv 2303.09782](https://arxiv.org/pdf/2303.09782) (search snippet) |
| VAIPE (later version / VAIPE-PCIL) | 2022 | 7,294 | 262 | Real-world; cropped per-pill variant | Yes | Same as above | [arXiv 2210.02313](https://arxiv.org/pdf/2210.02313) (search snippet) |
| PIKA contextual pill set | 2022 | 3,087 | 76 (+1,168 prescriptions) | Patient pill-intake photos | Yes | **Not public** | [arXiv 2208.02432](https://arxiv.org/pdf/2208.02432) (search snippet) |
| NIH Pillbox (as listed in MEDISEG) | – | 4,392 reference + 133,774 consumer | – | Reference + consumer | No instance labels | Public (reference images only, per MEDISEG text) | [arXiv html 2603.10825](https://arxiv.org/html/2603.10825) |
| Korean MFDS (Heo et al.) | 2023 | 20,517 pills | 10 shapes, 16 colours, 2 forms (attribute classes) | Reference-style | No | Not stated | [JMIR 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC9883737/) |

- ePillID: for most appearance classes there is **only one reference image**. Consumer photos use different lighting and backgrounds from the reference images. — [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288)
- NIH challenge consumer images "share one layout and camera angle". The authors say testing in pharmacy or clinical settings is still needed. — [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)
- CURE image count conflict: the Ling et al. CVPR 2020 comparison table and the 2026 paper give 8,973 images / 196 classes. A 2023 FSCIL paper gives 1,873 images / 196 classes (~45 per class). — [arXiv 2603.10833](https://arxiv.org/html/2603.10833v1); contradicted by [arXiv 2304.11959](https://arxiv.org/pdf/2304.11959) (search snippet)
- VAIPE counts differ between papers: 9,426 images / 96 labels, 7,294 / 262, and 6,366 pictures / 107 pills. — [arXiv 2303.09782](https://arxiv.org/pdf/2303.09782), [arXiv 2210.02313](https://arxiv.org/pdf/2210.02313), [arXiv 2209.01152](https://arxiv.org/pdf/2209.01152) (all search snippets)
- OGYEIv2 is used as a third benchmark by MIRA-Pill. Its size and licence were not checked. — [CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html)

### Inferences
- For a hackathon, use MEDISEG (CC BY 4.0, dosette-box realism) to fine-tune or test the detector and to build look-alike test pairs. Use ePillID/C3PI consumer photos to test the embedding matcher across lighting changes.
- The user's own enrolment photos will be the real "gallery". Public data is for testing and maybe light fine-tuning. Plan to collect 10–20 local pills under phone conditions.

### Gaps
- Licence terms for ePillID, CURE and VAIPE were not confirmed from primary pages.
- The CURE image count conflict (8,973 vs 1,873) is unresolved.

---

## 2. Reported pill-recognition accuracy (few-shot / metric learning / look-alikes / foundation models)

### Takeaway
Metric-learning CNNs reach about **90–92% top-1 (GAP@1) on ePillID** with roughly one reference image per side. Adding an imprint reader lifts this to **~94–96%**. Zero-shot CLIP gets only **~10.5%**. Remaining errors cluster on white round tablets and near-twins that differ only in imprint. No published paper applies DINOv2/DINOv3 to pills. With only 5–10 enrolled pills (not thousands), accuracy should be much higher, as long as no two of the user's pills look alike.

### Cited Findings

Chart-ready table: accuracy on ePillID (multi-head metric learning, both sides, 4-fold CV, % mean)

| Model (backbone) | GAP@1 (≈top-1) | MAP | Source |
|---|---|---|---|
| ResNet18 | 87.87 | 91.16 | [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288) |
| ResNet50 | 90.71 | 94.02 | same |
| ResNet50 CBP (bilinear) | 91.36 | 95.27 | same |
| ResNet101 | 92.23 | 94.99 | same |
| ResNet152 CBP | 91.19 | 95.76 | same |
| DenseNet161 CBP | 89.11 | 94.03 | same |
| Plain softmax classifier (best, ResNet152 B-CNN) | – (GAP 44.75) | 72.65 | same |
| Single-side input, ResNet152 | – (GAP 64.61) | 85.25 | same |
| CLIP zero-shot | 10.54 (top-1) | – | [MIRA-Pill, CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html) |
| Imprint reader only (Qwen2-VL-2B, off the shelf) | 26.20 (top-1) | – | same |
| ResNet50+CBP reproduced (visual only) | 90.34 ± 1.23 (top-1) | 94.60 | same |
| MIRA-Pill (visual + VLM imprint fusion) | 94.33 ± 1.06 (top-1) | 96.89 | same |

- Metric learning combined four losses: softmax, ArcFace, triplet and contrastive. Metric learning beat plain classification by a wide margin (MAP ~95 vs ~73). — [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288)
- ePillID error analysis: lighting and background changes cause misses, especially on shiny pills. Near-twins that differ by one imprint character fooled all ResNet152 baselines. — [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288)
- MIRA-Pill imprint reading: off-the-shelf Qwen2-VL-2B token recall is 63–65%. After LoRA fine-tuning, complete-imprint accuracy on unseen pills rose from 42.9% to 64.8%. **Tesseract token recall was only 4–6.5%.** PP-OCRv3 found no legible text. — [CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html)
- MIRA-Pill open-set: known-vs-unknown AUROC was 99.32% (visual). Closed-set accuracy on registered queries rose from 98.18% to 99.69% with imprint. Fold 3 averaged 565 equally matching classes across all 4,902, falling to 4.52 within the top-20 visual shortlist. — [CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html)
- NIH challenge (classification, 924 NDC classes, consumer hold-out): ResNet50 77.0% top-1 / 95.3% top-5; MobileNet 77.1% / 94.4%; SqueezeNet 56.2% / 83.2%; InceptionV3 76.3% / 94.8%. — [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)
- 2016 challenge winner (MobileDeepPill): top-1 26.0% / 53.1% and top-5 53.2% / 83.1% for single vs multi-CNN. — [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)
- **Look-alikes:** "The lowest-precision pills were mostly white round tablets or capsules with hard-to-read engraved imprints." The authors suggest in-the-wild OCR is needed. — [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)
- Heo et al. (imprint-centric YOLOv5 + ResNet-32 attributes + seq2seq imprint correction, retrieval over unseen pills): MFDS 85.65% top-1 / 92.35% top-3; NLM 74.46% / 88.70%. **Removing imprint similarity dropped top-1 to 0%.** Removing colour caused the largest drop among appearance features. — [JMIR 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC9883737/)
- Few-shot detection (Faster R-CNN + ResNet-FPN, 5-way): foreground accuracy saturated at 0.977–0.994 from 1 shot in normal scenes. With **overlapping pills** it fell to 0.131 (1-shot, CURE-pretrained) and 0.406 (1-shot, MEDISEG-pretrained), rising to 0.740 at 10-shot (MEDISEG). Localisation, not classification, was the bottleneck. — [arXiv 2603.10833](https://arxiv.org/html/2603.10833v1)

Chart-ready table: few-shot overlap stress test (foreground accuracy)

| Base training data | 1-shot | 5-shot | 10-shot | Source |
|---|---|---|---|---|
| CURE | 0.131 | 0.372 | 0.558 | [arXiv 2603.10833](https://arxiv.org/html/2603.10833v1) |
| MEDISEG | 0.406 | 0.625 | 0.740 | same |

- Foundation models: no paper was found that applies DINOv2/DINOv3/SigLIP to pill recognition. The closest is CLIP zero-shot at 10.5% on ePillID (above). DINOv2 has been used for medical content-based image retrieval in other domains. — [Frontiers Med 2025](https://www.frontiersin.org/journals/medicine/articles/10.3389/fmed.2025.1727884/full), [arXiv 2311.13547](https://arxiv.org/pdf/2311.13547) (search snippets)
- A personal-object retrieval system for blind users (VisionAId) uses YOLO11n-Seg background removal + MobileCLIP2-S2 512-D embeddings with **~50 enrolment embeddings** per object. It sets a per-object adaptive cosine threshold τ* = max(P10 − 0.05, s̄ − 2σ), clamped to [0.55, 0.75], and expects mean intra-class similarity of 0.60–0.95. No retrieval accuracy figure was found in the text extracted. — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)

### Inferences
- ePillID is a ~4,900-way problem. The user's gallery is 5–10 pills, which makes the task much easier. If the user's pills differ in colour, shape or size, frozen DINOv2/v3 + cosine k-NN should plausibly score well above 95%. If two of their pills are white round tablets of similar size, expect real confusion unless imprint text or size is used. (Inference, not measured.)
- CLIP-style text-aligned models did badly zero-shot. Image-only self-supervised features (DINO) keep more instance detail (see §4), so they are the better pick for "same object" matching.
- An "unsure" output is necessary. At enrolment, check whether any two enrolled pills have cross-class similarity near their intra-class similarity, and warn the user ("these two look alike; check the imprint").

### Gaps
- No published DINOv2/DINOv3/SigLIP 2 pill-retrieval accuracy. The team would need to run this test (e.g. frozen DINOv2-S on ePillID consumer→reference).
- No paper reports accuracy for "verify 5–10 personal pills" directly.
- Ling et al. CVPR 2020 1-shot CURE/NIH numbers: the PDF returned 403, so they were not retrieved.

---

## 3. YOLO results for pill detection (mAP, size, phone speed)

### Takeaway
Pill **detection** (class-agnostic "pill" boxes) is easy on clean backgrounds. **Multi-class** detection of 32 look-alike pills reaches only ~80% mAP@50. Overlapping pills are the main failure. Use a nano YOLO (YOLO26n/YOLO11n, 2.4–2.6M params) as a single-class "pill" detector and leave identity to the embedding stage. Note: Ultralytics models are AGPL-3.0.

### Cited Findings

Chart-ready table: YOLO on pill datasets

| Model | Dataset / setting | mAP@50 | mAP@50-95 | Source |
|---|---|---|---|---|
| YOLOv8 | MEDISEG 3-Pills | 99.4 | 95.0 | [arXiv 2603.10825](https://arxiv.org/html/2603.10825) |
| YOLOv9 | MEDISEG 3-Pills | 99.5 | 96.5 | same |
| YOLOv8 | MEDISEG 32-Pills (epoch 18, run incomplete) | 62.2 | 50.9 | same |
| YOLOv9 | MEDISEG 32-Pills | 80.1 | 68.4 | same |
| YOLOv8n | 8-class student set (Tampere) | 71.3 | 50.0 | [Tampere slides](https://content-webapi.tuni.fi/proxy/public/2026-02/pill-detection_0.pdf) (search snippet) [UNVERIFIED] |
| YOLOv5 / YOLOv8 | Mekatronika 2024 | YOLOv5 mAP 94.83; YOLOv8 precision 99.17, F1 96.95 | – | [Mekatronika 2024](https://journal.ump.edu.my/mekatronika/article/download/11020/3433) (search snippet) [UNVERIFIED] |

- MEDISEG errors were concentrated in visually similar small white tablets and partially occluded pills. — [arXiv 2603.10825](https://arxiv.org/html/2603.10825)

Chart-ready table: YOLO26 (COCO, Ultralytics official)

| Model | Params (M) | FLOPs (B) | COCO mAP50-95 | CPU ONNX ms (8-core EPYC) | Source |
|---|---|---|---|---|---|
| YOLO26n | 2.4 | 5.5 | 40.9 | 5.49 | [Ultralytics YOLO26](https://docs.ultralytics.com/models/yolo26/) |
| YOLO26s | 9.5 | 20.9 | 48.6 | 15.83 | same |
| YOLO26m | 20.4 | 68.4 | 53.1 | 47.82 | same |

- YOLO26: optional NMS-free end-to-end head. Ultralytics claims 37% lower CPU latency than YOLO11n. Export targets include LiteRT, ONNX, CoreML, OpenVINO and TensorRT. Licence is **AGPL-3.0** (or the paid Enterprise licence), and models trained on your own data default to AGPL. — [Ultralytics YOLO26](https://docs.ultralytics.com/models/yolo26/)

Chart-ready table: YOLO on real phones

| Model | Device | Runtime | Latency | Source |
|---|---|---|---|---|
| YOLOv11 detection (w8a8, variant size not stated) | Snapdragon 8 Gen 3 (Galaxy S24) | TFLite on NPU | ~1.1–1.2 ms | [Qualcomm HF card](https://huggingface.co/qualcomm/YOLOv11-Detection-Quantized) (search snippet) [UNVERIFIED] |
| YOLOv11 detection (w8a8) | Snapdragon 8 Gen 1 | TFLite on NPU | 1.91 ms | same [UNVERIFIED] |
| YOLOv11 detection (fp) | Snapdragon 8 Gen 3 | NPU | 2.70 ms | [Qualcomm HF card](https://huggingface.co/qualcomm/YOLOv11-Detection) (search snippet) [UNVERIFIED] |
| YOLO26n (custom banknote model, 9.8 MB) | Galaxy S21 Ultra (Exynos 2100, CPU) | ONNX Runtime | <15 ms (~20 FPS) | [VisionAId arXiv 2607.02371](https://arxiv.org/pdf/2607.02371) |
| YOLO11n-Seg + MobileCLIP2-S2 (12 MB + 143 MB) | Galaxy S21 Ultra (CPU) | ONNX Runtime | ~550–560 ms per frame | same |

- VisionAId's custom YOLO26n reached mAP@50 = 0.986, precision 0.975 and recall 0.925 on 8 banknote classes with a self-collected dataset. This shows a student-scale custom YOLO26n can work. — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)

### Inferences
- A 1-class "pill" detector, fine-tuned on MEDISEG + CURE + a few hundred own photos, should be far more accurate than the 32-class 80% figure. The multi-class figure is pulled down by identity confusions, not localisation. With a white card and no overlap, simple thresholding/contour segmentation may be enough.
- Weekly pill-box slots are physically separate. Cropping per slot (grid detection) avoids the overlap failure mode that dominated the few-shot study.
- AGPL matters if the app is distributed. Alternatives: an Apache-licensed detector (e.g. MediaPipe Object Detector / EfficientDet-Lite, RT-DETR variants), or classical segmentation on a white card.

### Gaps
- No published pill-detection mAP for YOLO11/YOLO12/YOLO26 specifically.
- No YOLO11n/YOLO26n INT8 latency on a mid-range Android phone from a primary source (Qualcomm numbers are vendor NPU profiles of an unspecified variant).

---

## 4. Embedding backbones for fine-grained instance retrieval: DINOv2 vs DINOv3 vs SigLIP 2 vs MobileNetV3

### Takeaway
On instance-retrieval benchmarks, DINO-family features clearly beat text-aligned models. DINOv3 7B scores Oxford-Hard 60.7 vs SigLIP 2-g 25.1. Distilled **DINOv3 ViT-S (21M)** scores Oxford-H 49.5 vs **DINOv2 ViT-S 39.5**, a +10-point gain at the same size. DINOv3 weights use a custom gated "DINOv3 License". MediaPipe MobileNetV3 is tiny and fast (4–10 ms on Pixel 6) but is a generic ImageNet embedder with no instance-retrieval benchmark found.

### Cited Findings

Chart-ready table: instance retrieval, large models (DINOv3 paper, Table 9)

| Model | Oxford-Hard | Paris-Hard | Met (GAP) | AmsterTime | Source |
|---|---|---|---|---|---|
| DINOv3 ViT-7B/16 | 60.7 | 87.1 | 55.4 | 56.5 | [arXiv 2508.10104](https://arxiv.org/html/2508.10104v1) |
| DINOv2 ViT-g/14 | 58.2 | 84.6 | 44.6 | 48.9 | same |
| SigLIP 2 g/16 | 25.1 | 60.9 | 13.9 | 15.5 | same |
| PE-core G/14 | 32.7 | 68.9 | 10.6 | 23.1 | same |

(Note: row labels were matched by order in extracted text; the DINOv3−DINOv2 gaps match the paper's stated +10.8 Met and +7.6 AmsterTime.)

Chart-ready table: phone-sized backbones (params and Oxford-Hard retrieval)

| Model | Params | Patch / input | Oxford-Hard | Licence | Source |
|---|---|---|---|---|---|
| DINOv2 ViT-S/14 | ~21M | 14 | 39.5 | Apache-2.0 [UNVERIFIED, from memory] | [arXiv 2508.10104](https://arxiv.org/html/2508.10104v1) |
| DINOv2 ViT-B/14 | ~86M | 14 | 51.0 | Apache-2.0 [UNVERIFIED] | same |
| DINOv2 ViT-L/14 | ~300M | 14 | 55.7 | Apache-2.0 [UNVERIFIED] | same |
| DINOv3 ViT-S/16 (distilled) | 21M | 16, 384-d, 4 registers, RoPE | 49.5 | DINOv3 License (custom, gated on HF) | same; [HF card](https://huggingface.co/facebook/dinov3-vits16-pretrain-lvd1689m) |
| DINOv3 ViT-S+/16 | 29M | 16 | 50.0 | DINOv3 License | same |
| DINOv3 ViT-B/16 | 86M | 16, 768-d | 58.5 | DINOv3 License | same |
| DINOv3 ViT-L/16 | 300M | 16 | 63.1 | DINOv3 License | same |
| DINOv3 ConvNeXt-Tiny/Small/Base/Large (distilled) | 29M / 50M / 89M / 198M | – | not found | DINOv3 License | [arXiv 2508.10104](https://arxiv.org/html/2508.10104v1) |
| MediaPipe Image Embedder MobileNetV3-small / -large | not listed | 224x224, float32 | not reported | Apache-2.0 [UNVERIFIED] | [Google MediaPipe docs](https://developers.google.com/edge/mediapipe/solutions/vision/image_embedder) |
| MobileCLIP2-S2 (used by VisionAId) | 143 MB file (fp32) | 512-d | not reported | Apple licence [UNVERIFIED] | [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371) |

- DINOv3 distilled models were trained from a frozen ViT-7B teacher on LVD-1689M. The model card lists nearest-neighbour image retrieval as an intended use. Weights on HF are gated behind accepting Meta's terms. — [HF DINOv3 ViT-S/16 card](https://huggingface.co/facebook/dinov3-vits16-pretrain-lvd1689m) (via search snippet), [DINOv3 GitHub README](https://raw.githubusercontent.com/facebookresearch/dinov3/FINO/README.md)
- MediaPipe Image Embedder latency on Pixel 6: MobileNetV3-small 3.94 ms CPU / 7.83 ms GPU; MobileNetV3-large 9.75 ms CPU / 9.08 ms GPU. It has built-in cosine similarity and an Android Kotlin/Java API. — [MediaPipe docs](https://developers.google.com/edge/mediapipe/solutions/vision/image_embedder)
- VisionAId replaced CLIP ViT-B/32 (345 MB, ~900 ms) with MobileCLIP2-S2 (143 MB, ~450 ms) on a Galaxy S21 Ultra CPU, citing "comparable semantic accuracy". — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)

### Inferences
- First choice: **DINOv2 ViT-S/14** (permissive licence, a ready LiteRT port exists, see §5). Upgrade path: **DINOv3 ViT-S/16** (+10 Oxford-H at the same 21M params) if the team accepts the custom licence and does its own conversion. Fallback / speed baseline: MediaPipe MobileNetV3. Benchmark all three on 20–30 own pill photos. This takes about an hour in Python before committing.
- SigLIP 2 / CLIP features suit "what category is this" but are weak at "is this the same object" (Oxford-H 25 vs 58–61), so they are not recommended as the main matcher.
- Combine DINO cosine similarity with explicit colour features (e.g. HSV histogram of the segmented pill), size (on a white card with known scale) and shape. Heo et al. found colour was the most important appearance cue after imprint.

### Gaps
- No Paris-H/Met numbers were extracted for the small distilled models. No direct SigLIP 2 ViT-B/16 retrieval number for small sizes.
- DINOv2 and MediaPipe licences are from memory; confirm on the GitHub/HF pages.
- No benchmark compares MobileNetV3 embeddings with DINO for instance retrieval.

---

## 5. On-device deployment on Android (LiteRT / ONNX Runtime / ExecuTorch), latency, memory, quantisation

### Takeaway
There is a ready **LiteRT fp16 DINOv2 ViT-S/14** port (45 MB, 448x448, GPU delegate, 0.996 feature correlation with fp32). No phone latency was published for it. Measured phone numbers from a 2026 blind-assistant app put a CPU-only ONNX ViT-ish embedder at ~450 ms on an Exynos S21 Ultra. NPU-delegated ViTs on Snapdragon 8 Gen 3 run in single-digit to tens of ms. INT8 quantisation is straightforward for transformer MatMuls (2.4x faster, ≤2% accuracy loss in one report) but can fail for conv-heavy models in ONNX Runtime Android.

### Cited Findings

Chart-ready table: measured or reported phone latencies for embedders and pipelines

| Model | Size | Device | Runtime / precision | Latency | Source |
|---|---|---|---|---|---|
| DINOv2 ViT-S/14 (448x448) | 45 MB | Android GPU | LiteRT fp16 | not reported; fp16 vs fp32 feature correlation 0.996 | [HF litert-community](https://huggingface.co/litert-community/DINOv2-ViT-S14-LiteRT) (search snippet; page fetch failed) |
| MediaPipe MobileNetV3-small | – | Pixel 6 | LiteRT CPU / GPU | 3.94 / 7.83 ms | [MediaPipe docs](https://developers.google.com/edge/mediapipe/solutions/vision/image_embedder) |
| MediaPipe MobileNetV3-large | – | Pixel 6 | LiteRT CPU / GPU | 9.75 / 9.08 ms | same |
| CLIP ViT-B/32 | 345 MB | Galaxy S21 Ultra (Exynos 2100, no NPU used) | ONNX Runtime CPU fp32 | ~900 ms | [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371) |
| MobileCLIP2-S2 | 143 MB | same | ONNX Runtime CPU fp32 | ~450 ms | same |
| Depth Anything V2 (ViT, DINOv2-based encoder) | ~100 MB fp32 → 35 MB INT8 | same | ONNX Runtime CPU, fp32 → INT8 | ~1200 → ~491 ms | same |
| Generic "vit" (variant unknown) | – | Galaxy S24 (SD 8 Gen 3) | Qualcomm AI Hub, NPU | 5.39 ms, 0–53 MB peak memory | [Qualcomm AI Hub job](https://aihub.qualcomm.com/jobs/j56z01dvg) (search snippet) [UNVERIFIED which job/model] |
| depth_anything (518x518, DINOv2-style encoder) | – | Galaxy S24 | Qualcomm AI Hub, NPU float | 51.3 ms | same [UNVERIFIED] |

- VisionAId: INT8 dynamic quantisation of a ViT (Depth Anything V2) cut size 2.8x and latency 2.4x with ≤2% accuracy loss. INT8 of MobileCLIP2-S2 failed because ConvInteger is not implemented in ONNX Runtime on Android (only 15% reduction), and the FP16 export hit Cast-node conflicts. Total models were ~210 MB. Per-frame object search took ~560 ms (~2 FPS) on a Galaxy S21 Ultra. Embeddings were stored as binary blobs (50 x 512-d ≈ 100 KB, <1 ms to load). — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)
- VisionAId: running ONNX on Exynos CPU raised latency above 4,200 ms in one early configuration. They kept models loaded to avoid 1–2 s reinitialisation. — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)
- ML framework choice changes ViT latency a lot on the same phone (PyTorch Mobile vs TFLite). Study covers 190 real ViTs. — [arXiv 2510.25166](https://arxiv.org/html/2510.25166v2) (search snippet)
- Conversion paths: PyTorch → ONNX → TFLite via onnx2tf, or direct via ai_edge_torch (described as early-stage in a late-2025 paper). — [arXiv 2511.13453](https://arxiv.org/html/2511.13453v1) (search snippet)
- YOLO26 exports directly to LiteRT and ONNX. — [Ultralytics YOLO26](https://docs.ultralytics.com/models/yolo26/)

### Inferences
- Rough budget for checking a 7-slot pill box (7 crops x DINOv2-S): on a modern phone GPU/NPU, about 10–50 ms per crop, so under 1 s total. On a CPU-only mid-range phone, estimate several hundred ms per crop at 448 px, so a few seconds total. That is acceptable for a "take photo → answer" flow (not live video). Running DINOv2-S at 224 px (16x16 patches) instead of 448 cuts compute ~4x. (Estimate, not measured.)
- Recommended route: use the existing LiteRT DINOv2-S fp16 file first (GPU delegate). Try ONNX Runtime Mobile + INT8 dynamic quantisation only if needed. Since ViTs are MatMul-dominated, quantisation should work, unlike conv-heavy MobileCLIP.
- ExecuTorch: no pill- or DINO-specific phone numbers found.

### Gaps
- No primary-source phone latency for DINOv2-S or DINOv3-S on Android (CPU/GPU). The team should measure it with the LiteRT benchmark tool on their own phone.
- No ExecuTorch numbers for DINO models.
- No memory (RAM) figures for DINOv2-S on Android.

---

## 6. Failure modes and mitigations

### Takeaway
The documented failure modes are: look-alike white round tablets and near-twins that differ only in imprint; lighting and specular highlights on shiny pills; overlapping or occluded pills; and non-standard backgrounds. The best-evidenced fixes are imprint reading (largest single lever), colour features, a controlled background, per-slot crops, and an open-set "not sure" threshold.

### Cited Findings
- Same-shape, same-colour pills cause most errors. White round tablets and capsules with hard-to-read engraved imprints have the lowest precision. — [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)
- Lighting and background changes cause misclassification, especially for shiny pills. Single-imprint-character differences defeat visual-only models. — [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288)
- Overlap or occlusion is the dominant failure in multi-pill scenes. 1-shot foreground accuracy falls to 13–41%. — [arXiv 2603.10833](https://arxiv.org/html/2603.10833v1)
- Imprint: removing it drops a retrieval system to 0% top-1. Seq2seq correction fixes O/0 and I/1 confusions and raised MFDS top-1 from 74.4% to 85.7%. The system cannot handle broken pills, shading or real backgrounds (conventional background extraction). — [JMIR 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC9883737/)
- Generic OCR fails on pill imprints: Tesseract recall was 4–6.5% and PP-OCRv3 found nothing. A small VLM (Qwen2-VL-2B) got 63–65% token recall, or 75.8% after LoRA. Imprint fusion added +4 pp top-1 on ePillID. One failure mode was dosage near-twins (LAMICTAL XR 100 read as "XR 50"). — [CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html)
- Single-side images are much weaker than both sides (ePillID GAP 64.6 vs ~80; MAP 85.3 vs ~95.8). — [ar5iv 2005.14288](https://ar5iv.arxiv.org/html/2005.14288)
- Enrolment quality control in a personal-object system: Laplacian-variance blur rejection, keyframes by rotation, background removal via segmentation, and per-object adaptive thresholds. — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)

### Inferences
- Mitigations, roughly from most to least evidence:
  1. **White card / pill-box slot grid.** Fixes the background, gives scale (pill size in mm), and makes classical segmentation work.
  2. **Enrol both sides** of each pill (ePillID shows a large gain), with 3–5 photos per side under different lighting.
  3. **Colour histogram + size/shape** features fused with the DINO cosine score.
  4. **Open-set threshold.** Per-pill adaptive threshold (VisionAId-style, e.g. τ ∈ [0.55, 0.75]) plus a margin test between the best and second-best enrolled pill. Answer "not sure, please check" if the margin is small.
  5. **Imprint.** Generic phone OCR (ML Kit/Tesseract-class) is likely unreliable on debossed imprints. A VLM reader is too heavy for on-device. For a hackathon, prompt the user to flip the pill or ask a pharmacist.
  6. **Blur/glare check** before matching. Ask the user to retake.
- Broken or split pills and capsules vs tablets: no quantitative pill-specific evidence was found. Expect half-tablets to hurt shape and size cues, so enrol half-tablets as their own "appearance" if the user splits pills.

### Gaps
- No quantitative studies were found on rotation robustness, split pills, or capsule-vs-tablet accuracy specifically.
- Accuracy of on-device ML Kit text recognition on pill imprints was not found.

---

## 7. Prior systems that verify a patient's own medications

### Takeaway
There is a small, mostly academic literature. "Contextual pill recognition" (PIKA, VAIPE group) uses the patient's prescription to narrow candidates, which is essentially the "only my 5–10 pills" setting. MEDISEG targets dosette-box adverse-drug-event prevention. One 2024 paper targets pill ID for visually impaired users. No commercial pill-box verifier with published accuracy was found.

### Cited Findings
- PIKA / contextual pill recognition: identifies pills in a photo of a patient's pill intake, using a prescription-based medical knowledge graph. Dataset 3,087 images / 76 classes / 1,168 prescriptions (not public). — [arXiv 2208.02432](https://arxiv.org/pdf/2208.02432) (search snippet; accuracy figures not retrieved)
- Related: GNN-assisted multi-pill detection with prescription fusion. — [arXiv 2303.09782](https://arxiv.org/pdf/2303.09782); pill–prescription matching with contrastive learning — [arXiv 2209.01152](https://arxiv.org/pdf/2209.01152); Zero-Pima (unseen pills matched to prescription names via a text encoder fine-tuned on DrugBank) — [IEEE Access 2024](https://doaj.org/article/4f61dc8b4b0147f69fc440115c0d35e3) (search snippets; numbers not retrieved)
- Few-shot class-incremental pill recognition (adding new pills without retraining): — [arXiv 2304.11959](https://arxiv.org/pdf/2304.11959) (search snippet)
- MEDISEG: framed explicitly as preventing adverse drug events with dosette-box images. The authors state the experiments are not clinical validation. — [arXiv 2603.10825](https://arxiv.org/html/2603.10825)
- Real-time pill identification for visually impaired users using YOLOv8 on NLM Pillbox. — [arXiv 2405.05983](https://arxiv.org/pdf/2405.05983) (search snippet; metrics not retrieved)
- Microsoft's NIH-challenge system ran as a cloud API (0.14 s detection + 0.05 s identification over 4G), not on-device. — [npj Dig Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)
- VisionAId (2026): an offline Android assistant for blind users with few-shot personal-object enrolment (YOLO11n-Seg + MobileCLIP2-S2 + adaptive cosine threshold) on ONNX Runtime. This is the closest architectural template to the planned pill pipeline, though it was not tested on pills. — [arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)

### Inferences
- The planned design matches the contextual-recognition idea (restrict the gallery to the user's own regimen) and the VisionAId template (segment → embed → adaptive threshold). DINO features in place of CLIP features should improve instance discrimination (§4).
- A good demo metric: per-slot "correct / wrong / not sure" on a weekly box with one deliberately swapped look-alike pill. Report the false "correct" rate separately, since that is the safety-critical error.

### Gaps
- Accuracy numbers for PIKA, Zero-Pima, the GNN multi-pill framework and arXiv 2405.05983 were not retrieved.
- No commercial pill-organiser verification product with published accuracy was found.
