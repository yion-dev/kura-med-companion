package com.medassist.app

/**
 * Curated offline clinical catalogs for Medical ID search & selection.
 * Grounded in WHO ATC drug allergy classes, WHO/MOH G6PD safety guidance,
 * Singapore MOH CDMP chronic conditions, and Southeast Asian dietary/food inclusivity.
 */
object MedicalCatalog {
    val ALLERGIES: List<String> = listOf(
        // High-priority drug classes & antibiotics
        "Penicillin",
        "Beta-lactams",
        "Amoxicillin",
        "Ampicillin",
        "Cephalosporins",
        "Sulfa drugs",
        "Sulfonamides",
        "Fluoroquinolones",
        "Ciprofloxacin",
        "Macrolides",
        "Erythromycin",
        "Azithromycin",
        "Tetracyclines",
        "Doxycycline",
        "Aminoglycosides",
        "Vancomycin",
        "Metronidazole",
        "Chloramphenicol",
        // Painkillers, anti-inflammatories & steroids
        "NSAIDs",
        "Aspirin",
        "Salicylates",
        "Ibuprofen",
        "Diclofenac",
        "Naproxen",
        "Mefenamic Acid",
        "COX-2 inhibitors",
        "Paracetamol",
        "Metamizole",
        "Opioids",
        "Codeine",
        "Morphine",
        "Tramadol",
        "Corticosteroids",
        // Chronic, neurological & hospital medications (incl. SEA high-risk SJS triggers)
        "Allopurinol",
        "Carbamazepine",
        "Phenytoin",
        "Lamotrigine",
        "Anticonvulsants",
        "ACE inhibitors",
        "ARBs",
        "Beta-blockers",
        "Statins",
        "Insulin",
        "Heparin",
        "Contrast dye (Iodine)",
        "Local anesthetics",
        "General anesthetics",
        // SEA hereditary, excipient & dietary/cultural sensitivities
        "G6PD Deficiency",
        "Lactose intolerance",
        "Gelatin (Porcine / Bovine)",
        "Alcohol / Ethanol excipients",
        "Sulfites / Preservatives",
        "Tartrazine / Food dyes",
        "Aspartame / PKU",
        "Soy lecithin",
        "Wheat / Gluten",
        // Southeast Asian & global food allergies
        "Shellfish",
        "Prawns / Shrimp",
        "Crab / Lobster",
        "Squid / Cuttlefish",
        "Clams / Oysters",
        "Fish",
        "Belacan / Shrimp paste",
        "Peanuts",
        "Tree nuts",
        "Almonds / Cashews / Walnuts",
        "Sesame",
        "Milk / Dairy",
        "Eggs",
        "Soy",
        "Buckwheat",
        "Bird's nest",
        "Mango",
        "Durian",
        "Pineapple",
        "Kiwi / Banana / Avocado",
        "MSG",
        // Environmental & contact allergies
        "Latex",
        "Adhesive / Medical tape",
        "Nickel / Metals",
        "Bee / Wasp stings",
        "Fire ant stings",
        "Dust mites",
        "Pollen",
        "Mould",
        "Pet dander",
        "Perfume / Fragrances",
    )

