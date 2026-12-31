package com.medassist.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.TimeUnit
import com.medassist.app.ui.AmbientAuraBackground
import com.medassist.app.ui.AppIcon
import com.medassist.app.ui.AppIcons
import com.medassist.app.ui.AuraMood
import com.medassist.app.ui.BottleExtractedSummaryScreen
import com.medassist.app.ui.EnrollmentCoachState
import com.medassist.app.ui.EnrollmentSegmentBar
import com.medassist.app.ui.GuidedPillMotionGlyph
import com.medassist.app.ui.HairlinePillButton
import com.medassist.app.ui.HealthProfileEditorScreen
import com.medassist.app.ui.LiveCameraMode
import com.medassist.app.ui.LiveCameraScreen
import com.medassist.app.ui.MainTab
import com.medassist.app.ui.MedAssistStrings
import com.medassist.app.ui.MiniPillModelBadge
import com.medassist.app.ui.MinimalBusyStrip
import com.medassist.app.ui.MinimalNoticeLine
import com.medassist.app.ui.MinimalUnderlineField
import com.medassist.app.ui.MultiSelectChipRow
import com.medassist.app.ui.NotificationsFeedScreen
import com.medassist.app.ui.ObsidianCenterCameraDock
import com.medassist.app.ui.ObsidianTimePickerDialog
import com.medassist.app.ui.PhotoGuideScreen
import com.medassist.app.ui.PillAppearance
import com.medassist.app.ui.PillPhotoImage
import com.medassist.app.ui.PillStyleStudioScreen
import com.medassist.app.ui.PillsTabScreen
import com.medassist.app.ui.PrescriptionImportScreen
import com.medassist.app.ui.PreviewSampleData
import com.medassist.app.ui.PrimaryWhitePillButton
import com.medassist.app.ui.ProfileTabScreen
import com.medassist.app.ui.RoutineTabScreen
import com.medassist.app.ui.SettingsScreen
import com.medassist.app.ui.SingleSelectChipRow
import com.medassist.app.ui.SlimConfidenceBar
import com.medassist.app.ui.TodayTabScreen
import com.medassist.app.ui.WelcomeOnboardingFlow
import com.medassist.app.ui.theme.MedAssistTheme
import com.medassist.app.ui.theme.MedAssistThemeTokens
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_PILL_PHOTOS = 5
private const val RECOMMENDED_PILL_PHOTOS = 3

private val PILL_TYPES = listOf("Tablet", "Capsule", "Caplet", "Softgel", "Liquid", "Drops", "Inhaler", "Sachet")
private val PILL_SHAPES = listOf("Round", "Oval", "Oblong", "Square", "Diamond")
private val PILL_COLORS = listOf("White", "Cream", "Yellow", "Orange", "Red", "Pink", "Blue", "Green", "Brown", "Purple", "Gray", "Two-tone")
private val QUANTITY_OPTIONS = listOf("½", "1", "2", "3", "4")

data class ReminderCameraLaunchRequest(
    val id: Long,
    val expectedMedIds: List<String>,
    val slotId: String,
)

class MainActivity : ComponentActivity() {
    private val reminderLaunchRequest = mutableStateOf<ReminderCameraLaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleReminderIntent(intent)
        val initialIsLight = AppStore.loadProfile(this).displayMode == AppDisplayMode.DAYLIGHT_LIGHT
        val initialBarStyle = if (initialIsLight) {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle,
        )
        setContent {
            MedAssistApp(
                reminderLaunchRequest = reminderLaunchRequest.value,
                onConsumeReminderLaunch = { reminderLaunchRequest.value = null },
                onDisplayModeChanged = { mode ->
                    val isLight = mode == AppDisplayMode.DAYLIGHT_LIGHT
                    val barStyle = if (isLight) {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ReminderScheduler.EXTRA_OPEN_CHECK_CAMERA, false) == true) {
            val medIds = intent.getStringExtra(ReminderScheduler.EXTRA_EXPECTED_MED_IDS)
                .orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val slotId = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT_ID).orEmpty()
            reminderLaunchRequest.value = ReminderCameraLaunchRequest(
                id = System.currentTimeMillis(),
                expectedMedIds = medIds,
                slotId = slotId,
            )
            intent.removeExtra(ReminderScheduler.EXTRA_OPEN_CHECK_CAMERA)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MedAssistApp(
    reminderLaunchRequest: ReminderCameraLaunchRequest? = null,
    onConsumeReminderLaunch: () -> Unit = {},
    onDisplayModeChanged: (AppDisplayMode) -> Unit = {},
) {
    val context = LocalContext.current
    var profile by remember { mutableStateOf(AppStore.loadProfile(context)) }

    LaunchedEffect(profile.displayMode) {
        onDisplayModeChanged(profile.displayMode)
    }

    MedAssistTheme(
        displayMode = profile.displayMode,
        textSize = profile.textSize,
        uiLanguage = profile.uiLanguage,
    ) {
        MedAssistAppContent(
            profile = profile,
            onProfileStateChange = { profile = it },
            reminderLaunchRequest = reminderLaunchRequest,
            onConsumeReminderLaunch = onConsumeReminderLaunch,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MedAssistAppContent(
    profile: UserProfile,
    onProfileStateChange: (UserProfile) -> Unit,
    reminderLaunchRequest: ReminderCameraLaunchRequest? = null,
    onConsumeReminderLaunch: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var medicines by remember { mutableStateOf(AppStore.loadMedicines(context)) }
    var routineSlots by remember { mutableStateOf(AppStore.loadRoutineSlots(context)) }
    var remindersEnabled by remember { mutableStateOf(AppStore.loadRemindersEnabled(context)) }
    var alarmStyleEnabled by remember { mutableStateOf(AppStore.loadAlarmStyleEnabled(context)) }
    var takenToday by remember { mutableStateOf(AppStore.loadTakenToday(context)) }
    var doseHistory by remember { mutableStateOf(AppStore.loadDoseHistory(context)) }
    var showOnboarding by rememberSaveable { mutableStateOf(!AppStore.loadOnboardingCompleted(context)) }

    var activeTabName by rememberSaveable { mutableStateOf(MainTab.TODAY.name) }
    val activeTab = remember(activeTabName) {
        MainTab.entries.firstOrNull { it.name == activeTabName } ?: MainTab.TODAY
    }
    var overlayScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingMedicineId by rememberSaveable { mutableStateOf<String?>(null) }
    var todaySlotFilter by rememberSaveable { mutableStateOf("All") }
    var showAddSheet by remember { mutableStateOf(false) }

    var capturedLabelPhotoPath by rememberSaveable { mutableStateOf("") }
    var capturedPackBarcode by rememberSaveable { mutableStateOf("") }
    var labelCaptureTarget by rememberSaveable { mutableStateOf("summary") }
    var draftPillPhoto by remember { mutableStateOf<PillPhoto?>(null) }
    var draftPillColor by rememberSaveable { mutableStateOf("") }
    var draftPillShape by rememberSaveable { mutableStateOf("") }
    var prescriptionPhotoPath by rememberSaveable { mutableStateOf("") }
    var prescriptionRawText by rememberSaveable { mutableStateOf("") }
    var prescriptionParsedItems by remember { mutableStateOf<List<ParsedLabel>>(emptyList()) }

    // Embedded Live CameraX state (replaces jumping out to stock Android camera).
    var activeCameraAction by rememberSaveable { mutableStateOf("check_pill") }
    var cameraReturnScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var enrollCameraProcessing by remember { mutableStateOf(false) }
    var enrollCameraFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var expectedCheckMedIdsRaw by rememberSaveable { mutableStateOf("") }
    var expectedCheckSlotId by rememberSaveable { mutableStateOf("") }
    val expectedCheckMedIds = remember(expectedCheckMedIdsRaw) {
        expectedCheckMedIdsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    var busyMessage by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var infoBanner by remember { mutableStateOf<String?>(null) }
    var recognizedText by rememberSaveable { mutableStateOf("") }
    var labelScanNonce by rememberSaveable { mutableStateOf(0) }
    var checkResult by remember { mutableStateOf<PillCheckResult?>(null) }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS }
    }
    DisposableEffect(tts) {
        onDispose { tts.shutdown() }
    }
    // Reload takenToday & doseHistory and re-sync exact alarms on ON_RESUME (e.g. after granting
    // Exact Alarm permission in Android Settings or crossing midnight).
    DisposableEffect(lifecycleOwner, medicines, routineSlots, remindersEnabled, profile.language) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                takenToday = AppStore.loadTakenToday(context)
                doseHistory = AppStore.loadDoseHistory(context)
                ReminderScheduler.syncAlarms(context, medicines, routineSlots, remindersEnabled, profile.language)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun setTtsLocaleSafe(locale: java.util.Locale) {
        val result = tts.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(java.util.Locale.ENGLISH)
        }
    }

    /**
     * Merges background-recomputed PillPhoto features into the live medicines list without
     * overwriting concurrent user edits, additions, or deletions.
     */
    fun mergeUpgradedPillPhotos(live: List<Medicine>, upgraded: List<Medicine>): List<Medicine> {
        val upgradedPhotosByMedId = upgraded.associate { med ->
            med.id to med.pillPhotos.associateBy { it.filePath }
        }
        return live.map { liveMed ->
            val upgradedByPath = upgradedPhotosByMedId[liveMed.id] ?: return@map liveMed
            var changed = false
            val mergedPhotos = liveMed.pillPhotos.map { photo ->
                val newer = upgradedByPath[photo.filePath]
                if (newer != null && newer.featureVersion > photo.featureVersion) {
                    changed = true
                    newer
                } else {
                    photo
                }
            }
            if (changed) liveMed.copy(pillPhotos = mergedPhotos) else liveMed
        }
    }

    LaunchedEffect(ttsReady, profile.language, profile.slowVoice) {
        if (ttsReady) {
            setTtsLocaleSafe(profile.language.locale)
            tts.setSpeechRate(if (profile.slowVoice) 0.82f else 1.0f)
        }
    }
    LaunchedEffect(Unit) {
        val initialSnapshot = medicines
        val upgraded = withContext(Dispatchers.Default) {
            DrugCatalog.warmUp(context)
            OnnxPillSegmenter.warmUp(context)
            OnnxPillEmbedder.warmUp(context)
            OnnxImprintRecognizer.warmUp(context)
            PillMatcher.upgradeLegacyFeaturesIfNeeded(context, initialSnapshot)
        }
        if (upgraded != null) {
            val merged = mergeUpgradedPillPhotos(medicines, upgraded)
            medicines = merged
            AppStore.saveMedicinesAsync(context, merged)
        }
        ReminderScheduler.syncAlarms(context, medicines, routineSlots, remindersEnabled, profile.language)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            ReminderScheduler.syncAlarms(context, medicines, routineSlots, remindersEnabled)
        }
    }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun speak(text: String, customProfile: UserProfile = profile, forceSpeak: Boolean = false) {
        if (!forceSpeak && !customProfile.voiceEnabled) return
        if (ttsReady && text.isNotBlank()) {
            setTtsLocaleSafe(customProfile.language.locale)
            tts.setSpeechRate(if (customProfile.slowVoice) 0.82f else 1.0f)
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, customProfile.voiceVolume.coerceIn(0.2f, 1.0f))
            }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "medassist-${System.currentTimeMillis()}")
        }
    }

    fun updateMedicines(updated: List<Medicine>) {
        medicines = updated
        AppStore.saveMedicinesAsync(context, updated)
        ReminderScheduler.syncAlarms(context, updated, routineSlots, remindersEnabled, profile.language)
    }

    fun deleteMedicine(medicine: Medicine) {
        medicine.pillPhotos.forEach { File(it.filePath).delete() }
        if (medicine.labelPhotoPath.isNotBlank()) File(medicine.labelPhotoPath).delete()
        File(context.filesDir, "pill-photos/${medicine.id}").deleteRecursively()
        updateMedicines(medicines.filterNot { it.id == medicine.id })
        if (selectedMedicineId == medicine.id) selectedMedicineId = null
        if (editingMedicineId == medicine.id) editingMedicineId = null
        if (overlayScreen == "enroll" || overlayScreen == "review") overlayScreen = null
        error = null
        infoBanner = "Removed ${medicine.name}."
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        speak("Removed ${medicine.name}.")
    }

    fun updateProfile(updated: UserProfile) {
        val langChanged = updated.language != profile.language
        onProfileStateChange(updated)
        AppStore.saveProfile(context, updated)
        if (langChanged) {
            ReminderScheduler.syncAlarms(context, medicines, routineSlots, remindersEnabled, updated.language)
        }
    }

    fun updateRoutineSlots(updated: List<RoutineSlot>) {
        routineSlots = updated
        AppStore.saveRoutineSlots(context, updated)
        ReminderScheduler.syncAlarms(context, medicines, updated, remindersEnabled, profile.language)
    }

    fun updateRemindersEnabled(enabled: Boolean) {
        remindersEnabled = enabled
        AppStore.saveRemindersEnabled(context, enabled)
        if (enabled) requestNotificationsIfNeeded()
        ReminderScheduler.syncAlarms(context, medicines, routineSlots, enabled, profile.language)
    }

    fun clearDraftCaptures(deleteUnusedFiles: Boolean) {
        if (deleteUnusedFiles) {
            if (capturedLabelPhotoPath.isNotBlank() &&
                medicines.none { it.labelPhotoPath == capturedLabelPhotoPath }
            ) {
                File(capturedLabelPhotoPath).delete()
            }
            draftPillPhoto?.filePath?.let { path ->
                if (medicines.none { med -> med.pillPhotos.any { it.filePath == path } }) {
                    File(path).delete()
                }
            }
        }
        capturedLabelPhotoPath = ""
        capturedPackBarcode = ""
        recognizedText = ""
        draftPillPhoto = null
        draftPillColor = ""
        draftPillShape = ""
    }

    BackHandler(enabled = overlayScreen != null || activeTab != MainTab.TODAY) {
        error = null
        infoBanner = null
        when (overlayScreen) {
            "live_camera" -> {
                overlayScreen = cameraReturnScreen
                expectedCheckMedIdsRaw = ""
                expectedCheckSlotId = ""
            }
            "prescription_import" -> {
                if (prescriptionPhotoPath.isNotBlank()) File(prescriptionPhotoPath).delete()
                prescriptionPhotoPath = ""
                prescriptionRawText = ""
                prescriptionParsedItems = emptyList()
                overlayScreen = null
            }
            "guide_bottle" -> {
                clearDraftCaptures(deleteUnusedFiles = true)
                overlayScreen = null
            }
            "bottle_summary" -> {
                overlayScreen = "guide_bottle"
            }
            "guide_pill" -> {
                overlayScreen = if (capturedLabelPhotoPath.isNotBlank()) "bottle_summary" else "guide_bottle"
            }
            "review" -> {
                if (editingMedicineId != null) {
                    clearDraftCaptures(deleteUnusedFiles = true)
                    editingMedicineId = null
                    overlayScreen = "enroll"
                } else {
                    clearDraftCaptures(deleteUnusedFiles = true)
                    overlayScreen = null
                }
            }
            "checking" -> Unit
            "check_result" -> {
                checkResult?.queryPhotoPath?.let { File(it).delete() }
                checkResult = null
                overlayScreen = null
            }
            "enroll", "settings", "health_info", "announcements" -> overlayScreen = null
            null -> activeTabName = MainTab.TODAY.name
        }
    }

