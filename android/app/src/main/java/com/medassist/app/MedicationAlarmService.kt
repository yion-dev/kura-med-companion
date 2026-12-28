package com.medassist.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Foreground alarm service that plays a looping alarm tone on USAGE_ALARM (ringing even on
 * Silent/Vibrate), pulses strong alarm vibration, speaks the medication reminder aloud, and
 * presents a full-screen lock-screen AlarmRingingActivity until the user taps Scan, Snooze, or Dismiss.
 */
class MedicationAlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var tts: TextToSpeech? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentTitle: String = "Kura Medication Alarm"
    private var currentBody: String = "Time for your scheduled medicine."
    private var currentSlotId: String = ""
    private var currentExpectedMedIds: String = ""
    private var currentSnoozeCount: Int = 0

    private val autoTimeoutRunnable = Runnable {
        val expected = currentExpectedMedIds.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (currentSnoozeCount < ReminderScheduler.MAX_AUTO_SNOOZES) {
            // Auto-silence after 90s and schedule a 10-minute follow-up snooze (capped at 3 retries).
            ReminderScheduler.scheduleSnooze(
                context = this,
                title = currentTitle,
                body = currentBody,
                expectedMedIds = expected,
                slotId = currentSlotId,
                delayMinutes = 10,
                snoozeCount = currentSnoozeCount + 1,
            )
        } else {
            // Stop looping forever; leave a quiet missed-dose notification on the lock screen.
            val cleanTitle = currentTitle.replace(Regex("(\\s*\\(Snoozed\\))+\\s*$"), "").trim()
            ReminderScheduler.showNotificationNow(
                context = this,
                title = "Missed reminder · $cleanTitle",
                body = currentBody,
                notificationId = MISSED_ALARM_NOTIFICATION_ID,
                expectedMedIds = expected,
                slotId = currentSlotId,
                urgentFullScreenFallback = false,
            )
        }
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        currentTitle = intent?.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Kura Medication Alarm"
        currentBody = intent?.getStringExtra(ReminderScheduler.EXTRA_BODY)
            ?: "Time to take your scheduled medicine."
        currentSlotId = intent?.getStringExtra(ReminderScheduler.EXTRA_SLOT_ID).orEmpty()
        currentExpectedMedIds = intent?.getStringExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS).orEmpty()
        currentSnoozeCount = intent?.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_COUNT, 0) ?: 0

        ensureAlarmChannel(this)
        acquireAlarmWakeLocks()
        releaseHandoffWakeLock()

        val fullScreenIntent = buildAlarmActivityIntent(
            context = this,
            title = currentTitle,
            body = currentBody,
            slotId = currentSlotId,
            expectedMedIds = currentExpectedMedIds,
        )
        val fullScreenPending = PendingIntent.getActivity(
            this,
            ALARM_NOTIFICATION_ID,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(this, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_SNOOZE
            putExtra(ReminderScheduler.EXTRA_TITLE, currentTitle)
            putExtra(ReminderScheduler.EXTRA_BODY, currentBody)
            putExtra(ReminderScheduler.EXTRA_SLOT_ID, currentSlotId)
            putExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS, currentExpectedMedIds)
        }
        val snoozePending = PendingIntent.getBroadcast(
            this,
            ALARM_NOTIFICATION_ID + 1,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = Intent(this, AlarmActionReceiver::class.java).apply {
            action = AlarmActionReceiver.ACTION_DISMISS
        }
        val dismissPending = PendingIntent.getBroadcast(
            this,
            ALARM_NOTIFICATION_ID + 2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle(currentTitle)
            .setContentText(currentBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(currentBody))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .addAction(0, "Snooze 10m", snoozePending)
            .addAction(0, "Dismiss", dismissPending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ALARM_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(ALARM_NOTIFICATION_ID, notification)
        }

        // Launch the full-screen alarm screen immediately when permitted (and fullScreenIntent handles lock screen).
        try {
            startActivity(fullScreenIntent)
        } catch (_: Throwable) {
            // Lock-screen fullScreenIntent handles presentation if background launch is restricted.
        }

        startAlarmSound()
        startAlarmVibration()
        speakAlarmCue()

        mainHandler.removeCallbacks(autoTimeoutRunnable)
        mainHandler.postDelayed(autoTimeoutRunnable, AUTO_TIMEOUT_MS)

        return START_NOT_STICKY
    }

    private fun startAlarmSound() {
        stopAlarmSound()
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return

        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            mp.setDataSource(this, alarmUri)
            mp.isLooping = true
            mp.prepare()
            mp.setVolume(0.85f, 0.85f)
            mp.start()
            mediaPlayer = mp
        } catch (_: Throwable) {
            // Audio playback failed; vibration + full-screen UI remain active.
        }
    }

    private fun stopAlarmSound() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Throwable) {
            // Ignore cleanup errors if player was already released.
        }
        mediaPlayer = null
    }

    private fun startAlarmVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        vibrator = vib

        val pattern = longArrayOf(0, 600, 350, 600, 950)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(pattern, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = android.os.VibrationAttributes.Builder()
                        .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                        .build()
                    vib.vibrate(effect, attrs)
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(
                        effect,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        } catch (_: Throwable) {
            // Ignore vibration hardware/permission errors.
        }
    }

    private fun speakAlarmCue() {
        val profile = AppStore.loadProfile(this)
        if (!profile.voiceEnabled) return
        // Clean up any previous TTS engine if a second alarm arrives while this service is active.
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        val spoken = "$currentTitle. $currentBody"
        val restoreVolumeRunnable = Runnable {
            try {
                mediaPlayer?.setVolume(0.85f, 0.85f)
            } catch (_: Throwable) {
            }
        }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val langResult = tts?.setLanguage(profile.language.locale)
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(java.util.Locale.ENGLISH)
                }
                tts?.setSpeechRate(if (profile.slowVoice) 0.78f else 0.96f)
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                tts?.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            mainHandler.removeCallbacks(restoreVolumeRunnable)
                            mainHandler.post(restoreVolumeRunnable)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.removeCallbacks(restoreVolumeRunnable)
                            mainHandler.post(restoreVolumeRunnable)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.removeCallbacks(restoreVolumeRunnable)
                            mainHandler.post(restoreVolumeRunnable)
                        }
                    },
                )
                mainHandler.postDelayed({
                    try {
                        mediaPlayer?.setVolume(0.28f, 0.28f)
                        val params = android.os.Bundle().apply {
                            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, profile.voiceVolume)
                        }
                        tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, params, "kura-alarm-tts")
                    } catch (_: Throwable) {
                    }
                    // Safety fallback cap in case an OEM TTS engine drops onDone.
                    mainHandler.postDelayed(restoreVolumeRunnable, 12_000L)
                }, 2200L)
            }
        }
    }

    private fun acquireAlarmWakeLocks() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        try {
            if (cpuWakeLock?.isHeld != true) {
                cpuWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kura:alarm_cpu").apply {
                    setReferenceCounted(false)
                    acquire(AUTO_TIMEOUT_MS + 10_000L)
                }
            }
            // Brief screen wakeup so locked phones illuminate immediately alongside fullScreenIntent.
            if (screenWakeLock?.isHeld != true) {
                @Suppress("DEPRECATION")
                screenWakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                    "kura:alarm_screen",
                ).apply {
                    setReferenceCounted(false)
                    acquire(15_000L)
                }
            }
        } catch (_: Throwable) {
            // WakeLock unavailable on restricted OEM; fullScreenIntent + foreground service continue.
        }
    }

    private fun releaseAlarmWakeLocks() {
        try {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        } catch (_: Throwable) {
        }
        screenWakeLock = null
        try {
            if (cpuWakeLock?.isHeld == true) cpuWakeLock?.release()
        } catch (_: Throwable) {
        }
        cpuWakeLock = null
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        stopAlarmSound()
        releaseAlarmWakeLocks()
        try {
            vibrator?.cancel()
        } catch (_: Throwable) {
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(ALARM_NOTIFICATION_ID)
        manager.cancel(FALLBACK_ALARM_NOTIFICATION_ID)
        // Notify any open AlarmRingingActivity to release FLAG_KEEP_SCREEN_ON and close.
        sendBroadcast(Intent(ACTION_ALARM_STOPPED).setPackage(packageName))
        super.onDestroy()
    }

    companion object {
        const val ALARM_CHANNEL_ID = "medassist_alarms"
        const val ALARM_NOTIFICATION_ID = 9501
        const val FALLBACK_ALARM_NOTIFICATION_ID = 9502
        const val MISSED_ALARM_NOTIFICATION_ID = 9503
        const val ACTION_STOP = "com.medassist.app.ACTION_STOP_ALARM"
        const val ACTION_ALARM_STOPPED = "com.medassist.app.ACTION_ALARM_STOPPED"
        private const val AUTO_TIMEOUT_MS = 90_000L

        private val handoffLock = Any()
        private var handoffWakeLock: PowerManager.WakeLock? = null

        fun acquireHandoffWakeLock(context: Context) {
            synchronized(handoffLock) {
                try {
                    val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        ?: return
                    if (handoffWakeLock?.isHeld != true) {
                        handoffWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kura:alarm_handoff").apply {
                            setReferenceCounted(false)
                            acquire(15_000L)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        }

        fun releaseHandoffWakeLock() {
            synchronized(handoffLock) {
                try {
                    if (handoffWakeLock?.isHeld == true) handoffWakeLock?.release()
                } catch (_: Throwable) {
                }
                handoffWakeLock = null
            }
        }

        fun ensureAlarmChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    ALARM_CHANNEL_ID,
                    "Medication Alarms",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Urgent full-screen medication alarms with sound and vibration"
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                    // Sound & vibration are managed directly by MedicationAlarmService via USAGE_ALARM.
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun buildAlarmActivityIntent(
            context: Context,
            title: String,
            body: String,
            slotId: String,
            expectedMedIds: String,
        ): Intent = Intent(context, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ReminderScheduler.EXTRA_TITLE, title)
            putExtra(ReminderScheduler.EXTRA_BODY, body)
            putExtra(ReminderScheduler.EXTRA_SLOT_ID, slotId)
            putExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS, expectedMedIds)
        }

        fun startAlarm(
            context: Context,
            title: String,
            body: String,
            slotId: String,
            expectedMedIds: List<String>,
            snoozeCount: Int = 0,
        ) {
            val intent = Intent(context, MedicationAlarmService::class.java).apply {
                putExtra(ReminderScheduler.EXTRA_TITLE, title)
                putExtra(ReminderScheduler.EXTRA_BODY, body)
                putExtra(ReminderScheduler.EXTRA_SLOT_ID, slotId)
                putExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS, expectedMedIds.joinToString(","))
                putExtra(ReminderScheduler.EXTRA_SNOOZE_COUNT, snoozeCount)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Throwable) {
                releaseHandoffWakeLock()
                // Fallback if foreground service launch is blocked by OEM restriction:
                ReminderScheduler.showNotificationNow(
                    context = context,
                    title = title,
                    body = body,
                    notificationId = FALLBACK_ALARM_NOTIFICATION_ID,
                    expectedMedIds = expectedMedIds,
                    slotId = slotId,
                    urgentFullScreenFallback = true,
                )
            }
        }

        fun stopAlarm(context: Context) {
            releaseHandoffWakeLock()
            try {
                context.stopService(Intent(context, MedicationAlarmService::class.java))
            } catch (_: Throwable) {
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(ALARM_NOTIFICATION_ID)
            manager.cancel(FALLBACK_ALARM_NOTIFICATION_ID)
            context.sendBroadcast(Intent(ACTION_ALARM_STOPPED).setPackage(context.packageName))
        }
    }
}

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SNOOZE -> {
                val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Kura Medication Alarm"
                val body = intent.getStringExtra(ReminderScheduler.EXTRA_BODY) ?: "Time for your medicine."
                val slotId = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT_ID).orEmpty()
                val expected = intent.getStringExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS)
                    .orEmpty()
                    .split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                MedicationAlarmService.stopAlarm(context)
                ReminderScheduler.scheduleSnooze(
                    context = context,
                    title = title,
                    body = body,
                    expectedMedIds = expected,
                    slotId = slotId,
                    delayMinutes = 10,
                )
            }
            ACTION_DISMISS -> {
                MedicationAlarmService.stopAlarm(context)
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.medassist.app.ACTION_SNOOZE_ALARM"
        const val ACTION_DISMISS = "com.medassist.app.ACTION_DISMISS_ALARM"
    }
}