    val CONDITIONS: List<String> = listOf(
        // Cardiovascular & blood pressure
        "Hypertension",
        "Hypotension (Low BP)",
        "High Cholesterol",
        "High Triglycerides",
        "Ischaemic Heart Disease",
        "Coronary Artery Disease",
        "Atrial Fibrillation",
        "Heart Arrhythmia",
        "Heart Failure",
        "Heart Valve Disease",
        "Pacemaker / ICD Implant",
        "Coronary Stent / Bypass",
        "Stroke / TIA history",
        "Deep Vein Thrombosis (DVT)",
        "Peripheral Artery Disease",
        // Metabolic, endocrine & hereditary (SEA-prevalent)
        "Type 2 Diabetes",
        "Type 1 Diabetes",
        "Pre-diabetes",
        "Gestational Diabetes",
        "G6PD Deficiency",
        "Thalassemia",
        "Hypothyroidism",
        "Hyperthyroidism",
        "Thyroid disorder",
        "Obesity / Metabolic Syndrome",
        "PCOS",
        // Respiratory
        "Asthma",
        "COPD",
        "Allergic Rhinitis",
        "Chronic Sinusitis",
        "Bronchiectasis",
        "Sleep Apnea",
        "Pulmonary Fibrosis",
        "Tuberculosis history",
        // Kidney, liver & gastrointestinal
        "Chronic Kidney Disease",
        "Dialysis",
        "Kidney Stones",
        "Chronic Hepatitis B",
        "Chronic Hepatitis C",
        "Fatty Liver Disease",
        "Liver Cirrhosis",
        "Gallstones",
        "GERD / Acid Reflux",
        "Gastric Ulcer",
        "Gastritis",
        "Irritable Bowel Syndrome (IBS)",
        "Inflammatory Bowel Disease",
        "BPH (Enlarged Prostate)",
        "Urinary Incontinence",
        // Musculoskeletal, autoimmune & pain
        "Osteoarthritis",
        "Osteoporosis",
        "Rheumatoid Arthritis",
        "Gout",
        "Lupus (SLE)",
        "Ankylosing Spondylitis",
        "Fibromyalgia",
        "Chronic Back Pain / Slipped Disc",
        "Sciatica",
        "Scoliosis",
        "Carpal Tunnel Syndrome",
        // Neurological & sensory
        "Parkinson's Disease",
        "Dementia / Alzheimer's",
        "Epilepsy / Seizures",
        "Migraine",
        "Peripheral Neuropathy",
        "Vertigo / Meniere's Disease",
        "Multiple Sclerosis",
        "Glaucoma",
        "Cataracts",
        "Macular Degeneration",
        "Diabetic Retinopathy",
        "Low Vision / Blindness",
        "Hearing Loss",
        "Tinnitus",
        // Blood, oncology, skin & special medical states
        "Anemia",
        "Bleeding Disorder / Hemophilia",
        "Cancer (Active treatment)",
        "Cancer (In remission)",
        "Organ Transplant",
        "Immunocompromised",
        "Psoriasis",
        "Eczema",
        "Chronic Hives (Urticaria)",
        "Pregnancy",
        "Breastfeeding",
        // Mental health & sleep
        "Anxiety",
        "Depression",
        "Bipolar Disorder",
        "Insomnia",
        "PTSD",
    )
}

/**
 * Formats a clean, offline-ready plain-text Medical ID summary suitable for pasting into
 * Android's built-in "Safety & emergency -> Medical information" screen or sharing with a
 * doctor or caregiver via WhatsApp / SMS.
 */
object MedicalIdFormatter {
    fun buildEmergencySummary(profile: UserProfile, medicines: List<Medicine>): String {
        val lines = mutableListOf<String>()
        lines.add("MEDICAL ID (Kura)")
        val identity = buildList {
            if (profile.name.isNotBlank()) add(profile.name.trim())
            if (profile.age.isNotBlank()) add("Age ${profile.age.trim()}")
            if (profile.bloodType.isNotBlank()) add("Blood Type ${profile.bloodType.trim()}")
        }.joinToString(" · ")
        if (identity.isNotBlank()) lines.add(identity)

        lines.add(
            "Allergies: " + if (profile.allergies.isNotEmpty()) {
                profile.allergies.joinToString(", ")
            } else {
                "None listed"
            },
        )
        lines.add(
            "Conditions: " + if (profile.conditions.isNotEmpty()) {
                profile.conditions.joinToString(", ")
            } else {
                "None listed"
            },
        )
        if (profile.caregiverName.isNotBlank() || profile.caregiverPhone.isNotBlank()) {
            val contact = listOf(profile.caregiverName.trim(), profile.caregiverPhone.trim())
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            lines.add("Emergency Contact: $contact")
        }
        if (profile.clinicOrDoctor.isNotBlank()) {
            lines.add("Clinic / Doctor: ${profile.clinicOrDoctor.trim()}")
        }
        if (medicines.isNotEmpty()) {
            lines.add("")
            lines.add("Current Medications (${medicines.size}):")
            medicines.forEach { med ->
                val brand = if (med.brandName.isNotBlank()) " (${med.brandName})" else ""
                val details = listOf(med.formattedQuantity(), med.dose, med.schedule)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                lines.add(if (details.isNotBlank()) "- ${med.name}$brand: $details" else "- ${med.name}$brand")
            }
        }
        return lines.joinToString("\n")
    }
}
