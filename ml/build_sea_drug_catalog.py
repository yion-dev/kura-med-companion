#!/usr/bin/env python3
"""Compile official Southeast Asian drug registries into one compact 100% offline TSV asset
for Kura Android (`DrugCatalog.kt`).

Supported official sources (all merged with strict outpatient & clinical-quality filtering):
  1. Curated Thai / Singapore / Malaysia OTC & pharmacy brands (highest priority)
  2. Thailand MoPH Household OTC Drugs (`thai_otc_drugs.json`)
  3. Thailand National List of Essential Medicines 2567 (`thai_nlem_2567.csv`)
  4. Singapore HSA Listing of Registered Therapeutic Products (`sg_hsa_products.csv`, data.gov.sg)
  5. Malaysia NPRA Approved Pharmaceutical Products (`my_npra_products.csv`, data.gov.my)
  6. Optional Thai TMT Release File (`--tmt-zip TMTRF*.zip`)

Output format (UTF-8 TSV, header row):
    alias\tgenerics\tbrand\tpurpose\tsource\tallergies

Usage:
    .venv/bin/python build_sea_drug_catalog.py \
        --nlem-csv data/raw/thai_nlem_2567.csv \
        --thai-otc-json data/raw/thai_otc_drugs.json \
        --hsa-csv data/raw/sg_hsa_products.csv \
        --npra-csv data/raw/my_npra_products.csv \
        --output data/sea_drug_catalog.tsv
"""

from __future__ import annotations

import argparse
import csv
import html
import io
import json
import re
import zipfile
from pathlib import Path

