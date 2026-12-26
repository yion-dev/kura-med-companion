package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class DualModelEnsembleTest {

    private fun unitVec(dim: Int, hotIndexA: Int, weightA: Float, hotIndexB: Int = 0, weightB: Float = 0f): FloatArray {
        val v = FloatArray(dim)
        v[hotIndexA] = weightA
        if (weightB != 0f) v[hotIndexB] += weightB
        var sumSq = 0.0
        for (x in v) sumSq += x * x
        val norm = sqrt(sumSq).toFloat()
        for (i in v.indices) v[i] /= norm
        return v
    }

    @Test
    fun fused1472DotProductMatchesExact65_35EnsembleCosine() {
        val p1 = unitVec(OnnxPillEmbedder.PRIMARY_DIM, 0, 1f)
        val p2 = unitVec(OnnxPillEmbedder.PRIMARY_DIM, 0, 0.8f, 1, 0.6f) // cos(p1, p2) = 0.80
        val s1 = unitVec(OnnxPillEmbedder.SECONDARY_DIM, 0, 1f)
        val s2 = unitVec(OnnxPillEmbedder.SECONDARY_DIM, 0, 0.5f, 1, sqrt(0.75).toFloat()) // cos(s1, s2) = 0.50

        val e1 = OnnxPillEmbedder.fuseEnsembleEmbeddings(p1, s1)
        val e2 = OnnxPillEmbedder.fuseEnsembleEmbeddings(p2, s2)
        assertEquals(OnnxPillEmbedder.ENSEMBLE_DIM, e1.size)
        assertEquals(OnnxPillEmbedder.ENSEMBLE_DIM, e2.size)

        val sim = PillMatcher.compatibleNeuralSimilarity(e1, e2.toList())
        assertNotNull(sim)
        val expected = OnnxPillEmbedder.PRIMARY_WEIGHT * 0.80f + OnnxPillEmbedder.SECONDARY_WEIGHT * 0.50f
        assertEquals(expected, sim!!, 1e-4f)
    }

    @Test
    fun fast960LiveHoverMatches1472EnrolledEnsembleUsingPrimarySlice() {
        val pEnrolled = unitVec(OnnxPillEmbedder.PRIMARY_DIM, 10, 1f)
        val sEnrolled = unitVec(OnnxPillEmbedder.SECONDARY_DIM, 5, 1f)
        val enrolled1472 = OnnxPillEmbedder.fuseEnsembleEmbeddings(pEnrolled, sEnrolled).toList()

        val liveQuery960 = unitVec(OnnxPillEmbedder.PRIMARY_DIM, 10, 0.6f, 11, 0.8f) // cos = 0.60
        val sim = PillMatcher.compatibleNeuralSimilarity(liveQuery960, enrolled1472)
        assertNotNull(sim)
        assertEquals(0.60f, sim!!, 1e-4f)
    }

    @Test
    fun shutter1472FusesCleanlyWith960LiveBurstEma() {
        val pShutter = unitVec(OnnxPillEmbedder.PRIMARY_DIM, 0, 1f)
        val sShutter = unitVec(OnnxPillEmbedder.SECONDARY_DIM, 0, 1f)
        val shutter1472 = OnnxPillEmbedder.fuseEnsembleEmbeddings(pShutter, sShutter)

        val live960 = unitVec(OnnxPillEmbedder.PRIMARY_DIM, 0, 1f)
        val liveBurst = PillMatcher.LiveFeatureAccumulator(
            neural = live960,
            color = FloatArray(144) { if (it == 0) 1f else 0f },
            radial = FloatArray(16) { if (it == 0) 1f else 0f },
            aspect = 0.90f,
            frames = 3,
        )

        val fused = PillMatcher.fuseShutterWithLiveBurst(
            shutterNeural = shutter1472,
            shutterColor = FloatArray(144) { if (it == 0) 1f else 0f },
            shutterRadial = FloatArray(16) { if (it == 0) 1f else 0f },
            shutterAspect = 0.92f,
            liveBurst = liveBurst,
        )
        assertEquals(OnnxPillEmbedder.ENSEMBLE_DIM, fused.neural.size)
        assertEquals(4, fused.frames)
        val selfSim = PillMatcher.compatibleNeuralSimilarity(fused.neural, shutter1472.toList())
        assertTrue("Expected near-1.0 self similarity after identical live burst fusion, got $selfSim", (selfSim ?: 0f) > 0.999f)
    }
}
