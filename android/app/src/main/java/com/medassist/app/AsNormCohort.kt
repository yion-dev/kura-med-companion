package com.medassist.app

import android.content.Context
import android.util.Log
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Compact (~369 KB INT8) Adaptive Symmetric Score Normalization (AS-Norm) cohort bank.
 *
 * Stores 256 strictly training-only reference pill embeddings (128 wild CURE + 128 studio ePillID,
 * 1,472-d fused v6 + DINOv2-Small INT8). For any query/reference pair, comparing their raw cosine
 * similarity against each embedding's top-50 hardest reference impostors suppresses generic
 * plain-white-tablet false accepts while raising genuine auto-match rates on both 1-pill and
 * multi-pill cabinets (< 0.5 ms CPU per check).
 */
object AsNormCohort {
    private const val TAG = "AsNormCohort"
    private const val ASSET_NAME = "asnorm_cohort_256.bin"
    private val MAGIC = byteArrayOf('A'.code.toByte(), 'S'.code.toByte(), 'N'.code.toByte(), 'C'.code.toByte())

    const val DEFAULT_TOP_K = 50
    const val MIN_STD = 0.03f

    data class CohortStats(
        val mean: Float,
        val std: Float,
    )

    class Bank internal constructor(
        val count: Int,
        val dim: Int,
        internal val flatVectors: FloatArray,
        val topK: Int = DEFAULT_TOP_K,
    ) {
        /**
         * Computes mean & std of the top-K highest cosine similarities between [embedding] and
         * all cohort reference pills. Returns null if dimensions do not match.
         */
        fun computeStats(embedding: FloatArray): CohortStats? {
            if (count <= 0 || embedding.size != dim) return null
            var normSq = 0.0
            for (v in embedding) normSq += v.toDouble() * v.toDouble()
            if (normSq <= 1e-12) return null
            val invNorm = (1.0 / sqrt(normSq)).toFloat()

            val k = topK.coerceIn(1, count)
            // Keep a tiny sorted top-K buffer (k <= 50) without allocating a full sorted array.
            val top = FloatArray(k) { Float.NEGATIVE_INFINITY }
            var minVal = Float.NEGATIVE_INFINITY
            var minIdx = 0

            for (r in 0 until count) {
                val base = r * dim
                var dot = 0f
                for (j in 0 until dim) {
                    dot += embedding[j] * flatVectors[base + j]
                }
                val sim = dot * invNorm
                if (sim > minVal) {
                    top[minIdx] = sim
                    var nextMin = top[0]
                    var nextMinIdx = 0
                    for (t in 1 until k) {
                        if (top[t] < nextMin) {
                            nextMin = top[t]
                            nextMinIdx = t
                        }
                    }
                    minVal = nextMin
                    minIdx = nextMinIdx
                }
            }

            var sum = 0.0
            for (v in top) sum += v
            val mean = (sum / k).toFloat()
            var varSum = 0.0
            for (v in top) {
                val d = v - mean
                varSum += d * d
            }
            val std = max(MIN_STD, sqrt(varSum / k).toFloat())
            return CohortStats(mean = mean, std = std)
        }

        private val statsCacheLock = Any()
        private val statsCache = object : LinkedHashMap<String, CohortStats>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CohortStats>?): Boolean = size > 128
        }

        fun computeStatsCached(cacheKey: String, embedding: List<Float>): CohortStats? {
            if (embedding.size != dim) return null
            if (cacheKey.isNotBlank()) {
                synchronized(statsCacheLock) {
                    statsCache[cacheKey]?.let { return it }
                }
            }
            val computed = computeStats(embedding) ?: return null
            if (cacheKey.isNotBlank()) {
                synchronized(statsCacheLock) {
                    statsCache[cacheKey] = computed
                }
            }
            return computed
        }

        fun computeStats(embedding: List<Float>): CohortStats? {
            if (embedding.size != dim) return null
            val arr = FloatArray(dim) { embedding[it] }
            return computeStats(arr)
        }

        fun symmetricZScore(rawSim: Float, queryStats: CohortStats, refStats: CohortStats): Float {
            val zq = (rawSim - queryStats.mean) / max(MIN_STD, queryStats.std)
            val zr = (rawSim - refStats.mean) / max(MIN_STD, refStats.std)
            return 0.5f * (zq + zr)
        }
    }

    @Volatile
    private var cachedBank: Bank? = null

    @Volatile
    private var assetMissing = false

    val isAvailable: Boolean
        get() = cachedBank != null

    @Synchronized
    fun load(context: Context): Bank? {
        cachedBank?.let { return it }
        if (assetMissing) return null
        return runCatching {
            val stream = try {
                context.applicationContext.assets.open(ASSET_NAME)
            } catch (ioErr: java.io.IOException) {
                assetMissing = true
                throw ioErr
            }
            stream.use { parseBinary(it) }
        }.onSuccess { bank ->
            cachedBank = bank
        }.onFailure { err ->
            Log.w(TAG, "Optional $ASSET_NAME not loaded; using uncalibrated thresholds.", err)
        }.getOrNull()
    }

    fun warmUp(context: Context): Boolean = load(context) != null

    internal fun parseBinary(input: InputStream, topK: Int = DEFAULT_TOP_K): Bank {
        val bytes = input.readBytes()
        require(bytes.size >= 12) { "Cohort asset too short (${bytes.size} bytes)" }
        for (i in 0 until 4) {
            require(bytes[i] == MAGIC[i]) { "Invalid cohort magic header" }
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val count = buf.int
        val dim = buf.int
        require(count in 1..4096 && dim in 16..4096) { "Invalid cohort shape: ${count}x$dim" }
        val expectedBytes = 12 + count * (4 + dim)
        require(bytes.size >= expectedBytes) { "Truncated cohort asset: ${bytes.size} < $expectedBytes" }

        val flat = FloatArray(count * dim)
        for (r in 0 until count) {
            val scale = buf.float
            val base = r * dim
            var normSq = 0.0
            for (j in 0 until dim) {
                val v = buf.get().toFloat() * scale
                flat[base + j] = v
                normSq += v.toDouble() * v.toDouble()
            }
            val invNorm = if (normSq > 1e-12) (1.0 / sqrt(normSq)).toFloat() else 0f
            for (j in 0 until dim) {
                flat[base + j] *= invNorm
            }
        }
        return Bank(count = count, dim = dim, flatVectors = flat, topK = topK)
    }

    internal fun fromVectors(vectors: List<FloatArray>, topK: Int = DEFAULT_TOP_K): Bank {
        require(vectors.isNotEmpty()) { "Cohort must be non-empty" }
        val dim = vectors[0].size
        val flat = FloatArray(vectors.size * dim)
        vectors.forEachIndexed { r, vec ->
            require(vec.size == dim) { "Inconsistent vector dimensions" }
            val base = r * dim
            var normSq = 0.0
            for (v in vec) normSq += v.toDouble() * v.toDouble()
            val invNorm = if (normSq > 1e-12) (1.0 / sqrt(normSq)).toFloat() else 0f
            for (j in 0 until dim) flat[base + j] = vec[j] * invNorm
        }
        return Bank(count = vectors.size, dim = dim, flatVectors = flat, topK = topK)
    }
}
