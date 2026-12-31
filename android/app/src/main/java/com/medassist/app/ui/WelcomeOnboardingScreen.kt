package com.medassist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medassist.app.AppDisplayMode
import com.medassist.app.AppLanguage
import com.medassist.app.R
import com.medassist.app.TextSizeScale
import com.medassist.app.UserProfile
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import com.medassist.app.ui.theme.MedAssistTheme
import com.medassist.app.ui.theme.MedAssistThemeTokens

private val ONBOARDING_BLOOD_TYPES = listOf("O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-", "Unknown")

/**
 * Editorial Welcome + 4-step minimalist onboarding flow for Kura:
 * 1) Name, 2) Language & Display, 3) Alerts & Voice Preferences, 4) Optional Medical ID.
 */
@Composable
fun WelcomeOnboardingFlow(
    initialProfile: UserProfile,
    initialRemindersEnabled: Boolean = true,
    initialAlarmStyleEnabled: Boolean = true,
    onPreviewVoice: (UserProfile) -> Unit,
    onProfilePreviewChange: (UserProfile) -> Unit = {},
    onComplete: (UserProfile, Boolean, Boolean) -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(initialProfile.name) }
    var languageCode by rememberSaveable { mutableStateOf(initialProfile.language.code) }
    var voiceEnabled by rememberSaveable { mutableStateOf(initialProfile.voiceEnabled) }
    var slowVoice by rememberSaveable { mutableStateOf(initialProfile.slowVoice) }
    var displayModeCode by rememberSaveable { mutableStateOf(initialProfile.displayMode.code) }
    var textSizeCode by rememberSaveable { mutableStateOf(initialProfile.textSize.code) }
    var chineseOcrEnabled by rememberSaveable { mutableStateOf(initialProfile.chineseOcrEnabled) }
    var remindersEnabled by rememberSaveable { mutableStateOf(initialRemindersEnabled) }
    var alarmStyleEnabled by rememberSaveable { mutableStateOf(initialAlarmStyleEnabled) }
    var age by rememberSaveable { mutableStateOf(initialProfile.age) }
    var bloodType by rememberSaveable { mutableStateOf(initialProfile.bloodType) }
    var caregiverName by rememberSaveable { mutableStateOf(initialProfile.caregiverName) }
    var caregiverPhone by rememberSaveable { mutableStateOf(initialProfile.caregiverPhone) }

    fun currentDraftProfile(): UserProfile {
        val chosenLang = AppLanguage.fromCode(languageCode)
        return initialProfile.copy(
            name = name.trim(),
            language = chosenLang,
            uiLanguage = chosenLang,
            voiceEnabled = voiceEnabled,
            slowVoice = slowVoice,
            displayMode = AppDisplayMode.fromCode(displayModeCode),
            textSize = TextSizeScale.fromCode(textSizeCode),
            chineseOcrEnabled = chineseOcrEnabled,
            age = age.trim(),
            bloodType = bloodType.trim(),
            caregiverName = caregiverName.trim(),
            caregiverPhone = caregiverPhone.trim(),
        )
    }

    BackHandler(enabled = step > 0) {
        step = (step - 1).coerceAtLeast(0)
    }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            fadeIn(animationSpec = tween(240)) togetherWith fadeOut(animationSpec = tween(180))
        },
        label = "welcome-onboarding-step",
    ) { activeStep ->
        when (activeStep) {
            0 -> WelcomeHeroScreen(
                onGetStarted = { step = 1 },
                onQuickStart = { onComplete(currentDraftProfile(), remindersEnabled, alarmStyleEnabled) },
            )
            1 -> OnboardingNameStep(
                name = name,
                onNameChange = { name = it },
                onBack = { step = 0 },
                onContinue = { step = 2 },
            )
            2 -> OnboardingVoiceStep(
                selectedLanguage = AppLanguage.fromCode(languageCode),
                selectedDisplayMode = AppDisplayMode.fromCode(displayModeCode),
                selectedTextSize = TextSizeScale.fromCode(textSizeCode),
                onSelectLanguage = { lang ->
                    languageCode = lang.code
                    if (lang == AppLanguage.MANDARIN) chineseOcrEnabled = true
                    val updated = currentDraftProfile().copy(
                        language = lang,
                        uiLanguage = lang,
                        chineseOcrEnabled = chineseOcrEnabled,
                    )
                    onProfilePreviewChange(updated)
                    if (voiceEnabled) onPreviewVoice(updated)
                },
                onSelectDisplayMode = { mode ->
                    displayModeCode = mode.code
                    onProfilePreviewChange(currentDraftProfile().copy(displayMode = mode))
                },
                onSelectTextSize = { scale ->
                    textSizeCode = scale.code
                    onProfilePreviewChange(currentDraftProfile().copy(textSize = scale))
                },
                onBack = { step = 1 },
                onContinue = { step = 3 },
            )
            3 -> OnboardingPreferencesStep(
                voiceEnabled = voiceEnabled,
                slowVoice = slowVoice,
                remindersEnabled = remindersEnabled,
                alarmStyleEnabled = alarmStyleEnabled,
                chineseOcrEnabled = chineseOcrEnabled,
                onToggleVoiceEnabled = { enabled ->
                    voiceEnabled = enabled
                    val updated = currentDraftProfile().copy(voiceEnabled = enabled)
                    onProfilePreviewChange(updated)
                    if (enabled) onPreviewVoice(updated)
                },
                onToggleSlowVoice = { slow ->
                    slowVoice = slow
                    val updated = currentDraftProfile().copy(slowVoice = slow)
                    onProfilePreviewChange(updated)
                    if (voiceEnabled) onPreviewVoice(updated)
                },
                onPreviewVoice = { onPreviewVoice(currentDraftProfile()) },
                onToggleReminders = { enabled ->
                    remindersEnabled = enabled
                    if (!enabled) alarmStyleEnabled = false
                },
                onToggleAlarmStyle = { enabled ->
                    alarmStyleEnabled = enabled
                    if (enabled) remindersEnabled = true
                },
                onToggleChineseOcr = { enabled ->
                    chineseOcrEnabled = enabled
                    onProfilePreviewChange(currentDraftProfile().copy(chineseOcrEnabled = enabled))
                },
                onBack = { step = 2 },
                onContinue = { step = 4 },
            )
            else -> OnboardingHealthStep(
                age = age,
                bloodType = bloodType,
                caregiverName = caregiverName,
                caregiverPhone = caregiverPhone,
                onAgeChange = { age = it },
                onBloodTypeChange = { bloodType = it },
                onCaregiverNameChange = { caregiverName = it },
                onCaregiverPhoneChange = { caregiverPhone = it },
                onBack = { step = 3 },
                onFinish = { onComplete(currentDraftProfile(), remindersEnabled, alarmStyleEnabled) },
                onSkip = { onComplete(currentDraftProfile(), remindersEnabled, alarmStyleEnabled) },
            )
        }
    }
}

