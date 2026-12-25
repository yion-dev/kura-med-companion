# MedAssist: Project Summary

*YAI "AI for Good" (University) · Deadline: Sat 9 Jan 2027, 23:59 SGT*

---

## The problem

Seniors in Singapore often take several medicines a day, and many get it wrong.

- **60%** of seniors with a chronic disease don't take their medicines as prescribed, mostly because their routines are complicated.
- **Only 2.6%** of older adults use, or plan to use, a medication reminder app.

There's no shortage of apps. Seniors just don't use them, and none of them checks the moment that matters: **"Am I holding the right pills right now?"**

---

## Our solution

A voice-first Android app that **learns your own pills** and checks them before you take them.

1. **Set up once.** A family member photographs each medicine label. The app reads it and fills in the name, dose and timing, and the family member confirms.
2. **Enrol each pill.** Take 3–5 photos of each pill. The app learns what *your* pills look like.
3. **Get reminded.** At the right time, the phone says, in English, Mandarin, Malay or Tamil: *"Time for your morning medicine."*
4. **Check before swallowing.** The senior holds up a pill, or pours the morning dose onto a white card, and the app says:
   - ✅ *"Correct. Metformin and Amlodipine."*
   - ⚠️ *"Missing your Aspirin."* / *"This is your evening pill."*
   - ❓ *"I'm not sure. Please check the box."*

---

## Why it's different

| Other apps | MedAssist |
|---|---|
| Only remind you | Remind you **and check the pills in your hand** |
| Try to identify any pill in the world (unreliable) | Only compares against **your own 5–10 pills**, a much easier and more reliable problem |
| Text-heavy, English, US drug lists | **Voice-first**, local languages, works for low-vision users |
| Usually send data to the cloud | **Everything runs on the phone**; medical data never leaves it |

---

## How the AI works

| Step | AI used | Runs where |
|---|---|---|
| Read the label | Text recognition (ML Kit) + small language model (Gemma) | On the phone |
| Learn and recognise pills | Pretrained image model that turns each pill photo into a "fingerprint" and compares them | On the phone |
| Find several pills in one photo | Object detection, YOLO-style (stretch goal) | On the phone |
| Speak results | Android text-to-speech | On the phone |

**No training from scratch.** We use pretrained models; fine-tuning only if testing shows we need it.

**Where AI is *not* used:** the schedule, reminders and safety rules are plain code. A person always confirms what the AI read, and the app never says a pill is "safe to take".

---

## How we'll prove it works

- **20+ test cases:** real labels and pills (from consenting family), plus vitamins and sweets as look-alike stand-ins
- **8+ testers:** seniors or stand-ins (e.g. with blurred glasses to simulate low vision)
- **Targets (set before testing):** ≥ 90% labels read correctly · ≥ 90% correct pill matches · "not sure" instead of a wrong answer on look-alikes · ≥ 6 of 8 testers succeed without help

---

## Responsible AI

- **When it's wrong:** "not sure" is the default when confidence is low, and the user confirms every label.
- **Privacy:** everything stays on the phone; patient names are never uploaded.
- **Fairness:** four languages, large text, voice for everything, tested in different lighting.
- **Over-reliance:** supports the pharmacist's instructions and never replaces them.
- **Keeps running:** no servers and no running costs.

---

## Plan

| Dates | Goal |
|---|---|
| 17–20 Dec | Survey and evidence, success measures, **prove pill matching works on a laptop** |
| 21 Dec – 1 Jan | Build: add medicine → reminders → enrol pill → check pill |
| 2–6 Jan | Testing (20+ cases, 8+ users) |
| 5–7 Jan | Responsible-AI write-up, intro, demo video |
| 8 Jan | **Submit (one day early)** |

---

## One-line pitch

> *"Only 2.6% of Singapore seniors use medication apps, and none of them catches the real danger: taking the wrong pills. Our app learns **your** pills and checks your handful before you swallow it, in your language, entirely on your phone."*
