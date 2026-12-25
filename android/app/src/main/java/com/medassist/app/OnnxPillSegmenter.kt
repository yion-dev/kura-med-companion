package com.medassist.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.nio.FloatBuffer

/**
 * Tiny (~3.36 MB FP32, ~2.3 ms CPU) on-device neural pill segmenter powered by ONNX Runtime.
 *
 * Replaces heuristic CIE Lab border-distance + Sobel cropping on difficult real-phone surfaces
 * (bare palm holds, white tablets on white counters, patterned tablecloths, multi-pill scenes).
 * Takes any RGB bitmap, resizes to 160x160 with ImageNet normalization, and returns a flat
 * 160x160 foreground probability map in [0f, 1f].
 */
object OnnxPillSegmenter {
    private const val TAG = "OnnxPillSegmenter"
    private const val MODEL_ASSET = "pill_segmenter_160.onnx"
    private const val INPUT_NAME = "image"
    const val INPUT_SIZE = 160

    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    private class ScratchBuffers {
        val planeSize: Int = INPUT_SIZE * INPUT_SIZE
        val pixels: IntArray = IntArray(planeSize)
        val inputBuffer: FloatBuffer = FloatBuffer.allocate(3 * planeSize)
    }

    private val scratchHolder = ThreadLocal<ScratchBuffers>()

    @Volatile
    private var env: OrtEnvironment? = null

    @Volatile
    private var session: OrtSession? = null

    @Volatile
    private var loadAttempted = false

    val isAvailable: Boolean
        get() = session != null

    private fun scratch(): ScratchBuffers {
        return scratchHolder.get() ?: ScratchBuffers().also { scratchHolder.set(it) }
    }

    @Synchronized
    private fun ensureSession(context: Context): Pair<OrtEnvironment, OrtSession>? {
        val existingEnv = env
        val existingSession = session
        if (existingEnv != null && existingSession != null) {
            return existingEnv to existingSession
        }
        if (loadAttempted) return null
        loadAttempted = true

        return runCatching {
            val ortEnv = OrtEnvironment.getEnvironment()
            val modelBytes = context.applicationContext.assets.open(MODEL_ASSET).use { it.readBytes() }
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(2)
                try {
                    addXnnpack(mapOf("intra_op_num_threads" to "2"))
                } catch (_: Throwable) {
                    // Fall back cleanly to default CPU EP if XNNPACK is unavailable on this ABI.
                }
            }
            val ortSession = ortEnv.createSession(modelBytes, opts)
            env = ortEnv
            session = ortSession
            ortEnv to ortSession
        }.onFailure { err ->
            Log.e(TAG, "Failed to load $MODEL_ASSET from assets; falling back to Lab+Sobel cropper.", err)
        }.getOrNull()
    }

    /**
     * Warm up the ONNX segmenter session off the main thread so live CameraX frames use it immediately.
     */
    fun warmUp(context: Context): Boolean = ensureSession(context) != null

    /**
     * Run neural pill segmentation if the session is already warmed up (non-blocking for live CameraX).
     */
    fun segmentIfReady(bitmap: Bitmap): FloatArray? {
        val ortEnv = env ?: return null
        val ortSession = session ?: return null
        return runInference(ortEnv, ortSession, bitmap)
    }

    /**
     * Ensure the segmenter is loaded and compute a 160x160 foreground pill probability map in [0f, 1f].
     */
    fun segment(context: Context, bitmap: Bitmap): FloatArray? {
        val (ortEnv, ortSession) = ensureSession(context) ?: return null
        return runInference(ortEnv, ortSession, bitmap)
    }

    private fun runInference(
        ortEnv: OrtEnvironment,
        ortSession: OrtSession,
        bitmap: Bitmap,
    ): FloatArray? {
        val scaled = if (bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        }
        val buf = scratch()
        scaled.getPixels(buf.pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (scaled !== bitmap) {
            scaled.recycle()
        }

        val plane = buf.planeSize
        val dst = buf.inputBuffer
        for (i in 0 until plane) {
            val c = buf.pixels[i]
            val r = ((c shr 16) and 0xFF) / 255f
            val g = ((c shr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            dst.put(i, (r - MEAN[0]) / STD[0])
            dst.put(plane + i, (g - MEAN[1]) / STD[1])
            dst.put(2 * plane + i, (b - MEAN[2]) / STD[2])
        }
        dst.rewind()

        val shape = longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        return runCatching {
            OnnxTensor.createTensor(ortEnv, dst, shape).use { inputTensor ->
                ortSession.run(mapOf(INPUT_NAME to inputTensor)).use { results ->
                    @Suppress("UNCHECKED_CAST")
                    val nested = results[0].value as Array<Array<Array<FloatArray>>>
                    val grid = nested[0][0]
                    val flat = FloatArray(plane)
                    var outIdx = 0
                    for (y in 0 until INPUT_SIZE) {
                        val row = grid[y]
                        for (x in 0 until INPUT_SIZE) {
                            flat[outIdx++] = row[x]
                        }
                    }
                    flat
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Neural pill segmentation inference failed; falling back to heuristic cropper.", err)
        }.getOrNull()
    }
}