    // 1. Process captured bottle/blister-pack photo:
    //    - Extracts product barcode (EAN-13/UPC/DataMatrix) on-device if visible on box or blister back.
    //    - Runs ML Kit OCR on the original photo first; runs glare-reduced CLAHE pass ONLY as a fallback
    //      when glare > 0.12 or first-pass text is sparse (zero regression on clean matte clinic labels).
    fun processCapturedLabelPhoto(
        file: File,
        liveFallbackText: String,
        liveFallbackBarcode: String = "",
    ) {
        val path = file.absolutePath
        val targetRoute = labelCaptureTarget
        busyMessage = "Reading label & barcode..."
        error = null
        infoBanner = null
        val previousTempPhoto = capturedLabelPhotoPath
        capturedLabelPhotoPath = path
        if (previousTempPhoto.isNotBlank() &&
            previousTempPhoto != path &&
            medicines.none { it.labelPhotoPath == previousTempPhoto }
        ) {
            File(previousTempPhoto).delete()
        }
        val nextScreen = if (targetRoute == "summary") "bottle_summary" else "review"
        overlayScreen = nextScreen
        val useChineseOcr = profile.chineseOcrEnabled

        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val bitmap = PillMatcher.loadOrientedBitmap(file, maxDimension = 1440)
                    ?: return@withContext null
                try {
                    val quality = PillMatcher.assessQuality(bitmap)
                    val origInput = InputImage.fromBitmap(bitmap, 0)

                    val barcodeScanner = PackScannerHelper.createBarcodeScanner()
                    val detectedBarcode = try {
                        val codes = Tasks.await(barcodeScanner.process(origInput), 1500L, TimeUnit.MILLISECONDS)
                        PackScannerHelper.extractProductBarcode(codes)
                    } catch (_: Throwable) {
                        ""
                    } finally {
                        try {
                            barcodeScanner.close()
                        } catch (_: Throwable) {
                        }
                    }

                    val recognizer = OcrRecognizerFactory.create(useChineseOcr)
                    val mergedText = try {
                        val origText = try {
                            val r = Tasks.await(recognizer.process(origInput), 4000L, TimeUnit.MILLISECONDS)
                            r.textBlocks.flatMap { it.lines }.joinToString("\n") { it.text.trim() }.ifBlank { r.text }
                        } catch (_: Throwable) {
                            ""
                        }
                        val parsedOrig = LabelParser.parse(origText)
                        val needsGlareFallback = quality.glareRatio > 0.12f ||
                            origText.length < 24 ||
                            (parsedOrig.dose.isBlank() && parsedOrig.nameLowConfidence)
                        if (needsGlareFallback) {
                            val enhancedBmp = PackScannerHelper.enhanceFoilForOcr(bitmap)
                            val enhText = try {
                                val r2 = Tasks.await(
                                    recognizer.process(InputImage.fromBitmap(enhancedBmp, 0)),
                                    4000L,
                                    TimeUnit.MILLISECONDS,
                                )
                                r2.textBlocks.flatMap { it.lines }.joinToString("\n") { it.text.trim() }.ifBlank { r2.text }
                            } catch (_: Throwable) {
                                ""
                            } finally {
                                if (enhancedBmp !== bitmap && !enhancedBmp.isRecycled) enhancedBmp.recycle()
                            }
                            PackScannerHelper.mergeOcrPassTexts(origText, enhText)
                        } else {
                            origText
                        }
                    } finally {
                        try {
                            recognizer.close()
                        } catch (_: Throwable) {
                        }
                    }
                    val effectiveBarcode = detectedBarcode.ifBlank { liveFallbackBarcode }
                    val gs1ExpiryLine = PackScannerHelper.parseGs1PharmaBarcode(effectiveBarcode)
                        ?.takeIf { it.expiryDisplay.isNotBlank() }
                        ?.let { "EXP ${it.expiryDisplay}" }
                        .orEmpty()
                    val textWithGs1Expiry = if (gs1ExpiryLine.isNotBlank() && !mergedText.contains(gs1ExpiryLine, ignoreCase = true)) {
                        listOf(mergedText.ifBlank { liveFallbackText }, gs1ExpiryLine)
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                    } else {
                        mergedText.ifBlank { liveFallbackText }
                    }
                    val normalizedCode = PackScannerHelper.normalizeProductBarcode(effectiveBarcode)
                    Triple(textWithGs1Expiry, normalizedCode, quality)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }

            busyMessage = null
            if (outcome == null) {
                if (liveFallbackText.isNotBlank()) {
                    recognizedText = liveFallbackText
                    labelScanNonce += 1
                } else {
                    error = "Could not open this photo. Please try again."
                }
                if (liveFallbackBarcode.isNotBlank()) {
                    capturedPackBarcode = liveFallbackBarcode
                }
                return@launch
            }
            val (structuredText, finalBarcode, _) = outcome
            recognizedText = structuredText
            labelScanNonce += 1
            if (finalBarcode.isNotBlank()) {
                capturedPackBarcode = finalBarcode
                infoBanner = "Barcode linked ($finalBarcode) for instant blister/box checks."
            }
            if (structuredText.isBlank()) {
                error = "No text detected. Enter details on the next screen or retake the photo."
            }
        }
    }

    // 1b. Process Step 2 draft pill photo (MobileNetV3 + CIE Lab color + PCA shape + quality gate).
    fun processCapturedDraftPillPhoto(file: File) {
        val path = file.absolutePath
        busyMessage = "Analyzing pill shape & color..."
        error = null
        infoBanner = null
        overlayScreen = "review"
        val allMeds = medicines
        scope.launch {
            val extracted = withContext(Dispatchers.Default) {
                PillMatcher.extractFromFile(context, file)
            }
            busyMessage = null
            if (extracted == null) {
                file.delete()
                error = "Could not analyze this pill photo. Please try again."
                return@launch
            }
            val qualityCheck = PillMatcher.checkEnrollmentConsistency(
                extracted = extracted,
                targetMedicine = null,
                allMedicines = allMeds,
            )
            if (!qualityCheck.accepted) {
                file.delete()
                error = qualityCheck.rejectionReason
                qualityCheck.rejectionReason?.let { speak(it) }
                return@launch
            }
            val previousDraft = draftPillPhoto?.filePath
            if (!previousDraft.isNullOrBlank() &&
                previousDraft != path &&
                medicines.none { med -> med.pillPhotos.any { it.filePath == previousDraft } }
            ) {
                File(previousDraft).delete()
            }
            draftPillPhoto = extracted.pillPhoto
            draftPillColor = extracted.detectedColor
            draftPillShape = extracted.detectedShape
            qualityCheck.warning?.let { error = it }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // 2. Process newly enrolled pill angle for the selected medicine (with continuous in-camera guided coach).
    fun processCapturedEnrollPillPhoto(file: File) {
        val medId = selectedMedicineId
        val stayInCamera = overlayScreen == "live_camera" && activeCameraAction == "enroll_pill"
        if (!stayInCamera) {
            overlayScreen = "enroll"
        }
        if (medId == null) {
            file.delete()
            return
        }
        if (stayInCamera) {
            enrollCameraProcessing = true
            enrollCameraFeedback = null
        } else {
            busyMessage = "Learning pill features..."
        }
        error = null
        infoBanner = null
        val allMeds = medicines
        scope.launch {
            val extracted = withContext(Dispatchers.Default) {
                PillMatcher.extractFromFile(context, file)
            }
            busyMessage = null
            enrollCameraProcessing = false
            if (extracted == null) {
                file.delete()
                val msg = VoicePhrases.couldNotReadPhoto(profile.language)
                if (stayInCamera) {
                    enrollCameraFeedback = msg to true
                } else {
                    error = msg
                }
                speak(msg)
                return@launch
            }

            val target = medicines.firstOrNull { it.id == medId }
            if (target == null) {
                file.delete()
                return@launch
            }

            val consistency = PillMatcher.checkEnrollmentConsistency(
                extracted = extracted,
                targetMedicine = target,
                allMedicines = allMeds,
            )
            if (!consistency.accepted) {
                file.delete()
                val reason = consistency.rejectionReason ?: VoicePhrases.couldNotReadPhoto(profile.language)
                if (stayInCamera) {
                    enrollCameraFeedback = reason to true
                } else {
                    error = reason
                }
                speak(reason)
                return@launch
            }

            val updatedMed = target.copy(pillPhotos = target.pillPhotos + extracted.pillPhoto)
            updateMedicines(medicines.map { if (it.id == medId) updatedMed else it })
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)

            val count = updatedMed.pillPhotos.size
            val warningText = consistency.warning ?: extracted.quality.warnings.firstOrNull()
            val spokenNote = VoicePhrases.enrollmentPhotoSaved(profile.language, count, MAX_PILL_PHOTOS, updatedMed.name)
            val uiNote = if (warningText != null) "$spokenNote ($warningText)" else spokenNote
            infoBanner = uiNote
            speak(spokenNote)

            if (stayInCamera) {
                if (count >= MAX_PILL_PHOTOS) {
                    enrollCameraFeedback = null
                    overlayScreen = "enroll"
                } else {
                    enrollCameraFeedback = (warningText ?: spokenNote) to false
                }
            }
        }
    }

    // 3. Process high-res check pill photo fused with live multi-frame EMA burst features.
    fun processCapturedCheckPillPhoto(
        file: File,
        liveBurstEma: PillMatcher.LiveFeatureAccumulator? = null,
    ) {
        busyMessage = "Checking pill on device..."
        error = null
        infoBanner = null
        overlayScreen = "checking"
        val currentMedicines = medicines
        val expectedIds = expectedCheckMedIds.toSet()
        val lang = profile.language
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                PillMatcher.matchQuery(
                    context = context,
                    queryFile = file,
                    medicines = currentMedicines,
                    expectedMedicineIds = expectedIds,
                    language = lang,
                    liveBurstEma = liveBurstEma,
                )
            }
            busyMessage = null
            if (result == null) {
                file.delete()
                overlayScreen = null
                error = VoicePhrases.couldNotReadPhoto(profile.language)
                speak(error!!)
                return@launch
            }
            result.updatedMedicines?.let { cached ->
                updateMedicines(mergeUpgradedPillPhotos(medicines, cached))
            }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            checkResult = result
            overlayScreen = "check_result"
            speak(result.spokenSummary)
        }
    }

    // 3b. Process doctor's prescription photo -> multi-medicine import review.
    fun processCapturedPrescriptionPhoto(file: File, liveFallbackText: String) {
        if (prescriptionPhotoPath.isNotBlank() && prescriptionPhotoPath != file.absolutePath) {
            File(prescriptionPhotoPath).delete()
        }
        prescriptionPhotoPath = file.absolutePath
        busyMessage = "Reading doctor's prescription..."
        error = null
        infoBanner = null
        overlayScreen = "prescription_import"
        try {
            val image = InputImage.fromFilePath(context, Uri.fromFile(file))
            val recognizer = OcrRecognizerFactory.create(profile.chineseOcrEnabled)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    val structuredText = result.textBlocks
                        .flatMap { it.lines }
                        .joinToString("\n") { it.text.trim() }
                        .ifBlank { result.text }
                        .ifBlank { liveFallbackText }
                    prescriptionRawText = structuredText
                    prescriptionParsedItems = LabelParser.parsePrescription(structuredText)
                    if (prescriptionParsedItems.isEmpty()) {
                        error = "No medicines detected. Hold the prescription flat in bright light and retake."
                    }
                }
                .addOnFailureListener {
                    if (liveFallbackText.isNotBlank()) {
                        prescriptionRawText = liveFallbackText
                        prescriptionParsedItems = LabelParser.parsePrescription(liveFallbackText)
                    } else {
                        error = "Could not read this prescription. Please retake."
                    }
                }
                .addOnCompleteListener {
                    busyMessage = null
                    recognizer.close()
                }
        } catch (_: Exception) {
            busyMessage = null
            error = "Could not open this photo. Please try again."
        }
    }

    // 3c. Process bottle/blister-pack verification photo:
    //     1) Deterministic EAN-13/UPC/DataMatrix barcode match first (<15ms, 100% exact).
    //     2) Original-photo OCR match (zero regression on matte clinic labels).
    //     3) Fallback-only CLAHE foil glare-reduction pass if step 2 didn't cleanly match.
    fun processCapturedCheckBottlePhoto(
        file: File,
        liveFallbackText: String,
        liveFallbackBarcode: String = "",
    ) {
        busyMessage = "Verifying pack barcode & label..."
        error = null
        infoBanner = null
        overlayScreen = "checking"
        val currentMedicines = medicines
        val expectedIds = expectedCheckMedIds.toSet()
        val lang = profile.language
        val useChineseOcr = profile.chineseOcrEnabled

        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val bitmap = PillMatcher.loadOrientedBitmap(file, maxDimension = 1440)
                    ?: return@withContext null
                try {
                    val quality = PillMatcher.assessQuality(bitmap)
                    val origInput = InputImage.fromBitmap(bitmap, 0)

                    // Step 1: Deterministic product barcode check first
                    val barcodeScanner = PackScannerHelper.createBarcodeScanner()
                    val detectedBarcode = try {
                        val codes = Tasks.await(barcodeScanner.process(origInput), 1500L, TimeUnit.MILLISECONDS)
                        PackScannerHelper.extractProductBarcode(codes)
                    } catch (_: Throwable) {
                        ""
                    } finally {
                        try {
                            barcodeScanner.close()
                        } catch (_: Throwable) {
                        }
                    }
                    val effectiveBarcode = detectedBarcode.ifBlank { liveFallbackBarcode }
                    val barcodeMatch = LabelParser.matchPackBarcode(
                        rawBarcode = effectiveBarcode,
                        medicines = currentMedicines,
                        expectedMedicineIds = expectedIds,
                        language = lang,
                    )
                    if (barcodeMatch != null) {
                        return@withContext Triple(barcodeMatch, quality, effectiveBarcode)
                    }

                    // Step 2: Original photo OCR (zero regression on matte paper bottles)
                    val recognizer = OcrRecognizerFactory.create(useChineseOcr)
                    val finalMatch = try {
                        val origText = try {
                            val ocr = Tasks.await(recognizer.process(origInput), 4000L, TimeUnit.MILLISECONDS)
                            ocr.textBlocks
                                .flatMap { it.lines }
                                .joinToString("\n") { it.text.trim() }
                                .ifBlank { ocr.text }
                                .ifBlank { liveFallbackText }
                        } catch (_: Throwable) {
                            liveFallbackText
                        }
                        val firstMatch = LabelParser.matchBottleOcr(
                            rawOcrText = origText,
                            medicines = currentMedicines,
                            expectedMedicineIds = expectedIds,
                            language = lang,
                        )

                        // Step 3: Fallback-only glare-reduced foil OCR pass when shiny foil or missed match
                        if (firstMatch.status != MatchStatus.MATCH &&
                            (quality.glareRatio > 0.12f || origText.length < 24 || firstMatch.status == MatchStatus.NO_MATCH)
                        ) {
                            val enhancedBmp = PackScannerHelper.enhanceFoilForOcr(bitmap)
                            val enhText = try {
                                val ocr2 = Tasks.await(
                                    recognizer.process(InputImage.fromBitmap(enhancedBmp, 0)),
                                    4000L,
                                    TimeUnit.MILLISECONDS,
                                )
                                ocr2.textBlocks
                                    .flatMap { it.lines }
                                    .joinToString("\n") { it.text.trim() }
                                    .ifBlank { ocr2.text }
                            } catch (_: Throwable) {
                                ""
                            } finally {
                                if (enhancedBmp !== bitmap && !enhancedBmp.isRecycled) enhancedBmp.recycle()
                            }
                            val merged = PackScannerHelper.mergeOcrPassTexts(origText, enhText)
                            val secondMatch = LabelParser.matchBottleOcr(
                                rawOcrText = merged,
                                medicines = currentMedicines,
                                expectedMedicineIds = expectedIds,
                                language = lang,
                            )
                            val secondTop = secondMatch.candidates.firstOrNull()?.confidence ?: 0f
                            val firstTop = firstMatch.candidates.firstOrNull()?.confidence ?: 0f
                            if (secondMatch.status == MatchStatus.MATCH ||
                                secondMatch.status == MatchStatus.WRONG_MEDICINE ||
                                secondTop > firstTop
                            ) {
                                secondMatch
                            } else {
                                firstMatch
                            }
                        } else {
                            firstMatch
                        }
                    } finally {
                        try {
                            recognizer.close()
                        } catch (_: Throwable) {
                        }
                    }
                    Triple(finalMatch, quality, effectiveBarcode)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }

            busyMessage = null
            if (outcome == null) {
                overlayScreen = null
                file.delete()
                error = "Could not open this photo. Please try again."
                speak(error!!)
                return@launch
            }
            val (bottleMatch, quality, detectedBarcode) = outcome
            val recognizedPack = if (bottleMatch.status == MatchStatus.NO_MATCH) {
                LabelParser.identifyUnenrolledPack(
                    rawOcrText = bottleMatch.detectedText,
                    barcode = detectedBarcode,
                    savedMedicines = currentMedicines,
                    userAllergies = profile.allergies,
                    userConditions = profile.conditions,
                )
            } else {
                null
            }
            val spokenText = if (recognizedPack != null) {
                buildString {
                    recognizedPack.expiryWarning?.let {
                        append("$it ")
                    }
                    val p = recognizedPack.parsed
                    val displayName = if (p.brandName.isNotBlank()) "${p.brandName}, ${p.name}" else p.name
                    append("Not in your saved medicines, but the pack reads $displayName")
                    if (p.dose.isNotBlank()) append(", ${p.dose}")
                    append(".")
                    if (p.purpose.isNotBlank()) append(" Used for ${p.purpose}.")
                    recognizedPack.allergyConflict?.let {
                        append(" Allergy warning: conflicts with your $it allergy.")
                    }
                    recognizedPack.duplicateMedicineName?.let {
                        append(" Caution: shares an active ingredient with your saved $it.")
                    }
                }
            } else {
                bottleMatch.spokenSummary
            }
            val result = PillCheckResult(
                queryPhotoPath = file.absolutePath,
                status = bottleMatch.status,
                matchedMedicine = bottleMatch.matchedMedicine,
                margin = null,
                candidates = bottleMatch.candidates.map { c ->
                    PillCandidate(c.medicine, c.confidence, null, 0f, 0f, 0f)
                },
                quality = quality,
                cropped = false,
                usedNeuralModel = false,
                checkMethod = CheckMethod.BOTTLE_OCR,
                spokenSummary = spokenText,
                recognizedPack = recognizedPack,
                expiryWarning = bottleMatch.expiryWarning ?: recognizedPack?.expiryWarning,
            )
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            checkResult = result
            overlayScreen = "check_result"
            speak(result.spokenSummary)
        }
    }

    fun launchLabelCapture(keepEditingId: Boolean = false, target: String = "summary") {
        error = null
        infoBanner = null
        if (!keepEditingId) {
            editingMedicineId = null
        }
        labelCaptureTarget = target
        cameraReturnScreen = overlayScreen
        activeCameraAction = "label"
        overlayScreen = "live_camera"
    }

    fun startGuidedAddFlow() {
        clearDraftCaptures(deleteUnusedFiles = true)
        editingMedicineId = null
        error = null
        infoBanner = null
        // Show the visual photo guide for first-time setup; returning users go straight to camera!
        if (medicines.isEmpty()) {
            overlayScreen = "guide_bottle"
        } else {
            launchLabelCapture(keepEditingId = false, target = "summary")
        }
    }

    fun launchDraftPillCapture() {
        error = null
        infoBanner = null
        cameraReturnScreen = overlayScreen
        activeCameraAction = "draft_pill"
        overlayScreen = "live_camera"
    }

    fun launchEnrollPillCapture(medicine: Medicine) {
        if (medicine.pillPhotos.size >= MAX_PILL_PHOTOS) {
            error = "Maximum $MAX_PILL_PHOTOS photos saved. Remove one to retake."
            return
        }
        error = null
        infoBanner = null
        enrollCameraProcessing = false
        enrollCameraFeedback = null
        selectedMedicineId = medicine.id
        cameraReturnScreen = "enroll"
        activeCameraAction = "enroll_pill"
        overlayScreen = "live_camera"
        speak(VoicePhrases.enrollmentStepPrompt(profile.language, medicine.pillPhotos.size, medicine.name))
    }

    fun launchPrescriptionCapture() {
        error = null
        infoBanner = null
        cameraReturnScreen = null
        activeCameraAction = "prescription"
        overlayScreen = "live_camera"
    }

    fun launchCheckPillCapture(expectedMedIds: List<String> = emptyList(), slotId: String = "") {
        error = null
        infoBanner = null
        if (medicines.isEmpty()) {
            val msg = VoicePhrases.addMedicineFirst(profile.language)
            error = msg
            speak(msg)
            return
        }
        val hasEnrolledPills = medicines.any { it.pillPhotos.isNotEmpty() }
        expectedCheckMedIdsRaw = expectedMedIds.joinToString(",")
        expectedCheckSlotId = slotId
        cameraReturnScreen = null
        // Default to Pill mode when pill photos exist; seamlessly fall back to Bottle OCR mode otherwise!
        activeCameraAction = if (hasEnrolledPills) "check_pill" else "check_bottle"
        overlayScreen = "live_camera"
    }

    // Open live pill verification camera directly when user taps a medication reminder notification.
    LaunchedEffect(reminderLaunchRequest?.id) {
        val req = reminderLaunchRequest ?: return@LaunchedEffect
        MedicationAlarmService.stopAlarm(context)
        onConsumeReminderLaunch()
        if (!showOnboarding) {
            val resolvedIds = req.expectedMedIds.ifEmpty {
                if (req.slotId.isNotBlank()) {
                    medicines.filter { med ->
                        val slots = med.routineSlots.ifEmpty { DefaultRoutines.inferSlotsFromSchedule(med.schedule) }
                        slots.any { it.equals(req.slotId, ignoreCase = true) }
                    }.map { it.id }
                } else {
                    emptyList()
                }
            }
            launchCheckPillCapture(expectedMedIds = resolvedIds, slotId = req.slotId)
        }
    }

    if (showAddSheet) {
        val tokens = MedAssistThemeTokens.colors
        val strings = MedAssistStrings.current
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = tokens.dialogBg,
            contentColor = tokens.textPrimary,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = strings.addMedicineTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.textPrimary,
                )
                Text(
                    text = "Scan a single bottle & pill, import a doctor's prescription sheet with multiple medicines, or enter details manually.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                PrimaryWhitePillButton(
                    text = strings.guidedBottlePillScan,
                    onClick = {
                        showAddSheet = false
                        startGuidedAddFlow()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                HairlinePillButton(
                    text = strings.scanDoctorsPrescription,
                    icon = AppIcons.Scan,
                    onClick = {
                        showAddSheet = false
                        launchPrescriptionCapture()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                HairlinePillButton(
                    text = strings.enterDetailsManually,
                    onClick = {
                        showAddSheet = false
                        clearDraftCaptures(deleteUnusedFiles = true)
                        editingMedicineId = null
                        error = null
                        overlayScreen = "review"
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { showAddSheet = false },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Cancel", color = tokens.textMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    fun triggerTestReminderNow() {
        requestNotificationsIfNeeded()
        val items = DefaultRoutines.buildTodayReminders(medicines, routineSlots, takenToday)
        val next = DefaultRoutines.findNextReminder(items)
        val nextSet = if (next != null) {
            items.filter { !it.isTaken && it.slot.hour == next.slot.hour && it.slot.minute == next.slot.minute }
                .ifEmpty { listOf(next) }
        } else {
            emptyList()
        }
        val title = if (next != null) {
            "${next.slot.label} medicine · ${next.slot.formattedTime()}"
        } else {
            "Kura Medication Alarm"
        }
        val body = if (nextSet.isNotEmpty()) {
            val summary = nextSet.joinToString(", ") { item ->
                val detail = listOf(item.medicine.formattedQuantity(), item.medicine.dose)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                "${item.medicine.name} ($detail)"
            }
            "Time to take $summary."
        } else {
            "Time for your scheduled medicine. Open Kura to scan and verify your pill."
        }
        ReminderScheduler.triggerReminderAlert(
            context = context,
            title = title,
            body = body,
            expectedMedIds = nextSet.map { it.medicine.id },
            slotId = next?.slot?.id.orEmpty(),
        )
        if (!alarmStyleEnabled) {
            speak("${GreetingHelper.localizedGreeting(profile)}. $body")
        }
    }

    if (showOnboarding) {
        WelcomeOnboardingFlow(
            initialProfile = profile,
            initialRemindersEnabled = remindersEnabled,
            initialAlarmStyleEnabled = alarmStyleEnabled,
            onPreviewVoice = { previewProfile ->
                speak(
                    GreetingHelper.localizedGreeting(previewProfile),
                    customProfile = previewProfile,
                    forceSpeak = true,
                )
            },
            onProfilePreviewChange = { previewProfile ->
                updateProfile(previewProfile)
            },
            onComplete = { completedProfile, chosenReminders, chosenAlarmStyle ->
                updateProfile(completedProfile)
                remindersEnabled = chosenReminders
                AppStore.saveRemindersEnabled(context, chosenReminders)
                alarmStyleEnabled = chosenAlarmStyle
                AppStore.saveAlarmStyleEnabled(context, chosenAlarmStyle)
                ReminderScheduler.syncAlarms(
                    context,
                    medicines,
                    routineSlots,
                    chosenReminders,
                    completedProfile.language,
                )
                AppStore.saveOnboardingCompleted(context, true)
                showOnboarding = false
                if (chosenReminders) {
                    requestNotificationsIfNeeded()
                }
                speak(GreetingHelper.localizedGreeting(completedProfile), customProfile = completedProfile)
            },
        )
        return
    }

    AnimatedContent(
        targetState = overlayScreen ?: "tabs",
        transitionSpec = {
            fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(160))
        },
        label = "root-navigation",
    ) { route ->
        when (route) {
            "live_camera" -> {
                val expectedMeds = expectedCheckMedIds.mapNotNull { id ->
                    medicines.firstOrNull { it.id == id }
                }
                val hasEnrolledPills = medicines.any { it.pillPhotos.isNotEmpty() }
                val cameraMode = when (activeCameraAction) {
                    "label" -> LiveCameraMode.BOTTLE_LABEL
                    "prescription" -> LiveCameraMode.PRESCRIPTION
                    "draft_pill", "enroll_pill" -> LiveCameraMode.PILL_CAPTURE
                    "check_bottle" -> LiveCameraMode.CHECK_BOTTLE
                    else -> LiveCameraMode.CHECK_PILL
                }
                val (camTitle, camSubtitle) = when (activeCameraAction) {
                    "label" -> "Scan bottle label" to "Frame turns green when medicine label is clear"
                    "prescription" -> "Scan prescription" to "Frame turns green when medicines are detected"
                    "draft_pill" -> "Photograph the pill" to "Place Front side (imprint) up — turns green when locked"
                    "enroll_pill" -> {
                        val med = medicines.firstOrNull { it.id == selectedMedicineId }
                        val medName = med?.name ?: "Pill"
                        val step = enrollmentStepGuide(med?.pillPhotos?.size ?: 0)
                        "Enroll $medName" to "${step.badge} · ${step.shortHint}"
                    }
                    "check_bottle" -> "Check pack or bottle" to "Point at bottle, box, or blister back — reads barcode & foil"
                    else -> "Check pill" to "Hover steadily until green — tap to confirm"
                }
                val activeEnrollMed = if (activeCameraAction == "enroll_pill") {
                    medicines.firstOrNull { it.id == selectedMedicineId }
                } else {
                    null
                }
                val enrollCoachState = activeEnrollMed?.let { med ->
                    val savedCount = med.pillPhotos.size
                    val step = enrollmentStepGuide(savedCount)
                    EnrollmentCoachState(
                        savedCount = savedCount,
                        maxCount = MAX_PILL_PHOTOS,
                        recommendedCount = RECOMMENDED_PILL_PHOTOS,
                        stepBadge = step.badge,
                        stepInstruction = step.instruction,
                        isFlipStep = savedCount == 2,
                        processing = enrollCameraProcessing,
                        feedbackText = enrollCameraFeedback?.first,
                        feedbackIsError = enrollCameraFeedback?.second == true,
                    )
                }
                LiveCameraScreen(
                    mode = cameraMode,
                    title = camTitle,
                    subtitle = camSubtitle,
                    medicines = medicines,
                    expectedMedicines = expectedMeds,
                    language = profile.language,
                    chineseOcrEnabled = profile.chineseOcrEnabled,
                    canCheckByPill = hasEnrolledPills,
                    enrollmentCoach = enrollCoachState,
                    onFinishEnrollment = if (activeCameraAction == "enroll_pill") {
                        {
                            enrollCameraProcessing = false
                            enrollCameraFeedback = null
                            overlayScreen = "enroll"
                        }
                    } else {
                        null
                    },
                    onSwitchCheckMode = if (activeCameraAction == "check_pill" || activeCameraAction == "check_bottle") {
                        { nextMode ->
                            activeCameraAction = if (nextMode == LiveCameraMode.CHECK_BOTTLE) {
                                "check_bottle"
                            } else {
                                "check_pill"
                            }
                        }
                    } else {
                        null
                    },
                    createOutputFile = {
                        when (activeCameraAction) {
                            "label" -> createPhotoFile(context, "label-photos", "label-", persistent = true)
                            "prescription" -> createPhotoFile(context, "label-photos", "rx-", persistent = false)
                            "draft_pill" -> createPhotoFile(context, "pill-photos/draft", "pill-", persistent = true)
                            "enroll_pill" -> createPhotoFile(
                                context,
                                "pill-photos/${selectedMedicineId ?: "misc"}",
                                "pill-",
                                persistent = true,
                            )
                            else -> createPhotoFile(context, "pill-checks", "check-", persistent = false)
                        }
                    },
                    onSpeakCue = { cue -> speak(cue) },
                    onPhotoCaptured = { file, liveOcr, liveBarcode, liveBurst ->
                        when (activeCameraAction) {
                            "label" -> processCapturedLabelPhoto(file, liveOcr, liveBarcode)
                            "prescription" -> processCapturedPrescriptionPhoto(file, liveOcr)
                            "draft_pill" -> processCapturedDraftPillPhoto(file)
                            "enroll_pill" -> processCapturedEnrollPillPhoto(file)
                            "check_bottle" -> processCapturedCheckBottlePhoto(file, liveOcr, liveBarcode)
                            else -> processCapturedCheckPillPhoto(file, liveBurst)
                        }
                    },
                    onBack = {
                        enrollCameraProcessing = false
                        enrollCameraFeedback = null
                        overlayScreen = cameraReturnScreen
                        expectedCheckMedIdsRaw = ""
                        expectedCheckSlotId = ""
                    },
                )
            }

            "prescription_import" -> {
                PrescriptionImportScreen(
                    prescriptionPhotoPath = prescriptionPhotoPath,
                    parsedItems = prescriptionParsedItems,
                    defaultSlots = routineSlots,
                    existingMedicines = medicines,
                    userAllergies = profile.allergies,
                    userConditions = profile.conditions,
                    rawText = prescriptionRawText,
                    busyMessage = busyMessage,
                    error = error,
                    onRetakePrescription = { launchPrescriptionCapture() },
                    onSaveAll = { chosenDrafts ->
                        val baseId = System.currentTimeMillis()
                        val newMeds = chosenDrafts.mapIndexed { idx, item ->
                            Medicine(
                                id = "${baseId + idx}",
                                name = item.name.trim(),
                                brandName = item.brandName.trim(),
                                purpose = item.purpose.trim(),
                                dose = item.dose.trim(),
                                pillType = item.pillType,
                                quantityPerDose = item.quantityPerDose.ifBlank { "1" },
                                schedule = item.schedule.trim(),
                                routineSlots = item.reminderTimes.map { it.label }.distinct(),
                                reminderTimes = item.reminderTimes,
                                labelText = prescriptionRawText,
                            )
                        }
                        updateMedicines(medicines + newMeds)
                        if (prescriptionPhotoPath.isNotBlank()) File(prescriptionPhotoPath).delete()
                        prescriptionPhotoPath = ""
                        prescriptionRawText = ""
                        prescriptionParsedItems = emptyList()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        infoBanner = "Saved ${newMeds.size} medicine${if (newMeds.size == 1) "" else "s"} — Bottle check is ready now. Tap any medicine to add pill photos."
                        overlayScreen = null
                        activeTabName = MainTab.PILLS.name
                        speak("Saved ${newMeds.size} medicines from your prescription.")
                    },
                    onBack = {
                        if (prescriptionPhotoPath.isNotBlank()) File(prescriptionPhotoPath).delete()
                        prescriptionPhotoPath = ""
                        prescriptionRawText = ""
                        prescriptionParsedItems = emptyList()
                        overlayScreen = null
                    },
                )
            }

            "guide_bottle" -> {
                PhotoGuideScreen(
                    stepLabel = "Step 1 of 2 · Bottle label",
                    title = "Photograph the bottle",
                    subtitle = "We'll extract the medicine name, dose, and bottle instructions automatically.",
                    centerIcon = AppIcons.Scan,
                    tips = listOf(
                        AppIcons.Frame to "Keep the entire pharmacy label flat and inside frame",
                        AppIcons.Sun to "Use bright, even lighting and avoid glossy glare",
                        AppIcons.Scan to "Hold steady so the printed text looks sharp",
                    ),
                    primaryButtonText = "Take bottle photo",
                    skipButtonText = "Enter details manually",
                    mood = AuraMood.AFTERNOON,
                    onTakePhoto = { launchLabelCapture(keepEditingId = false, target = "summary") },
                    onSkip = {
                        clearDraftCaptures(deleteUnusedFiles = true)
                        overlayScreen = "review"
                    },
                    onBack = {
                        clearDraftCaptures(deleteUnusedFiles = true)
                        overlayScreen = null
                    },
                )
            }

            "bottle_summary" -> {
                val parsedLabel = remember(recognizedText) { LabelParser.parse(recognizedText) }
                BottleExtractedSummaryScreen(
                    bottlePhotoPath = capturedLabelPhotoPath,
                    parsed = parsedLabel,
                    error = error,
                    onRetakeBottle = { launchLabelCapture(keepEditingId = false, target = "summary") },
                    onContinueToPillGuide = {
                        error = null
                        overlayScreen = "guide_pill"
                    },
                    onSkipPillPhoto = {
                        error = null
                        overlayScreen = "review"
                    },
                    onBack = { overlayScreen = "guide_bottle" },
                )
            }

            "guide_pill" -> {
                PhotoGuideScreen(
                    stepLabel = "Step 2 of 2 · Pill photo",
                    title = "Photograph the pill",
                    subtitle = "Place one pill on a plain surface so we can detect its shape, color, and visual signature.",
                    centerIcon = AppIcons.Pill,
                    tips = listOf(
                        AppIcons.Pill to "Place a single pill flat on a plain, contrasting surface",
                        AppIcons.Sun to "Use bright, shadow-free lighting",
                        AppIcons.Frame to "Hold the camera 15–20 cm directly above the pill",
                    ),
                    primaryButtonText = "Take pill photo",
                    skipButtonText = "Skip pill photo for now",
                    mood = AuraMood.PILLS,
                    onTakePhoto = { launchDraftPillCapture() },
                    onSkip = {
                        error = null
                        overlayScreen = "review"
                    },
                    onBack = {
                        overlayScreen = if (capturedLabelPhotoPath.isNotBlank()) "bottle_summary" else "guide_bottle"
                    },
                )
            }

            "review" -> {
                val editingMed = editingMedicineId?.let { id -> medicines.firstOrNull { it.id == id } }
                val activeBottlePhoto = capturedLabelPhotoPath.ifBlank { editingMed?.labelPhotoPath.orEmpty() }
                val activePillPhotoPath = draftPillPhoto?.filePath
                    ?: editingMed?.pillPhotos?.firstOrNull()?.filePath.orEmpty()
                ReviewMedicineScreen(
                    existingMedicine = editingMed,
                    allMedicines = medicines,
                    userAllergies = profile.allergies,
                    userConditions = profile.conditions,
                    bottlePhotoPath = activeBottlePhoto,
                    pillPhotoPath = activePillPhotoPath,
                    initialDetectedShape = draftPillShape,
                    initialDetectedColor = draftPillColor,
                    hasDraftPillPhoto = draftPillPhoto != null,
                    recognizedText = recognizedText.ifBlank { editingMed?.labelText.orEmpty() },
                    labelScanNonce = labelScanNonce,
                    routineSlots = routineSlots,
                    busyMessage = busyMessage,
                    error = error,
                    onRetakeBottlePhoto = {
                        launchLabelCapture(keepEditingId = editingMed != null, target = "review")
                    },
                    onTakeOrRetakePillPhoto = { launchDraftPillCapture() },
                    onDeleteMedicine = editingMed?.let { target ->
                        {
                            clearDraftCaptures(deleteUnusedFiles = true)
                            deleteMedicine(target)
                        }
                    },
                    onBack = {
                        error = null
                        clearDraftCaptures(deleteUnusedFiles = true)
                        if (editingMed != null) {
                            editingMedicineId = null
                            overlayScreen = "enroll"
                        } else {
                            overlayScreen = null
                        }
                    },
                    onSave = { name, brandName, purpose, dose, qtyPerDose, appearance, schedule, chosenTimes, goToEnroll ->
                        error = null
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val resolvedOnSave = DrugCatalog.resolve(name)
                        val finalGenericName = resolvedOnSave?.genericName ?: name.trim()
                        val finalBrandName = brandName.trim().ifBlank { resolvedOnSave?.matchedBrand.orEmpty() }
                        val finalPurpose = purpose.trim().ifBlank { resolvedOnSave?.purpose.orEmpty() }
                        val effectiveTimes = chosenTimes.ifEmpty {
                            DefaultRoutines.inferSlotsFromSchedule(schedule).map { slot ->
                                DefaultRoutines.defaultTimeForSlot(slot, routineSlots)
                            }
                        }
                        val effectiveSlotLabels = effectiveTimes.map { it.label }.distinct()
                        val pendingDraft = draftPillPhoto
                        if (editingMed != null) {
                            if (capturedLabelPhotoPath.isNotBlank() &&
                                editingMed.labelPhotoPath.isNotBlank() &&
                                editingMed.labelPhotoPath != capturedLabelPhotoPath
                            ) {
                                File(editingMed.labelPhotoPath).delete()
                            }
                            val nextPillPhotos = if (pendingDraft != null &&
                                editingMed.pillPhotos.none { it.filePath == pendingDraft.filePath }
                            ) {
                                (listOf(pendingDraft) + editingMed.pillPhotos).take(MAX_PILL_PHOTOS)
                            } else {
                                editingMed.pillPhotos
                            }
                            val updated = editingMed.copy(
                                name = finalGenericName,
                                brandName = finalBrandName,
                                purpose = finalPurpose,
                                dose = dose.trim(),
                                quantityPerDose = qtyPerDose.ifBlank { "1" },
                                pillType = appearance.pillType,
                                pillShape = appearance.pillShape,
                                pillColor = appearance.pillColor,
                                pillSecondaryColor = appearance.pillSecondaryColor,
                                pillSize = appearance.pillSize,
                                pillScored = appearance.pillScored,
                                schedule = schedule.trim(),
                                routineSlots = effectiveSlotLabels,
                                reminderTimes = effectiveTimes,
                                labelText = recognizedText.ifBlank { editingMed.labelText },
                                labelPhotoPath = activeBottlePhoto,
                                barcode = capturedPackBarcode.ifBlank { editingMed.barcode },
                                pillPhotos = nextPillPhotos,
                            )
                            updateMedicines(medicines.map { if (it.id == updated.id) updated else it })
                            editingMedicineId = null
                            clearDraftCaptures(deleteUnusedFiles = false)
                            selectedMedicineId = updated.id
                            infoBanner = "Updated ${updated.name}."
                            overlayScreen = "enroll"
                            speak("Updated ${updated.name}.")
                        } else {
                            val initialPhotos = listOfNotNull(pendingDraft)
                            val medicine = Medicine(
                                id = System.currentTimeMillis().toString(),
                                name = finalGenericName,
                                brandName = finalBrandName,
                                purpose = finalPurpose,
                                dose = dose.trim(),
                                quantityPerDose = qtyPerDose.ifBlank { "1" },
                                pillType = appearance.pillType,
                                pillShape = appearance.pillShape,
                                pillColor = appearance.pillColor,
                                pillSecondaryColor = appearance.pillSecondaryColor,
                                pillSize = appearance.pillSize,
                                pillScored = appearance.pillScored,
                                schedule = schedule.trim(),
                                routineSlots = effectiveSlotLabels,
                                reminderTimes = effectiveTimes,
                                labelText = recognizedText,
                                labelPhotoPath = activeBottlePhoto,
                                barcode = capturedPackBarcode,
                                pillPhotos = initialPhotos,
                            )
                            updateMedicines(medicines + medicine)
                            clearDraftCaptures(deleteUnusedFiles = false)
                            if (goToEnroll) {
                                selectedMedicineId = medicine.id
                                infoBanner = if (initialPhotos.isNotEmpty()) {
                                    "Saved ${medicine.name} with 1 pill photo. Add 2–4 more angles for highest accuracy."
                                } else {
                                    "Saved ${medicine.name}. Take 3 to 5 clear photos of this pill."
                                }
                                overlayScreen = "enroll"
                                speak("Saved ${medicine.name}. Now take more photos of this pill from different angles.")
                            } else {
                                overlayScreen = null
                                speak("Saved ${medicine.name}.")
                            }
                        }
                    },
                )
            }

            "enroll" -> {
                val medicine = medicines.firstOrNull { it.id == selectedMedicineId }
                if (medicine == null) {
                    overlayScreen = null
                } else {
                    EnrollPillScreen(
                        medicine = medicine,
                        busyMessage = busyMessage,
                        infoBanner = infoBanner,
                        error = error,
                        onEditMedicine = {
                            editingMedicineId = medicine.id
                            capturedLabelPhotoPath = medicine.labelPhotoPath
                            recognizedText = medicine.labelText
                            error = null
                            infoBanner = null
                            overlayScreen = "review"
                        },
                        onTakePillPhoto = { launchEnrollPillCapture(medicine) },
                        onRemovePhoto = { photo ->
                            File(photo.filePath).delete()
                            val updated = medicine.copy(
                                pillPhotos = medicine.pillPhotos.filterNot { it.filePath == photo.filePath },
                            )
                            updateMedicines(medicines.map { if (it.id == medicine.id) updated else it })
                            infoBanner = "Removed photo. ${updated.pillPhotos.size} remaining."
                            error = null
                        },
                        onSpeakDetails = {
                            val parts = buildList {
                                add(medicine.name)
                                if (medicine.dose.isNotBlank()) add("${medicine.dose} ${medicine.pillType}")
                                if (medicine.schedule.isNotBlank()) add(medicine.schedule)
                                add("${medicine.pillPhotos.size} pill photos saved.")
                            }
                            speak(parts.joinToString(". "))
                        },
                        onDeleteMedicine = { deleteMedicine(medicine) },
                        onBack = {
                            overlayScreen = null
                            error = null
                            infoBanner = null
                        },
                    )
                }
            }

            "settings" -> {
                SettingsScreen(
                    profile = profile,
                    remindersEnabled = remindersEnabled,
                    alarmStyleEnabled = alarmStyleEnabled,
                    medicineCount = medicines.size,
                    enrolledPhotoCount = medicines.sumOf { it.pillPhotos.size },
                    onUpdateProfile = { updateProfile(it) },
                    onToggleRemindersEnabled = { updateRemindersEnabled(it) },
                    onToggleAlarmStyle = { enabled ->
                        alarmStyleEnabled = enabled
                        AppStore.saveAlarmStyleEnabled(context, enabled)
                    },
                    onTestVoice = { p ->
                        speak(GreetingHelper.localizedGreeting(p), customProfile = p, forceSpeak = true)
                    },
                    onTestReminderNow = { triggerTestReminderNow() },
                    onReplayOnboarding = {
                        overlayScreen = null
                        showOnboarding = true
                    },
                    onLogoutReset = {
                        // Cancel all scheduled daily/snooze/test alarms & stop any active alarm service BEFORE wiping prefs!
                        ReminderScheduler.cancelAllAlarms(context)
                        AppStore.clearAllLocalData(context)
                        medicines = emptyList()
                        onProfileStateChange(UserProfile())
                        routineSlots = DefaultRoutines.DEFAULT_SLOTS
                        remindersEnabled = true
                        takenToday = emptySet()
                        doseHistory = emptyList()
                        selectedMedicineId = null
                        editingMedicineId = null
                        capturedLabelPhotoPath = ""
                        recognizedText = ""
                        activeTabName = MainTab.TODAY.name
                        overlayScreen = null
                        showOnboarding = true
                    },
                    onBack = { overlayScreen = null },
                )
            }

            "health_info" -> {
                HealthProfileEditorScreen(
                    profile = profile,
                    onUpdateProfile = { updateProfile(it) },
                    onBack = { overlayScreen = null },
                )
            }

            "announcements" -> {
                val pendingReminders = DefaultRoutines
                    .buildTodayReminders(medicines, routineSlots, takenToday)
                    .filterNot { it.isTaken }
                NotificationsFeedScreen(
                    pendingReminders = pendingReminders,
                    totalMedicineCount = medicines.size,
                    onSelectReminder = { item ->
                        selectedMedicineId = item.medicine.id
                        overlayScreen = "enroll"
                    },
                    onSpeakAnnouncement = { speak(it) },
                    onBack = { overlayScreen = null },
                )
            }

            "checking" -> {
                val tokens = MedAssistThemeTokens.colors
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(tokens.canvas),
                ) {
                    AmbientAuraBackground(mood = AuraMood.PILLS)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp),
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = tokens.textPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = busyMessage ?: "Checking on device...",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                        )
                        Text(
                            text = "Running 100% offline",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MedAssistThemeTokens.colors.textSecondary,
                        )
                    }
                }
            }

            "check_result" -> {
                val result = checkResult
                if (result == null) {
                    overlayScreen = null
                } else {
                    val expectedNames = expectedCheckMedIds.mapNotNull { id ->
                        medicines.firstOrNull { it.id == id }?.name
                    }
                    val remainingAfterMatched = if (result.status == MatchStatus.MATCH && result.matchedMedicine != null) {
                        expectedCheckMedIds
                            .filterNot { it == result.matchedMedicine.id }
                            .mapNotNull { id -> medicines.firstOrNull { it.id == id }?.name }
                    } else {
                        emptyList()
                    }
                    PillCheckResultScreen(
                        result = result,
                        expectedMedicineNames = expectedNames,
                        remainingMedicineNames = remainingAfterMatched,
                        caregiverName = profile.caregiverName,
                        caregiverPhone = profile.caregiverPhone,
                        onMarkAsTaken = { med ->
                            val todayReminders = DefaultRoutines.buildTodayReminders(medicines, routineSlots, takenToday)
                            val targetItem = todayReminders.firstOrNull {
                                it.medicine.id == med.id &&
                                    !it.isTaken &&
                                    (expectedCheckSlotId.isBlank() || it.slot.id.equals(expectedCheckSlotId, ignoreCase = true))
                            } ?: todayReminders.firstOrNull { it.medicine.id == med.id && !it.isTaken }

                            if (targetItem != null) {
                                val nextTaken = takenToday + targetItem.key
                                takenToday = nextTaken
                                AppStore.saveTakenToday(context, nextTaken)
                                doseHistory = AppStore.recordDoseTaken(context, doseHistory, targetItem)
                            } else {
                                val entry = DoseLogEntry(
                                    medicineId = med.id,
                                    medicineName = med.name,
                                    dose = med.dose,
                                    slotLabel = expectedCheckSlotId.ifBlank { "Checked" },
                                    timestampMs = System.currentTimeMillis(),
                                )
                                val nextHistory = (listOf(entry) + doseHistory).take(200)
                                doseHistory = nextHistory
                                AppStore.saveDoseHistory(context, nextHistory)
                            }
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            File(result.queryPhotoPath).delete()
                            checkResult = null

                            // Multi-medication reminder sequential checklist: if more medicines are still
                            // due for this reminder time, immediately prompt the user to check the next one!
                            val remainingIds = expectedCheckMedIds.filterNot { it == med.id }
                            if (remainingIds.isNotEmpty()) {
                                val remainingNames = remainingIds.mapNotNull { id ->
                                    medicines.firstOrNull { it.id == id }?.name
                                }
                                speak(
                                    "${VoicePhrases.markedTaken(profile.language, med.name)} " +
                                        VoicePhrases.remainingSlotReminder(profile.language, remainingNames),
                                )
                                launchCheckPillCapture(
                                    expectedMedIds = remainingIds,
                                    slotId = expectedCheckSlotId,
                                )
                            } else {
                                speak(VoicePhrases.markedTaken(profile.language, med.name))
                                expectedCheckMedIdsRaw = ""
                                expectedCheckSlotId = ""
                                overlayScreen = null
                                activeTabName = MainTab.TODAY.name
                            }
                        },
                        onSpeakAgain = { speak(result.spokenSummary) },
                        onCheckAnother = {
                            launchCheckPillCapture(
                                expectedMedIds = expectedCheckMedIds,
                                slotId = expectedCheckSlotId,
                            )
                        },
                        onScanBottleInstead = {
                            File(result.queryPhotoPath).delete()
                            checkResult = null
                            activeCameraAction = "check_bottle"
                            overlayScreen = "live_camera"
                        },
                        onAddRecognizedMedicine = { info ->
                            // Copy scanned pack photo to persistent storage and open pre-filled ReviewMedicineScreen.
                            val srcFile = File(result.queryPhotoPath)
                            val savedLabelFile = if (srcFile.isFile) {
                                createPhotoFile(context, "label-photos", "label_", persistent = true).also { dst ->
                                    try {
                                        srcFile.copyTo(dst, overwrite = true)
                                    } catch (_: Throwable) {
                                    }
                                    srcFile.delete()
                                }
                            } else {
                                null
                            }
                            clearDraftCaptures(deleteUnusedFiles = true)
                            editingMedicineId = null
                            capturedLabelPhotoPath = savedLabelFile?.absolutePath.orEmpty()
                            capturedPackBarcode = info.barcode
                            recognizedText = info.rawOcrText
                            checkResult = null
                            expectedCheckMedIdsRaw = ""
                            expectedCheckSlotId = ""
                            overlayScreen = "review"
                        },
                        onBackHome = {
                            File(result.queryPhotoPath).delete()
                            checkResult = null
                            expectedCheckMedIdsRaw = ""
                            expectedCheckSlotId = ""
                            overlayScreen = null
                            error = null
                        },
                    )
                }
            }

            else -> {
                val hazeState = rememberHazeState()
                val currentHour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
                val activeMood = when (activeTab) {
                    MainTab.TODAY -> when {
                        todaySlotFilter.equals("Morning", ignoreCase = true) -> AuraMood.MORNING
                        todaySlotFilter.equals("Noon", ignoreCase = true) ||
                            todaySlotFilter.equals("Afternoon", ignoreCase = true) -> AuraMood.AFTERNOON
                        todaySlotFilter.equals("Evening", ignoreCase = true) ||
                            todaySlotFilter.equals("Night", ignoreCase = true) -> AuraMood.EVENING
                        currentHour in 5..11 -> AuraMood.MORNING
                        currentHour in 12..16 -> AuraMood.AFTERNOON
                        else -> AuraMood.EVENING
                    }
                    MainTab.PILLS -> AuraMood.PILLS
                    MainTab.ROUTINE -> AuraMood.ROUTINE
                    MainTab.PROFILE -> AuraMood.PROFILE
                }

                Box(modifier = Modifier.fillMaxSize().background(MedAssistThemeTokens.colors.canvas)) {
                    Box(modifier = Modifier.fillMaxSize().hazeSource(hazeState)) {
                        AmbientAuraBackground(mood = activeMood)

                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                            },
                            label = "tab-switch",
                        ) { tab ->
                            when (tab) {
                                MainTab.TODAY -> {
                                    val stats = remember(medicines, routineSlots, takenToday, doseHistory) {
                                        DoseHistoryHelper.buildStats(
                                            medicines = medicines,
                                            routineSlots = routineSlots,
                                            takenToday = takenToday,
                                            doseHistory = doseHistory,
                                        )
                                    }
                                    TodayTabScreen(
                                        profile = profile,
                                        medicines = medicines,
                                        routineSlots = routineSlots,
                                        takenToday = takenToday,
                                        doseHistory = doseHistory,
                                        stats = stats,
                                        selectedSlotFilter = todaySlotFilter,
                                        busyMessage = busyMessage,
                                        error = error,
                                        onSelectSlotFilter = { todaySlotFilter = it },
                                        onToggleTaken = { item ->
                                            val updated = if (item.isTaken) {
                                                takenToday - item.key
                                            } else {
                                                takenToday + item.key
                                            }
                                            takenToday = updated
                                            AppStore.saveTakenToday(context, updated)
                                            doseHistory = if (item.isTaken) {
                                                AppStore.removeDoseTakenToday(context, doseHistory, item)
                                            } else {
                                                AppStore.recordDoseTaken(context, doseHistory, item)
                                            }
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (!item.isTaken) {
                                                speak(VoicePhrases.markedTaken(profile.language, item.medicine.name))
                                            }
                                        },
                                        onVerifySlot = { heroItem ->
                                            val dueAtSameTime = DefaultRoutines
                                                .buildTodayReminders(medicines, routineSlots, takenToday)
                                                .filter {
                                                    !it.isTaken &&
                                                        it.slot.hour == heroItem.slot.hour &&
                                                        it.slot.minute == heroItem.slot.minute
                                                }
                                                .map { it.medicine.id }
                                                .ifEmpty { listOf(heroItem.medicine.id) }
                                            launchCheckPillCapture(
                                                expectedMedIds = dueAtSameTime,
                                                slotId = heroItem.slot.id,
                                            )
                                        },
                                        onSelectMedicine = { med ->
                                            selectedMedicineId = med.id
                                            error = null
                                            infoBanner = null
                                            overlayScreen = "enroll"
                                        },
                                        onScanLabel = { startGuidedAddFlow() },
                                        onOpenAddMenu = { showAddSheet = true },
                                        onOpenNotifications = { overlayScreen = "announcements" },
                                        onOpenSettings = { overlayScreen = "settings" },
                                        onSpeakHistory = { speak(it) },
                                    )
                                }

                                MainTab.PILLS -> PillsTabScreen(
                                    medicines = medicines,
                                    busyMessage = busyMessage,
                                    infoBanner = infoBanner,
                                    error = error,
                                    onSelectMedicine = { med ->
                                        selectedMedicineId = med.id
                                        error = null
                                        infoBanner = null
                                        overlayScreen = "enroll"
                                    },
                                    onSpeakMedicine = { med ->
                                        val line = buildString {
                                            append(med.name)
                                            if (med.dose.isNotBlank()) append(", ${med.dose} ${med.pillType}")
                                            if (med.schedule.isNotBlank()) append(", ${med.schedule}")
                                        }
                                        speak(line)
                                    },
                                    onDeleteMedicine = { med -> deleteMedicine(med) },
                                    onOpenAddMenu = { showAddSheet = true },
                                )

                                MainTab.ROUTINE -> RoutineTabScreen(
                                    medicines = medicines,
                                    routineSlots = routineSlots,
                                    remindersEnabled = remindersEnabled,
                                    onUpdateSlot = { updatedSlot ->
                                        val prevSlot = routineSlots.firstOrNull { it.id == updatedSlot.id }
                                        val nextSlots = routineSlots.map {
                                            if (it.id == updatedSlot.id) updatedSlot else it
                                        }
                                        // Propagate slot time & pause/enable state to all linked medicines so
                                        // Routine controls genuinely move & pause alarms and Today reminders!
                                        val timeChanged = prevSlot != null &&
                                            (prevSlot.hour != updatedSlot.hour || prevSlot.minute != updatedSlot.minute)
                                        val migratedTaken = takenToday.toMutableSet()
                                        var takenMigrated = false
                                        val syncedMeds = medicines.map { med ->
                                            val currentTimes = med.effectiveReminderTimes(routineSlots)
                                            var changed = false
                                            val updatedTimes = currentTimes.map { rt ->
                                                if (rt.label.equals(updatedSlot.label, ignoreCase = true)) {
                                                    changed = true
                                                    val nextRt = rt.copy(
                                                        hour = if (timeChanged) updatedSlot.hour else rt.hour,
                                                        minute = if (timeChanged) updatedSlot.minute else rt.minute,
                                                        enabled = updatedSlot.enabled,
                                                    )
                                                    if (timeChanged && rt.key != nextRt.key) {
                                                        val oldKey = "${rt.key}_${med.id}"
                                                        if (migratedTaken.remove(oldKey)) {
                                                            migratedTaken.add("${nextRt.key}_${med.id}")
                                                            takenMigrated = true
                                                        }
                                                    }
                                                    nextRt
                                                } else {
                                                    rt
                                                }
                                            }.sortedBy { it.minutesSinceMidnight() }
                                            if (changed) med.copy(reminderTimes = updatedTimes) else med
                                        }
                                        if (takenMigrated) {
                                            takenToday = migratedTaken
                                            AppStore.saveTakenToday(context, migratedTaken)
                                        }
                                        routineSlots = nextSlots
                                        AppStore.saveRoutineSlots(context, nextSlots)
                                        updateMedicines(syncedMeds)
                                    },
                                    onToggleMedicineSlot = { med, slotId ->
                                        val currentTimes = med.effectiveReminderTimes(routineSlots)
                                        val hasSlot = currentTimes.any { it.label.equals(slotId, ignoreCase = true) }
                                        val nextTimes = if (hasSlot) {
                                            val remaining = currentTimes.filterNot { it.label.equals(slotId, ignoreCase = true) }
                                            if (remaining.isEmpty()) {
                                                // Prevent removing a medicine's last reminder time (which would snap back to Morning 8:00 AM).
                                                infoBanner = "${med.name} needs at least one reminder time. Pause the slot switch instead."
                                                currentTimes
                                            } else {
                                                remaining
                                            }
                                        } else {
                                            (currentTimes + DefaultRoutines.defaultTimeForSlot(slotId, routineSlots))
                                                .sortedBy { it.minutesSinceMidnight() }
                                        }
                                        val nextSlots = nextTimes.map { it.label }.distinct()
                                        updateMedicines(
                                            medicines.map {
                                                if (it.id == med.id) {
                                                    it.copy(routineSlots = nextSlots, reminderTimes = nextTimes)
                                                } else {
                                                    it
                                                }
                                            },
                                        )
                                    },
                                    onUpdateMedicineTime = { med, oldTimeKey, newHour, newMinute ->
                                        val currentTimes = med.effectiveReminderTimes(routineSlots)
                                        val newTimeKey = "%02d:%02d".format(java.util.Locale.US, newHour.coerceIn(0, 23), newMinute.coerceIn(0, 59))
                                        val updatedTimes = currentTimes.map { rt ->
                                            if (rt.key == oldTimeKey) {
                                                rt.copy(
                                                    label = DefaultRoutines.labelForHour(newHour),
                                                    hour = newHour,
                                                    minute = newMinute,
                                                    enabled = true,
                                                )
                                            } else {
                                                rt
                                            }
                                        }.distinctBy { it.key }.sortedBy { it.minutesSinceMidnight() }
                                        // Preserve takenToday state when moving an already-taken reminder's time so user isn't prompted to double-dose!
                                        val oldTakenKey = "${oldTimeKey}_${med.id}"
                                        if (oldTimeKey != newTimeKey && oldTakenKey in takenToday) {
                                            val migrated = (takenToday - oldTakenKey) + "${newTimeKey}_${med.id}"
                                            takenToday = migrated
                                            AppStore.saveTakenToday(context, migrated)
                                        }
                                        updateMedicines(
                                            medicines.map {
                                                if (it.id == med.id) {
                                                    it.copy(
                                                        routineSlots = updatedTimes.map { t -> t.label }.distinct(),
                                                        reminderTimes = updatedTimes,
                                                    )
                                                } else {
                                                    it
                                                }
                                            },
                                        )
                                    },
                                    onOpenSettings = { overlayScreen = "settings" },
                                )

                                MainTab.PROFILE -> ProfileTabScreen(
                                    profile = profile,
                                    medicines = medicines,
                                    onEditProfileClick = { overlayScreen = "health_info" },
                                    onOpenSettings = { overlayScreen = "settings" },
                                    onReadMedicalId = {
                                        speak(
                                            VoicePhrases.medicalIdSummary(
                                                lang = profile.language,
                                                profile = profile,
                                                medicineNames = medicines.map { it.name },
                                            ),
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                        // Global floating error banner visible across ALL 4 tabs (including Routine & Profile!)
                        error?.let { errMsg ->
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 110.dp),
                            ) {
                                val errTokens = MedAssistThemeTokens.colors
                                Surface(
                                    onClick = { error = null },
                                    shape = RoundedCornerShape(14.dp),
                                    color = errTokens.overdueBg.copy(alpha = 0.96f),
                                    border = BorderStroke(1.dp, errTokens.accentCrimson.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        Text(
                                            text = errMsg,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = errTokens.textPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        AppIcon(AppIcons.Close, "Dismiss error", size = 16.dp, tint = errTokens.textPrimary)
                                    }
                                }
                            }
                        }

                        ObsidianCenterCameraDock(
                            hazeState = hazeState,
                            selectedTab = activeTab,
                            onSelectTab = { tab ->
                                error = null
                                activeTabName = tab.name
                            },
                            onCheckPillCamera = { launchCheckPillCapture() },
                            cameraEnabled = busyMessage == null,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewMedicineScreen(
    existingMedicine: Medicine?,
    allMedicines: List<Medicine>,
    userAllergies: List<String>,
    userConditions: List<String> = emptyList(),
    bottlePhotoPath: String,
    pillPhotoPath: String,
    initialDetectedShape: String,
    initialDetectedColor: String,
    hasDraftPillPhoto: Boolean,
    recognizedText: String,
    labelScanNonce: Int = 0,
    routineSlots: List<RoutineSlot>,
    busyMessage: String?,
    error: String?,
    onRetakeBottlePhoto: () -> Unit,
    onTakeOrRetakePillPhoto: () -> Unit,
    onDeleteMedicine: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSave: (String, String, String, String, String, PillAppearance, String, List<MedicineReminderTime>, Boolean) -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val isEditing = existingMedicine != null
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog && existingMedicine != null && onDeleteMedicine != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = tokens.surfaceCard,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Delete ${existingMedicine.name}?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "This removes ${existingMedicine.name} and its ${existingMedicine.pillPhotos.size} saved pill photo(s) from this phone.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteMedicine()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accentCrimson,
                        contentColor = if (tokens.isLight) Color.White else Color.Black,
                    ),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(MedAssistStrings.current.cancel, color = tokens.textSecondary)
                }
            },
        )
    }
    val parsed = remember(recognizedText) { LabelParser.parse(recognizedText) }
    val stateKey = existingMedicine?.id ?: recognizedText

    var name by rememberSaveable(stateKey) { mutableStateOf(existingMedicine?.name ?: parsed.name) }
    var brandName by rememberSaveable(stateKey) { mutableStateOf(existingMedicine?.brandName ?: parsed.brandName) }
    var purpose by rememberSaveable(stateKey) { mutableStateOf(existingMedicine?.purpose ?: parsed.purpose) }
    var dose by rememberSaveable(stateKey) { mutableStateOf(existingMedicine?.dose ?: parsed.dose) }
    var quantityPerDose by rememberSaveable(stateKey) {
        mutableStateOf(existingMedicine?.quantityPerDose ?: parsed.quantityPerDose)
    }
    var pillType by rememberSaveable(stateKey) { mutableStateOf(existingMedicine?.pillType ?: parsed.pillType) }
    var pillShape by rememberSaveable(stateKey, initialDetectedShape) {
        mutableStateOf(
            initialDetectedShape.ifBlank { existingMedicine?.pillShape.orEmpty().ifBlank { "Round" } },
        )
    }
    var pillColor by rememberSaveable(stateKey, initialDetectedColor) {
        mutableStateOf(
            initialDetectedColor.ifBlank { existingMedicine?.pillColor.orEmpty().ifBlank { "White" } },
        )
    }
    var pillSecondaryColor by rememberSaveable(stateKey) {
        mutableStateOf(existingMedicine?.pillSecondaryColor.orEmpty())
    }
    var pillSize by rememberSaveable(stateKey) {
        mutableStateOf(existingMedicine?.pillSize?.ifBlank { "Medium" } ?: "Medium")
    }
    var pillScored by rememberSaveable(stateKey) {
        mutableStateOf(existingMedicine?.pillScored ?: false)
    }
    var showPillStyleStudio by rememberSaveable(stateKey) { mutableStateOf(false) }

    val currentAppearance = PillAppearance(
        pillType = pillType,
        pillShape = pillShape,
        pillColor = pillColor,
        pillSecondaryColor = pillSecondaryColor,
        pillSize = pillSize,
        pillScored = pillScored,
    )

    if (showPillStyleStudio) {
        PillStyleStudioScreen(
            initialAppearance = currentAppearance,
            referencePillPhotoPath = pillPhotoPath,
            medicineName = name,
            onConfirm = { confirmed ->
                pillType = confirmed.pillType
                pillShape = confirmed.pillShape
                pillColor = confirmed.pillColor
                pillSecondaryColor = confirmed.pillSecondaryColor
                pillSize = confirmed.pillSize
                pillScored = confirmed.pillScored
                showPillStyleStudio = false
            },
            onBack = { showPillStyleStudio = false },
        )
        return
    }
    var schedule by rememberSaveable(stateKey) { mutableStateOf(existingMedicine?.schedule ?: parsed.schedule) }

    // Refresh form fields when the user retakes a bottle photo in edit mode!
    var appliedScanNonce by rememberSaveable(stateKey) { mutableStateOf(labelScanNonce) }
    LaunchedEffect(labelScanNonce, recognizedText) {
        if (labelScanNonce > appliedScanNonce && recognizedText.isNotBlank()) {
            appliedScanNonce = labelScanNonce
            val fresh = LabelParser.parse(recognizedText)
            if (fresh.name.isNotBlank()) name = fresh.name
            if (fresh.brandName.isNotBlank()) brandName = fresh.brandName
            if (fresh.purpose.isNotBlank()) purpose = fresh.purpose
            if (fresh.dose.isNotBlank()) dose = fresh.dose
            if (fresh.quantityPerDose.isNotBlank()) quantityPerDose = fresh.quantityPerDose
            if (fresh.pillType.isNotBlank()) pillType = fresh.pillType
            if (fresh.schedule.isNotBlank()) schedule = fresh.schedule
        }
    }
    var reminderTimes by remember(stateKey) {
        mutableStateOf(
            existingMedicine?.effectiveReminderTimes(routineSlots)
                ?: parsed.routineSlots.map { DefaultRoutines.defaultTimeForSlot(it, routineSlots) }
                    .ifEmpty { listOf(MedicineReminderTime("Morning", 8, 0, true)) },
        )
    }

    // Track index of reminder time being edited, or -1 when adding a new custom time.
    var timePickerTargetIndex by remember { mutableStateOf<Int?>(null) }

    timePickerTargetIndex?.let { idx ->
        val existing = reminderTimes.getOrNull(idx)
        ObsidianTimePickerDialog(
            initialHour = existing?.hour ?: 8,
            initialMinute = existing?.minute ?: 0,
            title = if (existing != null) "Edit reminder time" else "Add custom reminder time",
            onDismiss = { timePickerTargetIndex = null },
            onConfirm = { h, m ->
                val newEntry = MedicineReminderTime(
                    label = DefaultRoutines.labelForHour(h),
                    hour = h,
                    minute = m,
                    enabled = true,
                )
                reminderTimes = if (existing != null) {
                    reminderTimes.mapIndexed { i, item -> if (i == idx) newEntry else item }
                } else {
                    reminderTimes + newEntry
                }.distinctBy { it.key }.sortedBy { it.minutesSinceMidnight() }
                timePickerTargetIndex = null
            },
        )
    }

    val hasBottlePhoto = bottlePhotoPath.isNotBlank() && File(bottlePhotoPath).isFile
    val hasPillPhoto = pillPhotoPath.isNotBlank() && File(pillPhotoPath).isFile
    var showDiscardDialog by remember { mutableStateOf(false) }

    fun handleBackPress() {
        val hasUnsavedDraft = !isEditing && (name.isNotBlank() || hasBottlePhoto || hasPillPhoto)
        if (hasUnsavedDraft) {
            showDiscardDialog = true
        } else {
            onBack()
        }
    }

    androidx.activity.compose.BackHandler { handleBackPress() }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = tokens.dialogBg,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Discard this medicine?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Your captured bottle/pill photos and entered details will be cleared.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    },
                ) {
                    Text("Discard", color = tokens.accentCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing", color = tokens.textPrimary)
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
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
                IconButton(onClick = { handleBackPress() }, modifier = Modifier.size(48.dp)) {
                    AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
                }
                Text(
                    text = if (isEditing) "Edit Medicine" else "Review Medicine",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.2.sp,
                    ),
                    color = tokens.textPrimary,
                )
                Surface(
                    onClick = {
                        if (name.isNotBlank() && busyMessage == null) {
                            onSave(name, brandName, purpose, dose, quantityPerDose, currentAppearance, schedule, reminderTimes, false)
                        }
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = if (name.isNotBlank()) tokens.pillWhiteBg else tokens.subtleFill,
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = if (name.isNotBlank()) tokens.pillWhiteFg else tokens.textMuted,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                // 1. Bigger Bottle + Pill photo showcase at the top.
                when {
                    hasBottlePhoto && hasPillPhoto -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ReviewPhotoCard(
                                filePath = bottlePhotoPath,
                                badge = "BOTTLE",
                                contentDescription = "Bottle label photo",
                                onRetake = onRetakeBottlePhoto,
                                modifier = Modifier.weight(1f).height(216.dp),
                            )
                            ReviewPhotoCard(
                                filePath = pillPhotoPath,
                                badge = "PILL",
                                contentDescription = "Pill photo",
                                onRetake = onTakeOrRetakePillPhoto,
                                modifier = Modifier.weight(1f).height(216.dp),
                            )
                        }
                    }
                    hasBottlePhoto -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ReviewPhotoCard(
                                filePath = bottlePhotoPath,
                                badge = "BOTTLE LABEL",
                                contentDescription = "Bottle label photo",
                                onRetake = onRetakeBottlePhoto,
                                modifier = Modifier.fillMaxWidth().height(224.dp),
                            )
                            ReviewPhotoPromptRow(
                                icon = AppIcons.Pill,
                                title = "Add pill photo",
                                subtitle = "Auto-detects pill shape, color, and visual signature",
                                onClick = onTakeOrRetakePillPhoto,
                            )
                        }
                    }
                    hasPillPhoto -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ReviewPhotoCard(
                                filePath = pillPhotoPath,
                                badge = "PILL PHOTO",
                                contentDescription = "Pill photo",
                                onRetake = onTakeOrRetakePillPhoto,
                                modifier = Modifier.fillMaxWidth().height(224.dp),
                            )
                            ReviewPhotoPromptRow(
                                icon = AppIcons.Scan,
                                title = "Add bottle label photo",
                                subtitle = "Auto-fills name, dose, and bottle instructions",
                                onClick = onRetakeBottlePhoto,
                            )
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ReviewPhotoPromptRow(
                                icon = AppIcons.Scan,
                                title = "Take bottle label photo",
                                subtitle = "Auto-fills name, dose, and bottle instructions",
                                onClick = onRetakeBottlePhoto,
                            )
                            ReviewPhotoPromptRow(
                                icon = AppIcons.Pill,
                                title = "Take pill photo",
                                subtitle = "Captures pill shape, color, and visual fingerprint",
                                onClick = onTakeOrRetakePillPhoto,
                            )
                        }
                    }
                }

                busyMessage?.let { MinimalBusyStrip(it) }
                error?.let { MinimalNoticeLine(message = it, accent = tokens.accentAmber) }

                // 2. Pill Identity + Brand -> Generic resolution + Offline Allergy & Duplicate Safety Warnings
                val liveResolved = remember(name) { DrugCatalog.resolve(name) }
                val allergyConflict = remember(name, userAllergies, userConditions) {
                    DrugCatalog.findAllergyConflict(name, userAllergies, userConditions)
                }
                val duplicateMed = remember(name, allMedicines, existingMedicine?.id) {
                    DrugCatalog.findDuplicateActiveIngredient(name, allMedicines, existingMedicine?.id)
                }

                allergyConflict?.let { conflict ->
                    MinimalNoticeLine(
                        message = "Allergy warning: ${liveResolved?.genericName ?: name} may conflict with your listed \"$conflict\" allergy. Verify with your doctor or pharmacist.",
                        accent = tokens.accentCrimson,
                    )
                }
                duplicateMed?.let { dup ->
                    val dupBrand = if (dup.brandName.isNotBlank()) " (${dup.brandName})" else ""
                    MinimalNoticeLine(
                        message = "Duplicate ingredient: You already saved ${dup.name}$dupBrand. Avoid double-dosing.",
                        accent = tokens.accentAmber,
                    )
                }

                val hasScannedLabel = recognizedText.isNotBlank() && !isEditing
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MinimalUnderlineField(
                        label = "Medicine name (generic)",
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "e.g. Paracetamol, Metformin",
                        helper = if (hasScannedLabel && parsed.nameLowConfidence) {
                            "Please check — name was uncertain on label"
                        } else {
                            "Stored by active ingredient so different brands aren't double-dosed"
                        },
                    )
                    // If user typed a brand name (e.g. "Paracap"), offer 1-tap generic normalization!
                    if (liveResolved != null && !liveResolved.genericName.equals(name.trim(), ignoreCase = true)) {
                        Surface(
                            onClick = {
                                brandName = liveResolved.matchedBrand.ifBlank { name.trim() }
                                name = liveResolved.genericName
                                purpose = liveResolved.purpose
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.subtleFill,
                            border = BorderStroke(0.75.dp, tokens.accentSage.copy(alpha = 0.60f)),
                        ) {
                            Text(
                                text = "Use generic: ${liveResolved.genericName}  ·  ${liveResolved.purpose}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentSage,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    } else {
                        val effectivePurpose = purpose.ifBlank { liveResolved?.purpose.orEmpty() }
                        val infoLine = listOfNotNull(
                            brandName.takeIf { it.isNotBlank() }?.let { "Brand on box: $it" },
                            effectivePurpose.takeIf { it.isNotBlank() },
                        ).joinToString("  ·  ")
                        if (infoLine.isNotBlank()) {
                            Text(
                                text = infoLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentSage,
                            )
                        }
                    }
                }

                MinimalUnderlineField(
                    label = "Dose / Strength",
                    value = dose,
                    onValueChange = { dose = it },
                    placeholder = "e.g. 500 mg",
                    helper = if (hasScannedLabel && parsed.doseLowConfidence) {
                        "Please check — dose was not detected on label"
                    } else {
                        null
                    },
                )

                // Quantity per dose (e.g. 1 tablet vs 2 tablets per time)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "How many per dose",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.2.sp,
                        ),
                        color = tokens.textSecondary,
                    )
                    SingleSelectChipRow(
                        options = QUANTITY_OPTIONS,
                        selected = quantityPerDose,
                        onSelect = { quantityPerDose = it },
                    )
                }

                // 3. Interactive 3D Pill Appearance Card -> opens dedicated Pill Style Studio
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Pill appearance",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.2.sp,
                        ),
                        color = tokens.textSecondary,
                    )
                    Surface(
                        onClick = { showPillStyleStudio = true },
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
                            MiniPillModelBadge(
                                appearance = currentAppearance,
                                size = 62.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = "3D Pill Model",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentSage,
                                )
                                Text(
                                    text = currentAppearance.summary(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    color = tokens.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Tap to customize shape, size & color",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                    color = tokens.textMuted,
                                )
                            }
                            AppIcon(
                                icon = AppIcons.ChevronRight,
                                contentDescription = "Customize pill appearance",
                                size = 18.dp,
                                tint = tokens.textSecondary,
                            )
                        }
                    }
                }

                // 4. Medication Reminder Times (Quick presets + tap any time to pick exact clock time!)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Reminder times",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.2.sp,
                        ),
                        color = tokens.textSecondary,
                    )
                    Text(
                        text = "TAP ANY ACTIVE TIME TO PICK EXACT HOUR & MINUTE",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )

                    // Active customizable times for THIS medicine
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        reminderTimes.forEachIndexed { idx, rt ->
                            Surface(
                                onClick = { timePickerTargetIndex = idx },
                                shape = RoundedCornerShape(50),
                                color = tokens.chipSelectedBg,
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                ) {
                                    AppIcon(AppIcons.Clock, null, size = 15.dp, tint = tokens.chipSelectedFg)
                                    Text(
                                        text = "${rt.label} · ${rt.formattedTime()}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = tokens.chipSelectedFg,
                                    )
                                    if (reminderTimes.size > 1) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    reminderTimes = reminderTimes.filterIndexed { i, _ -> i != idx }
                                                },
                                        ) {
                                            AppIcon(AppIcons.Close, "Remove time", size = 15.dp, tint = tokens.chipSelectedFg)
                                        }
                                    }
                                }
                            }
                        }

                        // "+ Custom time" pill opens ObsidianTimePickerDialog directly
                        Surface(
                            onClick = { timePickerTargetIndex = -1 },
                            shape = RoundedCornerShape(50),
                            color = tokens.chipBg,
                            border = BorderStroke(1.dp, tokens.hairlineStrong),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                AppIcon(AppIcons.Plus, null, size = 15.dp, tint = tokens.textPrimary)
                                Text(
                                    text = "Custom time",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = tokens.textPrimary,
                                )
                            }
                        }
                    }

                    // Quick time-of-day preset toggles
                    Text(
                        text = "QUICK PRESETS",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                    )
                    MultiSelectChipRow(
                        options = routineSlots.map { it.label },
                        selected = reminderTimes.map { it.label }.distinct(),
                        onToggle = { presetLabel ->
                            val hasPreset = reminderTimes.any { it.label.equals(presetLabel, ignoreCase = true) }
                            reminderTimes = if (hasPreset && reminderTimes.size > 1) {
                                reminderTimes.filterNot { it.label.equals(presetLabel, ignoreCase = true) }
                            } else if (!hasPreset) {
                                (reminderTimes + DefaultRoutines.defaultTimeForSlot(presetLabel, routineSlots))
                                    .distinctBy { it.key }
                                    .sortedBy { it.minutesSinceMidnight() }
                            } else {
                                reminderTimes
                            }
                        },
                    )
                }

                // 5. Extracted Bottle Instructions
                MinimalUnderlineField(
                    label = "Bottle instructions",
                    value = schedule,
                    onValueChange = { schedule = it },
                    placeholder = "e.g. Take 1 tablet twice daily after food",
                    helper = if (parsed.schedule.isNotBlank()) "Extracted from bottle label · Edit if needed" else "Optional notes from bottle",
                    singleLine = false,
                )

                if (!isEditing && parsed.expiry.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "DETECTED EXPIRY",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                        Text(
                            text = parsed.expiry,
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.textPrimary,
                        )
                    }
                }

                if (recognizedText.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "SCANNED BOTTLE TEXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                        Text(
                            text = recognizedText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = tokens.textSecondary.copy(alpha = 0.72f),
                        )
                    }
                }
            }

            when {
                isEditing -> {
                    PrimaryWhitePillButton(
                        text = "Save changes",
                        enabled = name.isNotBlank() && busyMessage == null,
                        onClick = { onSave(name, brandName, purpose, dose, quantityPerDose, currentAppearance, schedule, reminderTimes, false) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (onDeleteMedicine != null) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AppIcon(AppIcons.Trash, null, size = 18.dp, tint = tokens.accentCrimson)
                                Text(
                                    text = "Delete medicine",
                                    color = tokens.accentCrimson,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
                hasDraftPillPhoto -> {
                    // Primary CTA nudges user to complete Front + Back enrollment (only 1/5 photo so far!).
                    PrimaryWhitePillButton(
                        text = "Save & add back side (1/5)",
                        enabled = name.isNotBlank() && busyMessage == null,
                        onClick = { onSave(name, brandName, purpose, dose, quantityPerDose, currentAppearance, schedule, reminderTimes, true) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { onSave(name, brandName, purpose, dose, quantityPerDose, currentAppearance, schedule, reminderTimes, false) },
                        enabled = name.isNotBlank() && busyMessage == null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Save with 1 photo for now",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                else -> {
                    PrimaryWhitePillButton(
                        text = "Save & enroll pill photos",
                        enabled = name.isNotBlank() && busyMessage == null,
                        onClick = { onSave(name, brandName, purpose, dose, quantityPerDose, currentAppearance, schedule, reminderTimes, true) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = { onSave(name, brandName, purpose, dose, quantityPerDose, currentAppearance, schedule, reminderTimes, false) },
                        enabled = name.isNotBlank() && busyMessage == null,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = "Save without pill photos",
                            color = tokens.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewPhotoCard(
    filePath: String,
    badge: String,
    contentDescription: String,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp)),
    ) {
        PillPhotoImage(
            filePath = filePath,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            color = Color.Black.copy(alpha = 0.68f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Surface(
            onClick = onRetake,
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                AppIcon(AppIcons.Camera, null, size = 14.dp, tint = Color.White)
                Text("Retake", style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}

@Composable
private fun ReviewPhotoPromptRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceCard,
        border = BorderStroke(1.dp, tokens.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            AppIcon(icon, null, size = 20.dp, tint = tokens.textSecondary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            }
            AppIcon(AppIcons.ChevronRight, null, size = 16.dp, tint = tokens.textMuted)
        }
    }
}

@Composable
private fun EnrollPillScreen(
    medicine: Medicine,
    busyMessage: String?,
    infoBanner: String?,
    error: String?,
    onEditMedicine: () -> Unit,
    onTakePillPhoto: () -> Unit,
    onRemovePhoto: (PillPhoto) -> Unit,
    onSpeakDetails: () -> Unit,
    onDeleteMedicine: () -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = tokens.surfaceCard,
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Delete ${medicine.name}?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "This removes ${medicine.name} and its ${medicine.pillPhotos.size} saved pill photo(s) from this phone.",
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteMedicine()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accentCrimson,
                        contentColor = if (tokens.isLight) Color.White else Color.Black,
                    ),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        AmbientAuraBackground(mood = AuraMood.PILLS)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    AppIcon(
                        icon = AppIcons.Back,
                        contentDescription = "Back",
                        size = 22.dp,
                        tint = tokens.textPrimary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onEditMedicine, modifier = Modifier.size(48.dp)) {
                        AppIcon(
                            icon = AppIcons.Edit,
                            contentDescription = "Edit medicine details",
                            size = 20.dp,
                            tint = tokens.textPrimary,
                        )
                    }
                    IconButton(onClick = onSpeakDetails, modifier = Modifier.size(48.dp)) {
                        AppIcon(
                            icon = AppIcons.Volume,
                            contentDescription = "Read medicine details aloud",
                            size = 22.dp,
                            tint = tokens.textPrimary,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val slotsLabel = medicine.routineSlots
                        .ifEmpty { DefaultRoutines.inferSlotsFromSchedule(medicine.schedule) }
                        .joinToString(" · ")
                    val meta = listOf(
                        medicine.dose,
                        medicine.pillColor,
                        medicine.pillShape,
                        medicine.pillType,
                        slotsLabel,
                    )
                        .filter { it.isNotBlank() }
                        .joinToString("  ·  ")
                        .uppercase()
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                        )
                    }
                    Text(
                        text = medicine.name.uppercase(),
                        style = MaterialTheme.typography.displaySmall,
                        color = tokens.textPrimary,
                    )
                    if (medicine.schedule.isNotBlank()) {
                        Text(
                            text = medicine.schedule,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                        )
                    }
                }

                // Clear guardrail so users don't enroll multi-pill foil blister strips as single-pill photos.
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.accentAmber.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, tokens.accentAmber.copy(alpha = 0.34f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    ) {
                        Text(
                            text = "TIP · 1 LOOSE PILL OUT OF FOIL",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accentAmber,
                        )
                        Text(
                            text = "Pop 1 single pill out onto a plain surface for pill photos. To scan whole blister packs without popping pills out, use Pack / Bottle mode.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = tokens.textSecondary,
                        )
                        if (medicine.barcode.isNotBlank()) {
                            Text(
                                text = "Pack barcode saved (${medicine.barcode}) — instant Pack / Bottle scan ready.",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentSage,
                            )
                        }
                    }
                }

                val strings = MedAssistStrings.current
                val currentStep = enrollmentStepGuide(medicine.pillPhotos.size)
                val coverage = PillMatcher.summarizeEnrollment(medicine.pillPhotos)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (medicine.pillPhotos.size >= 4) "FRONT + BACK READY" else "GUIDED FRONT + BACK CAPTURE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (medicine.pillPhotos.size >= 3) tokens.accentSage else tokens.textSecondary,
                        )
                        Text(
                            text = "${medicine.pillPhotos.size} / $MAX_PILL_PHOTOS",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (medicine.pillPhotos.size >= RECOMMENDED_PILL_PHOTOS) {
                                tokens.accentSage
                            } else {
                                tokens.textPrimary
                            },
                        )
                    }
                    EnrollmentSegmentBar(count = medicine.pillPhotos.size, maxPhotos = MAX_PILL_PHOTOS)

                    // Guided coverage pills: at-a-glance Front / Tilt / Back / Imprint status.
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val chips = buildList {
                            add((if (coverage.frontCaptured) "✓ ${strings.enrollStepFront}" else "1 ${strings.enrollStepFront}") to coverage.frontCaptured)
                            add((if (coverage.angledCaptured) "✓ ${strings.enrollStepTilt}" else "2 ${strings.enrollStepTilt}") to coverage.angledCaptured)
                            add((if (coverage.backCaptured) "✓ ${strings.enrollStepFlipBack}" else "3 ${strings.enrollStepFlipBack}") to coverage.backCaptured)
                            coverage.detectedImprint?.let { add("✓ $it" to true) }
                        }
                        chips.forEach { (label, complete) ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (complete) tokens.accentSage.copy(alpha = 0.14f) else tokens.subtleFill,
                                border = BorderStroke(
                                    1.dp,
                                    if (complete) tokens.accentSage.copy(alpha = 0.45f) else tokens.hairline,
                                ),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (complete) tokens.accentSage else tokens.textSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                    if (medicine.pillPhotos.size < MAX_PILL_PHOTOS) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.surfaceCard,
                            border = BorderStroke(
                                1.dp,
                                if (medicine.pillPhotos.size == 2) tokens.accentAmber.copy(alpha = 0.55f) else tokens.hairline,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                GuidedPillMotionGlyph(
                                    stepIndex = medicine.pillPhotos.size,
                                    size = 62.dp,
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = currentStep.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (medicine.pillPhotos.size == 2) tokens.accentAmber else tokens.accentSage,
                                    )
                                    Text(
                                        text = currentStep.instruction,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textPrimary,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Both sides enrolled across $MAX_PILL_PHOTOS angles for maximum consistency.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.textSecondary,
                        )
                    }
                }

                if (medicine.pillPhotos.isNotEmpty()) {
                    var photoPendingDelete by remember { mutableStateOf<PillPhoto?>(null) }
                    photoPendingDelete?.let { targetPhoto ->
                        AlertDialog(
                            onDismissRequest = { photoPendingDelete = null },
                            containerColor = tokens.dialogBg,
                            titleContentColor = tokens.textPrimary,
                            textContentColor = tokens.textSecondary,
                            title = { Text("Remove pill photo?", style = MaterialTheme.typography.titleLarge) },
                            text = { Text("You can capture a new angle anytime.") },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        onRemovePhoto(targetPhoto)
                                        photoPendingDelete = null
                                    },
                                ) {
                                    Text("Remove", color = tokens.accentCrimson)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { photoPendingDelete = null }) {
                                    Text("Cancel", color = tokens.textPrimary)
                                }
                            },
                        )
                    }

                    val slotTags = listOf(
                        "1 · ${strings.enrollStepFront}",
                        "2 · ${strings.enrollStepTilt}",
                        "3 · ${strings.enrollStepFlipBack}",
                        "4 · ${strings.enrollStepBackTilt}",
                        "5 · ${strings.enrollStepLight}",
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(medicine.pillPhotos, key = { _, p -> p.filePath }) { idx, photo ->
                            Box(
                                modifier = Modifier
                                    .size(144.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            ) {
                                PillPhotoImage(
                                    filePath = photo.filePath,
                                    contentDescription = "Enrolled pill photo ${idx + 1} for ${medicine.name}",
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (photo.imprintText.trim().length >= 2) {
                                    Surface(
                                        color = tokens.accentSage.copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                    ) {
                                        Text(
                                            text = photo.imprintText.trim(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (tokens.isLight) Color.White else Color.Black,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                ) {
                                    Text(
                                        text = slotTags.getOrElse(idx) { "${idx + 1} OF $MAX_PILL_PHOTOS" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .clickable { photoPendingDelete = photo },
                                ) {
                                    AppIcon(
                                        icon = AppIcons.Close,
                                        contentDescription = "Remove photo ${idx + 1}",
                                        size = 18.dp,
                                        tint = Color.White,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.subtleFill,
                        border = BorderStroke(1.dp, tokens.hairline),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 124.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "No pill photos yet — tap below to capture your first angle.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textMuted,
                            )
                        }
                    }
                }

                busyMessage?.let { MinimalBusyStrip(it) }
                infoBanner?.let { MinimalNoticeLine(message = it, accent = tokens.accentSage) }
                error?.let { MinimalNoticeLine(message = it, accent = tokens.accentCrimson) }

                TextButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Delete medicine",
                        color = tokens.accentCrimson.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            val btnStep = enrollmentStepGuide(medicine.pillPhotos.size)
            val stringsBottom = MedAssistStrings.current
            PrimaryWhitePillButton(
                text = when {
                    medicine.pillPhotos.size >= MAX_PILL_PHOTOS -> "All $MAX_PILL_PHOTOS angles saved"
                    medicine.pillPhotos.isEmpty() -> "${stringsBottom.enrollStartGuided} (0/$MAX_PILL_PHOTOS)"
                    else -> "${btnStep.buttonText} (${medicine.pillPhotos.size}/$MAX_PILL_PHOTOS)"
                },
                enabled = busyMessage == null && medicine.pillPhotos.size < MAX_PILL_PHOTOS,
                onClick = onTakePillPhoto,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringsBottom.done, color = tokens.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PillCheckResultScreen(
    result: PillCheckResult,
    expectedMedicineNames: List<String> = emptyList(),
    remainingMedicineNames: List<String> = emptyList(),
    caregiverName: String = "",
    caregiverPhone: String = "",
    onMarkAsTaken: (Medicine) -> Unit,
    onSpeakAgain: () -> Unit,
    onCheckAnother: () -> Unit,
    onScanBottleInstead: () -> Unit,
    onAddRecognizedMedicine: (RecognizedPackInfo) -> Unit = {},
    onBackHome: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    val recognizedPack = result.recognizedPack
    val (mood, statusLabel, accentColor, headline) = when {
        result.expiryWarning != null && result.status == MatchStatus.MATCH -> VerdictVisuals(
            mood = AuraMood.NO_MATCH,
            label = "EXPIRED PACK",
            accent = tokens.accentCrimson,
            headline = "DO NOT TAKE · EXPIRED",
        )
        result.multiPillFindings.size >= 2 && result.status == MatchStatus.MATCH -> VerdictVisuals(
            mood = AuraMood.MATCH,
            label = "MULTI-PILL SPOTLIGHT · ${result.multiPillFindings.size} PILLS",
            accent = tokens.accentSage,
            headline = (result.matchedMedicine?.name ?: "MATCHED PILL").uppercase(),
        )
        result.status == MatchStatus.MATCH -> VerdictVisuals(
            mood = AuraMood.MATCH,
            label = "MATCH",
            accent = tokens.accentSage,
            headline = (result.matchedMedicine?.name ?: "MATCHED PILL").uppercase(),
        )
        result.status == MatchStatus.WRONG_MEDICINE -> VerdictVisuals(
            mood = AuraMood.NO_MATCH,
            label = "WRONG MEDICINE",
            accent = tokens.accentCrimson,
            headline = "NOT THIS PILL",
        )
        result.status == MatchStatus.UNCERTAIN -> VerdictVisuals(
            mood = AuraMood.UNCERTAIN,
            label = "NOT SURE",
            accent = tokens.accentAmber,
            headline = "CHECK THE BOX",
        )
        recognizedPack != null -> VerdictVisuals(
            mood = AuraMood.UNCERTAIN,
            label = "NOT IN YOUR CABINET · IDENTIFIED",
            accent = tokens.accentAmber,
            headline = recognizedPack.parsed.name.uppercase(),
        )
        else -> VerdictVisuals(
            mood = AuraMood.NO_MATCH,
            label = "NO MATCH",
            accent = tokens.accentCrimson,
            headline = "UNKNOWN PILL",
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        AmbientAuraBackground(mood = mood)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                    )
                    Text(
                        text = when (result.checkMethod) {
                            CheckMethod.BOTTLE_OCR -> "Bottle Label OCR · On-device"
                            CheckMethod.NEURAL_PILL -> "CNN + DINOv2 · On-device"
                            CheckMethod.FALLBACK_PILL -> "Color & Shape · On-device"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                    )
                }
                IconButton(onClick = onBackHome, modifier = Modifier.size(48.dp)) {
                    AppIcon(
                        icon = AppIcons.Close,
                        contentDescription = "Close pill check",
                        size = 22.dp,
                        tint = tokens.textPrimary,
                    )
                }
            }

            var verdictRevealed by remember(result.queryPhotoPath, result.status) { mutableStateOf(false) }
            LaunchedEffect(result.queryPhotoPath, result.status) {
                verdictRevealed = true
            }
            val verdictScale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (verdictRevealed) 1f else 0.93f,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.7f,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
                ),
                label = "verdict-scale",
            )
            val verdictAlpha by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (verdictRevealed) 1f else 0f,
                animationSpec = tween(260),
                label = "verdict-alpha",
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.graphicsLayer {
                        scaleX = verdictScale
                        scaleY = verdictScale
                        alpha = verdictAlpha
                    },
                ) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.displaySmall,
                        color = tokens.textPrimary,
                    )
                    result.matchedMedicine?.let { med ->
                        val meta = listOf(med.dose, med.pillType, med.schedule)
                            .filter { it.isNotBlank() }
                            .joinToString("  ·  ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary.copy(alpha = 0.9f),
                            )
                        }
                    }
                    result.expiryWarning?.let { expWarn ->
                        MinimalNoticeLine(
                            message = expWarn,
                            accent = tokens.accentCrimson,
                        )
                    }
                    if (result.status == MatchStatus.WRONG_MEDICINE && expectedMedicineNames.isNotEmpty()) {
                        MinimalNoticeLine(
                            message = "Reminder expects: ${expectedMedicineNames.joinToString(", ")}",
                            accent = tokens.accentCrimson,
                        )
                    }
                    if (result.status != MatchStatus.MATCH || result.expiryWarning != null || result.multiPillFindings.size >= 2) {
                        Text(
                            text = result.spokenSummary,
                            style = MaterialTheme.typography.bodyLarge,
                            color = tokens.textSecondary,
                        )
                    }
                }

                if (recognizedPack != null) {
                    val p = recognizedPack.parsed
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = tokens.surfaceCard,
                        border = BorderStroke(1.dp, tokens.accentAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text(
                                text = "OFFLINE DRUG CATALOG INFO",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.accentAmber,
                            )
                            val titleLine = listOfNotNull(
                                p.brandName.takeIf { it.isNotBlank() }?.let { "Brand: $it" },
                                p.dose.takeIf { it.isNotBlank() },
                                p.pillType.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (titleLine.isNotBlank()) {
                                Text(
                                    text = titleLine,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary,
                                )
                            }
                            if (p.purpose.isNotBlank()) {
                                Text(
                                    text = "Used for: ${p.purpose}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.textSecondary,
                                )
                            }
                            if (p.schedule.isNotBlank()) {
                                Text(
                                    text = "Label directions: ${p.schedule}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                    color = tokens.textMuted,
                                )
                            }
                            recognizedPack.expiryWarning?.let { expWarn ->
                                MinimalNoticeLine(
                                    message = expWarn,
                                    accent = tokens.accentCrimson,
                                )
                            }
                            recognizedPack.allergyConflict?.let { allergy ->
                                MinimalNoticeLine(
                                    message = "Allergy alert: conflicts with your $allergy allergy!",
                                    accent = tokens.accentCrimson,
                                )
                            }
                            recognizedPack.duplicateMedicineName?.let { dupName ->
                                MinimalNoticeLine(
                                    message = "Duplicate ingredient: shares an active ingredient with your saved $dupName.",
                                    accent = tokens.accentAmber,
                                )
                            }
                        }
                    }
                }

                val multiFindings = result.multiPillFindings
                if (multiFindings.size >= 2) {
                    MultiPillSpotlightSection(
                        photoPath = result.queryPhotoPath,
                        findings = multiFindings,
                    )
                } else {
                    val refMed = result.matchedMedicine ?: result.candidates.firstOrNull()?.medicine
                    val refPhotoPath = when {
                        result.checkMethod == CheckMethod.BOTTLE_OCR && refMed != null && refMed.labelPhotoPath.isNotBlank() ->
                            refMed.labelPhotoPath
                        else -> refMed?.pillPhotos?.firstOrNull()?.filePath ?: refMed?.labelPhotoPath?.takeIf { it.isNotBlank() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            PillPhotoImage(
                                filePath = result.queryPhotoPath,
                                contentDescription = if (result.checkMethod == CheckMethod.BOTTLE_OCR) {
                                    "Your captured bottle photo"
                                } else {
                                    "Your captured pill photo"
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(148.dp)
                                    .clip(RoundedCornerShape(16.dp)),
                            )
                            Text(
                                text = "YOUR PHOTO",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary,
                            )
                        }
                        if (!refPhotoPath.isNullOrBlank() && refMed != null && File(refPhotoPath).isFile) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                PillPhotoImage(
                                    filePath = refPhotoPath,
                                    contentDescription = "Saved reference photo for ${refMed.name}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                )
                                val savedPrefix = if (result.checkMethod == CheckMethod.BOTTLE_OCR) "SAVED BOTTLE" else "SAVED"
                                Text(
                                    text = "$savedPrefix · ${refMed.name.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (result.quality.warnings.isNotEmpty()) {
                    result.quality.warnings.forEach { warning ->
                        MinimalNoticeLine(message = warning, accent = tokens.accentAmber)
                    }
                }

                if (result.candidates.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (result.checkMethod == CheckMethod.BOTTLE_OCR) {
                                "MATCHING MEDICINES (LABEL OCR)"
                            } else {
                                "CLOSEST ENROLLED PILLS"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                        )
                        result.candidates.forEach { cand ->
                            val pct = (cand.similarity * 100).toInt()
                            val barColor = if (cand.medicine.id == result.matchedMedicine?.id) {
                                tokens.accentSage
                            } else {
                                tokens.textMuted
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = cand.medicine.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = tokens.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.textSecondary,
                                    )
                                }
                                SlimConfidenceBar(fraction = cand.similarity, accentColor = barColor)
                            }
                        }
                    }
                }

                Text(
                    text = "Always verify against original packaging or pharmacist instructions.",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
                    color = tokens.textMuted,
                )
            }

            Spacer(Modifier.height(14.dp))
            val matchedMed = result.matchedMedicine
            if (result.status == MatchStatus.MATCH && matchedMed != null && result.expiryWarning == null) {
                if (remainingMedicineNames.isNotEmpty()) {
                    MinimalNoticeLine(
                        message = "${remainingMedicineNames.size} more medicine${if (remainingMedicineNames.size == 1) "" else "s"} left in this reminder · Next: ${remainingMedicineNames.first()}",
                        accent = tokens.accentSage,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                val takenCtaText = if (remainingMedicineNames.isNotEmpty()) {
                    "I've taken ${matchedMed.name} · Next (${remainingMedicineNames.size} left)"
                } else {
                    "I've taken ${matchedMed.name}"
                }
                PrimaryWhitePillButton(
                    text = takenCtaText,
                    onClick = { onMarkAsTaken(matchedMed) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HairlinePillButton(
                        text = "Check another",
                        onClick = onCheckAnother,
                        modifier = Modifier.weight(1f),
                    )
                    HairlinePillButton(
                        text = "Speak",
                        icon = AppIcons.Volume,
                        onClick = onSpeakAgain,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                if (recognizedPack != null) {
                    PrimaryWhitePillButton(
                        text = "Add ${recognizedPack.parsed.brandName.ifBlank { recognizedPack.parsed.name }} to My Pills",
                        onClick = { onAddRecognizedMedicine(recognizedPack) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                } else if (result.checkMethod != CheckMethod.BOTTLE_OCR) {
                    PrimaryWhitePillButton(
                        text = "Scan bottle label instead",
                        onClick = onScanBottleInstead,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HairlinePillButton(
                        text = if (result.checkMethod == CheckMethod.BOTTLE_OCR) "Scan another pack" else "Retry pill scan",
                        onClick = if (result.checkMethod == CheckMethod.BOTTLE_OCR) onScanBottleInstead else onCheckAnother,
                        modifier = Modifier.weight(1f),
                    )
                    HairlinePillButton(
                        text = "Speak",
                        icon = AppIcons.Volume,
                        onClick = onSpeakAgain,
                        modifier = Modifier.weight(1f),
                    )
                }
                val cleanPhone = caregiverPhone.trim()
                if (cleanPhone.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    HairlinePillButton(
                        text = if (caregiverName.isNotBlank()) "Call $caregiverName for help" else "Call emergency contact",
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone"))
                            try {
                                context.startActivity(dial)
                            } catch (_: Throwable) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private data class EnrollmentStepGuide(
    val badge: String,
    val shortHint: String,
    val buttonText: String,
    val instruction: String,
)

private fun enrollmentStepGuide(existingPhotoCount: Int): EnrollmentStepGuide = when (existingPhotoCount) {
    0 -> EnrollmentStepGuide(
        badge = "NEXT · SIDE A (FRONT)",
        shortHint = "1 loose pill, Front side up",
        buttonText = "Capture Side A (Front)",
        instruction = "Pop 1 loose pill out of the foil and place it face-up (imprint side) on a plain surface in bright light.",
    )
    1 -> EnrollmentStepGuide(
        badge = "NEXT · SIDE A (ANGLED)",
        shortHint = "Keep Front up, rotate slightly",
        buttonText = "Capture Side A · Angled",
        instruction = "Keep the front side up and rotate or tilt the pill slightly for angle 2.",
    )
    2 -> EnrollmentStepGuide(
        badge = "FLIP PILL · SIDE B (BACK)",
        shortHint = "Flip pill over to Back side",
        buttonText = "Flip & capture Side B",
        instruction = "Flip the pill over to capture the back side so Kura recognizes it from either side.",
    )
    3 -> EnrollmentStepGuide(
        badge = "NEXT · SIDE B (ANGLED)",
        shortHint = "Keep Back up, rotate slightly",
        buttonText = "Capture Side B · Angled",
        instruction = "Keep the back side up and shift angle slightly for stronger consistency.",
    )
    else -> EnrollmentStepGuide(
        badge = "OPTIONAL · EVERYDAY LIGHT",
        shortHint = "One extra everyday angle",
        buttonText = "Add final angle",
        instruction = "Optional 5th photo under everyday room lighting for maximum match consistency.",
    )
}

@Composable
private fun MultiPillSpotlightSection(
    photoPath: String,
    findings: List<DetectedPillFinding>,
) {
    val tokens = MedAssistThemeTokens.colors
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = photoPath) {
        value = withContext(Dispatchers.IO) {
            val file = File(photoPath)
            if (file.isFile) PillMatcher.loadOrientedBitmap(file, maxDimension = 960) else null
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "SPOTLIGHT MAP · ${findings.size} PILLS DETECTED",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
        )

        val bmp = bitmap
        if (bmp != null) {
            val imgAspect = (bmp.width.toFloat() / max(1, bmp.height).toFloat()).coerceIn(0.75f, 1.6f)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(imgAspect)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black),
            ) {
                val boxW = constraints.maxWidth.toFloat()
                val boxH = constraints.maxHeight.toFloat()
                val scale = min(boxW / max(1, bmp.width), boxH / max(1, bmp.height))
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val offsetX = (boxW - drawW) * 0.5f
                val offsetY = (boxH - drawH) * 0.5f

                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Annotated photo highlighting ${findings.size} pills",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Subtle veil so the colored spotlight rings stand out sharply on any table/palm.
                    drawRect(color = Color.Black.copy(alpha = 0.24f))
                    findings.forEach { finding ->
                        val ringColor = when (finding.status) {
                            MatchStatus.MATCH -> tokens.accentSage
                            MatchStatus.WRONG_MEDICINE, MatchStatus.NO_MATCH -> tokens.accentCrimson
                            MatchStatus.UNCERTAIN -> tokens.accentAmber
                        }
                        val cx = offsetX + ((finding.normLeft + finding.normRight) * 0.5f) * drawW
                        val cy = offsetY + ((finding.normTop + finding.normBottom) * 0.5f) * drawH
                        val bw = (finding.normRight - finding.normLeft) * drawW
                        val bh = (finding.normBottom - finding.normTop) * drawH
                        val radius = max(22.dp.toPx(), max(bw, bh) * 0.62f)
                        drawCircle(
                            color = ringColor.copy(alpha = 0.22f),
                            radius = radius + 6.dp.toPx(),
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = ringColor,
                            radius = radius,
                            center = Offset(cx, cy),
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                }

                // Numbered pill markers positioned beside each spotlight circle.
                findings.forEachIndexed { idx, finding ->
                    val badgeColor = when (finding.status) {
                        MatchStatus.MATCH -> tokens.accentSage
                        MatchStatus.WRONG_MEDICINE, MatchStatus.NO_MATCH -> tokens.accentCrimson
                        MatchStatus.UNCERTAIN -> tokens.accentAmber
                    }
                    val cx = offsetX + ((finding.normLeft + finding.normRight) * 0.5f) * drawW
                    val cy = offsetY + finding.normTop * drawH
                    Surface(
                        shape = CircleShape,
                        color = badgeColor,
                        border = BorderStroke(1.5.dp, Color.Black.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (cx - 14f).roundToInt().coerceIn(8, max(8, boxW.toInt() - 40)),
                                    (cy - 28f).roundToInt().coerceIn(8, max(8, boxH.toInt() - 40)),
                                )
                            }
                            .size(26.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (tokens.isLight) Color.White else Color.Black,
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            findings.forEachIndexed { idx, finding ->
                val accent = when (finding.status) {
                    MatchStatus.MATCH -> tokens.accentSage
                    MatchStatus.WRONG_MEDICINE, MatchStatus.NO_MATCH -> tokens.accentCrimson
                    MatchStatus.UNCERTAIN -> tokens.accentAmber
                }
                val titleText = when (finding.status) {
                    MatchStatus.MATCH -> finding.matchedMedicine?.name ?: "Matched pill"
                    MatchStatus.WRONG_MEDICINE -> "Wrong: ${finding.matchedMedicine?.name ?: "Other medicine"}"
                    MatchStatus.UNCERTAIN -> finding.topCandidate?.medicine?.name?.let { "Not sure (closest: $it)" }
                        ?: "Not sure — hold closer by itself"
                    MatchStatus.NO_MATCH -> "Unknown pill — hold closer by itself"
                }
                val badgeText = when (finding.status) {
                    MatchStatus.MATCH -> "MATCH"
                    MatchStatus.WRONG_MEDICINE -> "WRONG"
                    MatchStatus.UNCERTAIN -> "NOT SURE"
                    MatchStatus.NO_MATCH -> "UNKNOWN"
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.surfaceCard,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = accent,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (tokens.isLight) Color.White else Color.Black,
                                )
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.titleMedium,
                                color = tokens.textPrimary,
                            )
                            val sub = listOfNotNull(
                                finding.positionLabel,
                                finding.matchedMedicine?.dose?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.textSecondary,
                            )
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                        )
                    }
                }
            }
        }
    }
}

private data class VerdictVisuals(
    val mood: AuraMood,
    val label: String,
    val accent: Color,
    val headline: String,
)

private fun createPhotoFile(
    context: Context,
    dirName: String,
    prefix: String,
    persistent: Boolean,
): File {
    val root = if (persistent) context.filesDir else context.cacheDir
    val directory = File(root, dirName).apply { mkdirs() }
    return File.createTempFile(prefix, ".jpg", directory)
}

@Preview(name = "Enroll Pill — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun EnrollPillDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        EnrollPillScreen(
            medicine = PreviewSampleData.medicines.first(),
            busyMessage = null,
            infoBanner = null,
            error = null,
            onEditMedicine = {},
            onTakePillPhoto = {},
            onRemovePhoto = {},
            onSpeakDetails = {},
            onDeleteMedicine = {},
            onBack = {},
        )
    }
}

@Preview(name = "Enroll Pill — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun EnrollPillLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        EnrollPillScreen(
            medicine = PreviewSampleData.medicines.first(),
            busyMessage = null,
            infoBanner = null,
            error = null,
            onEditMedicine = {},
            onTakePillPhoto = {},
            onRemovePhoto = {},
            onSpeakDetails = {},
            onDeleteMedicine = {},
            onBack = {},
        )
    }
}

private fun previewMatchResult(): PillCheckResult {
    val med = PreviewSampleData.medicines.first()
    return PillCheckResult(
        queryPhotoPath = "",
        status = MatchStatus.MATCH,
        matchedMedicine = med,
        margin = 0.24f,
        candidates = listOf(
            PillCandidate(
                medicine = med,
                similarity = 0.91f,
                neuralSimilarity = 0.92f,
                colorSimilarity = 0.94f,
                profileSimilarity = 0.88f,
                shapeSimilarity = 0.90f,
                asNormZScore = 6.2f,
            ),
        ),
        quality = ImageQuality(sharpness = 140f, brightness = 155f, glareRatio = 0.02f, warnings = emptyList()),
        cropped = true,
        usedNeuralModel = true,
        spokenSummary = "Confirmed. Metformin 500 mg, take 1 tablet twice daily after meals.",
    )
}

@Preview(name = "Pill Check Result — Obsidian Dark", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun PillCheckResultDarkPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.OBSIDIAN_DARK) {
        PillCheckResultScreen(
            result = previewMatchResult(),
            onMarkAsTaken = {},
            onSpeakAgain = {},
            onCheckAnother = {},
            onScanBottleInstead = {},
            onBackHome = {},
        )
    }
}

@Preview(name = "Pill Check Result — Sage Botanical Light", device = Devices.PHONE, showSystemUi = true)
@Composable
private fun PillCheckResultLightPreview() {
    MedAssistTheme(displayMode = AppDisplayMode.DAYLIGHT_LIGHT) {
        PillCheckResultScreen(
            result = previewMatchResult(),
            onMarkAsTaken = {},
            onSpeakAgain = {},
            onCheckAnother = {},
            onScanBottleInstead = {},
            onBackHome = {},
        )
    }
}