@Composable
private fun WelcomeHeroScreen(
    onGetStarted: () -> Unit,
    onQuickStart: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    val isLight = tokens.isLight
    Box(modifier = Modifier.fillMaxSize().background(if (isLight) tokens.canvas else Color.Black)) {
        // Full-bleed botanical macro backdrop
        Image(
            painter = painterResource(R.drawable.welcome_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Atmospheric veil tuned for crisp text & button contrast in both Obsidian Dark and Sage Botanical Light
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = if (isLight) {
                            arrayOf(
                                0.0f to tokens.canvas.copy(alpha = 0.62f),
                                0.42f to tokens.canvas.copy(alpha = 0.46f),
                                0.74f to tokens.canvas.copy(alpha = 0.86f),
                                1.0f to tokens.canvas.copy(alpha = 0.98f),
                            )
                        } else {
                            arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.28f),
                                0.42f to Color.Black.copy(alpha = 0.14f),
                                0.74f to Color.Black.copy(alpha = 0.72f),
                                1.0f to Color.Black.copy(alpha = 0.96f),
                            )
                        },
                    ),
                ),
        )

        // Centered iconic tracked editorial wordmark (inspired by Open's "Op  e   n")
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
        ) {
            Text(
                text = "K u   r  a",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 4.sp,
                    shadow = Shadow(
                        color = if (isLight) tokens.canvas.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 2f),
                        blurRadius = 20f,
                    ),
                ),
                color = if (isLight) tokens.textPrimary else Color(0xFFF7F6F2),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { contentDescription = "Kura" },
            )
            Text(
                text = "Voice-first pill care, privately on your phone",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = if (isLight) FontWeight.Normal else FontWeight.Light,
                    letterSpacing = 0.4.sp,
                    shadow = Shadow(
                        color = if (isLight) tokens.canvas.copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 1f),
                        blurRadius = 12f,
                    ),
                ),
                color = if (isLight) tokens.textSecondary else Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )
        }

        // Bottom-docked minimal pill CTA + quiet secondary action
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 32.dp)
                .padding(bottom = 34.dp),
        ) {
            Surface(
                onClick = onGetStarted,
                shape = RoundedCornerShape(50),
                color = if (isLight) tokens.pillWhiteBg else Color.Black.copy(alpha = 0.44f),
                border = if (isLight) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.76f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(
                        text = strings.getStarted,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            fontWeight = if (isLight) FontWeight.Medium else FontWeight.Normal,
                            letterSpacing = 0.3.sp,
                        ),
                        color = if (isLight) tokens.pillWhiteFg else Color.White,
                    )
                }
            }

            TextButton(
                onClick = onQuickStart,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = strings.continueWithoutSetup,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = if (isLight) FontWeight.Normal else FontWeight.Light,
                    ),
                    color = if (isLight) tokens.textSecondary else Color.White.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
