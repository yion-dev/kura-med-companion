package com.medassist.app

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class MedicineReminderTime(
    val label: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
) {
    val key: String
        get() = "%02d:%02d".format(Locale.US, hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun formattedTime(): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return "%d:%02d %s".format(Locale.US, displayHour, minute, amPm)
    }

    fun minutesSinceMidnight(): Int = hour * 60 + minute

    fun toRoutineSlot(): RoutineSlot = RoutineSlot(
        id = key,
        label = label.ifBlank { DefaultRoutines.labelForHour(hour) },
        hour = hour,
        minute = minute,
        enabled = enabled,
    )
}

data class Medicine(
    val id: String,
    val name: String,
    val dose: String,
    val schedule: String,
    val labelText: String,
    val brandName: String = "",
    val purpose: String = "",
    val labelPhotoPath: String = "",
    val pillPhotos: List<PillPhoto> = emptyList(),
    val pillType: String = "Tablet",
    val pillShape: String = "",
    val pillColor: String = "",
    val pillSecondaryColor: String = "",
    val pillSize: String = "Medium",
    val pillScored: Boolean = false,
    val quantityPerDose: String = "1",
    val routineSlots: List<String> = emptyList(),
    val reminderTimes: List<MedicineReminderTime> = emptyList(),
    val barcode: String = "",
) {
    /**
     * Resolves this medicine's effective per-medication reminder times, falling back seamlessly
     * to legacy [routineSlots] + global [fallbackSlots] for medicines saved before custom times.
     */
    fun effectiveReminderTimes(fallbackSlots: List<RoutineSlot> = DefaultRoutines.DEFAULT_SLOTS): List<MedicineReminderTime> {
        if (reminderTimes.isNotEmpty()) return reminderTimes
        val slotIds = routineSlots.ifEmpty { DefaultRoutines.inferSlotsFromSchedule(schedule) }
        return slotIds.mapNotNull { slotId ->
            val match = fallbackSlots.firstOrNull { it.id.equals(slotId, ignoreCase = true) }
                ?: DefaultRoutines.DEFAULT_SLOTS.firstOrNull { it.id.equals(slotId, ignoreCase = true) }
            match?.let { MedicineReminderTime(it.label, it.hour, it.minute, it.enabled) }
        }.ifEmpty {
            listOf(MedicineReminderTime("Morning", 8, 0, true))
        }
    }

    fun formattedQuantity(): String {
        val qty = quantityPerDose.trim().ifBlank { "1" }
        val unit = when (pillType.lowercase(Locale.US)) {
            "tablet" -> if (qty == "1" || qty == "½" || qty == "0.5") "tablet" else "tablets"
            "capsule" -> if (qty == "1") "capsule" else "capsules"
            "caplet" -> if (qty == "1") "caplet" else "caplets"
            "softgel" -> if (qty == "1") "softgel" else "softgels"
            "drops" -> if (qty == "1") "drop" else "drops"
            "inhaler" -> if (qty == "1") "puff" else "puffs"
            "sachet" -> if (qty == "1") "sachet" else "sachets"
            "liquid" -> "dose"
            else -> if (qty == "1") pillType.lowercase(Locale.US) else "${pillType.lowercase(Locale.US)}s"
        }
        return "$qty $unit"
    }
}

enum class AppLanguage(val code: String, val label: String, val nativeLabel: String, val locale: Locale) {
    ENGLISH("en", "English", "English", Locale.ENGLISH),
    MANDARIN("zh", "Mandarin", "中文", Locale.SIMPLIFIED_CHINESE),
    MALAY("ms", "Malay", "Bahasa Melayu", Locale.forLanguageTag("ms-MY")),
    TAMIL("ta", "Tamil", "தமிழ்", Locale.forLanguageTag("ta-IN"));

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class AppDisplayMode(val code: String, val label: String) {
    OBSIDIAN_DARK("obsidian", "Obsidian Dark"),
    HIGH_CONTRAST_DARK("hc_dark", "High-Contrast Dark"),
    DAYLIGHT_LIGHT("daylight", "Sage Botanical Light");

    companion object {
        fun fromCode(code: String?): AppDisplayMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: OBSIDIAN_DARK
    }
}

enum class TextSizeScale(val code: String, val label: String, val scale: Float) {
    STANDARD("standard", "Standard", 1.0f),
    LARGE("large", "Large", 1.18f),
    EXTRA_LARGE("xl", "Extra Large", 1.34f);