# Curated high-frequency Thai / Singapore / Malaysia OTC & pharmacy trade names (including combo drugs
# that commonly cause accidental duplicate Paracetamol/NSAID dosing).
CURATED_SEA_BRANDS: list[tuple[str, str, str, str]] = [
    # Pain, Fever & Cold Combinations (high duplicate-Paracetamol risk!)
    ("Sara", "Paracetamol", "Pain & fever relief", "TH-SEA-OTC"),
    ("Paracap", "Paracetamol", "Pain & fever relief", "TH-SEA-OTC"),
    ("Cemol", "Paracetamol", "Pain & fever relief", "TH-SEA-OTC"),
    ("Bakamol", "Paracetamol", "Pain & fever relief", "TH-SEA-OTC"),
    ("Tempra", "Paracetamol", "Pain & fever relief", "TH-SEA-OTC"),
    ("Tiffy", "Paracetamol + Chlorpheniramine + Phenylephrine", "Cold, fever & runny nose relief", "TH-SEA-OTC"),
    ("Tiffy Dey", "Paracetamol + Chlorpheniramine + Phenylephrine", "Cold, fever & runny nose relief", "TH-SEA-OTC"),
    ("Decolgen", "Paracetamol + Chlorpheniramine + Phenylephrine", "Cold, fever & nasal congestion relief", "TH-SEA-OTC"),
    ("Decolgen Prin", "Paracetamol + Chlorpheniramine + Phenylephrine", "Cold, fever & nasal congestion relief", "TH-SEA-OTC"),
    ("Norgesic", "Paracetamol + Orphenadrine", "Muscle spasm & pain relief", "TH-SEA-OTC"),
    ("Muscol", "Paracetamol + Orphenadrine", "Muscle spasm & pain relief", "TH-SEA-OTC"),
    ("Ultracet", "Paracetamol + Tramadol", "Moderate pain relief", "TH-SEA-OTC"),
    ("Panadol Cold & Flu", "Paracetamol + Phenylephrine + Caffeine", "Cold & flu relief", "TH-SEA-OTC"),
    # NSAIDs & Anti-inflammatory (high NSAID allergy risk!)
    ("Gofen", "Ibuprofen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Gofen 400", "Ibuprofen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Heidi", "Ibuprofen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Nurofen", "Ibuprofen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Brufen", "Ibuprofen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Ibufen", "Ibuprofen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Cataflam", "Diclofenac", "Pain & joint inflammation relief", "TH-SEA-OTC"),
    ("Voltaren", "Diclofenac", "Pain & joint inflammation relief", "TH-SEA-OTC"),
    ("Difelene", "Diclofenac", "Pain & joint inflammation relief", "TH-SEA-OTC"),
    ("Ponstan", "Mefenamic Acid", "Pain & cramp relief", "TH-SEA-OTC"),
    ("Arcoxia", "Etoricoxib", "Joint pain & gout relief", "TH-SEA-OTC"),
    ("Celebrex", "Celecoxib", "Joint pain & arthritis relief", "TH-SEA-OTC"),
    ("Mobic", "Meloxicam", "Joint pain & arthritis relief", "TH-SEA-OTC"),
    ("Synflex", "Naproxen", "Pain & inflammation relief", "TH-SEA-OTC"),
    ("Aspent", "Aspirin", "Blood thinner & heart protection", "TH-SEA-OTC"),
    ("Aspent-M", "Aspirin", "Blood thinner & heart protection", "TH-SEA-OTC"),
    ("Cardiprin", "Aspirin", "Blood thinner & heart protection", "TH-SEA-OTC"),
    # Gastric, Acid Reflux, Gas & Diarrhoea
    ("Miracid", "Omeprazole", "Stomach acid & reflux relief", "TH-SEA-OTC"),
    ("Osid", "Omeprazole", "Stomach acid & reflux relief", "TH-SEA-OTC"),
    ("Losec", "Omeprazole", "Stomach acid & reflux relief", "TH-SEA-OTC"),
    ("Nexium", "Esomeprazole", "Stomach acid & reflux relief", "TH-SEA-OTC"),
    ("Controloc", "Pantoprazole", "Stomach acid & reflux relief", "TH-SEA-OTC"),
    ("Pariet", "Rabeprazole", "Stomach acid & reflux relief", "TH-SEA-OTC"),
    ("Air-X", "Simethicone", "Gas & bloating relief", "TH-SEA-OTC"),
    ("Gas-X", "Simethicone", "Gas & bloating relief", "TH-SEA-OTC"),
    ("Antacil", "Aluminium hydroxide + Magnesium hydroxide + Simethicone", "Antacid & gas relief", "TH-SEA-OTC"),
    ("Alum Milk", "Aluminium hydroxide + Magnesium hydroxide", "Stomach acid relief", "TH-SEA-OTC"),
    ("Gaviscon", "Sodium alginate + Sodium bicarbonate + Calcium carbonate", "Heartburn & acid reflux relief", "TH-SEA-OTC"),
    ("Motilium", "Domperidone", "Nausea & bloating relief", "TH-SEA-OTC"),
    ("Motilium-M", "Domperidone", "Nausea & bloating relief", "TH-SEA-OTC"),
    ("Buscopan", "Hyoscine butylbromide", "Stomach cramp relief", "TH-SEA-OTC"),
    ("Norit", "Activated Charcoal", "Diarrhoea & stomach upset relief", "TH-SEA-OTC"),
    ("Ultracarbon", "Activated Charcoal", "Diarrhoea & stomach upset relief", "TH-SEA-OTC"),
    ("Ca-R-Bon", "Activated Charcoal", "Diarrhoea & gas absorption", "TH-SEA-OTC"),
    ("Activated Charcoal", "Activated Charcoal", "Diarrhoea & stomach upset relief", "TH-SEA-OTC"),
    ("Imodium", "Loperamide", "Diarrhoea relief", "TH-SEA-OTC"),
    ("Smecta", "Diosmectite", "Diarrhoea relief", "TH-SEA-OTC"),
    # Allergy, Cough & Respiratory
    ("Zyrtec", "Cetirizine", "Allergy & antihistamine relief", "TH-SEA-OTC"),
    ("Clarityne", "Loratadine", "Allergy & antihistamine relief", "TH-SEA-OTC"),
    ("Telfast", "Fexofenadine", "Allergy & antihistamine relief", "TH-SEA-OTC"),
    ("Aerius", "Desloratadine", "Allergy & antihistamine relief", "TH-SEA-OTC"),
    ("Xyzal", "Levocetirizine", "Allergy & antihistamine relief", "TH-SEA-OTC"),
    ("Atarax", "Hydroxyzine", "Allergy & itch relief (may cause drowsiness)", "TH-SEA-OTC"),
    ("Actifed", "Triprolidine + Pseudoephedrine", "Runny nose & nasal congestion relief", "TH-SEA-OTC"),
    ("Bisolvon", "Bromhexine", "Chest phlegm & mucus relief", "TH-SEA-OTC"),
    ("Mucosolvan", "Ambroxol", "Chest phlegm & mucus relief", "TH-SEA-OTC"),
    ("Flemex", "Carbocisteine", "Phlegm & mucus relief", "TH-SEA-OTC"),
    ("Solmax", "Carbocisteine", "Phlegm & mucus relief", "TH-SEA-OTC"),
    ("Fluimucil", "Acetylcysteine", "Phlegm & mucus relief", "TH-SEA-OTC"),
    ("NAC Long", "Acetylcysteine", "Phlegm & mucus relief", "TH-SEA-OTC"),
    ("Ventolin", "Salbutamol", "Asthma & breathing relief", "TH-SEA-OTC"),
    ("Symbicort", "Budesonide + Formoterol", "Asthma & COPD controller", "TH-SEA-OTC"),
    ("Seretide", "Fluticasone + Salmeterol", "Asthma & COPD controller", "TH-SEA-OTC"),
    # Chronic Care (BP, Diabetes, Cholesterol, Heart, Thyroid, Gout)
    ("Norvasc", "Amlodipine", "Blood pressure control", "TH-SEA-OTC"),
    ("Cozaar", "Losartan", "Blood pressure control", "TH-SEA-OTC"),
    ("Fortzaar", "Losartan + Hydrochlorothiazide", "Blood pressure control", "TH-SEA-OTC"),
    ("Diovan", "Valsartan", "Blood pressure control", "TH-SEA-OTC"),
    ("Co-Diovan", "Valsartan + Hydrochlorothiazide", "Blood pressure control", "TH-SEA-OTC"),
    ("Exforge", "Amlodipine + Valsartan", "Blood pressure control", "TH-SEA-OTC"),
    ("Micardis", "Telmisartan", "Blood pressure control", "TH-SEA-OTC"),
    ("Coversyl", "Perindopril", "Blood pressure & heart protection", "TH-SEA-OTC"),
    ("Concor", "Bisoprolol", "Heart rate & blood pressure control", "TH-SEA-OTC"),
    ("Tenormin", "Atenolol", "Blood pressure & heart rate control", "TH-SEA-OTC"),
    ("Glucophage", "Metformin HCl", "Blood sugar control", "TH-SEA-OTC"),
    ("Janumet", "Sitagliptin + Metformin HCl", "Blood sugar control", "TH-SEA-OTC"),
    ("Trajenta Duo", "Linagliptin + Metformin HCl", "Blood sugar control", "TH-SEA-OTC"),
    ("Forxiga", "Dapagliflozin", "Blood sugar & heart/kidney protection", "TH-SEA-OTC"),
    ("Jardiance", "Empagliflozin", "Blood sugar & heart/kidney protection", "TH-SEA-OTC"),
    ("Diamicron", "Gliclazide", "Blood sugar control", "TH-SEA-OTC"),
    ("Lipitor", "Atorvastatin", "Cholesterol control", "TH-SEA-OTC"),
    ("Crestor", "Rosuvastatin", "Cholesterol control", "TH-SEA-OTC"),
    ("Zocor", "Simvastatin", "Cholesterol control", "TH-SEA-OTC"),
    ("Ezetrol", "Ezetimibe", "Cholesterol control", "TH-SEA-OTC"),
    ("Vytorin", "Ezetimibe + Simvastatin", "Cholesterol control", "TH-SEA-OTC"),
    ("Plavix", "Clopidogrel", "Blood thinner & stroke prevention", "TH-SEA-OTC"),
    ("Euthyrox", "Levothyroxine", "Thyroid hormone replacement", "TH-SEA-OTC"),
    ("Zyloric", "Allopurinol", "Gout & uric acid control", "TH-SEA-OTC"),
    # Antibiotics, Muscle Relaxants & Vitamins
    ("Augmentin", "Amoxicillin + Clavulanic Acid", "Antibiotic (complete full course)", "TH-SEA-OTC"),
    ("Amoxil", "Amoxicillin", "Antibiotic (complete full course)", "TH-SEA-OTC"),
    ("Zithromax", "Azithromycin", "Antibiotic (complete full course)", "TH-SEA-OTC"),
    ("Myonal", "Eperisone", "Muscle tension & spasm relief", "TH-SEA-OTC"),
    ("Neurobion", "Vitamin B1 + Vitamin B6 + Vitamin B12", "Nerve health vitamin supplement", "TH-SEA-OTC"),
    ("Sangobion", "Ferrous gluconate + Folic acid + Vitamin B12", "Iron & blood health supplement", "TH-SEA-OTC"),
    ("Caltrate", "Calcium carbonate + Vitamin D3", "Bone health supplement", "TH-SEA-OTC"),
]

