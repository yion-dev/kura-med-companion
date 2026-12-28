package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelParserTest {

    @Test
    fun parsesSingaporePolyclinicMetforminLabel() {
        val ocr = """
            SINGHEALTH POLYCLINICS - TAMPINES
            TEL: 6643 6969
            MR TAN AH KOW
            DATE: 18/12/2026
            METFORMIN HCL 500MG TABLET (60's)
            TAKE 1 TABLET TWICE DAILY AFTER FOOD
            EXP: 11/2028
            KEEP OUT OF REACH OF CHILDREN
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Metformin HCl", parsed.name)
        assertEquals("500 mg", parsed.dose)
        assertEquals("Take 1 tablet, Twice daily, After food", parsed.schedule)
        assertEquals("11/2028", parsed.expiry)
    }

    @Test
    fun parsesAmlodipineMorningLabel() {
        val ocr = """
            NATIONAL HEALTHCARE GROUP PHARMACY
            MDM LIM MEI LING
            AMLODIPINE BESYLATE 5 MG TABLETS
            Take 1 tablet once daily in the morning
            Store below 30C
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Amlodipine", parsed.name)
        assertEquals("5 mg", parsed.dose)
        assertEquals("Take 1 tablet, Once daily, Morning", parsed.schedule)
    }

    @Test
    fun parsesStatinsBedtimeAbbreviation() {
        val ocr = """
            GUARDIAN PHARMACY SINGAPORE 238839
            SIMVASTATIN 20MG F/C TAB
            1 tablet ON at bedtime
            EXPIRY 08/2027
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Simvastatin", parsed.name)
        assertEquals("20 mg", parsed.dose)
        assertTrue(parsed.schedule.contains("Bedtime"))
        assertEquals("08/2027", parsed.expiry)
    }

    @Test
    fun parsesCombinationAntibioticStrengthAndBeforeMeals() {
        val ocr = """
            RAFFLES MEDICAL CENTRE
            AUGMENTIN 500mg/125mg FILM-COATED TABLETS
            Take 1 tablet 3 times a day with food
            Complete the course
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Amoxicillin/Clavulanate", parsed.name)
        assertEquals("Augmentin", parsed.brandName)
        assertEquals("500 mg/125 mg", parsed.dose)
        assertEquals("Take 1 tablet, 3 times daily, With food", parsed.schedule)
    }

    @Test
    fun parsesOtcPanadolAsNeededEveryHours() {
        val ocr = """
            Panadol Extra
            500 mg
            Take 2 caplets every 4 to 6 hours when necessary for pain
            Do not exceed 8 caplets in 24 hours
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Paracetamol", parsed.name)
        assertEquals("Panadol Extra", parsed.brandName)
        assertEquals("500 mg", parsed.dose)
        assertEquals("Take 2 caplets, Every 4 to 6 hours, As needed", parsed.schedule)
    }

    @Test
    fun parsesOmeprazoleBeforeBreakfast() {
        val ocr = """
            NUP POLYCLINIC
            OMEPRAZOLE 20MG CAPSULE
            TAKE 1 CAPSULE OM BEFORE BREAKFAST
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Omeprazole", parsed.name)
        assertEquals("20 mg", parsed.dose)
        assertEquals("Take 1 capsule, Morning, Before meals", parsed.schedule)
    }

    @Test
    fun parsesVitaminD3IuDose() {
        val ocr = """
            VITAMIN D3 1000 IU
            Softgel Capsules 90's
            Take 1 capsule daily with meals
        """.trimIndent()

        val parsed = LabelParser.parse(ocr)
        assertEquals("Vitamin D3", parsed.name)
        assertEquals("1000 IU", parsed.dose)
        assertEquals("Take 1 capsule, Daily, With food", parsed.schedule)
    }

    @Test
    fun handlesBlankAndGarbageOcrGracefully() {
        val empty = LabelParser.parse("   \n  ")
        assertEquals("", empty.name)
        assertEquals("", empty.dose)
        assertEquals("", empty.schedule)
        assertEquals("", empty.expiry)
    }

    @Test
    fun extractsPillTypeAndRoutineSlotsAndGreetings() {
        val capsule = LabelParser.parse("OMEPRAZOLE 20MG CAPSULE\nTake 1 capsule twice daily")
        assertEquals("Capsule", capsule.pillType)
        assertEquals(listOf("Morning", "Evening"), capsule.routineSlots)

        val softgel = LabelParser.parse("VITAMIN D3 1000 IU Softgel\nTake 1 at bedtime")
        assertEquals("Softgel", softgel.pillType)
        assertEquals(listOf("Night"), softgel.routineSlots)

        assertEquals("Good morning, Alex", GreetingHelper.fullGreeting("Alex", 8))
        assertEquals("Good noon, Alex", GreetingHelper.fullGreeting("Alex", 12))
        assertEquals("Good afternoon, Alex", GreetingHelper.fullGreeting("Alex", 15))
        assertEquals("Good evening, Alex", GreetingHelper.fullGreeting("Alex", 19))
        assertEquals("Good night, Alex", GreetingHelper.fullGreeting("Alex", 23))
    }

    @Test
    fun doesNotTriggerBedtimeOnEnglishPrepositionOn() {
        val emptyStomachLower = LabelParser.parse(
            """
            LEVOTHYROXINE 50MCG TABLET
            Take 1 tablet once daily on an empty stomach
            """.trimIndent(),
        )
        assertFalse(emptyStomachLower.schedule.contains("Bedtime"))
        assertTrue(emptyStomachLower.schedule.contains("Empty stomach"))

        val emptyStomachCaps = LabelParser.parse(
            """
            OMEPRAZOLE 20MG CAPSULE
            TAKE 1 CAPSULE ON AN EMPTY STOMACH BEFORE BREAKFAST
            """.trimIndent(),
        )
        assertFalse(emptyStomachCaps.schedule.contains("Bedtime"))
        assertTrue(emptyStomachCaps.schedule.contains("Empty stomach"))

        val alternateDays = LabelParser.parse(
            """
            WARFARIN 3MG TABLET
            TAKE 1 TABLET ON ALTERNATE DAYS
            """.trimIndent(),
        )
        assertFalse(alternateDays.schedule.contains("Bedtime"))

        val genuineOn = LabelParser.parse(
            """
            ATORVASTATIN 20MG TABLET
            TAKE 1 TABLET ON AFTER FOOD
            """.trimIndent(),
        )
        assertTrue(genuineOn.schedule.contains("Bedtime"))
        assertTrue(genuineOn.schedule.contains("After food"))
    }

    @Test
    fun parsesMultiMedicineDoctorPrescriptionSheet() {
        val prescription = """
            SINGHEALTH POLYCLINICS - TAMPINES
            DR LIM WEI MING
            PATIENT: MR TAN AH KOW
            DATE: 21/12/2026
            1. LEVOTHYROXINE 50MCG TABLET
               Take 1 tablet once daily on an empty stomach
            2. METFORMIN HCL 500MG TABLET
               Take 2 tablets twice daily after food
            3. ATORVASTATIN 20MG TABLET
               Take 1 tablet ON at bedtime
        """.trimIndent()

        val items = LabelParser.parsePrescription(prescription)
        assertEquals(3, items.size)
        assertEquals("Levothyroxine", items[0].name)
        assertEquals("50 mcg", items[0].dose)
        assertEquals("1", items[0].quantityPerDose)

        assertEquals("Metformin HCl", items[1].name)
        assertEquals("500 mg", items[1].dose)
        assertEquals("2", items[1].quantityPerDose)

        assertEquals("Atorvastatin", items[2].name)
        assertEquals("20 mg", items[2].dose)
        assertTrue(items[2].schedule.contains("Bedtime"))
    }

    @Test
    fun matchesBottleOcrAndFlagsWrongBottleForReminder() {
        val met = Medicine(id = "m1", name = "Metformin HCl", dose = "500 mg", schedule = "Twice daily", labelText = "")
        val aml = Medicine(id = "m2", name = "Amlodipine", dose = "5 mg", schedule = "Morning", labelText = "")

        val right = LabelParser.matchBottleOcr(
            rawOcrText = "METFORMIN HCL 500MG TABLETS\nTake 1 tablet twice daily",
            medicines = listOf(met, aml),
            expectedMedicineIds = setOf("m1"),
        )
        assertEquals(MatchStatus.MATCH, right.status)
        assertEquals(met, right.matchedMedicine)

        val wrong = LabelParser.matchBottleOcr(
            rawOcrText = "AMLODIPINE 5MG TABLETS\nTake 1 tablet in the morning",
            medicines = listOf(met, aml),
            expectedMedicineIds = setOf("m1"),
        )
        assertEquals(MatchStatus.WRONG_MEDICINE, wrong.status)
        assertEquals(aml, wrong.matchedMedicine)
    }

    @Test
    fun resolvesBrandNamesToGenericAndDetectsDuplicatesAndAllergies() {
        val paracap = LabelParser.parse("PARACAP 500MG TABLET\nTake 2 tablets every 6 hours as needed")
        assertEquals("Paracetamol", paracap.name)
        assertEquals("Paracap", paracap.brandName)
        assertTrue(paracap.purpose.contains("Pain", ignoreCase = true))

        // Bottle OCR matches PARACAP bottle even when medicine is stored under generic Paracetamol!
        val savedParacetamol = Medicine(
            id = "p1",
            name = "Paracetamol",
            brandName = "Panadol",
            dose = "500 mg",
            schedule = "As needed",
            labelText = "",
        )
        val bottle = LabelParser.matchBottleOcr(
            rawOcrText = "PARACAP 500MG TABLETS",
            medicines = listOf(savedParacetamol),
        )
        assertEquals(MatchStatus.MATCH, bottle.status)
        assertEquals(savedParacetamol, bottle.matchedMedicine)

        // Duplicate active ingredient detection across different brands (Panadol vs Paracap)
        val dup = DrugCatalog.findDuplicateActiveIngredient("Paracap", listOf(savedParacetamol))
        assertEquals(savedParacetamol, dup)

        // Allergy conflict check (Augmentin -> Penicillin allergy, Voltaren -> NSAIDs allergy)
        assertEquals("Penicillin", DrugCatalog.findAllergyConflict("Augmentin", listOf("Penicillin", "Shellfish")))
        assertEquals("NSAIDs", DrugCatalog.findAllergyConflict("Voltaren", listOf("NSAIDs")))
        assertEquals(null, DrugCatalog.findAllergyConflict("Paracetamol", listOf("Penicillin")))
    }

    @Test
    fun bottleOcrRejectsWrongStrengthAndPreventsSubstringDoseBonus() {
        val warfarin1mg = Medicine(id = "w1", name = "Warfarin", dose = "1 mg", schedule = "Once daily", labelText = "")
        val amlo5mg = Medicine(id = "a1", name = "Amlodipine", dose = "5 mg", schedule = "Morning", labelText = "")
        val levo50mcg = Medicine(id = "l1", name = "Levothyroxine", dose = "50 mcg", schedule = "Morning", labelText = "")

        // Warfarin 5 mg must NEVER confirm MATCH against saved Warfarin 1 mg!
        val warfarinMismatch = LabelParser.matchBottleOcr(
            rawOcrText = "WARFARIN 5MG TABLETS\nTake 1 tablet daily",
            medicines = listOf(warfarin1mg),
        )
        assertEquals(MatchStatus.UNCERTAIN, warfarinMismatch.status)
        assertEquals(null, warfarinMismatch.matchedMedicine)
        assertTrue(warfarinMismatch.spokenSummary.contains("5 mg", ignoreCase = true))

        // "15 mg" contains substring "5mg" — must NOT falsely confirm saved Amlodipine 5 mg!
        val amlo15Mismatch = LabelParser.matchBottleOcr(
            rawOcrText = "AMLODIPINE 15MG TABLETS",
            medicines = listOf(amlo5mg),
        )
        assertEquals(MatchStatus.UNCERTAIN, amlo15Mismatch.status)
        assertEquals(null, amlo15Mismatch.matchedMedicine)

        // "150 mcg" contains substring "50mcg" — must NOT falsely confirm saved Levothyroxine 50 mcg!
        val levo150Mismatch = LabelParser.matchBottleOcr(
            rawOcrText = "LEVOTHYROXINE 150MCG TABLETS",
            medicines = listOf(levo50mcg),
        )
        assertEquals(MatchStatus.UNCERTAIN, levo150Mismatch.status)
        assertEquals(null, levo150Mismatch.matchedMedicine)

        // Exact matching strength confirms cleanly (including ug/µg equivalence).
        val levo50Exact = LabelParser.matchBottleOcr(
            rawOcrText = "LEVOTHYROXINE 50ug TABLETS",
            medicines = listOf(levo50mcg),
        )
        assertEquals(MatchStatus.MATCH, levo50Exact.status)
        assertEquals(levo50mcg, levo50Exact.matchedMedicine)
    }

    @Test
    fun expiredGs1BarcodePropagatesVisualExpiryWarningForBothEnrolledAndUnenrolledPacks() {
        val today = java.time.LocalDate.of(2026, 12, 29)
        val expiredGs1 = "(01)08856989000102(17)250315(10)OLD99"
        val paracap = Medicine(
            id = "p1",
            name = "Paracetamol",
            brandName = "Paracap",
            dose = "500 mg",
            schedule = "As needed",
            labelText = "",
            barcode = "8856989000102",
        )
        val enrolledExpired = LabelParser.matchPackBarcode(expiredGs1, listOf(paracap), today = today)
        assertTrue(enrolledExpired?.expiryWarning?.contains("15/03/2025") == true)

        val unenrolledExpired = LabelParser.identifyUnenrolledPack(
            rawOcrText = "PARACAP 500MG TABLET",
            barcode = expiredGs1,
            today = today,
        )
        assertTrue(unenrolledExpired?.expiryWarning?.contains("15/03/2025") == true)
    }
}
