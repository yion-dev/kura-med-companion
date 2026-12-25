# Responsible AI, regulatory and user-design considerations: camera-based pill-taking assistant for seniors in Singapore

Researched 18 Dec 2026. Legend: **[VERIFIED]** = seen in a fetched page or search result this session. **[UNVERIFIED]** = from background knowledge or a secondary summary; check before quoting. Several hsa.gov.sg PDFs returned 404 and Baker McKenzie returned 429 this session, so some HSA detail rests on search-result snippets.

## 1. HSA: would a pill-check or reminder app be regulated as Software as a Medical Device (SaMD)?

### Takeaway
HSA decides by **intended use**, not by what the software can technically do. A plain medication reminder or adherence tool that makes no diagnostic or treatment claims is *likely* outside medical-device control. A feature that tells a patient "this is the wrong pill" for a specific condition's treatment could be argued to "manage treatment". The safest hackathon position: present it as an adherence and organisation aid, "not medical advice", with no dosing advice and no diagnosis, and say that a commercial release would need HSA's view (for example through HSA's device development consultation scheme).

### Cited findings
- HSA's general rule: a digital health product intended for "medical purposes such as investigation, detection, diagnosis, monitoring, treatment or management" of a medical condition is a medical device under HSA control. [VERIFIED] — [HSA Digital Health page](https://www.hsa.gov.sg/medical-devices/digital-health/)
- HSA telehealth guidance: products for wellness or for encouraging a healthy lifestyle are not medical devices. If a product can perform medical detection, diagnosis, monitoring, management or treatment of a condition, it is a "Telehealth medical device" under HSA control. [VERIFIED via search snippet] — [HSA Regulatory Guidelines for Telehealth Products rev 2.1](https://www.hsa.gov.sg/docs/default-source/hprg-mdb/regulatory-guidelines-for-telehealth-products-rev-2-1.pdf) (PDF returned 404 on fetch); [HSA telehealth FAQ](https://www.hsa.gov.sg/docs/default-source/hprg-mdb/faq-regulatory-guidelines-for-telehealth-products-rev-2-0.pdf)
- Apps distributed in Singapore through local app stores (Apple App Store, Google Play) fall under HSA jurisdiction if they are medical devices. [VERIFIED via snippet] — [HSA telehealth FAQ](https://www.hsa.gov.sg/docs/default-source/hprg-mdb/faq-regulatory-guidelines-for-telehealth-products-rev-2-0.pdf)
- Class A (lowest-risk) devices are not registered on the Singapore Medical Device Register. They must be listed on the Class A database before supply. Classes B, C and D must be registered on the SMDR. [VERIFIED via snippet] — [HSA guidance, via search](https://www.hsa.gov.sg/docs/default-source/hprg-mdb/gudiance-documents-for-medical-devices/guidelines-risk-classification-samd-cdss-(2022-apr)-pub68164581f0d548c29794b7c61b3c8dfc.pdf)
- SaMD risk classification and CDSS (clinical decision support software) guidance was revised in **April 2022** and updated again on **21 July 2025**. The 2025 update reflects HSA's current policy and practice; it does not add new regulatory controls. Under it, SaMD that analyses, measures or monitors a vital physiological process (for example heart rate or blood pressure) is Class B. [VERIFIED via snippets] — [Baker McKenzie, Jul 2025](https://www.bakermckenzie.com/en/insights/singapore-hsa-update-guidelines-risk-classification-samd-qualification-cdss); [HSA consultation notice](https://www.hsa.gov.sg/announcements/consultation-on-regulatory-guidelines-for-classification-of-standalone-medical-mobile-applications--samd--and-qualification-of-clinical-decision-support-software--cdss-/)
- HSA's "Regulatory Guidelines for Software as Medical Devices – A Life Cycle Approach" (first published April 2020) covers cybersecurity, data integrity and software management across the life cycle. That life-cycle section is where change-management expectations sit. [VERIFIED that the page lists it; change-management detail UNVERIFIED] — [HSA Digital Health page](https://www.hsa.gov.sg/medical-devices/digital-health/)
- HSA runs an immediate registration pathway for standalone software and mobile apps, introduced in 2018, that relies on reference regulators (Australia, Canada, EU, Japan, US). [VERIFIED] — [HSA Digital Health page](https://www.hsa.gov.sg/medical-devices/digital-health/)
- HSA runs a device development consultation scheme; digital health products are over 40% of consultations. [VERIFIED] — [HSA Digital Health page](https://www.hsa.gov.sg/medical-devices/digital-health/)
- The 2025–2026 AI-SaMD exemption from manufacturer's licensing and product registration applies **only** to AI-SaMD developed by selected public healthcare entities for use in public healthcare. The public consultation ran 19 May to 19 June 2025. It does not cover student or commercial apps. [VERIFIED via snippet] — [HSA response to consultation](https://www.hsa.gov.sg/announcements/response-to-feedback-from-public-consultation-on-the-proposed-exemption-from-manufacturer-s-licensing-and-product-registration-requirements-for-artificial-intelligence/); [Allen & Gledhill](https://www.allenandgledhill.com/sg/publication/articles/32625/hsa-introduces-exemption-from-manufacturer-s-licensing-and-product-registration-requirements-for-ai-samd-developed-by-public-healthcare-entities-for-use-in-public-healthcare); possibly gazetted in [eGazette 2026 S 066](https://assets.egazette.gov.sg/2026/Legislative%20Supplements/Subsidiary%20Legislation%20Supplement/066.pdf) [UNVERIFIED: not opened]
- A 2018 proposed Health Products Act exemption for wellness devices required a clarification statement on the product and its advertising, saying the health information is not medical advice. I could not confirm whether it was enacted in that form. [UNVERIFIED] — [Proposed HPA (Exemptions) (Amendment) Order 2018](https://isomer-user-content.by.gov.sg/409/7e163416-643d-49c1-bbef-1c06cc3578ef/proposed-health-products-act-(exemptions)-(amendment)-order-2018.pdf)

### Inferences
- **Reminder plus label reading**, framed as helping the user follow their *own prescribed* regimen without changing doses, looks like a non-medical-device adherence and organisation aid. **Pill verification**, framed as "this matches the photo you enrolled", is closer to a convenience or matching tool than to a diagnosis. Claims like "prevents medication errors", or any dosing or interaction advice, push it toward regulated SaMD, probably Class A or B.
- Wording matters: describe it as "matches / does not match your enrolled photo" rather than "correct / wrong medication". Put a "not medical advice; check with your pharmacist" statement in the app and in the pitch.
- A hackathon prototype is not "supplied" in Singapore, so registration does not apply now. Still, the responsible-AI section should show the team understands the intended-use test.

### Gaps
- I could not open the full HSA PDFs (they returned 404 this session). So I could not confirm whether HSA's guidance lists "medication reminder" or "pill identification" apps among its explicit examples. A direct email to HSA_MD_INFO@hsa.gov.sg, or HSA's "Is my product a medical device" resources, would settle it.

## 2. PDPA, Model AI Governance Framework / AI Verify, MOH AIHGle

### Takeaway
On-device-only processing greatly reduces PDPA exposure, because the developer never collects the data. But consent, purpose notification, protection and retention principles still apply to anything the app or its developer collects, and that includes crash logs, analytics and cloud backups. Singapore's AI governance instruments are voluntary but give a ready-made structure for the responsible-AI section. AIHGle 2.0 (March 2026) is the current health-specific guide.

### Cited findings
- PDPA basics: organisations need meaningful consent to use personal data or must rely on a PDPA exception. The PDPC's AI advisory guidelines stress **data minimisation**, using identifiable personal data as little as possible. [VERIFIED via snippet] — [PDPC Advisory Guidelines on Use of Personal Data in AI Recommendation and Decision Systems (Mar 2024)](https://www.pdpc.gov.sg/-/media/files/pdpc/pdf-files/advisory-guidelines/advisory-guidelines-on-the-use-of-personal-data-in-ai-recommendation-and-decision-systems.pdf)
- PDPC's position as summarised in 2026: generic notifications such as "new product development" are not enough consent for using user data to train or fine-tune AI; AI-specific notification is expected. [VERIFIED via secondary summary] — [Norton Rose Fulbright, Aug 2026](https://www.nortonrosefulbright.com/en/insights/publications/2026/08/ai-governance-the-singapore-way); [Latham & Watkins](https://www.lw.com/en/insights/singapore-ai-guidance-governance-data-protection-and-legal-responsibility)
- The PDPA has no separate "sensitive data" category in the statute. The PDPC treats health and medical data as needing a higher standard of protection in its guidelines and enforcement decisions. The PDPA obligations are consent, purpose limitation, notification, access and correction, accuracy, protection, retention limitation, transfer limitation, data breach notification, and accountability. [UNVERIFIED: background knowledge] — [PDPC overview](https://www.pdpc.gov.sg/overview-of-pdpa/the-legislation/personal-data-protection-act)
- Model AI Governance Framework: 1st edition 2019, 2nd edition 2020, published by PDPC/IMDA. It is sector-agnostic and technology-agnostic and covers internal governance, the level of human involvement in AI-augmented decisions, operations management, and stakeholder communication. [VERIFIED (editions and agnostic nature); section list UNVERIFIED] — [Model AI Gov Framework 2nd ed. PDF](https://www.pdpc.gov.sg/-/media/files/pdpc/pdf-files/resource-for-organisation/ai/sgmodelaigovframework2.pdf)
- The framework's "human involvement" choice is a probability × severity-of-harm matrix with three options: human-in-the-loop, human-over-the-loop, human-out-of-the-loop. [UNVERIFIED: background knowledge; same PDF] — [Model AI Gov Framework 2nd ed.](https://www.pdpc.gov.sg/-/media/files/pdpc/pdf-files/resource-for-organisation/ai/sgmodelaigovframework2.pdf)
- AI Verify is a testing framework and toolkit that checks AI systems against **11 internationally recognised AI governance principles**, including data governance and human agency and oversight. [VERIFIED via snippet] — [AI Verify testing framework PDF](https://file.go.gov.sg/aivtf-pdf.pdf); [NUS TRAIL](https://law.nus.edu.sg/trail/exploration-ai-evaluation-regimes)
- MOH/HSA **AIHGle 2.0** was published **10 March 2026** (MOH circular MOH-MHC-0024-2026). It succeeds AIHGle (2021) and adds generative AI. It clarifies the responsibilities of developers, deployers and users, and adds transparency guidance and risk assessment for deployment. It has a deployers' toolkit (go.gov.sg/aihgle). [VERIFIED] — [MOH AI in Healthcare page](https://moh.gov.sg/licensing-and-regulation/artificial-intelligence-in-healthcare); [MOH circular PDF](https://isomer-user-content.by.gov.sg/7/f5b5f08c-4c34-499c-89d4-3368b5d93088/MOH%20MHC%20Cir%200024_2026%20Updated%20MOH%20Artificial%20Intelligence%20in%20Healthcare%20Guidelines%20(AIHGle%202.0).pdf); [AIHGle 2.0 PDF](https://isomer-user-content.by.gov.sg/3/2a43b2e0-1cec-4d35-af8a-da74bc2410e2/Updated%20AIHGle%202.0.pdf)
- AIHGle 2.0 sets out seven principles: safety, fairness, transparency, explainability, robustness, security and data protection, and alignment to human values. [VERIFIED via secondary: Baker McKenzie] — [Baker McKenzie, Mar 2026](https://www.bakermckenzie.com/en/insight/publications/2026/03/singapore-moh-and-hsa-launch-refreshed-ai-in-healthcare-guidelines)

### Inferences
- Map the design to the instruments. On-device storage, no account, and no telemetry by default address PDPA minimisation, protection and transfer limitation. Enrolled pill photos and label text stay in app-private encrypted storage, and the user can delete them with one tap (retention). A plain-language consent screen in all four languages covers notification.
- "Not sure" plus user confirmation matches the "human-in-the-loop" option in the Model AI Gov Framework, which fits because the severity of harm (taking the wrong medicine) is high.
- Use AIHGle 2.0's developer, deployer and user split in the pitch: the team is the developer; a pharmacy, polyclinic or caregiver could be the deployer; the senior is the user.
- Do not train on user photos. If you ever do, AI-specific consent is needed.

### Gaps
- I did not fetch the PDPC's health-data guidance or any PDPA decision on mobile health apps. I found no source on whether purely on-device processing counts as "collection" by the app developer.

## 3. Automation bias and over-reliance: evidence and design mitigations

### Takeaway
Clinical evidence shows people over-trust decision aids and work around them. A wrong "correct" verdict is the dangerous failure. Design for calibrated trust: an explicit "not sure" output, confidence-gated abstention, a confirmation step for mismatches, and never a silent pass.

### Cited findings
- Goddard, Roudsari and Wyatt (JAMIA 2012) systematic review of automation bias: 74 of 13,821 papers were included. Mediators were trust and confidence, cognitive style, task experience, workload, task complexity and time pressure. Mitigators were training, emphasising user accountability, and design factors such as **where the advice sits on screen** and **updated confidence levels shown with the output**. [VERIFIED via abstract/snippet] — [PMC3240751](https://pmc.ncbi.nlm.nih.gov/articles/PMC3240751); [JAMIA](https://academic.oup.com/jamia/article/19/1/121/732254)
- Incorrect decision support raised the risk of commission errors by **26%** compared with no decision support (Goddard et al. meta-analysis, as cited in a 2017 e-prescribing study). [VERIFIED as a secondary citation only; primary not checked] — [PMC5356416 (BMC Med Inform Decis Mak 2017)](https://pmc.ncbi.nlm.nih.gov/articles/PMC5356416)
- Automation bias rises with cognitive load in the decision task. [VERIFIED via snippet] — [Lyell & Coiera, Automation bias and verification complexity: a systematic review](https://researchers.mq.edu.au/en/publications/automation-bias-and-verification-complexity-a-systematic-review/)
- BCMA (barcode medication administration): in a prospective multicentre Dutch study, workarounds occurred in about two-thirds of administrations and were associated with administration errors (adjusted OR **3.06**). The commonest errors were omissions, unordered drugs and dose errors. [VERIFIED via snippet] — [PMC7646849](https://pmc.ncbi.nlm.nih.gov/articles/PMC7646849); [AHRQ PSNet](https://psnet.ahrq.gov/issue/association-between-workarounds-and-medication-administration-errors-bar-code-assisted)
- Koppel et al. (JAMIA 2008) catalogued **15 BCMA workarounds** with **31 causes**, grouped as omitted steps, out-of-sequence steps and unauthorised steps. One example: scanning a drug without visually checking it, so the scanner replaces the human check. [VERIFIED via snippet] — [JAMIA 2008](https://academic.oup.com/jamia/article/15/4/408/731255); [PMC2442264](https://pmc.ncbi.nlm.nih.gov/articles/PMC2442264)
- Workload (high patient-to-nurse ratio, infrequent procedures) drives BCMA workarounds. [VERIFIED via snippet] — [PMC7328795](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC7328795/)

### Inferences (design recommendations)
- **Three-way output with abstention.** Say "match" only above a high similarity threshold. Use "not sure" in a wide middle band and "does not match" below it. Tune thresholds to keep false "match" very low, accepting more "not sure".
- **Never auto-confirm a dose as taken.** The user taps or says "I took it". Wrong or not sure should trigger "Please check with the label or call your caregiver or pharmacist", not a retry loop that teaches users to re-scan until the app says match. Koppel's "scan instead of look" workaround is the analogue.
- **Show the evidence.** Display the enrolled reference photo next to the live photo and read out the drug name from the enrolled label, so the user does the final visual check. This is the "advice position / confidence display" mitigator.
- **Low friction** (from the workload finding): if verification is slow, seniors will skip it. Keep a check under about 3 seconds and make it a single action.
- **Log locally.** Keep a local log of "not sure" and "mismatch" events that a caregiver can review, supporting accountability.
- Tell users plainly that the app can be wrong, and test the not-sure rate as a fairness metric (section 4).

### Gaps
- No study found on automation bias among *patients or seniors* using consumer pill-ID apps. The evidence is from clinicians.

## 4. Fairness and accessibility: OCR and pill recognition across languages, lighting, low vision and tremor; senior accessibility; voice interfaces

### Takeaway
Pill-image accuracy collapses under real-world lighting and backgrounds. Comparing against the user's *own* enrolled photos in their own home lighting is a strong mitigation, but it must be tested in the conditions where it fails. OCR coverage varies by script: Chinese is well supported, while Tamil support in common on-device OCR libraries is weak or missing. Voice interaction is learnable for older adults; its main failures are speech-recognition errors and having no visual echo.

### Cited findings
- NLM Pill Image Recognition Challenge (2016): with 5,000 consumer query photos, the correct reference image was in the top 5 only **43%** of the time for the best submission at that metric. Reference images used controlled lighting and professional equipment; consumer photos had varied lighting, backgrounds and cameras. [VERIFIED via snippet] — [NLM LHNCBC report](https://lhncbc.nlm.nih.gov/LHC-publications/pubs/ThenationallibraryofmedicinepillimagerecognitionchallengeAninitialreport.html)
- A later mobile deep-learning study on the same data reached **94% top-5**, against 83.3% for the original winner in an approximately comparable setup. [VERIFIED via snippet] — [npj Digital Medicine 2019, s41746-019-0086-0](https://link.springer.com/10.1038/s41746-019-0086-0)
- A smartphone pill-ID study found pill colour is especially affected by light hue and fluorescent lighting. It tested 12 conditions (background colours, flash on or off, exposure values). [VERIFIED via snippet] — [PMC8367115](https://pmc.ncbi.nlm.nih.gov/articles/PMC8367115)
- ePillID benchmark: reference images for 4,902 pill types, but consumer images for only 960. Some labels are inconsistent (same NDC, different appearance). This shows how hard "low-shot" pill ID is. [VERIFIED via snippet] — [ePillID, arXiv 2005.14288](https://arxiv.org/pdf/2005.14288)
- Google ML Kit Text Recognition v2 (on-device) supports Latin, Chinese, Devanagari, Japanese and Korean scripts. Tamil is **not** among them. [UNVERIFIED: the fetch failed; background knowledge] — [ML Kit Text Recognition v2](https://developers.google.com/ml-kit/vision/text-recognition/v2)
- Voice assistants and older adults: a review of 60 studies found older adults had few problems learning and using voice-controlled devices. The main problems were faulty speech recognition and having no display to show input and output. [VERIFIED via snippet] — [JMIR 2024;26:e50534](https://www.jmir.org/2024/1/e50534)
- A 2025 mixed-methods review of smart speakers found reported gains in daily living, emotional well-being and social connection. Reminders were a common use. [VERIFIED via snippet] — [PMC12607337](https://pmc.ncbi.nlm.nih.gov/articles/PMC12607337/)
- A 2024 systematic review found voice assistants may reduce loneliness in older adults, with training and adaptation essential. [VERIFIED via snippet] — [PubMed 39222000](https://pubmed.ncbi.nlm.nih.gov/39222000/)
- W3C WAI notes that older users' needs overlap with disability needs: declining vision, hearing, dexterity and cognition. [UNVERIFIED: not fetched] — [W3C WAI Older Users](https://www.w3.org/WAI/older-users/)
- WCAG 2.2 criteria relevant here: 1.4.3 contrast ≥4.5:1 (AA), 1.4.4 text resizable to 200% (AA), 2.5.8 target size ≥24×24 CSS px (AA), 2.5.5 target size 44×44 (AAA). Android guidance recommends touch targets ≥48dp, labelled controls for TalkBack, and support for system font scaling. [UNVERIFIED: background knowledge] — [WCAG 2.2](https://www.w3.org/TR/WCAG22/); [Android accessibility: touch targets](https://developer.android.com/guide/topics/ui/accessibility/apps)

### Inferences
- **Fairness test matrix** (report accuracy *and* "not sure" rate per cell): language of label (EN / 中文 / Melayu / தமிழ்) × lighting (daylight, warm LED, fluorescent, dim) × background (pill box compartment, palm of hand, skin tones) × user (steady vs tremor-simulated blur, low vision with camera too close or too far). The aim is roughly equal *error* rates. A higher "not sure" rate for one group is acceptable; a higher false-"match" rate is not.
- **Tamil OCR gap:** many Singapore pharmacy labels are in English. Plan for Tamil voice output (TTS) even where label OCR is English-only, and say plainly that Tamil label reading is limited.
- **Tremor:** use burst capture and pick the sharpest frame, auto-capture once the pill is stable (no shutter button), and a wide framing guide.
- **Low vision:** voice first, large high-contrast text, haptic feedback on result, full TalkBack labels, and the result repeated on request.
- **Similar-looking pills:** white round tablets are the hardest case. Enrolment should capture both faces plus the imprint, and the app should default to "not sure" when two enrolled pills are close in embedding space.

### Gaps
- No Singapore-specific data found on OCR accuracy for local dispensing labels, or on pill-ID accuracy across skin tones or tremor.

## 5. Sustainability and energy: on-device vs cloud inference

### Takeaway
The evidence conflicts and depends on method. One industry-co-authored study finds on-device uses about 90% less energy per query. An independent per-token study finds phones about 3× less efficient than batched servers, with most of the impact coming from the phone's embodied carbon. The honest claim is that small, quantised models run only when needed keep both energy and privacy costs low, and that the user already owns the phone.

### Cited findings
- Li, Islam and Ren (SIGMETRICS 2025, with Qualcomm): the same queries on a Galaxy S24 vs cloud. On-device used less energy and water and emitted less CO2; reported as about 90% lower power per query. Note the co-author's commercial interest. [VERIFIED via snippet] — [Qualcomm OnQ, Sep 2025](https://www.qualcomm.com/news/onq/2025/09/shifting-ai-inference-from-the-cloud-to-your-phone-can-reduce-ai-costs); [Axios, Jun 2025](https://www.axios.com/2025/06/26/ai-compute-phones-qualcomm)
- Guégain & Coignion, "The Battery Price of edge AI": on-device LLM inference is on average **3× less energy-efficient** than batched server inference, and **88–90%** of on-device impact comes from device embodied carbon rather than electricity. [VERIFIED via snippet] — [arXiv 2609.11940](https://arxiv.org/pdf/2609.11940)
- "Sustainability Is Not Linear" (2026) quantifies performance, energy and privacy trade-offs for on-device intelligence. [VERIFIED that it exists; figures not read] — [arXiv 2603.26603](https://arxiv.org/pdf/2603.26603)
- A study of a quantised LLM on various smartphones gives cross-device performance and energy data. [figures not read] — [arXiv 2312.12472](https://arxiv.org/pdf/2312.12472); MELT benchmark [arXiv 2403.12844](https://arxiv.org/html/2403.12844v4)

### Inferences
- The pipeline is mostly *small vision models* (YOLO-nano class, a DINO ViT-S embedding). The LLM is needed only for label parsing at enrolment time, not at every dose. Running the LLM once per new prescription, rather than per check, keeps energy low.
- Report measured numbers in the pitch: model sizes in MB, latency per check, and battery % used over a simulated week of 3 checks a day.

### Gaps
- No verified per-inference energy figures for YOLO or DINOv2 on mid-range Android phones. The team should measure with Android Battery Historian or Perfetto.

## 6. Usability testing methods for seniors

### Takeaway
Run small, iterative think-aloud rounds of 5 seniors each, ideally split by language group, and use the SUS (System Usability Scale) as a single comparable score. A SUS of 68 is average (50th percentile).

### Cited findings
- Nielsen (NN/g, 18 Mar 2000): problems found = N(1 − (1 − L)^n), with L ≈ 31%. Five users find about 85% of problems. Running three rounds of 5 users with redesigns in between beats one round of 15. With distinct user groups, test 3–4 users per group for two groups, or 3 per group for three or more. Quantitative studies need about 20 users. [VERIFIED] — [NN/g](https://www.nngroup.com/articles/why-you-only-need-to-test-with-5-users/)
- The average SUS score is **68** across about 500 products (Sauro). SUS scores are not percentages; 68 is roughly the 50th percentile. Bangor, Kortum & Miller (2008) also reported an average around 68. [VERIFIED via snippet] — [Bentley UX Center](https://www.bentley.edu/centers/user-experience-center/what-every-client-should-know-about-sus-scores); [Wikipedia: SUS](https://www.wikipedia.org/wiki/System_Usability_Scale)
- SUS scoring: 10 items on a 1–5 scale. For odd items subtract 1; for even items use 5 minus the score. Multiply the sum by 2.5 to get 0–100. Bangor's adjective scale puts about 71 at "good" and about 85 at "excellent". [UNVERIFIED: background knowledge] — [MeasuringU](https://measuringu.com/sus/)

### Inferences
- Suggested protocol: 2 rounds × 5–8 seniors aged 60+, covering at least 2 language groups and at least 1 low-vision or tremor participant. Use concurrent think-aloud on 4 tasks: enrol a pill, respond to a reminder, check a pill in hand, check a pill box. Collect SUS (consider a version translated into Mandarin, Malay and Tamil), task success, time, and **error/over-trust probes**: deliberately present a wrong pill and see whether the user catches it.
- Recruit through Active Ageing Centres or SG Digital Office "Digital Ambassador" sessions (see section 7). Allow longer sessions and use large-print consent forms.

### Gaps
- No validated Tamil or Malay SUS translation was located this session.

## 7. Singapore seniors' digital readiness

### Takeaway
Most Singapore seniors now own smartphones: 89% in 2022, up from 74% in 2017. Government programmes have trained over 340,000 seniors, so a smartphone-based app is a realistic channel. The oldest-old (75+) remain a gap.

### Chart-ready table: smartphone ownership
| Group | Year | Smartphone ownership | Source |
|---|---|---|---|
| Seniors (IMDA "seniors"; age band assumed 60+, UNVERIFIED) | 2017 | 74% | [IMDA blog, Mar 2024](https://www.imda.gov.sg/resources/blog/blog-articles/2024/03/digital-advocate-guides-seniors-digital-transformation) |
| Seniors | 2022 | 89% | [IMDA Singapore Digital Society Report (Nov 2023) PDF](https://www.imda.gov.sg/assets/df67e0d4-3a1d-4fe1-a438-51ca36ab9b3a.pdf); [C3A](https://c3a.org.sg/node/51501) |
| All residents | 2022 | 97% | [Business Today, Nov 2023](https://www.businesstoday.com.my/2023/11/04/singapore-household-internet-access-reach-99-smartphone-ownership-hit-97/) |
| Residents 75+ | 2020 | 60% [UNVERIFIED: secondary] | [NTU, 29 Mar 2026](https://www.ntu.edu.sg/business/news-events/news/story-detail/smartphones-taking-over-the-lives-of-singapore-s-seniors--when-does-heavy-use-cross-into-addiction) |

A data.gov.sg dataset gives smartphone ownership by age group for 2017–2024; it was not opened this session, so 2023–2024 values are missing. — [data.gov.sg dataset](https://data.gov.sg/datasets/d_65567444c3df02aceb795897bbd183c9/view)

### Chart-ready table: Seniors Go Digital and related programmes
| Date | Metric | Value | Source |
|---|---|---|---|
| Jun 2020 (launch) | Target by Mar 2021 | 100,000 seniors | [IMDA press release 2020](https://www.imda.gov.sg/resources/press-releases-factsheets-and-speeches/press-releases/2020/more-than-16000-seniors-benefit-from-seniors-go-digital-programme) |
| Aug 2020 | Seniors benefited | >16,000 | [IMDA press release 2020](https://www.imda.gov.sg/resources/press-releases-factsheets-and-speeches/press-releases/2020/more-than-16000-seniors-benefit-from-seniors-go-digital-programme) |
| Mar 2024 | Seniors helped by Digital Ambassadors | >280,000 | [IMDA blog, Mar 2024](https://www.imda.gov.sg/resources/blog/blog-articles/2024/03/digital-advocate-guides-seniors-digital-transformation) |
| Jan 2025 | Seniors trained (SGD + Digital for Life Digital Clubs combined) | >340,000 | [MDDI PQ reply](https://www.mddi.gov.sg/newsroom/pq-on-improving-effectiveness-of-digital-literacy-programmes-for-elderly/) |

Note: the 280k and 340k figures use different definitions and should not be compared as a trend. One IMDA source dates the launch to May 2020, another to June 2020.

### Inferences
- About 1 in 10 seniors (and more among those 75+) still lack a smartphone, and those may be the people most in need. Mention caregiver-phone mode or a pharmacy-loaned device as an equity consideration.
- Seniors Go Digital and Digital Ambassador networks are a plausible channel for onboarding and for user testing.

### Gaps
- No verified 2023–2025 IMDA figure for 60+ smartphone ownership by narrower age band (60–69, 70–79, 80+); the data.gov.sg table should be pulled directly. No Seniors Go Digital-only count after 2021 was found.
