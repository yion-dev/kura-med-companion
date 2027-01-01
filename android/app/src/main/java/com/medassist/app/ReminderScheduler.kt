package com.medassist.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_ID = "medassist_reminders"
    const val EXTRA_SLOT_ID = "slot_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"
    const val EXTRA_OPEN_CHECK_CAMERA = "open_check_camera"
    const val EXTRA_EXPECTED_MED_IDS = "expected_med_ids"
    const val EXTRA_IS_SNOOZE = "is_snooze"
    const val EXTRA_SNOOZE_COUNT = "snooze_count"

    private const val PREF_SCHEDULED_CODES = "scheduled_alarm_codes"
    private const val PREF_SNOOZE_CODES = "scheduled_snooze_codes"
    private const val PREFS = "medassist_local"
    private const val SNOOZE_REQUEST_CODE = 4999
    private const val TEST_ALARM_REQUEST_CODE = 4998
    const val MAX_AUTO_SNOOZES = 3
    const val FALLBACK_ALARM_CHANNEL_ID = "medassist_alarm_fallback"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Medication Reminders",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Daily reminders for your scheduled medicines"
            }
            manager.createNotificationChannel(channel)

            val fallbackAlarmChannel = NotificationChannel(
                FALLBACK_ALARM_CHANNEL_ID,
                "Urgent Alarm Fallback",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "High-priority alarm sound & vibration fallback when background services are restricted"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 700)
                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (alarmUri != null) {
                    setSound(
                        alarmUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                }
            }
            manager.createNotificationChannel(fallbackAlarmChannel)
        }
        MedicationAlarmService.ensureAlarmChannel(context)
    }

    fun canUseExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return true
        return alarmManager.canScheduleExactAlarms()
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return nm.canUseFullScreenIntent()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Schedules an exact alarm N seconds from now so the user can lock their phone immediately
     * and verify background / lock-screen alarm ringing end-to-end.
     */
    fun scheduleDelayedTestAlarm(
        context: Context,
        title: String,
        body: String,
        expectedMedIds: List<String>,
        delaySeconds: Int = 10,
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT_ID, "lock_screen_test")
            putExtra(EXTRA_EXPECTED_MED_IDS, expectedMedIds.joinToString(","))
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            TEST_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerMs = System.currentTimeMillis() + delaySeconds * 1000L
        scheduleExactOrFallback(context, alarmManager, triggerMs, pending)
    }

    /**
     * Cancels every scheduled daily alarm, snooze alarm, test alarm, and active ringing service.
     * MUST be called before wiping SharedPreferences on data reset so no ghost alarms remain.
     */
    fun cancelAllAlarms(context: Context) {
        MedicationAlarmService.stopAlarm(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val codes = mutableSetOf<Int>()
        prefs.getStringSet(PREF_SCHEDULED_CODES, emptySet()).orEmpty()
            .mapNotNullTo(codes) { it.toIntOrNull() }
        prefs.getStringSet(PREF_SNOOZE_CODES, emptySet()).orEmpty()
            .mapNotNullTo(codes) { it.toIntOrNull() }
        for (legacy in 4000..4009) codes.add(legacy)
        for (daily in 4100..4130) codes.add(daily)
        codes.add(SNOOZE_REQUEST_CODE)
        codes.add(TEST_ALARM_REQUEST_CODE)

        for (reqCode in codes) {
            val baseIntent = Intent(context, ReminderReceiver::class.java)
            val existing = PendingIntent.getBroadcast(
                context,
                reqCode,
                baseIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
        }
        prefs.edit()
            .putStringSet(PREF_SCHEDULED_CODES, emptySet())
            .putStringSet(PREF_SNOOZE_CODES, emptySet())
            .apply()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancelAll()
    }

    /**
     * Schedules exact alarm-clock reminders grouped by each medicine's exact reminder time (HH:mm).
     * Uses AlarmManager.setAlarmClock() when permitted so alarms wake Doze reliably on time,
     * falling back gracefully to setAndAllowWhileIdle() if exact alarm permission is disabled.
     */
    fun syncAlarms(
        context: Context,
        medicines: List<Medicine>,
        slots: List<RoutineSlot>,
        enabled: Boolean,
        language: AppLanguage = AppStore.loadProfile(context).language,
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // Cancel all previously scheduled request codes cleanly.
        val previousCodes = prefs.getStringSet(PREF_SCHEDULED_CODES, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toMutableSet()
        for (legacy in 4000..4009) previousCodes.add(legacy)

        for (reqCode in previousCodes) {
            val baseIntent = Intent(context, ReminderReceiver::class.java)
            val existing = PendingIntent.getBroadcast(
                context,
                reqCode,
                baseIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (existing != null) {
                alarmManager.cancel(existing)
            }
        }

        if (!enabled || medicines.isEmpty()) {
            prefs.edit().putStringSet(PREF_SCHEDULED_CODES, emptySet()).apply()
            return
        }

        data class GroupedAlarm(
            val time: MedicineReminderTime,
            val meds: MutableList<Medicine>,
        )

        val grouped = linkedMapOf<String, GroupedAlarm>()
        for (med in medicines) {
            for (rt in med.effectiveReminderTimes(slots)) {
                if (!rt.enabled) continue
                val bucket = grouped.getOrPut(rt.key) { GroupedAlarm(rt, mutableListOf()) }
                if (bucket.meds.none { it.id == med.id }) {
                    bucket.meds.add(med)
                }
            }
        }

        val scheduledCodes = mutableSetOf<String>()
        val now = Calendar.getInstance()
        grouped.values
            .sortedBy { it.time.minutesSinceMidnight() }
            .forEachIndexed { idx, bucket ->
                val requestCode = 4100 + idx
                scheduledCodes.add(requestCode.toString())

                val medSummary = bucket.meds.joinToString(", ") { med ->
                    val qty = med.formattedQuantity()
                    val detail = listOf(qty, med.dose).filter { it.isNotBlank() }.joinToString(" · ")
                    "${med.name} ($detail)"
                }
                val label = bucket.time.label.ifBlank { DefaultRoutines.labelForHour(bucket.time.hour) }
                val title = VoicePhrases.reminderNotificationTitle(language, label, bucket.time.formattedTime())
                val body = VoicePhrases.reminderNotificationBody(language, medSummary)

                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    putExtra(EXTRA_SLOT_ID, bucket.time.key)
                    putExtra(EXTRA_EXPECTED_MED_IDS, bucket.meds.joinToString(",") { it.id })
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_BODY, body)
                    putExtra(EXTRA_IS_SNOOZE, false)
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val trigger = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, bucket.time.hour)
                    set(Calendar.MINUTE, bucket.time.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    // 10-second safety guard against early RTC wakeup jitter double-firing the same minute.
                    if (timeInMillis <= now.timeInMillis + 10_000L) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                scheduleExactOrFallback(context, alarmManager, trigger.timeInMillis, pending)
            }

        prefs.edit().putStringSet(PREF_SCHEDULED_CODES, scheduledCodes).apply()
    }

    fun scheduleSnooze(
        context: Context,
        title: String,
        body: String,
        expectedMedIds: List<String>,
        slotId: String,
        delayMinutes: Int = 10,
        snoozeCount: Int = 1,
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val cleanTitle = title.replace(Regex("(\\s*\\(Snoozed\\))+\\s*$"), "").trim()
        val requestCode = if (slotId.isNotBlank()) {
            5000 + ((slotId.hashCode() and 0x7FFFFFFF) % 500)
        } else {
            SNOOZE_REQUEST_CODE
        }
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT_ID, slotId)
            putExtra(EXTRA_EXPECTED_MED_IDS, expectedMedIds.joinToString(","))
            putExtra(EXTRA_TITLE, "$cleanTitle (Snoozed)")
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_IS_SNOOZE, true)
            putExtra(EXTRA_SNOOZE_COUNT, snoozeCount)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tracked = prefs.getStringSet(PREF_SNOOZE_CODES, emptySet()).orEmpty().toMutableSet()
        tracked.add(requestCode.toString())
        prefs.edit().putStringSet(PREF_SNOOZE_CODES, tracked).apply()

        val triggerMs = System.currentTimeMillis() + delayMinutes * 60_000L
        scheduleExactOrFallback(context, alarmManager, triggerMs, pending)
    }

    private fun scheduleExactOrFallback(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        operation: PendingIntent,
    ) {
        if (canUseExactAlarms(context)) {
            val showIntent = PendingIntent.getActivity(
                context,
                4099,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                    operation,
                )
                return
            } catch (_: SecurityException) {
                // Fall back to inexact idle-safe alarm below.
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    fun triggerReminderAlert(
        context: Context,
        title: String,
        body: String,
        expectedMedIds: List<String> = emptyList(),
        slotId: String = "",
        snoozeCount: Int = 0,
    ) {
        ensureChannel(context)
        if (AppStore.loadAlarmStyleEnabled(context)) {
            MedicationAlarmService.startAlarm(
                context = context,
                title = title,
                body = body,
                slotId = slotId,
                expectedMedIds = expectedMedIds,
                snoozeCount = snoozeCount,
            )
        } else {
            MedicationAlarmService.releaseHandoffWakeLock()
            showNotificationNow(
                context = context,
                title = title,
                body = body,
                notificationId = slotId.ifBlank { title }.hashCode(),
                expectedMedIds = expectedMedIds,
                slotId = slotId,
            )
        }
    }

    fun showNotificationNow(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = 9001,
        expectedMedIds: List<String> = emptyList(),
        slotId: String = "",
        urgentFullScreenFallback: Boolean = false,
    ) {
        ensureChannel(context)
        val openIntent = if (urgentFullScreenFallback) {
            MedicationAlarmService.buildAlarmActivityIntent(
                context = context,
                title = title,
                body = body,
                slotId = slotId,
                expectedMedIds = expectedMedIds.joinToString(","),
            )
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_CHECK_CAMERA, true)
                if (expectedMedIds.isNotEmpty()) {
                    putExtra(EXTRA_EXPECTED_MED_IDS, expectedMedIds.joinToString(","))
                }
                if (slotId.isNotBlank()) {
                    putExtra(EXTRA_SLOT_ID, slotId)
                }
            }
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val channelId = if (urgentFullScreenFallback) FALLBACK_ALARM_CHANNEL_ID else CHANNEL_ID
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (urgentFullScreenFallback) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentPending)
            .setAutoCancel(true)
        if (urgentFullScreenFallback) {
            builder
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setFullScreenIntent(contentPending, true)
        }
        val notification = builder.build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet.
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Hold a CPU WakeLock across the asynchronous BroadcastReceiver -> MedicationAlarmService
        // handoff; MedicationAlarmService releases it once its own foreground WakeLock is acquired.
        MedicationAlarmService.acquireHandoffWakeLock(context)
        var handedOffToService = false
        try {
            val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Kura Medication Alarm"
            val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY)
                ?: "Time for your scheduled medicine. Tap to scan your pill or bottle in Kura."
            val slotId = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT_ID) ?: "med"
            val isSnooze = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_SNOOZE, false)
            val snoozeCount = intent.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_COUNT, 0)
            val expectedMedIds = intent.getStringExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS)
                .orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            handedOffToService = AppStore.loadAlarmStyleEnabled(context)
            // Trigger full alarm (or gentle notification depending on user setting)
            ReminderScheduler.triggerReminderAlert(
                context = context,
                title = title,
                body = body,
                expectedMedIds = expectedMedIds,
                slotId = slotId,
                snoozeCount = snoozeCount,
            )

            // Reschedule tomorrow's exact alarm automatically for daily scheduled reminders.
            if (!isSnooze && AppStore.loadRemindersEnabled(context)) {
                val medicines = AppStore.loadMedicines(context)
                val slots = AppStore.loadRoutineSlots(context)
                val profile = AppStore.loadProfile(context)
                ReminderScheduler.syncAlarms(context, medicines, slots, true, profile.language)
            }
        } finally {
            if (!handedOffToService) {
                MedicationAlarmService.releaseHandoffWakeLock()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val validActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
        if (intent.action in validActions) {
            val medicines = AppStore.loadMedicines(context)
            val slots = AppStore.loadRoutineSlots(context)
            val enabled = AppStore.loadRemindersEnabled(context)
            val profile = AppStore.loadProfile(context)
            ReminderScheduler.syncAlarms(context, medicines, slots, enabled, profile.language)
        }
    }
}
