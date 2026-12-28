package com.medassist.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size as AndroidSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.medassist.app.AppLanguage
import com.medassist.app.LabelParser
import com.medassist.app.LiveFrameSignal
import com.medassist.app.MatchStatus
import com.medassist.app.Medicine
import com.medassist.app.OcrRecognizerFactory
import com.medassist.app.PackScannerHelper
import com.medassist.app.PillMatcher
import com.medassist.app.VoicePhrases
import com.medassist.app.ui.theme.MedAssistThemeTokens
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

enum class LiveCameraMode {
    BOTTLE_LABEL,
    PRESCRIPTION,
    PILL_CAPTURE,
    CHECK_PILL,
    CHECK_BOTTLE,
}

private enum class ReticleState {
    SEARCHING,
    WARNING,
    LOCKED_GREEN,
    MISMATCH_RED,
}

private data class LiveOverlayUiState(
    val reticle: ReticleState = ReticleState.SEARCHING,
    val badge: String = "POSITION IN FRAME",
    val hint: String = "Hover over the pill inside the ring",
    val matchedMedicine: Medicine? = null,
)

@Immutable
data class EnrollmentCoachState(
    val savedCount: Int,
    val maxCount: Int,
    val recommendedCount: Int,
    val stepBadge: String,
    val stepInstruction: String,
    val isFlipStep: Boolean,
    val processing: Boolean,
    val feedbackText: String? = null,
    val feedbackIsError: Boolean = false,
)

/**
 * Full-screen embedded CameraX viewfinder for Kura.
 *
 * - Shares one ViewPort across Preview, ImageCapture, and 720p ImageAnalysis via UseCaseGroup
 *   so the on-screen ring matches the analyzed field of view.
 * - Creates and disposes executor & ML Kit client strictly inside DisposableEffect(lifecycleOwner, mode)
 *   while reading reactive medicines/expected lists via rememberUpdatedState.
 * - Uses provisional spoken cues during live hover; authoritative match confirmation happens
 *   on the high-res PillCheckResultScreen.
 */