private fun OnboardingNameStep(
    name: String,
    onNameChange: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "1 OF 4", onBack = onBack)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(34.dp))

                Text(
                    text = "What should we call you?",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    color = tokens.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Welcome to Kura. Used for your daily greeting and Medical ID.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                )

                Spacer(Modifier.height(32.dp))

                MinimalUnderlineField(
                    label = "",
                    value = name,
                    onValueChange = onNameChange,
                    placeholder = "Your name (e.g. Alex)",
                    helper = strings.storedPrivately,
                )
                Spacer(Modifier.height(24.dp))
            }

            PrimaryWhitePillButton(
                text = strings.continueBtn,
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun OnboardingVoiceStep(
    selectedLanguage: AppLanguage,
    selectedDisplayMode: AppDisplayMode,
    selectedTextSize: TextSizeScale,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectDisplayMode: (AppDisplayMode) -> Unit,
    onSelectTextSize: (TextSizeScale) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    val displayOptions = listOf(
        AppDisplayMode.OBSIDIAN_DARK to strings.themeObsidianDefault,
        AppDisplayMode.DAYLIGHT_LIGHT to strings.themeDaylightLight,
        AppDisplayMode.HIGH_CONTRAST_DARK to strings.themeHighContrastDark,
    )
    val textSizeOptions = listOf(
        TextSizeScale.STANDARD to strings.textStandardDefault,
        TextSizeScale.LARGE to strings.textLarge,
        TextSizeScale.EXTRA_LARGE to strings.textExtraLarge,
    )

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "2 OF 4", onBack = onBack)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.chooseVoiceAndDisplay,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Pick your preferred language, screen contrast, and text size — preview updates live.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.onScreenLanguageHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    SingleSelectChipRow(
                        options = AppLanguage.entries.map { it.nativeLabel },
                        selected = selectedLanguage.nativeLabel,
                        onSelect = { chosen ->
                            val lang = AppLanguage.entries.firstOrNull { it.nativeLabel == chosen } ?: AppLanguage.ENGLISH
                            onSelectLanguage(lang)
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.themeAndContrast,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    SingleSelectChipRow(
                        options = displayOptions.map { it.second },
                        selected = displayOptions.first { it.first == selectedDisplayMode }.second,
                        onSelect = { label ->
                            val picked = displayOptions.firstOrNull { it.second == label }?.first
                                ?: AppDisplayMode.OBSIDIAN_DARK
                            onSelectDisplayMode(picked)
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.textSizeHeader,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    SingleSelectChipRow(
                        options = textSizeOptions.map { it.second },
                        selected = textSizeOptions.first { it.first == selectedTextSize }.second,
                        onSelect = { label ->
                            val picked = textSizeOptions.firstOrNull { it.second == label }?.first
                                ?: TextSizeScale.STANDARD
                            onSelectTextSize(picked)
                        },
                    )
                }
            }

            PrimaryWhitePillButton(
                text = strings.continueBtn,
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun OnboardingPreferencesStep(
    voiceEnabled: Boolean,
    slowVoice: Boolean,
    remindersEnabled: Boolean,
    alarmStyleEnabled: Boolean,
    chineseOcrEnabled: Boolean,
    onToggleVoiceEnabled: (Boolean) -> Unit,
    onToggleSlowVoice: (Boolean) -> Unit,
    onPreviewVoice: () -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onToggleAlarmStyle: (Boolean) -> Unit,
    onToggleChineseOcr: (Boolean) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "3 OF 4", onBack = onBack)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.alertsAndVoiceTitle,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = strings.alertsAndVoiceSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                    )
                }

                Spacer(Modifier.height(4.dp))

                OnboardingPreferenceCard(
                    title = strings.voiceGuidanceTitle,
                    subtitle = strings.voiceGuidanceHint,
                    checked = voiceEnabled,
                    onCheckedChange = onToggleVoiceEnabled,
                )

                AnimatedVisibility(
                    visible = voiceEnabled,
                    enter = fadeIn(tween(220)) + expandVertically(tween(240)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(200)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        OnboardingPreferenceCard(
                            title = strings.slowerClearerSpeech,
                            subtitle = strings.slowerSpeechHint,
                            checked = slowVoice,
                            onCheckedChange = onToggleSlowVoice,
                        )
                        HairlinePillButton(
                            text = strings.previewVoice,
                            icon = AppIcons.Volume,
                            onClick = onPreviewVoice,
                            modifier = Modifier.align(Alignment.Start),
                        )
                    }
                }

                OnboardingPreferenceCard(
                    title = strings.remindersNotifTitle,
                    subtitle = strings.remindersNotifHint,
                    checked = remindersEnabled,
                    onCheckedChange = onToggleReminders,
                )

                OnboardingPreferenceCard(
                    title = strings.fullScreenAlarmTitle,
                    subtitle = strings.fullScreenAlarmHint,
                    checked = alarmStyleEnabled && remindersEnabled,
                    enabled = remindersEnabled,
                    onCheckedChange = onToggleAlarmStyle,
                )

                OnboardingPreferenceCard(
                    title = strings.chineseOcrTitle,
                    subtitle = strings.chineseOcrSubtitle,
                    checked = chineseOcrEnabled,
                    onCheckedChange = onToggleChineseOcr,
                )
            }

            PrimaryWhitePillButton(
                text = strings.continueBtn,
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun OnboardingPreferenceCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceCard,
        border = BorderStroke(
            1.dp,
            if (checked && enabled) tokens.accentSage.copy(alpha = 0.42f) else tokens.hairline,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) tokens.textPrimary else tokens.textMuted,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = tokens.textMuted,
                )
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = tokens.pillWhiteFg,
                    checkedTrackColor = tokens.pillWhiteBg,
                    uncheckedThumbColor = tokens.textSecondary,
                    uncheckedTrackColor = tokens.subtleFill,
                ),
            )
        }
    }
}

