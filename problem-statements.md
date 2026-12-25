# More Problem Statements: Research Notes (17 Dec 2026)

A wider scan of community problems in Singapore where AI could do a core job.
These are raw problem statements, not chosen ideas. See `ideas.md` for the shortlist.

---

## 1. Seniors not taking medication correctly
- **Who:** Seniors with chronic diseases
- **Evidence:** 60% of people aged 60+ with a chronic disease did not take medication as prescribed (SGH study, 2021). Complex regimens and many drugs were the main drivers, not cost. 14.5% of seniors aged 66+ take 5+ medications, and this was linked to non-adherence (Tan et al., 2019).
- **AI angle:** Photograph pill packets or prescription labels, and the app builds a daily schedule with voice reminders in the senior's language. Camera check: "Is this the right pill right now?"

## 2. Dengue breeding sites inside homes
- **Who:** Households, especially seniors
- **Evidence:** 65% of Aedes breeding sites in dengue cluster areas were in homes (NEA, 2025). 20,469 breeding habitats were found in 565,730 inspections. Top spots: pails, flowerpot plates, gutters. 4,000+ habitats in Q2 2026 alone, up about 110% on the previous quarter.
- **AI angle:** A computer-vision "home check" where you photograph corners of your home and it flags likely breeding spots (stagnant water, flowerpot plates, pails). A weekly guided checklist.

## 3. Workers with disabilities keeping their jobs
- **Who:** Persons with intellectual disability or autism, and their job coaches
- **Evidence:** Disability employment rate is 34.7% (2024/25), below the overall workforce. Retention after hiring is the main problem (ST / SG Enable). Job coaching lasts up to 12 months only.
- **AI angle:** A visual and voice "task coach" on a phone: step-by-step picture prompts for work tasks, with the camera checking whether each step is done. Helps the worker stay independent after the job coach leaves.

## 4. Stroke survivors doing rehab at home
- **Who:** Stroke survivors and caregivers
- **Evidence:** About 1/3 of stroke survivors have aphasia (language difficulty). The MOH stroke rehabilitation guideline (2025) covers home-based rehab, but adherence after discharge is a known problem.
- **AI angle (A):** Pose estimation counts exercise reps and checks form from the phone camera.
- **AI angle (B):** Speech practice for aphasia; speech recognition scores word attempts in English, Mandarin or Malay.

## 5. Youth mental health and help-seeking
- **Who:** Youths aged 15–35
- **Evidence:** About 1 in 3 report severe or extremely severe depression, anxiety or stress symptoms (National Youth Mental Health Study). Of those with severe symptoms, only about 20% sought medical help; most turn to friends and family. Stigma and "handle it myself" attitudes are the barriers.
- **AI angle:** An anonymous check-in or journaling companion that helps youths put feelings into words and nudges them toward real help (CHAT, helplines).
- **Caution:** High risk. The responsible-AI section would need to be very strong (crisis handling, never replacing professionals).

