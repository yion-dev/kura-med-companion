package com.medassist.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PillPhoto(
    val filePath: String,
    val colorHist: List<Float>,
    val radialProfile: List<Float>,
    val aspectRatio: Float,
    val neuralEmbedding: List<Float> = emptyList(),
    val imprintText: String = "",
    val featureVersion: Int = PillMatcher.CURRENT_FEATURE_VERSION,
)

data class ImageQuality(
    val sharpness: Float,
    val brightness: Float,
    val glareRatio: Float,
    val warnings: List<String>,
)

data class PillCropResult(
    val bitmap: Bitmap,
    val maskedBitmap: Bitmap = bitmap,
    val cropped: Boolean,
    val areaRatio: Float,
    val aspectRatio: Float,
    val foregroundMask: BooleanArray? = null,
    val maskSize: Int = 0,
    val majorAxisDeg: Float = 0f,
    val detectedPillCount: Int = 1,
)

data class ExtractedPillPhoto(
    val pillPhoto: PillPhoto,
    val quality: ImageQuality,
    val cropped: Boolean,
    val detectedColor: String = "White",
    val detectedShape: String = "Round",
)

enum class MatchStatus {
    MATCH,
    WRONG_MEDICINE,
    UNCERTAIN,
    NO_MATCH,
}

data class EnrollmentConsistency(
    val accepted: Boolean,
    val rejectionReason: String? = null,
    val warning: String? = null,
)

data class EnrollmentCoverageSummary(
    val photoCount: Int,
    val frontCaptured: Boolean,
    val angledCaptured: Boolean,
    val backCaptured: Boolean,
    val detectedImprint: String?,
)

data class PillCandidate(
    val medicine: Medicine,
    val similarity: Float,
    val neuralSimilarity: Float?,
    val colorSimilarity: Float,
    val profileSimilarity: Float,
    val shapeSimilarity: Float,
    val asNormZScore: Float? = null,
)

enum class CheckMethod {
    NEURAL_PILL,
    FALLBACK_PILL,
    BOTTLE_OCR,
}

data class RecognizedPackInfo(
    val parsed: ParsedLabel,
    val rawOcrText: String,
    val barcode: String = "",
    val allergyConflict: String? = null,
    val duplicateMedicineName: String? = null,
    val expiryWarning: String? = null,
)

data class DetectedPillFinding(
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float,
    val positionLabel: String,
    val status: MatchStatus,
    val matchedMedicine: Medicine?,
    val topCandidate: PillCandidate?,
    val confidence: Float,
)

data class PillCheckResult(
    val queryPhotoPath: String,
    val status: MatchStatus,
    val matchedMedicine: Medicine?,
    val margin: Float?,
    val candidates: List<PillCandidate>,
    val quality: ImageQuality,
    val cropped: Boolean,
    val usedNeuralModel: Boolean,
    val spokenSummary: String,
    val checkMethod: CheckMethod = if (usedNeuralModel) CheckMethod.NEURAL_PILL else CheckMethod.FALLBACK_PILL,
    val updatedMedicines: List<Medicine>? = null,
    val recognizedPack: RecognizedPackInfo? = null,
    val expiryWarning: String? = null,
    val multiPillFindings: List<DetectedPillFinding> = emptyList(),
)

data class MatchDecision(
    val status: MatchStatus,
    val matchedMedicine: Medicine?,
    val margin: Float?,
    val spokenSummary: String,
)

enum class LiveFrameSignal {
    SEARCHING,
    WARNING,
    READY,
}

