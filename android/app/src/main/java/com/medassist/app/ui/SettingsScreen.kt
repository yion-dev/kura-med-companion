package com.medassist.app.ui

import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medassist.app.AppDisplayMode
import com.medassist.app.AppLanguage
import com.medassist.app.AppStore
import com.medassist.app.DefaultRoutines
import com.medassist.app.MedicalCatalog
import com.medassist.app.MedicalIdFormatter
import com.medassist.app.OnnxImprintRecognizer
import com.medassist.app.OnnxPillEmbedder
import com.medassist.app.OnnxPillSegmenter
import com.medassist.app.R
import com.medassist.app.ReminderScheduler
import com.medassist.app.TextSizeScale
import com.medassist.app.TodayReminderItem
import com.medassist.app.UserProfile
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.medassist.app.ui.theme.MedAssistTheme
import com.medassist.app.ui.theme.MedAssistThemeTokens
import kotlin.math.roundToInt

private val BLOOD_TYPE_OPTIONS = listOf("O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-", "Unknown")

/**
 * Dedicated Settings flow (no Health Info here — Health Info lives on Profile):
 * Notifications, Voice & Volume, On-device AI & Privacy, Terms & Conditions, Privacy Policy, and Log out.
 */
@Composable
fun SettingsScreen(
    profile: UserProfile,
    remindersEnabled: Boolean,
    alarmStyleEnabled: Boolean,
    medicineCount: Int,
    enrolledPhotoCount: Int,
    onUpdateProfile: (UserProfile) -> Unit,
    onToggleRemindersEnabled: (Boolean) -> Unit,
    onToggleAlarmStyle: (Boolean) -> Unit,
    onTestVoice: (UserProfile) -> Unit,
    onTestReminderNow: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onLogoutReset: () -> Unit,
    onBack: () -> Unit,
) {
    var subRoute by rememberSaveable { mutableStateOf("menu") }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    if (!LocalInspectionMode.current) {
        BackHandler {
            when {
                showLogoutConfirm -> showLogoutConfirm = false
                subRoute != "menu" -> subRoute = "menu"
                else -> onBack()
            }
        }
    }

    val tokens = MedAssistThemeTokens.colors
    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        if (tokens.isLight) {
            AmbientAuraBackground(mood = AuraMood.PROFILE)
        }
        AnimatedContent(
            targetState = subRoute,
            transitionSpec = {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
            },
            label = "settings-subroute",
        ) { route ->
            when (route) {
                "notifications" -> NotificationsSettingsSubScreen(
                    remindersEnabled = remindersEnabled,
                    alarmStyleEnabled = alarmStyleEnabled,
                    onToggleRemindersEnabled = onToggleRemindersEnabled,
                    onToggleAlarmStyle = onToggleAlarmStyle,
                    onTestReminderNow = onTestReminderNow,
                    onBack = { subRoute = "menu" },
                )
                "voice" -> VoiceVolumeSettingsSubScreen(
                    profile = profile,
                    onUpdateProfile = onUpdateProfile,
                    onTestVoice = onTestVoice,
                    onBack = { subRoute = "menu" },
                )
                "display_accessibility" -> DisplayAccessibilitySettingsSubScreen(
                    profile = profile,
                    onUpdateProfile = onUpdateProfile,
                    onBack = { subRoute = "menu" },
                )
                "emergency_share" -> EmergencyShareSettingsSubScreen(
                    profile = profile,
                    onBack = { subRoute = "menu" },
                )
                "privacy_ai" -> PrivacyAiSettingsSubScreen(
                    profile = profile,
                    medicineCount = medicineCount,
                    enrolledPhotoCount = enrolledPhotoCount,
                    onBack = { subRoute = "menu" },
                )
                "terms" -> LegalDocumentScreen(
                    title = "Terms & Conditions",
                    sections = listOf(
                        "Experimental Visual Aid" to "Kura is an experimental voice-first assistant built to help seniors organize and double-check their own enrolled medications. It is not a certified medical device.",
                        "Always Verify Packaging" to "Camera OCR and visual pill matching can make mistakes due to lighting, glare, or visually similar tablets. Always verify medication names, dosages, and schedules against original pharmacy packaging or pharmacist instructions.",
                        "No Clinical Advice" to "Kura never diagnoses conditions, prescribes medications, or guarantees that a pill is safe to take. When confidence is low, the app defaults to 'Not Sure'.",
                    ),
                    onBack = { subRoute = "menu" },
                )
                "privacy_policy" -> LegalDocumentScreen(
                    title = "Privacy Policy",
                    sections = listOf(
                        "100% On-Device Storage" to "All saved medicines, captured bottle label photos, pill photos, embeddings, and Medical ID details are stored strictly inside private app storage on this phone (never uploaded or backed up to cloud).",
                        "Bottle Label Photos" to "Captured bottle label photos are kept locally so you can visually reference your bottle on the Review and Edit screens. Deleting a medicine or logging out permanently removes its label and pill photos from your phone.",
                        "Offline AI Processing" to "Both ML Kit text recognition and MobileNetV3-Large pill matching run completely on-device. No photos, names, or health data leave this device.",
                        "Full Control" to "You can delete any medicine, remove individual photos, or reset all local data anytime using Log out in Settings.",
                    ),
                    onBack = { subRoute = "menu" },
                )
                else -> SettingsRootMenuScreen(
                    profile = profile,
                    remindersEnabled = remindersEnabled,
                    alarmStyleEnabled = alarmStyleEnabled,
                    onOpenNotifications = { subRoute = "notifications" },
                    onOpenVoice = { subRoute = "voice" },
                    onOpenDisplayAccessibility = { subRoute = "display_accessibility" },
                    onOpenEmergencyShare = { subRoute = "emergency_share" },
                    onOpenPrivacyAi = { subRoute = "privacy_ai" },
                    onOpenTerms = { subRoute = "terms" },
                    onOpenPrivacyPolicy = { subRoute = "privacy_policy" },
                    onReplayOnboarding = onReplayOnboarding,
                    onTestReminderNow = onTestReminderNow,
                    onRequestLogout = { showLogoutConfirm = true },
                    onBack = onBack,
                )
            }
        }

        // Open-style centered dark confirmation overlay (matches Reference Screen 4 "Are you sure?").
        if (showLogoutConfirm) {
            val tokens = MedAssistThemeTokens.colors
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.canvas.copy(alpha = 0.94f))
                    .clickable(onClick = { showLogoutConfirm = false })
                    .padding(horizontal = 32.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Erase all local data?",
                        style = MaterialTheme.typography.headlineMedium,
                        color = tokens.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "This permanently deletes your local profile, saved medicines, and enrolled pill photos from this phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    PrimaryWhitePillButton(
                        text = "Keep my data",
                        onClick = { showLogoutConfirm = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            showLogoutConfirm = false
                            onLogoutReset()
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Erase all local data & reset",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = TextDecoration.Underline,
                            ),
                            color = tokens.accentCrimson,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRootMenuScreen(
    profile: UserProfile,
    remindersEnabled: Boolean,
    alarmStyleEnabled: Boolean,
    onOpenNotifications: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenDisplayAccessibility: () -> Unit,
    onOpenEmergencyShare: () -> Unit,
    onOpenPrivacyAi: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onTestReminderNow: () -> Unit,
    onRequestLogout: () -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    val context = LocalContext.current
    val volPct = (profile.voiceVolume * 100).roundToInt()
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0" }
    }
    val displaySummary = remember(profile.displayMode, profile.textSize, profile.uiLanguage, profile.chineseOcrEnabled) {
        val active = buildList {
            if (profile.displayMode != AppDisplayMode.OBSIDIAN_DARK) add(profile.displayMode.label)
            if (profile.textSize != TextSizeScale.STANDARD) add(profile.textSize.label)
            if (profile.uiLanguage != AppLanguage.ENGLISH) add(profile.uiLanguage.nativeLabel)
            if (profile.chineseOcrEnabled) add("中文 OCR")
        }
        if (active.isEmpty()) "Default" else active.joinToString(" · ")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
            AppIcon(AppIcons.Back, strings.back, size = 20.dp, tint = tokens.textPrimary)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary,
            )
            Spacer(Modifier.height(18.dp))

            OpenSettingRow(
                label = strings.notificationsAndAlarm,
                value = when {
                    !remindersEnabled -> "Paused"
                    alarmStyleEnabled -> "Alarm on"
                    else -> "Alerts on"
                },
                onClick = onOpenNotifications,
            )
            OpenSettingRow(
                label = strings.voiceAndVolume,
                value = "${profile.language.label} · $volPct%",
                onClick = onOpenVoice,
            )
            OpenSettingRow(
                label = strings.displayAndAccessibility,
                value = displaySummary,
                onClick = onOpenDisplayAccessibility,
            )
            OpenSettingRow(
                label = "Emergency info & share",
                value = "Android & Share",
                onClick = onOpenEmergencyShare,
            )
            OpenSettingRow(
                label = strings.onDeviceAiAndStorage,
                value = when {
                    OnnxPillEmbedder.isEnsembleAvailable -> "v6 + DINOv2-S"
                    OnnxPillEmbedder.isAvailable -> "MobileNetV3 v6"
                    else -> "Lab Fallback"
                },
                onClick = onOpenPrivacyAi,
            )
            OpenSettingRow(
                label = strings.termsAndConditions,
                onClick = onOpenTerms,
            )
            OpenSettingRow(
                label = strings.privacyPolicy,
                onClick = onOpenPrivacyPolicy,
            )
            OpenSettingRow(
                label = strings.welcomeAndSetup,
                onClick = onReplayOnboarding,
            )

            Spacer(Modifier.height(22.dp))
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        ) {
            PrimaryWhitePillButton(
                text = if (alarmStyleEnabled) strings.testAlarmNow else strings.testReminderNow,
                onClick = onTestReminderNow,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = onRequestLogout,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    text = strings.eraseAllDataReset,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.accentCrimson.copy(alpha = 0.92f),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(0.75.dp, tokens.hairline, RoundedCornerShape(8.dp)),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "Kura logo",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Text(
                    text = "Kura v$appVersion  ·  100% On-device",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted,
                )
            }
        }
    }
}

