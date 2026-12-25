package com.medassist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medassist.app.AppLanguage
import com.medassist.app.R
import com.medassist.app.UserProfile
import com.medassist.app.ui.theme.MedAssistThemeTokens

private val ONBOARDING_BLOOD_TYPES = listOf("O+", "O-", "A+", "A-", "B+", "B-", "AB+", "AB-", "Unknown")

/**
 * Editorial Welcome + 3-step minimalist onboarding flow for Kura,
 * inspired by dark macro botanical luxury photography and pure-obsidian typography.
 */
@Composable
fun WelcomeOnboardingFlow(
    initialProfile: UserProfile,
    onPreviewVoice: (UserProfile) -> Unit,
    onComplete: (UserProfile) -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(initialProfile.name) }
    var languageCode by rememberSaveable { mutableStateOf(initialProfile.language.code) }
    var slowVoice by rememberSaveable { mutableStateOf(initialProfile.slowVoice) }
    var age by rememberSaveable { mutableStateOf(initialProfile.age) }
    var bloodType by rememberSaveable { mutableStateOf(initialProfile.bloodType) }
    var caregiverName by rememberSaveable { mutableStateOf(initialProfile.caregiverName) }
    var caregiverPhone by rememberSaveable { mutableStateOf(initialProfile.caregiverPhone) }

    fun currentDraftProfile(): UserProfile = initialProfile.copy(
        name = name.trim(),
        language = AppLanguage.fromCode(languageCode),
        slowVoice = slowVoice,
        age = age.trim(),
        bloodType = bloodType.trim(),
        caregiverName = caregiverName.trim(),
        caregiverPhone = caregiverPhone.trim(),
    )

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
                onQuickStart = { onComplete(currentDraftProfile()) },
            )
            1 -> OnboardingNameStep(
                name = name,
                onNameChange = { name = it },
                onBack = { step = 0 },
                onContinue = { step = 2 },
            )
            2 -> OnboardingVoiceStep(
                selectedLanguage = AppLanguage.fromCode(languageCode),
                slowVoice = slowVoice,
                onSelectLanguage = { lang ->
                    languageCode = lang.code
                    onPreviewVoice(currentDraftProfile().copy(language = lang))
                },
                onToggleSlowVoice = { slow ->
                    slowVoice = slow
                    onPreviewVoice(currentDraftProfile().copy(slowVoice = slow))
                },
                onPreviewVoice = { onPreviewVoice(currentDraftProfile()) },
                onBack = { step = 1 },
                onContinue = { step = 3 },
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
                onBack = { step = 2 },
                onFinish = { onComplete(currentDraftProfile()) },
                onSkip = { onComplete(currentDraftProfile()) },
            )
        }
    }
}

@Composable
private fun WelcomeHeroScreen(
    onGetStarted: () -> Unit,
    onQuickStart: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Full-bleed moody botanical macro backdrop
        Image(
            painter = painterResource(R.drawable.welcome_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle atmospheric obsidian vignette for crisp text & button contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.28f),
                            0.42f to Color.Black.copy(alpha = 0.14f),
                            0.74f to Color.Black.copy(alpha = 0.72f),
                            1.0f to Color.Black.copy(alpha = 0.96f),
                        ),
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
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 2f),
                        blurRadius = 20f,
                    ),
                ),
                color = Color(0xFFF7F6F2),
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Voice-first pill care, privately on your phone",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 0.4.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 1f),
                        blurRadius = 12f,
                    ),
                ),
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
            )
        }

        // Bottom-docked minimal hairline pill CTA + quiet secondary action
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
                color = Color.Black.copy(alpha = 0.44f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.76f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(
                        text = "Get started  →",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.3.sp,
                        ),
                        color = Color.White,
                    )
                }
            }

            TextButton(
                onClick = onQuickStart,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Continue without setup  →",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Light,
                    ),
                    color = Color.White.copy(alpha = 0.78f),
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
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "1 OF 3", onBack = onBack)

            Spacer(Modifier.height(34.dp))

            Text(
                text = "What should we call you?",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Light,
                ),
                color = tokens.textPrimary,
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
                helper = "Stored privately on this phone",
            )

            Spacer(Modifier.weight(1f))

            PrimaryWhitePillButton(
                text = "Continue",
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
    slowVoice: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleSlowVoice: (Boolean) -> Unit,
    onPreviewVoice: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "2 OF 3", onBack = onBack)

            Spacer(Modifier.height(34.dp))

            Text(
                text = "Choose your voice",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Light,
                ),
                color = tokens.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Kura speaks your reminders and pill checks aloud — completely offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
            )

            Spacer(Modifier.height(28.dp))

            Text(
                text = "LANGUAGE",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
            )
            Spacer(Modifier.height(12.dp))
            SingleSelectChipRow(
                options = AppLanguage.entries.map { it.nativeLabel },
                selected = selectedLanguage.nativeLabel,
                onSelect = { chosen ->
                    val lang = AppLanguage.entries.firstOrNull { it.nativeLabel == chosen } ?: AppLanguage.ENGLISH
                    onSelectLanguage(lang)
                },
            )

            Spacer(Modifier.height(26.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Slower, clearer speech",
                        style = MaterialTheme.typography.bodyLarge,
                        color = tokens.textPrimary,
                    )
                    Text(
                        text = "Easier to follow for seniors",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted,
                    )
                }
                Switch(
                    checked = slowVoice,
                    onCheckedChange = onToggleSlowVoice,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = Color.White,
                        uncheckedThumbColor = tokens.textSecondary,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                    ),
                )
            }

            Spacer(Modifier.height(24.dp))

            HairlinePillButton(
                text = "Preview voice",
                icon = AppIcons.Volume,
                onClick = onPreviewVoice,
                modifier = Modifier.align(Alignment.Start),
            )

            Spacer(Modifier.weight(1f))

            PrimaryWhitePillButton(
                text = "Continue",
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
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
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            OnboardingStepTopBar(stepLabel = "3 OF 3", onBack = onBack)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 24.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Your Medical ID",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Light,
                        ),
                        color = tokens.textPrimary,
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
                text = "Enter Kura",
                onClick = onFinish,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            ) {
                Text(
                    text = "Skip for now",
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