data class LivePillFrameAssessment(
    val signal: LiveFrameSignal,
    val message: String,
    val roiBitmap: Bitmap,
    val cropResult: PillCropResult,
    val quality: ImageQuality,
) {
    /** Safely recycles all intermediate bitmaps owned by this live frame without recycling [parent]. */
    fun recycleBitmaps(parent: Bitmap? = null) {
        val seen = HashSet<Bitmap>(4)
        if (parent != null) seen.add(parent)
        for (bmp in arrayOf(cropResult.maskedBitmap, cropResult.bitmap, roiBitmap)) {
            if (seen.add(bmp) && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }
}

/**
 * Fully on-device pill image preprocessing and neural + color matching.
 *
 * Pipeline:
 * 1. EXIF-aware downsampled Bitmap load
 * 2. Blur / brightness / glare quality check
 * 3. Tiny Neural Pill Segmenter v2 (pill_segmenter_224.onnx, Lite-ASPP + FPN, FP16w) with CIE Lab + Sobel fallback
 * 4. Dual-model CNN + DINOv2-Small ViT neural embedding (40% DINOv2-Base-distilled MobileNetV3-Large v6 288px +
 *    60% DINOv2-Small ViT 280px INT8, 1,472-d fused with foreground-only Gray-World color constancy;
 *    78% neural + 14% Gray-World shadow-resistant 4x6x6 CIE Lab color + 8% PCA shape + 75/25 enrolled prototype
 *    centroid + 5x5 relief imprint OCR)
 * 5. Top-2 view cosine matching with stricter single-pill gates & multi-pill margin safety rejection
 */
object PillMatcher {
    // Version 13: DINOv2-Base (308px, 90.47% R@1 teacher)-distilled Flagship CNN+ViT Shutter Ensemble:
    // 40% MobileNetV3-Large v6_dinob_kd FP16-weights [288px, 6.06 MB, 3.8 ms hover] + 60% DINOv2-Small
    // ViT dinob_kd INT8 [280px, 25.77 MB, 314 ms bs4] -> 1,472-d fused embedding with foreground-only
    // Gray-World illuminant normalization (Clean Unseen 87.36% R@1 / 0.9822 AUC / 89.22% CURE / +0.0511
    // zero-overlap gap; Messy Palm/Table 87.45% / 0.9819 / 89.22% CURE / +0.0468 gap; Real Uncropped CURE
    // 96.83% Top-1 / 72.83% Auto-Match / 0.00% wrong-pill / 3.67% UnkFA) + 3.36 MB Neural Pill Segmenter.
    const val CURRENT_FEATURE_VERSION = 14
    const val MATCH_THRESHOLD = 0.53f
    const val SINGLE_PILL_MATCH_THRESHOLD = 0.59f
    const val SINGLE_PILL_MIN_COLOR_SIM = 0.65f
    const val MIN_MATCH_NEURAL_SIM = 0.45f
    const val SINGLE_PILL_MIN_NEURAL_SIM = 0.46f
    const val MIN_MATCH_COLOR_SIM = 0.42f
    const val MIN_MATCH_SHAPE_SIM = 0.74f
    const val SHAPE_DAMPEN_START = 0.80f
    const val FALLBACK_THRESHOLD = 0.78f
    const val SINGLE_PILL_FALLBACK_THRESHOLD = 0.88f
    const val MIN_MARGIN = 0.07f
    // AS-Norm cohort Z-score gates (256-pill INT8 training-only cohort, top-50 hardest impostors):
    // cuts unknown-impostor false accepts >2x while boosting 1-pill & multi-pill genuine auto-match.
    const val MIN_AS_NORM_Z = 4.6f
    const val SINGLE_PILL_MIN_AS_NORM_Z = 5.0f
    const val NO_MATCH_AS_NORM_Z = 3.0f

    private const val CENTER_ROI_FRACTION = 0.68f
    // Shadow-resistant 4x6x6 CIE Lab histogram: coarser L (4 bins) tolerates room shadows while
    // keeping 6x6 chromaticity (a, b) bins sharp for color discrimination.
    private const val HIST_L_BINS = 4
    private const val HIST_AB_BINS = 6
    private const val RADIAL_RINGS = 4
    // Exact ImageNet RGB mean (0.485, 0.456, 0.406) * 255 -> normalizes to (0, 0, 0) in MobileNetV3.
    private const val NEUTRAL_BG_COLOR = (0xFF shl 24) or (124 shl 16) or (116 shl 8) or 104

    fun loadOrientedBitmap(file: File, maxDimension: Int = 720): Bitmap? {
        if (!file.isFile) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension * 2) {
            sampleSize *= 2
        }

        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return null

        val oriented = applyExifOrientation(file, decoded)
        if (oriented !== decoded && !decoded.isRecycled) decoded.recycle()
        val longest = max(oriented.width, oriented.height)
        if (longest <= maxDimension) return oriented

        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = max(1, (oriented.width * scale).roundToInt())
        val targetH = max(1, (oriented.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
        if (scaled !== oriented && !oriented.isRecycled) oriented.recycle()
        return scaled
    }

    private fun applyExifOrientation(file: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun assessQuality(bitmap: Bitmap): ImageQuality {
        val longest = max(bitmap.width, bitmap.height)
        val small = if (longest > 320) {
            val s = 320f / longest
            Bitmap.createScaledBitmap(
                bitmap,
                max(3, (bitmap.width * s).roundToInt()),
                max(3, (bitmap.height * s).roundToInt()),
                true,
            )
        } else {
            bitmap
        }

        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap && !small.isRecycled) small.recycle()

        val gray = FloatArray(w * h)
        var sumLuma = 0.0
        var glareCount = 0
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            gray[i] = luma
            sumLuma += luma
            if (luma >= 248f) glareCount++
        }

        val brightness = (sumLuma / pixels.size).toFloat()
        val glareRatio = glareCount.toFloat() / pixels.size.toFloat()

        // 4-neighbor Laplacian variance for sharpness.
        var lapSum = 0.0
        var lapSqSum = 0.0
        var lapCount = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val lap = (
                    gray[idx - 1] + gray[idx + 1] +
                        gray[idx - w] + gray[idx + w] -
                        4f * gray[idx]
                    ).toDouble()
                lapSum += lap
                lapSqSum += lap * lap
                lapCount++
            }
        }
        val sharpness = if (lapCount > 0) {
            val mean = lapSum / lapCount
            max(0.0, (lapSqSum / lapCount) - mean * mean).toFloat()
        } else {
            0f
        }

        val warnings = buildList {
            if (sharpness < 35f) add("Photo looks blurry. Hold the phone steady and refocus.")
            if (brightness < 55f) add("Photo is dark. Move to brighter light.")
            else if (brightness > 230f) add("Photo is overexposed. Reduce direct light.")
            if (glareRatio > 0.18f) add("Strong glare detected. Tilt the pill slightly.")
        }
        return ImageQuality(sharpness, brightness, glareRatio, warnings)
    }

    fun cropPillForeground(
        bitmap: Bitmap,
        padRatio: Float = 0.22f,
        context: Context? = null,
    ): PillCropResult {
        // Primary path: 2.3 ms neural pill segmenter (handles bare palms, white-on-white counters,
        // patterned tablecloths, and multi-pill scenes). Falls back seamlessly to Lab+Sobel if unavailable.
        val neuralProbs = if (context != null) {
            OnnxPillSegmenter.segment(context, bitmap)
        } else {
            OnnxPillSegmenter.segmentIfReady(bitmap)
        }
        if (neuralProbs != null) {
            val neuralCrop = buildCropFromNeuralProbMask(
                bitmap = bitmap,
                probs = neuralProbs,
                maskSize = OnnxPillSegmenter.currentInputSize,
                padRatio = min(padRatio, 0.14f),
            )
            if (neuralCrop != null) return neuralCrop
        }

        val origW = bitmap.width
        val origH = bitmap.height
        val longest = max(origW, origH)
        val scale = if (longest > 160) 160f / longest else 1f
        val workW = max(8, (origW * scale).roundToInt())
        val workH = max(8, (origH * scale).roundToInt())
        val work = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, workW, workH, true) else bitmap

        val pixels = IntArray(workW * workH)
        work.getPixels(pixels, 0, workW, 0, 0, workW, workH)

        val lArr = FloatArray(pixels.size)
        val aArr = FloatArray(pixels.size)
        val bArr = FloatArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            rgbToLab((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, lArr, aArr, bArr, i)
        }

        // Estimate background Lab from the outer 8% border ring.
        val marginX = max(2, (workW * 0.08f).roundToInt())
        val marginY = max(2, (workH * 0.08f).roundToInt())
        val borderL = ArrayList<Float>()
        val borderA = ArrayList<Float>()
        val borderB = ArrayList<Float>()
        for (y in 0 until workH) {
            val onYBorder = y < marginY || y >= workH - marginY
            for (x in 0 until workW) {
                if (onYBorder || x < marginX || x >= workW - marginX) {
                    val idx = y * workW + x
                    borderL.add(lArr[idx])
                    borderA.add(aArr[idx])
                    borderB.add(bArr[idx])
                }
            }
        }
        val bgL = median(borderL)
        val bgA = median(borderA)
        val bgB = median(borderB)

        val dist = FloatArray(pixels.size)
        var maxDist = 0f
        for (i in pixels.indices) {
            val dl = lArr[i] - bgL
            val da = aArr[i] - bgA
            val db = bArr[i] - bgB
            val d = sqrt(dl * dl + da * da + db * db)
            dist[i] = d
            if (d > maxDist) maxDist = d
        }

        var bestBox: PillComponentBox? = null
        if (maxDist >= 10f) {
            val otsuThreshold = computeOtsuThreshold(dist, maxDist)
            val threshold = max(12f, otsuThreshold)
            val mask = BooleanArray(pixels.size) { dist[it] >= threshold }
            bestBox = findBestPillComponent(mask, workW, workH, minFillRatio = 0.38f)
        }

        // Edge-detection fallback for low-contrast cases (e.g. white tablet on white surface).
        if (bestBox == null) {
            val edgeMask = buildSobelEdgeForegroundMask(pixels, workW, workH)
            if (edgeMask != null) {
                bestBox = findBestPillComponent(edgeMask, workW, workH, minFillRatio = 0.28f)
            }
        }

        if (bestBox == null) {
            return PillCropResult(bitmap, maskedBitmap = bitmap, cropped = false, areaRatio = 1f, aspectRatio = 1f)
        }

        val invScale = 1f / scale
        val fx = bestBox.minX * invScale
        val fy = bestBox.minY * invScale
        val fbw = (bestBox.maxX - bestBox.minX + 1) * invScale
        val fbh = (bestBox.maxY - bestBox.minY + 1) * invScale

        val side = min(max(fbw, fbh) * (1f + 2f * padRatio), min(origW, origH).toFloat())
        val cx = fx + fbw / 2f
        val cy = fy + fbh / 2f
        val sideInt = max(1, side.roundToInt())
        val x1 = (cx - side / 2f).roundToInt().coerceIn(0, max(0, origW - sideInt))
        val y1 = (cy - side / 2f).roundToInt().coerceIn(0, max(0, origH - sideInt))
        val cropW = min(sideInt, origW - x1)
        val cropH = min(sideInt, origH - y1)

        val croppedBitmap = Bitmap.createBitmap(bitmap, x1, y1, cropW, cropH)
        val areaRatio = (fbw * fbh) / (origW.toFloat() * origH.toFloat())

        // Build neutral-gray background-masked crop (keeping a dilated pill silhouette rim)
        // so desk/wood/hand textures outside the pill stop skewing MobileNetV3 embeddings.
        val dilatedComp = dilateComponentMask(bestBox.componentMask, workW, workH, radius = 3)
        val maskedBitmap = applyNeutralBackgroundMask(
            cropped = croppedBitmap,
            cropX = x1,
            cropY = y1,
            scale = scale,
            mask = dilatedComp,
            maskW = workW,
            maskH = workH,
        )

        // Also build a 96x96 tight foreground mask (undilated) so Lab color histogram only samples pill pixels.
        val fgSize = 96
        val fgMask = BooleanArray(fgSize * fgSize)
        var fgCount = 0
        for (my in 0 until fgSize) {
            val origY = y1 + (my + 0.5f) * cropH / fgSize
            val wy = (origY * scale).toInt().coerceIn(0, workH - 1)
            for (mx in 0 until fgSize) {
                val origX = x1 + (mx + 0.5f) * cropW / fgSize
                val wx = (origX * scale).toInt().coerceIn(0, workW - 1)
                if (bestBox.componentMask[wy * workW + wx]) {
                    fgMask[my * fgSize + mx] = true
                    fgCount++
                }
            }
        }

        return PillCropResult(
            bitmap = croppedBitmap,
            maskedBitmap = maskedBitmap,
            cropped = true,
            areaRatio = areaRatio,
            aspectRatio = bestBox.aspect,
            foregroundMask = if (fgCount >= 40) fgMask else null,
            maskSize = fgSize,
            majorAxisDeg = bestBox.majorAxisDeg,
        )
    }

    internal data class PillComponentBox(
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int,
        val aspect: Float,
        val majorAxisDeg: Float,
        val componentMask: BooleanArray,
    )

    private fun dilateComponentMask(mask: BooleanArray, w: Int, h: Int, radius: Int): BooleanArray {
        val out = BooleanArray(mask.size)
        for (y in 0 until h) {
            val yMin = max(0, y - radius)
            val yMax = min(h - 1, y + radius)
            for (x in 0 until w) {
                if (!mask[y * w + x]) continue
                val xMin = max(0, x - radius)
                val xMax = min(w - 1, x + radius)
                for (ny in yMin..yMax) {
                    val row = ny * w
                    for (nx in xMin..xMax) {
                        out[row + nx] = true
                    }
                }
            }
        }
        return out
    }

    internal fun extractNeuralPillComponent(
        probs: FloatArray,
        maskSize: Int,
        origW: Int,
        origH: Int,
        threshold: Float = 0.45f,
    ): Pair<IntArray, Float>? {
        if (probs.size != maskSize * maskSize) return null
        val mask = BooleanArray(probs.size) { probs[it] >= threshold }
        val box = findBestPillComponent(
            mask = mask,
            workW = maskSize,
            workH = maskSize,
            minFillRatio = 0.22f,
            pixelScaleX = origW.toDouble() / maskSize,
            pixelScaleY = origH.toDouble() / maskSize,
        ) ?: return null
        return intArrayOf(box.minX, box.minY, box.maxX, box.maxY) to box.aspect
    }

    internal fun extractNeuralPillOrientation(
        probs: FloatArray,
        maskSize: Int,
        origW: Int,
        origH: Int,
        threshold: Float = 0.45f,
    ): Pair<Float, Float>? {
        if (probs.size != maskSize * maskSize) return null
        val mask = BooleanArray(probs.size) { probs[it] >= threshold }
        val box = findBestPillComponent(
            mask = mask,
            workW = maskSize,
            workH = maskSize,
            minFillRatio = 0.22f,
            pixelScaleX = origW.toDouble() / maskSize,
            pixelScaleY = origH.toDouble() / maskSize,
        ) ?: return null
        return box.aspect to box.majorAxisDeg
    }

    /**
     * Compute the clockwise rotation (in degrees, for Android Canvas/Matrix) that aligns a
     * diagonally tilted oval/oblong pill horizontally for ML Kit imprint OCR.
     * Returns 0f for round tablets (aspect >= 0.78) or pills already close to 0/90/180/270 deg
     * so lossless 90-degree passes handle them without bilinear resampling blur.
     */
    internal fun computeOcrDerotationDeg(aspectRatio: Float, majorAxisDeg: Float): Float {
        if (aspectRatio >= 0.78f) return 0f
        var angle = majorAxisDeg % 180f
        if (angle > 90f) angle -= 180f
        if (angle <= -90f) angle += 180f
        if (abs(angle) <= 12f || abs(angle) >= 78f) return 0f
        return -angle
    }

    private fun buildCropFromComponentBox(
        bitmap: Bitmap,
        probs: FloatArray,
        maskSize: Int,
        box: PillComponentBox,
        padRatio: Float,
        detectedPillCount: Int = 1,
    ): PillCropResult {
        val origW = bitmap.width
        val origH = bitmap.height
        val invScaleX = origW.toFloat() / maskSize
        val invScaleY = origH.toFloat() / maskSize
        val scaleX = maskSize.toFloat() / origW
        val scaleY = maskSize.toFloat() / origH

        val fx = box.minX * invScaleX
        val fy = box.minY * invScaleY
        val fbw = (box.maxX - box.minX + 1) * invScaleX
        val fbh = (box.maxY - box.minY + 1) * invScaleY

        val side = min(max(fbw, fbh) * (1f + 2f * padRatio), min(origW, origH).toFloat())
        val cx = fx + fbw / 2f
        val cy = fy + fbh / 2f
        val sideInt = max(1, side.roundToInt())
        val x1 = (cx - side / 2f).roundToInt().coerceIn(0, max(0, origW - sideInt))
        val y1 = (cy - side / 2f).roundToInt().coerceIn(0, max(0, origH - sideInt))
        val cropW = min(sideInt, origW - x1)
        val cropH = min(sideInt, origH - y1)

        val croppedBitmap = Bitmap.createBitmap(bitmap, x1, y1, cropW, cropH)
        val areaRatio = (fbw * fbh) / (origW.toFloat() * origH.toFloat())

        // Segmenter v2 (224x224) mask is tight and halo-free; bilinearly interpolate probabilities
        // restricted to the winning component (+1px rim guard) to eliminate nearest-neighbor staircase
        // edges while strictly zeroing out any edge distractor pills or palm skin.
        val dilatedComp = dilateComponentMask(box.componentMask, maskSize, maskSize, radius = 1)
        val maskedBitmap = applyNeuralBilinearMask(
            cropped = croppedBitmap,
            cropX = x1,
            cropY = y1,
            scaleX = scaleX,
            scaleY = scaleY,
            probs = probs,
            componentMask = dilatedComp,
            maskSize = maskSize,
        )

        val fgSize = 96
        val fgMask = BooleanArray(fgSize * fgSize)
        var fgCount = 0
        for (my in 0 until fgSize) {
            val origY = y1 + (my + 0.5f) * cropH / fgSize
            val wy = (origY * scaleY).toInt().coerceIn(0, maskSize - 1)
            for (mx in 0 until fgSize) {
                val origX = x1 + (mx + 0.5f) * cropW / fgSize
                val wx = (origX * scaleX).toInt().coerceIn(0, maskSize - 1)
                if (box.componentMask[wy * maskSize + wx]) {
                    fgMask[my * fgSize + mx] = true
                    fgCount++
                }
            }
        }

        return PillCropResult(
            bitmap = croppedBitmap,
            maskedBitmap = maskedBitmap,
            cropped = true,
            areaRatio = areaRatio,
            aspectRatio = box.aspect,
            foregroundMask = if (fgCount >= 40) fgMask else null,
            maskSize = fgSize,
            majorAxisDeg = box.majorAxisDeg,
            detectedPillCount = detectedPillCount,
        )
    }

    private fun buildCropFromNeuralProbMask(
        bitmap: Bitmap,
        probs: FloatArray,
        maskSize: Int,
        padRatio: Float,
    ): PillCropResult? {
        if (probs.size != maskSize * maskSize) return null
        val origW = bitmap.width
        val origH = bitmap.height
        val mask = BooleanArray(probs.size) { probs[it] >= 0.45f }
        val allBoxes = findAllPillComponents(
            mask = mask,
            workW = maskSize,
            workH = maskSize,
            minFillRatio = 0.22f,
            pixelScaleX = origW.toDouble() / maskSize,
            pixelScaleY = origH.toDouble() / maskSize,
        )
        val bestBox = allBoxes.firstOrNull() ?: return null
        return buildCropFromComponentBox(
            bitmap = bitmap,
            probs = probs,
            maskSize = maskSize,
            box = bestBox,
            padRatio = padRatio,
            detectedPillCount = allBoxes.size,
        )
    }

    internal fun sampleBilinearProb(probs: FloatArray, maskSize: Int, fx: Float, fy: Float): Float {
        val maxIdx = maskSize - 1
        val cx = fx.coerceIn(0f, maxIdx.toFloat())
        val cy = fy.coerceIn(0f, maxIdx.toFloat())
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = min(maxIdx, x0 + 1)
        val y1 = min(maxIdx, y0 + 1)
        val tx = cx - x0
        val ty = cy - y0
        val row0 = y0 * maskSize
        val row1 = y1 * maskSize
        val top = probs[row0 + x0] * (1f - tx) + probs[row0 + x1] * tx
        val bot = probs[row1 + x0] * (1f - tx) + probs[row1 + x1] * tx
        return top * (1f - ty) + bot * ty
    }

    private fun applyNeuralBilinearMask(
        cropped: Bitmap,
        cropX: Int,
        cropY: Int,
        scaleX: Float,
        scaleY: Float,
        probs: FloatArray,
        componentMask: BooleanArray,
        maskSize: Int,
    ): Bitmap {
        val w = cropped.width
        val h = cropped.height
        val pixels = IntArray(w * h)
        cropped.getPixels(pixels, 0, w, 0, 0, w, h)
        val bgR = (NEUTRAL_BG_COLOR shr 16) and 0xFF
        val bgG = (NEUTRAL_BG_COLOR shr 8) and 0xFF
        val bgB = NEUTRAL_BG_COLOR and 0xFF
        for (y in 0 until h) {
            val fy = (cropY + y + 0.5f) * scaleY - 0.5f
            val wy = fy.roundToInt().coerceIn(0, maskSize - 1)
            val row = y * w
            val mRow = wy * maskSize
            for (x in 0 until w) {
                val fx = (cropX + x + 0.5f) * scaleX - 0.5f
                val wx = fx.roundToInt().coerceIn(0, maskSize - 1)
                if (!componentMask[mRow + wx]) {
                    pixels[row + x] = NEUTRAL_BG_COLOR
                    continue
                }
                val p = sampleBilinearProb(probs, maskSize, fx, fy)
                if (p >= 0.60f) continue
                if (p <= 0.30f) {
                    pixels[row + x] = NEUTRAL_BG_COLOR
                    continue
                }
                val a = (p - 0.30f) / 0.30f
                val c = pixels[row + x]
                val r = (((c shr 16) and 0xFF) * a + bgR * (1f - a)).roundToInt().coerceIn(0, 255)
                val g = (((c shr 8) and 0xFF) * a + bgG * (1f - a)).roundToInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * a + bgB * (1f - a)).roundToInt().coerceIn(0, 255)
                pixels[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    private fun applyNeutralBackgroundMask(
        cropped: Bitmap,
        cropX: Int,
        cropY: Int,
        scale: Float,
        mask: BooleanArray,
        maskW: Int,
        maskH: Int,
    ): Bitmap = applyNeutralBackgroundMask(
        cropped = cropped,
        cropX = cropX,
        cropY = cropY,
        scaleX = scale,
        scaleY = scale,
        mask = mask,
        maskW = maskW,
        maskH = maskH,
    )

    private fun applyNeutralBackgroundMask(
        cropped: Bitmap,
        cropX: Int,
        cropY: Int,
        scaleX: Float,
        scaleY: Float,
        mask: BooleanArray,
        maskW: Int,
        maskH: Int,
    ): Bitmap {
        val w = cropped.width
        val h = cropped.height
        val pixels = IntArray(w * h)
        cropped.getPixels(pixels, 0, w, 0, 0, w, h)
        for (y in 0 until h) {
            val wy = ((cropY + y) * scaleY).toInt().coerceIn(0, maskH - 1)
            val row = y * w
            val mRow = wy * maskW
            for (x in 0 until w) {
                val wx = ((cropX + x) * scaleX).toInt().coerceIn(0, maskW - 1)
                if (!mask[mRow + wx]) {
                    pixels[row + x] = NEUTRAL_BG_COLOR
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun buildSobelEdgeForegroundMask(pixels: IntArray, w: Int, h: Int): BooleanArray? {
        if (w < 12 || h < 12) return null
        val gray = FloatArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            gray[i] = 0.299f * ((c shr 16) and 0xFF) +
                0.587f * ((c shr 8) and 0xFF) +
                0.114f * (c and 0xFF)
        }
        val grad = FloatArray(pixels.size)
        var maxGrad = 0f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val tl = gray[row - w + x - 1]
                val tc = gray[row - w + x]
                val tr = gray[row - w + x + 1]
                val ml = gray[row + x - 1]
                val mr = gray[row + x + 1]
                val bl = gray[row + w + x - 1]
                val bc = gray[row + w + x]
                val br = gray[row + w + x + 1]
                val gx = -tl + tr - 2f * ml + 2f * mr - bl + br
                val gy = -tl - 2f * tc - tr + bl + 2f * bc + br
                val mag = sqrt(gx * gx + gy * gy)
                grad[row + x] = mag
                if (mag > maxGrad) maxGrad = mag
            }
        }
        if (maxGrad < 28f) return null
        val edgeThresh = max(22f, computeOtsuThreshold(grad, maxGrad) * 0.85f)
        val rawEdges = BooleanArray(pixels.size) { grad[it] >= edgeThresh }
        // Dilate by 2px radius so rim edges around a white pill form a closed foreground blob.
        val dilated = BooleanArray(pixels.size)
        for (y in 2 until h - 2) {
            for (x in 2 until w - 2) {
                if (!rawEdges[y * w + x]) continue
                for (dy in -2..2) {
                    val base = (y + dy) * w
                    for (dx in -2..2) {
                        dilated[base + x + dx] = true
                    }
                }
            }
        }
        return dilated
    }

    internal fun findAllPillComponents(
        mask: BooleanArray,
        workW: Int,
        workH: Int,
        minFillRatio: Float,
        pixelScaleX: Double = 1.0,
        pixelScaleY: Double = 1.0,
        minAreaRatio: Float = 0.005f,
        maxComponents: Int = 5,
    ): List<PillComponentBox> {
        val visited = BooleanArray(mask.size)
        val queue = IntArray(mask.size)
        val imgArea = (workW * workH).toFloat()

        val scored = mutableListOf<Pair<Float, PillComponentBox>>()

        for (start in mask.indices) {
            if (!mask[start] || visited[start]) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            visited[start] = true

            var count = 0
            var minX = workW
            var maxX = 0
            var minY = workH
            var maxY = 0
            var sumX = 0.0
            var sumY = 0.0
            var sumXX = 0.0
            var sumYY = 0.0
            var sumXY = 0.0

            while (head < tail) {
                val cur = queue[head++]
                val cx = cur % workW
                val cy = cur / workW
                val px = cx * pixelScaleX
                val py = cy * pixelScaleY
                count++
                sumX += px
                sumY += py
                sumXX += px * px
                sumYY += py * py
                sumXY += px * py
                if (cx < minX) minX = cx
                if (cx > maxX) maxX = cx
                if (cy < minY) minY = cy
                if (cy > maxY) maxY = cy

                if (cx > 0 && mask[cur - 1] && !visited[cur - 1]) {
                    visited[cur - 1] = true
                    queue[tail++] = cur - 1
                }
                if (cx + 1 < workW && mask[cur + 1] && !visited[cur + 1]) {
                    visited[cur + 1] = true
                    queue[tail++] = cur + 1
                }
                if (cy > 0 && mask[cur - workW] && !visited[cur - workW]) {
                    visited[cur - workW] = true
                    queue[tail++] = cur - workW
                }
                if (cy + 1 < workH && mask[cur + workW] && !visited[cur + workW]) {
                    visited[cur + workW] = true
                    queue[tail++] = cur + workW
                }
            }

            val areaRatio = count / imgArea
            if (areaRatio < minAreaRatio || areaRatio > 0.75f) continue

            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (bw < 6 || bh < 6) continue

            // Rotation-invariant aspect ratio from 2x2 pixel covariance eigenvalues (PCA)
            // so an oblong capsule lying at 45° is still detected as Oblong instead of Round.
            val meanX = sumX / count
            val meanY = sumY / count
            val cxx = max(0.0, sumXX / count - meanX * meanX)
            val cyy = max(0.0, sumYY / count - meanY * meanY)
            val cxy = sumXY / count - meanX * meanY
            val trace = cxx + cyy
            val disc = sqrt(max(0.0, (cxx - cyy) * (cxx - cyy) + 4.0 * cxy * cxy))
            val lambdaMax = max(1e-6, (trace + disc) * 0.5)
            val lambdaMin = max(1e-6, (trace - disc) * 0.5)
            val aspect = sqrt(lambdaMin / lambdaMax).toFloat().coerceIn(0.15f, 1.0f)
            if (aspect < 0.2f) continue
            val majorAxisDeg = Math.toDegrees(0.5 * atan2(2.0 * cxy, cxx - cyy)).toFloat()

            val touches = (if (minX <= 1) 1 else 0) +
                (if (minY <= 1) 1 else 0) +
                (if (maxX >= workW - 2) 1 else 0) +
                (if (maxY >= workH - 2) 1 else 0)
            if (touches >= 3) continue

            val fillRatio = count.toFloat() / (bw * bh).toFloat()
            if (fillRatio < minFillRatio) continue

            val centerX = (minX + bw / 2f) / workW
            val centerY = (minY + bh / 2f) / workH
            val centerDist = hypot((centerX - 0.5f).toDouble(), (centerY - 0.5f).toDouble()).toFloat()
            val centrality = max(0.25f, 1f - centerDist)
            val sizeWeight = min(1f, sqrt(areaRatio / 0.04f))
            val score = fillRatio * centrality * sizeWeight * (if (touches > 0) 0.7f else 1f)

            val compMask = BooleanArray(mask.size)
            for (i in 0 until tail) {
                compMask[queue[i]] = true
            }
            // Fill interior holes along each row inside the pill silhouette (e.g. specular highlight / imprint).
            for (ry in minY..maxY) {
                val rowBase = ry * workW
                var left = -1
                var right = -1
                for (rx in minX..maxX) {
                    if (compMask[rowBase + rx]) {
                        if (left < 0) left = rx
                        right = rx
                    }
                }
                if (left >= 0 && right > left) {
                    for (rx in left..right) compMask[rowBase + rx] = true
                }
            }
            scored.add(score to PillComponentBox(minX, maxX, minY, maxY, aspect, majorAxisDeg, compMask))
        }
        return scored.sortedByDescending { it.first }.take(maxComponents).map { it.second }
    }

    private fun findBestPillComponent(
        mask: BooleanArray,
        workW: Int,
        workH: Int,
        minFillRatio: Float,
        pixelScaleX: Double = 1.0,
        pixelScaleY: Double = 1.0,
    ): PillComponentBox? = findAllPillComponents(
        mask = mask,
        workW = workW,
        workH = workH,
        minFillRatio = minFillRatio,
        pixelScaleX = pixelScaleX,
        pixelScaleY = pixelScaleY,
        maxComponents = 1,
    ).firstOrNull()

    fun extractFromFile(context: Context, file: File): ExtractedPillPhoto? {
        val bitmap = loadOrientedBitmap(file) ?: return null
        // Use the exact same center-ring ROI as LiveCameraScreen so desk/finger clutter at
        // the outer edges never causes crop drift between live hover, enrollment, and final check.
        val centerRoi = cropCenterSquare(bitmap, fraction = CENTER_ROI_FRACTION)
        val roiCrop = cropPillForeground(centerRoi, context = context)
        val crop = if (roiCrop.cropped) roiCrop else cropPillForeground(bitmap, context = context)
        val quality = assessQuality(if (roiCrop.cropped) centerRoi else bitmap)

        val (colorHist, radialProfile) = computeFeatures(crop)
        val balancedMasked = buildForegroundGrayWorldBitmap(crop)
        val neural = try {
            OnnxPillEmbedder.embedRotationInvariant(context, balancedMasked)?.toList().orEmpty()
        } finally {
            if (balancedMasked !== crop.maskedBitmap) balancedMasked.recycle()
        }
        val imprint = extractImprintFromBitmap(
            croppedPill = crop.bitmap,
            aspectRatio = crop.aspectRatio,
            majorAxisDeg = crop.majorAxisDeg,
            context = context,
        )
        val detectedColor = detectDominantPillColor(crop.bitmap, crop.foregroundMask, crop.maskSize)
        val detectedShape = when {
            crop.aspectRatio >= 0.82f -> "Round"
            crop.aspectRatio >= 0.56f -> "Oval"
            else -> "Oblong"
        }
        val pillPhoto = PillPhoto(
            filePath = file.absolutePath,
            colorHist = colorHist.toList(),
            radialProfile = radialProfile.toList(),
            aspectRatio = crop.aspectRatio,
            neuralEmbedding = neural,
            imprintText = imprint,
            featureVersion = CURRENT_FEATURE_VERSION,
        )
        return ExtractedPillPhoto(
            pillPhoto = pillPhoto,
            quality = quality,
            cropped = crop.cropped,
            detectedColor = detectedColor,
            detectedShape = detectedShape,
        )
    }

    private val imprintRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Best-effort on-device pill imprint OCR (e.g. "500", "M500", "APO") using PCA horizontal
     * alignment for diagonally tilted capsules/caplets + local 4x4 CLAHE glare/shadow normalization
     * + mild unsharp sharpening + multi-orientation (0/180/90/270 deg) recognition so upside-down,
     * diagonal, or faintly debossed imprints are read reliably without touching visual embeddings.
     * Reuses a lazy singleton ML Kit client to avoid per-photo initialization overhead.
     */
    private fun extractImprintFromBitmap(
        croppedPill: Bitmap,
        aspectRatio: Float = 1f,
        majorAxisDeg: Float = 0f,
        context: Context? = null,
    ): String {
        // Primary path: dedicated 3.89 MB PP-OCRv4 mobile CTC debossed imprint recognizer
        // (PCA-aligned, 5x5 relief, 1-line & 2-line strip batching, ~28-60 ms CPU).
        val onnxCandidate = if (context != null) {
            OnnxImprintRecognizer.recognize(
                context = context,
                croppedPill = croppedPill,
                aspectRatio = aspectRatio,
                majorAxisDeg = majorAxisDeg,
            )
        } else {
            ""
        }
        val onnxQuality = imprintQualityScore(onnxCandidate)
        // Fast exit when PP-OCRv4 already decoded a strong debossed imprint (e.g. "M500", "C20", "SOLVAY", "APO 500").
        if (onnxCandidate.length >= 3 || (onnxCandidate.length >= 2 && onnxCandidate.any { it.isDigit() })) {
            return onnxCandidate
        }

        val scaled = if (croppedPill.width != 256 || croppedPill.height != 256) {
            Bitmap.createScaledBitmap(croppedPill, 256, 256, true)
        } else {
            croppedPill
        }
        val derotDeg = computeOcrDerotationDeg(aspectRatio, majorAxisDeg)
        val ocrInput = if (derotDeg != 0f) {
            rotateBitmapCentered(scaled, derotDeg)
        } else {
            scaled
        }
        val clahe = PackScannerHelper.enhanceFoilForOcr(ocrInput, maxDimension = 256)
        val enhanced = enhanceDebossedImprint(clahe, amount = 0.65f)
        return try {
            var bestText = onnxCandidate
            var bestQuality = onnxQuality
            // Check 0 & 180 first so PCA-horizontalized oblong pills hit on pass 1 or 2.
            val angles = if (derotDeg != 0f) intArrayOf(0, 180, 90, 270) else intArrayOf(0, 90, 180, 270)
            for (deg in angles) {
                val result = runCatching {
                    Tasks.await(
                        imprintRecognizer.process(InputImage.fromBitmap(enhanced, deg)),
                        450L,
                        TimeUnit.MILLISECONDS,
                    )
                }.getOrNull() ?: continue
                val candidate = normalizeImprint(result.text)
                if (candidate.isEmpty()) continue
                val quality = imprintQualityScore(candidate)
                if (quality > bestQuality) {
                    bestQuality = quality
                    bestText = candidate
                }
                // Fast early exit when an orientation yields a strong imprint (e.g. "500", "M500", "PFIZER").
                if (candidate.length >= 4 || (candidate.length >= 3 && candidate.any { it.isDigit() })) {
                    break
                }
            }
            bestText
        } catch (_: Throwable) {
            onnxCandidate
        } finally {
            enhanced.recycle()
            if (clahe !== ocrInput && clahe !== croppedPill) clahe.recycle()
            if (ocrInput !== scaled && ocrInput !== croppedPill) ocrInput.recycle()
            if (scaled !== croppedPill) scaled.recycle()
        }
    }

    private fun rotateBitmapCentered(src: Bitmap, degreesCw: Float): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(NEUTRAL_BG_COLOR)
        canvas.rotate(degreesCw, w / 2f, h / 2f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    internal fun imprintQualityScore(imprint: String): Int {
        if (imprint.isBlank()) return 0
        val compact = imprint.replace(" ", "")
        var score = compact.length.coerceAtMost(10) * 10
        if (compact.any { it.isDigit() }) score += 15
        if (compact.any { it.isLetter() }) score += 10
        return score
    }

    internal fun normalizeImprint(raw: String): String {
        val cleaned = raw.uppercase()
            .replace(Regex("[^A-Z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length in 2..10 && it.any { ch -> ch.isLetterOrDigit() } }
            .distinct()
            .take(3)
            .joinToString(" ")
        return if (cleaned.length >= 2) cleaned else ""
    }

    /**
     * Enhances faint shadow-only debossed/embossed tablet imprints by blending a 3x3 unsharp mask
     * with a 5x5 local relief (black-hat/top-hat style) contrast boost around stroke scale (~3-5 px).
     */
    private fun enhanceDebossedImprint(src: Bitmap, amount: Float = 0.65f): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(pixels.size) { pixels[it] and 0xFF }
        val out = IntArray(pixels.size)
        for (y in 0 until h) {
            val row = y * w
            val yUp = max(0, y - 1) * w
            val yDn = min(h - 1, y + 1) * w
            val yUp2 = max(0, y - 2) * w
            val yDn2 = min(h - 1, y + 2) * w
            for (x in 0 until w) {
                val xL = max(0, x - 1)
                val xR = min(w - 1, x + 1)
                val xL2 = max(0, x - 2)
                val xR2 = min(w - 1, x + 2)
                val c = luma[row + x]
                val avg3 = (
                    luma[yUp + xL] + luma[yUp + x] + luma[yUp + xR] +
                        luma[row + xL] + c + luma[row + xR] +
                        luma[yDn + xL] + luma[yDn + x] + luma[yDn + xR]
                    ) / 9f
                // Sparse 5x5 ring background estimate highlights debossed grooves & raised ridges.
                val ring5 = (
                    luma[yUp2 + xL2] + luma[yUp2 + x] + luma[yUp2 + xR2] +
                        luma[row + xL2] + luma[row + xR2] +
                        luma[yDn2 + xL2] + luma[yDn2 + x] + luma[yDn2 + xR2]
                    ) / 8f
                val unsharp = c + amount * (c - avg3)
                val relief = 0.45f * (c - ring5)
                val v = (unsharp + relief).roundToInt().coerceIn(0, 255)
                out[row + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun detectDominantPillColor(
        cropped: Bitmap,
        foregroundMask: BooleanArray? = null,
        maskSize: Int = 0,
    ): String {
        val size = if (foregroundMask != null && maskSize > 0) maskSize else 64
        val resized = Bitmap.createScaledBitmap(cropped, size, size, true)
        val pixels = IntArray(size * size)
        resized.getPixels(pixels, 0, size, 0, 0, size, size)

        val cx = size / 2f
        val cy = size / 2f
        val maxR = size * 0.28f
        var sumL = 0.0
        var sumA = 0.0
        var sumB = 0.0
        var count = 0
        val tmpL = FloatArray(1)
        val tmpA = FloatArray(1)
        val tmpB = FloatArray(1)

        for (y in 0 until size) {
            val dy = y - cy
            for (x in 0 until size) {
                val idx = y * size + x
                if (foregroundMask != null && foregroundMask.size == size * size) {
                    if (!foregroundMask[idx]) continue
                } else {
                    val dx = x - cx
                    if (sqrt(dx * dx + dy * dy) > maxR) continue
                }
                val c = pixels[idx]
                rgbToLab((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF, tmpL, tmpA, tmpB, 0)
                sumL += tmpL[0]
                sumA += tmpA[0]
                sumB += tmpB[0]
                count++
            }
        }
        if (count == 0) return "White"
        val l = sumL / count
        val a = sumA / count
        val b = sumB / count
        val chroma = hypot(a, b)

        if (chroma < 12.0) {
            return when {
                l >= 76.0 -> "White"
                l >= 42.0 -> "Gray"
                else -> "Brown"
            }
        }
        val hueDeg = (Math.toDegrees(kotlin.math.atan2(b, a)) + 360.0) % 360.0
        return when {
            hueDeg in 335.0..360.0 || hueDeg < 22.0 -> if (l > 68.0) "Pink" else "Red"
            hueDeg in 22.0..65.0 -> if (l < 52.0) "Brown" else "Orange"
            hueDeg in 65.0..115.0 -> if (chroma < 22.0 && l > 75.0) "Cream" else "Yellow"
            hueDeg in 115.0..185.0 -> "Green"
            hueDeg in 185.0..270.0 -> "Blue"
            hueDeg in 270.0..335.0 -> if (l > 68.0) "Pink" else "Purple"
            else -> "White"
        }
    }

    /**
     * Fast live-viewfinder analysis for CameraX ImageAnalysis frames.
     * Evaluates sharpness/lighting and checks whether a distinct pill foreground
     * is centered inside the viewfinder region so the on-screen ring can glow green.
     */
    fun assessLivePillFrame(frameBitmap: Bitmap): LivePillFrameAssessment {
        val roi = cropCenterSquare(frameBitmap, fraction = CENTER_ROI_FRACTION)
        val quality = assessQuality(roi)
        val crop = cropPillForeground(roi)
        val hasReasonableSize = crop.cropped && crop.areaRatio in 0.015f..0.72f

        val (signal, message) = when {
            quality.brightness < 46f -> LiveFrameSignal.WARNING to "Too dark — turn on flash or move to light"
            quality.glareRatio > 0.25f -> LiveFrameSignal.WARNING to "Glare detected — tilt slightly"
            !hasReasonableSize -> LiveFrameSignal.SEARCHING to "Hover over one pill inside the ring"
            quality.sharpness < 20f -> LiveFrameSignal.WARNING to "Hold steady to focus"
            else -> LiveFrameSignal.READY to "Pill locked — sharp & centered"
        }
        return LivePillFrameAssessment(
            signal = signal,
            message = message,
            roiBitmap = roi,
            cropResult = crop,
            quality = quality,
        )
    }

    /**
     * Validate a newly captured enrollment photo before saving it to the user's gallery:
     * rejects blurry/dark/uncropped captures, warns if it diverges from prior photos of the
     * same medicine, and warns if it closely resembles another enrolled medicine.
     */
    fun checkEnrollmentConsistency(
        extracted: ExtractedPillPhoto,
        targetMedicine: Medicine?,
        allMedicines: List<Medicine>,
    ): EnrollmentConsistency {
        if (extracted.quality.brightness < 45f) {
            return EnrollmentConsistency(
                accepted = false,
                rejectionReason = "Photo is too dark. Move to brighter light or turn on flash and retake.",
            )
        }
        if (extracted.quality.sharpness < 22f) {
            return EnrollmentConsistency(
                accepted = false,
                rejectionReason = "Photo is too blurry. Hold steady until the ring turns green and retake.",
            )
        }
        if (!extracted.cropped) {
            return EnrollmentConsistency(
                accepted = false,
                rejectionReason = "Could not isolate the pill cleanly. Place one pill on a plain surface and retake.",
            )
        }

        val newPhoto = extracted.pillPhoto
        val qColor = newPhoto.colorHist.toFloatArray()
        val qNeural = newPhoto.neuralEmbedding.toFloatArray()
        val hasNeural = qNeural.isNotEmpty()

        fun viewSimilarity(ref: PillPhoto): Float {
            val cSim = cosineSimilarity(qColor, ref.colorHist)
            val sSim = (1f - abs(newPhoto.aspectRatio - ref.aspectRatio)).coerceIn(0f, 1f)
            val nSim = if (hasNeural) compatibleNeuralSimilarity(qNeural, ref.neuralEmbedding) else null
            return if (nSim != null) {
                combineNeuralScore(nSim, cSim, sSim, newPhoto.imprintText, ref.imprintText)
            } else {
                cSim
            }
        }

        val warnings = mutableListOf<String>()
        if (targetMedicine != null && targetMedicine.pillPhotos.isNotEmpty()) {
            val bestSame = targetMedicine.pillPhotos.maxOf { viewSimilarity(it) }
            if (bestSame < 0.58f) {
                warnings.add("Looks quite different from your other ${targetMedicine.name} photos — double-check it is the same pill.")
            } else {
                // Near-duplicate angle coaching (non-blocking so blank symmetric pills always enroll cleanly).
                val existingCount = targetMedicine.pillPhotos.size
                var maxNeuralSim = 0f
                var maxColorSim = 0f
                var maxShapeSim = 0f
                var matchedExistingImprint = false
                for (ref in targetMedicine.pillPhotos) {
                    val cSim = cosineSimilarity(qColor, ref.colorHist)
                    val sSim = (1f - abs(newPhoto.aspectRatio - ref.aspectRatio)).coerceIn(0f, 1f)
                    val nSim = if (hasNeural) (compatibleNeuralSimilarity(qNeural, ref.neuralEmbedding) ?: 0f) else cSim
                    if (nSim > maxNeuralSim) {
                        maxNeuralSim = nSim
                        maxColorSim = cSim
                        maxShapeSim = sSim
                    }
                    if (newPhoto.imprintText.length >= 2 &&
                        ref.imprintText.length >= 2 &&
                        imprintsMatch(newPhoto.imprintText, ref.imprintText)
                    ) {
                        matchedExistingImprint = true
                    }
                }
                if (existingCount >= 2 && matchedExistingImprint && maxNeuralSim >= 0.92f) {
                    warnings.add("Same imprint side detected — flip the pill over if the other side looks different.")
                } else if (maxNeuralSim >= 0.975f && maxColorSim >= 0.97f && maxShapeSim >= 0.96f) {
                    warnings.add("Very similar to a saved angle — tilt or flip the pill slightly for the next shot.")
                }
            }
        }

        val others = allMedicines.filter { it.id != targetMedicine?.id && it.pillPhotos.isNotEmpty() }
        var closestOtherName: String? = null
        var closestOtherSim = 0f
        for (other in others) {
            val sim = other.pillPhotos.maxOf { viewSimilarity(it) }
            if (sim > closestOtherSim) {
                closestOtherSim = sim
                closestOtherName = other.name
            }
        }
        if (closestOtherName != null && closestOtherSim >= 0.85f) {
            warnings.add("Looks very similar to your $closestOtherName — pill checks may say Not Sure.")
        }

        return EnrollmentConsistency(
            accepted = true,
            warning = warnings.firstOrNull(),
        )
    }

    /**
     * Summarizes multi-angle enrollment coverage (Front, Angled, Back, detected debossed imprint)
     * so seniors and caregivers can confirm both sides are enrolled at a glance.
     */
    fun summarizeEnrollment(photos: List<PillPhoto>): EnrollmentCoverageSummary {
        val imprint = photos.firstOrNull { it.imprintText.trim().length >= 2 }?.imprintText?.trim()
        return EnrollmentCoverageSummary(
            photoCount = photos.size,
            frontCaptured = photos.isNotEmpty(),
            angledCaptured = photos.size >= 2,
            backCaptured = photos.size >= 3,
            detectedImprint = imprint,
        )
    }

    /**
     * Fast in-memory pill matching for live CameraX hover verification (no disk I/O),
     * with multi-frame EMA feature smoothing to eliminate hand-shake / focus jitter.
     */
    data class LiveFeatureAccumulator(
        val neural: FloatArray,
        val color: FloatArray,
        val radial: FloatArray,
        val aspect: Float,
        val frames: Int,
    )

    fun extractLiveFeatures(context: Context, roiCrop: PillCropResult): LiveFeatureAccumulator {
        val (qColor, qRadial) = computeFeatures(roiCrop)
        // Single fast pass during live CameraX hover (model is trained with +/-180 deg rotation
        // augmentation and live EMA fuses multiple frames); final shutter uses 4-rotation TTA.
        val balancedMasked = buildForegroundGrayWorldBitmap(roiCrop)
        val qNeural = try {
            OnnxPillEmbedder.embed(context, balancedMasked) ?: FloatArray(0)
        } finally {
            if (balancedMasked !== roiCrop.maskedBitmap) balancedMasked.recycle()
        }
        return LiveFeatureAccumulator(
            neural = qNeural,
            color = qColor,
            radial = qRadial,
            aspect = roiCrop.aspectRatio,
            frames = 1,
        )
    }

    fun blendLiveFeatures(
        prev: LiveFeatureAccumulator?,
        next: LiveFeatureAccumulator,
        alpha: Float = 0.55f,
    ): LiveFeatureAccumulator {
        if (prev == null || prev.neural.size != next.neural.size || prev.color.size != next.color.size) {
            return next
        }
        val blendedNeural = FloatArray(next.neural.size) { i ->
            (1f - alpha) * prev.neural[i] + alpha * next.neural[i]
        }
        val blendedColor = FloatArray(next.color.size) { i ->
            (1f - alpha) * prev.color[i] + alpha * next.color[i]
        }
        val blendedRadial = FloatArray(next.radial.size) { i ->
            (1f - alpha) * prev.radial[i] + alpha * next.radial[i]
        }
        return LiveFeatureAccumulator(
            neural = l2Normalize(blendedNeural),
            color = l2Normalize(blendedColor),
            radial = l2Normalize(blendedRadial),
            aspect = (1f - alpha) * prev.aspect + alpha * next.aspect,
            frames = prev.frames + 1,
        )
    }

    fun matchLiveFeatures(
        features: LiveFeatureAccumulator,
        cropped: Boolean,
        quality: ImageQuality,
        medicines: List<Medicine>,
        expectedMedicineIds: Set<String> = emptySet(),
        language: AppLanguage = AppLanguage.ENGLISH,
    ): PillCheckResult? {
        val enrolled = medicines.filter { it.pillPhotos.isNotEmpty() }
        if (enrolled.isEmpty()) return null

        val hasQueryNeural = features.neural.isNotEmpty()
        val useNeuralForAll = hasQueryNeural && enrolled.all { med ->
            med.pillPhotos.any { isNeuralSizeCompatible(features.neural.size, it.neuralEmbedding.size) }
        }

        val candidates = enrolled.map { medicine ->
            scoreMedicineViews(
                medicine = medicine,
                photos = medicine.pillPhotos,
                qColor = features.color,
                qRadial = features.radial,
                qAspect = features.aspect,
                qNeural = features.neural,
                qImprint = "",
                useNeural = useNeuralForAll,
            )
        }.sortedByDescending { it.similarity }

        val expectedNames = medicines.filter { it.id in expectedMedicineIds }.map { it.name }
        val decision = decideMatch(
            candidates = candidates,
            usedNeuralModel = useNeuralForAll,
            expectedMedicineIds = expectedMedicineIds,
            expectedMedicineNames = expectedNames,
            language = language,
        )
        return PillCheckResult(
            queryPhotoPath = "",
            status = decision.status,
            matchedMedicine = decision.matchedMedicine,
            margin = decision.margin,
            candidates = candidates.take(3),
            quality = quality,
            cropped = cropped,
            usedNeuralModel = useNeuralForAll,
            spokenSummary = decision.spokenSummary,
        )
    }

    fun matchLiveBitmap(
        context: Context,
        roiCrop: PillCropResult,
        quality: ImageQuality,
        medicines: List<Medicine>,
        expectedMedicineIds: Set<String> = emptySet(),
        language: AppLanguage = AppLanguage.ENGLISH,
    ): PillCheckResult? {
        val features = extractLiveFeatures(context, roiCrop)
        return matchLiveFeatures(
            features = features,
            cropped = roiCrop.cropped,
            quality = quality,
            medicines = medicines,
            expectedMedicineIds = expectedMedicineIds,
            language = language,
        )
    }

    private fun cropCenterSquare(bitmap: Bitmap, fraction: Float): Bitmap {
        val side = max(32, (min(bitmap.width, bitmap.height) * fraction).roundToInt())
        val x = ((bitmap.width - side) / 2).coerceIn(0, max(0, bitmap.width - side))
        val y = ((bitmap.height - side) / 2).coerceIn(0, max(0, bitmap.height - side))
        return Bitmap.createBitmap(bitmap, x, y, min(side, bitmap.width - x), min(side, bitmap.height - y))
    }

    /**
     * Transparently upgrades any enrolled pill photos captured before [CURRENT_FEATURE_VERSION]
     * (e.g. before rotation-invariant embeddings, neutral background masking, and soft Lab binning).
     * Returns updated medicines list if any photo was upgraded, or null if all are up to date.
     */
    fun upgradeLegacyFeaturesIfNeeded(context: Context, medicines: List<Medicine>): List<Medicine>? {
        val needsUpgrade = medicines.any { med ->
            med.pillPhotos.any { it.featureVersion < CURRENT_FEATURE_VERSION || it.neuralEmbedding.isEmpty() }
        }
        if (!needsUpgrade) return null

        var changed = false
        val upgraded = medicines.map { med ->
            var medChanged = false
            val newPhotos = med.pillPhotos.map { ref ->
                if (ref.featureVersion < CURRENT_FEATURE_VERSION || ref.neuralEmbedding.isEmpty()) {
                    val file = File(ref.filePath)
                    val fresh = if (file.isFile) extractFromFile(context, file)?.pillPhoto else null
                    if (fresh != null) {
                        medChanged = true
                        changed = true
                        fresh
                    } else {
                        ref
                    }
                } else {
                    ref
                }
            }
            if (medChanged) med.copy(pillPhotos = newPhotos) else med
        }
        return if (changed) upgraded else null
    }

    fun fuseShutterWithLiveBurst(
        shutterNeural: FloatArray,
        shutterColor: FloatArray,
        shutterRadial: FloatArray,
        shutterAspect: Float,
        liveBurst: LiveFeatureAccumulator?,
        shutterWeight: Float = 0.65f,
    ): LiveFeatureAccumulator {
        val neuralCompatible = liveBurst != null &&
            (
                liveBurst.neural.size == shutterNeural.size ||
                    (shutterNeural.size == OnnxPillEmbedder.ENSEMBLE_DIM && liveBurst.neural.size == OnnxPillEmbedder.PRIMARY_DIM)
                )
        if (liveBurst == null ||
            liveBurst.frames < 2 ||
            !neuralCompatible ||
            liveBurst.color.size != shutterColor.size ||
            liveBurst.radial.size != shutterRadial.size
        ) {
            return LiveFeatureAccumulator(
                neural = shutterNeural,
                color = shutterColor,
                radial = shutterRadial,
                aspect = shutterAspect,
                frames = 1,
            )
        }
        val liveWeight = 1f - shutterWeight
        val fusedNeural = if (shutterNeural.size == OnnxPillEmbedder.ENSEMBLE_DIM && liveBurst.neural.size == OnnxPillEmbedder.PRIMARY_DIM) {
            // Blend fast 960-d MobileNetV3 live EMA into the primary 960-d slice while preserving
            // the 512-d DINOv2-Small ViT shutter slice at exact 40/60 CNN+ViT ensemble weighting.
            val pDim = OnnxPillEmbedder.PRIMARY_DIM
            val sDim = OnnxPillEmbedder.SECONDARY_DIM
            val shutterPrimary = l2Normalize(shutterNeural.copyOfRange(0, pDim))
            val shutterSecondary = l2Normalize(shutterNeural.copyOfRange(pDim, pDim + sDim))
            val blendedPrimary = FloatArray(pDim) { i ->
                shutterWeight * shutterPrimary[i] + liveWeight * liveBurst.neural[i]
            }
            OnnxPillEmbedder.fuseEnsembleEmbeddings(blendedPrimary, shutterSecondary)
        } else {
            l2Normalize(
                FloatArray(shutterNeural.size) { i ->
                    shutterWeight * shutterNeural[i] + liveWeight * liveBurst.neural[i]
                },
            )
        }
        val fusedColor = FloatArray(shutterColor.size) { i ->
            shutterWeight * shutterColor[i] + liveWeight * liveBurst.color[i]
        }
        val fusedRadial = FloatArray(shutterRadial.size) { i ->
            shutterWeight * shutterRadial[i] + liveWeight * liveBurst.radial[i]
        }
        return LiveFeatureAccumulator(
            neural = fusedNeural,
            color = l2Normalize(fusedColor),
            radial = l2Normalize(fusedRadial),
            aspect = shutterWeight * shutterAspect + liveWeight * liveBurst.aspect,
            frames = liveBurst.frames + 1,
        )
    }

    internal fun positionLabelFor(cx: Float, cy: Float): String {
        val row = when {
            cy < 0.36f -> "Top"
            cy > 0.64f -> "Bottom"
            else -> ""
        }
        val col = when {
            cx < 0.36f -> "left"
            cx > 0.64f -> "right"
            else -> ""
        }
        return when {
            row.isNotEmpty() && col.isNotEmpty() -> "$row $col"
            row.isNotEmpty() -> "$row center"
            col.isNotEmpty() -> col.replaceFirstChar { it.uppercaseChar() }
            else -> "Center"
        }
    }

    internal fun summarizeMultiPillFindings(
        findings: List<DetectedPillFinding>,
        expectedMedicineIds: Set<String> = emptySet(),
        expectedNames: List<String> = emptyList(),
    ): Triple<MatchStatus, Medicine?, String> {
        val matched = findings.filter { it.status == MatchStatus.MATCH && it.matchedMedicine != null }
        val wrong = findings.filter { it.status == MatchStatus.WRONG_MEDICINE && it.matchedMedicine != null }
        val unclearCount = findings.count { it.status == MatchStatus.UNCERTAIN || it.status == MatchStatus.NO_MATCH }

        val summary = when {
            matched.isNotEmpty() -> {
                val foundList = matched.joinToString(", ") { f ->
                    "${f.matchedMedicine!!.name} (${f.positionLabel.lowercase()})"
                }
                val suffix = when {
                    expectedMedicineIds.isNotEmpty() && (wrong.isNotEmpty() || unclearCount > 0) -> {
                        val otherCount = wrong.size + unclearCount
                        " $otherCount other pill${if (otherCount == 1) "" else "s"} in the photo ${if (otherCount == 1) "is" else "are"} not part of this reminder."
                    }
                    unclearCount > 0 ->
                        " $unclearCount pill${if (unclearCount == 1) "" else "s"} looked unclear — hold ${if (unclearCount == 1) "it" else "them"} closer one at a time to confirm."
                    else -> ""
                }
                "Checked ${findings.size} pills. Matched $foundList.$suffix"
            }
            wrong.isNotEmpty() -> {
                val wrongList = wrong.joinToString(", ") { f ->
                    "${f.matchedMedicine!!.name} (${f.positionLabel.lowercase()})"
                }
                val expText = if (expectedNames.isNotEmpty()) " Reminder expects ${expectedNames.joinToString(", ")}." else ""
                "Checked ${findings.size} pills, but found wrong medicine: $wrongList.$expText"
            }
            else ->
                "I see ${findings.size} pills, but none matched clearly at this distance. Hold 1 pill closer by itself to confirm."
        }

        val overallStatus = when {
            matched.isNotEmpty() -> MatchStatus.MATCH
            wrong.isNotEmpty() -> MatchStatus.WRONG_MEDICINE
            else -> MatchStatus.UNCERTAIN
        }
        val primaryMed = matched.firstOrNull()?.matchedMedicine ?: wrong.firstOrNull()?.matchedMedicine
        return Triple(overallStatus, primaryMed, summary)
    }

    private fun tryMatchMultiplePills(
        context: Context,
        queryFile: File,
        activeMedicines: List<Medicine>,
        upgradedMedicines: List<Medicine>?,
        enrolled: List<Medicine>,
        expectedMedicineIds: Set<String>,
        language: AppLanguage,
    ): PillCheckResult? {
        val fullBitmap = loadOrientedBitmap(queryFile) ?: return null
        try {
            val probs = OnnxPillSegmenter.segment(context, fullBitmap) ?: return null
            val maskSize = OnnxPillSegmenter.currentInputSize
            if (probs.size != maskSize * maskSize) return null
            val mask = BooleanArray(probs.size) { probs[it] >= 0.45f }
            val boxes = findAllPillComponents(
                mask = mask,
                workW = maskSize,
                workH = maskSize,
                minFillRatio = 0.24f,
                pixelScaleX = fullBitmap.width.toDouble() / maskSize,
                pixelScaleY = fullBitmap.height.toDouble() / maskSize,
                minAreaRatio = 0.007f,
                maxComponents = 5,
            )
            // Single pill (or none): delegate cleanly to the exact 1-pill pipeline (zero regression).
            if (boxes.size < 2) return null

            // Order pills top-to-bottom (in 3 horizontal bands), then left-to-right for natural reading.
            val orderedBoxes = boxes.sortedWith(
                compareBy<PillComponentBox> { ((it.minY + it.maxY) / 2f / maskSize * 3f).toInt() }
                    .thenBy { (it.minX + it.maxX) / 2f },
            )
            val quality = assessQuality(fullBitmap)
            val expectedNames = activeMedicines.filter { it.id in expectedMedicineIds }.map { it.name }
            var usedNeuralAny = false
            val findings = mutableListOf<DetectedPillFinding>()
            var bestOverallCandidates: List<PillCandidate> = emptyList()
            var bestTopSim = -1f

            for (box in orderedBoxes) {
                val crop = buildCropFromComponentBox(
                    bitmap = fullBitmap,
                    probs = probs,
                    maskSize = maskSize,
                    box = box,
                    padRatio = 0.20f,
                    detectedPillCount = orderedBoxes.size,
                )
                try {
                    val (qColor, qRadial) = computeFeatures(crop)
                    val balancedMasked = buildForegroundGrayWorldBitmap(crop)
                    val qNeural = try {
                        OnnxPillEmbedder.embedRotationInvariant(context, balancedMasked) ?: FloatArray(0)
                    } finally {
                        if (balancedMasked !== crop.maskedBitmap && !balancedMasked.isRecycled) balancedMasked.recycle()
                    }
                    val qImprint = extractImprintFromBitmap(
                        croppedPill = crop.bitmap,
                        aspectRatio = crop.aspectRatio,
                        majorAxisDeg = crop.majorAxisDeg,
                        context = context,
                    )
                    val useNeuralForAll = qNeural.isNotEmpty() && enrolled.all { med ->
                        med.pillPhotos.any { isNeuralSizeCompatible(qNeural.size, it.neuralEmbedding.size) }
                    }
                    if (useNeuralForAll) usedNeuralAny = true
                    val cohortBank = if (useNeuralForAll && qNeural.size == OnnxPillEmbedder.ENSEMBLE_DIM) {
                        AsNormCohort.load(context)
                    } else {
                        null
                    }
                    val queryCohortStats = cohortBank?.computeStats(qNeural)
                    val candidates = enrolled.map { medicine ->
                        scoreMedicineViews(
                            medicine = medicine,
                            photos = medicine.pillPhotos,
                            qColor = qColor,
                            qRadial = qRadial,
                            qAspect = crop.aspectRatio,
                            qNeural = qNeural,
                            qImprint = qImprint,
                            useNeural = useNeuralForAll,
                            cohortBank = cohortBank,
                            queryCohortStats = queryCohortStats,
                        )
                    }.sortedByDescending { it.similarity }

                    val decision = decideMatch(
                        candidates = candidates,
                        usedNeuralModel = useNeuralForAll,
                        expectedMedicineIds = expectedMedicineIds,
                        expectedMedicineNames = expectedNames,
                        language = language,
                    )
                    val normL = (box.minX.toFloat() / maskSize).coerceIn(0f, 1f)
                    val normT = (box.minY.toFloat() / maskSize).coerceIn(0f, 1f)
                    val normR = ((box.maxX + 1).toFloat() / maskSize).coerceIn(0f, 1f)
                    val normB = ((box.maxY + 1).toFloat() / maskSize).coerceIn(0f, 1f)
                    val topCand = candidates.firstOrNull()
                    if ((topCand?.similarity ?: -1f) > bestTopSim) {
                        bestTopSim = topCand?.similarity ?: -1f
                        bestOverallCandidates = candidates.take(3)
                    }
                    findings.add(
                        DetectedPillFinding(
                            normLeft = normL,
                            normTop = normT,
                            normRight = normR,
                            normBottom = normB,
                            positionLabel = positionLabelFor((normL + normR) * 0.5f, (normT + normB) * 0.5f),
                            status = decision.status,
                            matchedMedicine = decision.matchedMedicine,
                            topCandidate = topCand,
                            confidence = topCand?.similarity ?: 0f,
                        ),
                    )
                } finally {
                    if (crop.maskedBitmap !== crop.bitmap && !crop.maskedBitmap.isRecycled) crop.maskedBitmap.recycle()
                    if (!crop.bitmap.isRecycled) crop.bitmap.recycle()
                }
            }

            val (overallStatus, primaryMed, spokenSummary) = summarizeMultiPillFindings(
                findings = findings,
                expectedMedicineIds = expectedMedicineIds,
                expectedNames = expectedNames,
            )
            return PillCheckResult(
                queryPhotoPath = queryFile.absolutePath,
                status = overallStatus,
                matchedMedicine = primaryMed,
                margin = null,
                candidates = bestOverallCandidates,
                quality = quality,
                cropped = true,
                usedNeuralModel = usedNeuralAny,
                spokenSummary = spokenSummary,
                updatedMedicines = upgradedMedicines,
                multiPillFindings = findings,
            )
        } finally {
            if (!fullBitmap.isRecycled) fullBitmap.recycle()
        }
    }

    fun matchQuery(
        context: Context,
        queryFile: File,
        medicines: List<Medicine>,
        expectedMedicineIds: Set<String> = emptySet(),
        language: AppLanguage = AppLanguage.ENGLISH,
        liveBurstEma: LiveFeatureAccumulator? = null,
    ): PillCheckResult? {
        val upgradedMedicines = upgradeLegacyFeaturesIfNeeded(context, medicines)
        val activeMedicines = upgradedMedicines ?: medicines
        val enrolled = activeMedicines.filter { it.pillPhotos.isNotEmpty() }

        // Hybrid Multi-Pill Spotlight: if 2-5 separated pills are in frame, spotlight & verify
        // each pill in place on the full photo; for 1 pill, fall straight through to 1-pill path.
        if (enrolled.isNotEmpty()) {
            tryMatchMultiplePills(
                context = context,
                queryFile = queryFile,
                activeMedicines = activeMedicines,
                upgradedMedicines = upgradedMedicines,
                enrolled = enrolled,
                expectedMedicineIds = expectedMedicineIds,
                language = language,
            )?.let { return it }
        }

        val extracted = extractFromFile(context, queryFile) ?: return null
        // Quality-aware fusion: if tapping the shutter shook the phone (blurry or missed crop)
        // while live hover had already locked steady frames, lean more on the clean live burst EMA.
        val effectiveShutterWeight = when {
            liveBurstEma != null && liveBurstEma.frames >= 2 && (!extracted.cropped || extracted.quality.sharpness < 28f) -> 0.35f
            liveBurstEma != null && liveBurstEma.frames >= 3 -> 0.50f
            else -> 0.65f
        }
        val fused = fuseShutterWithLiveBurst(
            shutterNeural = extracted.pillPhoto.neuralEmbedding.toFloatArray(),
            shutterColor = extracted.pillPhoto.colorHist.toFloatArray(),
            shutterRadial = extracted.pillPhoto.radialProfile.toFloatArray(),
            shutterAspect = extracted.pillPhoto.aspectRatio,
            liveBurst = liveBurstEma,
            shutterWeight = effectiveShutterWeight,
        )
        val qColor = fused.color
        val qRadial = fused.radial
        val qAspect = fused.aspect
        val qNeural = fused.neural
        val qImprint = extracted.pillPhoto.imprintText
        val hasQueryNeural = qNeural.isNotEmpty()

        if (enrolled.isEmpty()) {
            return PillCheckResult(
                queryPhotoPath = queryFile.absolutePath,
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                margin = null,
                candidates = emptyList(),
                quality = extracted.quality,
                cropped = extracted.cropped,
                usedNeuralModel = hasQueryNeural,
                spokenSummary = "No pills are enrolled yet. Open a medicine and take 3 to 5 photos of its pill first.",
            )
        }

        val useNeuralForAll = hasQueryNeural && enrolled.all { med ->
            med.pillPhotos.any { isNeuralSizeCompatible(qNeural.size, it.neuralEmbedding.size) }
        }
        val cohortBank = if (useNeuralForAll && qNeural.size == OnnxPillEmbedder.ENSEMBLE_DIM) {
            AsNormCohort.load(context)
        } else {
            null
        }
        val queryCohortStats = cohortBank?.computeStats(qNeural)

        val candidates = enrolled.map { medicine ->
            scoreMedicineViews(
                medicine = medicine,
                photos = medicine.pillPhotos,
                qColor = qColor,
                qRadial = qRadial,
                qAspect = qAspect,
                qNeural = qNeural,
                qImprint = qImprint,
                useNeural = useNeuralForAll,
                cohortBank = cohortBank,
                queryCohortStats = queryCohortStats,
            )
        }.sortedByDescending { it.similarity }

        val expectedNames = activeMedicines.filter { it.id in expectedMedicineIds }.map { it.name }
        val decision = decideMatch(
            candidates = candidates,
            usedNeuralModel = useNeuralForAll,
            expectedMedicineIds = expectedMedicineIds,
            expectedMedicineNames = expectedNames,
            language = language,
        )

        return PillCheckResult(
            queryPhotoPath = queryFile.absolutePath,
            status = decision.status,
            matchedMedicine = decision.matchedMedicine,
            margin = decision.margin,
            candidates = candidates.take(3),
            quality = extracted.quality,
            cropped = extracted.cropped,
            usedNeuralModel = useNeuralForAll,
            spokenSummary = decision.spokenSummary,
            updatedMedicines = upgradedMedicines,
        )
    }

    internal fun isNeuralSizeCompatible(querySize: Int, refSize: Int): Boolean {
        if (querySize <= 0 || refSize <= 0) return false
        if (querySize == refSize) return true
        val p = OnnxPillEmbedder.PRIMARY_DIM
        val e = OnnxPillEmbedder.ENSEMBLE_DIM
        return (querySize == p && refSize == e) || (querySize == e && refSize == p)
    }

    /**
     * Computes cosine similarity between query and reference neural embeddings:
     * - Full 1,472-d vs 1,472-d -> exact 0.40*cos(MobileNetV3 v6) + 0.60*cos(DINOv2-Small ViT) ensemble similarity.
     * - Fast 960-d live hover vs 1,472-d enrolled ensemble -> L2-normalizes the primary 960-d slice
     *   so live CameraX hover stays ultra-fast (3.8 ms) with full MobileNetV3 v6 precision.
     */
    internal fun compatibleNeuralSimilarity(query: FloatArray, ref: List<Float>): Float? {
        if (!isNeuralSizeCompatible(query.size, ref.size)) return null
        if (query.size == ref.size) {
            return cosineSimilarity(query, ref)
        }
        val pDim = OnnxPillEmbedder.PRIMARY_DIM
        var dot = 0.0
        var normQ = 0.0
        var normR = 0.0
        for (i in 0 until pDim) {
            val qv = query[i].toDouble()
            val rv = ref[i].toDouble()
            dot += qv * rv
            normQ += qv * qv
            normR += rv * rv
        }
        val denom = sqrt(normQ) * sqrt(normR)
        return if (denom > 1e-6) (dot / denom).toFloat().coerceIn(-1f, 1f) else 0f
    }

    /**
     * Maps classic debossed-imprint OCR glyph twins (O<->0, I/L<->1, S<->5, B<->8, Z<->2) to a
     * shared canonical character while preserving distinct dose digits (e.g. 5 != 6 != 8).
     */
    private fun canonicalizeImprintToken(token: String): String {
        val sb = StringBuilder(token.length)
        for (ch in token) {
            sb.append(
                when (ch) {
                    'O' -> '0'
                    'I', 'L' -> '1'
                    'S' -> '5'
                    'B' -> '8'
                    'Z' -> '2'
                    else -> ch
                },
            )
        }
        return sb.toString()
    }

    private fun imprintTokensEquivalent(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length < 3 || b.length < 3) return false
        val ca = canonicalizeImprintToken(a)
        val cb = canonicalizeImprintToken(b)
        if (ca == cb) {
            // Guard against pure-digit ambiguity: require same length and never confuse two
            // different explicit numeric strings (e.g. "500" vs "800" already fail ca == cb).
            return true
        }
        // For >=4-char tokens, allow 1-character OCR slip (e.g. "PFIZER" vs "PFIZFR", "M500" vs "W500")
        // ONLY when every explicit digit sequence matches exactly (never confuse "MET500" vs "MET850").
        if (ca.length >= 4 && cb.length >= 4 && abs(ca.length - cb.length) <= 1) {
            val digitsA = a.filter { it.isDigit() }
            val digitsB = b.filter { it.isDigit() }
            if (digitsA.isNotEmpty() && digitsB.isNotEmpty() && digitsA != digitsB) {
                return false
            }
            return levenshteinDistance(ca, cb) <= 1
        }
        return false
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private val IMPRINT_DIGIT_RUN_REGEX = Regex("\\d+")

    private fun extractDigitRuns(imprint: String): List<String> =
        IMPRINT_DIGIT_RUN_REGEX.findAll(imprint).map { it.value }.toList()

    internal fun imprintsMatch(queryImprint: String, refImprint: String): Boolean {
        if (queryImprint.length < 2 || refImprint.length < 2) return false
        val qCompact = queryImprint.replace(" ", "")
        val rCompact = refImprint.replace(" ", "")
        if (imprintTokensEquivalent(qCompact, rCompact)) return true

        val qTokens = queryImprint.split(" ").filter { it.length >= 2 }
        val rTokens = refImprint.split(" ").filter { it.length >= 2 }
        if (qTokens.isEmpty() || rTokens.isEmpty()) return false

        // Safety rule: never match two multi-token/partial imprints that carry conflicting
        // numeric codes (e.g. "APO 500" vs "APO 10", "PD 155" vs "PD 156"), while only
        // canonicalizing tokens that actually contain a digit so "APO" doesn't emit a bogus "0".
        val qDigits = qTokens.filter { it.any(Char::isDigit) }
            .flatMap { extractDigitRuns(canonicalizeImprintToken(it)) }
        val rDigits = rTokens.filter { it.any(Char::isDigit) }
            .flatMap { extractDigitRuns(canonicalizeImprintToken(it)) }
        if (qDigits.isNotEmpty() && rDigits.isNotEmpty() && qDigits.toSet() != rDigits.toSet()) {
            return false
        }

        // Multi-token vs multi-token: require ALL tokens of the shorter imprint to match
        // (order-invariant for 2-line score stamps, e.g. "APO 500" vs "500 APO"), never just
        // a shared manufacturer prefix ("APO 500" vs "APO 10").
        if (qTokens.size >= 2 && rTokens.size >= 2) {
            val (shorter, longer) = if (qTokens.size <= rTokens.size) qTokens to rTokens else rTokens to qTokens
            return shorter.all { st -> longer.any { lt -> imprintTokensEquivalent(st, lt) } }
        }

        // Single-token vs multi-token (camera only read one side of a 2-line imprint):
        // only allow match when the single token carries the numeric code (if any) rather than
        // a lone manufacturer prefix like "APO" or "PD" that is shared across strengths.
        val single = if (qTokens.size == 1) qTokens[0] else rTokens[0]
        val multi = if (qTokens.size == 1) rTokens else qTokens
        val multiHasDigits = multi.any { it.any(Char::isDigit) }
        val singleHasDigits = single.any(Char::isDigit)
        if (multiHasDigits && !singleHasDigits) {
            return false
        }
        return (single.length >= 3 || singleHasDigits) &&
            multi.any { mt -> imprintTokensEquivalent(single, mt) }
    }

    /**
     * Returns true when a lone manufacturer/brand word (no digits) matches a token inside a
     * multi-token reference imprint that also contains a dosage number (e.g. "PFIZER" vs "PFIZER 100").
     * Treated as neutral (no +0.10 bonus, no -0.16 penalty) so it neither boosts the wrong strength
     * nor self-penalizes when only the brand line was legible.
     */
    private fun isPartialBrandOnlyOverlap(queryImprint: String, refImprint: String): Boolean {
        val qTokens = queryImprint.split(" ").filter { it.length >= 2 }
        val rTokens = refImprint.split(" ").filter { it.length >= 2 }
        if ((qTokens.size == 1 && rTokens.size >= 2) || (rTokens.size == 1 && qTokens.size >= 2)) {
            val single = if (qTokens.size == 1) qTokens[0] else rTokens[0]
            val multi = if (qTokens.size == 1) rTokens else qTokens
            if (single.none(Char::isDigit) && multi.any { it.any(Char::isDigit) }) {
                return multi.any { mt -> imprintTokensEquivalent(single, mt) }
            }
        }
        return false
    }

    /**
     * Combines 78% fine-tuned neural embedding + 14% Gray-World shadow-resistant Lab color +
     * 8% PCA shape, applies color/shape conflict dampening to suppress look-alikes, and
     * incorporates pill-imprint OCR match/conflict when readable on both sides.
     *
     * [penalizeImprintMismatch] should be true only when the query imprint conflicts with ALL
     * enrolled views of a medicine that have readable imprints, preventing front-vs-back
     * self-penalties (e.g. Side A "PFIZER" vs enrolled Side B "100").
     */
    internal fun combineNeuralScore(
        neuralSim: Float,
        colorSim: Float,
        shapeSim: Float,
        queryImprint: String,
        refImprint: String,
        penalizeImprintMismatch: Boolean = true,
    ): Float {
        var score = 0.78f * neuralSim + 0.14f * colorSim + 0.08f * shapeSim

        // Conflict dampening: wrong color or different pill silhouette (e.g. round vs oval)
        // must never ride ImageNet's ~0.78 white-tablet floor.
        if (colorSim < MIN_MATCH_COLOR_SIM) {
            score *= (0.72f + 0.28f * (colorSim / MIN_MATCH_COLOR_SIM))
        }
        if (shapeSim < SHAPE_DAMPEN_START) {
            val t = (shapeSim / SHAPE_DAMPEN_START).coerceIn(0f, 1f)
            score *= (0.48f + 0.52f * t * t)
        }

        // Imprint OCR boost / conflict penalty (separates identical white tablets with different debossed codes).
        // Only penalize on confident >=3-char imprints so noisy 2-char shadow artifacts ("II", "00")
        // on the shutter photo never turn a live green match into a false "Not Sure".
        if (queryImprint.length >= 2 && refImprint.length >= 2) {
            if (imprintsMatch(queryImprint, refImprint)) {
                score += 0.10f
            } else if (
                penalizeImprintMismatch &&
                queryImprint.length >= 3 &&
                refImprint.length >= 3 &&
                !isPartialBrandOnlyOverlap(queryImprint, refImprint)
            ) {
                score -= 0.16f
            }
        }
        return score.coerceIn(0f, 1f)
    }

    /**
     * Outlier-resistant top-2 view aggregation (0.70*best1 + 0.30*best2 when >=2 views exist),
     * matching ml/pill_matching.py so one noisy enrollment photo cannot dominate matching.
     */
    internal fun scoreMedicineViews(
        medicine: Medicine,
        photos: List<PillPhoto>,
        qColor: FloatArray,
        qRadial: FloatArray,
        qAspect: Float,
        qNeural: FloatArray,
        qImprint: String,
        useNeural: Boolean,
        cohortBank: AsNormCohort.Bank? = null,
        queryCohortStats: AsNormCohort.CohortStats? = null,
    ): PillCandidate {
        data class ViewScore(
            val combined: Float,
            val neural: Float?,
            val color: Float,
            val profile: Float,
            val shape: Float,
            val zScore: Float?,
        )

        // Only penalize an imprint mismatch if the query imprint conflicts with EVERY enrolled
        // view of this medicine that has a readable imprint (avoids front-vs-back self-penalty).
        val readableRefImprints = photos.map { it.imprintText }.filter { it.length >= 2 }
        val allReadableImprintsConflict = qImprint.length >= 2 &&
            readableRefImprints.isNotEmpty() &&
            readableRefImprints.none { imprintsMatch(qImprint, it) }

        val scored = photos.mapNotNull { ref ->
            val cSim = cosineSimilarity(qColor, ref.colorHist)
            val pSim = cosineSimilarity(qRadial, ref.radialProfile)
            val sSim = (1f - abs(qAspect - ref.aspectRatio)).coerceIn(0f, 1f)
            if (useNeural) {
                val nSim = compatibleNeuralSimilarity(qNeural, ref.neuralEmbedding) ?: return@mapNotNull null
                val comb = combineNeuralScore(
                    neuralSim = nSim,
                    colorSim = cSim,
                    shapeSim = sSim,
                    queryImprint = qImprint,
                    refImprint = ref.imprintText,
                    penalizeImprintMismatch = allReadableImprintsConflict,
                )
                val zVal = if (cohortBank != null && queryCohortStats != null && ref.neuralEmbedding.size == cohortBank.dim) {
                    cohortBank.computeStatsCached("${ref.filePath}#${ref.featureVersion}", ref.neuralEmbedding)?.let { refStats ->
                        cohortBank.symmetricZScore(nSim, queryCohortStats, refStats)
                    }
                } else {
                    null
                }
                ViewScore(comb, nSim, cSim, pSim, sSim, zVal)
            } else {
                ViewScore(0.55f * cSim + 0.35f * pSim + 0.10f * sSim, null, cSim, pSim, sSim, null)
            }
        }.sortedByDescending { it.combined }

        if (scored.isEmpty()) {
            return PillCandidate(medicine, 0f, null, 0f, 0f, 0f)
        }
        val top1 = scored[0]
        val top2Sim = if (scored.size >= 2) {
            0.70f * top1.combined + 0.30f * scored[1].combined
        } else {
            top1.combined
        }
        val aggColor = if (scored.size >= 2) {
            0.70f * top1.color + 0.30f * scored[1].color
        } else {
            top1.color
        }
        val aggShape = if (scored.size >= 2) {
            0.70f * top1.shape + 0.30f * scored[1].shape
        } else {
            top1.shape
        }
        var aggZ: Float? = if (scored.size >= 2 && top1.zScore != null && scored[1].zScore != null) {
            0.70f * top1.zScore + 0.30f * scored[1].zScore!!
        } else {
            top1.zScore
        }

        // Enrolled prototype centroid blending (75% top-2 view + 25% unit-normalized centroid across
        // all compatible enrolled views): suppresses single-angle noise & boosts Top-1 + Auto-Match.
        var aggSim = top2Sim
        var aggNeural = top1.neural
        if (useNeural && scored.size >= 2) {
            val compatRefs = photos.map { it.neuralEmbedding }.filter { isNeuralSizeCompatible(qNeural.size, it.size) }
            if (compatRefs.size >= 2) {
                val targetDim = min(qNeural.size, compatRefs.minOf { it.size })
                val centroid = FloatArray(targetDim)
                for (refVec in compatRefs) {
                    var normSq = 0.0
                    for (i in 0 until targetDim) {
                        val v = refVec[i].toDouble()
                        normSq += v * v
                    }
                    val invNorm = if (normSq > 1e-12) (1.0 / sqrt(normSq)).toFloat() else 0f
                    for (i in 0 until targetDim) {
                        centroid[i] += refVec[i] * invNorm
                    }
                }
                val protoNeural = compatibleNeuralSimilarity(qNeural, centroid.toList())
                if (protoNeural != null) {
                    val protoRefImprint = when {
                        allReadableImprintsConflict -> readableRefImprints.first()
                        qImprint.length >= 2 && readableRefImprints.any { imprintsMatch(qImprint, it) } -> qImprint
                        else -> ""
                    }
                    val protoCombined = combineNeuralScore(
                        neuralSim = protoNeural,
                        colorSim = aggColor,
                        shapeSim = aggShape,
                        queryImprint = qImprint,
                        refImprint = protoRefImprint,
                        penalizeImprintMismatch = allReadableImprintsConflict,
                    )
                    aggSim = 0.75f * top2Sim + 0.25f * protoCombined
                    aggNeural = 0.75f * (top1.neural ?: protoNeural) + 0.25f * protoNeural
                    val baseZ = aggZ
                    if (cohortBank != null && queryCohortStats != null && centroid.size == cohortBank.dim && baseZ != null) {
                        cohortBank.computeStats(centroid)?.let { protoStats ->
                            val protoZ = cohortBank.symmetricZScore(protoNeural, queryCohortStats, protoStats)
                            aggZ = 0.75f * baseZ + 0.25f * protoZ
                        }
                    }
                }
            }
        }
        return PillCandidate(
            medicine = medicine,
            similarity = aggSim.coerceIn(0f, 1f),
            neuralSimilarity = aggNeural?.coerceIn(0f, 1f),
            colorSimilarity = aggColor.coerceIn(0f, 1f),
            profileSimilarity = top1.profile.coerceIn(0f, 1f),
            shapeSimilarity = aggShape.coerceIn(0f, 1f),
            asNormZScore = aggZ,
        )
    }

    /**
     * Pure decision rule so safety thresholds and reminder-expected checks can be verified in JUnit.
     */
    fun decideMatch(
        candidates: List<PillCandidate>,
        usedNeuralModel: Boolean,
        expectedMedicineIds: Set<String> = emptySet(),
        expectedMedicineNames: List<String> = emptyList(),
        language: AppLanguage = AppLanguage.ENGLISH,
    ): MatchDecision {
        if (candidates.isEmpty()) {
            return MatchDecision(
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                margin = null,
                spokenSummary = "No pills are enrolled yet. Open a medicine and take 3 to 5 photos of its pill first.",
            )
        }

        val top1 = candidates[0]
        val margin = if (candidates.size > 1) top1.similarity - candidates[1].similarity else null
        val baseThreshold = if (usedNeuralModel) MATCH_THRESHOLD else FALLBACK_THRESHOLD
        val singlePillThreshold = if (usedNeuralModel) SINGLE_PILL_MATCH_THRESHOLD else SINGLE_PILL_FALLBACK_THRESHOLD

        return when {
            top1.similarity < baseThreshold -> MatchDecision(
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                margin = margin,
                spokenSummary = VoicePhrases.noMatch(language),
            )
            usedNeuralModel && top1.neuralSimilarity != null && top1.neuralSimilarity < MIN_MATCH_NEURAL_SIM -> MatchDecision(
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                margin = margin,
                spokenSummary = VoicePhrases.noMatch(language),
            )
            usedNeuralModel && top1.asNormZScore != null && top1.asNormZScore < NO_MATCH_AS_NORM_Z -> MatchDecision(
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                margin = margin,
                spokenSummary = VoicePhrases.noMatch(language),
            )
            top1.shapeSimilarity < MIN_MATCH_SHAPE_SIM || top1.colorSimilarity < MIN_MATCH_COLOR_SIM -> MatchDecision(
                status = MatchStatus.UNCERTAIN,
                matchedMedicine = null,
                margin = margin,
                spokenSummary = VoicePhrases.uncertainSingle(language, top1.medicine.name),
            )
            candidates.size == 1 && (
                top1.similarity < singlePillThreshold ||
                    top1.colorSimilarity < SINGLE_PILL_MIN_COLOR_SIM ||
                    (usedNeuralModel && top1.neuralSimilarity != null && top1.neuralSimilarity < SINGLE_PILL_MIN_NEURAL_SIM) ||
                    (usedNeuralModel && top1.asNormZScore != null && top1.asNormZScore < SINGLE_PILL_MIN_AS_NORM_Z)
                ) -> MatchDecision(
                status = MatchStatus.UNCERTAIN,
                matchedMedicine = null,
                margin = null,
                spokenSummary = VoicePhrases.uncertainSingle(language, top1.medicine.name),
            )
            candidates.size > 1 && usedNeuralModel && top1.asNormZScore != null && top1.asNormZScore < MIN_AS_NORM_Z -> MatchDecision(
                status = MatchStatus.UNCERTAIN,
                matchedMedicine = null,
                margin = margin,
                spokenSummary = VoicePhrases.uncertainSingle(language, top1.medicine.name),
            )
            margin != null && margin < MIN_MARGIN -> MatchDecision(
                status = MatchStatus.UNCERTAIN,
                matchedMedicine = null,
                margin = margin,
                spokenSummary = VoicePhrases.uncertainTwo(language, top1.medicine.name, candidates[1].medicine.name),
            )
            expectedMedicineIds.isNotEmpty() && top1.medicine.id !in expectedMedicineIds -> MatchDecision(
                status = MatchStatus.WRONG_MEDICINE,
                matchedMedicine = top1.medicine,
                margin = margin,
                spokenSummary = VoicePhrases.wrongMedicine(language, top1.medicine.name, expectedMedicineNames),
            )
            else -> {
                val med = top1.medicine
                MatchDecision(
                    status = MatchStatus.MATCH,
                    matchedMedicine = med,
                    margin = margin,
                    spokenSummary = VoicePhrases.matchConfirmed(language, med.name, med.dose, med.schedule),
                )
            }
        }
    }

    /**
     * Gentle Gray-World illuminant gain estimator (clamped [0.80, 1.25], blended 60/40) to stabilize
     * pill chromaticity between warm tungsten and cool LED home lighting.
     */
    internal fun computeGrayWorldGains(pixels: IntArray): Triple<Float, Float, Float> {
        if (pixels.isEmpty()) return Triple(1f, 1f, 1f)
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        for (c in pixels) {
            sumR += (c shr 16) and 0xFF
            sumG += (c shr 8) and 0xFF
            sumB += c and 0xFF
        }
        val invN = 1.0 / pixels.size
        val meanR = (sumR * invN).toFloat()
        val meanG = (sumG * invN).toFloat()
        val meanB = (sumB * invN).toFloat()
        val meanGray = (meanR + meanG + meanB) / 3f
        if (meanGray < 10f) return Triple(1f, 1f, 1f)
        val gainR = 0.40f + 0.60f * (meanGray / max(1f, meanR)).coerceIn(0.80f, 1.25f)
        val gainG = 0.40f + 0.60f * (meanGray / max(1f, meanG)).coerceIn(0.80f, 1.25f)
        val gainB = 0.40f + 0.60f * (meanGray / max(1f, meanB)).coerceIn(0.80f, 1.25f)
        return Triple(gainR, gainG, gainB)
    }

    /**
     * Applies unmasked Gray-World illuminant gains strictly to foreground pill pixels of [crop.maskedBitmap],
     * preserving the exact ImageNet-mean neutral background (124, 116, 104) for ONNX neural embeddings.
     */
    private fun buildForegroundGrayWorldBitmap(crop: PillCropResult): Bitmap {
        val sampleSize = 64
        val small = Bitmap.createScaledBitmap(crop.bitmap, sampleSize, sampleSize, true)
        val samplePixels = IntArray(sampleSize * sampleSize)
        small.getPixels(samplePixels, 0, sampleSize, 0, 0, sampleSize, sampleSize)
        if (small !== crop.bitmap) small.recycle()

        val (gainR, gainG, gainB) = computeGrayWorldGains(samplePixels)
        if (abs(gainR - 1f) < 0.005f && abs(gainG - 1f) < 0.005f && abs(gainB - 1f) < 0.005f) {
            return crop.maskedBitmap
        }
        val src = crop.maskedBitmap
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val c = pixels[i]
            if (c == NEUTRAL_BG_COLOR) continue
            val r = (((c shr 16) and 0xFF) * gainR).roundToInt().coerceIn(0, 255)
            val g = (((c shr 8) and 0xFF) * gainG).roundToInt().coerceIn(0, 255)
            val b = ((c and 0xFF) * gainB).roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Soft trilinear-interpolated 4x6x6 CIE Lab color histogram + radial Lab profile.
     * Uses coarser L (4 bins) to tolerate room shadows while keeping 6x6 chromaticity sharp,
     * sampling strictly foreground pill pixels when a pill mask was found.
     */
    private fun computeFeatures(crop: PillCropResult): Pair<FloatArray, FloatArray> {
        val size = 96
        val resized = Bitmap.createScaledBitmap(crop.bitmap, size, size, true)
        val pixels = IntArray(size * size)
        resized.getPixels(pixels, 0, size, 0, 0, size, size)
        if (resized !== crop.bitmap && !resized.isRecycled) resized.recycle()
        val fgMask = crop.foregroundMask?.takeIf { it.size == size * size }

        val hist = FloatArray(HIST_L_BINS * HIST_AB_BINS * HIST_AB_BINS)
        val ringSumL = DoubleArray(RADIAL_RINGS)
        val ringSumA = DoubleArray(RADIAL_RINGS)
        val ringSumB = DoubleArray(RADIAL_RINGS)
        val ringSqL = DoubleArray(RADIAL_RINGS)
        val ringSqA = DoubleArray(RADIAL_RINGS)
        val ringSqB = DoubleArray(RADIAL_RINGS)
        val ringCount = IntArray(RADIAL_RINGS)

        val cx = size / 2f
        val cy = size / 2f
        val maxRadius = size * 0.34f
        val maxLBinF = (HIST_L_BINS - 1).toFloat()
        val maxABBinF = (HIST_AB_BINS - 1).toFloat()
        val tmpL = FloatArray(1)
        val tmpA = FloatArray(1)
        val tmpB = FloatArray(1)

        val (gainR, gainG, gainB) = computeGrayWorldGains(pixels)

        for (y in 0 until size) {
            val dy = y - cy
            for (x in 0 until size) {
                val dx = x - cx
                val idx = y * size + x
                val rNorm = sqrt(dx * dx + dy * dy) / maxRadius
                val includePixel = if (fgMask != null) fgMask[idx] else (rNorm <= 1f)
                if (!includePixel) continue

                val c = pixels[idx]
                val rBal = (((c shr 16) and 0xFF) * gainR).roundToInt().coerceIn(0, 255)
                val gBal = (((c shr 8) and 0xFF) * gainG).roundToInt().coerceIn(0, 255)
                val bBal = ((c and 0xFF) * gainB).roundToInt().coerceIn(0, 255)
                rgbToLab(rBal, gBal, bBal, tmpL, tmpA, tmpB, 0)
                val lVal = tmpL[0]
                val aVal = tmpA[0]
                val bVal = tmpB[0]

                // Soft trilinear interpolation across 4x6x6 Lab bins (zero bin-edge cliffs, shadow-tolerant).
                val cl = ((lVal / 100f) * maxLBinF).coerceIn(0f, maxLBinF)
                val ca = (((aVal + 100f) / 200f) * maxABBinF).coerceIn(0f, maxABBinF)
                val cb = (((bVal + 100f) / 200f) * maxABBinF).coerceIn(0f, maxABBinF)

                val l0 = cl.toInt()
                val a0 = ca.toInt()
                val b0 = cb.toInt()
                val l1 = min(HIST_L_BINS - 1, l0 + 1)
                val a1 = min(HIST_AB_BINS - 1, a0 + 1)
                val b1 = min(HIST_AB_BINS - 1, b0 + 1)
                val fl = cl - l0
                val fa = ca - a0
                val fb = cb - b0
                val wl0 = 1f - fl
                val wa0 = 1f - fa
                val wb0 = 1f - fb

                hist[(l0 * HIST_AB_BINS + a0) * HIST_AB_BINS + b0] += wl0 * wa0 * wb0
                hist[(l0 * HIST_AB_BINS + a0) * HIST_AB_BINS + b1] += wl0 * wa0 * fb
                hist[(l0 * HIST_AB_BINS + a1) * HIST_AB_BINS + b0] += wl0 * fa * wb0
                hist[(l0 * HIST_AB_BINS + a1) * HIST_AB_BINS + b1] += wl0 * fa * fb
                hist[(l1 * HIST_AB_BINS + a0) * HIST_AB_BINS + b0] += fl * wa0 * wb0
                hist[(l1 * HIST_AB_BINS + a0) * HIST_AB_BINS + b1] += fl * wa0 * fb
                hist[(l1 * HIST_AB_BINS + a1) * HIST_AB_BINS + b0] += fl * fa * wb0
                hist[(l1 * HIST_AB_BINS + a1) * HIST_AB_BINS + b1] += fl * fa * fb

                val ring = min(RADIAL_RINGS - 1, (rNorm.coerceAtMost(1f) * RADIAL_RINGS).toInt())
                val lPos = (lVal / 100.0).coerceIn(0.0, 1.0)
                val aPos = ((aVal + 100.0) / 200.0).coerceIn(0.0, 1.0)
                val bPos = ((bVal + 100.0) / 200.0).coerceIn(0.0, 1.0)
                ringSumL[ring] += lPos
                ringSumA[ring] += aPos
                ringSumB[ring] += bPos
                ringSqL[ring] += lPos * lPos
                ringSqA[ring] += aPos * aPos
                ringSqB[ring] += bPos * bPos
                ringCount[ring]++
            }
        }

        val radial = FloatArray(RADIAL_RINGS * 6)
        for (r in 0 until RADIAL_RINGS) {
            val n = max(1, ringCount[r]).toDouble()
            val meanL = ringSumL[r] / n
            val meanA = ringSumA[r] / n
            val meanB = ringSumB[r] / n
            val stdL = sqrt(max(0.0, ringSqL[r] / n - meanL * meanL))
            val stdA = sqrt(max(0.0, ringSqA[r] / n - meanA * meanA))
            val stdB = sqrt(max(0.0, ringSqB[r] / n - meanB * meanB))
            val base = r * 6
            radial[base] = meanL.toFloat()
            radial[base + 1] = meanA.toFloat()
            radial[base + 2] = meanB.toFloat()
            radial[base + 3] = stdL.toFloat()
            radial[base + 4] = stdA.toFloat()
            radial[base + 5] = stdB.toFloat()
        }

        return l2Normalize(hist) to l2Normalize(radial)
    }

    private fun l2Normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq).toFloat()
        if (norm > 1e-6f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    private fun cosineSimilarity(a: FloatArray, b: List<Float>): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val va = a[i].toDouble()
            val vb = b[i].toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        val denom = sqrt(normA * normB)
        return if (denom > 1e-6) (dot / denom).toFloat() else 0f
    }

    private fun computeOtsuThreshold(values: FloatArray, maxVal: Float): Float {
        val bins = 64
        val hist = IntArray(bins)
        for (v in values) {
            val b = ((v / maxVal) * (bins - 1)).toInt().coerceIn(0, bins - 1)
            hist[b]++
        }
        val total = values.size.toDouble()
        var sumAll = 0.0
        for (i in 0 until bins) sumAll += i * hist[i]

        var sumB = 0.0
        var wB = 0.0
        var maxVar = -1.0
        var bestBin = bins / 2

        for (t in 0 until bins) {
            wB += hist[t]
            if (wB == 0.0) continue
            val wF = total - wB
            if (wF == 0.0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sumAll - sumB) / wF
            val betweenVar = wB * wF * (mB - mF) * (mB - mF)
            if (betweenVar > maxVar) {
                maxVar = betweenVar
                bestBin = t
            }
        }
        return (bestBin.toFloat() / (bins - 1)) * maxVal
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
    }

    private fun rgbToLab(
        r: Int,
        g: Int,
        b: Int,
        outL: FloatArray,
        outA: FloatArray,
        outB: FloatArray,
        index: Int,
    ) {
        val sr = linearizeSrgb(r / 255.0)
        val sg = linearizeSrgb(g / 255.0)
        val sb = linearizeSrgb(b / 255.0)

        val x = (sr * 0.4124564 + sg * 0.3575761 + sb * 0.1804375) / 0.95047
        val y = (sr * 0.2126729 + sg * 0.7151522 + sb * 0.0721750)
        val z = (sr * 0.0193339 + sg * 0.1191920 + sb * 0.9503041) / 1.08883

        val fx = labF(x)
        val fy = labF(y)
        val fz = labF(z)

        outL[index] = (116.0 * fy - 16.0).toFloat()
        outA[index] = (500.0 * (fx - fy)).toFloat()
        outB[index] = (200.0 * (fy - fz)).toFloat()
    }

    private fun linearizeSrgb(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun labF(t: Double): Double =
        if (t > 0.008856) cbrt(t) else (7.787 * t) + (16.0 / 116.0)
}