# Concise clinical purpose descriptions derived from official WHO ATC codes (used by Singapore HSA & Malaysia NPRA).
ATC_PREFIX_PURPOSE: dict[str, str] = {
    "A02": "Stomach acid & antacid relief",
    "A03": "Stomach cramp & gut motility relief",
    "A04": "Nausea & vomiting relief",
    "A06": "Constipation relief (laxative)",
    "A07": "Diarrhoea & intestinal relief",
    "A10": "Blood sugar / diabetes control",
    "A11": "Vitamin supplement",
    "A12": "Mineral supplement",
    "B01": "Blood thinner / clot prevention",
    "B03": "Anaemia & iron supplement",
    "C01": "Heart condition treatment",
    "C02": "Blood pressure control",
    "C03": "Fluid retention & blood pressure (diuretic)",
    "C07": "Heart rate & blood pressure (beta-blocker)",
    "C08": "Blood pressure & chest pain control",
    "C09": "Blood pressure & heart protection",
    "C10": "Cholesterol & lipid control",
    "D01": "Antifungal skin treatment",
    "D06": "Skin infection treatment",
    "D07": "Skin inflammation / eczema relief",
    "G01": "Gynaecological infection treatment",
    "G03": "Hormone therapy",
    "G04": "Urinary & prostate care",
    "H02": "Anti-inflammatory corticosteroid",
    "H03": "Thyroid hormone control",
    "J01": "Antibiotic (complete full course)",
    "J02": "Antifungal treatment",
    "J05": "Antiviral treatment",
    "M01": "Pain & joint inflammation relief",
    "M02": "Topical muscle & joint pain relief",
    "M03": "Muscle relaxant",
    "M04": "Gout & uric acid control",
    "M05": "Bone health & osteoporosis care",
    "N02": "Pain & fever relief",
    "N03": "Seizure & nerve pain control",
    "N04": "Parkinson's symptom control",
    "N05": "Sleep, anxiety or mental health care",
    "N06": "Mood, nerve or memory care",
    "R01": "Nasal congestion & sinus relief",
    "R03": "Asthma & breathing relief",
    "R05": "Cough & phlegm relief",
    "R06": "Allergy & antihistamine relief",
    "S01": "Eye drop / eye care treatment",
    "S02": "Ear drop / ear care treatment",
}

