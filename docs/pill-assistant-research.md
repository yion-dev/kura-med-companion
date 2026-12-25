# Checking seniors' pills against their own photos

Singapore's medication problem among seniors is mostly about forgetting and confusion, not refusal. In a national survey, **20.1% of seniors aged 65 and over had unintentional non-adherence (forgetting, timing, confusion) against 5.9% intentional** ([BMC Health Serv Res 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC10464472/)). At the same time, **about 88,400 seniors now live alone**, double the number in 2014, so many have no second person at home to catch a wrong pill ([The Independent SG, citing MSF](https://theindependent.sg/over-87000-senior-citizens-lived-alone-last-year-more-than-twice-as-many-as-a-decade-ago/)). Existing tools don't close this gap. Only **2.6% of Singapore adults aged 62 and over use or plan to use a medication reminder app** ([Ping et al. 2022](https://pmc.ncbi.nlm.nih.gov/articles/PMC9218158)). Pill identifier apps look pills up in US databases, and the best open-ended photo pill ID manages only **about 51% top-1 accuracy in real-world conditions** ([JMIR Med Inform 2021](https://medinform.jmir.org/2021/7/e26000)). No product found in this research checks a person's pill in hand or their weekly pill box against photos of their own pills. That narrower problem is much easier to solve technically. The app compares against 5–10 enrolled pills instead of thousands, and published methods of the same kind already score **90–94% top-1 even across about 4,900 pill types** ([ePillID](https://ar5iv.arxiv.org/html/2005.14288); [MIRA-Pill](https://www.techscience.com/cmc/v89n3/69354/html)). The main risks are known: look-alike white round tablets, overlapping pills, and users who trust a wrong "match". The design answers them with a "not sure" result, a white card or pill-box slots, and wording that keeps the app outside Singapore's medical-device rules. The team's own tests and survey have to fill the remaining gaps, especially on DINO accuracy for pills, which no paper has measured.

> **How to read the charts.** Every chart below uses numbers from the research notes only. Under each chart, "Verified" means the researcher read the number in the original paper or official page. "Secondary" means it came from a news report, press release or search summary, and the original was not opened. "Unverified" means no primary source was confirmed. Quote Secondary and Unverified numbers carefully, and open the source before putting them on a judging slide.

## Singapore turned super-aged while more seniors live alone

Singapore's population is ageing quickly. In 2026 more than 21% of citizens are aged 65 and over, which is MOH's threshold for a "super-aged" society ([MOH Action Plan for Successful Ageing](https://www.moh.gov.sg/others/resources-and-statistics/action-plan-for-successful-ageing)). The citizen share rose from **13.1% in 2015 to 21.4% in 2026** ([Population in Brief 2025](https://www.strategygroup.gov.sg/files/population_in_brief_2025.pdf); [population.gov.sg](https://www.population.gov.sg/our-population/population-trends/longevity/)). Older official material projected 1 in 4 citizens aged 65 and over by 2030. The current population.gov.sg page says "more than 1 in 4 by 2035", and the team should quote that newer date.

```mermaid
xychart-beta
    title "Singapore citizens aged 65 and over, percent of citizens"
    x-axis ["2015", "2016", "2022", "2025", "2026"]
    y-axis "Percent" 0 --> 25
    bar [13.1, 13.7, 18.4, 20.7, 21.4]
    line [13.1, 13.7, 18.4, 20.7, 21.4]
```

*Source: 2015 and 2025 from [Population in Brief 2025](https://www.strategygroup.gov.sg/files/population_in_brief_2025.pdf); 2016 and 2026 from [population.gov.sg Longevity](https://www.population.gov.sg/our-population/population-trends/longevity/); 2022 from [Straits Times via Yahoo](https://news.yahoo.com/singaporeans-aged-65-above-2022-rise-2030-121334196.html). Status: **Secondary** (taken from search summaries; the PDF was not opened). The years are not evenly spaced.*

Living alone is what turns a forgotten or mixed-up pill into an uncaught error. The number of residents aged 65 and over living alone **rose from 42,100 in 2014 to 87,200 in 2024 and 88,400 in 2025**, about 11.4% of all seniors ([MOH parliamentary reply, Oct 2025](https://www.moh.gov.sg/newsroom/data-on-seniors-aged-65-and-above-living-alone-and-plans-for-new-initiatives-to-prevent-unattended-deaths/); [The Independent SG](https://theindependent.sg/over-87000-senior-citizens-lived-alone-last-year-more-than-twice-as-many-as-a-decade-ago/)). A projection puts the figure at **about 122,000 by 2030** ([Mothership](https://mothership.sg/2024/11/122000-seniors-live-alone-singapore)). Among seniors aged 75 and over, about 40% lived alone or only with other seniors in 2025 (same Independent SG source).

```mermaid
xychart-beta
    title "Singapore residents aged 65 and over living alone"
    x-axis ["2014", "2024", "2025", "2030 projected"]
    y-axis "Number of seniors" 0 --> 130000
    bar [42100, 87200, 88400, 122000]
```

*Source: 2014 and 2024 from [MOH parliamentary reply, Oct 2025](https://www.moh.gov.sg/newsroom/data-on-seniors-aged-65-and-above-living-alone-and-plans-for-new-initiatives-to-prevent-unattended-deaths/); 2025 from MSF Family Trends Report 2026 via [The Independent SG](https://theindependent.sg/over-87000-senior-citizens-lived-alone-last-year-more-than-twice-as-many-as-a-decade-ago/); 2030 from [Mothership, Nov 2024](https://mothership.sg/2024/11/122000-seniors-live-alone-singapore). Status: **Secondary**; the 2030 figure was read from the article title only.*

Seniors also take more medicines than before. The share of older Singaporeans with three or more chronic conditions **nearly doubled, from 19.8% in 2009 to 37% in 2017** ([NUS News](https://news.nus.edu.sg/proportion-of-older-adults-with-multiple-chronic-diseases-surges/)). About **14.5% of community-dwelling seniors aged 66 and over take five or more prescription medicines**, and that polypharmacy was significantly linked to non-adherence ([Tan et al. 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6595067)). That figure uses data from around 2016–2017, and the notes found no newer national number.

```mermaid
xychart-beta
    title "Older Singaporeans with 3 or more chronic conditions, percent"
    x-axis ["2009", "2017"]
    y-axis "Percent" 0 --> 40
    bar [19.8, 37]
```

*Source: national survey (2009) and Duke-NUS THE SIGNS study (2017), reported in [NUS News](https://news.nus.edu.sg/proportion-of-older-adults-with-multiple-chronic-diseases-surges/) and [HealthXchange](https://www.healthxchange.sg/news/proportion-of-older-adults-with-multiple-chronic-diseases-surges). Status: **Secondary**. The two years come from different studies, so treat this as a trend indicator rather than a like-for-like comparison.*

Two more conditions make pills harder to tell apart. About **8.8% of Singapore residents aged 60 and over had dementia in 2023, and 51.5% of those cases were undiagnosed** ([PubMed 39868432](https://pubmed.ncbi.nlm.nih.gov/39868432/)). Roughly 180,000 adults aged 60 and over have some visual impairment ([Duke-NUS Medicus 2024](https://www.duke-nus.edu.sg/medicus/2024-issue-1/seeing-and-hearing-is-remembering)). Many seniors who sort their own pills therefore have memory or eyesight problems that nobody has spotted. A photo check doesn't depend on the senior's memory.

## Forgetting and confusion outnumber refusal three to one

The strongest piece of evidence is a verified Singapore survey: the Population Health Index survey of 1,528 community adults on daily medicines, 762 of them aged 65 and over ([BMC Health Serv Res 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC10464472/)). **22.3% of seniors were non-adherent.** Unintentional non-adherence (20.1%) was more than three times as common as intentional non-adherence (5.9%). Among older adults followed by SGH community nurses, the rate was much higher: **60% did not take medicines as prescribed** ([SingHealth](https://www.singhealth.com.sg/news/singapore-health/taking-your-meds-right)). That higher figure comes from a sicker group under nursing care, and its sample size was not confirmed.

The reasons matter because they show which part of the problem an app can fix. Fear of dependence was the most common reason, and it needs a pharmacist's counselling, not an app. Most of the next reasons are practical problems that reminders and a visual check address directly: too many medicines too many times a day, trouble with timing, forgetting, and not being able to read labels.

```mermaid
xychart-beta horizontal
    title "Reasons for non-adherence, non-adherent seniors aged 65 and over, percent"
    x-axis ["Fear of dependence", "Many doses a day", "Timing problems", "Just forgot", "No benefit seen", "Avoid side effects", "Too expensive", "Doctor changes therapy", "Unclear why needed", "Cannot read labels"]
    y-axis "Percent of non-adherent seniors" 0 --> 80
    bar [73.5, 24.1, 21.8, 20.0, 17.1, 14.7, 12.4, 9.4, 8.8, 8.8]
```

*Source: [Understanding reasons and determinants of medication non-adherence, BMC Health Serv Res 2023 (PMC10464472)](https://pmc.ncbi.nlm.nih.gov/articles/PMC10464472/), n = 170 non-adherent seniors; seniors could give more than one reason. Status: **Verified**.*

Label reading is a specifically senior problem. "Cannot read or understand labels" was cited by **8.8% of non-adherent seniors against 3.7% of younger adults (p = 0.034)** ([PMC10464472](https://pmc.ncbi.nlm.nih.gov/articles/PMC10464472/)). Language explains part of it. Singapore medication labels are mostly printed in English only, and **53% of Singaporeans aged 65 and over cannot read English well enough to benefit from them** ([HealthXchange](https://www.healthxchange.sg/news/making-medication-labels-easier-for-seniors-to-understand)). Duke-NUS is testing pictogram labels with polyclinic patients for this reason. For the app, this means it should speak its results in the user's language and should not rely on the senior reading the label.

```mermaid
pie title Singapore seniors aged 65 and over and English medication labels
    "Cannot read English well" : 53
    "Can read English well" : 47
```

*Source: [HealthXchange, on the Duke-NUS PROMISE pictogram study](https://www.healthxchange.sg/news/making-medication-labels-easier-for-seniors-to-understand). Status: **Secondary**. The 47% slice is simply 100 minus the published 53%.*

A pill that changes appearance is a specific moment of confusion. In US cohort studies, when a generic heart medicine changed colour, patients had **1.34 times the odds of stopping it; a shape change raised the odds to 1.66** ([Harvard DASH, Kesselheim et al. 2014](https://dash.harvard.edu/handle/1/33179307)). An earlier study found pill colour changes raised the odds of stopping antiepileptic drugs by more than 50% ([Harvard Gazette 2012](https://news.harvard.edu/gazette/story/2012/12/problem-with-generic-meds)). Both studies are observational, so they show a link rather than proof of cause. The app answers this case with a "re-enrol" flow: the senior photographs the new-looking pill with its label, and the app records it as the same medicine.

```mermaid
xychart-beta
    title "Odds of stopping a generic heart drug after its pill looks different"
    x-axis ["No change", "Colour changed", "Shape changed"]
    y-axis "Adjusted odds ratio" 0 --> 2
    bar [1.0, 1.34, 1.66]
```

*Source: Kesselheim et al., Ann Intern Med 2014, via [Harvard DASH](https://dash.harvard.edu/handle/1/33179307) and [HMS News](https://hms.harvard.edu/news/if-color-or-shape-generic-pills-changes-patients-may-stop-taking-them); about 11,500 US post-heart-attack patients. "No change" = 1.0 is the reference group by definition. Status: **Secondary**. No Singapore data on how often tender changes switch pill appearance was found.*

The harm is real but poorly measured at home. In a Singapore tertiary hospital, **8.1% of 1,000 unplanned adult admissions were caused by adverse drug reactions** ([PMC5099543](https://pmc.ncbi.nlm.nih.gov/articles/PMC5099543)). About a third of drug-related admissions are judged definitely preventable ([PMC6911719](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC6911719/)). WHO puts the global cost of medication errors at **USD 42 billion a year** ([WHO](https://who.int/news/item/16-09-2022-who-calls-for-urgent-action-by-countries-for-achieving-medication-without-harm)). The notes found no reliable published rate for seniors taking the wrong pill or mis-filling a pill box at home. One small trial even recorded 5 adverse events after patients switched to pill organisers, against none in the comparison group ([HCPLive](https://hcplive.com/view/pill-organizers-can-cause-more-harm-than-good)). That gap is worth naming in the pitch. Home errors happen where no clinician can see them, and an app that logs its checks would start producing that missing data.

## Existing tools remind or read, but none checks the pill

Reminder apps have not reached seniors. In a nationally representative survey of 2,228 Singaporeans aged 62 and over on prescription medicines, **only 0.5% used a medication reminder app and 2.1% more intended to**. Among those aged 80 and over, the combined figure was **0.4%** ([Ping et al. 2022](https://pmc.ncbi.nlm.nih.gov/articles/PMC9218158)). Non-adherent seniors were twice as likely as adherent ones to want an app (4.2% vs 2.1%), which suggests that the people who most need help are the most open to it.

```mermaid
xychart-beta
    title "Use or intend to use a medication reminder app, Singapore adults 62 and over, percent"
    x-axis ["All 62 and over", "Age 62 to 69", "Age 80 and over", "Non-adherent", "Adherent"]
    y-axis "Percent" 0 --> 5
    bar [2.6, 4.2, 0.4, 4.2, 2.1]
```

*Source: [Ping et al., Exploratory Research in Clinical and Social Pharmacy 2022 (PMC9218158)](https://pmc.ncbi.nlm.nih.gov/articles/PMC9218158), n = 2,228. Status: **Secondary** (taken from a search extract of the paper's table; open the full text to confirm).*

Low app use is not a phone problem. **Smartphone ownership among Singapore seniors rose from 74% in 2017 to 89% in 2022** ([IMDA blog](https://www.imda.gov.sg/resources/blog/blog-articles/2024/03/digital-advocate-guides-seniors-digital-transformation); [IMDA Digital Society Report](https://www.imda.gov.sg/assets/df67e0d4-3a1d-4fe1-a438-51ca36ab9b3a.pdf)), and government programmes have trained **more than 340,000 seniors** in digital skills ([MDDI](https://www.mddi.gov.sg/newsroom/pq-on-improving-effectiveness-of-digital-literacy-programmes-for-elderly/)). Seniors have phones and know how to use them. The apps on offer don't fit them: studies cite poor interfaces, too much setup, cost and low perceived ease of use ([Springer 2026](https://link.springer.com/article/10.1007/s41347-026-00601-x); [BMC Geriatrics 2023](https://link.springer.com/article/10.1186/s12877-023-04628-0)). The oldest seniors are still a gap. Only about 60% of residents aged 75 and over owned a smartphone in 2020, though that figure is unverified. A caregiver-phone mode is a fair equity feature for them.

```mermaid
xychart-beta
    title "Smartphone ownership in Singapore, percent"
    x-axis ["Seniors 2017", "Seniors 2022", "All residents 2022", "Age 75 and over 2020"]
    y-axis "Percent" 0 --> 100
    bar [74, 89, 97, 60]
```

*Source: seniors 2017 from [IMDA blog, Mar 2024](https://www.imda.gov.sg/resources/blog/blog-articles/2024/03/digital-advocate-guides-seniors-digital-transformation); seniors 2022 from [IMDA Singapore Digital Society Report](https://www.imda.gov.sg/assets/df67e0d4-3a1d-4fe1-a438-51ca36ab9b3a.pdf); all residents from [Business Today](https://www.businesstoday.com.my/2023/11/04/singapore-household-internet-access-reach-99-smartphone-ownership-hit-97/); age 75 and over from [NTU](https://www.ntu.edu.sg/business/news-events/news/story-detail/smartphones-taking-over-the-lives-of-singapore-s-seniors--when-does-heavy-use-cross-into-addiction). Status: **Secondary** for the first three; the IMDA "seniors" age band is assumed to be 60 and over and was not confirmed. **Unverified** for the 75 and over bar. Newer age-band data sits in a [data.gov.sg dataset](https://data.gov.sg/datasets/d_65567444c3df02aceb795897bbd183c9/view) that was not opened.*

The competitor scan found five families of products, and none of them checks the pill itself. Pill identifiers look pills up in US databases. Reminder and label-scanning apps build schedules. Smart dispensers lock away doses. Assistive readers read labels aloud. Singapore's own HealthHub offers records, reminders and refills, but nothing camera-based. The table below compares them on the three jobs the proposed app does.

| Product | Type | Reads labels | Reminds | Checks the user's own pills | Checks a weekly pill box | Runs on the phone | Singapore fit |
|---|---|---|---|---|---|---|---|
| Drugs.com, WebMD, Medscape pill identifiers | Database lookup by imprint, colour, shape | No | No | No, US database only | No | No, online | Poor: US drugs, no photo recognition ([Drugs.com](https://apps.apple.com/us/app/-/id398305495), [WebMD](https://www.webmd.com/pill-identification/default.htm)) |
| Smart Pill ID and similar photo ID apps | AI photo pill ID | No | Some | No, generic US database | No | Unknown | Poor: US prescription drugs only ([App Store](https://apps.apple.com/us/app/smart-pill-id2/id1510826946)) |
| Medisafe, MyTherapy | Reminder app | Barcode or database search | Yes | No, pill picture is a drawn icon | No | No, cloud account | Medium: English, manual setup ([Medisafe](https://apps.apple.com/app/id573916946), [MyTherapy](https://apps.apple.com/app/id662170995)) |
| Rx AI, RxScan, TakeToday, SnapRx | Label scan to reminder | Yes | Yes | No | No | Mixed | Medium: built for US or NZ labels ([Rx AI](https://play.google.com/store/apps/details?id=com.rxai.app), [RxScan](https://apps.apple.com/us/app/rxscan/id6778699478)) |
| HealthHub SG | Government health app | Shows records | Yes | No | No | No, national records | High reach, no camera check ([Smart Nation](https://www.smartnation.gov.sg/initiatives/healthhub)) |
| Hero, Livi, MedMinder, e-Pill | Smart dispenser hardware | No | Yes | No, dispenses whatever was loaded | Replaces the box, does not check it | N/A | Poor: US subscriptions of roughly US$30–125 a month, none found in Singapore ([Senior List](https://theseniorlist.com/medication/dispensers)) |
| Pillo / Pria, HiDO | Camera dispenser | No | Yes | No, camera watches faces | No | No | Poor: US home care ([MobiHealthNews](https://mobihealthnews.com/node/145353)) |
| Seeing AI, Lookout, ScripTalk | Assistive label readers | Yes, aloud | No | No | No | Partly | Medium: no help once the pill leaves the bottle ([AARP](https://www.aarp.org/personal-technology/talking-prescription-drug-labels/)) |
| Be My Eyes, Aira | Human visual help | Through a person | No | Only through a person | Only through a person | No | Privacy cost; terms discourage safety-critical use ([veroniiiica.com](https://veroniiiica.com/assistive-technology-for-medication-labels/)) |
| ConviDose multi-dose sachets | Pharmacy packing service | Pharmacy does it | No | Pharmacy checks upstream | Sachets replace the box | N/A | High, but only for enrolled patients on 5 or more chronic drugs ([PMC7585883](https://pmc.ncbi.nlm.nih.gov/articles/PMC7585883)) |
| **Proposed app** | **Reminder plus personal pill check** | **Yes, at enrolment** | **Yes** | **Yes, against enrolled photos** | **Yes, slot by slot** | **Yes** | **Built for Singapore: four-language voice, free** |

The gap is clear but has limits. Pill-in-hand checking against personal photos is uncrowded. Label scanning is crowded, and reminders are already in HealthHub, so the app should present itself as the "last-metre" check that complements HealthHub rather than as a rival reminder app. Singapore's own advice already points to this behaviour. SingHealth tells seniors to use a pill box and keep a medication list with photos of their pills ([SingHealth Polyclinics](https://polyclinic.singhealth.com.sg/news/shp-pop/We-Share-Smart-Steps-to-Medication-Success)). The proposed enrolment step is a digital version of that advice. Two risks belong in the pitch. Patents such as US10896244 and US10229321 claim photo-identify-confirm workflows ([US10896244](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/10896244); [US10229321](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/10229321)), which matters for commercial release but not for a hackathon prototype. And HealthHub could add a similar feature.

## Matching against five pills beats identifying thousands

The core technical idea is that the app never has to answer "what pill is this?" It only answers "which of *your* pills is this, if any?" That changes the difficulty completely. Open-ended photo identification across thousands of drugs is hard. The best smartphone result under 12 real-world lighting and background conditions was **51.1% top-1 and 78.4% top-5** ([JMIR Med Inform 2021](https://medinform.jmir.org/2021/7/e26000)). ("Top-1" means the first guess was right. "Top-5" means the right answer was somewhere in the first five guesses.)

The method that works is **metric learning**, and it is the same idea the app uses. Instead of training a classifier with one output per pill, the model turns each photo into a list of numbers called an **embedding**. Photos of the same pill produce embeddings that sit close together. The app then compares a new photo with the stored photos and picks the closest one, measuring closeness with **cosine similarity**, where 1.0 means identical direction and lower means less alike. On the ePillID benchmark, which has about 4,900 pill types and often only one reference photo per side, metric learning reached **about 91–92% top-1**, against a plain classifier that scored far lower (mean average precision 72.65 vs about 95) ([ePillID](https://ar5iv.arxiv.org/html/2005.14288)). A general-purpose image-text model (CLIP) used with no pill training scored only **10.54%** ([MIRA-Pill, CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html)).

```mermaid
xychart-beta
    title "Top-1 accuracy on ePillID, about 4900 pill types, percent"
    x-axis ["CLIP zero-shot", "Imprint reader only", "ResNet18 metric", "ResNet50 metric", "ResNet101 metric", "MIRA-Pill"]
    y-axis "Top-1 percent" 0 --> 100
    bar [10.54, 26.20, 87.87, 90.71, 92.23, 94.33]
```

*Source: CLIP, imprint reader (Qwen2-VL-2B) and MIRA-Pill from [MIRA-Pill, CMC 2026](https://www.techscience.com/cmc/v89n3/69354/html); ResNet metric-learning rows (GAP@1, which approximates top-1) from [ePillID, Usuyama et al. 2020](https://ar5iv.arxiv.org/html/2005.14288). The plain softmax classifier is omitted because the paper reports it on a different metric (MAP 72.65). Status: **Verified against the papers' online text** (read in the papers themselves, not recomputed). MIRA-Pill combines visual matching with reading the imprint text.*

The same papers show where matching fails. The lowest-precision pills were "mostly white round tablets or capsules with hard-to-read engraved imprints" ([npj Digit Med 2019](https://pmc.ncbi.nlm.nih.gov/articles/PMC6550183)). Near-twins that differed by one imprint character fooled every visual-only model, and photos of one side were much weaker than photos of both sides ([ePillID](https://ar5iv.arxiv.org/html/2005.14288)). Ordinary OCR (text reading) can't rescue this. Tesseract recalled only 4–6.5% of imprint tokens, while a small vision-language model managed 63–65% ([MIRA-Pill](https://www.techscience.com/cmc/v89n3/69354/html)), and that model is too heavy for a phone check at every dose. With 5–10 enrolled pills, accuracy should be far above the 4,900-way figures, *unless two of the user's own pills look alike*. That exception drives the design.

### DINO features keep the detail that "same object" matching needs

The app needs an off-the-shelf model that produces good embeddings without the team training it. Self-supervised DINO models from Meta are the strongest candidates. On instance-retrieval benchmarks, which test "find photos of this exact object", **DINOv3 ViT-S scores 49.5 on Oxford-Hard against 39.5 for DINOv2 ViT-S, at the same 21 million parameters**. Among large models, SigLIP 2 (an image-text model like CLIP) scores only **25.1, against 58.2 for DINOv2 and 60.7 for DINOv3** ([DINOv3 paper](https://arxiv.org/html/2508.10104v1)). Image-text models learn "what kind of thing is this", while DINO models keep the fine detail that tells two similar objects apart.

```mermaid
xychart-beta
    title "Instance retrieval, Oxford-Hard score, higher is better"
    x-axis ["DINOv2 ViT-S", "DINOv3 ViT-S", "DINOv2 ViT-B", "DINOv3 ViT-B", "SigLIP 2 g", "PE-core G", "DINOv2 ViT-g", "DINOv3 7B"]
    y-axis "Oxford-Hard mAP" 0 --> 70
    bar [39.5, 49.5, 51.0, 58.5, 25.1, 32.7, 58.2, 60.7]
```

*Source: [DINOv3 paper, arXiv 2508.10104](https://arxiv.org/html/2508.10104v1), Table 9 and the distilled-model table. Status: **Secondary**. The researcher matched the large-model rows by their order in the extracted text and checked them against the paper's stated gaps. Phone-sized models are the first four bars. These are landmark-photo benchmarks, not pills. **No published paper has tested DINOv2, DINOv3 or SigLIP 2 on pills**, so the team must run that test.*

Licences and phone readiness decide the first choice. A ready-made **LiteRT fp16 port of DINOv2 ViT-S/14 exists (45 MB, 448×448 input, features 0.996 correlated with full precision)** ([HF litert-community](https://huggingface.co/litert-community/DINOv2-ViT-S14-LiteRT)), and DINOv2 is believed to be Apache-2.0 (from memory, to be confirmed). DINOv3 weights use a custom gated "DINOv3 License" ([HF card](https://huggingface.co/facebook/dinov3-vits16-pretrain-lvd1689m)), and the team would have to convert them itself. As a fast baseline, Google's MediaPipe Image Embedder (MobileNetV3) runs in **3.94 ms on a Pixel 6 CPU**, but nobody has benchmarked it for instance retrieval ([MediaPipe](https://developers.google.com/edge/mediapipe/solutions/vision/image_embedder)). The closest working template is VisionAId, an offline Android app for blind users. It cuts out the object with YOLO, embeds it, and compares it with about 50 enrolment embeddings per object using a per-object threshold clamped between 0.55 and 0.75 ([arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)). Its thresholds were tuned for a different model and must be recalibrated for DINO.

Speed is acceptable for a "take a photo, get an answer" flow. On a Galaxy S21 Ultra CPU, VisionAId measured about 450 ms per embedding for a CLIP-family model. INT8 quantisation of a DINOv2-based ViT cut latency 2.4 times with at most 2% accuracy loss ([arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)). The notes' own estimate is under a second for a 7-slot pill box on a phone with a GPU or NPU, and a few seconds on a CPU-only mid-range phone. That estimate has not been measured, so the team should time it on their own phone.

### YOLO finds pills easily; telling them apart is the hard part

Detection (drawing a box around each pill) is a solved problem when pills don't overlap. On the MEDISEG dosette-box dataset, YOLO scored **99.4–99.5 mAP@50 with 3 pill types but only 62–80 with 32 types**, and errors clustered on "visually similar small white tablets and partially occluded pills" ([MEDISEG, arXiv 2603.10825](https://arxiv.org/html/2603.10825)). (mAP@50 measures how well boxes and labels match the truth, on a 0–100 scale.) The drop comes from telling pill types apart, not from finding pills. So YOLO should only answer "where is a pill?" and leave "which pill?" to the embedding stage.

```mermaid
xychart-beta
    title "YOLO on MEDISEG pill-box photos, mAP at IoU 50"
    x-axis ["YOLOv8 3 pills", "YOLOv9 3 pills", "YOLOv8 32 pills", "YOLOv9 32 pills"]
    y-axis "mAP50" 0 --> 100
    bar [99.4, 99.5, 62.2, 80.1]
```

*Source: [MEDISEG, arXiv 2603.10825](https://arxiv.org/html/2603.10825). Status: **Secondary** (read from the paper's HTML version). The YOLOv8 32-pill run was stopped at epoch 18 and is incomplete.*

Overlap is the dominant failure in multi-pill scenes. In a 2026 few-shot study, accuracy with overlapping pills fell to **0.131–0.406 with one example per pill**, rising only to 0.740 with ten ([arXiv 2603.10833](https://arxiv.org/html/2603.10833v1)). A weekly pill box helps here, because its slots are physically separate and each slot can be cropped on its own. For pills in the hand, asking the user to spread pills on a white card does the same job. The recommended nano detector, YOLO26n, has **2.4 million parameters and exports directly to LiteRT and ONNX**, but Ultralytics models are licensed **AGPL-3.0** ([Ultralytics](https://docs.ultralytics.com/models/yolo26/)). For a hackathon demo that's acceptable. A released app would need an Apache-licensed detector or simple segmentation on a white card.

The pipeline below puts these pieces together. Enrolment happens once per medicine, ideally with a caregiver. The check happens at every dose and runs fully on the phone.

```mermaid
flowchart TD
    subgraph ENROL["Enrolment, once per medicine, caregiver can help"]
        E1["Photograph the pharmacy label"] --> E2["On-device text reading pulls out name, dose and times"]
        E2 --> E3["User or caregiver confirms the details"]
        E3 --> E4["Photograph each pill on a white card, both sides, 3 to 5 photos per side"]
        E4 --> E5["Quality check: reject blurry or glary photos"]
        E5 --> E6["Make DINOv2 embeddings plus colour and size features"]
        E6 --> E7{"Two enrolled pills look alike?"}
        E7 -- "Yes" --> E8["Warn: these two look alike, check the imprint"]
        E7 -- "No" --> E9["Save to encrypted on-phone gallery"]
        E8 --> E9
    end
    subgraph CHECK["Check at each dose, fully on the phone"]
        C0["Reminder in the user's language"] --> C1["Camera on pill in hand or open pill box"]
        C1 --> C2["Auto-capture sharpest frame, blur and glare check"]
        C2 --> C3["YOLO nano finds each pill or each pill-box slot"]
        C3 --> C4["Crop each pill and make its embedding"]
        C4 --> C5["Compare with this user's enrolled pills only"]
        C5 --> C6{"Score and margin over second-best pill"}
        C6 -- "High and clear" --> R1["Matches your photo of your pill"]
        C6 -- "In between" --> R2["Not sure, please check the label or ask your pharmacist"]
        C6 -- "Low" --> R3["Does not match your enrolled photos"]
        R1 --> S1["Show enrolled photo beside live photo and speak the result"]
        R2 --> S1
        R3 --> S1
        S1 --> S2["User taps or says I took it"]
        S2 --> S3["Local log a caregiver can review"]
    end
    E9 -.-> C5
```

## A wrong "match" is the failure that matters

The most dangerous error is the app saying a wrong pill matches. Clinical research shows people over-trust decision aids. A systematic review of automation bias found that confidence displays and where the advice sits on screen help reduce it ([Goddard et al., JAMIA 2012](https://pmc.ncbi.nlm.nih.gov/articles/PMC3240751)). As cited in a later study, incorrect decision support raised commission errors by 26% compared with no support ([PMC5356416](https://pmc.ncbi.nlm.nih.gov/articles/PMC5356416)). Hospital barcode-scanning gives a warning example. Nurses developed **15 workarounds**, including scanning a drug instead of looking at it ([Koppel et al., JAMIA 2008](https://academic.oup.com/jamia/article/15/4/408/731255)), and workarounds were tied to administration errors with an adjusted odds ratio of **3.06** ([PMC7646849](https://pmc.ncbi.nlm.nih.gov/articles/PMC7646849)). The senior-app equivalent is re-scanning until the app says "match". All of this evidence comes from clinicians, and no study of seniors using consumer pill apps was found. The design therefore uses three answers instead of two, never confirms a dose on its own, and shows the enrolled photo next to the live one so the senior still makes the final check. This is "human-in-the-loop" in the terms of Singapore's Model AI Governance Framework ([PDPC](https://www.pdpc.gov.sg/-/media/files/pdpc/pdf-files/resource-for-organisation/ai/sgmodelaigovframework2.pdf)). It fits because the harm from a wrong pill is severe.

Wording also decides the regulatory position. HSA judges software by **intended use**: a product meant for "investigation, detection, diagnosis, monitoring, treatment or management" of a medical condition is a medical device ([HSA Digital Health](https://www.hsa.gov.sg/medical-devices/digital-health/)). Wellness and healthy-lifestyle products are not ([HSA telehealth guidance](https://www.hsa.gov.sg/docs/default-source/hprg-mdb/regulatory-guidelines-for-telehealth-products-rev-2-1.pdf)). A reminder and organisation aid that says "this matches the photo you enrolled" sits on the safer side. Claims such as "prevents medication errors", "correct medication" or any dosing or interaction advice push it toward regulated software. HSA's AI-SaMD exemption announced in 2025 covers only public healthcare entities, not student or commercial apps ([HSA](https://www.hsa.gov.sg/announcements/response-to-feedback-from-public-consultation-on-the-proposed-exemption-from-manufacturer-s-licensing-and-product-registration-requirements-for-artificial-intelligence/)). A hackathon prototype isn't supplied to the public, so registration doesn't apply yet. The pitch should still show the team understands the intended-use test, and should say that a public release would go through HSA's consultation scheme first. The notes couldn't open the full HSA PDFs, so whether HSA lists reminder or pill-ID apps as examples is unconfirmed.

Privacy is mostly solved by architecture. If photos, labels and logs never leave the phone, the developer collects almost nothing, and PDPA exposure drops sharply. Consent, protection and retention still apply to anything collected, including crash logs and backups ([PDPC AI advisory guidelines](https://www.pdpc.gov.sg/-/media/files/pdpc/pdf-files/advisory-guidelines/advisory-guidelines-on-the-use-of-personal-data-in-ai-recommendation-and-decision-systems.pdf)). Using user photos to train models would need AI-specific consent ([Norton Rose Fulbright, 2026](https://www.nortonrosefulbright.com/en/insights/publications/2026/08/ai-governance-the-singapore-way)), so the simplest position is not to train on them. MOH and HSA's **AIHGle 2.0 (March 2026)** gives a ready structure for the responsible-AI slide, with seven principles: safety, fairness, transparency, explainability, robustness, security and data protection, and alignment to human values ([MOH](https://moh.gov.sg/licensing-and-regulation/artificial-intelligence-in-healthcare); [Baker McKenzie](https://www.bakermckenzie.com/en/insight/publications/2026/03/singapore-moh-and-hsa-launch-refreshed-ai-in-healthcare-guidelines)). It also separates roles: the team is the developer, a pharmacy or caregiver could be the deployer, and the senior is the user.

Fairness here means equal *error* rates across the conditions seniors actually live in. Pill colour shifts under fluorescent light and different light hues ([PMC8367115](https://pmc.ncbi.nlm.nih.gov/articles/PMC8367115)). Enrolling in the user's own home lighting is a strong fix, but it has to be tested where it fails. Language is a known gap. Google ML Kit's on-device text recognition supports Latin and Chinese scripts but reportedly not Tamil (unverified) ([ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/v2)), so the app should speak results in all four languages even when label reading is English-only, and say that plainly. Voice suits seniors. A review of 60 studies found older adults learn voice devices easily, and the main problems were speech-recognition errors and having no screen to echo what was said ([JMIR 2024](https://www.jmir.org/2024/1/e50534)). So the app should both speak and show its result. On energy, the evidence conflicts. One Qualcomm-co-authored study reports about 90% less energy per query on the phone ([Qualcomm](https://www.qualcomm.com/news/onq/2025/09/shifting-ai-inference-from-the-cloud-to-your-phone-can-reduce-ai-costs)), while an independent study finds phones about 3× less efficient than batched servers for LLMs ([arXiv 2609.11940](https://arxiv.org/pdf/2609.11940)). The honest claim is narrower: small vision models that run only when needed, plus heavy label parsing once per prescription instead of at every dose.

## Recommendations

### Model choices

| Stage | First choice | Why | Upgrade or fallback |
|---|---|---|---|
| Find pills in the photo | YOLO26n (or YOLO11n) trained as a **single "pill" class** on MEDISEG (CC BY 4.0) plus a few hundred of the team's own photos | Detection is easy; identity confusions pull down multi-class mAP ([MEDISEG](https://arxiv.org/html/2603.10825)) | For the pill box, crop each slot from a grid instead. For release, use an Apache-licensed detector or white-card segmentation to avoid AGPL |
| Describe each pill | **DINOv2 ViT-S/14**, existing LiteRT fp16 file, GPU delegate; try 224 px input if 448 px is slow | Permissive licence (to confirm), ready Android port, strong instance retrieval | **DINOv3 ViT-S/16**: +10 Oxford-Hard at the same size, but custom licence and self-conversion. MediaPipe MobileNetV3 as a speed baseline |
| Decide | Cosine similarity to the user's own gallery, combined with a colour histogram and pill size from the white card | Colour was the most important appearance cue after imprint ([JMIR 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC9883737/)) | Per-pill thresholds learned at enrolment, in the VisionAId style ([arXiv 2607.02371](https://arxiv.org/pdf/2607.02371)) |
| Read labels | On-device OCR at enrolment only, with user confirmation | Labels are read once; checks happen every dose | Don't use CLIP or SigLIP as the matcher; their instance retrieval is weak |

Before building the app, spend about an hour in Python comparing DINOv2-S, DINOv3-S and MobileNetV3 on 20–30 photos of real local pills, including at least two white round tablets. That single test answers the biggest open technical question.

### Design rules

The app should give three answers: "matches your photo", "not sure", and "does not match". Set the thresholds so a false "match" is very rare, and accept more "not sure" answers to get there. A "not sure" answer should also be given whenever the best and second-best enrolled pills score close together. At enrolment, the app should compare every pair of the user's pills and warn when two look alike ("these two look alike; check the imprint"). Each pill should be enrolled on both sides, 3–5 photos per side, under the user's own lighting. The app should never mark a dose as taken by itself; the user taps or says "I took it". After a "not sure" or "does not match", the app should send the user to the label, caregiver or pharmacist rather than inviting a re-scan. Each result should show the enrolled photo beside the live photo and speak the drug name in English, Mandarin, Malay or Tamil. A check should take one action and under about three seconds, with auto-capture of the sharpest frame to handle tremor, 48 dp touch targets and large high-contrast text. All data should stay on the phone in encrypted storage, with no account, no default telemetry, no training on user photos, and one-tap deletion.

To stay outside HSA's medical-device scope, use wording like this:

| Avoid | Use instead |
|---|---|
| "Correct medication" / "Wrong medication" | "Matches your enrolled photo" / "Does not match your enrolled photos" |
| "Prevents medication errors" | "Helps you organise and follow your own prescribed routine" |
| "Identifies your pills" | "Compares with the photos you took of your pills" |
| Any dose, interaction or condition advice | "Not medical advice. Check with your pharmacist or doctor." shown in the app and the pitch |

### Success measures and tests for the submission

| Measure | How to test | Target to state |
|---|---|---|
| False "match" rate (the safety metric) | Weekly box with one deliberately swapped look-alike pill, many runs | As close to zero as possible; report it separately from overall accuracy |
| "Not sure" rate | Same test set | Report it honestly; a higher rate is acceptable if false matches stay rare |
| Fairness | Matrix of lighting (daylight, warm LED, fluorescent, dim) × background (pill box, palm, different skin tones) × steady vs shaky capture × label language | Similar false-match rates in every cell |
| Speed and battery | Time per check on a mid-range Android phone; battery used over a simulated week of 3 checks a day | Under about 3 seconds per check |
| Usability | 2 rounds of 5–8 seniors aged 60 and over, at least 2 language groups, at least 1 low-vision or tremor participant; think-aloud on 4 tasks ([NN/g](https://www.nngroup.com/articles/why-you-only-need-to-test-with-5-users/)) | SUS above 68, the average score ([Bentley UX Center](https://www.bentley.edu/centers/user-experience-center/what-every-client-should-know-about-sus-scores)) |
| Over-trust | During usability testing, show a wrong pill and see whether the senior catches it | Report the catch rate |

### Gaps the team should fill itself

The notes leave several holes that the team's own work can turn into strengths. A short survey of seniors and caregivers, recruited through Active Ageing Centres or Digital Ambassador sessions, should ask whether they use weekly pill boxes, whether a pill's changed appearance has confused them, which language they want spoken, and whether they would let a caregiver enrol pills. That would supply the Singapore pill-box and appearance-change data no published source has. Technically, the team should run the first DINO-on-pills test (for example frozen DINOv2-S on ePillID consumer-to-reference photos plus their own local pills), measure latency and battery on a real mid-range phone, and confirm the DINOv2, MediaPipe and dataset licences. On the evidence side, they should open the Ping et al. paper for its barrier figures, pull 2023–2024 smartphone ownership by age from data.gov.sg, and consider emailing HSA to ask whether a "matches your enrolled photo" feature falls under medical-device control. Every Secondary number on a slide should be checked against its original before the 9 January 2027 deadline.

## Conclusion

The research narrows the problem in a useful way. Singapore doesn't need another pill identifier or another reminder app; both exist and seniors don't use them. What's missing is a check that works after the pill leaves its labelled bottle, for a senior who lives alone, may not read English, and may not notice a memory problem. Shrinking the task to "is this one of my own five to ten pills?" turns a 51%-accuracy problem into one where established methods should do well. It also shows where they will fail: two white round tablets that look the same. A team that demonstrates its "not sure" band catching exactly that case, using honest look-alike tests, will show judges both understanding and responsible AI in one result.

The most valuable thing the team can produce is data that doesn't exist yet. Nobody has published DINO accuracy on pills, a false-match rate for personal pill verification, or how often Singapore seniors are confused by their own pill boxes. A small, carefully reported test and survey would be original evidence rather than a summary of other people's numbers. If the app logs its checks on the phone, it would also start measuring home medication errors that clinicians currently never see.
