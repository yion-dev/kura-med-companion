package com.medassist.app

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Structured pharmaceutical metadata decoded deterministically from a GS1 DataMatrix / GS1-128
 * barcode (0% OCR error): GTIN-14 (or canonical EAN-13), expiry date (AI 17), and lot/batch (AI 10).
 */
data class Gs1PharmaInfo(
    val gtin: String,
    val canonicalProductCode: String,
    val expiryIso: String = "",
    val expiryDisplay: String = "",
    val lot: String = "",
    val isExpired: Boolean = false,
)

/**
 * On-device helpers for blister packs and medicine boxes:
 * 1. Retail/pharma product barcode extraction (EAN-13, EAN-8, UPC-A, UPC-E, Data Matrix, Code-128)
 *    with strict filtering against URLs, short codes, and patient-ID strings, plus deterministic
 *    GS1 DataMatrix pharmaceutical parsing (GTIN-14, AI 17 Expiry Date, AI 10 Lot/Batch).
 * 2. Pure-Kotlin fallback glare suppression & local luminance normalization for shiny metallic
 *    blister foil (only triggered when original OCR has glare or low yield — zero regression on
 *    matte paper clinic labels).
 */
object PackScannerHelper {

    private val RETAIL_BARCODE_RE = Regex("^[A-Za-z0-9\\-]{8,32}$")
    // Reject Singapore NRIC/FIN patterns (e.g. S1234567A) if printed on clinic queue stickers.
    private val NRIC_LIKE_RE = Regex("^[STFGMstfgm]\\d{7}[A-Za-z]$")
    private val PAREN_GS1_GTIN_RE = Regex("""\(01\)(\d{14})""")
    private val PAREN_GS1_EXP_RE = Regex("""\(17\)(\d{6})""")
    private val PAREN_GS1_LOT_RE = Regex("""\(10\)([^(]{1,20})""")
    private const val GS_CHAR = '\u001D'

