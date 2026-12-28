package com.medassist.app

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.abs

data class DrugInfo(
    val genericName: String,
    val brands: List<String>,
    val purpose: String,
    val allergyClasses: List<String> = emptyList(),
)

data class ResolvedDrug(
    val genericName: String,
    val matchedBrand: String,
    val purpose: String,
    val allergyClasses: List<String>,
)

/**
 * 100% offline medication dictionary tuned for Singapore / Southeast Asia polyclinics,
 * hospitals, and OTC pharmacies.
 *
 * Resolves common brand names (e.g. Paracap, Panadol, Glucophage, Norvasc, Lipitor, Augmentin)
 * to their standard generic active ingredient, provides plain-language purpose summaries, and
 * powers offline duplicate-ingredient & allergy cross-checks.
 */
object DrugCatalog {

    val ENTRIES: List<DrugInfo> = listOf(
        // Pain, Fever & Anti-inflammatory
        DrugInfo(
            genericName = "Paracetamol",
            brands = listOf("Paracap", "Panadol", "Panadol Extra", "Panadol Actifast", "Tylenol", "Biogesic", "Febridol", "Dhamol", "Calpol", "Acetaminophen", "Paramol"),
            purpose = "Pain & fever relief",
            allergyClasses = listOf("Paracetamol", "Acetaminophen"),
        ),
        DrugInfo(
            genericName = "Ibuprofen",
            brands = listOf("Brufen", "Advil", "Nurofen", "Ibufen", "Motrin"),
            purpose = "Pain & inflammation relief",
            allergyClasses = listOf("NSAIDs", "Ibuprofen"),
        ),
        DrugInfo(
            genericName = "Diclofenac",
            brands = listOf("Voltaren", "Cataflam", "Voren", "Diclofen"),
            purpose = "Pain & joint inflammation relief",
            allergyClasses = listOf("NSAIDs", "Diclofenac"),
        ),
        DrugInfo(
            genericName = "Naproxen",
            brands = listOf("Synflex", "Naprosyn", "Aleve", "Anaprox"),
            purpose = "Pain & inflammation relief",
            allergyClasses = listOf("NSAIDs", "Naproxen"),
        ),
        DrugInfo(
            genericName = "Mefenamic Acid",
            brands = listOf("Ponstan", "Mefen"),
            purpose = "Pain relief",
            allergyClasses = listOf("NSAIDs", "Mefenamic Acid"),
        ),
        DrugInfo(
            genericName = "Celecoxib",
            brands = listOf("Celebrex"),
            purpose = "Joint pain & arthritis relief",
            allergyClasses = listOf("NSAIDs", "COX-2 inhibitors", "Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Etoricoxib",
            brands = listOf("Arcoxia"),
            purpose = "Joint pain & gout relief",
            allergyClasses = listOf("NSAIDs", "COX-2 inhibitors"),
        ),
        DrugInfo(
            genericName = "Aspirin",
            brands = listOf("Cardiprin", "Disprin", "Ecotrin", "Cartia", "Bayer Aspirin", "Acetylsalicylic Acid"),
            purpose = "Blood thinner & heart protection",
            allergyClasses = listOf("Aspirin", "NSAIDs", "Salicylates", "G6PD Deficiency"),
        ),
        DrugInfo(
            genericName = "Tramadol",
            brands = listOf("Ultram", "Tramal"),
            purpose = "Moderate pain relief",
            allergyClasses = listOf("Opioids", "Tramadol"),
        ),
        DrugInfo(
            genericName = "Tramadol + Paracetamol",
            brands = listOf("Ultracet", "Zaldiar"),
            purpose = "Moderate pain relief (combo)",
            allergyClasses = listOf("Opioids", "Tramadol", "Paracetamol", "Acetaminophen"),
        ),

        // Diabetes
        DrugInfo(
            genericName = "Metformin HCl",
            brands = listOf("Glucophage", "Diabex", "Glumetza", "Metfor", "Metformin"),
            purpose = "Blood sugar control",
        ),
        DrugInfo(
            genericName = "Glipizide",
            brands = listOf("Minidiab", "Glucotrol"),
            purpose = "Blood sugar control",
            allergyClasses = listOf("Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Gliclazide",
            brands = listOf("Diamicron", "Diamicron MR"),
            purpose = "Blood sugar control",
            allergyClasses = listOf("Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Glimepiride",
            brands = listOf("Amaryl"),
            purpose = "Blood sugar control",
            allergyClasses = listOf("Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Sitagliptin",
            brands = listOf("Januvia"),
            purpose = "Blood sugar control",
        ),
        DrugInfo(
            genericName = "Sitagliptin + Metformin HCl",
            brands = listOf("Janumet", "Janumet XR"),
            purpose = "Blood sugar control (combo)",
        ),
        DrugInfo(
            genericName = "Linagliptin",
            brands = listOf("Trajenta", "Tradjenta"),
            purpose = "Blood sugar control",
        ),
        DrugInfo(
            genericName = "Empagliflozin",
            brands = listOf("Jardiance"),
            purpose = "Blood sugar & heart protection",
        ),
        DrugInfo(
            genericName = "Dapagliflozin",
            brands = listOf("Forxiga", "Farxiga"),
            purpose = "Blood sugar & heart protection",
        ),

        // Blood Pressure & Heart
        DrugInfo(
            genericName = "Amlodipine",
            brands = listOf("Norvasc", "Amlovas", "Amlopin", "Istin", "Amlodipine Besylate"),
            purpose = "Blood pressure control",
        ),
        DrugInfo(
            genericName = "Nifedipine",
            brands = listOf("Adalat", "Adalat LA"),
            purpose = "Blood pressure control",
        ),
        DrugInfo(
            genericName = "Losartan",
            brands = listOf("Cozaar", "Sortiva", "Losacar"),
            purpose = "Blood pressure & kidney protection",
            allergyClasses = listOf("ARBs"),
        ),
        DrugInfo(
            genericName = "Losartan + Hydrochlorothiazide",
            brands = listOf("Hyzaar"),
            purpose = "Blood pressure control (combo)",
            allergyClasses = listOf("ARBs", "Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Valsartan",
            brands = listOf("Diovan"),
            purpose = "Blood pressure & heart protection",
            allergyClasses = listOf("ARBs"),
        ),
        DrugInfo(
            genericName = "Valsartan + Hydrochlorothiazide",
            brands = listOf("Co-Diovan"),
            purpose = "Blood pressure control (combo)",
            allergyClasses = listOf("ARBs", "Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Amlodipine + Valsartan",
            brands = listOf("Exforge"),
            purpose = "Blood pressure control (combo)",
            allergyClasses = listOf("ARBs"),
        ),
        DrugInfo(
            genericName = "Telmisartan",
            brands = listOf("Micardis"),
            purpose = "Blood pressure control",
            allergyClasses = listOf("ARBs"),
        ),
        DrugInfo(
            genericName = "Telmisartan + Hydrochlorothiazide",
            brands = listOf("Micardis Plus"),
            purpose = "Blood pressure control (combo)",
            allergyClasses = listOf("ARBs", "Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Telmisartan + Amlodipine",
            brands = listOf("Twynsta"),
            purpose = "Blood pressure control (combo)",
            allergyClasses = listOf("ARBs"),
        ),
        DrugInfo(
            genericName = "Irbesartan",
            brands = listOf("Avapro", "Aprovel"),
            purpose = "Blood pressure control",
            allergyClasses = listOf("ARBs"),
        ),
        DrugInfo(
            genericName = "Irbesartan + Hydrochlorothiazide",
            brands = listOf("Co-Approvel", "CoAprovel"),
            purpose = "Blood pressure control (combo)",
            allergyClasses = listOf("ARBs", "Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Enalapril",
            brands = listOf("Renitec", "Vasotec"),
            purpose = "Blood pressure & heart protection",
            allergyClasses = listOf("ACE inhibitors"),
        ),
        DrugInfo(
            genericName = "Lisinopril",
            brands = listOf("Zestril", "Prinivil"),
            purpose = "Blood pressure & heart protection",
            allergyClasses = listOf("ACE inhibitors"),
        ),
        DrugInfo(
            genericName = "Perindopril",
            brands = listOf("Coversyl"),
            purpose = "Blood pressure & heart protection",
            allergyClasses = listOf("ACE inhibitors"),
        ),
        DrugInfo(
            genericName = "Perindopril + Indapamide",
            brands = listOf("Preterax", "Coversyl Plus"),
            purpose = "Blood pressure & heart protection (combo)",
            allergyClasses = listOf("ACE inhibitors", "Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Ramipril",
            brands = listOf("Tritace", "Altace"),
            purpose = "Blood pressure & heart protection",
            allergyClasses = listOf("ACE inhibitors"),
        ),
        DrugInfo(
            genericName = "Atenolol",
            brands = listOf("Tenormin"),
            purpose = "Heart rate & blood pressure",
            allergyClasses = listOf("Beta-blockers"),
        ),
        DrugInfo(
            genericName = "Bisoprolol",
            brands = listOf("Concor", "Biso"),
            purpose = "Heart rate & blood pressure",
            allergyClasses = listOf("Beta-blockers"),
        ),
        DrugInfo(
            genericName = "Metoprolol",
            brands = listOf("Betaloc", "Lopressor", "Toprol"),
            purpose = "Heart rate & blood pressure",
            allergyClasses = listOf("Beta-blockers"),
        ),
        DrugInfo(
            genericName = "Carvedilol",
            brands = listOf("Dilatrend", "Coreg"),
            purpose = "Heart & blood pressure support",
            allergyClasses = listOf("Beta-blockers"),
        ),
        DrugInfo(
            genericName = "Furosemide",
            brands = listOf("Lasix", "Frusemide"),
            purpose = "Water tablet (reduces fluid buildup)",
            allergyClasses = listOf("Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Hydrochlorothiazide",
            brands = listOf("Esidrex", "HCTZ"),
            purpose = "Water tablet for blood pressure",
            allergyClasses = listOf("Sulfa drugs", "Sulfonamides"),
        ),
        DrugInfo(
            genericName = "Spironolactone",
            brands = listOf("Aldactone"),
            purpose = "Heart & fluid balance",
        ),
        DrugInfo(
            genericName = "Clopidogrel",
            brands = listOf("Plavix", "Clopivas", "Plagrel"),
            purpose = "Blood thinner (prevents clots)",
        ),
        DrugInfo(
            genericName = "Warfarin",
            brands = listOf("Coumadin", "Marevan"),
            purpose = "Blood thinner (strict dosing)",
        ),
        DrugInfo(
            genericName = "Rivaroxaban",
            brands = listOf("Xarelto"),
            purpose = "Blood thinner",
        ),
        DrugInfo(
            genericName = "Apixaban",
            brands = listOf("Eliquis"),
            purpose = "Blood thinner",
        ),
        DrugInfo(
            genericName = "Digoxin",
            brands = listOf("Lanoxin"),
            purpose = "Heart rhythm support",
        ),
        DrugInfo(
            genericName = "Isosorbide Mononitrate",
            brands = listOf("Imdur", "Elantan", "ISMN"),
            purpose = "Prevents chest pain (angina)",
        ),

        // Cholesterol
        DrugInfo(
            genericName = "Atorvastatin",
            brands = listOf("Lipitor", "Atorva", "Storvas", "Lipicard"),
            purpose = "Cholesterol control",
            allergyClasses = listOf("Statins"),
        ),
        DrugInfo(
            genericName = "Simvastatin",
            brands = listOf("Zocor", "Simva", "Vasilip"),
            purpose = "Cholesterol control",
            allergyClasses = listOf("Statins"),
        ),
        DrugInfo(
            genericName = "Rosuvastatin",
            brands = listOf("Crestor", "Rosuva", "Roseday"),
            purpose = "Cholesterol control",
            allergyClasses = listOf("Statins"),
        ),
        DrugInfo(
            genericName = "Pravastatin",
            brands = listOf("Pravachol"),
            purpose = "Cholesterol control",
            allergyClasses = listOf("Statins"),
        ),
        DrugInfo(
            genericName = "Ezetimibe",
            brands = listOf("Ezetrol", "Zetia"),
            purpose = "Cholesterol control",
        ),
        DrugInfo(
            genericName = "Fenofibrate",
            brands = listOf("Lipanthyl", "Tricor"),
            purpose = "Triglyceride & cholesterol control",
        ),

        // Stomach & Digestion
        DrugInfo(
            genericName = "Omeprazole",
            brands = listOf("Losec", "Omez", "Prilosec"),
            purpose = "Stomach acid & reflux relief",
        ),
        DrugInfo(
            genericName = "Esomeprazole",
            brands = listOf("Nexium"),
            purpose = "Stomach acid & reflux relief",
        ),
        DrugInfo(
            genericName = "Pantoprazole",
            brands = listOf("Controloc", "Protonix", "Pantocid"),
            purpose = "Stomach acid & reflux relief",
        ),
        DrugInfo(
            genericName = "Rabeprazole",
            brands = listOf("Pariet"),
            purpose = "Stomach acid & reflux relief",
        ),
        DrugInfo(
            genericName = "Famotidine",
            brands = listOf("Pepcid"),
            purpose = "Heartburn & acid relief",
        ),
        DrugInfo(
            genericName = "Domperidone",
            brands = listOf("Motilium"),
            purpose = "Nausea & bloating relief",
        ),
        DrugInfo(
            genericName = "Metoclopramide",
            brands = listOf("Maxolon"),
            purpose = "Nausea relief",
        ),
        DrugInfo(
            genericName = "Loperamide",
            brands = listOf("Imodium"),
            purpose = "Diarrhoea relief",
        ),
        DrugInfo(
            genericName = "Senna",
            brands = listOf("Senokot"),
            purpose = "Constipation relief",
        ),

        // Thyroid, Gout, Bone, Vitamins & Neuro
        DrugInfo(
            genericName = "Levothyroxine",
            brands = listOf("Euthyrox", "Synthroid", "Eltroxin", "Oroxine", "Thyroxine"),
            purpose = "Thyroid hormone replacement",
        ),
        DrugInfo(
            genericName = "Allopurinol",
            brands = listOf("Zyloric"),
            purpose = "Prevents gout flares",
            allergyClasses = listOf("Allopurinol"),
        ),
        DrugInfo(
            genericName = "Colchicine",
            brands = listOf("Colcrys"),
            purpose = "Gout flare relief",
        ),
        DrugInfo(
            genericName = "Alendronate",
            brands = listOf("Fosamax"),
            purpose = "Bone strength (osteoporosis)",
        ),
        DrugInfo(
            genericName = "Calcium Carbonate",
            brands = listOf("Caltrate", "Calsan", "Os-Cal"),
            purpose = "Bone & calcium supplement",
        ),
        DrugInfo(
            genericName = "Vitamin D3",
            brands = listOf("Cholecalciferol", "Ostelin", "D-Vit"),
            purpose = "Vitamin D & bone supplement",
        ),
        DrugInfo(
            genericName = "Vitamin B Complex",
            brands = listOf("Neurobion", "Becozyme", "Sangobion"),
            purpose = "Nerve & vitamin B supplement",
        ),
        DrugInfo(
            genericName = "Gabapentin",
            brands = listOf("Neurontin"),
            purpose = "Nerve pain relief",
        ),
        DrugInfo(
            genericName = "Pregabalin",
            brands = listOf("Lyrica"),
            purpose = "Nerve pain relief",
        ),
        DrugInfo(
            genericName = "Donepezil",
            brands = listOf("Aricept"),
            purpose = "Memory support",
        ),

        // Allergy, Asthma & Antibiotics
        DrugInfo(
            genericName = "Cetirizine",
            brands = listOf("Zyrtec", "Zyrtec-R", "Cetzine", "Alerid", "Reactine"),
            purpose = "Allergy & runny nose relief",
        ),
        DrugInfo(
            genericName = "Loratadine",
            brands = listOf("Claritin", "Clarityne"),
            purpose = "Non-drowsy allergy relief",
        ),
        DrugInfo(
            genericName = "Fexofenadine",
            brands = listOf("Telfast", "Allegra"),
            purpose = "Non-drowsy allergy relief",
        ),
        DrugInfo(
            genericName = "Chlorpheniramine",
            brands = listOf("Piriton", "Chlor-Trimeton"),
            purpose = "Allergy relief (may cause drowsiness)",
        ),
        DrugInfo(
            genericName = "Salbutamol",
            brands = listOf("Ventolin", "Albuterol"),
            purpose = "Asthma & breathing reliever",
        ),
        DrugInfo(
            genericName = "Montelukast",
            brands = listOf("Singulair"),
            purpose = "Asthma & allergy control",
        ),
        DrugInfo(
            genericName = "Amoxicillin",
            brands = listOf("Amoxil"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Penicillin", "Amoxicillin", "Beta-lactam", "Beta-lactams"),
        ),
        DrugInfo(
            genericName = "Amoxicillin/Clavulanate",
            brands = listOf("Augmentin", "Curam", "Co-Amoxiclav"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Penicillin", "Amoxicillin", "Beta-lactam", "Beta-lactams"),
        ),
        DrugInfo(
            genericName = "Cephalexin",
            brands = listOf("Keflex", "Cefalexin"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Cephalosporins", "Beta-lactam", "Beta-lactams"),
        ),
        DrugInfo(
            genericName = "Azithromycin",
            brands = listOf("Zithromax"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Macrolides"),
        ),
        DrugInfo(
            genericName = "Clarithromycin",
            brands = listOf("Klacid"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Macrolides"),
        ),
        DrugInfo(
            genericName = "Ciprofloxacin",
            brands = listOf("Cipro", "Ciprobay"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Fluoroquinolones", "G6PD Deficiency"),
        ),
        DrugInfo(
            genericName = "Doxycycline",
            brands = listOf("Vibramycin"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Tetracyclines"),
        ),
        DrugInfo(
            genericName = "Co-Trimoxazole",
            brands = listOf("Bactrim", "Septrin", "Sulfamethoxazole"),
            purpose = "Antibiotic (complete full course)",
            allergyClasses = listOf("Sulfa drugs", "Sulfonamides", "G6PD Deficiency"),
        ),
        DrugInfo(
            genericName = "Prednisolone",
            brands = listOf("Deltacortril", "Prednisone"),
            purpose = "Anti-inflammatory steroid",
            allergyClasses = listOf("Corticosteroids"),
        ),
    )

    private data class ExternalDrugRecord(
        val generics: String,
        val brand: String,
        val purpose: String,
        val source: String,
        val allergyClasses: List<String> = emptyList(),
    )

    private const val TAG = "DrugCatalog"
    private const val ASSET_TSV = "sea_drug_catalog.tsv"

    @Volatile
    private var externalRecords: Map<String, ExternalDrugRecord> = emptyMap()

    @Volatile
    private var assetsLoaded = false

    val externalEntryCount: Int
        get() = externalRecords.size

    /**
     * Loads the compiled 100% offline Thai NLEM 2567 + SEA trade-name catalog from app assets
     * into an O(1) lookup map (~10ms on background thread). Safe to call repeatedly.
     */
    fun warmUp(context: Context): Int {
        if (assetsLoaded) return externalRecords.size
        synchronized(this) {
            if (assetsLoaded) return externalRecords.size
            try {
                context.applicationContext.assets.open(ASSET_TSV).use { stream ->
                    loadFromTsvStream(stream)
                }
                assetsLoaded = true
            } catch (err: Throwable) {
                Log.w(TAG, "Optional $ASSET_TSV not loaded; continuing with built-in catalog", err)
            }
            return externalRecords.size
        }
    }

    /**
     * Parses a 6-column TSV (`alias\tgenerics\tbrand\tpurpose\tsource\tallergies`) into the offline index.
     * Exposed as internal so JVM unit tests can load the exact bundled asset file directly.
     */
    internal fun loadFromTsvStream(stream: InputStream): Int {
        val loaded = HashMap<String, ExternalDrugRecord>(8192)
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).useLines { lines ->
            lines.forEachIndexed { idx, rawLine ->
                if (idx == 0 && rawLine.startsWith("alias\t")) return@forEachIndexed
                if (rawLine.isBlank()) return@forEachIndexed
                val cols = rawLine.split('\t')
                if (cols.size < 2) return@forEachIndexed
                val key = normalize(cols[0])
                val generics = cols[1].trim()
                if (key.length < 3 || generics.isBlank()) return@forEachIndexed
                val brand = cols.getOrNull(2)?.trim().orEmpty()
                val purpose = cols.getOrNull(3)?.trim().orEmpty()
                val source = cols.getOrNull(4)?.trim().orEmpty()
                val allergies = cols.getOrNull(5)
                    ?.split('|')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                loaded[key] = ExternalDrugRecord(generics, brand, purpose, source, allergies)
            }
        }
        externalRecords = loaded
        return loaded.size
    }

    private fun normalize(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun repairOcrNoise(token: String): String {
        // Fix common digit/letter confusions & OCR trailing doubled letter (e.g. "buprofenn" -> "buprofen").
        var s = token.lowercase(Locale.US)
            .replace('0', 'o')
            .replace('1', 'l')
        s = s.replace(Regex("([a-z])\\1$"), "$1")
        return s
    }

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                if (++edits > 1) return false
                when {
                    a.length > b.length -> i++
                    b.length > a.length -> j++
                    else -> {
                        i++
                        j++
                    }
                }
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }

    private fun mergeExternalAllergies(norm: String, curatedAllergies: List<String>): List<String> {
        val extAllergies = externalRecords[norm]?.allergyClasses
        if (extAllergies.isNullOrEmpty()) return curatedAllergies
        val merged = linkedSetOf<String>()
        merged.addAll(curatedAllergies)
        merged.addAll(extAllergies)
        return merged.toList()
    }

    private fun resolveCuratedExact(norm: String): ResolvedDrug? {
        // 1. Exact or leading generic match first.
        for (entry in ENTRIES) {
            val genNorm = normalize(entry.genericName)
            if (norm == genNorm || norm.startsWith("$genNorm ") || genNorm.startsWith("$norm ")) {
                return ResolvedDrug(
                    genericName = entry.genericName,
                    matchedBrand = "",
                    purpose = entry.purpose,
                    allergyClasses = mergeExternalAllergies(norm, entry.allergyClasses),
                )
            }
        }

        // 2. Exact or leading brand match (e.g. "Paracap" -> "Paracetamol", "Panadol Extra" -> "Paracetamol").
        for (entry in ENTRIES) {
            val sortedBrands = entry.brands.sortedByDescending { it.length }
            for (brand in sortedBrands) {
                val bNorm = normalize(brand)
                if (norm == bNorm || norm.startsWith("$bNorm ") || norm.contains(" $bNorm")) {
                    val keepBrand = if (bNorm == normalize(entry.genericName)) "" else brand
                    return ResolvedDrug(
                        genericName = entry.genericName,
                        matchedBrand = keepBrand,
                        purpose = entry.purpose,
                        allergyClasses = mergeExternalAllergies(norm, entry.allergyClasses),
                    )
                }
            }
        }
        return null
    }

    private fun resolveExternalRecord(rec: ExternalDrugRecord): ResolvedDrug {
        val parts = rec.generics.split(Regex("\\s*[+/]\\s*")).filter { it.isNotBlank() }
        val inheritedAllergies = linkedSetOf<String>()
        inheritedAllergies.addAll(rec.allergyClasses)
        var inheritedPurpose = rec.purpose
        for (part in parts) {
            val curated = resolveCuratedExact(normalize(part))
            if (curated != null) {
                inheritedAllergies.addAll(curated.allergyClasses)
                if (inheritedPurpose.isBlank() && curated.purpose.isNotBlank()) {
                    inheritedPurpose = curated.purpose
                }
            }
        }
        return ResolvedDrug(
            genericName = rec.generics,
            matchedBrand = rec.brand,
            purpose = inheritedPurpose,
            allergyClasses = inheritedAllergies.toList(),
        )
    }

    /**
     * Resolves a scanned or typed medicine name (brand or generic) to its canonical generic
     * active ingredient(s):
     * 1. Tier 1: Curated core SEA/SG generics & brands with plain-language purpose & allergy classes.
     * 2. Tier 2: Offline Thai NLEM 2567 + SEA trade-name TSV index (O(1) HashMap lookup).
     * 3. Tier 3: 1-edit fuzzy OCR typo repair for tokens >= 6 chars (e.g. "Buprofenn" -> "Ibuprofen").
     */
    fun resolve(rawName: String): ResolvedDrug? {
        val norm = normalize(rawName)
        if (norm.length < 3) return null

        // Tier 1: Built-in curated catalog.
        resolveCuratedExact(norm)?.let { return it }

        // Tier 2: Offline Thai NLEM 2567 + SEA trade-name TSV index.
        val ext = externalRecords
        if (ext.isNotEmpty()) {
            ext[norm]?.let { return resolveExternalRecord(it) }
            val words = norm.split(' ').filter { it.isNotBlank() }
            if (words.size >= 2) {
                ext["${words[0]} ${words[1]}"]?.let { return resolveExternalRecord(it) }
            }
            if (words.isNotEmpty() && words[0].length >= 4) {
                ext[words[0]]?.let { return resolveExternalRecord(it) }
            }
        }

        // Tier 3: Conservative 1-edit fuzzy OCR recovery for misread foil/label drug names (>= 6 chars).
        val firstWord = norm.split(' ').firstOrNull().orEmpty()
        val repaired = repairOcrNoise(firstWord)
        if (repaired.length >= 6) {
            // Try exact repaired hit first (e.g. "paracetam0l" -> "paracetamol").
            resolveCuratedExact(repaired)?.let { return it }
            ext[repaired]?.let { return resolveExternalRecord(it) }

            for (entry in ENTRIES) {
                val gNorm = normalize(entry.genericName).split(' ').firstOrNull().orEmpty()
                if (gNorm.length >= 6 && editDistanceAtMostOne(repaired, gNorm)) {
                    return ResolvedDrug(
                        genericName = entry.genericName,
                        matchedBrand = "",
                        purpose = entry.purpose,
                        allergyClasses = entry.allergyClasses,
                    )
                }
                for (brand in entry.brands) {
                    val bNorm = normalize(brand)
                    if (bNorm.length >= 6 && editDistanceAtMostOne(repaired, bNorm)) {
                        val keepBrand = if (bNorm == normalize(entry.genericName)) "" else brand
                        return ResolvedDrug(
                            genericName = entry.genericName,
                            matchedBrand = keepBrand,
                            purpose = entry.purpose,
                            allergyClasses = entry.allergyClasses,
                        )
                    }
                }
            }
            if (ext.isNotEmpty()) {
                val targetLen = repaired.length
                for ((k, rec) in ext) {
                    if (k.length >= 6 &&
                        abs(k.length - targetLen) <= 1 &&
                        !k.contains(' ') &&
                        editDistanceAtMostOne(repaired, k)
                    ) {
                        return resolveExternalRecord(rec)
                    }
                }
            }
        }

        return null
    }

    /**
     * Splits a single or combination drug name into normalized canonical active ingredients
     * so combo medications (e.g. Tiffy = Paracetamol + Chlorpheniramine + Phenylephrine)
     * trigger duplicate-ingredient and allergy checks against every component.
     */
    internal fun activeIngredients(medicineName: String): Set<String> {
        val resolved = resolve(medicineName)
        val rawCombined = resolved?.genericName ?: medicineName
        val out = linkedSetOf<String>()
        for (part in rawCombined.split(Regex("\\s*[+/]\\s*"))) {
            val cleaned = normalize(part)
                .replace(Regex("\\b(hcl|hydrochloride|sodium|potassium|calcium|maleate|besylate|besilate|tartrate|mesylate|acid)\\b"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length < 3) continue
            val canonicalPart = resolveCuratedExact(cleaned)?.genericName ?: cleaned
            val canonNorm = normalize(canonicalPart)
                .replace(Regex("\\b(hcl|hydrochloride|sodium|potassium|calcium|maleate|besylate|besilate|tartrate|mesylate|acid)\\b"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (canonNorm.length >= 3) out.add(canonNorm)
        }
        return out
    }

    /**
     * Returns all known searchable aliases (generic + brands) for a saved medicine so Bottle OCR
     * matches both "PARACETAMOL" and "PARACAP" / "PANADOL" interchangeably.
     */
    fun allSearchNames(medicine: Medicine): List<String> {
        val names = linkedSetOf<String>()
        if (medicine.name.isNotBlank()) names.add(medicine.name)
        if (medicine.brandName.isNotBlank()) names.add(medicine.brandName)
        val resolved = resolve(medicine.name) ?: resolve(medicine.brandName)
        if (resolved != null) {
            names.add(resolved.genericName)
            ENTRIES.firstOrNull { it.genericName.equals(resolved.genericName, ignoreCase = true) }
                ?.brands
                ?.forEach { names.add(it) }
        }
        return names.toList()
    }

    /**
     * Checks if the medicine (or ANY active ingredient / WHO ATC class in a combination drug)
     * conflicts with any allergy listed in the user's Medical ID — and also checks G6PD Deficiency
     * when listed under either Allergies or Medical Conditions.
     */
    fun findAllergyConflict(
        medicineName: String,
        userAllergies: List<String>,
        userConditions: List<String> = emptyList(),
    ): String? {
        val effectiveTriggers = buildList {
            addAll(userAllergies)
            userConditions.forEach { cond ->
                if (cond.contains("g6pd", ignoreCase = true)) add(cond)
            }
        }
        if (medicineName.isBlank() || effectiveTriggers.isEmpty()) return null
        val resolved = resolve(medicineName)
        val candidateTerms = buildSet {
            add(normalize(medicineName))
            addAll(activeIngredients(medicineName))
            resolved?.let {
                add(normalize(it.genericName))
                it.allergyClasses.forEach { cls -> add(normalize(cls)) }
            }
        }
        for (allergy in effectiveTriggers) {
            val aNorm = normalize(allergy)
            if (aNorm.length < 3) continue
            if (candidateTerms.any { it.contains(aNorm) || aNorm.contains(it) }) {
                return allergy
            }
        }
        return null
    }

    /**
     * Detects duplicate active ingredients across different brand names AND combination drugs
     * (e.g. Tiffy [Paracetamol + ...] + Paracap [Paracetamol] -> warns about duplicate Paracetamol!).
     */
    fun findDuplicateActiveIngredient(
        candidateName: String,
        existingMedicines: List<Medicine>,
        excludeMedicineId: String? = null,
    ): Medicine? {
        val candidateIngredients = activeIngredients(candidateName)
        if (candidateIngredients.isEmpty()) return null
        return existingMedicines.firstOrNull { existing ->
            if (excludeMedicineId != null && existing.id == excludeMedicineId) return@firstOrNull false
            val existingIngredients = activeIngredients(existing.name)
            candidateIngredients.intersect(existingIngredients).isNotEmpty()
        }
    }
}