# WHO ATC prefix -> clinical allergy cross-reactivity classes (applied automatically to SG HSA & MY NPRA).
ATC_ALLERGY_CLASSES: list[tuple[str, list[str]]] = [
    ("J01C", ["Penicillin", "Beta-lactams"]),
    ("J01D", ["Cephalosporins", "Beta-lactams"]),
    ("J01E", ["Sulfa drugs", "Sulfonamides"]),
    ("J01M", ["Fluoroquinolones"]),
    ("J01F", ["Macrolides"]),
    ("J01A", ["Tetracyclines"]),
    ("J01G", ["Aminoglycosides"]),
    ("M01A", ["NSAIDs"]),
    ("N02BA", ["Aspirin", "NSAIDs", "Salicylates"]),
    ("N02BE", ["Paracetamol", "Acetaminophen"]),
    ("N02A", ["Opioids"]),
    ("C09A", ["ACE inhibitors"]),
    ("C09B", ["ACE inhibitors"]),
    ("C09C", ["ARBs"]),
    ("C09D", ["ARBs"]),
    ("C07", ["Beta-blockers"]),
    ("C10AA", ["Statins"]),
    ("H02AB", ["Corticosteroids"]),
    ("N03A", ["Anticonvulsants"]),
    ("N01BB", ["Local anesthetics"]),
    ("M04AA", ["Allopurinol"]),
]

# Ingredient-stem -> allergy classes (covers Thai NLEM 2567 & entries without ATC codes).
INGREDIENT_ALLERGY_RULES: list[tuple[re.Pattern[str], list[str]]] = [
    (re.compile(r"(?i)\b(amoxicillin|ampicillin|penicillin|cloxacillin|dicloxacillin|flucloxacillin|piperacillin|pivampicillin|sultamicillin)\b"), ["Penicillin", "Beta-lactams"]),
    (re.compile(r"(?i)\b(cefalexin|cephalexin|cefuroxime|cefixime|ceftriaxone|cefazolin|ceftazidime|cefpodoxime|cefadroxil|cefaclor|cefdinir|cefepime)\b"), ["Cephalosporins", "Beta-lactams"]),
    (re.compile(r"(?i)\b(sulfamethoxazole|co-?trimoxazole|sulfadiazine|sulfasalazine|sulfanilamide|sulfisoxazole|celecoxib|gliclazide|glipizide|glimepiride|glibenclamide|furosemide|hydrochlorothiazide|indapamide|acetazolamide)\b"), ["Sulfa drugs", "Sulfonamides"]),
    (re.compile(r"(?i)\b(ciprofloxacin|norfloxacin|ofloxacin|levofloxacin|moxifloxacin|nalidixic)\b"), ["Fluoroquinolones"]),
    (re.compile(r"(?i)\b(erythromycin|azithromycin|clarithromycin|roxithromycin)\b"), ["Macrolides"]),
    (re.compile(r"(?i)\b(doxycycline|tetracycline|minocycline|oxytetracycline)\b"), ["Tetracyclines"]),
    (re.compile(r"(?i)\b(gentamicin|amikacin|neomycin|tobramycin|streptomycin)\b"), ["Aminoglycosides"]),
    (re.compile(r"(?i)\b(ibuprofen|diclofenac|naproxen|mefenamic|meloxicam|piroxicam|indomethacin|ketoprofen|etoricoxib|celecoxib|ketorolac|aceclofenac|dexketoprofen|flurbiprofen)\b"), ["NSAIDs"]),
    (re.compile(r"(?i)\b(aspirin|acetylsalicylic)\b"), ["Aspirin", "NSAIDs", "Salicylates"]),
    (re.compile(r"(?i)\b(paracetamol|acetaminophen)\b"), ["Paracetamol", "Acetaminophen"]),
    (re.compile(r"(?i)\b(codeine|morphine|tramadol|oxycodone|fentanyl|pethidine|buprenorphine|methadone)\b"), ["Opioids"]),
    (re.compile(r"(?i)\b(enalapril|perindopril|lisinopril|ramipril|captopril|imidapril|benazepril)\b"), ["ACE inhibitors"]),
    (re.compile(r"(?i)\b(losartan|valsartan|telmisartan|irbesartan|candesartan|olmesartan)\b"), ["ARBs"]),
    (re.compile(r"(?i)\b(atenolol|bisoprolol|propranolol|metoprolol|carvedilol|nebivolol|labetalol|timolol)\b"), ["Beta-blockers"]),
    (re.compile(r"(?i)\b(simvastatin|atorvastatin|rosuvastatin|pravastatin|fluvastatin|pitavastatin|lovastatin)\b"), ["Statins"]),
    (re.compile(r"(?i)\b(prednisolone|prednisone|dexamethasone|hydrocortisone|methylprednisolone|betamethasone|triamcinolone|budesonide|fluticasone)\b"), ["Corticosteroids"]),
    (re.compile(r"(?i)\b(carbamazepine|phenytoin|lamotrigine|valproate|valproic|levetiracetam|oxcarbazepine|phenobarbital)\b"), ["Anticonvulsants"]),
    (re.compile(r"(?i)\b(lidocaine|lignocaine|bupivacaine|prilocaine|benzocaine|procaine)\b"), ["Local anesthetics"]),
    (re.compile(r"(?i)\b(allopurinol)\b"), ["Allopurinol"]),
    (re.compile(r"(?i)\b(metamizole|dipyrone)\b"), ["Metamizole"]),
    (re.compile(r"(?i)\b(chloramphenicol)\b"), ["Chloramphenicol"]),
    (re.compile(r"(?i)\b(metronidazole|tinidazole)\b"), ["Metronidazole"]),
]