@Composable
private fun OnboardingHealthStep(
    age: String,
    bloodType: String,
    caregiverName: String,
    caregiverPhone: String,
    onAgeChange: (String) -> Unit,
    onBloodTypeChange: (String) -> Unit,
    onCaregiverNameChange: (String) -> Unit,
    onCaregiverPhoneChange: (String) -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "4 OF 4", onBack = onBack)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 24.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.medicalId,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Optional details kept privately on this phone for emergencies.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textSecondary,
                    )
                }

                MinimalUnderlineField(
                    label = "Age",
                    value = age,
                    onValueChange = { raw -> onAgeChange(raw.filter { it.isDigit() }.take(3)) },
                    placeholder = "e.g. 72",
                    helper = "Numbers only",
                    keyboardType = KeyboardType.Number,
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Blood type",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = tokens.textSecondary,
                    )
                    SingleSelectChipRow(
                        options = ONBOARDING_BLOOD_TYPES,
                        selected = bloodType,
                        onSelect = onBloodTypeChange,
                    )
                }

                MinimalUnderlineField(
                    label = "Emergency contact name",
                    value = caregiverName,
                    onValueChange = onCaregiverNameChange,
                    placeholder = "e.g. Sarah Tan (Daughter)",
                )

                MinimalUnderlineField(
                    label = "Emergency contact number",
                    value = caregiverPhone,
                    onValueChange = { raw ->
                        onCaregiverPhoneChange(raw.filter { it.isDigit() || it in "+- ()" }.take(20))
                    },
                    placeholder = "e.g. 9123 4567",
                    keyboardType = KeyboardType.Phone,
                )
            }

            PrimaryWhitePillButton(
                text = strings.enterKura,
                onClick = onFinish,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text(
                    text = strings.skipForNow,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun OnboardingStepTopBar(
    stepLabel: String,
    onBack: () -> Unit,
) {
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
            text = stepLabel,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textMuted,
        )
        Spacer(Modifier.size(44.dp))
    }
}

@Preview(name = "Welcome Hero — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun WelcomeHeroPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        WelcomeHeroScreen(
            onGetStarted = {},
            onQuickStart = {},
        )
    }
}

@Preview(name = "Welcome Hero — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun WelcomeHeroLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        WelcomeHeroScreen(
            onGetStarted = {},
            onQuickStart = {},
        )
    }
}

@Preview(name = "Voice & Display — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun OnboardingVoiceDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        OnboardingVoiceStep(
            selectedLanguage = AppLanguage.ENGLISH,
            selectedDisplayMode = AppDisplayMode.OBSIDIAN_DARK,
            selectedTextSize = TextSizeScale.STANDARD,
            onSelectLanguage = {},
            onSelectDisplayMode = {},
            onSelectTextSize = {},
            onBack = {},
            onContinue = {},
        )
    }
}

@Preview(name = "Voice & Display — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun OnboardingVoiceLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        OnboardingVoiceStep(
            selectedLanguage = AppLanguage.ENGLISH,
            selectedDisplayMode = AppDisplayMode.DAYLIGHT_LIGHT,
            selectedTextSize = TextSizeScale.STANDARD,
            onSelectLanguage = {},
            onSelectDisplayMode = {},
            onSelectTextSize = {},
            onBack = {},
            onContinue = {},
        )
    }
}