@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun LiveCameraScreen(
    mode: LiveCameraMode,
    title: String,
    subtitle: String,
    medicines: List<Medicine>,
    expectedMedicines: List<Medicine> = emptyList(),
    language: AppLanguage = AppLanguage.ENGLISH,
    chineseOcrEnabled: Boolean = false,
    canCheckByPill: Boolean = true,
    enrollmentCoach: EnrollmentCoachState? = null,
    onFinishEnrollment: (() -> Unit)? = null,
    onSwitchCheckMode: ((LiveCameraMode) -> Unit)? = null,
    createOutputFile: () -> File,
    onSpeakCue: (String) -> Unit,
    onPhotoCaptured: (File, String, String, PillMatcher.LiveFeatureAccumulator?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val tokens = MedAssistThemeTokens.colors
    val strings = MedAssistStrings.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val currentMedicines by rememberUpdatedState(medicines)
    val currentExpected by rememberUpdatedState(expectedMedicines)
    val currentLanguage by rememberUpdatedState(language)

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    // Re-check camera permission when returning from Android App Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) hasPermission = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasPermission) {
        CameraPermissionGate(
            deniedOnce = permissionDeniedOnce,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onBack = onBack,
        )
        return
    }

    var uiState by remember(mode) {
        mutableStateOf(
            when (mode) {
                LiveCameraMode.BOTTLE_LABEL -> LiveOverlayUiState(
                    reticle = ReticleState.SEARCHING,
                    badge = "ALIGN LABEL",
                    hint = "Hold the medicine label flat inside the frame",
                )
                LiveCameraMode.PRESCRIPTION -> LiveOverlayUiState(
                    reticle = ReticleState.SEARCHING,
                    badge = "ALIGN PRESCRIPTION",
                    hint = "Keep the doctor's prescription list flat inside the frame",
                )
                LiveCameraMode.PILL_CAPTURE -> LiveOverlayUiState(
                    reticle = ReticleState.SEARCHING,
                    badge = "CENTER 1 LOOSE PILL",
                    hint = "Place 1 loose pill (out of foil) inside the ring",
                )
                LiveCameraMode.CHECK_PILL -> LiveOverlayUiState(
                    reticle = ReticleState.SEARCHING,
                    badge = expectedBadgeLabel(expectedMedicines, isBottle = false),
                    hint = "Ring turns green when your pill looks right — tap to confirm",
                )
                LiveCameraMode.CHECK_BOTTLE -> LiveOverlayUiState(
                    reticle = ReticleState.SEARCHING,
                    badge = expectedBadgeLabel(expectedMedicines, isBottle = true),
                    hint = "Point at bottle, box, or blister back — reads barcode & foil",
                )
            },
        )
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val isPillMode = mode == LiveCameraMode.PILL_CAPTURE || mode == LiveCameraMode.CHECK_PILL
    val isCheckMode = mode == LiveCameraMode.CHECK_PILL || mode == LiveCameraMode.CHECK_BOTTLE
    var macroZoomEnabled by remember(mode) { mutableStateOf(isPillMode) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var autoCaptureEnabled by remember(mode) { mutableStateOf(isCheckMode) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    val lastLiveOcrText = remember { AtomicReference("") }
    val lastLiveBarcode = remember { AtomicReference("") }
    val lastLiveFeatures = remember { AtomicReference<PillMatcher.LiveFeatureAccumulator?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(750L)
            focusTapOffset = null
        }
    }

    // Trigger haptic & provisional voice cue once when locking into green/red.
    var prevReticle by remember { mutableStateOf(ReticleState.SEARCHING) }
    var lastSpokenLockKey by remember { mutableStateOf("") }
    LaunchedEffect(uiState.reticle, uiState.matchedMedicine?.id) {
        if (uiState.reticle == ReticleState.LOCKED_GREEN && prevReticle != ReticleState.LOCKED_GREEN) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (mode == LiveCameraMode.CHECK_PILL || mode == LiveCameraMode.CHECK_BOTTLE) {
                val med = uiState.matchedMedicine
                if (med != null) {
                    val key = "provisional_${mode.name}_${med.id}"
                    if (lastSpokenLockKey != key) {
                        lastSpokenLockKey = key
                        onSpeakCue(VoicePhrases.liveProvisionalMatch(currentLanguage, med.name, med.dose))
                    }
                }
            }
        } else if (uiState.reticle == ReticleState.MISMATCH_RED && prevReticle != ReticleState.MISMATCH_RED) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (mode == LiveCameraMode.CHECK_PILL || mode == LiveCameraMode.CHECK_BOTTLE) {
                val key = "mismatch_${uiState.badge}"
                if (lastSpokenLockKey != key) {
                    lastSpokenLockKey = key
                    onSpeakCue(uiState.hint)
                }
            }
        } else if (uiState.reticle == ReticleState.SEARCHING) {
            lastSpokenLockKey = ""
        }
        prevReticle = uiState.reticle
    }

    DisposableEffect(lifecycleOwner, mode, chineseOcrEnabled) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val mlKitRecognizer = OcrRecognizerFactory.create(chineseOcrEnabled)
        val barcodeScanner = PackScannerHelper.createBarcodeScanner()
        val disposed = AtomicBoolean(false)

        val lastAnalysisMs = AtomicLong(0L)
        val ocrInFlight = AtomicBoolean(false)
        var consecutiveKey = ""
        var consecutiveCount = 0
        var transientMissCount = 0
        var liveFeatureEma: PillMatcher.LiveFeatureAccumulator? = null

        val bindCameraRunnable = Runnable {
            if (disposed.get()) return@Runnable
            runCatching {
                val provider = providerFuture.get()
                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            AndroidSize(1280, 720),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val capture = ImageCapture.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    if (disposed.get()) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    val now = System.currentTimeMillis()
                    val minIntervalMs = when (mode) {
                        LiveCameraMode.CHECK_PILL -> 260L
                        LiveCameraMode.CHECK_BOTTLE -> 220L
                        LiveCameraMode.BOTTLE_LABEL, LiveCameraMode.PRESCRIPTION -> 250L
                        LiveCameraMode.PILL_CAPTURE -> 200L
                    }
                    if (now - lastAnalysisMs.get() < minIntervalMs) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastAnalysisMs.set(now)

                    // Fast Y-plane quality check (<1ms, zero bitmap allocation) for OCR/barcode modes.
                    if (mode == LiveCameraMode.BOTTLE_LABEL ||
                        mode == LiveCameraMode.PRESCRIPTION ||
                        mode == LiveCameraMode.CHECK_BOTTLE
                    ) {
                        val lumaQuality = assessLumaPlaneQuality(imageProxy)
                        if (lumaQuality.brightness < 46f) {
                            imageProxy.close()
                            transientMissCount++
                            if (transientMissCount >= 2) {
                                consecutiveKey = ""
                                consecutiveCount = 0
                                mainHandler.post {
                                    uiState = LiveOverlayUiState(
                                        reticle = ReticleState.WARNING,
                                        badge = "LOW LIGHT",
                                        hint = "Turn on flash or move to brighter light",
                                    )
                                }
                            }
                            return@setAnalyzer
                        }
                        if (mode != LiveCameraMode.CHECK_BOTTLE && lumaQuality.sharpness < 18f) {
                            imageProxy.close()
                            transientMissCount++
                            if (transientMissCount >= 2) {
                                mainHandler.post {
                                    uiState = LiveOverlayUiState(
                                        reticle = ReticleState.WARNING,
                                        badge = "HOLD STEADY",
                                        hint = "Hold steady so the printed text is sharp",
                                    )
                                }
                            }
                            return@setAnalyzer
                        }
                        val mediaImage = imageProxy.image
                        if (mediaImage == null || !ocrInFlight.compareAndSet(false, true)) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val rotation = imageProxy.imageInfo.rotationDegrees
                        val input = InputImage.fromMediaImage(mediaImage, rotation)

                        if (mode == LiveCameraMode.BOTTLE_LABEL || mode == LiveCameraMode.PRESCRIPTION) {
                            val pendingTasks = AtomicInteger(if (mode == LiveCameraMode.BOTTLE_LABEL) 2 else 1)
                            fun markTaskDone() {
                                if (pendingTasks.decrementAndGet() == 0) {
                                    imageProxy.close()
                                    ocrInFlight.set(false)
                                }
                            }
                            if (mode == LiveCameraMode.BOTTLE_LABEL) {
                                barcodeScanner.process(input)
                                    .addOnSuccessListener { codes ->
                                        if (disposed.get()) return@addOnSuccessListener
                                        val productCode = PackScannerHelper.extractProductBarcode(codes)
                                        if (productCode.isNotEmpty()) {
                                            lastLiveBarcode.set(productCode)
                                        }
                                    }
                                    .addOnCompleteListener { markTaskDone() }
                            }
                            mlKitRecognizer.process(input)
                                .addOnSuccessListener { result ->
                                    if (disposed.get()) return@addOnSuccessListener
                                    transientMissCount = 0
                                    val structured = result.textBlocks
                                        .flatMap { it.lines }
                                        .joinToString("\n") { it.text.trim() }
                                        .ifBlank { result.text }
                                    if (mode == LiveCameraMode.PRESCRIPTION) {
                                        val items = LabelParser.parsePrescription(structured)
                                        val locked = items.isNotEmpty()
                                        if (locked) lastLiveOcrText.set(structured)
                                        mainHandler.post {
                                            uiState = if (locked) {
                                                LiveOverlayUiState(
                                                    reticle = ReticleState.LOCKED_GREEN,
                                                    badge = "FOUND ${items.size} MEDICINE${if (items.size == 1) "" else "S"}",
                                                    hint = "Tap the green shutter to import prescription",
                                                )
                                            } else {
                                                LiveOverlayUiState(
                                                    reticle = ReticleState.SEARCHING,
                                                    badge = "ALIGN PRESCRIPTION",
                                                    hint = "Keep the medication list clear and inside the frame",
                                                )
                                            }
                                        }
                                    } else {
                                        val parsed = LabelParser.parse(structured)
                                        val liveCode = lastLiveBarcode.get()
                                        val hasLabelSignal = parsed.dose.isNotBlank() ||
                                            (!parsed.nameLowConfidence && parsed.name.length >= 4)
                                        if (hasLabelSignal) {
                                            lastLiveOcrText.set(structured)
                                        }
                                        val detectedPreview = listOf(parsed.name, parsed.dose)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                        mainHandler.post {
                                            uiState = if (hasLabelSignal || liveCode.isNotEmpty()) {
                                                LiveOverlayUiState(
                                                    reticle = ReticleState.LOCKED_GREEN,
                                                    badge = when {
                                                        detectedPreview.isNotBlank() && liveCode.isNotEmpty() ->
                                                            "BARCODE + ${detectedPreview.uppercase()}"
                                                        detectedPreview.isNotBlank() ->
                                                            "FOUND · ${detectedPreview.uppercase()}"
                                                        liveCode.isNotEmpty() ->
                                                            "BARCODE READY · $liveCode"
                                                        else -> "LABEL CLEAR · READY"
                                                    },
                                                    hint = "Tap the green shutter to capture bottle or blister pack",
                                                )
                                            } else {
                                                LiveOverlayUiState(
                                                    reticle = ReticleState.SEARCHING,
                                                    badge = "ALIGN LABEL OR BARCODE",
                                                    hint = "Center the medicine name, dose, or blister barcode in frame",
                                                )
                                            }
                                        }
                                    }
                                }
                                .addOnCompleteListener { markTaskDone() }
                            return@setAnalyzer
                        }

                        // CHECK_BOTTLE: Zero-copy barcode-first fast path + live CLAHE foil fallback on glare.
                        val expectedList = currentExpected
                        val expectedIds = expectedList.map { it.id }.toSet()

                        fun finishBottleAnalysis() {
                            imageProxy.close()
                            ocrInFlight.set(false)
                        }

                        fun handleBottleOcrResult(structured: String) {
                            if (structured.length < 4) {
                                transientMissCount++
                                if (transientMissCount >= 2) {
                                    consecutiveKey = ""
                                    consecutiveCount = 0
                                    mainHandler.post {
                                        uiState = LiveOverlayUiState(
                                            reticle = ReticleState.SEARCHING,
                                            badge = expectedBadgeLabel(expectedList, isBottle = true),
                                            hint = "Point at bottle, box, or blister back (barcode or text)",
                                        )
                                    }
                                }
                                return
                            }
                            transientMissCount = 0
                            lastLiveOcrText.set(structured)
                            val match = LabelParser.matchBottleOcr(
                                rawOcrText = structured,
                                medicines = currentMedicines,
                                expectedMedicineIds = expectedIds,
                                language = currentLanguage,
                            )
                            val med = match.matchedMedicine
                            val frameKey = when {
                                match.status == MatchStatus.MATCH && med != null -> "BM:${med.id}"
                                match.status == MatchStatus.WRONG_MEDICINE && med != null -> "BW:${med.id}"
                                match.status == MatchStatus.NO_MATCH -> "BNO"
                                else -> "BUNC"
                            }
                            if (frameKey == consecutiveKey) {
                                consecutiveCount++
                            } else {
                                consecutiveKey = frameKey
                                consecutiveCount = 1
                            }
                            val next = when {
                                match.status == MatchStatus.MATCH && med != null && consecutiveCount >= 2 -> {
                                    val qtyDose = listOf(med.formattedQuantity(), med.dose)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    LiveOverlayUiState(
                                        reticle = ReticleState.LOCKED_GREEN,
                                        badge = "PACK · ${med.name.uppercase()}",
                                        hint = "Take $qtyDose — hold steady or tap to confirm",
                                        matchedMedicine = med,
                                    )
                                }
                                match.status == MatchStatus.WRONG_MEDICINE && med != null && consecutiveCount >= 2 -> {
                                    LiveOverlayUiState(
                                        reticle = ReticleState.MISMATCH_RED,
                                        badge = "WRONG PACK",
                                        hint = match.spokenSummary,
                                        matchedMedicine = med,
                                    )
                                }
                                match.status == MatchStatus.NO_MATCH && consecutiveCount >= 2 -> {
                                    LiveOverlayUiState(
                                        reticle = ReticleState.MISMATCH_RED,
                                        badge = "UNRECOGNIZED PACK",
                                        hint = "Label does not match your saved medicines",
                                    )
                                }
                                else -> {
                                    LiveOverlayUiState(
                                        reticle = ReticleState.WARNING,
                                        badge = "READING PACK...",
                                        hint = "Hold steady — matching barcode & label against your medicines",
                                    )
                                }
                            }
                            mainHandler.post { uiState = next }
                        }

                        fun runLivePackOcr() {
                            mlKitRecognizer.process(input)
                                .addOnSuccessListener { result ->
                                    if (disposed.get()) {
                                        finishBottleAnalysis()
                                        return@addOnSuccessListener
                                    }
                                    val structured = result.textBlocks
                                        .flatMap { it.lines }
                                        .joinToString("\n") { it.text.trim() }
                                        .ifBlank { result.text }
                                    val initialMatch = if (structured.length >= 4) {
                                        LabelParser.matchBottleOcr(
                                            rawOcrText = structured,
                                            medicines = currentMedicines,
                                            expectedMedicineIds = expectedIds,
                                            language = currentLanguage,
                                        )
                                    } else {
                                        null
                                    }
                                    val needsFoilClahe = initialMatch?.status != MatchStatus.MATCH &&
                                        initialMatch?.status != MatchStatus.WRONG_MEDICINE &&
                                        (lumaQuality.glareRatio > 0.10f || structured.length < 16)

                                    if (!needsFoilClahe) {
                                        handleBottleOcrResult(structured)
                                        finishBottleAnalysis()
                                        return@addOnSuccessListener
                                    }

                                    // Shiny foil glare fallback right in live preview (only on missed/glary frames).
                                    val enhancedBitmap = try {
                                        val raw = imageProxy.toBitmap()
                                        val upright = rotateBitmapIfNeeded(raw, rotation)
                                        val enhanced = PackScannerHelper.enhanceFoilForOcr(upright, maxDimension = 720)
                                        if (upright !== raw) raw.recycle()
                                        upright.recycle()
                                        enhanced
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    imageProxy.close()

                                    if (enhancedBitmap == null || disposed.get()) {
                                        enhancedBitmap?.recycle()
                                        handleBottleOcrResult(structured)
                                        ocrInFlight.set(false)
                                        return@addOnSuccessListener
                                    }
                                    mlKitRecognizer.process(InputImage.fromBitmap(enhancedBitmap, 0))
                                        .addOnSuccessListener { enhResult ->
                                            if (disposed.get()) return@addOnSuccessListener
                                            val enhText = enhResult.textBlocks
                                                .flatMap { it.lines }
                                                .joinToString("\n") { it.text.trim() }
                                                .ifBlank { enhResult.text }
                                            val merged = PackScannerHelper.mergeOcrPassTexts(structured, enhText)
                                            handleBottleOcrResult(merged)
                                        }
                                        .addOnFailureListener {
                                            if (!disposed.get()) handleBottleOcrResult(structured)
                                        }
                                        .addOnCompleteListener {
                                            enhancedBitmap.recycle()
                                            ocrInFlight.set(false)
                                        }
                                }
                                .addOnFailureListener {
                                    finishBottleAnalysis()
                                }
                        }

                        barcodeScanner.process(input)
                            .addOnSuccessListener { codes ->
                                if (disposed.get()) {
                                    finishBottleAnalysis()
                                    return@addOnSuccessListener
                                }
                                val productCode = PackScannerHelper.extractProductBarcode(codes)
                                if (productCode.isNotEmpty()) {
                                    lastLiveBarcode.set(productCode)
                                    val barcodeMatch = LabelParser.matchPackBarcode(
                                        rawBarcode = productCode,
                                        medicines = currentMedicines,
                                        expectedMedicineIds = expectedIds,
                                        language = currentLanguage,
                                    )
                                    if (barcodeMatch != null && barcodeMatch.matchedMedicine != null) {
                                        transientMissCount = 0
                                        val med = barcodeMatch.matchedMedicine
                                        val next = when {
                                            barcodeMatch.expiryWarning != null -> LiveOverlayUiState(
                                                reticle = ReticleState.MISMATCH_RED,
                                                badge = "EXPIRED PACK · ${med.name.uppercase()}",
                                                hint = barcodeMatch.expiryWarning,
                                                matchedMedicine = med,
                                            )
                                            barcodeMatch.status == MatchStatus.WRONG_MEDICINE -> LiveOverlayUiState(
                                                reticle = ReticleState.MISMATCH_RED,
                                                badge = "WRONG PACK · BARCODE",
                                                hint = barcodeMatch.spokenSummary,
                                                matchedMedicine = med,
                                            )
                                            else -> {
                                                val qtyDose = listOf(med.formattedQuantity(), med.dose)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                                LiveOverlayUiState(
                                                    reticle = ReticleState.LOCKED_GREEN,
                                                    badge = "BARCODE · ${med.name.uppercase()}",
                                                    hint = "Take $qtyDose — hold steady or tap to confirm",
                                                    matchedMedicine = med,
                                                )
                                            }
                                        }
                                        mainHandler.post { uiState = next }
                                        finishBottleAnalysis()
                                        return@addOnSuccessListener
                                    }
                                }
                                runLivePackOcr()
                            }
                            .addOnFailureListener {
                                if (disposed.get()) {
                                    finishBottleAnalysis()
                                } else {
                                    runLivePackOcr()
                                }
                            }
                        return@setAnalyzer
                    }

                    // PILL_CAPTURE / CHECK_PILL path: convert to upright bitmap and recycle promptly.
                    val upright: Bitmap? = try {
                        val raw = imageProxy.toBitmap()
                        val rotated = rotateBitmapIfNeeded(raw, imageProxy.imageInfo.rotationDegrees)
                        if (rotated !== raw) raw.recycle()
                        rotated
                    } catch (_: Throwable) {
                        null
                    } finally {
                        imageProxy.close()
                    }
                    if (upright == null || disposed.get()) {
                        upright?.recycle()
                        return@setAnalyzer
                    }

                    try {
                        when (mode) {
                            LiveCameraMode.PILL_CAPTURE -> {
                                val frame = PillMatcher.assessLivePillFrame(upright)
                                try {
                                    val multiPillDetected = frame.cropResult.cropped && frame.cropResult.detectedPillCount >= 2
                                    if (frame.signal == LiveFrameSignal.READY && !multiPillDetected) {
                                        transientMissCount = 0
                                    } else {
                                        transientMissCount++
                                    }
                                    if ((frame.signal == LiveFrameSignal.READY && !multiPillDetected) || transientMissCount >= 2) {
                                        val next = when {
                                            multiPillDetected -> LiveOverlayUiState(
                                                reticle = ReticleState.WARNING,
                                                badge = "MULTIPLE PILLS (${frame.cropResult.detectedPillCount})",
                                                hint = "Place just 1 pill inside the ring to enroll",
                                            )
                                            frame.signal == LiveFrameSignal.READY -> LiveOverlayUiState(
                                                reticle = ReticleState.LOCKED_GREEN,
                                                badge = "PILL LOCKED · READY",
                                                hint = "Tap the green shutter to capture",
                                            )
                                            frame.signal == LiveFrameSignal.WARNING -> LiveOverlayUiState(
                                                reticle = ReticleState.WARNING,
                                                badge = "ADJUST LIGHTING",
                                                hint = frame.message,
                                            )
                                            else -> LiveOverlayUiState(
                                                reticle = ReticleState.SEARCHING,
                                                badge = "CENTER PILL",
                                                hint = frame.message,
                                            )
                                        }
                                        mainHandler.post { uiState = next }
                                    }
                                } finally {
                                    frame.recycleBitmaps(upright)
                                }
                            }

                            LiveCameraMode.CHECK_PILL -> {
                                val expectedList = currentExpected
                                val expectedIds = expectedList.map { it.id }.toSet()
                                val frame = PillMatcher.assessLivePillFrame(upright)
                                try {
                                    if (frame.signal != LiveFrameSignal.READY) {
                                        transientMissCount++
                                        // 2-frame hysteresis grace window: ignore brief focus-hunting dips
                                        // instead of wiping the EMA and flickering the green lock.
                                        if (transientMissCount < 3 && liveFeatureEma != null) {
                                            return@setAnalyzer
                                        }
                                        consecutiveKey = ""
                                        consecutiveCount = 0
                                        liveFeatureEma = null
                                        lastLiveFeatures.set(null)
                                        val next = LiveOverlayUiState(
                                            reticle = if (frame.signal == LiveFrameSignal.WARNING) {
                                                ReticleState.WARNING
                                            } else {
                                                ReticleState.SEARCHING
                                            },
                                            badge = if (frame.signal == LiveFrameSignal.WARNING) {
                                                "ADJUST VIEW"
                                            } else {
                                                expectedBadgeLabel(expectedList, isBottle = false)
                                            },
                                            hint = frame.message,
                                        )
                                        mainHandler.post { uiState = next }
                                        return@setAnalyzer
                                    }

                                    transientMissCount = 0
                                    // Multi-frame EMA fusion smooths out hand-shake and focus-hunting jitter.
                                    val freshFeatures = PillMatcher.extractLiveFeatures(context, frame.cropResult)
                                    val smoothedFeatures = PillMatcher.blendLiveFeatures(liveFeatureEma, freshFeatures)
                                    liveFeatureEma = smoothedFeatures
                                    lastLiveFeatures.set(smoothedFeatures)

                                    val check = PillMatcher.matchLiveFeatures(
                                        features = smoothedFeatures,
                                        cropped = frame.cropResult.cropped,
                                        quality = frame.quality,
                                        medicines = currentMedicines,
                                        expectedMedicineIds = expectedIds,
                                        language = currentLanguage,
                                    ) ?: return@setAnalyzer

                                    val matched = check.matchedMedicine
                                    val topSim = check.candidates.firstOrNull()?.similarity ?: 0f
                                    // Require a small +0.02f cushion above MATCH_THRESHOLD before flashing green
                                    // so razor-edge live frames don't promise MATCH and flip to NOT SURE on shutter.
                                    val liveMatchConfident = check.status == MatchStatus.MATCH &&
                                        matched != null &&
                                        topSim >= (PillMatcher.MATCH_THRESHOLD + 0.02f)
                                    val frameKey = when {
                                        liveMatchConfident -> "M:${matched.id}"
                                        check.status == MatchStatus.WRONG_MEDICINE && matched != null -> "W:${matched.id}"
                                        check.status == MatchStatus.NO_MATCH -> "NO_MATCH"
                                        else -> "UNCERTAIN"
                                    }
                                    if (frameKey == consecutiveKey) {
                                        consecutiveCount++
                                    } else if (frameKey == "UNCERTAIN" && consecutiveKey.startsWith("M:") && consecutiveCount >= 2) {
                                        // Single-frame uncertain dip while locked green: keep EMA steady without flicker.
                                        return@setAnalyzer
                                    } else {
                                        consecutiveKey = frameKey
                                        consecutiveCount = 1
                                    }

                                    val next: LiveOverlayUiState = when {
                                        liveMatchConfident && consecutiveCount >= 2 -> {
                                            val dosePart = if (matched.dose.isNotBlank()) " · ${matched.dose}" else ""
                                            LiveOverlayUiState(
                                                reticle = ReticleState.LOCKED_GREEN,
                                                badge = "LOOKS LIKE ${matched.name.uppercase()}",
                                                hint = "${matched.name}$dosePart — hold steady or tap to confirm",
                                                matchedMedicine = matched,
                                            )
                                        }
                                        check.status == MatchStatus.WRONG_MEDICINE && matched != null && consecutiveCount >= 2 -> {
                                            LiveOverlayUiState(
                                                reticle = ReticleState.MISMATCH_RED,
                                                badge = "WRONG MEDICINE",
                                                hint = check.spokenSummary,
                                                matchedMedicine = matched,
                                            )
                                        }
                                        check.status == MatchStatus.NO_MATCH && consecutiveCount >= 2 -> {
                                            LiveOverlayUiState(
                                                reticle = ReticleState.MISMATCH_RED,
                                                badge = "NO MATCH",
                                                hint = check.spokenSummary,
                                            )
                                        }
                                        else -> {
                                            LiveOverlayUiState(
                                                reticle = ReticleState.WARNING,
                                                badge = "CHECKING PILL...",
                                                hint = "Hold steady — verifying against your saved pills",
                                            )
                                        }
                                    }
                                    mainHandler.post { uiState = next }
                                } finally {
                                    frame.recycleBitmaps(upright)
                                }
                            }
                            LiveCameraMode.BOTTLE_LABEL,
                            LiveCameraMode.PRESCRIPTION,
                            LiveCameraMode.CHECK_BOTTLE,
                            -> Unit
                        }
                    } finally {
                        upright.recycle()
                    }
                }

                // Bind with shared ViewPort when PreviewView has layout dimensions so Preview,
                // ImageCapture, and ImageAnalysis all share one aligned field of view.
                fun bindWithViewport() {
                    if (disposed.get()) return
                    provider.unbindAll()
                    val groupBuilder = UseCaseGroup.Builder()
                        .addUseCase(preview)
                        .addUseCase(capture)
                        .addUseCase(analysis)
                    previewView.viewPort?.let { groupBuilder.setViewPort(it) }
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        groupBuilder.build(),
                    )
                    boundCamera = camera
                    imageCapture = capture
                    hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                    val deviceMaxZoom = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                    maxZoomRatio = deviceMaxZoom
                    // Apply comfortable 1.5x macro zoom in pill modes so phones focus sharply without casting shadows.
                    val initialZoom = if (isPillMode && deviceMaxZoom >= 1.5f) 1.5f else 1.0f
                    macroZoomEnabled = initialZoom > 1.05f
                    camera.cameraControl.setZoomRatio(initialZoom)
                    // Lock initial AF/AE onto the center reticle area (auto-cancels so continuous AF stays nimble).
                    val centerPoint = previewView.meteringPointFactory.createPoint(
                        previewView.width * 0.5f,
                        previewView.height * 0.46f,
                    )
                    val afAction = FocusMeteringAction.Builder(
                        centerPoint,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                    ).setAutoCancelDuration(3L, TimeUnit.SECONDS).build()
                    camera.cameraControl.startFocusAndMetering(afAction)
                    cameraError = null
                }

                if (previewView.viewPort != null) {
                    bindWithViewport()
                } else {
                    previewView.post {
                        try {
                            bindWithViewport()
                        } catch (_: Throwable) {
                        }
                    }
                }
            }.onFailure { err ->
                Log.e("LiveCameraScreen", "CameraX bind failed", err)
                cameraError = "Could not start camera on this device."
            }
        }

        providerFuture.addListener(bindCameraRunnable, mainExecutor)

        onDispose {
            disposed.set(true)
            if (providerFuture.isDone) {
                try {
                    providerFuture.get().unbindAll()
                } catch (_: Throwable) {
                }
            }
            // Close ML Kit clients on the same single-thread analysis executor so no in-flight frame races close().
            try {
                analysisExecutor.execute {
                    try {
                        mlKitRecognizer.close()
                    } catch (_: Throwable) {
                    }
                    try {
                        barcodeScanner.close()
                    } catch (_: Throwable) {
                    }
                }
            } catch (_: Throwable) {
                try {
                    mlKitRecognizer.close()
                } catch (_: Throwable) {
                }
                try {
                    barcodeScanner.close()
                } catch (_: Throwable) {
                }
            }
            analysisExecutor.shutdown()
        }
    }

    val ringColor by animateColorAsState(
        targetValue = when (uiState.reticle) {
            ReticleState.LOCKED_GREEN -> Color(0xFF7ED98A)
            ReticleState.WARNING -> tokens.accentAmber
            ReticleState.MISMATCH_RED -> tokens.accentCrimson
            ReticleState.SEARCHING -> Color(0xFFF4F3EF).copy(alpha = 0.85f)
        },
        animationSpec = tween(260),
        label = "reticle-color",
    )

    fun captureHighResPhoto() {
        val capture = imageCapture ?: return
        if (capturing) return
        capturing = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val outFile = createOutputFile()
        val options = ImageCapture.OutputFileOptions.Builder(outFile).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    capturing = false
                    onPhotoCaptured(
                        outFile,
                        lastLiveOcrText.get(),
                        lastLiveBarcode.get(),
                        if (mode == LiveCameraMode.CHECK_PILL) lastLiveFeatures.get() else null,
                    )
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    outFile.delete()
                    cameraError = "Could not capture photo. Please try again."
                }
            },
        )
    }

    // Re-trigger center AF/AE after each saved guided-enrollment angle so refocusing after flipping is instant.
    LaunchedEffect(enrollmentCoach?.savedCount) {
        val count = enrollmentCoach?.savedCount ?: return@LaunchedEffect
        val cam = boundCamera ?: return@LaunchedEffect
        if (count > 0 && previewView.width > 0 && previewView.height > 0) {
            val pt = previewView.meteringPointFactory.createPoint(
                previewView.width * 0.5f,
                previewView.height * 0.46f,
            )
            val action = FocusMeteringAction.Builder(
                pt,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
            ).setAutoCancelDuration(3L, TimeUnit.SECONDS).build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    // Steady hands-free auto-capture when locked green in Check modes (zero thumb-shake blur).
    LaunchedEffect(uiState.reticle, uiState.matchedMedicine?.id, autoCaptureEnabled, capturing, enrollmentCoach?.processing) {
        val coachBusy = enrollmentCoach?.processing == true
        if (autoCaptureEnabled &&
            !capturing &&
            !coachBusy &&
            imageCapture != null &&
            uiState.reticle == ReticleState.LOCKED_GREEN &&
            (!isCheckMode || uiState.matchedMedicine != null)
        ) {
            delay(750L)
            if (autoCaptureEnabled && !capturing && enrollmentCoach?.processing != true && uiState.reticle == ReticleState.LOCKED_GREEN) {
                captureHighResPhoto()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(boundCamera) {
                detectTapGestures { offset ->
                    val cam = boundCamera ?: return@detectTapGestures
                    focusTapOffset = offset
                    val pt = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                    val action = FocusMeteringAction.Builder(
                        pt,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                    ).setAutoCancelDuration(3L, TimeUnit.SECONDS).build()
                    cam.cameraControl.startFocusAndMetering(action)
                }
            },
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )

        focusTapOffset?.let { tap ->
            Box(
                modifier = Modifier
                    .offset { IntOffset((tap.x - 36f).roundToInt(), (tap.y - 36f).roundToInt()) }
                    .size(72.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.78f),
                            0.24f to Color.Black.copy(alpha = 0.14f),
                            0.68f to Color.Black.copy(alpha = 0.18f),
                            1.0f to Color.Black.copy(alpha = 0.90f),
                        ),
                    ),
                ),
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 52.dp),
        ) {
            if (mode == LiveCameraMode.BOTTLE_LABEL ||
                mode == LiveCameraMode.CHECK_BOTTLE ||
                mode == LiveCameraMode.PRESCRIPTION
            ) {
                LabelViewfinderReticle(color = ringColor, locked = uiState.reticle == ReticleState.LOCKED_GREEN)
            } else {
                val activeCoach = enrollmentCoach?.takeIf { mode == LiveCameraMode.PILL_CAPTURE }
                val effectiveRingColor = if (activeCoach?.isFlipStep == true && uiState.reticle != ReticleState.LOCKED_GREEN) {
                    tokens.accentAmber
                } else {
                    ringColor
                }
                PillViewfinderRing(
                    color = effectiveRingColor,
                    locked = uiState.reticle == ReticleState.LOCKED_GREEN,
                    enrollmentCoach = activeCoach,
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                ) {
                    AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = Color.White)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (hasFlashUnit) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            boundCamera?.cameraControl?.enableTorch(next)
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (torchEnabled) Color(0xFFF4F3EF) else Color.Black.copy(alpha = 0.56f),
                            )
                            .border(
                                1.dp,
                                if (torchEnabled) Color(0xFFF4F3EF) else Color.White.copy(alpha = 0.24f),
                                CircleShape,
                            ),
                    ) {
                        AppIcon(
                            icon = AppIcons.Sun,
                            contentDescription = if (torchEnabled) "Turn off flash" else "Turn on flash",
                            size = 20.dp,
                            tint = if (torchEnabled) Color.Black else Color.White,
                        )
                    }
                } else {
                    Spacer(Modifier.size(44.dp))
                }
            }

            if (onSwitchCheckMode != null &&
                (mode == LiveCameraMode.CHECK_PILL || mode == LiveCameraMode.CHECK_BOTTLE)
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckModeToggleChip(
                        label = "Pill",
                        selected = mode == LiveCameraMode.CHECK_PILL,
                        enabled = canCheckByPill,
                        onClick = { onSwitchCheckMode(LiveCameraMode.CHECK_PILL) },
                    )
                    CheckModeToggleChip(
                        label = "Pack / Bottle",
                        selected = mode == LiveCameraMode.CHECK_BOTTLE,
                        enabled = true,
                        onClick = { onSwitchCheckMode(LiveCameraMode.CHECK_BOTTLE) },
                    )
                }
            }

            if (enrollmentCoach != null && mode == LiveCameraMode.PILL_CAPTURE) {
                GuidedEnrollmentCameraHud(
                    coach = enrollmentCoach,
                    strings = strings,
                )
            }

            if (expectedMedicines.isNotEmpty() &&
                (mode == LiveCameraMode.CHECK_PILL || mode == LiveCameraMode.CHECK_BOTTLE)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                ) {
                    val summary = when {
                        expectedMedicines.size == 1 -> {
                            val label = listOf(
                                expectedMedicines[0].name,
                                expectedMedicines[0].dose,
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            "REMINDER · $label"
                        }
                        else ->
                            "${expectedMedicines.size} LEFT TO CHECK · NEXT: ${expectedMedicines[0].name.uppercase()}"
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 26.dp),
        ) {
            cameraError?.let {
                MinimalNoticeLine(message = it, accent = tokens.accentCrimson)
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = when (uiState.reticle) {
                    ReticleState.LOCKED_GREEN -> Color(0xFF193521).copy(alpha = 0.90f)
                    ReticleState.MISMATCH_RED -> Color(0xFF3E1418).copy(alpha = 0.90f)
                    ReticleState.WARNING -> Color(0xFF3A2811).copy(alpha = 0.88f)
                    ReticleState.SEARCHING -> Color.Black.copy(alpha = 0.62f)
                },
                border = BorderStroke(1.dp, ringColor.copy(alpha = 0.85f)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ringColor),
                    )
                    Text(
                        text = uiState.badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.1.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = uiState.hint,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = Color.White.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // Macro zoom toggle (1.5x vs 1.0x) so pills focus sharply without shadow.
                if (maxZoomRatio >= 1.4f) {
                    val targetZoom = if (isPillMode) 1.6f else 1.5f
                    CameraControlPill(
                        label = if (macroZoomEnabled) "${String.format("%.1f", min(targetZoom, maxZoomRatio))}×" else "1.0×",
                        active = macroZoomEnabled,
                        contentDescription = if (macroZoomEnabled) "Switch to 1x zoom" else "Enable close-up zoom",
                        onClick = {
                            val next = !macroZoomEnabled
                            macroZoomEnabled = next
                            val ratio = if (next) min(targetZoom, maxZoomRatio) else 1.0f
                            boundCamera?.cameraControl?.setZoomRatio(ratio)
                        },
                    )
                } else {
                    Spacer(Modifier.size(width = 64.dp, height = 44.dp))
                }

                val shutterBusy = capturing || enrollmentCoach?.processing == true
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(3.dp, ringColor, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                shutterBusy -> Color.White.copy(alpha = 0.4f)
                                uiState.reticle == ReticleState.LOCKED_GREEN -> Color(0xFF7ED98A)
                                else -> Color(0xFFF4F3EF)
                            },
                        )
                        .clickable(
                            enabled = !shutterBusy && imageCapture != null,
                            role = Role.Button,
                            onClick = { captureHighResPhoto() },
                        )
                        .semantics { contentDescription = "Capture photo" },
                ) {
                    if (shutterBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black,
                        )
                    } else {
                        AppIcon(
                            icon = if (uiState.reticle == ReticleState.LOCKED_GREEN) AppIcons.Check else AppIcons.Camera,
                            contentDescription = null,
                            size = 26.dp,
                            tint = Color.Black,
                        )
                    }
                }

                if (enrollmentCoach != null &&
                    onFinishEnrollment != null &&
                    enrollmentCoach.savedCount >= enrollmentCoach.recommendedCount
                ) {
                    CameraControlPill(
                        label = "${strings.done} (${enrollmentCoach.savedCount}/${enrollmentCoach.maxCount})",
                        active = true,
                        contentDescription = "Finish enrollment with ${enrollmentCoach.savedCount} saved angles",
                        onClick = onFinishEnrollment,
                    )
                } else {
                    CameraControlPill(
                        label = if (autoCaptureEnabled) "Auto" else "Manual",
                        active = autoCaptureEnabled,
                        contentDescription = if (autoCaptureEnabled) "Disable auto capture" else "Enable auto capture",
                        onClick = { autoCaptureEnabled = !autoCaptureEnabled },
                    )
                }
            }
        }
    }
}

