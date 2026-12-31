package com.medassist.app

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.medassist.app.ui.PreviewSampleData
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medassist.app.ui.AmbientAuraBackground
import com.medassist.app.ui.AppIcon
import com.medassist.app.ui.AppIcons
import com.medassist.app.ui.AuraMood
import com.medassist.app.ui.HairlinePillButton
import com.medassist.app.ui.MedAssistStrings
import com.medassist.app.ui.MiniPillModelBadge
import com.medassist.app.ui.PillAppearance
import com.medassist.app.ui.PillPhotoImage
import com.medassist.app.ui.PrimaryWhitePillButton
import com.medassist.app.ui.theme.MedAssistTheme
import com.medassist.app.ui.theme.MedAssistThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen Obsidian Medication Alarm Activity that wakes the lock screen when a scheduled
 * reminder fires, lists the exact medication(s) due right now, and lets the user jump straight
 * into one-by-one pill/bottle scanning ("Scan & verify medicine"), snooze 10 min, or dismiss.
 */
class AlarmRingingActivity : ComponentActivity() {

    private val alarmTitleState = mutableStateOf("Medication Alarm")
    private val alarmBodyState = mutableStateOf("Time to take your scheduled medicine.")
    private val slotIdState = mutableStateOf("")
    private val expectedIdsState = mutableStateOf<List<String>>(emptyList())
    private val dueMedsState = mutableStateOf<List<Medicine>>(emptyList())
    private var allMedsSnapshot: List<Medicine> = emptyList()

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == MedicationAlarmService.ACTION_ALARM_STOPPED) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                finish()
            }
        }
    }

    private fun applyAlarmIntent(targetIntent: Intent?) {
        val title = targetIntent?.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Medication Alarm"
        val body = targetIntent?.getStringExtra(ReminderScheduler.EXTRA_BODY)
            ?: "Time to take your scheduled medicine."
        val slotId = targetIntent?.getStringExtra(ReminderScheduler.EXTRA_SLOT_ID).orEmpty()
        val expectedIds = targetIntent?.getStringExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS)
            .orEmpty()
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val allMeds = AppStore.loadMedicines(this)
        allMedsSnapshot = allMeds
        alarmTitleState.value = title
        alarmBodyState.value = body
        slotIdState.value = slotId
        expectedIdsState.value = expectedIds
        dueMedsState.value = if (expectedIds.isNotEmpty()) {
            expectedIds.mapNotNull { id -> allMeds.firstOrNull { it.id == id } }
        } else {
            emptyList()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyAlarmIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val userProfile = AppStore.loadProfile(this)
        val isLight = userProfile.displayMode == AppDisplayMode.DAYLIGHT_LIGHT
        val barStyle = if (isLight) {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        super.onCreate(savedInstanceState)
        enableLockScreenWake()
        applyAlarmIntent(intent)

        ContextCompat.registerReceiver(
            this,
            stopReceiver,
            IntentFilter(MedicationAlarmService.ACTION_ALARM_STOPPED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        setContent {
            val title by alarmTitleState
            val body by alarmBodyState
            val slotId by slotIdState
            val expectedIds by expectedIdsState
            val dueMeds by dueMedsState

            MedAssistTheme(
                displayMode = userProfile.displayMode,
                textSize = userProfile.textSize,
                uiLanguage = userProfile.uiLanguage,
            ) {
                AlarmRingingScreen(
                    title = title,
                    body = body,
                    dueMedicines = dueMeds,
                    onScanAndVerify = {
                        MedicationAlarmService.stopAlarm(this)
                        val launch = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(ReminderScheduler.EXTRA_OPEN_CHECK_CAMERA, true)
                            if (expectedIds.isNotEmpty()) {
                                putExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS, expectedIds.joinToString(","))
                            }
                            if (slotId.isNotBlank()) {
                                putExtra(ReminderScheduler.EXTRA_SLOT_ID, slotId)
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            if (km?.isKeyguardLocked == true) {
                                km.requestDismissKeyguard(
                                    this,
                                    object : KeyguardManager.KeyguardDismissCallback() {
                                        override fun onDismissSucceeded() {
                                            startActivity(launch)
                                            finish()
                                        }

                                        override fun onDismissCancelled() {
                                            // Do NOT launch MainActivity behind the lock screen if unlock was cancelled.
                                        }
                                    },
                                )
                                return@AlarmRingingScreen
                            }
                        }
                        startActivity(launch)
                        finish()
                    },
                    onAlreadyTook = {
                        MedicationAlarmService.stopAlarm(this)
                        val slots = AppStore.loadRoutineSlots(this)
                        val taken = AppStore.loadTakenToday(this).toMutableSet()
                        var history = AppStore.loadDoseHistory(this)
                        val todayItems = DefaultRoutines.buildTodayReminders(allMedsSnapshot, slots, taken)
                        val targets = if (dueMeds.isNotEmpty()) {
                            dueMeds.mapNotNull { med ->
                                todayItems.firstOrNull {
                                    it.medicine.id == med.id &&
                                        !it.isTaken &&
                                        (slotId.isBlank() || it.slot.id.equals(slotId, ignoreCase = true))
                                } ?: todayItems.firstOrNull { it.medicine.id == med.id && !it.isTaken }
                            }
                        } else {
                            emptyList()
                        }
                        targets.forEach { item ->
                            taken.add(item.key)
                            history = AppStore.recordDoseTaken(this, history, item)
                        }
                        AppStore.saveTakenToday(this, taken)
                        finish()
                    },
                    onSnooze = {
                        MedicationAlarmService.stopAlarm(this)
                        ReminderScheduler.scheduleSnooze(
                            context = this,
                            title = title,
                            body = body,
                            expectedMedIds = expectedIds,
                            slotId = slotId,
                            delayMinutes = 10,
                        )
                        finish()
                    },
                    onDismiss = {
                        MedicationAlarmService.stopAlarm(this)
                        finish()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            unregisterReceiver(stopReceiver)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun enableLockScreenWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@Composable
private fun AlarmRingingScreen(
    title: String,
    body: String,
    dueMedicines: List<Medicine>,
    onScanAndVerify: () -> Unit,
    onAlreadyTook: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    var currentTimeText by remember {
        mutableStateOf(SimpleDateFormat("h:mm a", Locale.US).format(Date()))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000L)
            currentTimeText = SimpleDateFormat("h:mm a", Locale.US).format(Date())
        }
    }
    val pulseTransition = rememberInfiniteTransition(label = "alarm-pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alarm-ring-scale",
    )

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        AmbientAuraBackground(mood = AuraMood.UNCERTAIN)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(14.dp))

            // Pulsing alarm beacon
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(92.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tokens.accentAmber.copy(alpha = 0.42f),
                                tokens.accentAmber.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                        ),
                        radius = size.minDimension * 0.46f * pulseScale,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(if (tokens.isLight) tokens.surfaceCard else Color.Black.copy(alpha = 0.65f))
                        .border(1.5.dp, tokens.accentAmber, CircleShape),
                ) {
                    AppIcon(AppIcons.Bell, null, size = 28.dp, tint = tokens.accentAmber)
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = strings.medicationAlarmHeader,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.8.sp),
                color = tokens.accentAmber,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Assertive
                },
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = currentTimeText,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 52.sp,
                    lineHeight = 56.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-1.2).sp,
                ),
                color = tokens.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = tokens.textSecondary,
                textAlign = TextAlign.Center,
            )

            // List of exact medication(s) due right now
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                if (dueMedicines.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(1.dp, tokens.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.textPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                } else {
                    if (dueMedicines.size > 1) {
                        Text(
                            text = "${dueMedicines.size} MEDICATIONS DUE · SCAN ONE BY ONE",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                        )
                    }
                    dueMedicines.forEachIndexed { idx, med ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.surfaceCard,
                            border = BorderStroke(1.dp, tokens.hairlineStrong),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                val thumb = med.pillPhotos.firstOrNull()
                                if (thumb != null) {
                                    PillPhotoImage(
                                        filePath = thumb.filePath,
                                        contentDescription = "${med.name} pill photo",
                                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                                    )
                                } else {
                                    MiniPillModelBadge(
                                        appearance = PillAppearance(
                                            pillType = med.pillType,
                                            pillShape = med.pillShape,
                                            pillColor = med.pillColor,
                                            pillSecondaryColor = med.pillSecondaryColor,
                                            pillSize = med.pillSize,
                                            pillScored = med.pillScored,
                                        ),
                                        size = 52.dp,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (dueMedicines.size > 1) {
                                        Text(
                                            text = "MEDICINE ${idx + 1} OF ${dueMedicines.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.accentSage,
                                        )
                                    }
                                    Text(
                                        text = med.name,
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val detail = listOfNotNull(
                                        med.formattedQuantity(),
                                        med.dose.takeIf { it.isNotBlank() },
                                        med.schedule.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    if (detail.isNotBlank()) {
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                            color = tokens.textSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Giant accessible action buttons
            val primaryCta = when {
                dueMedicines.size > 1 -> "Scan 1 of ${dueMedicines.size} · ${dueMedicines.first().name}"
                dueMedicines.size == 1 -> "${strings.scanAndVerifyMedicine} · ${dueMedicines.first().name}"
                else -> strings.scanAndVerifyMedicine
            }
            PrimaryWhitePillButton(
                text = primaryCta,
                onClick = onScanAndVerify,
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
            )
            Spacer(Modifier.height(10.dp))
            if (dueMedicines.isNotEmpty()) {
                HairlinePillButton(
                    text = if (dueMedicines.size == 1) strings.alreadyTookIt else "${strings.alreadyTookIt} (${dueMedicines.size})",
                    icon = AppIcons.Check,
                    onClick = onAlreadyTook,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HairlinePillButton(
                    text = strings.snooze10Min,
                    icon = AppIcons.Clock,
                    onClick = onSnooze,
                    modifier = Modifier.weight(1f),
                )
                HairlinePillButton(
                    text = strings.dismiss,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Preview(name = "Alarm Ringing — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun AlarmRingingDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        AlarmRingingScreen(
            title = "Morning medicines",
            body = "Time to take Amlodipine 5 mg and Metformin 500 mg.",
            dueMedicines = PreviewSampleData.medicines.take(2),
            onScanAndVerify = {},
            onAlreadyTook = {},
            onSnooze = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "Alarm Ringing — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun AlarmRingingLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        AlarmRingingScreen(
            title = "Morning medicines",
            body = "Time to take Amlodipine 5 mg and Metformin 500 mg.",
            dueMedicines = PreviewSampleData.medicines.take(2),
            onScanAndVerify = {},
            onAlreadyTook = {},
            onSnooze = {},
            onDismiss = {},
        )
    }
}
