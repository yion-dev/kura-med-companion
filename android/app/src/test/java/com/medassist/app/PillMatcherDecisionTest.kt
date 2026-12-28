package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PillMatcherDecisionTest {

    private fun med(id: String, name: String) = Medicine(
        id = id,
        name = name,
        dose = "500 mg",
        schedule = "Twice daily",
        labelText = "",
    )

    private fun candidate(med: Medicine, sim: Float, colorSim: Float = 0.90f) = PillCandidate(
        medicine = med,
        similarity = sim,
        neuralSimilarity = sim,
        colorSimilarity = colorSim,
        profileSimilarity = 0.85f,
        shapeSimilarity = 0.90f,
    )

    @Test
    fun singlePillGalleryReturnsUncertainInModerateScoreBand() {
        val met = med("1", "Metformin")
        val decision = PillMatcher.decideMatch(
            candidates = listOf(candidate(met, sim = 0.58f, colorSim = 0.88f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.UNCERTAIN, decision.status)
        assertNull(decision.matchedMedicine)
        assertTrue(decision.spokenSummary.contains("not sure", ignoreCase = true))
    }

    @Test
    fun singlePillGalleryRejectsDifferentColorEvenWithHighCombinedScore() {
        val met = med("1", "Metformin")
        val decision = PillMatcher.decideMatch(
            candidates = listOf(candidate(met, sim = 0.86f, colorSim = 0.55f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.UNCERTAIN, decision.status)
        assertNull(decision.matchedMedicine)
    }

    @Test
    fun singlePillGalleryMatchesWhenAboveStrictThresholdAndColorMatches() {
        val met = med("1", "Metformin")
        val decision = PillMatcher.decideMatch(
            candidates = listOf(candidate(met, sim = 0.87f, colorSim = 0.88f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.MATCH, decision.status)
        assertEquals(met, decision.matchedMedicine)
        assertTrue(decision.spokenSummary.contains("verify with the box", ignoreCase = true))
    }

    @Test
    fun singlePillGalleryReturnsNoMatchBelowBaseThreshold() {
        val met = med("1", "Metformin")
        val decision = PillMatcher.decideMatch(
            candidates = listOf(candidate(met, sim = 0.50f, colorSim = 0.90f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.NO_MATCH, decision.status)
        assertNull(decision.matchedMedicine)
    }

    @Test
    fun lowNeuralScoreIsRejectedEvenWhenColorAndShapeMatch() {
        val met = med("1", "Metformin")
        val aml = med("2", "Amlodipine")
        val whiteImpostor = PillCandidate(
            medicine = met,
            similarity = 0.70f,
            neuralSimilarity = 0.38f,
            colorSimilarity = 0.95f,
            profileSimilarity = 0.90f,
            shapeSimilarity = 0.95f,
        )
        val decision = PillMatcher.decideMatch(
            candidates = listOf(whiteImpostor, candidate(aml, 0.40f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.NO_MATCH, decision.status)
        assertNull(decision.matchedMedicine)
    }

    @Test
    fun multiPillGalleryRequiresMarginAndAcceptsClearWinner() {
        val a = med("1", "Metformin")
        val b = med("2", "Amlodipine")

        val uncertain = PillMatcher.decideMatch(
            candidates = listOf(candidate(a, 0.79f), candidate(b, 0.77f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.UNCERTAIN, uncertain.status)
        assertNull(uncertain.matchedMedicine)

        val clear = PillMatcher.decideMatch(
            candidates = listOf(candidate(a, 0.80f), candidate(b, 0.72f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.MATCH, clear.status)
        assertEquals(a, clear.matchedMedicine)
    }

    @Test
    fun reminderExpectedMedicineFlagsWrongMedicineAndAcceptsAnySlotMember() {
        val met = med("1", "Metformin")
        val aml = med("2", "Amlodipine")
        val statin = med("3", "Simvastatin")

        // Reminder expects Metformin + Simvastatin, but user held up Amlodipine -> WRONG_MEDICINE!
        val wrong = PillMatcher.decideMatch(
            candidates = listOf(candidate(aml, 0.88f), candidate(met, 0.65f)),
            usedNeuralModel = true,
            expectedMedicineIds = setOf("1", "3"),
            expectedMedicineNames = listOf("Metformin", "Simvastatin"),
        )
        assertEquals(MatchStatus.WRONG_MEDICINE, wrong.status)
        assertEquals(aml, wrong.matchedMedicine)
        assertTrue(wrong.spokenSummary.contains("Amlodipine"))
        assertTrue(wrong.spokenSummary.contains("Metformin"))

        // Holding up the 2nd medicine in a multi-med reminder slot (Simvastatin) -> MATCH!
        val rightSecond = PillMatcher.decideMatch(
            candidates = listOf(candidate(statin, 0.86f), candidate(met, 0.65f)),
            usedNeuralModel = true,
            expectedMedicineIds = setOf("1", "3"),
            expectedMedicineNames = listOf("Metformin", "Simvastatin"),
        )
        assertEquals(MatchStatus.MATCH, rightSecond.status)
        assertEquals(statin, rightSecond.matchedMedicine)
    }

    @Test
    fun combineNeuralScorePenalizesColorConflictAndUsesImprintOcr() {
        // Wrong color impostor with high ImageNet neural floor (0.79) must be pushed well below 0.72.
        val impostor = PillMatcher.combineNeuralScore(
            neuralSim = 0.79f,
            colorSim = 0.15f,
            shapeSim = 0.55f,
            queryImprint = "",
            refImprint = "",
        )
        assertTrue("Expected impostor < 0.55, got $impostor", impostor < 0.55f)

        // Two visually identical white round tablets separated cleanly by matching vs conflicting imprints!
        val sameImprint = PillMatcher.combineNeuralScore(
            neuralSim = 0.85f,
            colorSim = 0.92f,
            shapeSim = 0.96f,
            queryImprint = "M500",
            refImprint = "M500",
        )
        val diffImprint = PillMatcher.combineNeuralScore(
            neuralSim = 0.85f,
            colorSim = 0.92f,
            shapeSim = 0.96f,
            queryImprint = "M500",
            refImprint = "A10",
        )
        assertTrue("Matching imprint ($sameImprint) should exceed conflicting ($diffImprint) by >0.20", sameImprint - diffImprint > 0.20f)
    }

    @Test
    fun shapeGateBlocksRoundVsOvalLookAlikeFalseMatch() {
        val met = med("1", "Metformin")
        val aml = med("2", "Amlodipine")

        // White round impostor (aspect ~1.0) vs white oval Metformin (aspect ~0.59 -> shapeSim = 0.59)
        val roundVsOval = PillMatcher.combineNeuralScore(
            neuralSim = 0.65f,
            colorSim = 0.82f,
            shapeSim = 0.59f,
            queryImprint = "",
            refImprint = "",
        )
        assertTrue("Round-vs-oval look-alike ($roundVsOval) must fall below ${PillMatcher.MATCH_THRESHOLD}", roundVsOval < PillMatcher.MATCH_THRESHOLD)

        // Even if a candidate clears 0.72 with a mismatched shape (< 0.74), decideMatch must never auto-confirm MATCH.
        val mismatchedShape = PillCandidate(
            medicine = met,
            similarity = 0.76f,
            neuralSimilarity = 0.85f,
            colorSimilarity = 0.88f,
            profileSimilarity = 0.85f,
            shapeSimilarity = 0.62f,
        )
        val decision = PillMatcher.decideMatch(
            candidates = listOf(mismatchedShape, candidate(aml, 0.55f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.UNCERTAIN, decision.status)
        assertNull(decision.matchedMedicine)
    }

    @Test
    fun fuseShutterWithLiveBurstStabilizesFeaturesOnlyWithMultipleLiveFrames() {
        val shutterNeural = floatArrayOf(1f, 0f, 0f)
        val shutterColor = floatArrayOf(0f, 1f)
        val shutterRadial = floatArrayOf(1f, 0f)

        // Single live frame (< 2) is ignored so shaky preview never pollutes high-res shutter.
        val singleFrame = PillMatcher.LiveFeatureAccumulator(
            neural = floatArrayOf(0f, 1f, 0f),
            color = floatArrayOf(1f, 0f),
            radial = floatArrayOf(0f, 1f),
            aspect = 0.50f,
            frames = 1,
        )
        val unfused = PillMatcher.fuseShutterWithLiveBurst(
            shutterNeural, shutterColor, shutterRadial, 0.90f, singleFrame,
        )
        assertEquals(1f, unfused.neural[0], 1e-4f)
        assertEquals(0.90f, unfused.aspect, 1e-4f)

        // >= 2 steady live frames fuse cleanly (0.65 shutter + 0.35 live EMA) and remain L2-normalized.
        val multiFrame = singleFrame.copy(frames = 3)
        val fused = PillMatcher.fuseShutterWithLiveBurst(
            shutterNeural, shutterColor, shutterRadial, 0.90f, multiFrame,
        )
        val norm = kotlin.math.sqrt(fused.neural.sumOf { (it * it).toDouble() }).toFloat()
        assertEquals(1f, norm, 1e-4f)
        assertTrue("Expected shutter weight > live weight", fused.neural[0] > fused.neural[1])
        assertEquals(0.65f * 0.90f + 0.35f * 0.50f, fused.aspect, 1e-4f)
    }

    @Test
    fun frontVsBackImprintDoesNotSelfPenalizeWhileConflictingWhiteTabletStillPenalizes() {
        val med = med("1", "Lipitor")
        val vec = listOf(1f, 0f, 0f)
        val color = listOf(1f, 0f)
        val radial = listOf(1f, 0f)

        val frontView = PillPhoto(
            filePath = "/tmp/front.jpg",
            colorHist = color,
            radialProfile = radial,
            aspectRatio = 0.85f,
            neuralEmbedding = vec,
            imprintText = "PFIZER",
            featureVersion = PillMatcher.CURRENT_FEATURE_VERSION,
        )
        val backView = PillPhoto(
            filePath = "/tmp/back.jpg",
            colorHist = color,
            radialProfile = radial,
            aspectRatio = 0.85f,
            neuralEmbedding = listOf(0.8f, 0.6f, 0f),
            imprintText = "100",
            featureVersion = PillMatcher.CURRENT_FEATURE_VERSION,
        )

        // Query shows front ("PFIZER"): front view gets +0.10, back view ("100") must NOT get -0.16!
        val samePill = PillMatcher.scoreMedicineViews(
            medicine = med,
            photos = listOf(frontView, backView),
            qColor = color.toFloatArray(),
            qRadial = radial.toFloatArray(),
            qAspect = 0.85f,
            qNeural = vec.toFloatArray(),
            qImprint = "PFIZER",
            useNeural = true,
        )
        // Baseline without any imprint text at all:
        val noImprint = PillMatcher.scoreMedicineViews(
            medicine = med,
            photos = listOf(frontView, backView),
            qColor = color.toFloatArray(),
            qRadial = radial.toFloatArray(),
            qAspect = 0.85f,
            qNeural = vec.toFloatArray(),
            qImprint = "",
            useNeural = true,
        )
        assertTrue(
            "Matching front imprint (${samePill.similarity}) must not be dragged below no-imprint baseline (${noImprint.similarity})",
            samePill.similarity >= noImprint.similarity,
        )

        // Visually identical wrong white tablet ("A10") conflicts with BOTH "PFIZER" and "100" -> penalized!
        val wrongPill = PillMatcher.scoreMedicineViews(
            medicine = med,
            photos = listOf(frontView, backView),
            qColor = color.toFloatArray(),
            qRadial = radial.toFloatArray(),
            qAspect = 0.85f,
            qNeural = vec.toFloatArray(),
            qImprint = "A10",
            useNeural = true,
        )
        assertTrue(
            "Conflicting imprint (${wrongPill.similarity}) must drop significantly below matching (${samePill.similarity})",
            samePill.similarity - wrongPill.similarity >= 0.15f,
        )
    }

    @Test
    fun onnxInMemoryRotationMatchesExactClockwiseQuarterTurns() {
        // 2x2 grid with distinct red channels:
        // [ 10,  20 ]
        // [ 30,  40 ]
        val pixels = intArrayOf(
            (0xFF shl 24) or (10 shl 16),
            (0xFF shl 24) or (20 shl 16),
            (0xFF shl 24) or (30 shl 16),
            (0xFF shl 24) or (40 shl 16),
        )
        fun rNorm(v: Int): Float = ((v / 255f) - 0.485f) / 0.229f

        val buf = java.nio.FloatBuffer.allocate(4 * 3 * 4)
        for (rot in 0 until 4) {
            OnnxPillEmbedder.writeNormalizedChw(pixels, size = 2, rotationQuarterTurns = rot, dst = buf, batchIndex = rot)
        }

        // Batch 0 (0 deg): [10, 20, 30, 40]
        assertEquals(rNorm(10), buf.get(0), 1e-5f)
        assertEquals(rNorm(20), buf.get(1), 1e-5f)
        assertEquals(rNorm(30), buf.get(2), 1e-5f)
        assertEquals(rNorm(40), buf.get(3), 1e-5f)

        // Batch 1 (90 deg CW): [30, 10, 40, 20]
        val b1 = 1 * 12
        assertEquals(rNorm(30), buf.get(b1 + 0), 1e-5f)
        assertEquals(rNorm(10), buf.get(b1 + 1), 1e-5f)
        assertEquals(rNorm(40), buf.get(b1 + 2), 1e-5f)
        assertEquals(rNorm(20), buf.get(b1 + 3), 1e-5f)

        // Batch 2 (180 deg): [40, 30, 20, 10]
        val b2 = 2 * 12
        assertEquals(rNorm(40), buf.get(b2 + 0), 1e-5f)
        assertEquals(rNorm(30), buf.get(b2 + 1), 1e-5f)
        assertEquals(rNorm(20), buf.get(b2 + 2), 1e-5f)
        assertEquals(rNorm(10), buf.get(b2 + 3), 1e-5f)

        // Batch 3 (270 deg CW): [20, 40, 10, 30]
        val b3 = 3 * 12
        assertEquals(rNorm(20), buf.get(b3 + 0), 1e-5f)
        assertEquals(rNorm(40), buf.get(b3 + 1), 1e-5f)
        assertEquals(rNorm(10), buf.get(b3 + 2), 1e-5f)
        assertEquals(rNorm(30), buf.get(b3 + 3), 1e-5f)
    }

    @Test
    fun imprintMatchingHandlesDebossedOcrConfusionsWithoutConfusingDoseNumbers() {
        // Common debossed OCR glyph slips should match cleanly
        assertTrue(PillMatcher.imprintsMatch("M5OO", "M500"))
        assertTrue(PillMatcher.imprintsMatch("MS00", "M500"))
        assertTrue(PillMatcher.imprintsMatch("W500", "M500"))
        assertTrue(PillMatcher.imprintsMatch("AP0", "APO"))
        assertTrue(PillMatcher.imprintsMatch("PF1ZER", "PFIZER"))
        assertTrue(PillMatcher.imprintsMatch("PFIZFR", "PFIZER"))

        // Distinct medication strengths/numbers MUST NEVER match!
        assertTrue(!PillMatcher.imprintsMatch("MET500", "MET850"))
        assertTrue(!PillMatcher.imprintsMatch("M500", "M800"))
        assertTrue(!PillMatcher.imprintsMatch("500", "600"))
        assertTrue(!PillMatcher.imprintsMatch("10", "20"))
    }

    @Test
    fun enrollmentConsistencyCoachesOnSameImprintOrDuplicateAngleWithoutBlocking() {
        val baseVec = listOf(1f, 0f, 0f)
        val color = listOf(1f, 0f)
        val radial = listOf(1f, 0f)
        val goodQuality = ImageQuality(sharpness = 60f, brightness = 120f, glareRatio = 0.02f, warnings = emptyList())

        val front1 = PillPhoto(
            filePath = "/tmp/p1.jpg",
            colorHist = color,
            radialProfile = radial,
            aspectRatio = 0.90f,
            neuralEmbedding = baseVec,
            imprintText = "M500",
        )
        val front2 = front1.copy(
            filePath = "/tmp/p2.jpg",
            neuralEmbedding = listOf(0.95f, 0.31225f, 0f),
        )
        val medWithTwoFronts = med("1", "Metformin").copy(pillPhotos = listOf(front1, front2))

        // Step 3 (flip step) with the same imprint side ("M500") warns gently without blocking!
        val sameSideShot = ExtractedPillPhoto(
            pillPhoto = front1.copy(filePath = "/tmp/p3.jpg", neuralEmbedding = listOf(0.98f, 0.199f, 0f)),
            quality = goodQuality,
            cropped = true,
        )
        val sameSideCheck = PillMatcher.checkEnrollmentConsistency(
            extracted = sameSideShot,
            targetMedicine = medWithTwoFronts,
            allMedicines = listOf(medWithTwoFronts),
        )
        assertTrue("Must remain non-blocking for smooth/symmetric pills", sameSideCheck.accepted)
        assertTrue(
            "Expected flip coaching warning, got: ${sameSideCheck.warning}",
            sameSideCheck.warning?.contains("flip", ignoreCase = true) == true,
        )

        // Blank symmetric pill photographed from nearly identical angle warns to tilt/flip without blocking.
        val blankMed = med("2", "Ibuprofen").copy(
            pillPhotos = listOf(front1.copy(filePath = "/tmp/b1.jpg", imprintText = "")),
        )
        val duplicateBlank = ExtractedPillPhoto(
            pillPhoto = front1.copy(filePath = "/tmp/b2.jpg", imprintText = ""),
            quality = goodQuality,
            cropped = true,
        )
        val dupCheck = PillMatcher.checkEnrollmentConsistency(
            extracted = duplicateBlank,
            targetMedicine = blankMed,
            allMedicines = listOf(blankMed),
        )
        assertTrue(dupCheck.accepted)
        assertTrue(
            "Expected tilt/flip coaching warning, got: ${dupCheck.warning}",
            dupCheck.warning?.contains("similar", ignoreCase = true) == true,
        )

        // Summarize coverage accurately reflects Front, Tilt, Back, and detected imprint.
        val summary = PillMatcher.summarizeEnrollment(listOf(front1, front2, front1.copy(imprintText = "")))
        assertEquals(3, summary.photoCount)
        assertTrue(summary.frontCaptured)
        assertTrue(summary.angledCaptured)
        assertTrue(summary.backCaptured)
        assertEquals("M500", summary.detectedImprint)
    }

    @Test
    fun grayWorldGainsGentlyCorrectWarmCastAndKeepNeutralOrDarkStable() {
        // Warm tungsten cast (high R, lower B): should damp R (<1) and lift B (>1) within [0.88, 1.15].
        val warmPixel = (0xFF shl 24) or (210 shl 16) or (170 shl 8) or 110
        val (gR, gG, gB) = PillMatcher.computeGrayWorldGains(IntArray(16) { warmPixel })
        assertTrue("Expected R damped under warm cast, got $gR", gR in 0.85f..0.96f)
        assertTrue("Expected B lifted under warm cast, got $gB", gB in 1.05f..1.16f)
        assertTrue("Expected G near neutral, got $gG", gG in 0.94f..1.06f)

        // Neutral gray stays 1.0; very dark frame (<10) stays 1.0.
        val neutralPixel = (0xFF shl 24) or (140 shl 16) or (140 shl 8) or 140
        val (nR, nG, nB) = PillMatcher.computeGrayWorldGains(IntArray(8) { neutralPixel })
        assertEquals(1f, nR, 1e-4f)
        assertEquals(1f, nG, 1e-4f)
        assertEquals(1f, nB, 1e-4f)

        val darkPixel = (0xFF shl 24) or (4 shl 16) or (3 shl 8) or 2
        val (dR, dG, dB) = PillMatcher.computeGrayWorldGains(IntArray(8) { darkPixel })
        assertEquals(1f, dR, 1e-4f)
        assertEquals(1f, dG, 1e-4f)
        assertEquals(1f, dB, 1e-4f)
    }

    @Test
    fun asNormCohortAssetLoads256UnitVectorsAndComputesHigherZForDistinctMatch() {
        val assetFile = java.io.File("src/main/assets/asnorm_cohort_256.bin")
        assertTrue("Expected bundled AS-Norm cohort asset at ${assetFile.absolutePath}", assetFile.isFile)
        val bank = assetFile.inputStream().use { AsNormCohort.parseBinary(it) }
        assertEquals(256, bank.count)
        assertEquals(OnnxPillEmbedder.ENSEMBLE_DIM, bank.dim)

        // Check first and last cohort vectors are unit-normalized.
        for (row in listOf(0, 127, 255)) {
            var normSq = 0.0
            val base = row * bank.dim
            for (j in 0 until bank.dim) {
                val v = bank.flatVectors[base + j].toDouble()
                normSq += v * v
            }
            assertEquals(1.0, normSq, 1e-3)
        }

        // Synthetic cohort test: an impostor near cohort centroid gets much lower Z than an orthogonal distinctive match.
        val dim = 16
        val cohortVecs = (0 until 12).map { idx ->
            FloatArray(dim) { d ->
                when {
                    d == 0 -> 0.85f
                    d == (idx % 6) + 1 -> 0.52f
                    else -> 0f
                }
            }
        }
        val syntheticBank = AsNormCohort.fromVectors(cohortVecs, topK = 6)
        val genericQuery = FloatArray(dim) { if (it == 0) 0.90f else if (it == 1) 0.43f else 0f }
        val distinctiveQuery = FloatArray(dim) { if (it == 14) 1f else 0f }
        val genericStats = syntheticBank.computeStats(genericQuery)!!
        val distinctStats = syntheticBank.computeStats(distinctiveQuery)!!

        val zGeneric = syntheticBank.symmetricZScore(0.65f, genericStats, genericStats)
        val zDistinct = syntheticBank.symmetricZScore(0.65f, distinctStats, distinctStats)
        assertTrue("Expected distinctive Z ($zDistinct) >> generic look-alike Z ($zGeneric)", zDistinct > zGeneric + 5f)
    }

    @Test
    fun decideMatchEnforcesAsNormZScoreGateForMultiAndSinglePillCabinets() {
        val met = med("1", "Metformin")
        val aml = med("2", "Amlodipine")

        // Generic look-alike impostor clears raw similarity (0.58) & margin (0.12), but low AS-Norm Z (< 3.0) -> NO_MATCH.
        val lowZImpostor = candidate(met, sim = 0.58f, colorSim = 0.90f).copy(asNormZScore = 2.4f)
        val rejected = PillMatcher.decideMatch(
            candidates = listOf(lowZImpostor, candidate(aml, sim = 0.44f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.NO_MATCH, rejected.status)

        // Borderline Z (3.6 < 4.2) -> UNCERTAIN instead of false auto-match.
        val borderline = candidate(met, sim = 0.58f, colorSim = 0.90f).copy(asNormZScore = 3.6f)
        val uncertain = PillMatcher.decideMatch(
            candidates = listOf(borderline, candidate(aml, sim = 0.44f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.UNCERTAIN, uncertain.status)

        // Strong genuine Z (5.1 >= 4.2) -> MATCH!
        val genuine = candidate(met, sim = 0.58f, colorSim = 0.90f).copy(asNormZScore = 5.1f)
        val confirmed = PillMatcher.decideMatch(
            candidates = listOf(genuine, candidate(aml, sim = 0.44f)),
            usedNeuralModel = true,
        )
        assertEquals(MatchStatus.MATCH, confirmed.status)
        assertEquals(met, confirmed.matchedMedicine)

        // Single-pill cabinet requires stricter Z >= 4.5.
        val singleBorderline = candidate(met, sim = 0.62f, colorSim = 0.90f).copy(asNormZScore = 4.2f)
        assertEquals(
            MatchStatus.UNCERTAIN,
            PillMatcher.decideMatch(listOf(singleBorderline), usedNeuralModel = true).status,
        )
        val singleConfirmed = candidate(met, sim = 0.62f, colorSim = 0.90f).copy(asNormZScore = 5.0f)
        assertEquals(
            MatchStatus.MATCH,
            PillMatcher.decideMatch(listOf(singleConfirmed), usedNeuralModel = true).status,
        )
    }

    @Test
    fun imprintMatcherRejectsConflictingStrengthsSharingManufacturerPrefixAndSubstrings() {
        // Different strengths sharing manufacturer code must NEVER match!
        assertTrue(!PillMatcher.imprintsMatch("APO 500", "APO 10"))
        assertTrue(!PillMatcher.imprintsMatch("PD 155", "PD 156"))
        // Substring digits ("50" inside "500", "10" inside "100") must NEVER match!
        assertTrue(!PillMatcher.imprintsMatch("50", "500"))
        assertTrue(!PillMatcher.imprintsMatch("M50", "M500"))
        // Lone manufacturer prefix must NOT grant a +0.10 match bonus against a strength-coded imprint!
        assertTrue(!PillMatcher.imprintsMatch("APO", "APO 500"))
        assertTrue(!PillMatcher.imprintsMatch("PFIZER", "PFIZER 100"))

        // True matches (exact, compact, reordered 2-line score stamp, or dosage number on one line) still work!
        assertTrue(PillMatcher.imprintsMatch("APO 500", "APO 500"))
        assertTrue(PillMatcher.imprintsMatch("APO 500", "APO500"))
        assertTrue(PillMatcher.imprintsMatch("500 APO", "APO 500"))
        assertTrue(PillMatcher.imprintsMatch("500", "APO 500"))

        // Conflicting dosage on same manufacturer gets penalized, whereas brand-only partial stays neutral.
        val sameStrength = PillMatcher.combineNeuralScore(0.70f, 0.90f, 0.90f, "PD 155", "PD 155")
        val wrongStrength = PillMatcher.combineNeuralScore(0.70f, 0.90f, 0.90f, "PD 155", "PD 156")
        val brandOnly = PillMatcher.combineNeuralScore(0.70f, 0.90f, 0.90f, "PFIZER", "PFIZER 100")
        val noImprint = PillMatcher.combineNeuralScore(0.70f, 0.90f, 0.90f, "", "")
        assertTrue("Expected PD 155 vs PD 156 ($wrongStrength) < baseline ($noImprint)", wrongStrength < noImprint - 0.10f)
        assertTrue("Expected PD 155 match ($sameStrength) > wrong strength ($wrongStrength) by >0.20", sameStrength - wrongStrength > 0.20f)
        assertEquals(noImprint, brandOnly, 1e-4f)
    }

    @Test
    fun multiPillComponentExtractionAndSpotlightSummaryHandleFourSeparatedPills() {
        val size = 224
        val mask = BooleanArray(size * size)
        // Draw 4 separated circular pills in the 4 quadrants of a 224x224 segmenter mask.
        val centers = listOf(56 to 56, 168 to 56, 56 to 168, 168 to 168)
        val radius = 20
        for ((cx, cy) in centers) {
            for (y in (cy - radius)..(cy + radius)) {
                for (x in (cx - radius)..(cx + radius)) {
                    val dx = x - cx
                    val dy = y - cy
                    if (dx * dx + dy * dy <= radius * radius) {
                        mask[y * size + x] = true
                    }
                }
            }
        }
        val boxes = PillMatcher.findAllPillComponents(
            mask = mask,
            workW = size,
            workH = size,
            minFillRatio = 0.24f,
            minAreaRatio = 0.007f,
            maxComponents = 5,
        )
        assertEquals(4, boxes.size)

        assertEquals("Top left", PillMatcher.positionLabelFor(0.25f, 0.25f))
        assertEquals("Center", PillMatcher.positionLabelFor(0.50f, 0.50f))
        assertEquals("Bottom right", PillMatcher.positionLabelFor(0.75f, 0.75f))

        val met = med("1", "Metformin")
        val aml = med("2", "Amlodipine")
        val findings = listOf(
            DetectedPillFinding(0.15f, 0.15f, 0.35f, 0.35f, "Top left", MatchStatus.MATCH, met, candidate(met, 0.85f), 0.85f),
            DetectedPillFinding(0.65f, 0.15f, 0.85f, 0.35f, "Top right", MatchStatus.UNCERTAIN, null, candidate(aml, 0.52f), 0.52f),
            DetectedPillFinding(0.15f, 0.65f, 0.35f, 0.85f, "Bottom left", MatchStatus.NO_MATCH, null, null, 0.30f),
        )
        val (status, primary, summary) = PillMatcher.summarizeMultiPillFindings(findings)
        assertEquals(MatchStatus.MATCH, status)
        assertEquals(met, primary)
        assertTrue(summary.contains("Metformin (top left)"))
        assertTrue(summary.contains("2 pills looked unclear"))
    }
}
