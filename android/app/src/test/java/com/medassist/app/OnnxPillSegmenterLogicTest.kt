package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class OnnxPillSegmenterLogicTest {

    @Test
    fun selectsCenteredPillOverCornerDistractor() {
        val size = 160
        val probs = FloatArray(size * size)
        // Target round pill centered at (80, 80), radius 24
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (hypot((x - 80).toDouble(), (y - 80).toDouble()) <= 24.0) {
                    probs[y * size + x] = 0.95f
                }
                // Edge distractor pill at top-left corner (18, 18), radius 16
                if (hypot((x - 18).toDouble(), (y - 18).toDouble()) <= 16.0) {
                    probs[y * size + x] = 0.95f
                }
            }
        }

        val result = PillMatcher.extractNeuralPillComponent(probs, size, origW = 320, origH = 320)
        assertNotNull("Expected centered pill component to be found", result)
        val (bbox, aspect) = result!!
        val cx = (bbox[0] + bbox[2]) / 2
        val cy = (bbox[1] + bbox[3]) / 2
        assertTrue("Expected centered pill (~80,80), got ($cx,$cy)", cx in 75..85 && cy in 75..85)
        assertTrue("Expected round pill aspect >= 0.90, got $aspect", aspect >= 0.90f)
    }

    @Test
    fun preservesTrueAspectRatioOnNonSquareImage() {
        val size = 160
        val probs = FloatArray(size * size)
        // Original image is 640x320 (2:1). A geometrically round circle of radius 64px in original space
        // appears squashed horizontally in 160x160 mask space: rx = 16, ry = 32.
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dx = (x - 80) / 16.0
                val dy = (y - 80) / 32.0
                if (dx * dx + dy * dy <= 1.0) {
                    probs[y * size + x] = 0.92f
                }
            }
        }

        val result = PillMatcher.extractNeuralPillComponent(probs, size, origW = 640, origH = 320)
        assertNotNull(result)
        val (_, aspect) = result!!
        assertTrue("Expected true round aspect >= 0.92 after scaling, got $aspect", aspect >= 0.92f)
    }

    @Test
    fun detectsOblongCapsuleAspectRatio() {
        val size = 160
        val probs = FloatArray(size * size)
        // Oblong capsule centered at (80, 80): rx=36, ry=14 -> aspect ~0.39
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dx = (x - 80) / 36.0
                val dy = (y - 80) / 14.0
                if (dx * dx + dy * dy <= 1.0) {
                    probs[y * size + x] = 0.90f
                }
            }
        }

        val result = PillMatcher.extractNeuralPillComponent(probs, size, origW = 400, origH = 400)
        assertNotNull(result)
        val (_, aspect) = result!!
        assertTrue("Expected oblong aspect in 0.30..0.50, got $aspect", aspect in 0.30f..0.50f)
    }

    @Test
    fun emptyOrLowConfidenceMaskReturnsNullForSafeFallback() {
        val size = 160
        val lowProbs = FloatArray(size * size) { 0.15f }
        assertNull(PillMatcher.extractNeuralPillComponent(lowProbs, size, origW = 320, origH = 320))
        assertEquals(14, PillMatcher.CURRENT_FEATURE_VERSION)
    }

    @Test
    fun detectsDiagonalCapsulePcaAngleAndOcrDerotation() {
        val size = 160
        // Capsule tilted +38 deg clockwise (down-right) in image coordinates (x right, y down)
        val trueDeg = 38.0
        val rad = Math.toRadians(trueDeg)
        val probs = FloatArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dx = x - 80.0
                val dy = y - 80.0
                val xr = dx * cos(rad) + dy * sin(rad)
                val yr = -dx * sin(rad) + dy * cos(rad)
                if ((xr / 38.0) * (xr / 38.0) + (yr / 13.0) * (yr / 13.0) <= 1.0) {
                    probs[y * size + x] = 0.94f
                }
            }
        }

        val orient = PillMatcher.extractNeuralPillOrientation(probs, size, origW = 400, origH = 400)
        assertNotNull("Expected tilted capsule orientation", orient)
        val (aspect, angleDeg) = orient!!
        assertTrue("Expected oblong aspect in 0.28..0.44, got $aspect", aspect in 0.28f..0.44f)
        assertTrue("Expected PCA angle ~+38 deg, got $angleDeg", abs(angleDeg - 38f) < 3.0f)

        // Android Canvas.rotate uses clockwise-positive degrees -> derotation must be ~-38 deg (CCW).
        val derot = PillMatcher.computeOcrDerotationDeg(aspect, angleDeg)
        assertTrue("Expected CCW OCR derotation ~-38 deg, got $derot", abs(derot + 38f) < 3.0f)
    }

    @Test
    fun skipsOcrDerotationForRoundOrAlreadyCardinalPills() {
        // Round tablet: never derotate
        assertEquals(0f, PillMatcher.computeOcrDerotationDeg(aspectRatio = 0.90f, majorAxisDeg = 42f), 0.001f)
        // Oblong already horizontal (~5 deg) or vertical (~85 deg): lossless 0/90/180/270 suffices
        assertEquals(0f, PillMatcher.computeOcrDerotationDeg(aspectRatio = 0.45f, majorAxisDeg = 5f), 0.001f)
        assertEquals(0f, PillMatcher.computeOcrDerotationDeg(aspectRatio = 0.45f, majorAxisDeg = -85f), 0.001f)
        // Diagonal oblong at -42 deg (up-right): rotate +42 deg CW to horizontal
        assertEquals(42f, PillMatcher.computeOcrDerotationDeg(aspectRatio = 0.45f, majorAxisDeg = -42f), 0.001f)
    }

    @Test
    fun segmenterV2224pxAssetExistsAndHandlesSmallPillWithBilinearSampling() {
        val assetFile = java.io.File("src/main/assets/pill_segmenter_224.onnx")
        assertTrue("Expected bundled Segmenter v2 ONNX at ${assetFile.absolutePath}", assetFile.isFile)
        assertTrue("Expected FP16w asset < 2.5 MB, got ${assetFile.length()}", assetFile.length() in 1_000_000L..2_500_000L)

        // Small real-distance pill (radius 18px in 224x224 = ~2.0% area)
        val size = 224
        val probs = FloatArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (hypot((x - 112).toDouble(), (y - 112).toDouble()) <= 18.0) {
                    probs[y * size + x] = 0.96f
                }
            }
        }
        val result = PillMatcher.extractNeuralPillComponent(probs, size, origW = 800, origH = 800)
        assertNotNull("Expected small 224px pill to be detected", result)
        val (_, aspect) = result!!
        assertTrue("Expected round small pill aspect >= 0.90, got $aspect", aspect >= 0.90f)

        // Bilinear sampling smoothly interpolates across a 0 -> 1 step edge
        val edgeGrid = floatArrayOf(0f, 1f, 0f, 1f)
        assertEquals(0.5f, PillMatcher.sampleBilinearProb(edgeGrid, 2, 0.5f, 0.5f), 1e-4f)
        assertEquals(0.25f, PillMatcher.sampleBilinearProb(edgeGrid, 2, 0.25f, 0.5f), 1e-4f)
    }
}
