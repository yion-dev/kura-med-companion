package com.medassist.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnnxImprintRecognizerTest {

    @Test
    fun bundledImprintOcrModelAndDictAssetsExistAndHaveExpectedSize() {
        val onnxFile = java.io.File("src/main/assets/pill_imprint_ocr_v4.onnx")
        val dictFile = java.io.File("src/main/assets/en_dict.txt")
        assertTrue("Expected bundled pill_imprint_ocr_v4.onnx", onnxFile.isFile)
        assertTrue("Expected FP16w imprint ONNX in 2.5..5.0 MB, got ${onnxFile.length()}", onnxFile.length() in 2_500_000L..5_000_000L)
        assertTrue("Expected bundled en_dict.txt", dictFile.isFile)
        val lines = dictFile.readLines()
        assertEquals(95, lines.size)
        assertEquals("0", lines[0])
    }

    @Test
    fun ctcGreedyDecoderCollapsesBlanksAndConsecutiveDuplicates() {
        val dict = listOf("", "0", "5", "M", "P", " ")
        // Encodes: blank, M, M, blank, 5, 0, blank, 0 -> "M500"
        fun step(idx: Int, prob: Float): FloatArray = FloatArray(dict.size) { if (it == idx) prob else 0.01f }
        val seq = arrayOf(
            step(0, 0.99f),
            step(3, 0.92f),
            step(3, 0.88f),
            step(0, 0.95f),
            step(2, 0.94f),
            step(1, 0.90f),
            step(0, 0.97f),
            step(1, 0.96f),
        )
        val decoded = OnnxImprintRecognizer.decodeCtcSequence(seq, dict)
        assertEquals("M500", decoded.text)
        assertEquals((0.92f + 0.94f + 0.90f + 0.96f) / 4f, decoded.confidence, 1e-4f)
    }

    @Test
    fun selectBestImprintMergesTwoLineSplitStampAndRejectsLowConfBlankSides() {
        val bands = listOf(
            0f to "mid",
            0f to "top",
            0f to "bot",
            180f to "mid",
            180f to "top",
            180f to "bot",
        )
        val decoded = listOf(
            OnnxImprintRecognizer.DecodedStrip("A", 0.55f),
            OnnxImprintRecognizer.DecodedStrip("APO", 0.91f),
            OnnxImprintRecognizer.DecodedStrip("500", 0.93f),
            OnnxImprintRecognizer.DecodedStrip("", 0f),
            OnnxImprintRecognizer.DecodedStrip("00", 0.42f),
            OnnxImprintRecognizer.DecodedStrip("", 0f),
        )
        val best = OnnxImprintRecognizer.selectBestImprint(bands, decoded)
        assertEquals("APO 500", best.text)
        assertTrue(best.confidence > 1.0f)

        // Blank tablet with noisy low-confidence predictions must return empty string.
        val noisyDecoded = bands.map { OnnxImprintRecognizer.DecodedStrip("II", 0.61f) }
        val blank = OnnxImprintRecognizer.selectBestImprint(bands, noisyDecoded)
        assertEquals("", blank.text)
    }
}