# Official WHO / Singapore MOH G6PD Deficiency unsafe drugs (high relevance in SG / TH / MY).
G6PD_UNSAFE_RE = re.compile(
    r"(?i)\b(primaquine|pamaquine|pentaquine|tafenoquine|mepacrine|nitrofurantoin|nitrofurazone|"
    r"furazolidone|sulfamethoxazole|co-?trimoxazole|sulfanilamide|sulfadiazine|sulfapyridine|"
    r"sulfisoxazole|sulfasalazine|dapsone|chloramphenicol|nalidixic|ciprofloxacin|norfloxacin|"
    r"ofloxacin|moxifloxacin|aspirin|acetylsalicylic|metamizole|dipyrone|methylene\s+blue|"
    r"rasburicase|pegloticase)\b"
)


def infer_allergy_classes(generics: str, atc_code: str = "") -> str:
    classes: list[str] = []
    code = (atc_code or "").strip().upper()
    if code:
        for prefix, tags in ATC_ALLERGY_CLASSES:
            if code.startswith(prefix):
                for t in tags:
                    if t not in classes:
                        classes.append(t)
    if generics:
        for pattern, tags in INGREDIENT_ALLERGY_RULES:
            if pattern.search(generics):
                for t in tags:
                    if t not in classes:
                        classes.append(t)
        if G6PD_UNSAFE_RE.search(generics) and "G6PD Deficiency" not in classes:
            classes.append("G6PD Deficiency")
    return "|".join(classes)

OUTPATIENT_FORM_RE = re.compile(
    r"(?i)\b(tab|tablet|tablets|cap|capsule|capsules|caplet|caplets|syr|syrup|susp|suspension|sol|solution|"
    r"oral|mixt|powder|granule|sachet|drop|drops|eye|ear|nasal|otic|ophthalmic|inhal|spray|mdi|dpi|neb|"
    r"cream|oint|ointment|gel|lotion|patch|lozenge|pastille|chewable|ec|sr|xr|mr|cr|dr|er|sublingual|sl|"
    r"effervescent|suppos|topical|buccal|transdermal|vaginal|rectal|emulsion|linctus|elixir)\b"
)
INJECTABLE_ONLY_RE = re.compile(
    r"(?i)\b(sterile|inj|injection|injectable|infusion|intravenous|intramuscular|subcutaneous|iv|im|sc|"
    r"ampoule|vial|prefilled|parenteral|dialysis|irrigation|vaccine|immunoglobulin)\b"
)
THAI_CHAR_RE = re.compile(r"[\u0E00-\u0E7F]+")
STRENGTH_NOISE_RE = re.compile(
    r"(?i)\b\d+(?:[.,]\d+)?(?:\s*[-/]\s*\d+(?:[.,]\d+)?)?\s*(?:mg|mcg|ug|µg|g|kg|ml|l|iu|units?|u|%|w/v|w/w|v/v)(?:/\d*(?:\.\d+)?\s*(?:ml|g|h|hr|actuation|dose))?\b"
)
PRODUCT_FORM_STRIP_RE = re.compile(
    r"(?i)\b(?:film[\s-]?coated|sugar[\s-]?coated|enteric[\s-]?coated|coated|extended[\s-]?release|"
    r"sustained[\s-]?release|modified[\s-]?release|controlled[\s-]?release|prolonged[\s-]?release|"
    r"chewable|dispersible|effervescent|orodispersible|soluble|sublingual|oral|topical|ophthalmic|"
    r"nasal|ear|eye|vaginal|rectal|paediatric|pediatric|adult|children|junior|infant|bp|usp|ph\.?\s*eur|"
    r"tablets?|tabs?|capsules?|caps?|caplets?|syrup|suspension|susp\.?|solution|soln?\.?|drops?|"
    r"cream|ointment|gel|lotion|emulsion|application|linctus|elixir|mixture|powder|granules?|sachets?|"
    r"inhaler|spray|mist|patch(?:es)?|lozenges?|pastilles?|suppositor(?:y|ies)|blister\s*pack|pack|"
    r"f/?c|s/?c|e/?c|s\.?r\.?|x\.?r\.?|m\.?r\.?)\b.*$"
)
STOPWORD_KEYS = {
    "tablet", "tablets", "capsule", "capsules", "caplet", "caplets", "syrup", "solution", "suspension",
    "cream", "ointment", "gel", "drops", "spray", "powder", "oral", "topical", "vitamin", "vitamins",
    "calcium", "iron", "zinc", "water", "saline", "sodium chloride", "extra", "plus", "forte", "cold",
    "pain", "cough", "fever", "relief", "antiseptic", "antacid", "eye drops", "ear drops", "nasal spray",
    "lozenge", "lozenges", "mouthwash", "gargle", "shampoo", "wash", "scrub", "balm", "oil", "plaster",
    "glucose", "dextrose", "alcohol", "glycerin", "glycerine", "paraffin", "menthol", "camphor",
}
GENERIC_CANONICAL_MAP = {
    "acetaminophen": "Paracetamol",
    "acetylsalicylic acid": "Aspirin",
    "carbon activated": "Activated Charcoal",
    "activated carbon": "Activated Charcoal",
    "charcoal activated": "Activated Charcoal",
    "simeticone": "Simethicone",
    "aciclovir": "Acyclovir",
    "amoxycillin": "Amoxicillin",
    "salbutamol sulfate": "Salbutamol",
    "albuterol": "Salbutamol",
    "frusemide": "Furosemide",
    "lignocaine": "Lidocaine",
    "hyoscine n butylbromide": "Hyoscine butylbromide",
    "hyoscine butylbromide": "Hyoscine butylbromide",
    "guaiphenesin": "Guaifenesin",
}