    companion object {
        fun fromCode(code: String?): TextSizeScale =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: STANDARD
    }
}

data class UserProfile(
    val name: String = "",
    val age: String = "",
    val bloodType: String = "",
    val allergies: List<String> = emptyList(),
    val conditions: List<String> = emptyList(),
    val clinicOrDoctor: String = "",
    val language: AppLanguage = AppLanguage.ENGLISH,
    val voiceEnabled: Boolean = true,
    val slowVoice: Boolean = false,
    val voiceVolume: Float = 1.0f,
    val caregiverName: String = "",
    val caregiverPhone: String = "",
    val displayMode: AppDisplayMode = AppDisplayMode.OBSIDIAN_DARK,
    val textSize: TextSizeScale = TextSizeScale.STANDARD,
    val uiLanguage: AppLanguage = AppLanguage.ENGLISH,
    val chineseOcrEnabled: Boolean = false,
)

data class RoutineSlot(
    val id: String,
    val label: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
) {
    fun formattedTime(): String {
        val amPm = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return "%d:%02d %s".format(Locale.US, displayHour, minute, amPm)
    }

    fun minutesSinceMidnight(): Int = hour * 60 + minute
}

data class TodayReminderItem(
    val key: String,
    val slot: RoutineSlot,
    val medicine: Medicine,
    val isTaken: Boolean,
)

data class DoseLogEntry(
    val medicineId: String,
    val medicineName: String,
    val dose: String,
    val slotLabel: String,
    val timestampMs: Long,
    val slotKey: String = "",
)

data class UserMedicationStats(
    val lastDose: DoseLogEntry?,
    val nextReminder: TodayReminderItem?,
    val takenTodayCount: Int,
    val scheduledTodayCount: Int,
    val dayStreak: Int,
    val totalDosesLogged: Int,
    val activeMedicinesCount: Int,
)

data class DailyIntakeGroup(
    val dateKey: String,
    val displayLabel: String,
    val entries: List<DoseLogEntry>,
)

data class WeekDaySummary(
    val weekdayIndex: Int,
    val letter: String,
    val dayNumber: Int,
    val dateKey: String,
    val displayLabel: String,
    val isToday: Boolean,
    val isFuture: Boolean,
    val count: Int,
)

object DoseHistoryHelper {
    private fun dateKeyOf(timestampMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))

