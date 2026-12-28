package com.medassist.app

/**
 * Structured on-device parser for messy pharmacy, polyclinic, and OTC medicine labels.
 *
 * Extracts best-effort [name], [dose], [schedule], and [expiry] from raw OCR text
 * while skipping clinic headers, addresses, patient names, and boilerplate warnings.
 * All fields remain editable by the user before saving.
 */
data class ParsedLabel(
    val name: String,
    val dose: String,
    val schedule: String,
    val brandName: String = "",
    val purpose: String = "",
    val expiry: String = "",
    val pillType: String = "Tablet",
    val quantityPerDose: String = "1",
    val routineSlots: List<String> = listOf("Morning"),
    val nameLowConfidence: Boolean = false,
    val doseLowConfidence: Boolean = false,
    val scheduleLowConfidence: Boolean = false,
)

data class BottleCandidateScore(
    val medicine: Medicine,
    val confidence: Float,
)

data class BottleMatchResult(
    val status: MatchStatus,
    val matchedMedicine: Medicine?,
    val detectedText: String,
    val spokenSummary: String,
    val candidates: List<BottleCandidateScore> = emptyList(),
    val expiryWarning: String? = null,
)

object LabelParser {

    private val DOSE_REGEX = Regex(
        """(?i)\b\d+(?:\.\d+)?\s*(?:mg|mcg|ug|µg|g|ml|iu|%)(?:\s*/\s*\d+(?:\.\d+)?\s*(?:mg|mcg|ug|µg|g|ml|iu|%))?\b""",
    )

    private val EXPIRY_REGEX = Regex(
        """(?i)\b(?:exp(?:iry|iration)?|use\s+by|best\s+before)\s*[:#.-]?\s*([A-Z0-9/-]{3,14})\b""",
    )

    private val DOSAGE_FORM_REGEX = Regex(
        """(?i)\b(?:film[\s-]?coated|enteric[\s-]?coated|extended[\s-]?release|sustained[\s-]?release|modified[\s-]?release|chewable|effervescent|soluble|oral|tablets?|tabs?|capsules?|caps?|caplets?|syrup|suspension|solution|cream|ointment|gel|drops?|inhaler|spray|sachets?|lozenges?|patches?|pills?|s/c|f/c|fc)\b""",
    )

    private val QUANTITY_PACK_REGEX = Regex(
        """(?i)(?:\(\s*\d+\s*['’]?s\s*\)|\b\d+\s*(?:tablets?|tabs?|capsules?|caps?|caplets?|sachets?|patches?|ml|g)\s*(?:pack|bottle|box|strip)?\b)""",
    )

    private val HEADER_OR_NOISE_REGEX = Regex(
        """(?i)\b(?:polyclinic|polyclinics|singhealth|national\s+healthcare|nhg|nup|hospital|pharmacy|guardian|watsons|unity|clinic|medical\s+centre|medical\s+center|healthcare|pte\s+ltd|singapore\s*\d{6}|blk\s+\d+|road|rd\b|avenue|ave\b|street|st\b|tel\s*[:.]|fax\s*[:.]|www\.|http|patient|nric|fin\b|dispensed|date\s*:|refill|rx\s*#?|lot\s*[:#]|batch\s*[:#]|keep\s+out\s+of\s+reach|store\s+below|store\s+in|for\s+external|caution|warning|warnings|active\s+ingredient|directions?\s*:?|instructions?\s*:?|mfg|manufactured|distributed|licence|license|reg\s*no)\b""",
    )

    private val PATIENT_SALUTATION_REGEX = Regex(
        """(?i)^(?:mr|mrs|ms|mdm|madam|dr|prof)\.?\s+[a-z]""",
    )

    private val INSTRUCTION_LINE_REGEX = Regex(
        """(?i)(?:\b(?:take|swallow|chew|apply|insert|inhale|dissolve|shake|instill|use|drink|do\s+not|avoid|may\s+cause|drowsiness|complete\s+the\s+course|if\s+needed|when\s+necessary|as\s+directed|every\s+\d+|once|twice|three\s+times|four\s+times|daily|a\s+day|before\s+(?:food|meals?)|after\s+(?:food|meals?)|with\s+(?:food|meals?|water)|at\s+(?:night|bedtime)|arahan|dewasa|kanak|makan|telan|kunyah|sapu|biji|kapsul|sudu|setiap\s+\d+(?:\s*(?:atau|hingga|-)\s*\d+)?\s*jam|kali\s+sehari|sehari|selepas\s+makan|lepas\s+makan|sebelum\s+makan|bersama\s+makan(?:an)?|perut\s+kosong|sebelum\s+tidur|waktu\s+tidur|bila\s+perlu|apabila\s+perlu|jika\s+perlu|tidak\s+melebihi|pagi|tengah\s*hari|petang|malam)\b|每日|每天|一天[一二两兩三四1-4]次|每次|饭前|飯前|饭后|飯後|餐前|餐后|餐後|空腹|睡前|临睡前|臨睡前|早晚|服用|口服|每\s*\d+(?:\s*(?:[-到至或~])\s*\d+)?\s*(?:个|個)?小[时時]|必要[时時]|需要[时時]|剂量|劑量|用法|รับประทาน|ครั้งละ|วันละ|ทุก\s*[0-9๑-๙]+|หลังอาหาร|ก่อนอาหาร|พร้อมอาหาร|ท้องว่าง|ก่อนนอน|เช้า|กลางวัน|เย็น|เมื่อมีอาการ|เวลาปวด|เวลาไข้|วิธีใช้|เม็ด|แคปซูล|ช้อนชา)""",
    )

    private val DATE_ONLY_REGEX = Regex(
        """^\s*\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\s*$""",
    )

