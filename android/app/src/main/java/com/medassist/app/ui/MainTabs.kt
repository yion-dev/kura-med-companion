package com.medassist.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.medassist.app.AppDisplayMode
import com.medassist.app.ui.theme.MedAssistTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.medassist.app.DailyIntakeGroup
import com.medassist.app.DefaultRoutines
import com.medassist.app.DoseHistoryHelper
import com.medassist.app.DoseLogEntry
import com.medassist.app.GreetingHelper
import com.medassist.app.MedicalIdFormatter
import com.medassist.app.Medicine
import com.medassist.app.ReminderScheduler
import com.medassist.app.RoutineSlot
import com.medassist.app.TodayReminderItem
import com.medassist.app.UserMedicationStats
import com.medassist.app.UserProfile
import com.medassist.app.ui.theme.MedAssistThemeTokens

private const val MAX_PILL_PHOTOS = 5
private const val RECOMMENDED_PILL_PHOTOS = 3

/**
 * HOME ("Today") — Weekday strip + Bell & Settings on top right, big editorial greeting,
 * open atmospheric gradient-blob space, and bottom-docked Next Reminder + Today's Pill Reminders.
 */
@Composable
fun TodayTabScreen(
    profile: UserProfile,
    medicines: List<Medicine>,
    routineSlots: List<RoutineSlot>,
    takenToday: Set<String>,
    doseHistory: List<DoseLogEntry> = emptyList(),
    stats: UserMedicationStats,
    selectedSlotFilter: String,
    busyMessage: String?,
    error: String?,
    onSelectSlotFilter: (String) -> Unit,
    onToggleTaken: (TodayReminderItem) -> Unit,
    onVerifySlot: (TodayReminderItem) -> Unit,
    onSelectMedicine: (Medicine) -> Unit,
    onScanLabel: () -> Unit,
    onOpenAddMenu: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onSpeakHistory: (String) -> Unit = {},
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    var showHistoryDialog by rememberSaveable { mutableStateOf(false) }
    var historyInitialDateKey by rememberSaveable { mutableStateOf<String?>(null) }
    var historyInitialDateLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val loggedWeekdays = remember(doseHistory) { DoseHistoryHelper.currentWeekDaysWithLogs(doseHistory) }
    val reminders = remember(medicines, routineSlots, takenToday) {
        DefaultRoutines.buildTodayReminders(medicines, routineSlots, takenToday)
    }
    val nextUp = remember(reminders) { DefaultRoutines.findNextReminder(reminders) }
    val overdueReminders = remember(reminders) { DefaultRoutines.findOverdueReminders(reminders) }
    val pendingCount = reminders.count { !it.isTaken }
    val takenCount = reminders.count { it.isTaken }

    val slotTabs = remember(routineSlots) {
        listOf("Up Next") + routineSlots.filter { it.enabled }.map { it.label }
    }
    val effectiveSelectedTab = remember(selectedSlotFilter, slotTabs) {
        if (selectedSlotFilter.equals("All", ignoreCase = true) || selectedSlotFilter !in slotTabs) {
            "Up Next"
        } else {
            selectedSlotFilter
        }
    }
    val slotsWithPills = remember(reminders) { reminders.map { it.slot.label }.toSet() }

    // Show ONLY ONE medication set at a time:
    // - On "Up Next": strictly the single next upcoming scheduled time set (all pills due at that exact time).
    // - On a specific slot tab: strictly that slot's medication set.
    val activeSet = remember(reminders, nextUp, effectiveSelectedTab) {
        if (effectiveSelectedTab == "Up Next") {
            val anchor = nextUp
            if (anchor == null || anchor.isTaken) {
                emptyList()
            } else {
                reminders.filter {
                    it.slot.hour == anchor.slot.hour && it.slot.minute == anchor.slot.minute
                }
            }
        } else {
            reminders.filter { it.slot.label.equals(effectiveSelectedTab, ignoreCase = true) }
        }
    }

    val bigGreeting = remember(profile.name, profile.uiLanguage) {
        GreetingHelper.localizedGreeting(profile, useUiLanguage = true)
    }

    if (showHistoryDialog) {
        IntakeHistoryDialog(
            userName = profile.name,
            doseHistory = doseHistory,
            dayStreak = stats.dayStreak,
            initialDateKey = historyInitialDateKey,
            initialDateLabel = historyInitialDateLabel,
            onSpeak = onSpeakHistory,
            onDismiss = { showHistoryDialog = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp),
    ) {
        WeekdayStripBar(
            hasPendingReminders = pendingCount > 0,
            loggedWeekdays = loggedWeekdays,
            onSelectWeekday = { dow ->
                val (dateKey, label) = DoseHistoryHelper.dateKeyForCurrentWeekDay(dow)
                historyInitialDateKey = dateKey
                historyInitialDateLabel = label
                showHistoryDialog = true
            },
            onNotificationsClick = onOpenNotifications,
            onSettingsClick = onOpenSettings,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val minContentHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = minContentHeight)
                    .padding(top = 14.dp, bottom = 120.dp),
            ) {
                Text(
                    text = bigGreeting,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 36.sp,
                        lineHeight = 42.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = (-0.5).sp,
                    ),
                    color = tokens.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        medicines.isEmpty() -> "Private voice-first pill reminders"
                        reminders.isEmpty() -> "No reminders scheduled for today"
                        pendingCount == 0 -> "All $takenCount pill(s) taken today"
                        else -> "$pendingCount reminder(s) left today  ·  $takenCount taken"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                )

                // Surface missed / overdue earlier doses prominently so seniors never overlook them!
                if (effectiveSelectedTab == "Up Next" && overdueReminders.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.overdueBg,
                        border = BorderStroke(if (tokens.isHighContrast) 1.5.dp else 1.dp, tokens.accentCrimson.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${strings.overdueHeader} · ${overdueReminders.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentCrimson,
                                )
                                Surface(
                                    onClick = { onVerifySlot(overdueReminders.first()) },
                                    shape = CircleShape,
                                    color = tokens.accentCrimson.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, tokens.accentCrimson.copy(alpha = 0.65f)),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = strings.verifyNow,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = tokens.textPrimary,
                                        )
                                    }
                                }
                            }
                            overdueReminders.forEach { overdueItem ->
                                CompactReminderRow(
                                    item = overdueItem,
                                    onToggleTaken = { onToggleTaken(overdueItem) },
                                    onOpenMedicine = { onSelectMedicine(overdueItem.medicine) },
                                )
                            }
                        }
                    }
                }

                busyMessage?.let {
                    Spacer(Modifier.height(12.dp))
                    MinimalBusyStrip(it)
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    MinimalNoticeLine(message = it, accent = tokens.accentAmber)
                }

                Spacer(Modifier.weight(1f, fill = true))
                Spacer(Modifier.height(20.dp))

                if (medicines.isEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "START YOUR ROUTINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                        )
                        Text(
                            text = "Scan a medicine box or add a pill manually to see your daily schedule here.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.textPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        PrimaryWhitePillButton(
                            text = strings.scanMedicineLabel,
                            onClick = onScanLabel,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HairlinePillButton(
                            text = strings.scanPrescriptionOrManual,
                            onClick = onOpenAddMenu,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    when {
                        activeSet.isEmpty() && effectiveSelectedTab == "Up Next" && pendingCount == 0 && reminders.isNotEmpty() -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            ) {
                                Text(
                                    text = strings.allDoneToday,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentSage,
                                )
                                Text(
                                    text = strings.allCaughtUp,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    text = "You've taken all $takenCount scheduled dose${if (takenCount == 1) "" else "s"} for today.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                )
                            }
                        }

                        activeSet.isEmpty() -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            ) {
                                Text(
                                    text = effectiveSelectedTab.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                )
                                Text(
                                    text = "No medications scheduled for $effectiveSelectedTab.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                )
                            }
                        }

                        activeSet.size == 1 -> {
                            // Single-medicine upcoming set: clean editorial hero with zero duplicate list card.
                            val heroItem = activeSet.first()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectMedicine(heroItem.medicine) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = if (heroItem.isTaken) {
                                            "TAKEN  ·  ${heroItem.slot.formattedTime()}  ·  ${heroItem.slot.label.uppercase()}"
                                        } else {
                                            "UP NEXT  ·  ${heroItem.slot.formattedTime()}  ·  ${heroItem.slot.label.uppercase()}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (heroItem.isTaken) tokens.accentSage else tokens.accentAmber,
                                    )
                                    Text(
                                        text = heroItem.medicine.name.uppercase(),
                                        style = MaterialTheme.typography.displaySmall,
                                        color = tokens.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val desc = listOfNotNull(
                                        heroItem.medicine.formattedQuantity(),
                                        heroItem.medicine.dose.takeIf { it.isNotBlank() },
                                        heroItem.medicine.schedule.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    if (desc.isNotBlank()) {
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (!heroItem.isTaken) {
                                        Spacer(Modifier.height(6.dp))
                                        Surface(
                                            onClick = { onVerifySlot(heroItem) },
                                            shape = RoundedCornerShape(50),
                                            color = tokens.subtleFill,
                                            border = BorderStroke(1.dp, tokens.hairlineStrong),
                                            modifier = Modifier.heightIn(min = 36.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                            ) {
                                                AppIcon(AppIcons.Camera, null, size = 14.dp, tint = tokens.textPrimary)
                                                Text(
                                                    text = strings.verifyPillOrBottle,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Normal,
                                                    ),
                                                    color = tokens.textPrimary,
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                TakenCircleButton(
                                    taken = heroItem.isTaken,
                                    medicineName = heroItem.medicine.name,
                                    onClick = { onToggleTaken(heroItem) },
                                    large = true,
                                )
                            }
                        }

                        else -> {
                            // Multi-medicine set due at the SAME upcoming time: one unified set header + its pills only.
                            val firstItem = activeSet.first()
                            val pendingInSet = activeSet.count { !it.isTaken }
                            val allSetTaken = pendingInSet == 0
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = if (allSetTaken) {
                                                "TAKEN  ·  ${firstItem.slot.formattedTime()}  ·  ${firstItem.slot.label.uppercase()}"
                                            } else {
                                                "UP NEXT  ·  ${firstItem.slot.formattedTime()}  ·  ${firstItem.slot.label.uppercase()}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (allSetTaken) tokens.accentSage else tokens.accentAmber,
                                        )
                                        Text(
                                            text = "${activeSet.size} MEDICATIONS",
                                            style = MaterialTheme.typography.displaySmall,
                                            color = tokens.textPrimary,
                                        )
                                        Text(
                                            text = if (allSetTaken) {
                                                "All ${activeSet.size} taken for this time"
                                            } else {
                                                "$pendingInSet of ${activeSet.size} left in this set"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.textSecondary,
                                        )
                                    }
                                    if (!allSetTaken) {
                                        val verifyAnchor = activeSet.firstOrNull { !it.isTaken } ?: firstItem
                                        Surface(
                                            onClick = { onVerifySlot(verifyAnchor) },
                                            shape = RoundedCornerShape(50),
                                            color = tokens.subtleFill,
                                            border = BorderStroke(1.dp, tokens.hairlineStrong),
                                            modifier = Modifier.heightIn(min = 42.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                            ) {
                                                AppIcon(AppIcons.Camera, null, size = 14.dp, tint = tokens.textPrimary)
                                                Text(
                                                    text = strings.verifySet,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    ),
                                                    color = tokens.textPrimary,
                                                )
                                            }
                                        }
                                    }
                                }

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    activeSet.forEach { item ->
                                        CompactReminderRow(
                                            item = item,
                                            onToggleTaken = { onToggleTaken(item) },
                                            onOpenMedicine = { onSelectMedicine(item.medicine) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    SpotlightTabRow(
                        tabs = slotTabs,
                        selectedTab = effectiveSelectedTab,
                        onSelectTab = onSelectSlotFilter,
                        dotTabs = slotsWithPills,
                    )

                    if (medicines.isNotEmpty() || stats.lastDose != null) {
                        Spacer(Modifier.height(18.dp))
                        HomeActivityLogCard(
                            stats = stats,
                            onOpenHistory = {
                                historyInitialDateKey = null
                                historyInitialDateLabel = null
                                showHistoryDialog = true
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeActivityLogCard(
    stats: UserMedicationStats,
    onOpenHistory: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val lastDose = stats.lastDose

    Surface(
        onClick = onOpenHistory,
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceCard,
        border = BorderStroke(1.dp, tokens.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "LAST TAKEN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp,
                        ),
                        color = tokens.textMuted,
                    )
                    Text(
                        text = "· HISTORY ›",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.8.sp,
                        ),
                        color = tokens.accentSage,
                    )
                }
                if (lastDose != null) {
                    val medLabel = listOf(lastDose.medicineName, lastDose.dose)
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    Text(
                        text = medLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = DoseHistoryHelper.formatTimestamp(lastDose.timestampMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = tokens.accentSage,
                    )
                } else {
                    Text(
                        text = "No doses logged yet",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = tokens.textSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(0.75.dp)
                    .height(34.dp)
                    .background(tokens.hairline),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${stats.dayStreak}d",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Light,
                        ),
                        color = tokens.textPrimary,
                    )
                    Text(
                        text = "STREAK",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = tokens.textMuted,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${stats.totalDosesLogged}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Light,
                        ),
                        color = tokens.textPrimary,
                    )
                    Text(
                        text = "LOGGED",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = tokens.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun IntakeHistoryDialog(
    userName: String,
    doseHistory: List<DoseLogEntry>,
    dayStreak: Int,
    initialDateKey: String?,
    initialDateLabel: String?,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    val allGroups = remember(doseHistory) { DoseHistoryHelper.groupByDay(doseHistory) }
    val weekDays = remember(doseHistory) { DoseHistoryHelper.currentWeekSummaries(doseHistory) }
    val last7Count = remember(doseHistory) { DoseHistoryHelper.countLast7Days(doseHistory) }
    var selectedDateKey by remember(initialDateKey) { mutableStateOf(initialDateKey) }
    var selectedDateLabel by remember(initialDateLabel) { mutableStateOf(initialDateLabel) }

    val visibleGroups = remember(allGroups, selectedDateKey) {
        if (selectedDateKey == null) allGroups else allGroups.filter { it.dateKey == selectedDateKey }
    }

    fun shareLog() {
        val text = DoseHistoryHelper.buildShareableLogText(doseHistory, userName)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Kura Medication Intake Log")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share Intake Log"))
        } catch (_: Throwable) {
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.canvas),
        ) {
            AmbientAuraBackground(mood = AuraMood.ROUTINE)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) {
                // Minimal Swiss-editorial top bar: Back left, title center, Read Aloud & Share tucked cleanly on right.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                        AppIcon(AppIcons.Back, "Back", size = 21.dp, tint = tokens.textPrimary)
                    }
                    Text(
                        text = "Intake History",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 0.2.sp,
                        ),
                        color = tokens.textPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onSpeak(DoseHistoryHelper.buildSpokenSummary(visibleGroups)) },
                            modifier = Modifier.size(42.dp),
                        ) {
                            AppIcon(AppIcons.Volume, "Read history aloud", size = 20.dp, tint = tokens.textPrimary)
                        }
                        Surface(
                            onClick = { shareLog() },
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.subtleFill,
                            border = BorderStroke(1.dp, tokens.hairlineStrong),
                            modifier = Modifier.heightIn(min = 36.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "Share",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.textPrimary,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Airy open editorial metrics row (no heavy card box — matches Profile Blood/Age typography).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        Text(
                            text = "${dayStreak}d",
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.accentSage,
                        )
                        Text(
                            text = "STREAK",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "$last7Count",
                                style = MaterialTheme.typography.headlineMedium,
                                color = tokens.textPrimary,
                            )
                            Text(
                                text = "7 DAYS",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${doseHistory.size}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = tokens.textPrimary,
                            )
                            Text(
                                text = "TOTAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Static 7-day calendar strip (100% fit across width, ZERO horizontal scrolling).
                // Tap any past day to filter; tap the selected day again to show all days.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    weekDays.forEach { day ->
                        val isSelected = selectedDateKey == day.dateKey
                        val enabled = !day.isFuture
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when {
                                        isSelected -> tokens.chipSelectedBg
                                        day.isToday && selectedDateKey == null -> tokens.subtleFill
                                        else -> Color.Transparent
                                    },
                                )
                                .then(
                                    if (enabled) {
                                        Modifier.clickable {
                                            if (isSelected) {
                                                selectedDateKey = null
                                                selectedDateLabel = null
                                            } else {
                                                selectedDateKey = day.dateKey
                                                selectedDateLabel = day.displayLabel
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = day.letter,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = when {
                                    isSelected -> tokens.chipSelectedFg.copy(alpha = 0.72f)
                                    day.isFuture -> tokens.textMuted.copy(alpha = 0.40f)
                                    else -> tokens.textMuted
                                },
                            )
                            Text(
                                text = "${day.dayNumber}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = if (isSelected || day.isToday) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                color = when {
                                    isSelected -> tokens.chipSelectedFg
                                    day.isFuture -> tokens.textMuted.copy(alpha = 0.40f)
                                    else -> tokens.textPrimary
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            day.count > 0 && isSelected -> if (tokens.isLight) Color(0xFF7AD968) else Color(0xFF2B6E3A)
                                            day.count > 0 -> tokens.accentSage
                                            else -> Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

                // Contextual filter caption (only appears when filtered to a single day)
                if (selectedDateKey != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SHOWING ${(selectedDateLabel ?: selectedDateKey!!).uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                        )
                        Text(
                            text = "Show all days",
                            style = MaterialTheme.typography.labelMedium.copy(
                                textDecoration = TextDecoration.Underline,
                            ),
                            color = tokens.accentSage,
                            modifier = Modifier
                                .clickable {
                                    selectedDateKey = null
                                    selectedDateLabel = null
                                }
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                        )
                    }
                }

                // Seamless vertical editorial timeline (no bulky nested cards)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    if (visibleGroups.isEmpty()) {
                        item {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 24.dp),
                            ) {
                                Text(
                                    text = if (selectedDateKey != null) {
                                        "No intakes on ${selectedDateLabel ?: selectedDateKey}"
                                    } else {
                                        "No intakes logged yet"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    text = "Verified pills and taken doses appear here automatically by date.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                )
                            }
                        }
                    } else {
                        items(visibleGroups, key = { it.dateKey }) { group ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = group.displayLabel.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                        color = tokens.accentSage,
                                    )
                                    Text(
                                        text = "${group.entries.size} taken",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textMuted,
                                    )
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                ) {
                                    group.entries.forEachIndexed { idx, entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(tokens.accentSage.copy(alpha = 0.16f)),
                                            ) {
                                                AppIcon(
                                                    icon = AppIcons.Check,
                                                    contentDescription = null,
                                                    size = 12.dp,
                                                    tint = tokens.accentSage,
                                                )
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = entry.medicineName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = tokens.textPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val sub = listOf(entry.dose, entry.slotLabel)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                                if (sub.isNotBlank()) {
                                                    Text(
                                                        text = sub,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                                        color = tokens.textSecondary,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = DoseHistoryHelper.formatTimeOnly(entry.timestampMs),
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Normal,
                                                ),
                                                color = tokens.textSecondary,
                                            )
                                        }
                                        if (idx < group.entries.lastIndex) {
                                            HorizontalDivider(
                                                color = tokens.hairline.copy(alpha = 0.6f),
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(start = 34.dp),
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactReminderRow(
    item: TodayReminderItem,
    onToggleTaken: () -> Unit,
    onOpenMedicine: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val med = item.medicine
    val alpha = if (item.isTaken) 0.55f else 1f

    Surface(
        onClick = onOpenMedicine,
        shape = RoundedCornerShape(14.dp),
        color = tokens.surfaceCard,
        border = BorderStroke(
            1.dp,
            if (item.isTaken) tokens.accentSage.copy(alpha = 0.32f) else tokens.hairline,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val thumb = med.pillPhotos.firstOrNull()
            if (thumb != null) {
                PillPhotoImage(
                    filePath = thumb.filePath,
                    contentDescription = "${med.name} pill photo",
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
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
                    size = 44.dp,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${item.slot.formattedTime()} · ${item.slot.label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isTaken) tokens.accentSage else tokens.textSecondary,
                )
                Text(
                    text = med.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary.copy(alpha = alpha),
                    textDecoration = if (item.isTaken) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    med.formattedQuantity(),
                    med.dose.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TakenCircleButton(
                taken = item.isTaken,
                medicineName = med.name,
                onClick = onToggleTaken,
                large = false,
            )
        }
    }
}

@Composable
private fun TakenCircleButton(
    taken: Boolean,
    medicineName: String,
    onClick: () -> Unit,
    large: Boolean,
) {
    val tokens = MedAssistThemeTokens.colors
    val hitSize = if (large) 56.dp else 48.dp
    val ringSize = if (large) 44.dp else 28.dp
    val iconSize = if (large) 20.dp else 15.dp

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(hitSize)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                toggleableState = ToggleableState(taken)
                contentDescription = if (taken) {
                    "Mark $medicineName as not taken"
                } else {
                    "Mark $medicineName as taken"
                }
            },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(ringSize)
                .clip(CircleShape)
                .background(if (taken) tokens.accentSage else tokens.chipBg)
                .border(
                    1.5.dp,
                    if (taken) tokens.accentSage else tokens.hairlineStrong,
                    CircleShape,
                ),
        ) {
            AppIcon(
                icon = AppIcons.Check,
                contentDescription = null,
                size = iconSize,
                tint = if (taken) tokens.pillWhiteFg else tokens.textSecondary,
            )
        }
    }
}

/**
 * PILLS ("Pill Cabinet") — Bottom-docked cabinet, no camera button here (camera is center dock).
 */
@Composable
fun PillsTabScreen(
    medicines: List<Medicine>,
    busyMessage: String?,
    infoBanner: String?,
    error: String?,
    onSelectMedicine: (Medicine) -> Unit,
    onSpeakMedicine: (Medicine) -> Unit,
    onDeleteMedicine: (Medicine) -> Unit,
    onOpenAddMenu: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    var filter by rememberSaveable { mutableStateOf("All") }
    var medicinePendingDelete by remember { mutableStateOf<Medicine?>(null) }

    medicinePendingDelete?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { medicinePendingDelete = null },
            containerColor = tokens.surfaceCard,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Delete ${target.name}?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "This removes ${target.name} and its ${target.pillPhotos.size} saved pill photo(s) from this phone.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        medicinePendingDelete = null
                        onDeleteMedicine(target)
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = tokens.accentCrimson,
                        contentColor = if (tokens.isLight) Color.White else Color.Black,
                    ),
                ) { Text("Delete") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { medicinePendingDelete = null }) {
                    Text(MedAssistStrings.current.cancel, color = tokens.textSecondary)
                }
            },
        )
    }

    val filtered = remember(medicines, filter) {
        when (filter) {
            "Ready" -> medicines.filter { it.pillPhotos.size >= RECOMMENDED_PILL_PHOTOS }
            "Needs Photos" -> medicines.filter { it.pillPhotos.size < RECOMMENDED_PILL_PHOTOS }
            else -> medicines
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 116.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = MedAssistStrings.current.myPills.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                )
                Text(
                    text = "${medicines.size} Medicine${if (medicines.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.displaySmall,
                    color = tokens.textPrimary,
                )
            }
            Surface(
                onClick = onOpenAddMenu,
                shape = RoundedCornerShape(50),
                color = tokens.subtleFill,
                border = BorderStroke(1.dp, tokens.hairlineStrong),
                modifier = Modifier.heightIn(min = 42.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    AppIcon(icon = AppIcons.Plus, contentDescription = null, size = 16.dp, tint = tokens.textPrimary)
                    Text(MedAssistStrings.current.addButton, style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
                }
            }
        }

        busyMessage?.let {
            Spacer(Modifier.height(10.dp))
            MinimalBusyStrip(it)
        }
        infoBanner?.let {
            Spacer(Modifier.height(10.dp))
            MinimalNoticeLine(message = it, accent = tokens.accentSage)
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            MinimalNoticeLine(message = it, accent = tokens.accentAmber)
        }

        Spacer(Modifier.height(14.dp))
        SpotlightTabRow(
            tabs = listOf("All", "Ready", "Needs Photos"),
            selectedTab = filter,
            onSelectTab = { filter = it },
        )
        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            ) {
                Text(
                    text = if (medicines.isEmpty()) {
                        "Your pill cabinet is empty. Add your medicines and capture 3–5 angles of a single loose pill."
                    } else {
                        "No pills in \"$filter\"."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textSecondary,
                )
                if (medicines.isEmpty()) {
                    PrimaryWhitePillButton(
                        text = "Add first medicine",
                        onClick = onOpenAddMenu,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                items(filtered, key = { it.id }) { medicine ->
                    PillCabinetCard(
                        medicine = medicine,
                        onClick = { onSelectMedicine(medicine) },
                        onSpeak = { onSpeakMedicine(medicine) },
                        onDelete = { medicinePendingDelete = medicine },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun PillCabinetCard(
    medicine: Medicine,
    onClick: () -> Unit,
    onSpeak: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = MedAssistThemeTokens.colors
    val photoCount = medicine.pillPhotos.size
    val ready = photoCount >= RECOMMENDED_PILL_PHOTOS

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceCard,
        border = BorderStroke(1.dp, if (ready) tokens.hairline else tokens.hairlineStrong),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val thumb = medicine.pillPhotos.firstOrNull()
            if (thumb != null) {
                PillPhotoImage(
                    filePath = thumb.filePath,
                    contentDescription = "Saved pill photo for ${medicine.name}",
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
                )
            } else {
                MiniPillModelBadge(
                    appearance = PillAppearance(
                        pillType = medicine.pillType,
                        pillShape = medicine.pillShape,
                        pillColor = medicine.pillColor,
                        pillSecondaryColor = medicine.pillSecondaryColor,
                        pillSize = medicine.pillSize,
                        pillScored = medicine.pillScored,
                    ),
                    size = 56.dp,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = if (medicine.brandName.isNotBlank()) {
                        "${medicine.name} (${medicine.brandName})"
                    } else {
                        medicine.name
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val doseLine = listOfNotNull(
                    medicine.formattedQuantity(),
                    medicine.dose.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                val timesLine = medicine.effectiveReminderTimes()
                    .take(2)
                    .joinToString(", ") { it.formattedTime() }
                Text(
                    text = listOf(doseLine, timesLine).filter { it.isNotBlank() }.joinToString("  •  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val statusColor = when {
                    ready -> tokens.accentSage
                    photoCount > 0 -> tokens.accentAmber
                    else -> tokens.textMuted
                }
                val barcodeTag = if (medicine.barcode.isNotBlank()) " · BARCODE" else ""
                val statusText = when {
                    ready -> "READY · $photoCount/$MAX_PILL_PHOTOS PHOTOS$barcodeTag"
                    photoCount > 0 -> "ADD ${RECOMMENDED_PILL_PHOTOS - photoCount} MORE PHOTO${if (RECOMMENDED_PILL_PHOTOS - photoCount == 1) "" else "S"}$barcodeTag"
                    medicine.barcode.isNotBlank() -> "BARCODE SAVED · TAP TO ADD PILL PHOTOS"
                    else -> "TAP TO ADD PILL PHOTOS"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSpeak, modifier = Modifier.size(44.dp)) {
                    AppIcon(
                        icon = AppIcons.Volume,
                        contentDescription = "Read ${medicine.name} aloud",
                        size = 20.dp,
                        tint = tokens.textSecondary,
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                    AppIcon(
                        icon = AppIcons.Trash,
                        contentDescription = "Delete ${medicine.name}",
                        size = 19.dp,
                        tint = tokens.accentCrimson.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

/**
 * ROUTINE — Clean, unified Daily Timeline:
 * Active time-of-day slots appear directly as clear reminder cards with an On/Off switch,
 * single-tap time edit, their assigned medicines, and inline pill picker — eliminating
 * duplicate slot/reminder lists. Unused slots sit neatly below as "+ Add time" chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutineTabScreen(
    medicines: List<Medicine>,
    routineSlots: List<RoutineSlot>,
    remindersEnabled: Boolean,
    onUpdateSlot: (RoutineSlot) -> Unit,
    onToggleMedicineSlot: (Medicine, String) -> Unit,
    onUpdateMedicineTime: (Medicine, String, Int, Int) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var expandedEmptySlotIds by remember { mutableStateOf(setOf<String>()) }
    var editingPillsSlotId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingSlotTime by remember { mutableStateOf<RoutineSlot?>(null) }
    var editingMedTime by remember { mutableStateOf<TodayReminderItem?>(null) }

    val isPreview = LocalInspectionMode.current
    var hasNotifPerm by remember {
        mutableStateOf(isPreview || ReminderScheduler.hasNotificationPermission(context))
    }
    var exactAllowed by remember {
        mutableStateOf(isPreview || ReminderScheduler.canUseExactAlarms(context))
    }
    var fullScreenAllowed by remember {
        mutableStateOf(isPreview || ReminderScheduler.canUseFullScreenIntent(context))
    }
    var batteryUnrestricted by remember {
        mutableStateOf(isPreview || ReminderScheduler.isBatteryUnrestricted(context))
    }

    DisposableEffect(lifecycleOwner, isPreview) {
        if (isPreview) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPerm = ReminderScheduler.hasNotificationPermission(context)
                exactAllowed = ReminderScheduler.canUseExactAlarms(context)
                fullScreenAllowed = ReminderScheduler.canUseFullScreenIntent(context)
                batteryUnrestricted = ReminderScheduler.isBatteryUnrestricted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allReminders = remember(medicines, routineSlots) {
        DefaultRoutines.buildTodayReminders(medicines, routineSlots, emptySet(), includeDisabled = true)
    }
    val remindersBySlotId = remember(allReminders, routineSlots) {
        routineSlots.associate { slot ->
            slot.id to allReminders.filter { it.slot.label.equals(slot.label, ignoreCase = true) }
        }
    }
    val activeSlots = remember(routineSlots, remindersBySlotId, expandedEmptySlotIds) {
        routineSlots.filter { slot ->
            !remindersBySlotId[slot.id].isNullOrEmpty() || slot.id in expandedEmptySlotIds
        }
    }
    val unusedSlots = remember(routineSlots, activeSlots) {
        val activeIds = activeSlots.map { it.id }.toSet()
        routineSlots.filter { it.id !in activeIds }
    }

    editingSlotTime?.let { slot ->
        ObsidianTimePickerDialog(
            initialHour = slot.hour,
            initialMinute = slot.minute,
            title = "${slot.label} reminder time",
            onDismiss = { editingSlotTime = null },
            onConfirm = { h, m ->
                onUpdateSlot(slot.copy(hour = h, minute = m, enabled = true))
                editingSlotTime = null
            },
        )
    }

    editingMedTime?.let { item ->
        ObsidianTimePickerDialog(
            initialHour = item.slot.hour,
            initialMinute = item.slot.minute,
            title = "${item.medicine.name} reminder",
            onDismiss = { editingMedTime = null },
            onConfirm = { h, m ->
                onUpdateMedicineTime(item.medicine, item.slot.id, h, m)
                editingMedTime = null
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "MEDICATION ROUTINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                )
                Text(
                    text = if (remindersEnabled) "Daily Reminders" else "Reminders Paused",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                    color = tokens.textPrimary,
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(48.dp)) {
                AppIcon(
                    icon = AppIcons.Settings,
                    contentDescription = "Reminder settings",
                    size = 22.dp,
                    tint = tokens.textPrimary,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Auto-hiding lock-screen / background alarm permission checklist so alarms ring even when phone is locked.
            val missingPermissions = remindersEnabled &&
                (!hasNotifPerm || !exactAllowed || !fullScreenAllowed || !batteryUnrestricted)
            if (missingPermissions) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.accentAmber.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, tokens.accentAmber.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = "ENABLE LOCK-SCREEN ALARMS",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accentAmber,
                        )
                        Text(
                            text = "Android blocks alarms when the phone is locked unless these system permissions are enabled:",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = tokens.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!hasNotifPerm) {
                                AlarmPermFixChip("Allow notifications") {
                                    val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    try {
                                        context.startActivity(i)
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                            if (!exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                AlarmPermFixChip("Allow exact alarms") {
                                    val i = Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                    try {
                                        context.startActivity(i)
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                            if (!fullScreenAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                AlarmPermFixChip("Allow lock-screen wake") {
                                    val i = Intent(
                                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                    try {
                                        context.startActivity(i)
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                            if (!batteryUnrestricted) {
                                AlarmPermFixChip("Unrestricted battery") {
                                    val i = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    try {
                                        context.startActivity(i)
                                    } catch (_: Throwable) {
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeSlots.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.surfaceCard,
                    border = BorderStroke(1.dp, tokens.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(18.dp),
                    ) {
                        Text(
                            text = "No daily reminders set yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                        )
                        Text(
                            text = if (medicines.isEmpty()) {
                                "Add your first medicine in Pills, or pick a time below to set up a reminder."
                            } else {
                                "Tap any time of day below to schedule your medicines."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                        )
                    }
                }
            } else {
                Text(
                    text = "SCHEDULED TIMES (${activeSlots.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                )

                activeSlots.forEach { slot ->
                    val slotItems = remindersBySlotId[slot.id].orEmpty()
                    val assignedMedNames = slotItems.map { it.medicine.name }.distinct()
                    val isEditingPills = editingPillsSlotId == slot.id

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(
                            1.dp,
                            if (slot.enabled) tokens.accentSage.copy(alpha = 0.34f) else tokens.hairline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            // Top row: Time-of-day label + tappable time + clear On/Off switch.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(role = Role.Button) { editingSlotTime = slot }
                                        .semantics {
                                            contentDescription = "${slot.label} at ${slot.formattedTime()}. Tap to change time"
                                        }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "${slot.label.uppercase()} · ${if (slot.enabled) "ON" else "PAUSED"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (slot.enabled) tokens.accentSage else tokens.textMuted,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = slot.formattedTime(),
                                            style = MaterialTheme.typography.displaySmall.copy(
                                                fontSize = 30.sp,
                                                lineHeight = 34.sp,
                                                fontWeight = FontWeight.Light,
                                            ),
                                            color = if (slot.enabled) tokens.textPrimary else tokens.textMuted,
                                        )
                                        AppIcon(
                                            icon = AppIcons.Edit,
                                            contentDescription = null,
                                            size = 14.dp,
                                            tint = tokens.textMuted,
                                        )
                                    }
                                }

                                Switch(
                                    checked = slot.enabled,
                                    onCheckedChange = { onUpdateSlot(slot.copy(enabled = it)) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = tokens.pillWhiteFg,
                                        checkedTrackColor = tokens.pillWhiteBg,
                                        uncheckedThumbColor = tokens.textSecondary,
                                        uncheckedTrackColor = tokens.subtleFill,
                                    ),
                                    modifier = Modifier.semantics {
                                        contentDescription = "Toggle ${slot.label} reminders"
                                    },
                                )
                            }

                            HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

                            // Assigned medicines inside this slot (tap a pill's time chip to customize its exact time).
                            if (slotItems.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    slotItems.forEach { item ->
                                        val med = item.medicine
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable(role = Role.Button) { editingMedTime = item }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            val thumb = med.pillPhotos.firstOrNull()
                                            if (thumb != null) {
                                                PillPhotoImage(
                                                    filePath = thumb.filePath,
                                                    contentDescription = "${med.name} photo",
                                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
                                                )
                                            } else {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(tokens.subtleFill),
                                                ) {
                                                    AppIcon(AppIcons.Pill, null, size = 18.dp, tint = tokens.textSecondary)
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = med.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = tokens.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                val detail = listOfNotNull(
                                                    med.formattedQuantity(),
                                                    med.dose.takeIf { it.isNotBlank() },
                                                ).joinToString(" · ")
                                                if (detail.isNotBlank()) {
                                                    Text(
                                                        text = detail,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                                        color = tokens.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = tokens.subtleFill,
                                                border = BorderStroke(1.dp, tokens.hairlineStrong),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                ) {
                                                    Text(
                                                        text = item.slot.formattedTime(),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                        color = tokens.textPrimary,
                                                    )
                                                    AppIcon(
                                                        icon = AppIcons.Edit,
                                                        contentDescription = "Edit ${med.name} time",
                                                        size = 11.dp,
                                                        tint = tokens.textSecondary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = if (medicines.isEmpty()) {
                                        "Add a medicine in Pills first to assign it here."
                                    } else {
                                        "Pick which medicines to take in the ${slot.label.lowercase()}:"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textMuted,
                                )
                            }

                            // Inline pill picker toggle (zero modal hopping).
                            if (medicines.isNotEmpty()) {
                                if (isEditingPills || slotItems.isEmpty()) {
                                    MultiSelectChipRow(
                                        options = medicines.map { it.name },
                                        selected = assignedMedNames,
                                        onToggle = { medName ->
                                            val med = medicines.firstOrNull { it.name == medName }
                                            if (med != null) onToggleMedicineSlot(med, slot.id)
                                        },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    Surface(
                                        onClick = {
                                            editingPillsSlotId = if (isEditingPills) null else slot.id
                                        },
                                        shape = CircleShape,
                                        color = if (isEditingPills) tokens.chipSelectedBg else tokens.subtleFill,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isEditingPills) tokens.chipSelectedBg else tokens.hairlineStrong,
                                        ),
                                        modifier = Modifier.heightIn(min = 36.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        ) {
                                            Text(
                                                text = if (isEditingPills) "Done" else "Edit pills",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                color = if (isEditingPills) tokens.chipSelectedFg else tokens.textPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact "+ Add another time" section for unused time-of-day slots.
            if (unusedSlots.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        text = "ADD ANOTHER TIME",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        unusedSlots.forEach { slot ->
                            Surface(
                                onClick = {
                                    expandedEmptySlotIds = expandedEmptySlotIds + slot.id
                                    editingPillsSlotId = slot.id
                                    if (!slot.enabled) {
                                        onUpdateSlot(slot.copy(enabled = true))
                                    }
                                },
                                shape = CircleShape,
                                color = tokens.chipBg,
                                border = BorderStroke(1.dp, tokens.hairlineStrong),
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                ) {
                                    AppIcon(AppIcons.Plus, null, size = 14.dp, tint = tokens.textSecondary)
                                    Text(
                                        text = "${slot.label} · ${slot.formattedTime()}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                        color = tokens.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmPermFixChip(
    label: String,
    onClick: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = tokens.pillWhiteBg,
        modifier = Modifier.heightIn(min = 38.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = tokens.pillWhiteFg,
            )
            AppIcon(AppIcons.ChevronRight, null, size = 12.dp, tint = tokens.pillWhiteFg)
        }
    }
}

/**
 * PROFILE — Clean Swiss editorial Medical ID:
 * Compact "Edit info" and "Med ID" pills sit neatly under the user's name (no bulky bottom buttons),
 * and health details use inverted label/value weights + clean wrap-friendly sizing so long texts never overflow.
 */
@Composable
fun ProfileTabScreen(
    profile: UserProfile,
    medicines: List<Medicine> = emptyList(),
    onEditProfileClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onReadMedicalId: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    val context = LocalContext.current
    var copiedNotice by remember { mutableStateOf(false) }
    var showMedIdCard by rememberSaveable { mutableStateOf(false) }
    val initial = profile.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    fun copyAndOpenAndroidEmergencyInfo() {
        val summary = MedicalIdFormatter.buildEmergencySummary(profile, medicines)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Kura Medical ID", summary))
        copiedNotice = true

        // Launch Android's native Safety & emergency / Medical info screen with OEM-safe fallbacks.
        val candidates = listOf(
            Intent("android.settings.SAFETY_CENTER"),
            Intent(Intent.ACTION_MAIN).setClassName(
                "com.google.android.apps.safety",
                "com.google.android.apps.safety.settings.EmergencyInfoActivity",
            ),
            Intent("com.android.emergency.action.EDIT_EMERGENCY_INFO"),
            Intent(Settings.ACTION_SECURITY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Throwable) {
            }
        }
    }

    fun shareMedicalIdSummary() {
        val summary = MedicalIdFormatter.buildEmergencySummary(profile, medicines)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Medical ID & Medication List")
            putExtra(Intent.EXTRA_TEXT, summary)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, "Share Medical ID"))
        } catch (_: Throwable) {
        }
    }

    if (showMedIdCard) {
        EmergencyMedicalIdCardDialog(
            profile = profile,
            medicines = medicines,
            copiedNotice = copiedNotice,
            onReadAloud = onReadMedicalId,
            onCopyToAndroid = { copyAndOpenAndroidEmergencyInfo() },
            onShare = { shareMedicalIdSummary() },
            onEditInfo = {
                showMedIdCard = false
                onEditProfileClick()
            },
            onDismiss = { showMedIdCard = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
            .padding(top = 12.dp),
    ) {
        // Minimal top row: Medical ID left, Settings gear right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = strings.medicalId,
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textPrimary,
                )
                Text(
                    text = strings.storedPrivately,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                )
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(44.dp)) {
                AppIcon(
                    icon = AppIcons.Settings,
                    contentDescription = "Open settings",
                    size = 22.dp,
                    tint = tokens.textPrimary,
                )
            }
        }

        // Full-page scrollable Medical ID that docks cleanly at bottom on tall screens
        // and scrolls effortlessly past Allergies & Conditions without clipping behind the dock.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val minContentHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = minContentHeight)
                    .padding(top = 20.dp, bottom = 124.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.Bottom),
            ) {
                // Monogram emblem left + Blood Type & Age right.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.subtleFill)
                            .border(1.dp, tokens.hairlineStrong, RoundedCornerShape(14.dp))
                            .clickable { onEditProfileClick() },
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.headlineMedium,
                            color = tokens.textPrimary,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        if (profile.age.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = profile.age,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = tokens.textPrimary,
                                )
                                Text(
                                    text = "AGE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted,
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = profile.bloodType.ifBlank { "—" },
                                style = MaterialTheme.typography.headlineMedium,
                                color = tokens.accentCrimson,
                            )
                            Text(
                                text = "BLOOD",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted,
                            )
                        }
                    }
                }

                // Full Name + compact inline actions ("Edit info" & "Med ID") tucked right underneath.
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = profile.name.ifBlank { "Your Profile" },
                        style = MaterialTheme.typography.displaySmall,
                        color = tokens.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactProfilePill(
                            text = strings.editInfo,
                            icon = AppIcons.Edit,
                            filled = false,
                            onClick = onEditProfileClick,
                        )
                        CompactProfilePill(
                            text = strings.medIdShort,
                            icon = AppIcons.User,
                            filled = true,
                            onClick = { showMedIdCard = true },
                        )
                    }
                }

                HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

                // Medical ID details: Emergency Contact (Name / Number), Primary Clinic, Allergies, Conditions.
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    EmergencyContactSection(
                        name = profile.caregiverName,
                        phone = profile.caregiverPhone,
                    )
                    if (profile.clinicOrDoctor.isNotBlank()) {
                        HealthInfoRow(
                            label = "PRIMARY CLINIC",
                            value = profile.clinicOrDoctor,
                        )
                    }

                    // Multiple Allergies in uniform Open monochrome pill borders
                    HealthTagSection(
                        label = strings.allergies,
                        tags = profile.allergies,
                        emptyText = "None listed",
                    )

                    // Multiple Conditions in the exact same uniform pill style
                    HealthTagSection(
                        label = strings.conditions,
                        tags = profile.conditions,
                        emptyText = "None listed",
                    )
                }
            }
        }
    }
}

/**
 * Full-screen paramedic-ready Emergency Medical ID Card shown when the user taps "Med ID" on Profile.
 * Displays Blood Type, Age, Critical Allergies, Conditions, Current Medications, Emergency Contact
 * (with 1-tap dial), and offline Read Aloud / Copy to Android / Share actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmergencyMedicalIdCardDialog(
    profile: UserProfile,
    medicines: List<Medicine>,
    copiedNotice: Boolean,
    onReadAloud: () -> Unit,
    onCopyToAndroid: () -> Unit,
    onShare: () -> Unit,
    onEditInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.canvas),
        ) {
            AmbientAuraBackground(mood = AuraMood.PROFILE)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                // Top bar: Emergency badge + Close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = tokens.accentCrimson.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, tokens.accentCrimson.copy(alpha = 0.55f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accentCrimson),
                            )
                            Text(
                                text = "EMERGENCY MEDICAL ID",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.1.sp,
                                ),
                                color = tokens.accentCrimson,
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                        AppIcon(AppIcons.Close, "Close Medical ID card", size = 22.dp, tint = tokens.textPrimary)
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Main scrollable Medical ID Card
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Identity & Blood Type Hero Card
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(1.dp, tokens.accentCrimson.copy(alpha = 0.40f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(18.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "PATIENT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textMuted,
                                    )
                                    Text(
                                        text = profile.name.ifBlank { "Name not set" },
                                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp),
                                        color = tokens.textPrimary,
                                    )
                                    if (profile.age.isNotBlank()) {
                                        Text(
                                            text = "Age ${profile.age}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = tokens.textSecondary,
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = tokens.accentCrimson.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, tokens.accentCrimson.copy(alpha = 0.55f)),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = profile.bloodType.ifBlank { "—" },
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = tokens.accentCrimson,
                                        )
                                        Text(
                                            text = "BLOOD",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = tokens.accentCrimson.copy(alpha = 0.85f),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

                            // Critical Allergies
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "ALLERGIES & SENSITIVITIES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentCrimson,
                                )
                                if (profile.allergies.isEmpty()) {
                                    Text(
                                        text = "None listed",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textMuted,
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        profile.allergies.forEach { allergy ->
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = tokens.accentCrimson.copy(alpha = 0.14f),
                                                border = BorderStroke(1.dp, tokens.accentCrimson.copy(alpha = 0.45f)),
                                            ) {
                                                Text(
                                                    text = allergy,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                                    color = tokens.textPrimary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

                            // Medical Conditions
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "MEDICAL CONDITIONS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                )
                                if (profile.conditions.isEmpty()) {
                                    Text(
                                        text = "None listed",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textMuted,
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        profile.conditions.forEach { cond ->
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = tokens.subtleFill,
                                                border = BorderStroke(1.dp, tokens.hairlineStrong),
                                            ) {
                                                Text(
                                                    text = cond,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                                    color = tokens.textPrimary,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Emergency Contact + 1-Tap Dial
                            if (profile.caregiverName.isNotBlank() || profile.caregiverPhone.isNotBlank()) {
                                HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = "EMERGENCY CONTACT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted,
                                        )
                                        if (profile.caregiverName.isNotBlank()) {
                                            Text(
                                                text = profile.caregiverName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = tokens.textPrimary,
                                            )
                                        }
                                        if (profile.caregiverPhone.isNotBlank()) {
                                            Text(
                                                text = profile.caregiverPhone,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = tokens.textSecondary,
                                            )
                                        }
                                    }
                                    if (profile.caregiverPhone.isNotBlank()) {
                                        Surface(
                                            onClick = {
                                                val dial = Intent(
                                                    Intent.ACTION_DIAL,
                                                    Uri.parse("tel:${profile.caregiverPhone.trim()}"),
                                                )
                                                try {
                                                    context.startActivity(dial)
                                                } catch (_: Throwable) {
                                                }
                                            },
                                            shape = CircleShape,
                                            color = tokens.accentSage,
                                            modifier = Modifier.heightIn(min = 42.dp),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                            ) {
                                                Text(
                                                    text = "Call",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (tokens.isLight) Color.White else Color.Black,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (profile.clinicOrDoctor.isNotBlank()) {
                                HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "PRIMARY CLINIC / DOCTOR",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textMuted,
                                    )
                                    Text(
                                        text = profile.clinicOrDoctor,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = tokens.textPrimary,
                                    )
                                }
                            }
                        }
                    }

                    // Active Medications Card (critical for paramedics & ER doctors!)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(1.dp, tokens.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(18.dp),
                        ) {
                            Text(
                                text = "CURRENT MEDICATIONS (${medicines.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentSage,
                            )
                            if (medicines.isEmpty()) {
                                Text(
                                    text = "No medicines saved yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textMuted,
                                )
                            } else {
                                medicines.forEach { med ->
                                    val brandPart = if (med.brandName.isNotBlank()) " (${med.brandName})" else ""
                                    val detail = listOf(med.formattedQuantity(), med.dose, med.schedule)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "${med.name}$brandPart",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = tokens.textPrimary,
                                        )
                                        if (detail.isNotBlank()) {
                                            Text(
                                                text = detail,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                                color = tokens.textSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (copiedNotice) {
                        MinimalNoticeLine(
                            message = "Medical ID copied — paste into Android Medical information.",
                            accent = tokens.accentSage,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Bottom actions: Read Aloud, Copy to Android, Share, Edit
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PrimaryWhitePillButton(
                            text = "Read aloud",
                            onClick = onReadAloud,
                            modifier = Modifier.weight(1f),
                        )
                        HairlinePillButton(
                            text = "Share",
                            onClick = onShare,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HairlinePillButton(
                            text = "Copy to Android",
                            onClick = onCopyToAndroid,
                            modifier = Modifier.weight(1f),
                        )
                        HairlinePillButton(
                            text = "Edit info",
                            onClick = onEditInfo,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HealthTagSection(
    label: String,
    tags: List<String>,
    emptyText: String,
) {
    val tokens = MedAssistThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            ),
            color = tokens.textSecondary,
        )
        if (tags.isEmpty()) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = tokens.textMuted,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                tags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.chipBg,
                        border = BorderStroke(1.dp, tokens.hairlineStrong),
                        modifier = Modifier.heightIn(min = 42.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = tokens.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactProfilePill(
    text: String,
    icon: ImageVector,
    filled: Boolean,
    onClick: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (filled) tokens.pillWhiteBg else tokens.subtleFill,
        border = BorderStroke(1.dp, if (filled) tokens.pillWhiteBg else tokens.hairlineStrong),
        modifier = Modifier.heightIn(min = 44.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            AppIcon(
                icon = icon,
                contentDescription = null,
                size = 16.dp,
                tint = if (filled) tokens.pillWhiteFg else tokens.textSecondary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = if (filled) tokens.pillWhiteFg else tokens.textPrimary,
            )
        }
    }
}

@Composable
private fun EmergencyContactSection(
    name: String,
    phone: String,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    val cleanPhone = phone.trim()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = MedAssistStrings.current.emergencyContact,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Name",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = tokens.textMuted,
                modifier = Modifier.widthIn(min = 68.dp),
            )
            Text(
                text = name.ifBlank { "Not set" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (name.isNotBlank()) tokens.textPrimary else tokens.textMuted,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Number",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = tokens.textMuted,
                modifier = Modifier.widthIn(min = 68.dp),
            )
            Text(
                text = cleanPhone.ifBlank { "Not set" },
                style = MaterialTheme.typography.bodyLarge,
                color = if (cleanPhone.isNotBlank()) tokens.textPrimary else tokens.textMuted,
                modifier = Modifier.weight(1f),
            )
            if (cleanPhone.isNotBlank()) {
                Surface(
                    onClick = {
                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone"))
                        try {
                            context.startActivity(dialIntent)
                        } catch (_: Throwable) {
                        }
                    },
                    shape = CircleShape,
                    color = tokens.accentSage.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, tokens.accentSage.copy(alpha = 0.55f)),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = MedAssistStrings.current.callButton,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accentSage,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthInfoRow(
    label: String,
    value: String,
    highlight: Boolean = false,
) {
    val tokens = MedAssistThemeTokens.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            ),
            color = tokens.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = if (highlight) tokens.accentAmber else tokens.textPrimary.copy(alpha = 0.90f),
        )
    }
}

@Preview(name = "Today — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun TodayTabDarkPreview() {
    val history = remember { PreviewSampleData.doseHistory() }
    val stats = remember(history) {
        DoseHistoryHelper.buildStats(
            medicines = PreviewSampleData.medicines,
            routineSlots = PreviewSampleData.routineSlots,
            takenToday = PreviewSampleData.takenToday,
            doseHistory = history,
        )
    }
    PreviewMainTabShell(
        displayMode = AppDisplayMode.OBSIDIAN_DARK,
        mood = AuraMood.MORNING,
        selectedTab = MainTab.TODAY,
    ) {
        TodayTabScreen(
            profile = PreviewSampleData.profile,
            medicines = PreviewSampleData.medicines,
            routineSlots = PreviewSampleData.routineSlots,
            takenToday = PreviewSampleData.takenToday,
            doseHistory = history,
            stats = stats,
            selectedSlotFilter = "Up Next",
            busyMessage = null,
            error = null,
            onSelectSlotFilter = {},
            onToggleTaken = {},
            onVerifySlot = {},
            onSelectMedicine = {},
            onScanLabel = {},
            onOpenAddMenu = {},
            onOpenNotifications = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Today — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun TodayTabLightPreview() {
    val history = remember { PreviewSampleData.doseHistory() }
    val stats = remember(history) {
        DoseHistoryHelper.buildStats(
            medicines = PreviewSampleData.medicines,
            routineSlots = PreviewSampleData.routineSlots,
            takenToday = PreviewSampleData.takenToday,
            doseHistory = history,
        )
    }
    PreviewMainTabShell(
        displayMode = AppDisplayMode.DAYLIGHT_LIGHT,
        mood = AuraMood.MORNING,
        selectedTab = MainTab.TODAY,
    ) {
        TodayTabScreen(
            profile = PreviewSampleData.profile,
            medicines = PreviewSampleData.medicines,
            routineSlots = PreviewSampleData.routineSlots,
            takenToday = PreviewSampleData.takenToday,
            doseHistory = history,
            stats = stats,
            selectedSlotFilter = "Up Next",
            busyMessage = null,
            error = null,
            onSelectSlotFilter = {},
            onToggleTaken = {},
            onVerifySlot = {},
            onSelectMedicine = {},
            onScanLabel = {},
            onOpenAddMenu = {},
            onOpenNotifications = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Pills — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun PillsTabDarkPreview() {
    PreviewMainTabShell(
        displayMode = AppDisplayMode.OBSIDIAN_DARK,
        mood = AuraMood.PILLS,
        selectedTab = MainTab.PILLS,
    ) {
        PillsTabScreen(
            medicines = PreviewSampleData.medicines,
            busyMessage = null,
            infoBanner = null,
            error = null,
            onSelectMedicine = {},
            onSpeakMedicine = {},
            onDeleteMedicine = {},
            onOpenAddMenu = {},
        )
    }
}

@Preview(name = "Pills — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun PillsTabLightPreview() {
    PreviewMainTabShell(
        displayMode = AppDisplayMode.DAYLIGHT_LIGHT,
        mood = AuraMood.PILLS,
        selectedTab = MainTab.PILLS,
    ) {
        PillsTabScreen(
            medicines = PreviewSampleData.medicines,
            busyMessage = null,
            infoBanner = null,
            error = null,
            onSelectMedicine = {},
            onSpeakMedicine = {},
            onDeleteMedicine = {},
            onOpenAddMenu = {},
        )
    }
}

@Preview(name = "Routine — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun RoutineTabDarkPreview() {
    PreviewMainTabShell(
        displayMode = AppDisplayMode.OBSIDIAN_DARK,
        mood = AuraMood.ROUTINE,
        selectedTab = MainTab.ROUTINE,
    ) {
        RoutineTabScreen(
            medicines = PreviewSampleData.medicines,
            routineSlots = PreviewSampleData.routineSlots,
            remindersEnabled = true,
            onUpdateSlot = {},
            onToggleMedicineSlot = { _, _ -> },
            onUpdateMedicineTime = { _, _, _, _ -> },
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Routine — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun RoutineTabLightPreview() {
    PreviewMainTabShell(
        displayMode = AppDisplayMode.DAYLIGHT_LIGHT,
        mood = AuraMood.ROUTINE,
        selectedTab = MainTab.ROUTINE,
    ) {
        RoutineTabScreen(
            medicines = PreviewSampleData.medicines,
            routineSlots = PreviewSampleData.routineSlots,
            remindersEnabled = true,
            onUpdateSlot = {},
            onToggleMedicineSlot = { _, _ -> },
            onUpdateMedicineTime = { _, _, _, _ -> },
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Profile — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun ProfileTabDarkPreview() {
    PreviewMainTabShell(
        displayMode = AppDisplayMode.OBSIDIAN_DARK,
        mood = AuraMood.PROFILE,
        selectedTab = MainTab.PROFILE,
    ) {
        ProfileTabScreen(
            profile = PreviewSampleData.profile,
            medicines = PreviewSampleData.medicines,
            onEditProfileClick = {},
            onOpenSettings = {},
            onReadMedicalId = {},
        )
    }
}

@Preview(name = "Profile — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun ProfileTabLightPreview() {
    PreviewMainTabShell(
        displayMode = AppDisplayMode.DAYLIGHT_LIGHT,
        mood = AuraMood.PROFILE,
        selectedTab = MainTab.PROFILE,
    ) {
        ProfileTabScreen(
            profile = PreviewSampleData.profile,
            medicines = PreviewSampleData.medicines,
            onEditProfileClick = {},
            onOpenSettings = {},
            onReadMedicalId = {},
        )
    }
}