def normalize_key(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", " ", text.lower()).strip()


def atc_to_purpose(atc_code: str) -> str:
    code = (atc_code or "").strip().upper()
    if len(code) >= 3 and code[:3] in ATC_PREFIX_PURPOSE:
        return ATC_PREFIX_PURPOSE[code[:3]]
    return ""


def clean_ingredient_name(raw: str) -> str:
    s = html.unescape(raw).replace("®", " ").replace("™", " ")
    s = THAI_CHAR_RE.sub(" ", s)
    # Remove bracketed NPRA quantities like [500MG] or [22.2;mg;;0]
    s = re.sub(r"\[[^\]]*\]", " ", s)
    s = re.sub(r"\([^)]*\)", " ", s)
    s = STRENGTH_NOISE_RE.sub(" ", s)
    s = s.replace("\n", " ").replace("\r", " ")
    s = re.sub(r"\s+", " ", s).strip(" ,;:-/&+")
    if not s:
        return ""
    low = normalize_key(s)
    if low in GENERIC_CANONICAL_MAP:
        return GENERIC_CANONICAL_MAP[low]
    # Clean ALL-CAPS or all-lower words to readable Title Case while keeping short acronyms (HCl, B12, D3).
    words = []
    for w in s.split():
        wu = w.upper()
        if wu in {"HCL", "B1", "B2", "B6", "B12", "D2", "D3", "K2", "BP", "USP"}:
            words.append("HCl" if wu == "HCL" else wu)
        elif w.isupper() and len(w) > 2:
            words.append(w.capitalize())
        else:
            words.append(w)
    s = " ".join(words)
    if s.islower():
        s = " ".join(w.capitalize() for w in s.split())
    return s


def clean_product_brand(raw: str) -> str:
    s = html.unescape(raw).replace("®", " ").replace("™", " ")
    s = THAI_CHAR_RE.sub(" ", s)
    s = re.sub(r"\([^)]*\)", " ", s)
    s = STRENGTH_NOISE_RE.sub(" ", s)
    s = PRODUCT_FORM_STRIP_RE.sub("", s)
    # Strip trailing bare dosage numbers (e.g. "GOFEN 400" -> keep if brand has number, strip lone trailing "500" on generics)
    s = re.sub(r"\s+\d+(?:\.\d+)?(?:\s*/\s*\d+(?:\.\d+)?)?$", "", s)
    s = re.sub(r"\s+", " ", s).strip(" ,;:-/'\"&+")
    if s.isupper():
        words = []
        for w in s.split():
            if len(w) <= 3 and w.isalpha():
                words.append(w.upper())
            else:
                words.append(w.capitalize())
        s = " ".join(words)
    return s


def is_valid_lookup_key(key: str) -> bool:
    if len(key) < 4 or len(key) > 36:
        return False
    if key in STOPWORD_KEYS:
        return False
    words = key.split()
    if len(words) > 4:
        return False
    # Must have at least 3 letters (avoid numeric/code-only keys).
    if sum(c.isalpha() for c in key) < 3:
        return False
    return True


def clean_purpose(cat2: str, cat1: str) -> str:
    raw = (cat2 or cat1 or "").replace("\n", " ").replace("\r", " ")
    raw = THAI_CHAR_RE.sub(" ", raw)
    raw = re.sub(r"\s+", " ", raw).strip(" ,;:-")
    if len(raw) > 72:
        raw = raw[:69].rsplit(" ", 1)[0] + "..."
    return raw


def is_outpatient_form(form_text: str) -> bool:
    if not form_text.strip():
        return True
    has_outpatient = bool(OUTPATIENT_FORM_RE.search(form_text))
    has_inj = bool(INJECTABLE_ONLY_RE.search(form_text))
    if has_inj and not has_outpatient:
        return False
    return True


def ingest_thai_otc_json(path: Path, records: dict[str, tuple[str, str, str, str, str]]) -> int:
    added = 0
    data = json.loads(path.read_text(encoding="utf-8"))
    drugs = data.get("drugs", []) if isinstance(data, dict) else data
    for item in drugs:
        if not isinstance(item, dict):
            continue
        raw_gen = str(item.get("name_generic") or "").strip()
        gen = clean_ingredient_name(raw_gen)
        if len(normalize_key(gen)) < 3:
            continue
        allergies = infer_allergy_classes(gen)
        gkey = normalize_key(gen)
        if is_valid_lookup_key(gkey) and gkey not in records:
            records[gkey] = (gen, "", "", "TH-OTC-MOPH", allergies)
            added += 1
        for raw_brand in item.get("common_brands") or []:
            brand = clean_product_brand(str(raw_brand))
            bkey = normalize_key(brand)
            if is_valid_lookup_key(bkey) and bkey not in records:
                brand_disp = "" if bkey == gkey else brand
                records[bkey] = (gen, brand_disp, "", "TH-OTC-MOPH", allergies)
                added += 1
    return added


def ingest_nlem_csv(path: Path, records: dict[str, tuple[str, str, str, str, str]]) -> int:
    added = 0
    with path.open("r", encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            form = (row.get("dosage") or "").strip()
            if not is_outpatient_form(form):
                continue
            raw_gen = (row.get("generic name") or "").strip()
            if not raw_gen:
                continue
            parts = [clean_ingredient_name(p) for p in raw_gen.split("+")]
            parts = [p for p in parts if len(normalize_key(p)) >= 3]
            if not parts:
                continue
            generic = " + ".join(parts)
            purpose = clean_purpose(row.get("name2") or "", row.get("name1") or "")
            allergies = infer_allergy_classes(generic)

            gkey = normalize_key(generic)
            if gkey and len(gkey) >= 3 and gkey not in records:
                records[gkey] = (generic, "", purpose, "NLEM-2567", allergies)
                added += 1

            base_no_salt = re.sub(
                r"(?i)\b(hydrochloride|sodium|potassium|calcium|maleate|besylate|besilate|tartrate|"
                r"mesylate|succinate|fumarate|citrate|sulfate|sulphate|acetate|nitrate|phosphate|bromide|chloride)\b",
                " ",
                generic,
            )
            base_no_salt = re.sub(r"\s+", " ", base_no_salt).strip(" +,-/")
            bkey = normalize_key(base_no_salt)
            if is_valid_lookup_key(bkey) and bkey != gkey and bkey not in records:
                records[bkey] = (base_no_salt, "", purpose, "NLEM-2567", allergies)
                added += 1

            raw_syn = (row.get("syn name") or "").strip()
            if raw_syn:
                for syn_part in re.split(r"[,;/]", raw_syn):
                    syn_clean = clean_ingredient_name(syn_part)
                    skey = normalize_key(syn_clean)
                    if is_valid_lookup_key(skey) and skey not in records:
                        records[skey] = (generic, "", purpose, "NLEM-2567", allergies)
                        added += 1
    return added


def ingest_hsa_csv(path: Path, records: dict[str, tuple[str, str, str, str, str]]) -> int:
    """Ingest Singapore HSA 'Listing of Registered Therapeutic Products' (data.gov.sg)."""
    added = 0
    with path.open("r", encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            route = (row.get("RouteofAdministration") or row.get("Route of Administration") or "").strip()
            form = (row.get("Dosageform") or row.get("Dosage Form") or "").strip()
            if INJECTABLE_ONLY_RE.search(f"{route} {form}"):
                continue
            prod = (row.get("Productname") or row.get("Product Name") or "").strip()
            ing = (row.get("Activeingredients") or row.get("Active Ingredients") or "").strip()
            if not prod or not ing:
                continue
            brand = clean_product_brand(prod)
            bkey = normalize_key(brand)
            if not is_valid_lookup_key(bkey):
                continue

            ing_parts = [
                clean_ingredient_name(p)
                for p in re.split(r"&&|;|\+", ing)
            ]
            ing_parts = [p for p in dict.fromkeys(ing_parts) if len(normalize_key(p)) >= 3]
            if not ing_parts or len(ing_parts) > 5:
                continue
            generics = " + ".join(ing_parts)
            atc = row.get("ATCCode") or ""
            purpose = atc_to_purpose(atc)
            allergies = infer_allergy_classes(generics, atc)
            if bkey not in records:
                brand_disp = "" if bkey == normalize_key(generics) else brand
                records[bkey] = (generics, brand_disp, purpose, "HSA-SG", allergies)
                added += 1
    return added


def ingest_npra_csv(path: Path, records: dict[str, tuple[str, str, str, str, str]]) -> int:
    """Ingest official Malaysia NPRA Approved Pharmaceutical Products (data.gov.my)."""
    added = 0
    allowed_desc = {"PRESCRIPTION", "NON PRESCRIPTION", "NEW CHEMICAL ENTITY"}
    with path.open("r", encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            status = (row.get("status") or "").strip().upper()
            desc = (row.get("description") or "").strip().upper()
            if status != "PRODUCT APPROVED" or desc not in allowed_desc:
                continue
            prod = (row.get("product") or "").strip()
            gen_col = (row.get("generic_name") or "").strip()
            if INJECTABLE_ONLY_RE.search(f"{prod} {gen_col}"):
                continue
            ing_raw = (row.get("active_ingredient") or "").strip()
            if not prod or not ing_raw:
                continue

            brand = clean_product_brand(prod)
            bkey = normalize_key(brand)
            if not is_valid_lookup_key(bkey):
                continue
            ing_no_brackets = re.sub(r"\[[^\]]*\]", "", ing_raw)
            ing_parts = [clean_ingredient_name(p) for p in re.split(r",|&&|;|\+", ing_no_brackets)]
            ing_parts = [p for p in dict.fromkeys(ing_parts) if len(normalize_key(p)) >= 3]
            if not ing_parts or len(ing_parts) > 5:
                continue
            generics = " + ".join(ing_parts)
            mdc = (row.get("mdc_code") or "").strip()
            atc = mdc.split("-")[0] if mdc else ""
            purpose = atc_to_purpose(atc)
            allergies = infer_allergy_classes(generics, atc)
            if bkey not in records:
                brand_disp = "" if bkey == normalize_key(generics) else brand
                records[bkey] = (generics, brand_disp, purpose, "NPRA-MY", allergies)
                added += 1
    return added


def ingest_tmt_zip(path: Path, records: dict[str, tuple[str, str, str, str, str]]) -> int:
    """Optional ingestion of official Thai Medicines Terminology Release File (TMTRF*.zip)."""
    added = 0
    with zipfile.ZipFile(path, "r") as zf:
        tp_files = [n for n in zf.namelist() if n.lower().endswith(".txt") or n.lower().endswith(".tsv")]
        concepts: dict[str, tuple[str, str]] = {}
        tp_to_vtm: dict[str, list[str]] = {}
        for name in tp_files:
            low = name.lower()
            if "concept" in low:
                with io.TextIOWrapper(zf.open(name), encoding="utf-8-sig", errors="ignore") as f:
                    for row in csv.DictReader(f, delimiter="\t"):
                        cid = (row.get("TMTID") or row.get("id") or "").strip()
                        fsn = (row.get("FSN") or row.get("term") or "").strip()
                        ctype = (row.get("TYPE") or row.get("type") or "").strip().upper()
                        if cid and fsn:
                            concepts[cid] = (fsn, ctype)
            elif "rel" in low or "map" in low:
                with io.TextIOWrapper(zf.open(name), encoding="utf-8-sig", errors="ignore") as f:
                    for row in csv.DictReader(f, delimiter="\t"):
                        src = (row.get("SOURCEID") or row.get("sourceId") or row.get("TP") or "").strip()
                        dst = (row.get("DESTINATIONID") or row.get("destinationId") or row.get("VTM") or "").strip()
                        if src and dst:
                            tp_to_vtm.setdefault(src, []).append(dst)
        for src_id, dst_ids in tp_to_vtm.items():
            if src_id not in concepts:
                continue
            src_name, src_type = concepts[src_id]
            if src_type and src_type not in {"TP", "TPU"}:
                continue
            vtms = [clean_ingredient_name(concepts[d][0]) for d in dst_ids if d in concepts]
            vtms = [v for v in dict.fromkeys(vtms) if len(normalize_key(v)) >= 3]
            brand = clean_product_brand(src_name)
            bkey = normalize_key(brand)
            if is_valid_lookup_key(bkey) and vtms and bkey not in records:
                joined = " + ".join(vtms)
                records[bkey] = (joined, brand, "", "TMT", infer_allergy_classes(joined))
                added += 1
    return added


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--nlem-csv", type=Path, default=Path("data/raw/thai_nlem_2567.csv"))
    parser.add_argument("--thai-otc-json", type=Path, default=Path("data/raw/thai_otc_drugs.json"))
    parser.add_argument("--hsa-csv", type=Path, default=Path("data/raw/sg_hsa_products.csv"))
    parser.add_argument("--npra-csv", type=Path, default=Path("data/raw/my_npra_products.csv"))
    parser.add_argument("--tmt-zip", type=Path, default=None, help="Optional official Thai TMT TMTRF*.zip release")
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("../android/app/src/main/assets/sea_drug_catalog.tsv"),
    )
    args = parser.parse_args()

    records: dict[str, tuple[str, str, str, str, str]] = {}
    for brand, generics, purpose, source in CURATED_SEA_BRANDS:
        key = normalize_key(brand)
        if key:
            brand_display = "" if normalize_key(brand) == normalize_key(generics) else brand
            records[key] = (generics, brand_display, purpose, source, infer_allergy_classes(generics))
    curated_count = len(records)

    otc_count = ingest_thai_otc_json(args.thai_otc_json, records) if args.thai_otc_json and args.thai_otc_json.is_file() else 0
    nlem_count = ingest_nlem_csv(args.nlem_csv, records) if args.nlem_csv and args.nlem_csv.is_file() else 0
    hsa_count = ingest_hsa_csv(args.hsa_csv, records) if args.hsa_csv and args.hsa_csv.is_file() else 0
    npra_count = ingest_npra_csv(args.npra_csv, records) if args.npra_csv and args.npra_csv.is_file() else 0
    tmt_count = ingest_tmt_zip(args.tmt_zip, records) if args.tmt_zip and args.tmt_zip.is_file() else 0

    allergy_tagged = sum(1 for v in records.values() if v[4])
    g6pd_tagged = sum(1 for v in records.values() if "G6PD Deficiency" in v[4])

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8", newline="\n") as f:
        f.write("alias\tgenerics\tbrand\tpurpose\tsource\tallergies\n")
        for key in sorted(records.keys()):
            generics, brand, purpose, source, allergies = records[key]
            row = [
                key,
                generics.replace("\t", " ").strip(),
                brand.replace("\t", " ").strip(),
                purpose.replace("\t", " ").strip(),
                source.replace("\t", " ").strip(),
                allergies.replace("\t", " ").strip(),
            ]
            f.write("\t".join(row) + "\n")

    size_kb = args.output.stat().st_size / 1024.0
    print(
        f"Wrote {len(records)} offline SEA drug entries ({size_kb:.1f} KB) to {args.output}\n"
        f"  curated_sea={curated_count}, thai_otc={otc_count}, thai_nlem_2567={nlem_count}, "
        f"hsa_sg={hsa_count}, npra_my={npra_count}, tmt={tmt_count}\n"
        f"  allergy_class_tagged={allergy_tagged}, g6pd_flagged={g6pd_tagged}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