/**
 * Full-screen Health Profile editor launched from Profile -> "Edit info".
 * Name, Age chooser, Blood Type chooser, Emergency Contact, Phone, and Clinic live inline on one clean page;
 * Allergies and Conditions open dedicated searchable multi-select pill pickers.
 */
@Composable
fun HealthProfileEditorScreen(
    profile: UserProfile,
    onUpdateProfile: (UserProfile) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    var subPicker by rememberSaveable { mutableStateOf<String?>(null) }

    var name by rememberSaveable(profile.name) { mutableStateOf(profile.name) }
    var age by rememberSaveable(profile.age) { mutableStateOf(profile.age) }
    var bloodType by rememberSaveable(profile.bloodType) { mutableStateOf(profile.bloodType) }
    var caregiverName by rememberSaveable(profile.caregiverName) { mutableStateOf(profile.caregiverName) }
    var caregiverPhone by rememberSaveable(profile.caregiverPhone) { mutableStateOf(profile.caregiverPhone) }
    var clinic by rememberSaveable(profile.clinicOrDoctor) { mutableStateOf(profile.clinicOrDoctor) }
    var allergies by remember(profile.allergies) { mutableStateOf(profile.allergies) }
    var conditions by remember(profile.conditions) { mutableStateOf(profile.conditions) }

    fun persistAndClose() {
        onUpdateProfile(
            profile.copy(
                name = name.trim(),
                age = age.trim(),
                bloodType = bloodType.trim(),
                caregiverName = caregiverName.trim(),
                caregiverPhone = caregiverPhone.trim(),
                clinicOrDoctor = clinic.trim(),
                allergies = allergies,
                conditions = conditions,
            ),
        )
        onBack()
    }

    BackHandler {
        if (subPicker != null) subPicker = null else onBack()
    }

    AnimatedContent(
        targetState = subPicker,
        transitionSpec = {
            fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
        },
        label = "health-info-editor",
    ) { picker ->
        when (picker) {
            "allergies" -> SearchableTagPickerScreen(
                title = "Allergies",
                searchPlaceholder = "Search drug or food allergies...",
                catalog = MedicalCatalog.ALLERGIES,
                selected = allergies,
                onUpdate = {
                    allergies = it
                    onUpdateProfile(profile.copy(allergies = it))
                },
                onDone = { subPicker = null },
            )
            "conditions" -> SearchableTagPickerScreen(
                title = "Medical Conditions",
                searchPlaceholder = "Search chronic conditions...",
                catalog = MedicalCatalog.CONDITIONS,
                selected = conditions,
                onUpdate = {
                    conditions = it
                    onUpdateProfile(profile.copy(conditions = it))
                },
                onDone = { subPicker = null },
            )
            else -> Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 22.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                            AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
                        }
                        Text(
                            text = "Health Info",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = 0.3.sp,
                            ),
                            color = tokens.textPrimary,
                        )
                        Surface(
                            onClick = { persistAndClose() },
                            shape = RoundedCornerShape(22.dp),
                            color = tokens.pillWhiteBg,
                            modifier = Modifier.heightIn(min = 38.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = "Save",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = tokens.pillWhiteFg,
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 18.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        // 1. Name
                        MinimalUnderlineField(
                            label = "Full name",
                            value = name,
                            onValueChange = { name = it },
                            placeholder = "e.g. Alex Tan",
                            helper = "Shown in your daily greeting & Medical ID",
                        )

                        // 2. Clean numbers-only Age input (luxury minimal underline, zero clunky − / + buttons)
                        MinimalUnderlineField(
                            label = "Age",
                            value = age,
                            onValueChange = { raw -> age = raw.filter { it.isDigit() }.take(3) },
                            placeholder = "e.g. 72",
                            helper = "Years old · Numbers only",
                            keyboardType = KeyboardType.Number,
                        )

                        // 3. Inline Blood Type chooser (Open pill selector style with thinner luxury heading)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Blood type",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    letterSpacing = 0.2.sp,
                                ),
                                color = tokens.textSecondary,
                            )
                            Text(
                                text = "SELECT ONE",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted,
                            )
                            SingleSelectChipRow(
                                options = BLOOD_TYPE_OPTIONS,
                                selected = bloodType,
                                onSelect = { bloodType = it },
                            )
                        }

                        // 4. Emergency Contact Name & Phone (Phone keypad)
                        MinimalUnderlineField(
                            label = "Emergency contact name",
                            value = caregiverName,
                            onValueChange = { caregiverName = it },
                            placeholder = "e.g. Sarah Tan (Daughter)",
                        )
                        MinimalUnderlineField(
                            label = "Emergency contact phone",
                            value = caregiverPhone,
                            onValueChange = { raw ->
                                caregiverPhone = raw.filter { it.isDigit() || it in "+- ()" }.take(20)
                            },
                            placeholder = "e.g. 9123 4567",
                            keyboardType = KeyboardType.Phone,
                        )

                        // 5. Primary Clinic
                        MinimalUnderlineField(
                            label = "Primary clinic / doctor",
                            value = clinic,
                            onValueChange = { clinic = it },
                            placeholder = "e.g. SingHealth Polyclinic Tampines",
                        )

                        // 6. Allergies & Conditions -> dedicated searchable pickers
                        Column {
                            OpenSettingRow(
                                label = "Allergies",
                                value = if (allergies.isEmpty()) "Select" else "${allergies.size} selected",
                                onClick = { subPicker = "allergies" },
                            )
                            OpenSettingRow(
                                label = "Conditions",
                                value = if (conditions.isEmpty()) "Select" else "${conditions.size} selected",
                                onClick = { subPicker = "conditions" },
                            )
                        }
                    }

                    PrimaryWhitePillButton(
                        text = "Save health info",
                        onClick = { persistAndClose() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Searchable multi-select picker for Allergies & Medical Conditions using the exact
 * generous monochrome Open pill style (44dp height, warm off-white selected, crisp hairline unselected).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchableTagPickerScreen(
    title: String,
    searchPlaceholder: String,
    catalog: List<String>,
    selected: List<String>,
    onUpdate: (List<String>) -> Unit,
    onDone: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    var query by rememberSaveable(title) { mutableStateOf("") }
    val trimmed = query.trim()

    val filtered = remember(query, catalog) {
        if (trimmed.isEmpty()) {
            catalog
        } else {
            catalog.filter { it.contains(trimmed, ignoreCase = true) }
        }
    }
    val exactMatchExists = remember(trimmed, catalog, selected) {
        trimmed.isEmpty() ||
            catalog.any { it.equals(trimmed, ignoreCase = true) } ||
            selected.any { it.equals(trimmed, ignoreCase = true) }
    }

    fun toggle(tag: String) {
        val next = if (selected.any { it.equals(tag, ignoreCase = true) }) {
            selected.filterNot { it.equals(tag, ignoreCase = true) }
        } else {
            selected + tag
        }
        onUpdate(next)
    }

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
        ) {
            CenteredDetailHeader(title = title, onBack = onDone)

            Spacer(Modifier.height(14.dp))

            MinimalUnderlineField(
                label = "",
                value = query,
                onValueChange = { query = it },
                placeholder = searchPlaceholder,
                helper = "Search and select all that apply",
            )

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (selected.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SELECTED (${selected.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            selected.forEach { tag ->
                                Surface(
                                    onClick = { toggle(tag) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = tokens.chipSelectedBg,
                                    modifier = Modifier.heightIn(min = 44.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            color = tokens.chipSelectedFg,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        AppIcon(AppIcons.Close, "Remove $tag", size = 14.dp, tint = tokens.chipSelectedFg)
                                    }
                                }
                            }
                        }
                    }
                }

                if (!exactMatchExists) {
                    Surface(
                        onClick = {
                            toggle(trimmed)
                            query = ""
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.subtleFill,
                        border = BorderStroke(1.dp, tokens.hairlineStrong),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            AppIcon(AppIcons.Plus, null, size = 16.dp, tint = tokens.textPrimary)
                            Text(
                                text = "Add \"$trimmed\"",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = tokens.textPrimary,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (trimmed.isEmpty()) "COMMON OPTIONS" else "MATCHES (${filtered.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    if (filtered.isEmpty()) {
                        Text(
                            text = "No catalog matches. Tap \"Add\" above to add your own.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textMuted,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            filtered.forEach { option ->
                                val isSelected = selected.any { it.equals(option, ignoreCase = true) }
                                Surface(
                                    onClick = { toggle(option) },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) tokens.chipSelectedBg else tokens.chipBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) tokens.chipSelectedBg else tokens.hairlineStrong.copy(alpha = 0.65f),
                                    ),
                                    modifier = Modifier.heightIn(min = 44.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    ) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 15.sp,
                                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                            ),
                                            color = if (isSelected) tokens.chipSelectedFg else tokens.textPrimary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            PrimaryWhitePillButton(
                text = "Done",
                onClick = onDone,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Announcements & Notifications Feed (launched from Home top-right Bell icon).
 * Shows upcoming medication reminders and app announcements (no notification settings here).
 */
@Composable
fun NotificationsFeedScreen(
    pendingReminders: List<TodayReminderItem>,
    totalMedicineCount: Int,
    onSelectReminder: (TodayReminderItem) -> Unit,
    onSpeakAnnouncement: (String) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val nextSet = remember(pendingReminders) {
        val anchor = pendingReminders.firstOrNull() ?: return@remember emptyList<TodayReminderItem>()
        pendingReminders.filter {
            it.slot.hour == anchor.slot.hour && it.slot.minute == anchor.slot.minute
        }
    }
    val laterReminders = remember(pendingReminders, nextSet) {
        val nextKeys = nextSet.map { it.key }.toSet()
        pendingReminders.filterNot { it.key in nextKeys }
    }
    val announcements = remember(totalMedicineCount) {
        listOf(
            Triple(
                AppIcons.Scan,
                "ON-DEVICE AI" to "Private Offline Pill Matching",
                "Visual pill verification and label scanning run completely on your phone — no cloud upload needed.",
            ),
            Triple(
                AppIcons.Camera,
                "CAPTURE TIP" to "3–5 Angles Improve Consistency",
                "Enroll each pill on a plain surface under bright light from slightly different angles.",
            ),
            Triple(
                AppIcons.Bell,
                "SAFETY REMINDER" to "Always Double-Check Packaging",
                "Kura is an experimental visual aid and never replaces pharmacist or doctor instructions.",
            ),
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        AmbientAuraBackground(mood = AuraMood.AFTERNOON)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            CenteredDetailHeader(title = "Notifications", onBack = onBack)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 18.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                // 1. Up Next Medication Set (consistent obsidian glass cards)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val upNextHeader = if (nextSet.isNotEmpty()) {
                        val first = nextSet.first()
                        "UP NEXT · ${first.slot.formattedTime()} · ${first.slot.label.uppercase()}"
                    } else {
                        "UP NEXT"
                    }
                    Text(
                        text = upNextHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (nextSet.isNotEmpty()) tokens.accentAmber else tokens.textMuted,
                    )

                    if (nextSet.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tokens.surfaceCard,
                            border = BorderStroke(1.dp, tokens.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(tokens.subtleFill)
                                        .border(1.dp, tokens.hairline, CircleShape),
                                ) {
                                    AppIcon(
                                        icon = if (totalMedicineCount == 0) AppIcons.Bell else AppIcons.Check,
                                        contentDescription = null,
                                        size = 18.dp,
                                        tint = if (totalMedicineCount == 0) tokens.textSecondary else tokens.accentSage,
                                    )
                                }
                                Text(
                                    text = if (totalMedicineCount == 0) {
                                        "No reminders yet. Add a medicine to see upcoming alerts here."
                                    } else {
                                        "All scheduled medications for today are complete."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    } else {
                        nextSet.forEach { item ->
                            NotificationReminderCard(
                                item = item,
                                accentColor = tokens.accentAmber,
                                onClick = { onSelectReminder(item) },
                                onSpeak = {
                                    onSpeakAnnouncement(
                                        "At ${item.slot.formattedTime()}, take ${item.medicine.formattedQuantity()} of ${item.medicine.name} ${item.medicine.dose}.",
                                    )
                                },
                            )
                        }
                    }
                }

                // 2. Later Today (only if additional later sets exist)
                if (laterReminders.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "LATER TODAY (${laterReminders.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                        laterReminders.forEach { item ->
                            NotificationReminderCard(
                                item = item,
                                accentColor = tokens.textSecondary,
                                onClick = { onSelectReminder(item) },
                                onSpeak = {
                                    onSpeakAnnouncement(
                                        "At ${item.slot.formattedTime()}, take ${item.medicine.formattedQuantity()} of ${item.medicine.name} ${item.medicine.dose}.",
                                    )
                                },
                            )
                        }
                    }
                }

                HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

                // 3. Announcements (matching obsidian glass cards with icons & read-aloud action)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "ANNOUNCEMENTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    announcements.forEach { (icon, headerPair, body) ->
                        val (category, headline) = headerPair
                        Surface(
                            onClick = { onSpeakAnnouncement("$headline. $body") },
                            shape = RoundedCornerShape(16.dp),
                            color = tokens.surfaceCard,
                            border = BorderStroke(1.dp, tokens.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tokens.subtleFill)
                                        .border(1.dp, tokens.hairline, RoundedCornerShape(12.dp)),
                                ) {
                                    AppIcon(icon, null, size = 18.dp, tint = tokens.accentSage)
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.accentSage,
                                    )
                                    Text(
                                        text = headline,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.textPrimary,
                                    )
                                    Text(
                                        text = body,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                        color = tokens.textSecondary,
                                    )
                                }
                                AppIcon(
                                    icon = AppIcons.Volume,
                                    contentDescription = "Read aloud",
                                    size = 18.dp,
                                    tint = tokens.textMuted,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationReminderCard(
    item: TodayReminderItem,
    accentColor: Color,
    onClick: () -> Unit,
    onSpeak: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val med = item.medicine

    Surface(
        onClick = onClick,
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
            val thumb = med.pillPhotos.firstOrNull()
            if (thumb != null) {
                PillPhotoImage(
                    filePath = thumb.filePath,
                    contentDescription = "${med.name} photo",
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.subtleFill),
                ) {
                    AppIcon(AppIcons.Pill, null, size = 19.dp, tint = tokens.textSecondary)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "${item.slot.formattedTime()} · ${item.slot.label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                )
                Text(
                    text = med.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = listOfNotNull(
                    med.formattedQuantity(),
                    med.dose.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onSpeak, modifier = Modifier.size(40.dp)) {
                AppIcon(AppIcons.Volume, "Read aloud", size = 19.dp, tint = tokens.textSecondary)
            }
        }
    }
}

@Composable
private fun VoiceVolumeSettingsSubScreen(
    profile: UserProfile,
    onUpdateProfile: (UserProfile) -> Unit,
    onTestVoice: (UserProfile) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val volumePercent = (profile.voiceVolume * 100).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        CenteredDetailHeader(title = "Voice & Volume", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 20.dp, bottom = 24.dp),
        ) {
            Text("LANGUAGE", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            Spacer(Modifier.height(12.dp))
            SingleSelectChipRow(
                options = AppLanguage.entries.map { it.nativeLabel },
                selected = profile.language.nativeLabel,
                onSelect = { chosen ->
                    val lang = AppLanguage.entries.firstOrNull { it.nativeLabel == chosen } ?: AppLanguage.ENGLISH
                    val updated = profile.copy(language = lang)
                    onUpdateProfile(updated)
                    onTestVoice(updated)
                },
            )

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(MedAssistStrings.current.voiceGuidanceTitle, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                    Text(MedAssistStrings.current.voiceGuidanceHint, style = MaterialTheme.typography.bodyMedium, color = tokens.textMuted)
                }
                Switch(
                    checked = profile.voiceEnabled,
                    onCheckedChange = { onUpdateProfile(profile.copy(voiceEnabled = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.pillWhiteFg,
                        checkedTrackColor = tokens.pillWhiteBg,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.subtleFill,
                    ),
                )
            }

            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("VOICE VOLUME", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                Text("$volumePercent%", style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
            }
            Slider(
                value = profile.voiceVolume,
                onValueChange = { onUpdateProfile(profile.copy(voiceVolume = it)) },
                valueRange = 0.2f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = tokens.pillWhiteBg,
                    activeTrackColor = tokens.pillWhiteBg,
                    inactiveTrackColor = tokens.hairline,
                ),
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Slower, clearer speech", style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                    Text("Easier to follow for seniors", style = MaterialTheme.typography.bodyMedium, color = tokens.textMuted)
                }
                Switch(
                    checked = profile.slowVoice,
                    onCheckedChange = { onUpdateProfile(profile.copy(slowVoice = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.pillWhiteFg,
                        checkedTrackColor = tokens.pillWhiteBg,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.subtleFill,
                    ),
                )
            }

            Spacer(Modifier.height(24.dp))
            HairlinePillButton(
                text = "Test voice →",
                onClick = { onTestVoice(profile) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

@Composable
private fun DisplayAccessibilitySettingsSubScreen(
    profile: UserProfile,
    onUpdateProfile: (UserProfile) -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current

    val modeLabels = listOf(
        AppDisplayMode.OBSIDIAN_DARK to strings.themeObsidianDefault,
        AppDisplayMode.HIGH_CONTRAST_DARK to strings.themeHighContrastDark,
        AppDisplayMode.DAYLIGHT_LIGHT to strings.themeDaylightLight,
    )
    val selectedModeLabel = modeLabels.firstOrNull { it.first == profile.displayMode }?.second
        ?: strings.themeObsidianDefault

    val sizeLabels = listOf(
        TextSizeScale.STANDARD to strings.textStandardDefault,
        TextSizeScale.LARGE to strings.textLarge,
        TextSizeScale.EXTRA_LARGE to strings.textExtraLarge,
    )
    val selectedSizeLabel = sizeLabels.firstOrNull { it.first == profile.textSize }?.second
        ?: strings.textStandardDefault

    val isCustomized = profile.displayMode != AppDisplayMode.OBSIDIAN_DARK ||
        profile.textSize != TextSizeScale.STANDARD ||
        profile.uiLanguage != AppLanguage.ENGLISH ||
        profile.chineseOcrEnabled

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        CenteredDetailHeader(title = strings.displayAndAccessibility, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Live Preview Card so seniors immediately see contrast + text size changes
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.surfaceCard,
                border = BorderStroke(if (tokens.isHighContrast) 1.5.dp else 1.dp, tokens.hairlineStrong),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(
                        text = strings.livePreviewLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentSage,
                    )
                    Text(
                        text = strings.livePreviewSample,
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.textPrimary,
                    )
                }
            }

            // 1. Display & Contrast Mode (Obsidian Dark is default)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.themeAndContrast, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                SingleSelectChipRow(
                    options = modeLabels.map { it.second },
                    selected = selectedModeLabel,
                    onSelect = { chosen ->
                        val nextMode = modeLabels.firstOrNull { it.second == chosen }?.first
                            ?: AppDisplayMode.OBSIDIAN_DARK
                        onUpdateProfile(profile.copy(displayMode = nextMode))
                    },
                )
            }

            // 2. Text Size (Standard 1.0x is default)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.textSizeHeader, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                SingleSelectChipRow(
                    options = sizeLabels.map { it.second },
                    selected = selectedSizeLabel,
                    onSelect = { chosen ->
                        val nextSize = sizeLabels.firstOrNull { it.second == chosen }?.first
                            ?: TextSizeScale.STANDARD
                        onUpdateProfile(profile.copy(textSize = nextSize))
                    },
                )
            }

            HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

            // 3. On-Screen UI Language (English is default)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.onScreenLanguageHeader, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                Text(strings.onScreenLanguageHint, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                Spacer(Modifier.height(2.dp))
                SingleSelectChipRow(
                    options = AppLanguage.entries.map { it.nativeLabel },
                    selected = profile.uiLanguage.nativeLabel,
                    onSelect = { chosen ->
                        val nextLang = AppLanguage.entries.firstOrNull { it.nativeLabel == chosen }
                            ?: AppLanguage.ENGLISH
                        onUpdateProfile(profile.copy(uiLanguage = nextLang, language = nextLang))
                    },
                )
            }

            HorizontalDivider(color = tokens.hairline, thickness = 0.75.dp)

            // 4. Optional Chinese + English Label OCR (OFF by default)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(strings.chineseOcrTitle, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                    Text(strings.chineseOcrSubtitle, style = MaterialTheme.typography.bodyMedium, color = tokens.textMuted)
                }
                Switch(
                    checked = profile.chineseOcrEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateProfile(profile.copy(chineseOcrEnabled = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.pillWhiteFg,
                        checkedTrackColor = tokens.pillWhiteBg,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.subtleFill,
                    ),
                )
            }

            if (isCustomized) {
                HairlinePillButton(
                    text = strings.resetDefaultsButton,
                    onClick = {
                        onUpdateProfile(
                            profile.copy(
                                displayMode = AppDisplayMode.OBSIDIAN_DARK,
                                textSize = TextSizeScale.STANDARD,
                                uiLanguage = AppLanguage.ENGLISH,
                                chineseOcrEnabled = false,
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun NotificationsSettingsSubScreen(
    remindersEnabled: Boolean,
    alarmStyleEnabled: Boolean,
    onToggleRemindersEnabled: (Boolean) -> Unit,
    onToggleAlarmStyle: (Boolean) -> Unit,
    onTestReminderNow: () -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun checkFullScreen(): Boolean =
        com.medassist.app.ReminderScheduler.canUseFullScreenIntent(context)
    fun checkBattery(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }

    var exactAlarmsAllowed by remember(context) {
        mutableStateOf(com.medassist.app.ReminderScheduler.canUseExactAlarms(context))
    }
    var fullScreenAllowed by remember(context) { mutableStateOf(checkFullScreen()) }
    var batteryUnrestricted by remember(context) { mutableStateOf(checkBattery()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAlarmsAllowed = com.medassist.app.ReminderScheduler.canUseExactAlarms(context)
                fullScreenAllowed = checkFullScreen()
                batteryUnrestricted = checkBattery()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        CenteredDetailHeader(title = "Notifications & Alarm", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 20.dp, bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Daily reminder alerts", style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                    Text(
                        text = if (remindersEnabled) "Active on this phone" else "Paused",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted,
                    )
                }
                Switch(
                    checked = remindersEnabled,
                    onCheckedChange = onToggleRemindersEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.pillWhiteFg,
                        checkedTrackColor = tokens.pillWhiteBg,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.subtleFill,
                    ),
                )
            }

            HorizontalDivider(color = tokens.hairline, thickness = 0.5.dp)

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Alarm-style reminders", style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                    Text(
                        text = if (alarmStyleEnabled) {
                            "Full-screen alarm with looping sound, vibration & voice even on silent"
                        } else {
                            "Standard notification banner"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted,
                    )
                }
                Switch(
                    checked = alarmStyleEnabled,
                    onCheckedChange = onToggleAlarmStyle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.pillWhiteFg,
                        checkedTrackColor = tokens.pillWhiteBg,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = tokens.subtleFill,
                    ),
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HorizontalDivider(color = tokens.hairline, thickness = 0.5.dp)
                OpenSettingRow(
                    label = "Exact alarm permission",
                    value = if (exactAlarmsAllowed) "Allowed" else "Tap to enable",
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}"),
                        )
                        try {
                            context.startActivity(intent)
                        } catch (_: Throwable) {
                        }
                    },
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                OpenSettingRow(
                    label = "Lock-screen alarm display",
                    value = if (fullScreenAllowed) "Allowed" else "Tap to enable",
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:${context.packageName}"),
                        )
                        try {
                            context.startActivity(intent)
                        } catch (_: Throwable) {
                        }
                    },
                )
            }

            // Play-Store-safe OEM battery saver shortcut (keeps alarms reliable on Xiaomi/Samsung/Oppo).
            OpenSettingRow(
                label = "Battery optimization",
                value = if (batteryUnrestricted) "Unrestricted" else "Tap to allow",
                onClick = {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    try {
                        context.startActivity(intent)
                    } catch (_: Throwable) {
                    }
                },
            )

            Spacer(Modifier.height(24.dp))
            var lockTestScheduled by remember { mutableStateOf(false) }
            if (lockTestScheduled) {
                MinimalNoticeLine(
                    message = "Test alarm set for 10 seconds — lock your phone screen now to test!",
                    accent = tokens.accentSage,
                )
                Spacer(Modifier.height(10.dp))
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                HairlinePillButton(
                    text = if (alarmStyleEnabled) "Test alarm now →" else "Send test alert →",
                    onClick = onTestReminderNow,
                    modifier = Modifier.fillMaxWidth(),
                )
                HairlinePillButton(
                    text = "Test in 10s (lock phone now) →",
                    onClick = {
                        val meds = AppStore.loadMedicines(context)
                        val firstMed = meds.firstOrNull()
                        val title = "Kura Lock-Screen Alarm Test"
                        val body = if (firstMed != null) {
                            "Time to take ${firstMed.name} (${firstMed.formattedQuantity()} · ${firstMed.dose})."
                        } else {
                            "Lock-screen background alarm is working!"
                        }
                        ReminderScheduler.scheduleDelayedTestAlarm(
                            context = context,
                            title = title,
                            body = body,
                            expectedMedIds = listOfNotNull(firstMed?.id),
                            delaySeconds = 10,
                        )
                        lockTestScheduled = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun EmergencyShareSettingsSubScreen(
    profile: UserProfile,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    val medicines = remember(context) { AppStore.loadMedicines(context) }
    var copiedNotice by remember { mutableStateOf(false) }

    fun copyAndOpenAndroidEmergencyInfo() {
        val summary = MedicalIdFormatter.buildEmergencySummary(profile, medicines)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Kura Medical ID", summary))
        copiedNotice = true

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        CenteredDetailHeader(title = "Emergency Info & Share", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Copy your Kura Medical ID and saved medications to paste into Android's lock-screen Emergency Info, or share a clean summary with a doctor or caregiver.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
            )

            OpenSettingRow(
                label = "Blood type",
                value = profile.bloodType.ifBlank { "Not set" },
                onClick = {},
                showChevron = false,
            )
            OpenSettingRow(
                label = "Allergies",
                value = if (profile.allergies.isEmpty()) "None" else "${profile.allergies.size} listed",
                onClick = {},
                showChevron = false,
            )
            OpenSettingRow(
                label = "Conditions",
                value = if (profile.conditions.isEmpty()) "None" else "${profile.conditions.size} listed",
                onClick = {},
                showChevron = false,
            )
            OpenSettingRow(
                label = "Saved medicines",
                value = "${medicines.size}",
                onClick = {},
                showChevron = false,
            )

            if (copiedNotice) {
                MinimalNoticeLine(
                    message = "Medical ID copied — paste into Android Medical information.",
                    accent = tokens.accentSage,
                )
            }

            Spacer(Modifier.height(4.dp))
            PrimaryWhitePillButton(
                text = "Copy & open Android Emergency Info",
                onClick = { copyAndOpenAndroidEmergencyInfo() },
                modifier = Modifier.fillMaxWidth(),
            )
            HairlinePillButton(
                text = "Share Med ID & Med List",
                onClick = { shareMedicalIdSummary() },
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = "Android does not allow third-party apps to read or write your lock-screen Medical Info automatically. Everything stays 100% offline unless you choose to share.",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
            )
        }
    }
}

@Composable
private fun PrivacyAiSettingsSubScreen(
    profile: UserProfile,
    medicineCount: Int,
    enrolledPhotoCount: Int,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        CenteredDetailHeader(title = "AI & Storage", onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 16.dp, bottom = 24.dp),
        ) {
            OpenSettingRow(
                label = "Pill matcher",
                value = when {
                    OnnxPillEmbedder.isEnsembleAvailable -> "MobileNetV3 v6 + DINOv2-Small v2 INT8"
                    OnnxPillEmbedder.isAvailable -> "MobileNetV3-Large v6 ONNX"
                    else -> "CIE Lab Fallback"
                },
                onClick = null,
                showChevron = false,
            )
            OpenSettingRow(
                label = "Pill segmenter",
                value = if (OnnxPillSegmenter.isAvailable) "Neural ASPP-FPN (${OnnxPillSegmenter.currentInputSize}px)" else "CIE Lab + Sobel",
                onClick = null,
                showChevron = false,
            )
            OpenSettingRow(
                label = "Imprint OCR",
                value = if (OnnxImprintRecognizer.isAvailable) "PP-OCRv4 ONNX + ML Kit" else "ML Kit (Latin)",
                onClick = null,
                showChevron = false,
            )
            OpenSettingRow(
                label = "Label reader",
                value = if (profile.chineseOcrEnabled) "ML Kit (Chinese + Latin)" else "ML Kit (Latin)",
                onClick = null,
                showChevron = false,
            )
            OpenSettingRow(label = "Saved medicines", value = "$medicineCount", onClick = null, showChevron = false)
            OpenSettingRow(label = "Enrolled pill photos", value = "$enrolledPhotoCount", onClick = null, showChevron = false)
            OpenSettingRow(label = "Cloud upload", value = "Disabled (Local only)", onClick = null, showChevron = false)

            Spacer(Modifier.height(20.dp))
            Text(
                text = "All prescriptions, health details, and pill photos stay strictly on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textMuted,
            )
        }
    }
}

@Composable
private fun LegalDocumentScreen(
    title: String,
    sections: List<Pair<String, String>>,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        CenteredDetailHeader(title = title, onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            sections.forEach { (heading, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(heading, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun CenteredDetailHeader(title: String, onBack: () -> Unit) {
    val tokens = MedAssistThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
            AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 0.3.sp,
            ),
            color = tokens.textPrimary,
        )
        Spacer(Modifier.size(44.dp))
    }
}

@Preview(name = "Settings — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun SettingsMenuDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        SettingsScreen(
            profile = PreviewSampleData.profile,
            remindersEnabled = true,
            alarmStyleEnabled = true,
            medicineCount = PreviewSampleData.medicines.size,
            enrolledPhotoCount = 9,
            onUpdateProfile = {},
            onToggleRemindersEnabled = {},
            onToggleAlarmStyle = {},
            onTestVoice = {},
            onTestReminderNow = {},
            onReplayOnboarding = {},
            onLogoutReset = {},
            onBack = {},
        )
    }
}

@Preview(name = "Settings — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun SettingsMenuLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        SettingsScreen(
            profile = PreviewSampleData.profile,
            remindersEnabled = true,
            alarmStyleEnabled = true,
            medicineCount = PreviewSampleData.medicines.size,
            enrolledPhotoCount = 9,
            onUpdateProfile = {},
            onToggleRemindersEnabled = {},
            onToggleAlarmStyle = {},
            onTestVoice = {},
            onTestReminderNow = {},
            onReplayOnboarding = {},
            onLogoutReset = {},
            onBack = {},
        )
    }
}

@Preview(name = "Display & Accessibility — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun DisplayAccessibilityDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        Box(modifier = Modifier.fillMaxSize().background(MedAssistThemeTokens.colors.canvas)) {
            DisplayAccessibilitySettingsSubScreen(
                profile = PreviewSampleData.profile,
                onUpdateProfile = {},
                onBack = {},
            )
        }
    }
}

@Preview(name = "Display & Accessibility — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun DisplayAccessibilityLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        Box(modifier = Modifier.fillMaxSize().background(MedAssistThemeTokens.colors.canvas)) {
            DisplayAccessibilitySettingsSubScreen(
                profile = PreviewSampleData.profile.copy(displayMode = AppDisplayMode.DAYLIGHT_LIGHT),
                onUpdateProfile = {},
                onBack = {},
            )
        }
    }
}

@Preview(name = "Health Profile — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun HealthProfileEditorDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        HealthProfileEditorScreen(
            profile = PreviewSampleData.profile,
            onUpdateProfile = {},
            onBack = {},
        )
    }
}

@Preview(name = "Health Profile — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun HealthProfileEditorLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        HealthProfileEditorScreen(
            profile = PreviewSampleData.profile,
            onUpdateProfile = {},
            onBack = {},
        )
    }
}

@Preview(name = "Notifications — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun NotificationsFeedDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        NotificationsFeedScreen(
            pendingReminders = DefaultRoutines.buildTodayReminders(
                PreviewSampleData.medicines,
                PreviewSampleData.routineSlots,
                PreviewSampleData.takenToday,
            ),
            totalMedicineCount = PreviewSampleData.medicines.size,
            onSelectReminder = {},
            onSpeakAnnouncement = {},
            onBack = {},
        )
    }
}

@Preview(name = "Notifications — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun NotificationsFeedLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        NotificationsFeedScreen(
            pendingReminders = DefaultRoutines.buildTodayReminders(
                PreviewSampleData.medicines,
                PreviewSampleData.routineSlots,
                PreviewSampleData.takenToday,
            ),
            totalMedicineCount = PreviewSampleData.medicines.size,
            onSelectReminder = {},
            onSpeakAnnouncement = {},
            onBack = {},
        )
    }
}