@Composable
private fun GuidedEnrollmentCameraHud(
    coach: EnrollmentCoachState,
    strings: UiStrings,
) {
    val tokens = MedAssistThemeTokens.colors
    val stepLabels = listOf(
        strings.enrollStepFront,
        strings.enrollStepTilt,
        strings.enrollStepFlipBack,
        strings.enrollStepBackTilt,
        strings.enrollStepLight,
    ).take(coach.maxCount)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        // 5-step guided angle strip: completed = sage check, active = amber on flip or bright white, pending = dim.
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.64f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            stepLabels.forEachIndexed { idx, label ->
                val done = idx < coach.savedCount
                val active = idx == coach.savedCount
                val isFlip = idx == 2
                val chipBg = when {
                    done -> tokens.accentSage.copy(alpha = 0.28f)
                    active && isFlip -> tokens.accentAmber.copy(alpha = 0.92f)
                    active -> Color(0xFFF4F3EF)
                    else -> Color.White.copy(alpha = 0.08f)
                }
                val chipText = when {
                    done -> Color(0xFF9DF0A8)
                    active -> Color.Black
                    else -> Color.White.copy(alpha = 0.62f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(chipBg)
                        .padding(horizontal = 4.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = if (done) "✓ $label" else "${idx + 1} $label",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (active || done) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = chipText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Compact single-line prompt or coaching pill (the translucent 3D motion guide now lives centered inside the reticle).
        val showPillBanner = coach.processing || coach.feedbackText != null || coach.isFlipStep
        val borderColor = when {
            coach.processing -> Color.White.copy(alpha = 0.40f)
            coach.feedbackText != null && coach.feedbackIsError -> tokens.accentCrimson.copy(alpha = 0.85f)
            coach.isFlipStep -> tokens.accentAmber.copy(alpha = 0.85f)
            coach.feedbackText != null -> tokens.accentSage.copy(alpha = 0.65f)
            else -> Color.White.copy(alpha = 0.16f)
        }
        val bgColor = when {
            coach.feedbackText != null && coach.feedbackIsError -> Color(0xFF3E1418).copy(alpha = 0.86f)
            coach.isFlipStep -> Color(0xFF3A2811).copy(alpha = 0.84f)
            showPillBanner -> Color.Black.copy(alpha = 0.64f)
            else -> Color.Black.copy(alpha = 0.44f)
        }
        val promptText = when {
            coach.processing -> strings.enrollLearningAngle
            coach.feedbackText != null -> coach.feedbackText
            coach.isFlipStep -> strings.enrollFlipBanner
            else -> coach.stepInstruction
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                if (coach.processing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                }
                Text(
                    text = promptText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (coach.isFlipStep || coach.feedbackText != null) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = when {
                        coach.isFlipStep && !coach.processing -> tokens.accentAmber
                        else -> Color.White.copy(alpha = 0.94f)
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun CheckModeToggleChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color(0xFFF4F3EF) else Color.Transparent,
        animationSpec = tween(180),
        label = "check-mode-bg",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 100.dp)
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            color = when {
                selected -> Color.Black
                enabled -> Color.White.copy(alpha = 0.84f)
                else -> Color.White.copy(alpha = 0.35f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun expectedBadgeLabel(expected: List<Medicine>, isBottle: Boolean): String = when {
    expected.isEmpty() -> if (isBottle) "SCAN MEDICINE BOTTLE" else "HOVER OVER PILL"
    expected.size == 1 -> if (isBottle) {
        "SCAN ${expected[0].name.uppercase()} BOTTLE"
    } else {
        "HOLD ${expected[0].name.uppercase()}"
    }
    else -> if (isBottle) {
        "SCAN ${expected.size} REMINDER BOTTLES"
    } else {
        "HOLD ${expected.size} REMINDER PILLS"
    }
}

@Composable
private fun PillViewfinderRing(
    color: Color,
    locked: Boolean,
    enrollmentCoach: EnrollmentCoachState? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(256.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.44f
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        color.copy(alpha = if (locked) 0.28f else 0.14f),
                        Color.Transparent,
                    ),
                    radius = size.minDimension * 0.56f,
                ),
            )
            drawCircle(
                color = color,
                radius = radius,
                style = Stroke(width = if (locked) 3.5.dp.toPx() else 2.dp.toPx()),
            )
            drawCircle(
                color = color.copy(alpha = if (locked) 0.52f else 0.22f),
                radius = radius * 0.86f,
                style = Stroke(width = 1.dp.toPx()),
            )
            // Subtle N/E/S/W hairline alignment ticks around the reticle ring.
            val tickOuter = radius * 0.98f
            val tickInner = radius * 0.80f
            val tickColor = color.copy(alpha = if (locked) 0.65f else 0.34f)
            val tickStroke = 1.2.dp.toPx()
            drawLine(tickColor, Offset(cx, cy - tickOuter), Offset(cx, cy - tickInner), tickStroke)
            drawLine(tickColor, Offset(cx, cy + tickInner), Offset(cx, cy + tickOuter), tickStroke)
            drawLine(tickColor, Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), tickStroke)
            drawLine(tickColor, Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), tickStroke)
        }

        if (enrollmentCoach != null && enrollmentCoach.savedCount < enrollmentCoach.maxCount) {
            CenteredEnrollmentGhostOverlay(
                stepIndex = enrollmentCoach.savedCount,
                locked = locked,
                processing = enrollmentCoach.processing,
            )
        }
    }
}

/**
 * Face-ID / Apple-Wallet style frosted translucent white ghost pill animation rendered directly
 * inside the center viewfinder reticle. Plays clearly whenever a new enrollment step begins or
 * while adjusting the pill, then smoothly fades out to 0% opacity when the reticle locks green
 * so the real pill stays completely unobstructed for capture.
 */
@Composable
private fun CenteredEnrollmentGhostOverlay(
    stepIndex: Int,
    locked: Boolean,
    processing: Boolean,
) {
    // Show a ~2.2s step-intro preview whenever advancing to a new step (especially Flip Over!),
    // then auto-fade completely once the pill holds steady and locks green.
    var stepIntroActive by remember(stepIndex) { mutableStateOf(true) }
    LaunchedEffect(stepIndex) {
        stepIntroActive = true
        delay(if (stepIndex == 2) 2600L else 1800L)
        stepIntroActive = false
    }

    val targetAlpha = when {
        processing -> 0.08f
        stepIntroActive -> 1.0f
        locked -> 0.0f
        else -> 0.92f
    }
    val overlayAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = if (locked && !stepIntroActive) 280 else 360),
        label = "ghost-overlay-alpha",
    )
    if (overlayAlpha <= 0.01f) return

    val step = stepIndex.coerceIn(0, 4)
    val transition = rememberInfiniteTransition(label = "ghost-pill-motion-$step")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (step) {
                    2 -> 2400
                    4 -> 2200
                    else -> 2000
                },
                easing = FastOutSlowInEasing,
            ),
            repeatMode = if (step == 2 || step == 4) RepeatMode.Restart else RepeatMode.Reverse,
        ),
        label = "ghost-pill-phase",
    )

    val rotX = when (step) {
        1 -> -26f + 52f * phase
        3 -> 16f + 16f * sin(phase * PI).toFloat()
        else -> 0f
    }
    val rotY = when (step) {
        1 -> -16f + 32f * phase
        2 -> {
            // Smooth 0 -> 180 deg flip with a gentle pause showing both sides.
            val t = ((phase - 0.14f) / 0.68f).coerceIn(0f, 1f)
            val eased = t * t * (3f - 2f * t)
            eased * 180f
        }
        3 -> -26f + 52f * phase
        else -> 0f
    }
    val breatheScale = if (step == 0) 0.95f + 0.07f * phase else 1f
    val showScoreLine = when (step) {
        0, 1, 4 -> true
        2 -> rotY < 90f
        else -> false
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(172.dp)
            .graphicsLayer { alpha = overlayAlpha },
    ) {
        // 1. Background motion cues (dashed alignment ring or curved rotation / flip arrows)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.42f

            fun drawCurvedArrow(
                arcRadius: Float,
                startDeg: Float,
                sweepDeg: Float,
                strokeColor: Color,
            ) {
                val topLeft = Offset(cx - arcRadius, cy - arcRadius)
                val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
                drawArc(
                    color = strokeColor,
                    startAngle = startDeg,
                    sweepAngle = sweepDeg,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
                val endRad = (startDeg + sweepDeg) * PI / 180.0
                val tipX = cx + (arcRadius * cos(endRad)).toFloat()
                val tipY = cy + (arcRadius * sin(endRad)).toFloat()
                val dirSign = if (sweepDeg >= 0f) 1.0 else -1.0
                val tangentAngle = endRad + dirSign * (PI / 2.0)
                val headLen = 7.dp.toPx()
                val spread = 0.52
                val p1 = Offset(
                    tipX - (headLen * cos(tangentAngle - spread)).toFloat(),
                    tipY - (headLen * sin(tangentAngle - spread)).toFloat(),
                )
                val p2 = Offset(
                    tipX - (headLen * cos(tangentAngle + spread)).toFloat(),
                    tipY - (headLen * sin(tangentAngle + spread)).toFloat(),
                )
                val headPath = Path().apply {
                    moveTo(p1.x, p1.y)
                    lineTo(tipX, tipY)
                    lineTo(p2.x, p2.y)
                }
                drawPath(
                    path = headPath,
                    color = strokeColor,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            when (step) {
                0 -> {
                    // Step 1 (Front): Dashed alignment halo gently breathing around the ghost pill.
                    drawCircle(
                        color = Color.White.copy(alpha = 0.42f),
                        radius = r * (0.82f + 0.05f * phase),
                        style = Stroke(
                            width = 1.25.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f), phase * 18f),
                        ),
                    )
                }
                1, 3 -> {
                    // Step 2 & 4 (Tilt): Opposite curved translucent white arrows around the tilted pill.
                    val arrowColor = Color.White.copy(alpha = 0.72f)
                    drawCurvedArrow(r * 0.96f, startDeg = -58f, sweepDeg = 52f, strokeColor = arrowColor)
                    drawCurvedArrow(r * 0.96f, startDeg = 122f, sweepDeg = 52f, strokeColor = arrowColor)
                }
                2 -> {
                    // Step 3 (Flip Over): Bold curved 180-degree flip arc in crisp white + warm amber hint.
                    val arrowColor = Color.White.copy(alpha = 0.82f)
                    drawCurvedArrow(r * 0.98f, startDeg = -68f, sweepDeg = 124f, strokeColor = arrowColor)
                }
                4 -> {
                    // Step 5 (Different Light): Soft angled ambient light rays around top-left.
                    val rayAlpha = 0.25f + 0.45f * sin(phase * PI).toFloat()
                    val rayColor = Color.White.copy(alpha = rayAlpha)
                    val angles = listOf(-150.0, -135.0, -120.0)
                    for (deg in angles) {
                        val rad = deg * PI / 180.0
                        drawLine(
                            color = rayColor,
                            start = Offset(cx + (r * 0.76f * cos(rad)).toFloat(), cy + (r * 0.76f * sin(rad)).toFloat()),
                            end = Offset(cx + (r * 1.02f * cos(rad)).toFloat(), cy + (r * 1.02f * sin(rad)).toFloat()),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        // 2. Frosted translucent white 3D ghost pill silhouette
        Box(
            modifier = Modifier
                .size(92.dp)
                .graphicsLayer {
                    scaleX = breatheScale
                    scaleY = breatheScale
                    rotationX = rotX
                    rotationY = rotY
                    cameraDistance = 12f * density
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val pillRadius = size.minDimension * 0.43f

                // Frosted translucent white body with soft specular top-left gradient.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.White.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.08f),
                        ),
                        center = Offset(cx - pillRadius * 0.28f, cy - pillRadius * 0.28f),
                        radius = pillRadius * 1.35f,
                    ),
                    radius = pillRadius,
                )

                // Crisp frosted white outer bevel & inner rim.
                drawCircle(
                    color = Color.White.copy(alpha = 0.84f),
                    radius = pillRadius,
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.32f),
                    radius = pillRadius * 0.84f,
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Front side displays a subtle debossed score line; flips smoothly to clean back side.
                if (showScoreLine) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.72f),
                        start = Offset(cx - pillRadius * 0.76f, cy),
                        end = Offset(cx + pillRadius * 0.76f, cy),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Step 5: Sweeping translucent white shimmer band representing lighting shift.
                if (step == 4) {
                    val shift = (-1.1f + 2.2f * phase) * pillRadius
                    drawLine(
                        color = Color.White.copy(alpha = 0.46f),
                        start = Offset(cx + shift - pillRadius * 0.45f, cy - pillRadius * 0.65f),
                        end = Offset(cx + shift + pillRadius * 0.45f, cy + pillRadius * 0.65f),
                        strokeWidth = 10.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelViewfinderReticle(color: Color, locked: Boolean) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(width = 300.dp, height = 196.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = if (locked) 3.5.dp.toPx() else 2.dp.toPx()
            val cr = CornerRadius(24.dp.toPx(), 24.dp.toPx())
            drawRoundRect(
                color = color.copy(alpha = if (locked) 0.14f else 0.04f),
                cornerRadius = cr,
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(strokePx / 2f, strokePx / 2f),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = cr,
                style = Stroke(width = strokePx),
            )
        }
    }
}

@Composable
private fun CameraPermissionGate(
    deniedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit,
) {
    val tokens = MedAssistThemeTokens.colors
    val context = LocalContext.current
    Box(modifier = Modifier.fillMaxSize().background(tokens.canvas)) {
        AmbientAuraBackground(mood = AuraMood.PILLS)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                AppIcon(AppIcons.Back, "Back", size = 20.dp, tint = tokens.textPrimary)
            }
            Spacer(Modifier.weight(1f))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AppIcon(AppIcons.Camera, null, size = 34.dp, tint = tokens.textPrimary)
                Text(
                    text = "Camera access",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                    ),
                    color = tokens.textPrimary,
                )
                Text(
                    text = if (deniedOnce) {
                        "Camera permission is required for Kura's live pill viewfinder. If Android blocked the prompt, open App Settings to enable Camera."
                    } else {
                        "Kura uses your camera completely offline to read medicine labels and show live green verification over your pills."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = tokens.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                PrimaryWhitePillButton(
                    text = if (deniedOnce) "Try camera prompt again" else "Allow camera",
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (deniedOnce) {
                    HairlinePillButton(
                        text = "Open App Settings",
                        onClick = {
                            try {
                                val intent = android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.fromParts("package", context.packageName, null),
                                )
                                context.startActivity(intent)
                            } catch (_: Throwable) {
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                HairlinePillButton(
                    text = "Go back",
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private data class FastLumaQuality(
    val brightness: Float,
    val glareRatio: Float,
    val sharpness: Float,
)

/**
 * Sub-millisecond brightness, glare, and Laplacian-variance sharpness check directly on CameraX's
 * YUV Y-plane (zero bitmap allocation / zero CPU rotation).
 */
private fun assessLumaPlaneQuality(imageProxy: ImageProxy): FastLumaQuality {
    val plane = imageProxy.planes.firstOrNull() ?: return FastLumaQuality(128f, 0f, 100f)
    val w = imageProxy.width
    val h = imageProxy.height
    if (w < 16 || h < 16) return FastLumaQuality(128f, 0f, 100f)
    val buf = plane.buffer
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val step = max(4, min(w, h) / 72)

    var sum = 0.0
    var glare = 0
    var count = 0
    var lapSum = 0.0
    var lapSqSum = 0.0
    var lapCount = 0

    var y = step
    while (y < h - step) {
        val row = y * rowStride
        val rowUp = (y - step) * rowStride
        val rowDn = (y + step) * rowStride
        var x = step
        while (x < w - step) {
            val idx = row + x * pixelStride
            if (idx >= buf.limit()) break
            val c = buf.get(idx).toInt() and 0xFF
            sum += c
            if (c >= 248) glare++
            count++

            val idxL = row + (x - step) * pixelStride
            val idxR = row + (x + step) * pixelStride
            val idxU = rowUp + x * pixelStride
            val idxD = rowDn + x * pixelStride
            if (idxR < buf.limit() && idxD < buf.limit()) {
                val lap = (
                    (buf.get(idxL).toInt() and 0xFF) +
                        (buf.get(idxR).toInt() and 0xFF) +
                        (buf.get(idxU).toInt() and 0xFF) +
                        (buf.get(idxD).toInt() and 0xFF) -
                        4 * c
                    ).toDouble()
                lapSum += lap
                lapSqSum += lap * lap
                lapCount++
            }
            x += step
        }
        y += step
    }

    val brightness = if (count > 0) (sum / count).toFloat() else 128f
    val glareRatio = if (count > 0) glare.toFloat() / count.toFloat() else 0f
    val sharpness = if (lapCount > 0) {
        val mean = lapSum / lapCount
        max(0.0, (lapSqSum / lapCount) - mean * mean).toFloat()
    } else {
        100f
    }
    return FastLumaQuality(brightness, glareRatio, sharpness)
}

@Composable
private fun CameraControlPill(
    label: String,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (active) Color(0xFFF4F3EF) else Color.Black.copy(alpha = 0.56f),
        border = BorderStroke(
            1.dp,
            if (active) Color(0xFFF4F3EF) else Color.White.copy(alpha = 0.28f),
        ),
        modifier = Modifier
            .widthIn(min = 68.dp)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = if (active) Color.Black else Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun rotateBitmapIfNeeded(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    if (rotationDegrees == 0) return bitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