    fun createBarcodeScanner(): BarcodeScanner {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_CODE_128,
            )
            .build()
        return BarcodeScanning.getClient(opts)
    }

    /**
     * Parses a GS1 DataMatrix / GS1-128 pharmaceutical barcode string into GTIN, expiry date
     * (AI 17 YYMMDD, where DD=00 means end of month per GS1 spec), and lot/batch (AI 10).
     * Returns null if [raw] is not a valid GS1 pharma barcode.
     */
    fun parseGs1PharmaBarcode(
        raw: String?,
        today: LocalDate = LocalDate.now(),
    ): Gs1PharmaInfo? {
        val src = raw.orEmpty().trim()
        if (src.length < 16) return null

        // Format A: Human-readable parenthesized GS1, e.g. "(01)08856989000102(17)270400(10)LOT42"
        if (src.contains("(01)")) {
            val gtin = PAREN_GS1_GTIN_RE.find(src)?.groupValues?.get(1) ?: return null
            val expRaw = PAREN_GS1_EXP_RE.find(src)?.groupValues?.get(1).orEmpty()
            val lot = PAREN_GS1_LOT_RE.find(src)?.groupValues?.get(1)?.trim().orEmpty()
            return buildGs1Info(gtin, expRaw, lot, today)
        }

        // Format B: Raw GS1 DataMatrix / GS1-128 element string (optional leading ]d2 / ]C1 / FNC1 \u001D)
        var s = src
            .removePrefix("]d2")
            .removePrefix("]C1")
            .removePrefix("]e0")
            .trimStart(GS_CHAR)
        if (!s.startsWith("01") || s.length < 16) return null
        val gtin = s.substring(2, 16)
        if (!gtin.all { it.isDigit() }) return null
        // Must have at least one more GS1 AI (17/10/21/11) or GS separator to distinguish from plain numeric strings.
        if (s.length == 16) return buildGs1Info(gtin, "", "", today)

        var idx = 16
        var expRaw = ""
        var lot = ""
        var parsedExtraAi = false
        while (idx < s.length) {
            while (idx < s.length && s[idx] == GS_CHAR) idx++
            if (idx + 2 > s.length) break
            val ai = s.substring(idx, idx + 2)
            idx += 2
            when (ai) {
                "17" -> { // Expiry date YYMMDD (fixed 6 digits)
                    if (idx + 6 <= s.length && s.substring(idx, idx + 6).all { it.isDigit() }) {
                        expRaw = s.substring(idx, idx + 6)
                        idx += 6
                        parsedExtraAi = true
                    } else {
                        break
                    }
                }
                "11", "13", "15" -> { // Production / Packaging / Best-before date (fixed 6 digits)
                    if (idx + 6 <= s.length && s.substring(idx, idx + 6).all { it.isDigit() }) {
                        idx += 6
                        parsedExtraAi = true
                    } else {
                        break
                    }
                }
                "10" -> { // Batch / Lot (variable length, ends at GS or end-of-string)
                    val gsPos = s.indexOf(GS_CHAR, idx)
                    val end = if (gsPos >= 0) gsPos else s.length
                    lot = s.substring(idx, end).trim().take(20)
                    idx = if (gsPos >= 0) gsPos + 1 else s.length
                    parsedExtraAi = true
                }
                "21" -> { // Serial number (variable length, ends at GS or end-of-string)
                    val gsPos = s.indexOf(GS_CHAR, idx)
                    idx = if (gsPos >= 0) gsPos + 1 else s.length
                    parsedExtraAi = true
                }
                else -> break
            }
        }
        if (!parsedExtraAi && s.length > 16) return null
        return buildGs1Info(gtin, expRaw, lot, today)
    }

    private fun buildGs1Info(
        gtin: String,
        expRaw: String,
        lot: String,
        today: LocalDate,
    ): Gs1PharmaInfo {
        val canonical = if (gtin.length == 14 && gtin.startsWith("0")) gtin.substring(1) else gtin
        val expiryDate = parseGs1ExpiryDate(expRaw)
        val expiryIso = expiryDate?.toString().orEmpty()
        val expiryDisplay = formatGs1ExpiryDisplay(expRaw, expiryDate)
        val expired = expiryDate != null && expiryDate.isBefore(today)
        return Gs1PharmaInfo(
            gtin = gtin,
            canonicalProductCode = canonical,
            expiryIso = expiryIso,
            expiryDisplay = expiryDisplay,
            lot = lot,
            isExpired = expired,
        )
    }

    private fun parseGs1ExpiryDate(yymmdd: String): LocalDate? {
        if (yymmdd.length != 6 || !yymmdd.all { it.isDigit() }) return null
        val yy = yymmdd.substring(0, 2).toIntOrNull() ?: return null
        val mm = yymmdd.substring(2, 4).toIntOrNull() ?: return null
        val dd = yymmdd.substring(4, 6).toIntOrNull() ?: return null
        if (mm !in 1..12) return null
        val year = 2000 + yy
        val ym = YearMonth.of(year, mm)
        return try {
            if (dd == 0) ym.atEndOfMonth() else LocalDate.of(year, mm, dd)
        } catch (_: Throwable) {
            null
        }
    }

    private fun formatGs1ExpiryDisplay(yymmdd: String, date: LocalDate?): String {
        if (date == null) return ""
        val dd = yymmdd.substring(4, 6).toIntOrNull() ?: 0
        return if (dd == 0) {
            "%02d/%04d".format(date.monthValue, date.year)
        } else {
            "%02d/%02d/%04d".format(date.dayOfMonth, date.monthValue, date.year)
        }
    }

    /**
     * Normalizes and validates a raw barcode string for product/medication matching.
     * Supports GS1 DataMatrix (extracting canonical GTIN/EAN-13 so refill packs with different
     * batch/expiry still match the same medicine). Returns "" for URLs, NRICs, or invalid codes.
     */
    fun normalizeProductBarcode(raw: String?): String {
        val gs1 = parseGs1PharmaBarcode(raw)
        if (gs1 != null) return gs1.canonicalProductCode

        val cleaned = raw.orEmpty().trim().replace(" ", "")
        if (cleaned.length !in 8..32) return ""
        val lower = cleaned.lowercase()
        if (lower.startsWith("http") || lower.contains("www.") || cleaned.contains("/")) return ""
        if (NRIC_LIKE_RE.matches(cleaned)) return ""
        if (!RETAIL_BARCODE_RE.matches(cleaned)) return ""
        // Must contain at least 6 digits (GTIN / EAN / UPC / GS1 DataMatrix).
        if (cleaned.count { it.isDigit() } < 6) return ""
        // Canonicalize 0-prefixed GTIN-14 to EAN-13 so DataMatrix and linear barcodes match.
        if (cleaned.length == 14 && cleaned.startsWith("0") && cleaned.all { it.isDigit() }) {
            return cleaned.substring(1)
        }
        return cleaned.uppercase()
    }

    /**
     * Picks the highest-priority valid retail/pharma barcode from ML Kit detections.
     * Preserves raw GS1 DataMatrix payloads (including expiry/lot AIs) when present so callers can
     * decode expiry warnings deterministically, while returning normalized codes for linear barcodes.
     */
    fun extractProductBarcode(barcodes: List<Barcode>): String {
        if (barcodes.isEmpty()) return ""
        val prioritized = barcodes.sortedBy { b ->
            when (b.format) {
                Barcode.FORMAT_DATA_MATRIX -> 0
                Barcode.FORMAT_EAN_13 -> 1
                Barcode.FORMAT_UPC_A -> 2
                Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_E -> 3
                Barcode.FORMAT_CODE_128 -> 4
                else -> 9
            }
        }
        for (barcode in prioritized) {
            val raw = barcode.rawValue.orEmpty().trim()
            if (parseGs1PharmaBarcode(raw) != null) return raw
            val valid = normalizeProductBarcode(raw)
            if (valid.isNotEmpty()) return valid
        }
        return ""
    }

    /**
     * Fast tile-based local contrast normalization (CLAHE-style) + specular glare compression
     * for shiny metallic aluminum blister strips. Keeps runtime ~15-25ms with zero OpenCV dependency.
     *
     * IMPORTANT: Call only as a fallback when original OCR didn't cleanly match or glareRatio > 0.12.
     */
    fun enhanceFoilForOcr(src: Bitmap, maxDimension: Int = 1024): Bitmap {
        val longest = max(src.width, src.height)
        val working = if (longest > maxDimension) {
            val s = maxDimension.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                src,
                max(32, (src.width * s).roundToInt()),
                max(32, (src.height * s).roundToInt()),
                true,
            )
        } else {
            src
        }

        val w = working.width
        val h = working.height
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            // Mild highlight compression softens blown-out silver foil glare above 225.
            val rawY = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
            luma[i] = if (rawY > 225) 225 + ((rawY - 225) / 2) else rawY
        }

        // 4x4 grid CLAHE with clip limit to boost low-contrast foil lettering without amplifying flat noise.
        val gridX = 4
        val gridY = 4
        val tileW = max(1, (w + gridX - 1) / gridX)
        val tileH = max(1, (h + gridY - 1) / gridY)
        val luts = Array(gridY) { Array(gridX) { IntArray(256) } }

        for (ty in 0 until gridY) {
            val y0 = ty * tileH
            val y1 = min(h, y0 + tileH)
            for (tx in 0 until gridX) {
                val x0 = tx * tileW
                val x1 = min(w, x0 + tileW)
                val hist = IntArray(256)
                var count = 0
                for (y in y0 until y1) {
                    val row = y * w
                    for (x in x0 until x1) {
                        hist[luma[row + x]]++
                        count++
                    }
                }
                if (count == 0) {
                    for (v in 0..255) luts[ty][tx][v] = v
                    continue
                }
                val clipLimit = max(4, (count * 2.5f / 256f).roundToInt())
                var excess = 0
                for (v in 0..255) {
                    if (hist[v] > clipLimit) {
                        excess += hist[v] - clipLimit
                        hist[v] = clipLimit
                    }
                }
                val addPerBin = excess / 256
                val rem = excess % 256
                for (v in 0..255) {
                    hist[v] += addPerBin + if (v < rem) 1 else 0
                }
                var cdf = 0
                var cdfMin = -1
                val lut = luts[ty][tx]
                for (v in 0..255) {
                    cdf += hist[v]
                    if (cdfMin < 0 && cdf > 0) cdfMin = cdf
                    val denom = max(1, count - max(0, cdfMin))
                    lut[v] = (((cdf - max(0, cdfMin)) * 255f) / denom).roundToInt().coerceIn(0, 255)
                }
            }
        }

        val outPixels = IntArray(pixels.size)
        for (y in 0 until h) {
            val fy = ((y + 0.5f) / tileH) - 0.5f
            val ty0 = fy.toInt().coerceIn(0, gridY - 1)
            val ty1 = min(gridY - 1, ty0 + 1)
            val wy = (fy - ty0).coerceIn(0f, 1f)
            val row = y * w
            for (x in 0 until w) {
                val fx = ((x + 0.5f) / tileW) - 0.5f
                val tx0 = fx.toInt().coerceIn(0, gridX - 1)
                val tx1 = min(gridX - 1, tx0 + 1)
                val wx = (fx - tx0).coerceIn(0f, 1f)

                val v = luma[row + x]
                val top = luts[ty0][tx0][v] * (1f - wx) + luts[ty0][tx1][v] * wx
                val bot = luts[ty1][tx0][v] * (1f - wx) + luts[ty1][tx1][v] * wx
                val eq = (top * (1f - wy) + bot * wy).roundToInt().coerceIn(0, 255)
                // Slight high-contrast grayscale output is optimal for metallic foil OCR.
                outPixels[row + x] = (0xFF shl 24) or (eq shl 16) or (eq shl 8) or eq
            }
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Merges OCR lines from original and glare-enhanced passes while removing duplicates.
     */
    fun mergeOcrPassTexts(originalText: String, enhancedText: String): String {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<String>()
        for (block in listOf(originalText, enhancedText)) {
            block.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    val key = line.lowercase().replace(Regex("\\s+"), " ")
                    if (seen.add(key)) out.add(line)
                }
        }
        return out.joinToString("\n")
    }
}