    private val QUANTITY_DOSE_REGEX = Regex(
        """(?i)\b(?:(?:take|makan|telan|ambil)\s+)?(\d+(?:\.\d+)?(?:\s*(?:to|hingga|-)\s*\d+(?:\.\d+)?)?)\s*(tablets?|tabs?|capsules?|caps?|caplets?|pills?|drops?|puffs?|sachets?|teaspoons?|spoonfuls?|biji|kapsul|sudu(?:\s+teh)?|titis|paket|ml)\b""",
    )

    private val CHINESE_QUANTITY_DOSE_REGEX = Regex(
        """(?:每次|服用|口服|成人[:：\s]*)?([1-9一二两兩三四](?:\s*(?:[-到至~])\s*[1-9一二两兩三四])?)\s*(片|粒|颗|顆|胶囊|膠囊|包|袋|毫升|ml|mL)""",
    )

    private val THAI_QUANTITY_DOSE_REGEX = Regex(
        """(?:ครั้งละ|รับประทาน|ทาน|กิน)?\s*([1-9๑-๙](?:\.\d)?(?:\s*(?:[-ถึง~])\s*[1-9๑-๙](?:\.\d)?)?)\s*(เม็ด|แคปซูล|ช้อนชา|ซอง|หยด|มล\.?)""",
    )

    private val EVERY_HOURS_REGEX = Regex(
        """(?i)\bevery\s+(\d+(?:\s*(?:to|-)\s*\d+)?)\s*(hours?|hrs?|days?|weeks?)\b""",
    )

    private val MALAY_EVERY_HOURS_REGEX = Regex(
        """(?i)\bsetiap\s+(\d+(?:\s*(?:atau|hingga|-)\s*\d+)?)\s*(jam|hari|minggu)\b""",
    )

    private val CHINESE_EVERY_HOURS_REGEX = Regex(
        """每\s*(\d+(?:\s*(?:[-到至或~])\s*\d+)?)\s*(?:个|個)?小[时時]""",
    )

    private val THAI_EVERY_HOURS_REGEX = Regex(
        """ทุก\s*([0-9๑-๙]+(?:\s*(?:[-ถึงหรือ~])\s*[0-9๑-๙]+)?)\s*(?:ชั่วโมง|ชม\.?)""",
    )

    private val BEDTIME_EXPLICIT_REGEX = Regex(
        """(?i)\b(?:at\s+bedtime|bedtime|before\s+sleep|at\s+night|every\s+night|nocte)\b""",
    )

    // Matches Singapore pharmacy abbreviation "ON" (omni nocte) without false-matching
    // English prepositional phrases like "on an empty stomach" or "on alternate days".
    private val BEDTIME_ON_ABBREV_REGEX = Regex(
        """(?-i:\bON\b)(?!\s+(?i:a|an|the|your|alternate|empty|full|monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun|day|days|top|skin|affected|each|every|both|either|one|two|three|this|that)\b)""",
    )

    private val PRESERVED_TOKENS = setOf(
        "HCl", "XR", "SR", "ER", "CR", "MR", "DR", "XL", "LA", "IR", "OD", "IV", "IM",
        "B1", "B2", "B6", "B12", "D2", "D3", "K2", "CoQ10", "EPA", "DHA",
    )

    fun parse(rawText: String): ParsedLabel {
        val lines = rawText
            .lineSequence()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.isEmpty()) {
            return ParsedLabel(name = "", dose = "", schedule = "", expiry = "")
        }

        val fullText = lines.joinToString("\n")
        val dose = extractDose(lines)
        val expiry = extractExpiry(fullText)
        val schedule = extractSchedule(lines)
        val (rawName, nameScore) = extractMedicineNameWithScore(lines)
        val resolved = DrugCatalog.resolve(rawName)
        val finalName = resolved?.genericName ?: rawName
        val brandName = resolved?.matchedBrand.orEmpty()
        val purpose = resolved?.purpose.orEmpty()
        val pillType = extractPillType(fullText)
        val quantityPerDose = extractQuantityPerDose(lines)
        val routineSlots = DefaultRoutines.inferSlotsFromSchedule(schedule)