    fun currentWeekSummaries(
        history: List<DoseLogEntry>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<WeekDaySummary> {
        val letters = listOf("S", "M", "T", "W", "T", "F", "S")
        val countsByDate = history.groupingBy { dateKeyOf(it.timestampMs) }.eachCount()
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val todayDow = nowCal.get(Calendar.DAY_OF_WEEK) - 1
        return (0..6).map { dow ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, dow - todayDow)
            }
            val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
            WeekDaySummary(
                weekdayIndex = dow,
                letter = letters[dow],
                dayNumber = cal.get(Calendar.DAY_OF_MONTH),
                dateKey = key,
                displayLabel = formatDayHeader(cal.timeInMillis, nowMs),
                isToday = dow == todayDow,
                isFuture = dow > todayDow,
                count = countsByDate[key] ?: 0,
            )
        }
    }

    fun formatTimeOnly(timestampMs: Long): String =
        SimpleDateFormat("h:mm a", Locale.US).format(Date(timestampMs))

    fun formatDayHeader(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> "Today"
            sameYear && dayDiff == 1 -> "Yesterday"
            sameYear -> SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(timestampMs))
            else -> SimpleDateFormat("EEE, MMM d, yyyy", Locale.US).format(Date(timestampMs))
        }
    }

    fun groupByDay(
        history: List<DoseLogEntry>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<DailyIntakeGroup> {
        if (history.isEmpty()) return emptyList()
        val sorted = history.sortedByDescending { it.timestampMs }
        val buckets = linkedMapOf<String, MutableList<DoseLogEntry>>()
        for (entry in sorted) {
            val key = dateKeyOf(entry.timestampMs)
            buckets.getOrPut(key) { mutableListOf() }.add(entry)
        }
        return buckets.entries.map { (key, entries) ->
            DailyIntakeGroup(
                dateKey = key,
                displayLabel = formatDayHeader(entries.first().timestampMs, nowMs),
                entries = entries,
            )
        }
    }

    fun dateKeyForCurrentWeekDay(weekdayIndex: Int, nowMs: Long = System.currentTimeMillis()): Pair<String, String> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            val currentDow = get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sun .. 6 = Sat
            add(Calendar.DAY_OF_YEAR, weekdayIndex.coerceIn(0, 6) - currentDow)
        }
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        val label = formatDayHeader(cal.timeInMillis, nowMs)
        return key to label
    }

    fun currentWeekDaysWithLogs(
        history: List<DoseLogEntry>,
        nowMs: Long = System.currentTimeMillis(),
    ): Set<Int> {
        if (history.isEmpty()) return emptySet()
        val keys = history.map { dateKeyOf(it.timestampMs) }.toSet()
        val result = mutableSetOf<Int>()
        for (dow in 0..6) {
            val (key, _) = dateKeyForCurrentWeekDay(dow, nowMs)
            if (key in keys) result.add(dow)
        }
        return result
    }

    fun countLast7Days(history: List<DoseLogEntry>, nowMs: Long = System.currentTimeMillis()): Int {
        val cutoff = nowMs - 7L * 24L * 60L * 60L * 1000L
        return history.count { it.timestampMs >= cutoff }
    }

    fun buildShareableLogText(
        history: List<DoseLogEntry>,
        userName: String = "",
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val groups = groupByDay(history, nowMs).take(14)
        return buildString {
            appendLine("KURA MEDICATION INTAKE LOG")
            if (userName.isNotBlank()) appendLine("Patient: $userName")
            if (groups.isEmpty()) {
                appendLine("No doses logged yet.")
            } else {
                groups.forEach { group ->
                    appendLine()
                    appendLine("${group.displayLabel} (${group.dateKey}) — ${group.entries.size} dose(s):")
                    group.entries.forEach { e ->
                        val dosePart = if (e.dose.isNotBlank()) " (${e.dose})" else ""
                        val slotPart = if (e.slotLabel.isNotBlank()) " · ${e.slotLabel}" else ""
                        appendLine("  • ${formatTimeOnly(e.timestampMs)} — ${e.medicineName}$dosePart$slotPart")
                    }
                }
            }
        }.trim()
    }

    fun buildSpokenSummary(groups: List<DailyIntakeGroup>): String {
        if (groups.isEmpty()) return "No medication intakes logged for this day."
        return groups.take(3).joinToString(". ") { group ->
            val items = group.entries.joinToString(", ") { e ->
                "${e.medicineName} at ${formatTimeOnly(e.timestampMs)}"
            }
            "${group.displayLabel}: ${group.entries.size} taken, $items"
        }
    }

    fun formatTimestamp(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val targetCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val timeFmt = SimpleDateFormat("h:mm a", Locale.US).format(Date(timestampMs))

        val sameYear = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR)
        val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)
        return when {
            sameYear && dayDiff == 0 -> "Today · $timeFmt"
            sameYear && dayDiff == 1 -> "Yesterday · $timeFmt"
            else -> "${SimpleDateFormat("MMM d", Locale.US).format(Date(timestampMs))} · $timeFmt"
        }
    }

    fun computeDayStreak(history: List<DoseLogEntry>, nowMs: Long = System.currentTimeMillis()): Int {
        if (history.isEmpty()) return 0
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val daysWithDose = history.map { fmt.format(Date(it.timestampMs)) }.toSet()
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val todayKey = fmt.format(cal.time)
        if (todayKey !in daysWithDose) {
            // Allow streak to continue if yesterday was logged and today hasn't happened yet.
            cal.add(Calendar.DAY_OF_YEAR, -1)
            if (fmt.format(cal.time) !in daysWithDose) return 0
        }
        var streak = 0
        while (fmt.format(cal.time) in daysWithDose) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    fun buildStats(
        medicines: List<Medicine>,
        routineSlots: List<RoutineSlot>,
        takenToday: Set<String>,
        doseHistory: List<DoseLogEntry>,
    ): UserMedicationStats {
        val todayReminders = DefaultRoutines.buildTodayReminders(medicines, routineSlots, takenToday)
        val pending = todayReminders.filterNot { it.isTaken }
        val nextUp = if (pending.isNotEmpty()) DefaultRoutines.findNextReminder(todayReminders) else null
        return UserMedicationStats(
            lastDose = doseHistory.maxByOrNull { it.timestampMs },
            nextReminder = nextUp,
            takenTodayCount = todayReminders.count { it.isTaken },
            scheduledTodayCount = todayReminders.size,
            dayStreak = computeDayStreak(doseHistory),
            totalDosesLogged = doseHistory.size,
            activeMedicinesCount = medicines.size,
        )
    }
}

