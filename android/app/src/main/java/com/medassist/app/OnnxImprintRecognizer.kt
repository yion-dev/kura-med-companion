package com.medassist.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dedicated on-device debossed/printed pill imprint recognizer (~3.89 MB FP16-weights ONNX).
 *
 * Uses PP-OCRv4 English Mobile CTC recognition (`pill_imprint_ocr_v4.onnx`, 48x128 strips, ~28 ms bs4)
 * with PCA horizontal alignment, 5x5 local relief enhancement, and 3-band strip extraction
 * (center, top-half, bottom-half) to read both single-line ("C20", "SOLVAY") and two-line
 * split-score ("APO" / "500", "PD" / "156") pill imprints offline.
 */
object OnnxImprintRecognizer {
    private const val TAG = "OnnxImprintRecognizer"
    private const val MODEL_ASSET = "pill_imprint_ocr_v4.onnx"
    private const val DICT_ASSET = "en_dict.txt"
    private const val STRIP_H = 48
    private const val STRIP_W = 128
    private const val MIN_MID_CONF = 0.76f
    private const val MIN_HALF_CONF = 0.78f
    private const val MIN_SINGLE_HALF_CONF = 0.80f

    data class DecodedStrip(
        val text: String,
        val confidence: Float,
    )

    @Volatile
    private var env: OrtEnvironment? = null

    @Volatile
    private var session: OrtSession? = null

    @Volatile
    private var inputName: String = "x"

    @Volatile
    private var charset: List<String> = emptyList()

    @Volatile
    private var loadAttempted = false

    val isAvailable: Boolean
        get() = session != null && charset.isNotEmpty()