        return ParsedLabel(
            name = finalName,
            dose = dose,
            schedule = schedule,
            brandName = brandName,
            purpose = purpose,
            expiry = expiry,
            pillType = pillType,
            quantityPerDose = quantityPerDose,
            routineSlots = routineSlots,
            nameLowConfidence = finalName.isBlank() || (resolved == null && nameScore < 35),
            doseLowConfidence = dose.isBlank(),
            scheduleLowConfidence = schedule.isBlank(),
        )
    }

    /**
     * Parses a multi-medicine doctor's prescription or clinic summary sheet into individual
     * [ParsedLabel] items by grouping each medication line with its following instruction line(s).
     */
    fun parsePrescription(rawText: String): List<ParsedLabel> {
        val lines = rawText
            .lineSequence()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val cleanedLines = lines.map { line ->
            // Strip leading list numbering like "1.", "2)", "•", "-"
            line.replace(Regex("""^\s*(?:\d+[.)]\s*|[•\-*]\s+)"""), "").trim()
        }.filter { it.isNotEmpty() }

        val drugStartIndices = mutableListOf<Int>()
        for ((idx, line) in cleanedLines.withIndex()) {
            if (DATE_ONLY_REGEX.matches(line)) continue
            if (PATIENT_SALUTATION_REGEX.containsMatchIn(line)) continue
            if (HEADER_OR_NOISE_REGEX.containsMatchIn(line)) continue
            if (INSTRUCTION_LINE_REGEX.containsMatchIn(line) && !DOSE_REGEX.containsMatchIn(line)) continue

            val hasDose = DOSE_REGEX.containsMatchIn(line)
            val hasForm = DOSAGE_FORM_REGEX.containsMatchIn(line)
            val stripped = cleanNameCandidate(line)
            val letterCount = stripped.count { it.isLetter() }
            if ((hasDose || hasForm) && letterCount >= 3) {
                drugStartIndices.add(idx)
            }
        }

        if (drugStartIndices.size <= 1) {
            val single = parse(rawText)
            return if (single.name.isNotBlank()) listOf(single) else emptyList()
        }

        val items = mutableListOf<ParsedLabel>()
        for (i in drugStartIndices.indices) {
            val start = drugStartIndices[i]
            val end = if (i + 1 < drugStartIndices.size) drugStartIndices[i + 1] else cleanedLines.size
            val chunk = cleanedLines.subList(start, end).joinToString("\n")
            val parsed = parse(chunk)
            if (parsed.name.isNotBlank()) {
                items.add(parsed)
            }
        }
        return items.distinctBy { "${it.name.lowercase()}|${it.dose.lowercase()}" }
    }

    /**
     * Deterministic on-device barcode match for blister strips & medicine boxes (EAN-13/UPC/DataMatrix).
     * Returns null when barcode is empty, unrecognized, or duplicated across >=2 medicines so the
     * caller cleanly falls back to glare-resistant OCR instead of guessing.
     */
    fun matchPackBarcode(
        rawBarcode: String,
        medicines: List<Medicine>,
        expectedMedicineIds: Set<String> = emptySet(),
        language: AppLanguage = AppLanguage.ENGLISH,
        today: java.time.LocalDate = java.time.LocalDate.now(),
    ): BottleMatchResult? {
        val gs1 = PackScannerHelper.parseGs1PharmaBarcode(rawBarcode, today = today)
        val norm = gs1?.canonicalProductCode ?: PackScannerHelper.normalizeProductBarcode(rawBarcode)
        if (norm.isEmpty() || medicines.isEmpty()) return null

        val matching = medicines.filter { med ->
            val saved = PackScannerHelper.normalizeProductBarcode(med.barcode)
            saved.isNotEmpty() && saved == norm
        }
        // Safety guard: never guess if two medicines somehow share the same barcode.
        if (matching.size != 1) return null

        val med = matching.first()
        val expectedNames = medicines.filter { it.id in expectedMedicineIds }.map { it.name }
        val candidates = listOf(BottleCandidateScore(med, 1.0f))
        val expiredPrefix = if (gs1?.isExpired == true && gs1.expiryDisplay.isNotBlank()) {
            "Warning: this pack expired on ${gs1.expiryDisplay}. Please check with a pharmacist before taking it. "
        } else {
            ""
        }
        val expiryWarning = if (gs1?.isExpired == true && gs1.expiryDisplay.isNotBlank()) {
            "EXPIRED PACK (${gs1.expiryDisplay}) — Do not take without checking with a pharmacist."
        } else {
            null
        }
        val detectedMeta = buildString {
            append("Barcode $norm")
            if (gs1 != null && gs1.expiryDisplay.isNotBlank()) {
                append(if (gs1.isExpired) " · EXPIRED ${gs1.expiryDisplay}" else " · EXP ${gs1.expiryDisplay}")
            }
            if (gs1 != null && gs1.lot.isNotBlank()) {
                append(" · Lot ${gs1.lot}")
            }
        }

        if (expectedMedicineIds.isNotEmpty() && med.id !in expectedMedicineIds) {
            return BottleMatchResult(
                status = MatchStatus.WRONG_MEDICINE,
                matchedMedicine = med,
                detectedText = detectedMeta,
                spokenSummary = expiredPrefix + VoicePhrases.wrongMedicine(language, med.name, expectedNames),
                candidates = candidates,
                expiryWarning = expiryWarning,
            )
        }
        val qtyInfo = med.formattedQuantity()
        val doseAndQty = listOf(qtyInfo, med.dose).filter { it.isNotBlank() }.joinToString(", ")
        return BottleMatchResult(
            status = MatchStatus.MATCH,
            matchedMedicine = med,
            detectedText = detectedMeta,
            spokenSummary = expiredPrefix + VoicePhrases.matchConfirmed(language, med.name, doseAndQty, med.schedule),
            candidates = candidates,
            expiryWarning = expiryWarning,
        )
    }

    /**
     * Matches live or captured bottle/blister-pack OCR text against the user's enrolled medicines,
     * supporting liquids, inhalers, foil blister strips (with capped repeated-token boosting),
     * and identical white tablets.
     */
    fun matchBottleOcr(
        rawOcrText: String,
        medicines: List<Medicine>,
        expectedMedicineIds: Set<String> = emptySet(),
        language: AppLanguage = AppLanguage.ENGLISH,
    ): BottleMatchResult {
        if (rawOcrText.isBlank() || medicines.isEmpty()) {
            return BottleMatchResult(
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                detectedText = rawOcrText,
                spokenSummary = VoicePhrases.noMatch(language),
            )
        }
        val parsed = parse(rawOcrText)
        // Include canonical resolved generic (e.g. "SARA 500MG" -> "Paracetamol") so local Thai/SEA
        // trade packs match an enrolled generic medicine while keeping strict strength penalties.
        val enrichedOcr = if (parsed.name.isNotBlank() && parsed.brandName.isNotBlank()) {
            "$rawOcrText ${parsed.name}"
        } else {
            rawOcrText
        }
        val normOcr = enrichedOcr.lowercase().replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val normWords = normOcr.split(" ").filter { it.isNotBlank() }
        val normWordSet = normWords.toSet()

        data class ScoredMed(val med: Medicine, val score: Float, val doseConflict: Boolean)

        val ocrDoses = buildSet {
            DOSE_REGEX.findAll(rawOcrText).forEach { m ->
                val norm = normalizeDoseToken(m.value)
                if (norm.isNotBlank()) add(norm)
            }
            val parsedDoseNorm = normalizeDoseToken(parsed.dose)
            if (parsedDoseNorm.isNotBlank()) add(parsedDoseNorm)
        }

        val scored = medicines.map { med ->
            val aliasCandidates = DrugCatalog.allSearchNames(med)
            var bestNameScore = 0f
            var maxRepeatHits = 0
            for (alias in aliasCandidates) {
                val tokens = alias.lowercase()
                    .replace(Regex("[^a-z0-9\\s]"), " ")
                    .split(" ")
                    .filter { it.length >= 3 && it !in setOf("hcl", "tab", "cap", "tablet", "capsule") }
                if (tokens.isEmpty()) continue
                val hits = tokens.count { token ->
                    tokenMatchesOcr(token, normWords, normWordSet)
                }
                val ratio = hits.toFloat() / tokens.size.toFloat()
                if (ratio > bestNameScore) bestNameScore = ratio

                // Count repeated intact hits on tiled blister foil (e.g. "PARACAP" printed 6x).
                if (ratio >= 0.8f) {
                    val primaryToken = tokens.maxByOrNull { it.length }.orEmpty()
                    if (primaryToken.length >= 4) {
                        val occurrences = normWords.count { w ->
                            w == primaryToken ||
                                (primaryToken.length >= 5 && (w.startsWith(primaryToken) || w.endsWith(primaryToken) || editDistanceAtMostOne(primaryToken, w)))
                        }
                        if (occurrences > maxRepeatHits) maxRepeatHits = occurrences
                    }
                }
            }

            // Capped foil repetition boost (+0.08 max) helps noisy/torn strips without overriding dose mismatches.
            val foilRepeatBonus = when {
                bestNameScore < 0.6f -> 0f
                maxRepeatHits >= 3 -> 0.08f
                maxRepeatHits == 2 -> 0.04f
                else -> 0f
            }

            val doseNormMed = normalizeDoseToken(med.dose)
            val hasExactDoseMatch = doseNormMed.isNotBlank() && doseNormMed in ocrDoses
            val doseConflict = doseNormMed.isNotBlank() && ocrDoses.isNotEmpty() && !hasExactDoseMatch
            val doseBonus = when {
                doseNormMed.isBlank() -> 0f
                hasExactDoseMatch -> 0.20f
                doseConflict -> -0.45f
                else -> 0f
            }
            ScoredMed(
                med = med,
                score = (bestNameScore + foilRepeatBonus + doseBonus).coerceIn(0f, 1.2f),
                doseConflict = doseConflict,
            )
        }.sortedByDescending { it.score }

        val top1 = scored[0]
        val top2Score = scored.getOrNull(1)?.score ?: 0f
        val expectedNames = medicines.filter { it.id in expectedMedicineIds }.map { it.name }
        val rankedCandidates = scored.take(3)
            .filter { it.score > 0.05f }
            .map { BottleCandidateScore(it.med, (it.score / 1.2f).coerceIn(0f, 1f)) }

        return when {
            top1.doseConflict && top1.score >= 0.35f -> {
                val scannedDoseLabel = parsed.dose.ifBlank { ocrDoses.firstOrNull().orEmpty() }
                BottleMatchResult(
                    status = MatchStatus.UNCERTAIN,
                    matchedMedicine = null,
                    detectedText = rawOcrText,
                    spokenSummary = "Caution: this pack reads $scannedDoseLabel, which does not match your saved ${top1.med.name} ${top1.med.dose}. Please check the strength before taking it.",
                    candidates = rankedCandidates,
                )
            }
            top1.score < 0.65f -> BottleMatchResult(
                status = MatchStatus.NO_MATCH,
                matchedMedicine = null,
                detectedText = rawOcrText,
                spokenSummary = VoicePhrases.noMatch(language),
                candidates = rankedCandidates,
            )
            scored.size > 1 && (top1.score - top2Score) < 0.15f -> BottleMatchResult(
                status = MatchStatus.UNCERTAIN,
                matchedMedicine = null,
                detectedText = rawOcrText,
                spokenSummary = VoicePhrases.uncertainTwo(language, top1.med.name, scored[1].med.name),
                candidates = rankedCandidates,
            )
            expectedMedicineIds.isNotEmpty() && top1.med.id !in expectedMedicineIds -> BottleMatchResult(
                status = MatchStatus.WRONG_MEDICINE,
                matchedMedicine = top1.med,
                detectedText = rawOcrText,
                spokenSummary = VoicePhrases.wrongMedicine(language, top1.med.name, expectedNames),
                candidates = rankedCandidates,
            )
            else -> {
                val med = top1.med
                val qtyInfo = med.formattedQuantity()
                val doseAndQty = listOf(qtyInfo, med.dose).filter { it.isNotBlank() }.joinToString(", ")
                BottleMatchResult(
                    status = MatchStatus.MATCH,
                    matchedMedicine = med,
                    detectedText = rawOcrText,
                    spokenSummary = VoicePhrases.matchConfirmed(language, med.name, doseAndQty, med.schedule),
                    candidates = rankedCandidates,
                )
            }
        }
    }

    private fun normalizeDoseToken(raw: String): String {
        val compact = raw.lowercase()
            .replace("µg", "mcg")
            .replace("ug", "mcg")
            .replace(Regex("\\s+"), "")
            .trim()
        if (compact.isBlank()) return ""
        // Normalize "5.0mg" -> "5mg" so equivalent numeric strengths match cleanly.
        return compact.replace(Regex("(\\d+)\\.0+(?=[a-z%])"), "$1")
    }

    /**
     * When a scanned bottle or blister pack is NOT in the user's saved cabinet (NO_MATCH),
     * identifies it offline via Thai NLEM 2567 + SEA DrugCatalog and runs live allergy and
     * duplicate-ingredient checks against the user's profile and saved medicines.
     */
    fun identifyUnenrolledPack(
        rawOcrText: String,
        barcode: String = "",
        savedMedicines: List<Medicine> = emptyList(),
        userAllergies: List<String> = emptyList(),
        userConditions: List<String> = emptyList(),
        today: java.time.LocalDate = java.time.LocalDate.now(),
    ): RecognizedPackInfo? {
        if (rawOcrText.isBlank()) return null
        val parsed = parse(rawOcrText)
        if (parsed.name.isBlank()) return null

        val lookupTerm = parsed.brandName.ifBlank { parsed.name }
        val catalogHit = DrugCatalog.resolve(lookupTerm) ?: DrugCatalog.resolve(parsed.name)
        val hasConfidentIdentification = catalogHit != null ||
            parsed.purpose.isNotBlank() ||
            (!parsed.nameLowConfidence && parsed.dose.isNotBlank())
        if (!hasConfidentIdentification) return null

        val allergyConflict = DrugCatalog.findAllergyConflict(lookupTerm, userAllergies, userConditions)
            ?: DrugCatalog.findAllergyConflict(parsed.name, userAllergies, userConditions)
        val duplicateMed = DrugCatalog.findDuplicateActiveIngredient(lookupTerm, savedMedicines)
            ?: DrugCatalog.findDuplicateActiveIngredient(parsed.name, savedMedicines)
        val gs1 = PackScannerHelper.parseGs1PharmaBarcode(barcode, today = today)
        val expiryWarning = if (gs1?.isExpired == true && gs1.expiryDisplay.isNotBlank()) {
            "EXPIRED PACK (${gs1.expiryDisplay}) — Do not take without checking with a pharmacist."
        } else {
            null
        }

        return RecognizedPackInfo(
            parsed = parsed,
            rawOcrText = rawOcrText,
            barcode = PackScannerHelper.normalizeProductBarcode(barcode),
            allergyConflict = allergyConflict,
            duplicateMedicineName = duplicateMed?.name,
            expiryWarning = expiryWarning,
        )
    }

    /**
     * Word-boundary-aware OCR token match: short 3-4 character tokens must match a whole word
     * (preventing e.g. "pan" matching "company" or "ace" matching "surface"), while longer
     * drug tokens (>= 5 chars) also allow prefix/suffix OCR merges and 1-character typos.
     */
    private fun tokenMatchesOcr(
        token: String,
        normWords: List<String>,
        normWordSet: Set<String>,
    ): Boolean {
        if (token in normWordSet) return true
        if (token.length < 5) return false
        return normWords.any { word ->
            word.startsWith(token) ||
                word.endsWith(token) ||
                (token.length >= 6 && word.contains(token)) ||
                (word.length in (token.length - 1)..(token.length + 1) && editDistanceAtMostOne(token, word))
        }
    }

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                if (++edits > 1) return false
                when {
                    a.length > b.length -> i++
                    b.length > a.length -> j++
                    else -> {
                        i++
                        j++
                    }
                }
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }

    private fun normalizeChineseNumberRange(raw: String): String {
        return raw
            .replace("一", "1")
            .replace("二", "2")
            .replace("两", "2")
            .replace("兩", "2")
            .replace("三", "3")
            .replace("四", "4")
            .replace(Regex("\\s*[到至~]\\s*"), "-")
            .replace(Regex("\\s+"), "")
            .trim()
    }

    private fun normalizeThaiDigits(raw: String): String {
        return raw
            .replace('๐', '0')
            .replace('๑', '1')
            .replace('๒', '2')
            .replace('๓', '3')
            .replace('๔', '4')
            .replace('๕', '5')
            .replace('๖', '6')
            .replace('๗', '7')
            .replace('๘', '8')
            .replace('๙', '9')
            .replace(Regex("\\s*[ถึง~]\\s*"), "-")
            .replace(Regex("\\s+"), "")
            .trim()
    }

    private fun extractQuantityPerDose(lines: List<String>): String {
        val instructionLines = lines.filter { INSTRUCTION_LINE_REGEX.containsMatchIn(it) }
        if (instructionLines.isEmpty()) return "1"
        val instText = instructionLines.joinToString(" ")
        if (Regex("""(?i)(?:\b(?:half|1/2|0\.5|separuh)\s+(?:a\s+)?(?:tablet|tab|caplet|biji)\b|半\s*(?:片|粒|颗|顆)|ครึ่ง\s*เม็ด)""").containsMatchIn(instText)) {
            return "½"
        }
        val match = QUANTITY_DOSE_REGEX.find(instText)
        if (match != null) {
            val qty = match.groupValues[1].replace(Regex("(?i)\\s*hingga\\s*"), "-").trim()
            if (qty.isNotBlank()) return qty
        }
        val zhMatch = CHINESE_QUANTITY_DOSE_REGEX.find(instText)
        if (zhMatch != null) {
            val qty = normalizeChineseNumberRange(zhMatch.groupValues[1])
            if (qty.isNotBlank()) return qty
        }
        val thMatch = THAI_QUANTITY_DOSE_REGEX.find(instText)
        if (thMatch != null) {
            val qty = normalizeThaiDigits(thMatch.groupValues[1])
            if (qty.isNotBlank()) return qty
        }
        return "1"
    }

    private fun extractPillType(text: String): String = when {
        Regex("""(?i)\bsoftgels?\b|软胶囊|軟膠囊""").containsMatchIn(text) -> "Softgel"
        Regex("""(?i)\bcaplets?\b""").containsMatchIn(text) -> "Caplet"
        Regex("""(?i)\b(?:capsules?|caps?|kapsul)\b|胶囊|膠囊|แคปซูล""").containsMatchIn(text) -> "Capsule"
        Regex("""(?i)\b(?:syrup|suspension|solution|liquid|sirap|cecair|ubat\s+air)\b|糖浆|糖漿|药水|藥水|口服液|ยาน้ำ|น้ำเชื่อม""").containsMatchIn(text) -> "Liquid"
        Regex("""(?i)\b(?:drops?|titis(?:an)?)\b|滴剂|滴劑|眼药水|眼藥水|ยาหยด""").containsMatchIn(text) -> "Drops"
        Regex("""(?i)\b(?:inhaler|puffs?|sedut)\b|吸入剂|吸入劑|喷剂|噴劑|ยาพ่น""").containsMatchIn(text) -> "Inhaler"
        Regex("""(?i)\b(?:sachets?|paket)\b|冲剂|沖劑|粉剂|粉劑|ซอง""").containsMatchIn(text) -> "Sachet"
        else -> "Tablet"
    }

    private fun extractDose(lines: List<String>): String {
        // Prefer doses that appear on non-instruction, non-header lines (strength of the drug itself).
        val preferred = lines
            .filterNot { HEADER_OR_NOISE_REGEX.containsMatchIn(it) }
            .firstNotNullOfOrNull { line -> DOSE_REGEX.find(line)?.value }
        val raw = preferred ?: lines.firstNotNullOfOrNull { DOSE_REGEX.find(it)?.value }.orEmpty()
        return normalizeDose(raw)
    }

    private fun normalizeDose(raw: String): String {
        if (raw.isBlank()) return ""
        val spaced = raw.replace(Regex("(?i)(\\d)(mg|mcg|ug|µg|g|ml|iu)"), "$1 $2")
            .replace(Regex("\\s*/\\s*"), "/")
            .replace(Regex("\\s+"), " ")
            .trim()
        return spaced
            .replace(Regex("(?i)\\bml\\b"), "mL")
            .replace(Regex("(?i)\\biu\\b"), "IU")
            .replace(Regex("(?i)\\bmg\\b"), "mg")
            .replace(Regex("(?i)\\bmcg\\b"), "mcg")
            .replace(Regex("(?i)\\bug\\b"), "mcg")
    }

    private fun extractExpiry(fullText: String): String {
        val match = EXPIRY_REGEX.find(fullText) ?: return ""
        return match.groupValues[1].trim()
    }

    private fun extractMedicineNameWithScore(lines: List<String>): Pair<String, Int> {
        var bestLine = ""
        var bestScore = Int.MIN_VALUE

        for ((index, line) in lines.withIndex()) {
            if (line.length < 3 || DATE_ONLY_REGEX.matches(line)) continue
            if (PATIENT_SALUTATION_REGEX.containsMatchIn(line)) continue

            val stripped = cleanNameCandidate(line)
            if (stripped.length < 3) continue
            val letterCount = stripped.count { it.isLetter() }
            if (letterCount < 3) continue

            var score = 0
            val hasDose = DOSE_REGEX.containsMatchIn(line)
            val hasForm = DOSAGE_FORM_REGEX.containsMatchIn(line)
            val isHeader = HEADER_OR_NOISE_REGEX.containsMatchIn(line)
            val isInstruction = INSTRUCTION_LINE_REGEX.containsMatchIn(line)

            // Drug lines very commonly include strength (500 mg) and/or dosage form (Tablet).
            if (hasDose) score += 50
            if (hasForm) score += 25

            // Next line containing a standalone strength strongly suggests this line is the drug name.
            if (!hasDose && index + 1 < lines.size && DOSE_REGEX.containsMatchIn(lines[index + 1]) &&
                cleanNameCandidate(lines[index + 1]).length < 3
            ) {
                score += 40
            }

            if (isHeader) score -= 90
            if (isInstruction) score -= 75
            if (EXPIRY_REGEX.containsMatchIn(line)) score -= 80

            // Favor concise 1–4 word names and penalize long sentences.
            val wordCount = stripped.split(' ').count { it.isNotBlank() }
            if (wordCount in 1..4) score += 15
            if (wordCount > 6) score -= 35
            if (stripped.length in 4..36) score += 10

            // Favor high letter ratio (avoid phone numbers, NRICs, barcodes).
            val letterRatio = letterCount.toFloat() / stripped.length.toFloat()
            if (letterRatio >= 0.75f) score += 12 else if (letterRatio < 0.5f) score -= 40

            // Slight preference for lines appearing earlier (after skipping clinic headers).
            score += (10 - index.coerceAtMost(10))

            if (score > bestScore) {
                bestScore = score
                bestLine = stripped
            }
        }

        if (bestScore < 0 && bestLine.isEmpty()) return "" to Int.MIN_VALUE
        return formatDrugName(bestLine) to bestScore
    }

    private fun cleanNameCandidate(line: String): String {
        var cleaned = line
            .replace(DOSE_REGEX, " ")
            .replace(DOSAGE_FORM_REGEX, " ")
            .replace(QUANTITY_PACK_REGEX, " ")
            .replace(Regex("""\b\d+\s*['’]?s\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""[()\[\]{},;:*#]+"""), " ")
            .replace(Regex("""^\s*[-–—•/]+\s*|\s*[-–—•/]+\s*$"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        // Drop trailing standalone numbers (e.g. pack count "30").
        cleaned = cleaned.replace(Regex("""\s+\d+$"""), "").trim()
        return cleaned
    }

    private fun formatDrugName(raw: String): String {
        if (raw.isBlank()) return ""
        val letters = raw.filter { it.isLetter() }
        val mostlyUpper = letters.isNotEmpty() && letters.count { it.isUpperCase() } >= (letters.length * 0.8)
        if (!mostlyUpper) return raw

        return raw.split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                val preserved = PRESERVED_TOKENS.firstOrNull { it.equals(word, ignoreCase = true) }
                when {
                    preserved != null -> preserved
                    word.length <= 2 && word.all { it.isLetterOrDigit() } -> word.uppercase()
                    else -> word.lowercase().replaceFirstChar { it.uppercase() }
                }
            }
    }

    private fun extractSchedule(lines: List<String>): String {
        // Focus on instruction lines first, falling back to full text.
        val instructionLines = lines.filter { INSTRUCTION_LINE_REGEX.containsMatchIn(it) }
        val text = (if (instructionLines.isNotEmpty()) instructionLines else lines).joinToString(" ")
        val parts = mutableListOf<String>()

        // 1. Quantity per dose (e.g. "Take 1 tablet" or "每次1片") — only match on instruction lines.
        if (instructionLines.isNotEmpty()) {
            val instText = instructionLines.joinToString(" ")
            val enMatch = QUANTITY_DOSE_REGEX.find(instText)
            if (enMatch != null) {
                val qty = enMatch.groupValues[1]
                    .replace(Regex("(?i)\\s*hingga\\s*"), "-")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                val unit = normalizeUnit(enMatch.groupValues[2], qty)
                parts.add("Take $qty $unit")
            } else {
                val zhMatch = CHINESE_QUANTITY_DOSE_REGEX.find(instText)
                if (zhMatch != null) {
                    val qty = normalizeChineseNumberRange(zhMatch.groupValues[1])
                    val unit = normalizeUnit(zhMatch.groupValues[2], qty)
                    parts.add("Take $qty $unit")
                } else {
                    val thMatch = THAI_QUANTITY_DOSE_REGEX.find(instText)
                    if (thMatch != null) {
                        val qty = normalizeThaiDigits(thMatch.groupValues[1])
                        val unit = normalizeUnit(thMatch.groupValues[2], qty)
                        parts.add("Take $qty $unit")
                    } else if (Regex("""(?i)(?:\bseparuh\s+(?:biji|tablet)\b|半\s*(?:片|粒|颗|顆)|ครึ่ง\s*เม็ด)""").containsMatchIn(instText)) {
                        parts.add("Take ½ tablet")
                    }
                }
            }
        }

        // Strip "do not exceed / tidak melebihi / ไม่เกิน" max-limit clauses before frequency matching
        // so e.g. "Every 4-6 hours... tidak melebihi 4 kali sehari" doesn't misread as "4 times daily".
        val freqText = text.replace(
            Regex("""(?i)(?:(?:do\s+not|not)\s+exceed|max(?:imum)?|tidak\s+melebihi|不可超过|不可超過|ไม่เกิน)[^.\n;]*"""),
            " ",
        )

        // 2. Frequency (English + Chinese + Malay + Thai)
        val freq = when {
            Regex("""(?i)(?:\b(?:four\s+times|4\s*times|4x|qds|qid|(?:4|empat)\s*kali\s+sehari)\b|(?:每日|每天|一天)\s*(?:四|4)\s*次|วันละ\s*(?:4|๔)\s*ครั้ง)""").containsMatchIn(freqText) -> "4 times daily"
            Regex("""(?i)(?:\b(?:three\s+times|3\s*times|3x|tds|tid|(?:3|tiga)\s*kali\s+sehari)\b|(?:每日|每天|一天)\s*(?:三|3)\s*次|วันละ\s*(?:3|๓)\s*ครั้ง)""").containsMatchIn(freqText) -> "3 times daily"
            Regex("""(?i)(?:\b(?:twice|two\s+times|2\s*times|2x|bd|bid|(?:2|dua)\s*kali\s+sehari)\b|(?:每日|每天|一天)\s*(?:两|兩|二|2)\s*次|早晚各[一1]?次|วันละ\s*(?:2|๒)\s*ครั้ง)""").containsMatchIn(freqText) -> "Twice daily"
            Regex("""(?i)(?:\b(?:once\s+(?:a\s+day|daily)|1\s*time\s+(?:a\s+day|daily)|1x\s*daily|\bod\b|(?:1|satu)\s*kali\s+sehari|sekali\s+sehari)\b|(?:每日|每天|一天)\s*(?:一|1)\s*次|วันละ\s*(?:1|๑)\s*ครั้ง)""").containsMatchIn(freqText) -> "Once daily"
            Regex("""(?i)(?:\b(?:once\s+weekly|every\s+week|weekly|sekali\s+seminggu|seminggu\s+sekali)\b|每[周週星期]+(?:一|1)次|สัปดาห์ละ\s*(?:1|๑)\s*ครั้ง)""").containsMatchIn(freqText) -> "Once weekly"
            EVERY_HOURS_REGEX.containsMatchIn(freqText) -> {
                val m = EVERY_HOURS_REGEX.find(freqText)!!
                val interval = m.groupValues[1].replace(Regex("\\s+"), " ").trim()
                val unit = m.groupValues[2].lowercase().let {
                    if (it.startsWith("hr")) "hours" else it
                }
                "Every $interval $unit"
            }
            MALAY_EVERY_HOURS_REGEX.containsMatchIn(freqText) -> {
                val m = MALAY_EVERY_HOURS_REGEX.find(freqText)!!
                val interval = m.groupValues[1]
                    .replace(Regex("(?i)\\s*(?:atau|hingga|-)\\s*"), " to ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                val unit = when (m.groupValues[2].lowercase()) {
                    "hari" -> "days"
                    "minggu" -> "weeks"
                    else -> "hours"
                }
                "Every $interval $unit"
            }
            CHINESE_EVERY_HOURS_REGEX.containsMatchIn(freqText) -> {
                val m = CHINESE_EVERY_HOURS_REGEX.find(freqText)!!
                val interval = m.groupValues[1]
                    .replace(Regex("\\s*[到至或~-]\\s*"), " to ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                "Every $interval hours"
            }
            THAI_EVERY_HOURS_REGEX.containsMatchIn(freqText) -> {
                val m = THAI_EVERY_HOURS_REGEX.find(freqText)!!
                val interval = normalizeThaiDigits(m.groupValues[1])
                    .replace(Regex("(?:หรือ|-)"), " to ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                "Every $interval hours"
            }
            Regex("""(?i)(?:\b(?:daily|sehari|setiap\s+hari)\b|每日|每天)""").containsMatchIn(freqText) -> "Daily"
            else -> null
        }
        if (freq != null) parts.add(freq)

        // 3. Time of day (English + Chinese + Malay + Thai)
        val times = mutableListOf<String>()
        if (Regex("""(?i)(?:\b(?:in\s+the\s+morning|every\s+morning|morning|\bom\b|pagi)\b|早上|早晨|清晨|早间|早間|早晚|เช้า)""").containsMatchIn(text)) {
            times.add("Morning")
        }
        if (Regex("""(?i)(?:\b(?:afternoon|noon|midday|tengah\s*hari)\b|中午|午间|午間|下午|กลางวัน)""").containsMatchIn(text)) {
            times.add("Afternoon")
        }
        if (Regex("""(?i)(?:\b(?:evening|petang)\b|晚上|傍晚|晚间|晚間|早晚|เย็น)""").containsMatchIn(text)) {
            times.add("Evening")
        }
        if (BEDTIME_EXPLICIT_REGEX.containsMatchIn(text) ||
            BEDTIME_ON_ABBREV_REGEX.containsMatchIn(text) ||
            Regex("""(?i)(?:\b(?:malam|sebelum\s+tidur|waktu\s+tidur)\b|睡前|临睡前|臨睡前|夜间|夜間|ก่อนนอน)""").containsMatchIn(text)
        ) {
            times.add("Bedtime")
        }
        if (times.isNotEmpty()) parts.add(times.joinToString(", "))

        // 4. Meal relation (English + Chinese + Malay + Thai; check "empty stomach" before "before meals")
        val meal = when {
            Regex("""(?i)(?:\b(?:on\s+an\s+empty\s+stomach|perut\s+kosong)\b|空腹|ท้องว่าง)""").containsMatchIn(text) -> "Empty stomach"
            Regex("""(?i)(?:\b(?:after\s+(?:food|meals?|breakfast|lunch|dinner)|with\s+or\s+after\s+food|(?:se)?lepas\s+makan)\b|饭后|飯後|餐后|餐後|หลังอาหาร)""").containsMatchIn(text) -> "After food"
            Regex("""(?i)(?:\b(?:with\s+(?:food|meals?)|bersama\s+makan(?:an)?)\b|随餐|隨餐|与食物同服|與食物同服|พร้อมอาหาร)""").containsMatchIn(text) -> "With food"
            Regex("""(?i)(?:\b(?:before\s+(?:food|meals?|breakfast|lunch|dinner)|sebelum\s+makan)\b|饭前|飯前|餐前|ก่อนอาหาร)""").containsMatchIn(text) -> "Before meals"
            else -> null
        }
        if (meal != null) parts.add(meal)

        // 5. As needed (PRN — English + Chinese + Malay + Thai)
        if (Regex("""(?i)(?:\b(?:when\s+necessary|as\s+needed|as\s+required|if\s+needed|for\s+pain|for\s+fever|\bprn\b|(?:apa)?bila\s+perlu|jika\s+perlu|untuk\s+(?:demam|sakit))\b|必要[时時]|需要[时時]|发烧[时時]|發燒[时時]|疼痛[时時]|症状出现[时時]|症狀出現[时時]|เมื่อมีอาการ|เวลาปวด|เวลาไข้|เมื่อปวด|เมื่อมีไข้|หากมีอาการ)""").containsMatchIn(text)) {
            parts.add("As needed")
        }

        // Preserve multi-step / tapering / alternate-day dosing lines so nuanced instructions aren't truncated.
        val isComplexDosing = instructionLines.isNotEmpty() &&
            Regex("""(?i)\b(?:then|day\s*\d|alternate\s+days?)\b""").containsMatchIn(text)
        if (isComplexDosing) {
            val preserved = instructionLines.joinToString(". ")
            if (preserved.length in 10..180) {
                return preserved
            }
        }

        return parts.distinctBy { it.lowercase() }.joinToString(", ")
    }

    private fun normalizeUnit(rawUnit: String, qty: String): String {
        val singular = qty == "1"
        val cleaned = rawUnit.lowercase().trim()
        return when {
            cleaned in setOf("tab", "tabs", "tablet", "tablets", "biji", "片", "粒", "颗", "顆", "เม็ด") -> if (singular) "tablet" else "tablets"
            cleaned in setOf("cap", "caps", "capsule", "capsules", "kapsul", "胶囊", "膠囊", "แคปซูล") -> if (singular) "capsule" else "capsules"
            cleaned in setOf("caplet", "caplets") -> if (singular) "caplet" else "caplets"
            cleaned in setOf("pill", "pills") -> if (singular) "pill" else "pills"
            cleaned in setOf("drop", "drops", "titis", "หยด") -> if (singular) "drop" else "drops"
            cleaned in setOf("puff", "puffs") -> if (singular) "puff" else "puffs"
            cleaned in setOf("sachet", "sachets", "paket", "包", "袋", "ซอง") -> if (singular) "sachet" else "sachets"
            cleaned in setOf("teaspoon", "teaspoons", "ช้อนชา") || cleaned.startsWith("sudu") -> if (singular) "teaspoon" else "teaspoons"
            cleaned in setOf("ml", "毫升", "มล", "มล.") -> "mL"
            else -> cleaned
        }
    }
}