## 6. Deaf and hard-of-hearing access
- **Who:** Deaf and hard-of-hearing people, especially at clinics and service counters
- **Evidence:** Few sign language interpreters (SADeaf: about 8 staff plus 55 ad-hoc community interpreters). Deaf patients may be wrongly assumed to lack capacity when communication isn't pursued (SMA, 2024).
- **AI angle:** Live captioning plus simple-English rewriting for counters and clinics. (Recognising SgSL signs is much harder because there's no public dataset.)

## 7. Outdoor workers and heat stress
- **Who:** Construction and outdoor workers, mostly migrant workers
- **Evidence:** 29 high heat-stress days in 2025, up from 21 in 2024. MOM made heat-stress measures mandatory from 1 Dec 2026. 213 employers have faced enforcement action.
- **AI angle:** A multilingual voice app (Bengali, Tamil, Mandarin) that combines live heat data with the worker's task to give rest and water alerts and a symptom check.
- **Note:** The AI is a weaker "core" here; it's mostly data plus rules.

## 8. Autism communication
- **Who:** Children with autism and their caregivers
- **Evidence:** Communication difficulties get misread as rudeness or defiance (SMA, 2024). Caregiver burnout. Augmentative and alternative communication (AAC) tools like PECS help.
- **AI angle:** An AAC app that generates picture cards and voice in local languages from a caregiver's description, or a "social story" generator for new situations (first dentist visit, etc.).

## 9. Food support coordination
- **Who:** Low-income families and food charities
- **Evidence:** About 1 in 10 Singaporeans were food insecure at least once in a year (2020 study). 125+ food support groups with little coordination (Lien Centre). Hunger Report III (2025) surveyed 52 providers.
- **Note:** The competition page's own worked example (Pantry Bundle Planner) is in this space, so it's lower on creativity.

## 10. Migrant worker healthcare access (from earlier search)
- **Evidence:** Only 12.5% were aware of the Primary Care Plan. Barriers include language, cost and fear of losing their job.
- **AI angle:** A multilingual voice helper explaining healthcare benefits and where to go.

---

## Stand-outs from this round
- **#1 Medication:** strong local data (60% non-adherence), a clear AI job, easy to test with 20+ pill packets
- **#2 Dengue home check:** computer vision, very Singapore-specific, creative, testable with 20+ photos
- **#3 Job task coach:** computer vision plus a strong social story, fills the gap after job coaching ends

---

# Round 3: "Wow" ideas (any group, AI is the core)

Note: the YAI AI for Good quest still asks for "a clearly defined group and a need you can measure", so each idea below names a group.

## W1. Deepfake call guard ⭐
- **What:** On a speakerphone call, the app listens and warns "this voice may be AI-cloned" and/or "this sounds like a government-impersonation script".
- **Group:** Seniors and families (ties to the scam data in `ideas.md`)
- **Why wow:** Very timely. Singapore's government deepfake detector (INDEPTH) is for agencies only and "not intended for public use" (MDDI, May 2026). ScamShield has no plans for real-time media scoring. One deepfake scam victim lost S$4.9M.
- **AI core:** Two models: (1) a synthetic-voice detector (open anti-spoofing models trained on ASVspoof-style data); (2) an LLM that checks the call transcript for scam patterns.
- **Test:** Clone your own team's voices (with consent) to make 20+ fake clips vs 20+ real clips; plus 20 scam vs normal call scripts.
- **Risk:** Detectors miss new voice-cloning methods, so the app must say "can't be sure" and fall back to "hang up and call back on an official number".

### W1 update: how detection works and how to get the audio
- **Layer 1 (acoustic AI):** a synthetic-voice detector (fine-tune AASIST / RawNet2 / a wav2vec2-based detector; data from ASVspoof and In-the-Wild)
- **Layer 2 (language AI):** Whisper speech-to-text, then an LLM checks for scam patterns (impersonation, urgency, secrecy, money transfer, OTP). This catches scams by real humans too.
- **Layer 3 (rules, not AI):** traffic-light result plus a family safe-word prompt
- **Android limit:** apps can't capture live call audio (Android 10+).
- **Best route: an after-call safety net.** Samsung, Xiaomi and OPPO/Realme/OnePlus can auto-record calls to shared storage. The app (with `READ_MEDIA_AUDIO`) watches for new recordings, analyzes each one after the call ends, and notifies the user and optionally a family member. Pixel recordings are private, so the fallback there is sharing a voice note or recording to the app.
- **Why after-call is fine:** big scams unfold over hours or days and multiple calls; the line recording is cleaner than speakerphone; zero effort for seniors; the family alert breaks the scammer's "don't tell anyone".
- **To handle:** speaker diarization (check only the caller's voice); privacy (on-device or delete after analysis, store only the result); check Singapore call-recording legality; verify the recording folder on the team's actual phones.
- **First step:** check the detector on your own cloned voices played through a real phone within the first 2–3 days.

## W2. Vital signs from a selfie video ⭐
- **What:** 30 seconds looking at the front camera gives heart rate, breathing rate and heart rate variability, with no wearable needed.
- **Group:** Students during exam stress, or seniors without smartwatches (daily check-in sent to family)
- **Why wow:** The live demo is magic: the camera reading matches a pulse oximeter on stage.
- **AI core:** Remote photoplethysmography (rPPG): the model reads tiny colour changes in skin from the blood pulse. Open toolboxes exist (FacePhys, rPPG-Toolbox); Google published smartphone research (PHRM, 2025).
- **Test:** 20+ readings vs a finger pulse oximeter across skin tones and lighting (fairness!)
- **Risk:** Not a medical device; accuracy drops with motion, dark lighting and darker skin tones, which you must measure and disclose.

## W3. Voice banking: keep your own voice
- **What:** People who are about to lose their voice (throat cancer, ALS, stroke risk) record a few minutes of speech. Later they type, and the app speaks in their own voice.
- **Group:** Patients facing voice loss
- **Why wow:** Very emotional demo; strong responsible-AI story (the same tech is used for deepfake scams, so you build in consent and watermarking).
- **AI core:** Open voice-cloning TTS models (e.g. XTTS / F5-TTS class), plus next-phrase prediction to speed up typing.
- **Test:** 8+ listeners rate "does it sound like them?" and "is it understandable?"; measure typing speed.

## W4. Hawker dish to diabetes coach
- **What:** Photograph your chicken rice or laksa, and the app estimates carbs and sugar and suggests a swap ("ask for less rice").
- **Group:** People with diabetes or pre-diabetes in Singapore
- **Why wow:** Local food (generic food apps don't know local dishes well); a judge can photograph their own lunch.
- **AI core:** An image classifier fine-tuned on local dishes (check for a public Singapore food dataset), or a vision-language model, plus a nutrition lookup.
- **Test:** 20+ dishes vs official HPB nutrition values.
- **To check:** the Singapore diabetes prevalence figure (look up the latest MOH or National Population Health Survey).

## W5. Anemia check from a fingernail photo
- **What:** Photograph your fingernails and the app estimates your haemoglobin level.
- **Group:** Pregnant women, teens, low-income groups without easy blood tests
- **Why wow:** "A photo replaces a blood test" is a strong claim. Published results: 97% sensitivity (Nature Communications, 2018); 89% sensitivity / 93% specificity (PNAS, 2025).
- **AI core:** A colour and image regression model.
- **Risk:** HARD. You need labeled data (photos plus real blood test results), medical claims are sensitive, and skin-tone fairness matters. Only if you can find a public dataset.

---

# Round 4: Student-focused wow ideas

## Evidence on student problems (Singapore + global)
- **Anxiety:** 32% of NUS students are at risk of anxiety (NUS Wellbeing Pulse 2024). 33% spend 4+ hours a day on social media, linked to 2.4x higher odds of anxiety or low mood (NUS 2025).
- **Help-seeking:** 9 in 10 undergrads say work and study is their top stressor; 28% don't seek help for fear of judgment (UCare survey, 2024).
- **Sleep:** P5/Sec 3 students average about 7 hours on school days, below recommended (MOE, 2025); older study: 85% of secondary students get under 8 hours.
- **Learning differences:** Dyslexia is about 4–10% in Singapore; support at tertiary level is "comparatively sparse" (DAS). Universities are seeing more students with ADHD, autism and dyslexia (ST, Aug 2025).
- **AI over-reliance:** In a Turkey randomized experiment, students who used AI for maths learned less. A randomized trial found unrestricted ChatGPT use weakened retention. BUT AI tutors that withhold answers improved results (Hechinger Report).
- **Jobs:** Fresh grads in full-time jobs fell from 79.4% to 74.4% (Graduate Employment Survey 2025).
- **Lab safety:** 45% of academic lab participants reported an injury (cited by the CSU Safe project). Repeated safety non-compliance is a major problem (Laboratories journal, 2025).

## S1. "Over-the-shoulder" tutor that never gives the answer ⭐
- **What:** A phone on a stand watches the student solve maths or physics on paper. When they make a mistake, it points to the exact line ("check the sign in line 3") and gives a hint, never the answer.
- **Group:** Secondary/JC students who can't afford tuition
- **Why wow:** Live demo where a judge writes a wrong step and the AI catches it. It also directly answers the "AI makes students lazy" research: this AI is designed to make students think.
- **AI core:** A vision-language model reads handwriting and checks each step; rules enforce "hint, never answer".
- **Test:** 20+ handwritten solutions with planted errors; measure whether it finds the right line. A small before/after quiz with 8 students.
- **To check:** Singapore tuition spending figures.

## S2. Lab safety vision guard ⭐
- **What:** A camera in a school or uni lab spots missing goggles, gloves or lab coats, open flames left unattended, or food and drink at the bench, and gives a spoken warning.
- **Group:** Students in school or university labs, and lab TAs
- **Why wow:** A judge takes their goggles off and gets warned instantly. It uses YOLO (your original skill set).
- **AI core:** YOLO fine-tuned on protective-equipment data (public datasets exist on Roboflow); rules decide when to warn.
- **Test:** 20+ staged lab scenarios; measure missed violations and false alarms.
- **Privacy:** no faces stored; on-device processing only.

## S3. Focus buddy for students with ADHD
- **What:** An AI "study buddy" that notices when you pick up your phone, stare away or doze off, and gently nudges you back with voice ("2 more minutes to finish this question?"). It tracks focus sessions.
- **Group:** University students with ADHD or focus difficulties (SMU already runs ADHD groups on procrastination)
- **Why wow:** "Body doubling" (studying alongside someone) is a known ADHD strategy, and here the AI is the body double.
- **AI core:** Pose/gaze estimation plus phone detection (YOLO), and an LLM voice coach.
- **Test:** 8 students, focus time with vs without.
- **Privacy:** the camera is pointed at the student, so everything stays on-device and nothing is recorded.

## S4. Finger-point reader for dyslexic students
- **What:** Point your finger at a word or line in a printed textbook, and the app reads it aloud, highlights it, and explains hard words simply.
- **Group:** Students with dyslexia (4–10%; weak tertiary support)
- **AI core:** Hand tracking (MediaPipe), OCR and an LLM for simple explanations.
- **Test:** 20+ textbook pages; reading accuracy and fingertip-to-word accuracy.

## S5. Lower wow (exists already)
- AI mock interviewer with body-language feedback: Google Interview Warmup and Yoodli already exist
- Live lecture captions and translation: built into many tools already

## Lower priority (exists already or too hard in 3 weeks)
- Eye-gaze typing for paralysed users: Google's Look to Speak already exists
- Sound alerts for deaf users (doorbell, fire alarm): Android's Sound Notifications exists
- Lip-reading for voiceless patients: models are heavy and English-only, too hard
- Voice biomarkers for depression or Parkinson's: still research-grade; the APA says it's not ready for practice

## Round 3 sources
- MDDI on INDEPTH: https://www.mddi.gov.sg/newsroom/mddi-s-response-to-pq-on-accuracy-benchmarks-and-liability-frameworks-for-intelligence-deepfake-detector-before-public-rollout-and-integrating-real-time-media-verification-into-scamshield/
- MHA on real-time deepfakes: https://www.mha.gov.sg/media-room/newsroom/capabilities-to-detect-and-prevent-communications-of-real-time-deepfake-impersonations/
- SPF 3A method / S$4.9M case: https://www.sutd.edu.sg/news-listing/police-release-deepfake-video-footage-and-teach-public-the-3a-method-to-spot-scams
- Google smartphone heart rate (PHRM): https://research.google/blog/towards-passive-heart-health-monitoring-via-smartphone-camera/
- FacePhys: https://pi.cs.tsinghua.edu.cn/lab/people/YuntaoWang/projects/facephys/
- Fingernail anemia (Nature Comms 2018): https://link.springer.com/article/10.1038/s41467-018-07262-2
- Fingernail anemia (Emory 2025): https://news.emory.edu/stories/2025/05/photo-fingernail-can-now-be-used-detect-and-monitor-anemia-emory-research-finds
- Voice biomarkers (APA): https://www.psychiatry.org/news-room/apa-blogs/vocal-biomarkers-for-mental-health
- Round 4 student sources: NUS Wellbeing Pulse 2024 https://osa.nus.edu.sg/wp-content/uploads/2025/03/nus-osa-student-wellbeing-pulse-2024-digital-single-page-updated-1-4.pdf ; NUS social media survey 2025 https://nusync.nus.edu.sg/OSA/blog/2025-nus-student-life-and-wellness-survey-results--social-media-usage/7614/ ; UCare survey https://mili.eu/?p=672 ; MOE sleep 2025 https://www.moe.gov.sg/news/parliamentary-replies/20260910-proportion-of-primary-5-and-secondary-3-students-experiencing-sleep-deficiency-on-school-days-and-variations-across-different-student-groups ; Universities and special needs https://www.sutd.edu.sg/news-listing/support-groups-learning-coaches-sg-universities-doing-more-for-special-needs-students/ ; Dyslexia https://sg.news.yahoo.com/comment-embracing-the-challenges-of-dyslexia-123119054.html ; AI and maths learning https://hechingerreport.org/proof-points-ai-eroding-math-skills/ ; Graduate employment survey https://www3.ntu.edu.sg/CorpComms2/Documents/2026/03_Mar/STonline_260305_ges.pdf ; Lab safety https://www.mdpi.com/2813-8856/2/2/9 , https://dxhub.calpoly.edu/?p=7540
- Recent winners for inspiration: Imagine Cup 2026 winner CopyFlag (detects copied / AI-modified content): https://techcommunity.microsoft.com/blog/studentdeveloperblog/announcing-the-2026-imagine-cup-world-champion/4524686 ; HackMIT 2026 winner Peel (pill quality tester): https://www.rit.edu/news/rit-student-wins-hackmit-low-cost-medicine-testing-device

---

## Sources
- Medication: https://www.duke-nus.edu.sg/care/publications/research-publications/detail/index/polypharmacy-among-community-dwelling-elderly-in-singapore-prevalence-risk-factors-and-association-with-medication-non-adherence , https://www.healthxchange.sg/news/taking-your-meds-right
- Dengue: https://www.thestar.com.my/aseanplus/aseanplus-news/2026/05/16/singapore-dengue-cases-drop-66-in-first-5-months-of-2026-most-breeding-sites-in-2025-found-in-homes , https://www.nea.gov.sg/docs/default-source/default-document-library/q2-2026-dengue-surveillance-data-(337kb).pdf
- Disability employment: https://asianews.network/?p=308771 , https://www.enablingguide.sg/im-looking-for-disability-support/training-employment/ihl-to-work
- Stroke: https://www.healthhub.sg/health-conditions/stroke-speech-therapy , https://pubmed.ncbi.nlm.nih.gov/34180370/
- Youth mental health: https://www.moh.gov.sg/newsroom/whole-of-society-efforts-to-support-mental-health-and-well-being-of-youths-in-singapore/ , https://fass.nus.edu.sg/srn/2026/10/10/young-adults-mental-health-and-help-seeking-what-difficulties-do-they-face-a-singapore-based-study/
- Deaf: https://sadeaf.org.sg/faq-on-sign-language-interpreters/ , https://sma.org.sg/news/2024/October/Interacting-with-Deaf-and-Hard-of-Hearing-Patients
- Heat stress: https://mom.gov.sg/newsroom/press-releases/2026/0828-enhancements-to-heat-stress-framework , https://www.mom.gov.sg/newsroom/press-replies/2026/0408-steps-taken-to-mitigate-exposure-risks-for-outdoor-workers
- Autism: https://sma.org.sg/news/2024/October/Finding-the-Village-for-Autism-Care-in-Singapore
- Food: https://lkyspp.nus.edu.sg/docs/default-source/ips/hunger-report-part-iii_landscape-study-of-local-food-support.pdf , https://www.msf.gov.sg/media-room/article/number-of-singaporeans-and-prs-who-are-suffering-from-food-insecurity
- Migrant workers: https://dukespace.lib.duke.edu/items/27dae04b-0702-4fab-8a79-50f582dfc439

Note: figures come from search summaries; open the original source before quoting a number in the submission.