    @Synchronized
    private fun ensureSession(context: Context): Pair<OrtEnvironment, OrtSession>? {
        val existingEnv = env
        val existingSession = session
        if (existingEnv != null && existingSession != null && charset.isNotEmpty()) {
            return existingEnv to existingSession
        }
        if (loadAttempted) return null
        loadAttempted = true

        return runCatching {
            val dictLines = context.applicationContext.assets.open(DICT_ASSET).bufferedReader(Charsets.UTF_8).use {
                it.readLines().map { line -> line.trimEnd('\r', '\n') }
            }
            // CTC charset: index 0 = blank, 1..N = dictionary chars, final index = space.
            val loadedCharset = ArrayList<String>(dictLines.size + 2).apply {
                add("")
                addAll(dictLines)
                add(" ")
            }
            val ortEnv = OrtEnvironment.getEnvironment()
            val modelBytes = context.applicationContext.assets.open(MODEL_ASSET).use { it.readBytes() }
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(threads)
                try {
                    addXnnpack(mapOf("intra_op_num_threads" to threads.toString()))
                } catch (_: Throwable) {
                }
            }
            val ortSession = ortEnv.createSession(modelBytes, opts)
            inputName = ortSession.inputNames.firstOrNull() ?: "x"
            charset = loadedCharset
            env = ortEnv
            session = ortSession
            ortEnv to ortSession
        }.onFailure { err ->
            Log.w(TAG, "Optional $MODEL_ASSET not loaded; using ML Kit imprint OCR only.", err)
        }.getOrNull()
    }

    fun warmUp(context: Context): Boolean = ensureSession(context) != null

    /**
     * Recognizes a debossed or printed pill imprint from a cropped pill bitmap.
     * Uses fast 2-orientation (0/180 deg) batching for PCA-aligned oval/oblong pills, and
     * 4-cardinal + optional 4-diagonal fallback for round tablets.
     */
    fun recognize(
        context: Context,
        croppedPill: Bitmap,
        aspectRatio: Float = 1f,
        majorAxisDeg: Float = 0f,
    ): String {
        val (ortEnv, ortSession) = ensureSession(context) ?: return ""
        val scaled = if (croppedPill.width != 224 || croppedPill.height != 224) {
            Bitmap.createScaledBitmap(croppedPill, 224, 224, true)
        } else {
            croppedPill
        }
        val derotDeg = PillMatcher.computeOcrDerotationDeg(aspectRatio, majorAxisDeg)
        val aligned = if (derotDeg != 0f) rotateCentered(scaled, derotDeg) else scaled
        val enhanced = enhanceReliefForCtc(aligned)

        return try {
            val primaryAngles = if (aspectRatio < 0.78f) {
                floatArrayOf(0f, 180f)
            } else {
                floatArrayOf(0f, 180f, 90f, 270f)
            }
            var best = evaluateAngles(ortEnv, ortSession, enhanced, primaryAngles)
            // For round pills without a confident cardinal hit, check 45/135/225/315 deg diagonals.
            if (aspectRatio >= 0.78f && best.text.length < 3) {
                val diagBest = evaluateAngles(ortEnv, ortSession, enhanced, floatArrayOf(45f, 225f, 135f, 315f))
                if (diagBest.confidence > best.confidence) {
                    best = diagBest
                }
            }
            PillMatcher.normalizeImprint(best.text)
        } catch (err: Throwable) {
            Log.w(TAG, "ONNX imprint OCR failed", err)
            ""
        } finally {
            enhanced.recycle()
            if (aligned !== scaled && aligned !== croppedPill) aligned.recycle()
            if (scaled !== croppedPill) scaled.recycle()
        }
    }

    private fun evaluateAngles(
        ortEnv: OrtEnvironment,
        ortSession: OrtSession,
        enhanced: Bitmap,
        angles: FloatArray,
    ): DecodedStrip {
        val strips = ArrayList<Bitmap>(angles.size * 3)
        val bands = ArrayList<Pair<Float, String>>(angles.size * 3)
        try {
            for (deg in angles) {
                val rot = if (deg == 0f) enhanced else rotateCentered(enhanced, deg)
                val rw = rot.width
                val rh = rot.height
                strips.add(cropStrip(rot, 0.06f, 0.22f, 0.94f, 0.78f, rw, rh))
                bands.add(deg to "mid")
                strips.add(cropStrip(rot, 0.10f, 0.10f, 0.90f, 0.52f, rw, rh))
                bands.add(deg to "top")
                strips.add(cropStrip(rot, 0.10f, 0.48f, 0.90f, 0.90f, rw, rh))
                bands.add(deg to "bot")
                if (rot !== enhanced) rot.recycle()
            }
            val decoded = runBatch(ortEnv, ortSession, strips)
            return selectBestImprint(bands, decoded)
        } finally {
            strips.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun cropStrip(
        src: Bitmap,
        leftFrac: Float,
        topFrac: Float,
        rightFrac: Float,
        bottomFrac: Float,
        w: Int,
        h: Int,
    ): Bitmap {
        val x0 = (w * leftFrac).roundToInt().coerceIn(0, w - 2)
        val y0 = (h * topFrac).roundToInt().coerceIn(0, h - 2)
        val cw = ((w * rightFrac).roundToInt() - x0).coerceIn(2, w - x0)
        val ch = ((h * bottomFrac).roundToInt() - y0).coerceIn(2, h - y0)
        return Bitmap.createBitmap(src, x0, y0, cw, ch)
    }

    private fun runBatch(
        ortEnv: OrtEnvironment,
        ortSession: OrtSession,
        strips: List<Bitmap>,
    ): List<DecodedStrip> {
        val bs = strips.size
        if (bs == 0) return emptyList()
        val planeSize = STRIP_H * STRIP_W
        val buf = FloatBuffer.allocate(bs * 3 * planeSize)
        val pixels = IntArray(planeSize)
        val padCanvasBmp = Bitmap.createBitmap(STRIP_W, STRIP_H, Bitmap.Config.ARGB_8888)
        val padCanvas = Canvas(padCanvasBmp)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        try {
            for (b in 0 until bs) {
                val strip = strips[b]
                val nw = (STRIP_H.toFloat() * strip.width / max(1, strip.height)).roundToInt().coerceIn(24, STRIP_W)
                val resized = Bitmap.createScaledBitmap(strip, nw, STRIP_H, true)
                padCanvas.drawColor(0xFF808080.toInt())
                padCanvas.drawBitmap(resized, ((STRIP_W - nw) / 2f), 0f, paint)
                resized.recycle()
                padCanvasBmp.getPixels(pixels, 0, STRIP_W, 0, 0, STRIP_W, STRIP_H)
                val baseOffset = b * 3 * planeSize
                for (i in 0 until planeSize) {
                    val c = pixels[i]
                    val r = (((c shr 16) and 0xFF) / 255f - 0.5f) / 0.5f
                    val g = (((c shr 8) and 0xFF) / 255f - 0.5f) / 0.5f
                    val bl = ((c and 0xFF) / 255f - 0.5f) / 0.5f
                    buf.put(baseOffset + i, r)
                    buf.put(baseOffset + planeSize + i, g)
                    buf.put(baseOffset + 2 * planeSize + i, bl)
                }
            }
        } finally {
            padCanvasBmp.recycle()
        }

        buf.rewind()
        val shape = longArrayOf(bs.toLong(), 3L, STRIP_H.toLong(), STRIP_W.toLong())
        val activeCharset = charset
        return OnnxTensor.createTensor(ortEnv, buf, shape).use { inputTensor ->
            ortSession.run(mapOf(inputName to inputTensor)).use { results ->
                @Suppress("UNCHECKED_CAST")
                val out = results[0].value as Array<Array<FloatArray>>
                out.map { timeSeq -> decodeCtcSequence(timeSeq, activeCharset) }
            }
        }
    }

    /**
     * Pure CTC greedy decoder (blank = index 0, collapses consecutive duplicates, keeps uppercase A-Z/0-9).
     */
    internal fun decodeCtcSequence(
        probs: Array<FloatArray>,
        dict: List<String>,
    ): DecodedStrip {
        val sb = StringBuilder()
        var confSum = 0f
        var charCount = 0
        var prevIdx = -1
        for (step in probs) {
            var bestIdx = 0
            var bestVal = step.firstOrNull() ?: 0f
            for (c in 1 until step.size) {
                if (step[c] > bestVal) {
                    bestVal = step[c]
                    bestIdx = c
                }
            }
            if (bestIdx != 0 && bestIdx != prevIdx && bestIdx < dict.size) {
                val token = dict[bestIdx]
                if (token.length == 1 && token[0].isLetterOrDigit()) {
                    sb.append(token[0].uppercaseChar())
                    confSum += bestVal
                    charCount++
                }
            }
            prevIdx = bestIdx
        }
        val avgConf = if (charCount > 0) confSum / charCount else 0f
        return DecodedStrip(sb.toString(), avgConf)
    }

    /**
     * Merges confident two-line (top + bottom) stamps per orientation and selects the highest-scoring
     * candidate across all tested orientations while rejecting low-confidence noise on blank pills.
     */
    internal fun selectBestImprint(
        bands: List<Pair<Float, String>>,
        decoded: List<DecodedStrip>,
    ): DecodedStrip {
        val byAngle = LinkedHashMap<Float, MutableMap<String, DecodedStrip>>()
        for (i in bands.indices) {
            if (i >= decoded.size) break
            val (ang, name) = bands[i]
            byAngle.getOrPut(ang) { mutableMapOf() }[name] = decoded[i]
        }

        var bestText = ""
        var bestScore = 0f
        for ((_, map) in byAngle) {
            val mid = map["mid"]
            val top = map["top"]
            val bot = map["bot"]
            val candidates = ArrayList<DecodedStrip>(3)
            if (mid != null && mid.text.length >= 2 && mid.confidence >= MIN_MID_CONF) {
                candidates.add(mid)
            }
            if (top != null && bot != null &&
                top.text.length >= 2 && top.confidence >= MIN_HALF_CONF &&
                bot.text.length >= 2 && bot.confidence >= MIN_HALF_CONF &&
                top.text != bot.text
            ) {
                candidates.add(DecodedStrip("${top.text} ${bot.text}", 0.5f * (top.confidence + bot.confidence) + 0.05f))
            } else {
                if (top != null && top.text.length >= 2 && top.confidence >= MIN_SINGLE_HALF_CONF) {
                    candidates.add(top)
                }
                if (bot != null && bot.text.length >= 2 && bot.confidence >= MIN_SINGLE_HALF_CONF) {
                    candidates.add(bot)
                }
            }
            for (cand in candidates) {
                val compactLen = cand.text.count { it.isLetterOrDigit() }
                val score = cand.confidence * (1f + 0.08f * min(compactLen, 7))
                if (score > bestScore) {
                    bestScore = score
                    bestText = cand.text
                }
            }
        }
        return DecodedStrip(bestText, bestScore)
    }

    private fun rotateCentered(src: Bitmap, degreesCw: Float): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF808080.toInt())
        val m = Matrix().apply { postRotate(degreesCw, w / 2f, h / 2f) }
        canvas.drawBitmap(src, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /**
     * Percentile-stretched grayscale + 3x3/5x5 local relief filter to pop faint debossed letters
     * on monochrome white/beige tablets without distorting stroke geometry.
     */
    private fun enhanceReliefForCtc(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(pixels.size)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val c = pixels[i]
            val y = ((77 * ((c shr 16) and 0xFF) + 150 * ((c shr 8) and 0xFF) + 29 * (c and 0xFF)) shr 8).coerceIn(0, 255)
            luma[i] = y
            hist[y]++
        }
        val cut = (pixels.size * 0.02f).roundToInt()
        var lo = 0
        var acc = 0
        while (lo < 255 && acc < cut) {
            acc += hist[lo++]
        }
        var hi = 255
        acc = 0
        while (hi > lo + 1 && acc < cut) {
            acc += hist[hi--]
        }
        val span = max(1, hi - lo)
        val stretched = IntArray(pixels.size) { ((luma[it] - lo) * 255 / span).coerceIn(0, 255) }

        val out = IntArray(pixels.size)
        for (y in 0 until h) {
            val row = y * w
            val yU1 = max(0, y - 1) * w
            val yD1 = min(h - 1, y + 1) * w
            val yU2 = max(0, y - 2) * w
            val yD2 = min(h - 1, y + 2) * w
            for (x in 0 until w) {
                val xL1 = max(0, x - 1)
                val xR1 = min(w - 1, x + 1)
                val xL2 = max(0, x - 2)
                val xR2 = min(w - 1, x + 2)
                val c = stretched[row + x]
                val avg3 = (
                    stretched[yU1 + xL1] + stretched[yU1 + x] + stretched[yU1 + xR1] +
                        stretched[row + xL1] + c + stretched[row + xR1] +
                        stretched[yD1 + xL1] + stretched[yD1 + x] + stretched[yD1 + xR1]
                    ) / 9f
                val avg5 = (
                    stretched[yU2 + xL2] + stretched[yU2 + x] + stretched[yU2 + xR2] +
                        stretched[row + xL2] + c + stretched[row + xR2] +
                        stretched[yD2 + xL2] + stretched[yD2 + x] + stretched[yD2 + xR2]
                    ) / 9f
                val v = (c + 0.55f * (c - avg3) + 0.85f * (c - avg5)).roundToInt().coerceIn(0, 255)
                out[row + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }
}
