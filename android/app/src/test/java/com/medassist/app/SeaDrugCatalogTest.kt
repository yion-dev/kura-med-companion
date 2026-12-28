package com.medassist.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class SeaDrugCatalogTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun loadBundledSeaCatalog() {
            val candidates = listOf(
                File("src/main/assets/sea_drug_catalog.tsv"),
                File("app/src/main/assets/sea_drug_catalog.tsv"),
            )
            val assetFile = candidates.firstOrNull { it.isFile }
                ?: error("Could not find sea_drug_catalog.tsv in ${candidates.map { it.absolutePath }}")
            val count = assetFile.inputStream().use { DrugCatalog.loadFromTsvStream(it) }
            assertTrue("Expected >= 6000 offline SEA drug entries, got $count", count >= 6000)
        }
    }

    @Test
    fun resolvesOfficialThaiNlemGenericsAndLocalSeaTradeNames() {
        val sara = DrugCatalog.resolve("SARA 500")
        assertNotNull(sara)
        assertEquals("Paracetamol", sara!!.genericName)
        assertEquals("Sara", sara.matchedBrand)

        val gofen = DrugCatalog.resolve("GOFEN 400")
        assertNotNull(gofen)
        assertEquals("Ibuprofen", gofen!!.genericName)
        assertTrue(gofen.allergyClasses.any { it.equals("NSAIDs", ignoreCase = true) })

        val miracid = DrugCatalog.resolve("MIRACID")
        assertNotNull(miracid)
        assertEquals("Omeprazole", miracid!!.genericName)

        val tiffy = DrugCatalog.resolve("TIFFY DEY")
        assertNotNull(tiffy)
        assertTrue(tiffy!!.genericName.contains("Paracetamol"))
        assertTrue(tiffy.genericName.contains("Chlorpheniramine"))

        // Official Thai NLEM 2567 generic + synonym not in the small curated list
        val mebeverine = DrugCatalog.resolve("Mebeverine")
        assertNotNull(mebeverine)
        assertTrue(mebeverine!!.purpose.isNotBlank())

        // Official Singapore HSA & Malaysia NPRA regional trade names
        val zyrtecD = DrugCatalog.resolve("Zyrtec-D")
        assertNotNull(zyrtecD)
        assertTrue(zyrtecD!!.genericName.contains("Cetirizine", ignoreCase = true))

        val fucon = DrugCatalog.resolve("Fucon 10mg")
        assertNotNull(fucon)
        assertTrue(fucon!!.genericName.contains("Hyoscine", ignoreCase = true))

        val encardil = DrugCatalog.resolve("Encardil 5mg")
        assertNotNull(encardil)
        assertTrue(encardil!!.genericName.contains("Enalapril", ignoreCase = true))
        assertTrue(encardil.purpose.contains("Blood pressure", ignoreCase = true))
    }

    @Test
    fun comboDrugTriggersDuplicateActiveIngredientWarningAgainstSingleIngredientMed() {
        val paracap = Medicine(
            id = "1",
            name = "Paracetamol",
            brandName = "Paracap",
            dose = "500 mg",
            schedule = "As needed",
            labelText = "",
        )

        // Tiffy & Norgesic both contain Paracetamol -> must flag duplicate against saved Paracetamol!
        val dupTiffy = DrugCatalog.findDuplicateActiveIngredient("Tiffy", listOf(paracap))
        assertEquals(paracap, dupTiffy)

        val dupNorgesic = DrugCatalog.findDuplicateActiveIngredient("Norgesic", listOf(paracap))
        assertEquals(paracap, dupNorgesic)

        // Unrelated medicine (Miracid / Omeprazole) must NOT flag a false duplicate.
        assertNull(DrugCatalog.findDuplicateActiveIngredient("Miracid", listOf(paracap)))
    }

    @Test
    fun localThaiBrandTriggersMedicalIdAllergyConflict() {
        val nsaidConflict = DrugCatalog.findAllergyConflict("Gofen 400", listOf("NSAIDs"))
        assertEquals("NSAIDs", nsaidConflict)

        val comboConflict = DrugCatalog.findAllergyConflict("Tiffy", listOf("Paracetamol"))
        assertEquals("Paracetamol", comboConflict)

        assertNull(DrugCatalog.findAllergyConflict("Miracid", listOf("Penicillin", "NSAIDs")))
    }

    @Test
    fun fuzzyOcrRecoveryRepairsCommonFoilMisspellings() {
        // Real OCR typo from blister foil: "Buprofenn" -> "Ibuprofen"
        val fixedIbuprofen = DrugCatalog.resolve("Buprofenn")
        assertNotNull("Expected 'Buprofenn' to repair to Ibuprofen", fixedIbuprofen)
        assertEquals("Ibuprofen", fixedIbuprofen!!.genericName)

        // Digit-zero confusion: "Paracetam0l" -> "Paracetamol"
        val fixedParacetamol = DrugCatalog.resolve("Paracetam0l")
        assertNotNull(fixedParacetamol)
        assertEquals("Paracetamol", fixedParacetamol!!.genericName)
    }

    @Test
    fun bottlePackOcrMatchesThaiBrandStripToEnrolledGenericMedicine() {
        val paracetamol = Medicine(
            id = "1",
            name = "Paracetamol",
            dose = "500 mg",
            schedule = "As needed",
            labelText = "",
        )
        val amlodipine = Medicine(
            id = "2",
            name = "Amlodipine",
            dose = "5 mg",
            schedule = "Once daily",
            labelText = "",
        )

        val match = LabelParser.matchBottleOcr(
            rawOcrText = "SARA 500MG TABLET\nTake 1-2 tablets every 4-6 hours",
            medicines = listOf(paracetamol, amlodipine),
        )
        assertEquals(MatchStatus.MATCH, match.status)
        assertEquals(paracetamol, match.matchedMedicine)
    }

    @Test
    fun identifyUnenrolledPackReturnsInfoAllergyAndDuplicateWarningsForUnsavedBlister() {
        val paracap = Medicine(
            id = "1",
            name = "Paracetamol",
            brandName = "Paracap",
            dose = "500 mg",
            schedule = "As needed",
            labelText = "",
        )

        // User scans TIFFY which is NOT in their cabinet -> still identified + duplicate Paracetamol alert!
        val tiffyInfo = LabelParser.identifyUnenrolledPack(
            rawOcrText = "TIFFY DEY 500MG\nTake 1 tablet every 4-6 hours",
            barcode = "8850123456789",
            savedMedicines = listOf(paracap),
            userAllergies = listOf("NSAIDs"),
        )
        assertNotNull(tiffyInfo)
        assertEquals("Tiffy Dey", tiffyInfo!!.parsed.brandName)
        assertTrue(tiffyInfo.parsed.name.contains("Paracetamol"))
        assertTrue(tiffyInfo.parsed.purpose.isNotBlank())
        assertEquals("Paracetamol", tiffyInfo.duplicateMedicineName)
        assertNull(tiffyInfo.allergyConflict)

        // User scans GOFEN 400 (not saved) with NSAIDs allergy -> identified + red allergy conflict!
        val gofenInfo = LabelParser.identifyUnenrolledPack(
            rawOcrText = "GOFEN 400MG CAPSULE",
            savedMedicines = listOf(paracap),
            userAllergies = listOf("NSAIDs"),
        )
        assertNotNull(gofenInfo)
        assertEquals("Ibuprofen", gofenInfo!!.parsed.name)
        assertEquals("NSAIDs", gofenInfo.allergyConflict)
        assertNull(gofenInfo.duplicateMedicineName)
    }

    @Test
    fun whoAtcAllergyClassesAndG6pdDeficiencyWorkAcrossSeaCatalog() {
        // Malaysia/SG regional brand Encardil (Enalapril, ATC C09AA) -> ACE inhibitors allergy!
        val aceConflict = DrugCatalog.findAllergyConflict("Encardil", listOf("ACE inhibitors"))
        assertEquals("ACE inhibitors", aceConflict)

        // G6PD Deficiency listed under Medical Conditions (not even Allergies!) still flags unsafe drugs!
        val g6pdNitro = DrugCatalog.findAllergyConflict(
            medicineName = "Nitrofurantoin",
            userAllergies = emptyList(),
            userConditions = listOf("G6PD Deficiency"),
        )
        assertEquals("G6PD Deficiency", g6pdNitro)

        val g6pdCipro = DrugCatalog.findAllergyConflict(
            medicineName = "Ciprofloxacin",
            userAllergies = listOf("G6PD Deficiency"),
        )
        assertEquals("G6PD Deficiency", g6pdCipro)

        // Expanded inclusive MedicalCatalog covers >= 80 allergies & >= 80 medical conditions
        assertTrue(MedicalCatalog.ALLERGIES.size >= 80)
        assertTrue(MedicalCatalog.CONDITIONS.size >= 80)
        assertTrue(MedicalCatalog.ALLERGIES.contains("G6PD Deficiency"))
        assertTrue(MedicalCatalog.ALLERGIES.contains("Gelatin (Porcine / Bovine)"))
        assertTrue(MedicalCatalog.CONDITIONS.contains("G6PD Deficiency"))
        assertTrue(MedicalCatalog.CONDITIONS.contains("Pacemaker / ICD Implant"))
    }

    @Test
    fun medicalIdFormatterBuildsCleanEmergencySummaryWithMeds() {
        val profile = UserProfile(
            name = "Alex Tan",
            age = "72",
            bloodType = "O+",
            allergies = listOf("Penicillin", "G6PD Deficiency"),
            conditions = listOf("Hypertension"),
            caregiverName = "Sarah Tan",
            caregiverPhone = "9123 4567",
            clinicOrDoctor = "SingHealth Polyclinic",
        )
        val med = Medicine(
            id = "1",
            name = "Amlodipine",
            brandName = "Norvasc",
            dose = "5 mg",
            schedule = "Once daily",
            labelText = "",
        )
        val summary = MedicalIdFormatter.buildEmergencySummary(profile, listOf(med))
        assertTrue(summary.contains("Alex Tan"))
        assertTrue(summary.contains("Blood Type O+"))
        assertTrue(summary.contains("Penicillin, G6PD Deficiency"))
        assertTrue(summary.contains("Amlodipine (Norvasc)"))
        assertTrue(summary.contains("Sarah Tan"))
    }

    @Test
    fun comboBrandsPreserveBothIngredientsAndTier1AllergyClassesMatchMedicalCatalog() {
        val paracetamol = Medicine(id = "1", name = "Paracetamol", dose = "500 mg", schedule = "PRN", labelText = "")
        val metformin = Medicine(id = "2", name = "Metformin HCl", dose = "500 mg", schedule = "BD", labelText = "")
        val amlodipine = Medicine(id = "3", name = "Amlodipine", dose = "5 mg", schedule = "OD", labelText = "")

        // Combo drugs must trigger duplicate ingredient warnings on their SECOND ingredient too!
        assertEquals(paracetamol, DrugCatalog.findDuplicateActiveIngredient("Ultracet", listOf(paracetamol)))
        assertEquals(metformin, DrugCatalog.findDuplicateActiveIngredient("Janumet", listOf(metformin)))
        assertEquals(amlodipine, DrugCatalog.findDuplicateActiveIngredient("Exforge", listOf(amlodipine)))
        assertEquals(amlodipine, DrugCatalog.findDuplicateActiveIngredient("Twynsta", listOf(amlodipine)))

        // Combo drugs with thiazide/indapamide must trigger Sulfa drug allergy warnings!
        assertEquals("Sulfa drugs", DrugCatalog.findAllergyConflict("Hyzaar", listOf("Sulfa drugs")))
        assertEquals("Sulfa drugs", DrugCatalog.findAllergyConflict("Preterax", listOf("Sulfa drugs")))

        // Tier-1 single-ingredient drugs must trigger MedicalCatalog class allergies!
        assertEquals("ARBs", DrugCatalog.findAllergyConflict("Losartan", listOf("ARBs")))
        assertEquals("Beta-blockers", DrugCatalog.findAllergyConflict("Bisoprolol", listOf("Beta-blockers")))
        assertEquals("Corticosteroids", DrugCatalog.findAllergyConflict("Prednisolone", listOf("Corticosteroids")))
        assertEquals("COX-2 inhibitors", DrugCatalog.findAllergyConflict("Celecoxib", listOf("COX-2 inhibitors")))
        assertEquals("COX-2 inhibitors", DrugCatalog.findAllergyConflict("Etoricoxib", listOf("COX-2 inhibitors")))
        assertEquals("Beta-lactams", DrugCatalog.findAllergyConflict("Augmentin", listOf("Beta-lactams")))
    }
}
