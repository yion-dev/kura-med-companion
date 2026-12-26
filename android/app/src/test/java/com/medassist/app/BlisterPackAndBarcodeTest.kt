package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlisterPackAndBarcodeTest {

    private fun med(
        id: String,
        name: String,
        dose: String = "500 mg",
        brand: String = "",
        barcode: String = "",
    ) = Medicine(
        id = id,
        name = name,
        brandName = brand,
        dose = dose,
        schedule = "Twice daily",
        labelText = "",
        barcode = barcode,
    )

    @Test
    fun productBarcodeNormalizationAcceptsThaiEan13AndRejectsUrlsAndNric() {
        assertEquals("8856989000102", PackScannerHelper.normalizeProductBarcode("8 856989 000102"))
        assertEquals("8856989000102", PackScannerHelper.normalizeProductBarcode("  8856989000102  "))
        assertEquals("", PackScannerHelper.normalizeProductBarcode("https://example.com/12345678"))
        assertEquals("", PackScannerHelper.normalizeProductBarcode("S1234567A"))
        assertEquals("", PackScannerHelper.normalizeProductBarcode("12345"))
        assertEquals("", PackScannerHelper.normalizeProductBarcode("ABCDEFGH"))
    }

    @Test
    fun barcodeMatchConfirmsExactEnrolledBlisterAndFlagsWrongReminderMed() {
        val paracap = med("1", "Paracetamol", dose = "500 mg", brand = "Paracap", barcode = "8856989000102")
        val metformin = med("2", "Metformin", dose = "500 mg", barcode = "8888123456789")

        val exact = LabelParser.matchPackBarcode(
            rawBarcode = "8 856989 000102",
            medicines = listOf(paracap, metformin),
        )
        assertNotNull(exact)
        assertEquals(MatchStatus.MATCH, exact!!.status)
        assertEquals(paracap, exact.matchedMedicine)

        // Reminder expects Metformin, but senior scans Paracap strip -> WRONG_MEDICINE!
        val wrong = LabelParser.matchPackBarcode(
            rawBarcode = "8856989000102",
            medicines = listOf(paracap, metformin),
            expectedMedicineIds = setOf("2"),
        )
        assertNotNull(wrong)
        assertEquals(MatchStatus.WRONG_MEDICINE, wrong!!.status)
        assertEquals(paracap, wrong.matchedMedicine)
    }

    @Test
    fun duplicateBarcodeAcrossTwoMedicinesReturnsNullToForceSafeOcrFallback() {
        val a = med("1", "Paracetamol", dose = "500 mg", barcode = "8856989000102")
        val b = med("2", "Ibuprofen", dose = "200 mg", barcode = "8856989000102")
        assertNull(LabelParser.matchPackBarcode("8856989000102", listOf(a, b)))
    }

    @Test
    fun repeatedBlisterFoilTextBoostsMatchWithoutOverridingDoseMismatch() {
        val paracap = med("1", "Paracetamol", dose = "500 mg", brand = "Paracap")
        val metformin500 = med("2", "Metformin", dose = "500 mg")
        val metformin850 = med("3", "Metformin", dose = "850 mg")

        val foilOcr = """
            PARACAP
            PARACETAMOL 500MG TABLET
            PARACAP
            PARACETAMOL 500MG TABLET
            PARACAP
            UMEDA CO., LTD.
            Arahan: Dewasa 1-2 tablet setiap 4 atau 6 jam
        """.trimIndent()

        val match = LabelParser.matchBottleOcr(foilOcr, listOf(paracap, metformin500))
        assertEquals(MatchStatus.MATCH, match.status)
        assertEquals(paracap, match.matchedMedicine)

        // Conflicting strength on foil (850mg vs enrolled 500mg) must NOT be overridden by repetition!
        val wrongStrengthFoil = """
            METFORMIN 850MG
            METFORMIN 850MG
            METFORMIN 850MG
        """.trimIndent()
        val mismatch = LabelParser.matchBottleOcr(wrongStrengthFoil, listOf(metformin500))
        assertTrue(
            "Expected conflicting 850mg vs 500mg to score below confident 1.0, got ${mismatch.candidates.firstOrNull()?.confidence}",
            (mismatch.candidates.firstOrNull()?.confidence ?: 0f) < 0.85f,
        )
        // When both 500mg and 850mg are enrolled, 850mg wins cleanly!
        val rightStrength = LabelParser.matchBottleOcr(wrongStrengthFoil, listOf(metformin500, metformin850))
        assertEquals(MatchStatus.MATCH, rightStrength.status)
        assertEquals(metformin850, rightStrength.matchedMedicine)
    }

    @Test
    fun mergeOcrPassTextsDeduplicatesLinesCleanly() {
        val merged = PackScannerHelper.mergeOcrPassTexts(
            originalText = "PARACAP\nParacetamol 500mg",
            enhancedText = "paracap\nEXP 04/2027\nUMEDA CO LTD",
        )
        val lines = merged.lines()
        assertEquals(4, lines.size)
        assertTrue(lines.any { it.contains("EXP 04/2027") })
    }

    @Test
    fun parsesChineseDosageFrequencyTimingAndMealInstructions() {
        val polyclinicZh = """
            METFORMIN 500MG
            每日两次，每次1片，饭后服用
        """.trimIndent()
        val parsedMet = LabelParser.parse(polyclinicZh)
        assertEquals("500 mg", parsedMet.dose)
        assertEquals("1", parsedMet.quantityPerDose)
        assertEquals("Take 1 tablet, Twice daily, After food", parsedMet.schedule)

        // Mirrors the Chinese block on the Paracap blister strip!
        val blisterZh = """
            PARACAP 500MG
            剂量：成人：1-2片
            每4或6小时症状出现时服用
        """.trimIndent()
        val parsedParacap = LabelParser.parse(blisterZh)
        assertEquals("1-2", parsedParacap.quantityPerDose)
        assertTrue("Expected 'Take 1-2 tablets' in ${parsedParacap.schedule}", parsedParacap.schedule.contains("Take 1-2 tablets"))
        assertTrue("Expected 'Every 4 to 6 hours' in ${parsedParacap.schedule}", parsedParacap.schedule.contains("Every 4 to 6 hours"))
        assertTrue("Expected 'As needed' in ${parsedParacap.schedule}", parsedParacap.schedule.contains("As needed"))

        val bedtimeHalfZh = """
            SIMVASTATIN 20MG
            每日一次，睡前服用半片
        """.trimIndent()
        val parsedStatin = LabelParser.parse(bedtimeHalfZh)
        assertEquals("½", parsedStatin.quantityPerDose)
        assertTrue(parsedStatin.schedule.contains("Once daily"))
        assertTrue(parsedStatin.schedule.contains("Bedtime"))
    }

    @Test
    fun bottleOcrWordBoundaryPreventsShortTokenSubstringFalseMatches() {
        val aceMed = med("1", "Ace", dose = "10 mg")
        val panMed = med("2", "Pan", dose = "500 mg")

        // "SURFACE" contains "ace" and "COMPANY" contains "pan", but neither is a whole word -> NO_MATCH!
        val unrelated = LabelParser.matchBottleOcr(
            rawOcrText = "STORE ON DRY SURFACE\nUMEDA COMPANY LTD",
            medicines = listOf(aceMed, panMed),
        )
        assertEquals(MatchStatus.NO_MATCH, unrelated.status)

        // Exact whole-word token matches cleanly.
        val exact = LabelParser.matchBottleOcr(
            rawOcrText = "ACE 10MG TABLETS",
            medicines = listOf(aceMed, panMed),
        )
        assertEquals(MatchStatus.MATCH, exact.status)
        assertEquals(aceMed, exact.matchedMedicine)
    }

    @Test
    fun parsesMalayParacapBlisterAndClinicLabels() {
        val paracapMalay = LabelParser.parse(
            """
            PARACAP 500MG TABLET
            Arahan: Dewasa: 1-2 tablet.
            Setiap 4 atau 6 jam apabila perlu.
            Tidak melebihi 4 kali atau 8 tablet sehari.
            """.trimIndent(),
        )
        assertEquals("500 mg", paracapMalay.dose)
        assertEquals("1-2", paracapMalay.quantityPerDose)
        assertTrue("Expected Every 4 to 6 hours, got ${paracapMalay.schedule}", paracapMalay.schedule.contains("Every 4 to 6 hours"))
        assertTrue("Expected As needed, got ${paracapMalay.schedule}", paracapMalay.schedule.contains("As needed"))
        assertTrue("Max-limit clause must not override frequency: ${paracapMalay.schedule}", !paracapMalay.schedule.contains("4 times daily"))

        val clinicMalay = LabelParser.parse(
            """
            METFORMIN 500MG
            Makan 1 biji 2 kali sehari selepas makan pagi dan malam
            """.trimIndent(),
        )
        assertEquals("1", clinicMalay.quantityPerDose)
        assertTrue(clinicMalay.schedule.contains("Twice daily"))
        assertTrue(clinicMalay.schedule.contains("After food"))
        assertTrue(clinicMalay.schedule.contains("Morning"))
        assertTrue(clinicMalay.schedule.contains("Bedtime"))
    }

    @Test
    fun parsesThaiHospitalBagAndPrnInstructions() {
        val thaiBag = LabelParser.parse(
            """
            AMOXICILLIN 500MG
            รับประทานครั้งละ ๑ แคปซูล วันละ 3 ครั้ง หลังอาหาร เช้า กลางวัน เย็น
            """.trimIndent(),
        )
        assertEquals("500 mg", thaiBag.dose)
        assertEquals("Capsule", thaiBag.pillType)
        assertEquals("1", thaiBag.quantityPerDose)
        assertTrue("Expected 3 times daily, got ${thaiBag.schedule}", thaiBag.schedule.contains("3 times daily"))
        assertTrue("Expected After food, got ${thaiBag.schedule}", thaiBag.schedule.contains("After food"))
        assertTrue("Expected Morning, Afternoon, Evening, got ${thaiBag.schedule}", thaiBag.schedule.contains("Morning, Afternoon, Evening"))

        val thaiPrn = LabelParser.parse(
            """
            PARACETAMOL 500MG
            รับประทานครั้งละ 1-2 เม็ด ทุก 4-6 ชั่วโมง เมื่อมีอาการ ไม่เกิน 8 เม็ดต่อวัน
            """.trimIndent(),
        )
        assertEquals("1-2", thaiPrn.quantityPerDose)
        assertTrue("Expected Every 4 to 6 hours, got ${thaiPrn.schedule}", thaiPrn.schedule.contains("Every 4 to 6 hours"))
        assertTrue("Expected As needed, got ${thaiPrn.schedule}", thaiPrn.schedule.contains("As needed"))
    }

    @Test
    fun parsesGs1DataMatrixExpiryLotAndMatchesEnrolledEan13AcrossRefills() {
        val today = java.time.LocalDate.of(2026, 12, 26)
        // Raw FNC1 GS1 DataMatrix with GTIN-14 (0-prefixed EAN-13), AI 17 (DD=00 end-of-month), AI 10 Lot, AI 21 Serial
        val rawValid = "\u001D01088569890001021727040010LOT42A\u001D21SN9988"
        val parsed = PackScannerHelper.parseGs1PharmaBarcode(rawValid, today = today)
        assertNotNull(parsed)
        assertEquals("08856989000102", parsed!!.gtin)
        assertEquals("8856989000102", parsed.canonicalProductCode)
        assertEquals("2027-04-30", parsed.expiryIso)
        assertEquals("04/2027", parsed.expiryDisplay)
        assertEquals("LOT42A", parsed.lot)
        assertTrue(!parsed.isExpired)
        assertEquals("8856989000102", PackScannerHelper.normalizeProductBarcode(rawValid))

        // Parenthesized human-readable GS1 format with an EXPIRED date
        val rawExpired = "(01)08856989000102(17)250315(10)OLD99"
        val parsedExp = PackScannerHelper.parseGs1PharmaBarcode(rawExpired, today = today)
        assertNotNull(parsedExp)
        assertEquals("2025-03-15", parsedExp!!.expiryIso)
        assertEquals("15/03/2025", parsedExp.expiryDisplay)
        assertEquals("OLD99", parsedExp.lot)
        assertTrue(parsedExp.isExpired)

        // Enrolled via linear EAN-13, scanned via GS1 DataMatrix -> matches AND speaks expired warning!
        val paracap = med("1", "Paracetamol", dose = "500 mg", brand = "Paracap", barcode = "8856989000102")
        val expiredMatch = LabelParser.matchPackBarcode(
            rawBarcode = rawExpired,
            medicines = listOf(paracap),
            today = today,
        )
        assertNotNull(expiredMatch)
        assertEquals(MatchStatus.MATCH, expiredMatch!!.status)
        assertTrue(
            "Expected expired warning in spokenSummary, got: ${expiredMatch.spokenSummary}",
            expiredMatch.spokenSummary.contains("expired on 15/03/2025", ignoreCase = true),
        )
        assertTrue(expiredMatch.detectedText.contains("EXPIRED 15/03/2025"))
    }
}