object DefaultRoutines {
    val DEFAULT_SLOTS = listOf(
        RoutineSlot("Morning", "Morning", 8, 0, true),
        RoutineSlot("Noon", "Noon", 12, 30, true),
        RoutineSlot("Afternoon", "Afternoon", 15, 0, true),
        RoutineSlot("Evening", "Evening", 19, 0, true),
        RoutineSlot("Night", "Night", 22, 0, true),
    )

    fun labelForHour(hour: Int): String = when (hour) {
        in 5..11 -> "Morning"
        12 -> "Noon"
        in 13..16 -> "Afternoon"
        in 17..20 -> "Evening"
        else -> "Night"
    }

    fun defaultTimeForSlot(slotName: String, slots: List<RoutineSlot> = DEFAULT_SLOTS): MedicineReminderTime {
        val found = slots.firstOrNull { it.id.equals(slotName, ignoreCase = true) || it.label.equals(slotName, ignoreCase = true) }
            ?: DEFAULT_SLOTS.firstOrNull { it.id.equals(slotName, ignoreCase = true) }
            ?: DEFAULT_SLOTS.first()
        return MedicineReminderTime(found.label, found.hour, found.minute, true)
    }

    fun inferSlotsFromSchedule(schedule: String): List<String> {
        if (schedule.isBlank()) return listOf("Morning")
        val lower = schedule.lowercase(Locale.US)
        val found = linkedSetOf<String>()
        if (lower.contains("morning") || lower.contains("breakfast")) found.add("Morning")
        if (lower.contains("noon") || lower.contains("lunch") || lower.contains("midday")) found.add("Noon")
        if (lower.contains("afternoon")) found.add("Afternoon")
        if (lower.contains("evening") || lower.contains("dinner")) found.add("Evening")
        if (lower.contains("night") || lower.contains("bedtime") || lower.contains("sleep")) found.add("Night")

        if (found.isEmpty()) {
            when {
                lower.contains("4 times") || lower.contains("four times") -> {
                    found.addAll(listOf("Morning", "Noon", "Evening", "Night"))
                }
                lower.contains("3 times") || lower.contains("three times") -> {
                    found.addAll(listOf("Morning", "Noon", "Evening"))
                }
                lower.contains("twice") || lower.contains("2 times") -> {
                    found.addAll(listOf("Morning", "Evening"))
                }
                else -> found.add("Morning")
            }
        }
        return found.toList()
    }

    fun buildTodayReminders(
        medicines: List<Medicine>,
        slots: List<RoutineSlot>,
        takenKeys: Set<String>,
        includeDisabled: Boolean = false,
    ): List<TodayReminderItem> {
        val items = mutableListOf<TodayReminderItem>()
        for (med in medicines) {
            val allTimes = med.effectiveReminderTimes(slots)
            val times = if (includeDisabled) allTimes else allTimes.filter { it.enabled }
            for (rt in times) {
                val slot = rt.toRoutineSlot()
                val key = "${rt.key}_${med.id}"
                items.add(
                    TodayReminderItem(
                        key = key,
                        slot = slot,
                        medicine = med,
                        isTaken = key in takenKeys,
                    ),
                )
            }
        }
        return items.sortedWith(
            compareBy<TodayReminderItem> { it.slot.minutesSinceMidnight() }
                .thenBy { it.medicine.name.lowercase(Locale.US) },
        )
    }

    fun findOverdueReminders(
        items: List<TodayReminderItem>,
        nowMinutes: Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) },
    ): List<TodayReminderItem> {
        return items.filter { !it.isTaken && it.slot.minutesSinceMidnight() < nowMinutes - 45 }
    }

    fun findNextReminder(items: List<TodayReminderItem>): TodayReminderItem? {
        if (items.isEmpty()) return null
        val now = Calendar.getInstance()
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val pending = items.filterNot { it.isTaken }
        if (pending.isEmpty()) return items.first()
        return pending.firstOrNull { it.slot.minutesSinceMidnight() >= nowMinutes - 45 }
            ?: pending.first()
    }
}

