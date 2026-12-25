# Shortlisted Ideas: YAI AI for Good (University)

Deadline: Sat 9 Jan 2027, 23:59 SGT

---

## Idea 1: Fall detection for seniors living alone

**Problem:** More and more seniors in Singapore live alone, and falls at home can go unnoticed for hours or days.

**Evidence:**
- Seniors living alone more than doubled: 41,200 (2015) to 88,400 (2025), per the MSF Family Trends Report 2026 (via SCMP)
- About 40% of seniors aged 75+ live alone or only with other seniors (2025); about 1 in 4 of them need help with at least one daily activity (MOH)
- 1 in 3 people aged 65+ fall at least once a year; 1 in 2 of those aged 80+ (SMJ review)
- 63% of seniors' falls happen at home; about 8,000 fall-related hospital admissions a year (MOH, 2016)
- A charity estimates 33–42 undiscovered "lonely deaths" a year (SCMP)

**AI's job:** Pose estimation (e.g. YOLO-pose) on an old Android phone placed in the room detects a fall or long inactivity, then alerts family or a caregiver.

**Where AI isn't the tool:** Rules decide when to alert (e.g. lying on the floor for more than X seconds); a human (family) confirms and acts.

**Gap vs existing solutions:** Pull-cord alarms need the senior to be conscious and able to reach them. Wearables get forgotten or aren't charged.

**Testing plan:** 20+ staged cases (falls on a mat, and normal activities like sitting, bending or lying on a sofa) plus 8 stand-ins. Measure the missed-fall rate, the false-alarm rate and the time to alert.

**Responsible AI:**
- Privacy: on-device only, skeleton data only, no video stored
- When it's wrong: false alarms vs missed falls
- Fairness: body types, wheelchair users, lighting
- Over-reliance: it does not replace check-ins
- Keeps running: reuses old phones, so no running cost

---

## Idea 2: Scam checker for seniors

**Problem:** Seniors are increasingly targeted by scams and lose more per case than any other age group.

**Evidence:**
- Seniors (65+) were about 15% of scam victims in 2025, up from 8.4% in 2024, the only age group that rose (SPF)
- Average loss per senior victim was S$37,053 in 2025, the highest of any age group; S$42,347 in the first half of 2026 (SPF)
- Among senior victims: 22.5% investment scams, 21% government-official impersonation scams
- Total scam losses in Singapore were S$913M in 2025

**AI's job:** An LLM checks a forwarded message, a screenshot or a spoken description of a call, and explains in the senior's language (English, Mandarin, Malay, Tamil, dialect) whether it looks like a scam and why.

**Where AI isn't the tool:** Hard rules for known red flags (asks for OTP, asks to transfer money, gift cards) always trigger a warning. The app suggests calling the ScamShield helpline or a trusted family member.

**Gap vs existing solutions:** ScamShield blocks and reports scams but doesn't explain them conversationally or speak dialect.

**Testing plan:** 20+ real scam samples from public police advisories plus 20 legitimate messages. Measure accuracy, the false-alarm rate and whether seniors (or stand-ins) understood the explanation.

**Responsible AI:**
- Privacy: don't send other people's personal info to the AI; strip phone numbers and names
- When it's wrong: a missed scam is costly, so it always errs on the side of caution
- Fairness: across languages and literacy levels
- Over-reliance: teaches the red flags, not just a verdict

---

## Sources

- MOH, care needs of seniors: https://www.moh.gov.sg/newsroom/meeting-the-evolving-care-and-living-needs-of-seniors/
- SCMP, seniors living alone: https://scmp.com/week-asia/people/article/3376621/singapores-seniors-living-alone-double-number-concerns-mount-over-undiscovered-deaths
- SMJ review on falls: https://pmc.ncbi.nlm.nih.gov/articles/PMC5778264
- MOH 2016 falls speech: https://www.moh.gov.sg/newsroom/speech-by-dr-amy-khor-senior-minister-of-state-for-health-at-health-promotion-board's-launch-of-falls-prevention-awareness-campaign-9-july-2016/
- SPF Scams 2025: https://www.police.gov.sg/Media-Hub/Police-Life/2026/02/Scams-and-Cybercrime-Fell-by-Almost-a-Quarter-in-2025
- SPF Annual Scam Brief 2025: https://www.police.gov.sg/-/media/SPF/Advisories/Scams/Annual-Scam-and-Cybercrime-Brief-2025.pdf
- Seniors 15% of victims: https://theonlinecitizen.com/2026/05/07/seniors-aged-65-and-above-made-up-15-of-scam-victims-in-2025-losing-s-37-000-on-average

Note: verify headline figures against the original MSF, MOH and SPF documents before putting them in the submission.