object GreetingHelper {
    fun greetingPrefix(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String = when (hour) {
        in 5..11 -> "Good morning"
        12 -> "Good noon"
        in 13..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else -> "Good night"
    }

    fun fullGreeting(name: String, hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String {
        val prefix = greetingPrefix(hour)
        val clean = name.trim()
        return if (clean.isEmpty()) prefix else "$prefix, $clean"
    }

    fun localizedGreeting(profile: UserProfile, useUiLanguage: Boolean = false): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val clean = profile.name.trim()
        val lang = if (useUiLanguage) profile.uiLanguage else profile.language
        return when (lang) {
            AppLanguage.ENGLISH -> fullGreeting(clean, hour)
            AppLanguage.MANDARIN -> {
                val p = when (hour) {
                    in 5..11 -> "早上好"
                    12 -> "中午好"
                    in 13..17 -> "下午好"
                    else -> "晚上好"
                }
                if (clean.isEmpty()) p else "$p，$clean"
            }
            AppLanguage.MALAY -> {
                val p = when (hour) {
                    in 5..11 -> "Selamat pagi"
                    12 -> "Selamat tengah hari"
                    in 13..17 -> "Selamat petang"
                    else -> "Selamat malam"
                }
                if (clean.isEmpty()) p else "$p, $clean"
            }
            AppLanguage.TAMIL -> {
                val p = when (hour) {
                    in 5..11 -> "காலை வணக்கம்"
                    in 12..16 -> "மதிய வணக்கம்"
                    else -> "மாலை வணக்கம்"
                }
                if (clean.isEmpty()) p else "$p, $clean"
            }
        }
    }
}

object AppStore {
    private const val PREFS = "medassist_local"
    private const val MEDICINES_FILE = "medicines.json"
    private const val KEY_MEDICINES = "medicines"
    private const val KEY_PROFILE = "user_profile"
    private const val KEY_ROUTINES = "routine_slots"
    private const val KEY_REMINDERS_ENABLED = "reminders_enabled"
    private const val KEY_ALARM_STYLE_ENABLED = "alarm_style_enabled"
    private const val KEY_TAKEN_DATE = "taken_date"
    private const val KEY_TAKEN_KEYS = "taken_keys"
    private const val KEY_DOSE_HISTORY = "dose_history"
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val MAX_DOSE_HISTORY = 200

    private val medicinesFileLock = Any()
    private val ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "kura-store-io").apply { isDaemon = true }
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun medicinesFile(context: Context): File = File(context.filesDir, MEDICINES_FILE)
    private fun medicinesBackupFile(context: Context): File = File(context.filesDir, "$MEDICINES_FILE.bak")

    private fun parseMedicinesJson(raw: String): List<Medicine> {
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val photosJson = item.optJSONArray("pillPhotos")
            val photos = if (photosJson != null) {
                (0 until photosJson.length()).mapNotNull { pIdx ->
                    val pObj = photosJson.optJSONObject(pIdx) ?: return@mapNotNull null
                    val filePath = pObj.optString("filePath")
                    if (filePath.isBlank() || !File(filePath).isFile) return@mapNotNull null
                    PillPhoto(
                        filePath = filePath,
                        colorHist = pObj.optJSONArray("colorHist").toFloatList(),
                        radialProfile = pObj.optJSONArray("radialProfile").toFloatList(),
                        aspectRatio = pObj.optDouble("aspectRatio", 1.0).toFloat(),
                        neuralEmbedding = pObj.optJSONArray("neuralEmbedding").toFloatList(),
                        imprintText = pObj.optString("imprintText", ""),
                        featureVersion = pObj.optInt("featureVersion", 1),
                    )
                }
            } else {
                emptyList()
            }
            val schedule = item.optString("schedule")
            val slotsJson = item.optJSONArray("routineSlots")
            val slots = if (slotsJson != null && slotsJson.length() > 0) {
                List(slotsJson.length()) { slotsJson.optString(it) }.filter { it.isNotBlank() }
            } else {
                DefaultRoutines.inferSlotsFromSchedule(schedule)
            }
            val timesJson = item.optJSONArray("reminderTimes")
            val reminderTimes = if (timesJson != null && timesJson.length() > 0) {
                (0 until timesJson.length()).mapNotNull { tIdx ->
                    val tObj = timesJson.optJSONObject(tIdx) ?: return@mapNotNull null
                    val h = tObj.optInt("hour", 8).coerceIn(0, 23)
                    val m = tObj.optInt("minute", 0).coerceIn(0, 59)
                    MedicineReminderTime(
                        label = tObj.optString("label", DefaultRoutines.labelForHour(h)),
                        hour = h,
                        minute = m,
                        enabled = tObj.optBoolean("enabled", true),
                    )
                }
            } else {
                emptyList()
            }
            val rawLabelPhoto = item.optString("labelPhotoPath", "")
            val validLabelPhoto = if (rawLabelPhoto.isNotBlank() && File(rawLabelPhoto).isFile) rawLabelPhoto else ""
            Medicine(
                id = item.getString("id"),
                name = item.getString("name"),
                dose = item.optString("dose"),
                schedule = schedule,
                labelText = item.optString("labelText"),
                brandName = item.optString("brandName", ""),
                purpose = item.optString("purpose", ""),
                labelPhotoPath = validLabelPhoto,
                pillPhotos = photos,
                pillType = item.optString("pillType").ifBlank { "Tablet" },
                pillShape = item.optString("pillShape", ""),
                pillColor = item.optString("pillColor", ""),
                pillSecondaryColor = item.optString("pillSecondaryColor", ""),
                pillSize = item.optString("pillSize", "Medium").ifBlank { "Medium" },
                pillScored = item.optBoolean("pillScored", false),
                quantityPerDose = item.optString("quantityPerDose", "1").ifBlank { "1" },
                routineSlots = slots,
                reminderTimes = reminderTimes,
                barcode = item.optString("barcode", ""),
            )
        }
    }

    fun loadMedicines(context: Context): List<Medicine> = synchronized(medicinesFileLock) {
        val file = medicinesFile(context)
        val backup = medicinesBackupFile(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val primaryRaw = when {
            file.isFile -> runCatching { file.readText() }.getOrNull()
            else -> {
                // One-time transparent migration out of SharedPreferences XML into private file storage.
                val legacy = prefs.getString(KEY_MEDICINES, null)
                if (!legacy.isNullOrBlank()) {
                    try {
                        file.writeText(legacy)
                        prefs.edit().remove(KEY_MEDICINES).apply()
                    } catch (_: Exception) {
                        // Keep legacy prefs if file migration fails.
                    }
                    legacy
                } else {
                    "[]"
                }
            }
        }
        if (primaryRaw != null) {
            val parsed = runCatching { parseMedicinesJson(primaryRaw) }.getOrNull()
            if (parsed != null) return parsed
        }
        // Automatic recovery from backup if primary medicines.json was corrupted by a power loss.
        if (backup.isFile) {
            val recovered = runCatching { parseMedicinesJson(backup.readText()) }.getOrNull()
            if (recovered != null) return recovered
        }
        return emptyList()
    }

    fun saveMedicinesAsync(context: Context, medicines: List<Medicine>) {
        val appContext = context.applicationContext
        val snapshot = medicines.toList()
        ioExecutor.execute {
            saveMedicines(appContext, snapshot)
        }
    }

    fun saveMedicines(context: Context, medicines: List<Medicine>) = synchronized(medicinesFileLock) {
        val array = JSONArray()
        medicines.forEach { medicine ->
            val photosArray = JSONArray()
            medicine.pillPhotos.forEach { photo ->
                photosArray.put(
                    JSONObject()
                        .put("filePath", photo.filePath)
                        .put("colorHist", photo.colorHist.toJsonArray())
                        .put("radialProfile", photo.radialProfile.toJsonArray())
                        .put("aspectRatio", photo.aspectRatio.toDouble())
                        .put("neuralEmbedding", photo.neuralEmbedding.toJsonArray())
                        .put("imprintText", photo.imprintText)
                        .put("featureVersion", photo.featureVersion),
                )
            }
            val slotsArray = JSONArray()
            medicine.routineSlots.forEach { slotsArray.put(it) }
            val timesArray = JSONArray()
            medicine.reminderTimes.forEach { rt ->
                timesArray.put(
                    JSONObject()
                        .put("label", rt.label)
                        .put("hour", rt.hour)
                        .put("minute", rt.minute)
                        .put("enabled", rt.enabled),
                )
            }
            array.put(
                JSONObject()
                    .put("id", medicine.id)
                    .put("name", medicine.name)
                    .put("dose", medicine.dose)
                    .put("schedule", medicine.schedule)
                    .put("labelText", medicine.labelText)
                    .put("brandName", medicine.brandName)
                    .put("purpose", medicine.purpose)
                    .put("labelPhotoPath", medicine.labelPhotoPath)
                    .put("pillType", medicine.pillType)
                    .put("pillShape", medicine.pillShape)
                    .put("pillColor", medicine.pillColor)
                    .put("pillSecondaryColor", medicine.pillSecondaryColor)
                    .put("pillSize", medicine.pillSize)
                    .put("pillScored", medicine.pillScored)
                    .put("quantityPerDose", medicine.quantityPerDose)
                    .put("routineSlots", slotsArray)
                    .put("reminderTimes", timesArray)
                    .put("barcode", medicine.barcode)
                    .put("pillPhotos", photosArray),
            )
        }
        val payload = array.toString()
        val file = medicinesFile(context)
        val backup = medicinesBackupFile(context)
        val tmp = File(context.filesDir, "$MEDICINES_FILE.tmp")
        tmp.writeText(payload)
        if (file.isFile && file.length() > 2) {
            try {
                file.copyTo(backup, overwrite = true)
            } catch (_: Throwable) {
            }
        }
        if (!tmp.renameTo(file)) {
            file.writeText(payload)
            tmp.delete()
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_MEDICINES)
            .apply()
    }

    fun loadProfile(context: Context): UserProfile = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PROFILE, null)
            ?: return UserProfile()
        val obj = JSONObject(raw)
        UserProfile(
            name = obj.optString("name", ""),
            age = obj.optString("age", ""),
            bloodType = obj.optString("bloodType", ""),
            allergies = readStringList(obj, "allergies"),
            conditions = readStringList(obj, "conditions"),
            clinicOrDoctor = obj.optString("clinicOrDoctor", ""),
            language = AppLanguage.fromCode(obj.optString("language", "en")),
            voiceEnabled = obj.optBoolean("voiceEnabled", true),
            slowVoice = obj.optBoolean("slowVoice", false),
            voiceVolume = obj.optDouble("voiceVolume", 1.0).toFloat().coerceIn(0.2f, 1.0f),
            caregiverName = obj.optString("caregiverName", ""),
            caregiverPhone = obj.optString("caregiverPhone", ""),
            displayMode = AppDisplayMode.fromCode(obj.optString("displayMode", "obsidian")),
            textSize = TextSizeScale.fromCode(obj.optString("textSize", "standard")),
            uiLanguage = AppLanguage.fromCode(obj.optString("uiLanguage", "en")),
            chineseOcrEnabled = obj.optBoolean("chineseOcrEnabled", false),
        )
    }.getOrDefault(UserProfile())

    fun saveProfile(context: Context, profile: UserProfile) {
        val obj = JSONObject()
            .put("name", profile.name)
            .put("age", profile.age)
            .put("bloodType", profile.bloodType)
            .put("allergies", JSONArray(profile.allergies))
            .put("conditions", JSONArray(profile.conditions))
            .put("clinicOrDoctor", profile.clinicOrDoctor)
            .put("language", profile.language.code)
            .put("voiceEnabled", profile.voiceEnabled)
            .put("slowVoice", profile.slowVoice)
            .put("voiceVolume", profile.voiceVolume.toDouble())
            .put("caregiverName", profile.caregiverName)
            .put("caregiverPhone", profile.caregiverPhone)
            .put("displayMode", profile.displayMode.code)
            .put("textSize", profile.textSize.code)
            .put("uiLanguage", profile.uiLanguage.code)
            .put("chineseOcrEnabled", profile.chineseOcrEnabled)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROFILE, obj.toString())
            .apply()
    }

    fun clearAllLocalData(context: Context) = synchronized(medicinesFileLock) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        medicinesFile(context).delete()
        medicinesBackupFile(context).delete()
        File(context.filesDir, "$MEDICINES_FILE.tmp").delete()
        File(context.filesDir, "pill-photos").deleteRecursively()
        File(context.filesDir, "label-photos").deleteRecursively()
        File(context.cacheDir, "pill-checks").deleteRecursively()
        File(context.cacheDir, "label-photos").deleteRecursively()
    }

    private fun readStringList(obj: JSONObject, key: String): List<String> {
        val arr = obj.optJSONArray(key)
        if (arr != null) {
            return List(arr.length()) { arr.optString(it).trim() }.filter { it.isNotEmpty() }
        }
        val legacy = obj.optString(key, "").trim()
        if (legacy.isEmpty()) return emptyList()
        return legacy.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun loadRoutineSlots(context: Context): List<RoutineSlot> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ROUTINES, null)
            ?: return DefaultRoutines.DEFAULT_SLOTS
        val arr = JSONArray(raw)
        if (arr.length() == 0) return DefaultRoutines.DEFAULT_SLOTS
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            RoutineSlot(
                id = o.getString("id"),
                label = o.optString("label", o.getString("id")),
                hour = o.optInt("hour", 8).coerceIn(0, 23),
                minute = o.optInt("minute", 0).coerceIn(0, 59),
                enabled = o.optBoolean("enabled", true),
            )
        }
    }.getOrDefault(DefaultRoutines.DEFAULT_SLOTS)

    fun saveRoutineSlots(context: Context, slots: List<RoutineSlot>) {
        val arr = JSONArray()
        slots.forEach { slot ->
            arr.put(
                JSONObject()
                    .put("id", slot.id)
                    .put("label", slot.label)
                    .put("hour", slot.hour)
                    .put("minute", slot.minute)
                    .put("enabled", slot.enabled),
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ROUTINES, arr.toString())
            .apply()
    }

    fun loadRemindersEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_REMINDERS_ENABLED, true)

    fun saveRemindersEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_REMINDERS_ENABLED, enabled)
            .apply()
    }

    fun loadAlarmStyleEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALARM_STYLE_ENABLED, true)

    fun saveAlarmStyleEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ALARM_STYLE_ENABLED, enabled)
            .apply()
    }

    fun loadTakenToday(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedDate = prefs.getString(KEY_TAKEN_DATE, null)
        if (savedDate != todayDateKey()) return emptySet()
        return prefs.getStringSet(KEY_TAKEN_KEYS, emptySet())?.toSet() ?: emptySet()
    }

    fun saveTakenToday(context: Context, keys: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TAKEN_DATE, todayDateKey())
            .putStringSet(KEY_TAKEN_KEYS, keys)
            .apply()
    }

    fun loadDoseHistory(context: Context): List<DoseLogEntry> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DOSE_HISTORY, "[]")
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("medicineName", "")
            val ts = o.optLong("timestampMs", 0L)
            if (name.isBlank() || ts <= 0L) return@mapNotNull null
            DoseLogEntry(
                medicineId = o.optString("medicineId", ""),
                medicineName = name,
                dose = o.optString("dose", ""),
                slotLabel = o.optString("slotLabel", ""),
                timestampMs = ts,
                slotKey = o.optString("slotKey", ""),
            )
        }.sortedByDescending { it.timestampMs }
    }.getOrDefault(emptyList())

    fun saveDoseHistory(context: Context, history: List<DoseLogEntry>) {
        val trimmed = history.sortedByDescending { it.timestampMs }.take(MAX_DOSE_HISTORY)
        val arr = JSONArray()
        trimmed.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("medicineId", entry.medicineId)
                    .put("medicineName", entry.medicineName)
                    .put("dose", entry.dose)
                    .put("slotLabel", entry.slotLabel)
                    .put("timestampMs", entry.timestampMs)
                    .put("slotKey", entry.slotKey),
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DOSE_HISTORY, arr.toString())
            .apply()
    }

    fun recordDoseTaken(
        context: Context,
        currentHistory: List<DoseLogEntry>,
        item: TodayReminderItem,
    ): List<DoseLogEntry> {
        val entry = DoseLogEntry(
            medicineId = item.medicine.id,
            medicineName = item.medicine.name,
            dose = item.medicine.dose,
            slotLabel = item.slot.label,
            timestampMs = System.currentTimeMillis(),
            slotKey = item.slot.id,
        )
        val updated = (listOf(entry) + currentHistory).take(MAX_DOSE_HISTORY)
        saveDoseHistory(context, updated)
        return updated
    }

    fun removeDoseTakenToday(
        context: Context,
        currentHistory: List<DoseLogEntry>,
        item: TodayReminderItem,
    ): List<DoseLogEntry> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = todayDateKey()
        // Prefer exact slotKey match so two morning reminder times never remove each other's log.
        val exactIdx = currentHistory.indexOfFirst { entry ->
            entry.medicineId == item.medicine.id &&
                entry.slotKey.isNotBlank() &&
                entry.slotKey == item.slot.id &&
                fmt.format(Date(entry.timestampMs)) == today
        }
        val idx = if (exactIdx >= 0) {
            exactIdx
        } else {
            currentHistory.indexOfFirst { entry ->
                entry.medicineId == item.medicine.id &&
                    entry.slotLabel.equals(item.slot.label, ignoreCase = true) &&
                    fmt.format(Date(entry.timestampMs)) == today
            }
        }
        if (idx < 0) return currentHistory
        val updated = currentHistory.toMutableList().apply { removeAt(idx) }
        saveDoseHistory(context, updated)
        return updated
    }

    fun loadOnboardingCompleted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun saveOnboardingCompleted(context: Context, completed: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ONBOARDING_COMPLETED, completed)
            .apply()
    }

    private fun JSONArray?.toFloatList(): List<Float> {
        if (this == null) return emptyList()
        return List(length()) { optDouble(it, 0.0).toFloat() }
    }

    private fun List<Float>.toJsonArray(): JSONArray {
        val arr = JSONArray()
        for (v in this) {
            val rounded = kotlin.math.round(v * 100000.0) / 100000.0
            arr.put(rounded)
        }
        return arr
    }
}
