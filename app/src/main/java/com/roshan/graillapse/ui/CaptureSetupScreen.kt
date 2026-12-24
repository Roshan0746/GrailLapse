package com.roshan.graillapse.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.os.BatteryManager
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.camera.FocusPeakingEngine
import com.roshan.graillapse.camera.ZebraExposureEngine
import com.roshan.graillapse.camera.MeterZone
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.LapsePreset
import com.roshan.graillapse.engine.PresetLibrary
import com.roshan.graillapse.engine.SessionConfig
import com.roshan.graillapse.engine.ShutterStops
import com.roshan.graillapse.engine.ThermalStateLevel
import com.roshan.graillapse.ui.components.OledStealthOverlay
import com.roshan.graillapse.ui.components.SmoothTickRuler
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.theme.CameraUiSkin
import com.roshan.graillapse.ui.theme.GrailColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class GridOverlayMode(val label: String) {
    THIRDS("3×3"),
    GOLDEN("GOLDEN"),
    OFF("OFF")
}

private enum class BottomDeckMode { NONE, INTERVAL, CAMERA }
private enum class CameraParamTab(val shortLabel: String) {
    SHUTTER("SS"),
    ISO("ISO"),
    EV("EV"),
    WB("WB"),
    FOCUS("MF")
}

private val ISO_LADDER = listOf(50, 100, 160, 200, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2500, 3200, 6400)

/**
 * GrailLapse v2.6 — Velocity Lapse structure + Red-Orange (#FF4D1A) Pro Theme:
 * - Dedicated LEFT button (⏱ Intervalometer) with floating INTERVAL / FRAMES / DURATION / PLAYBACK card
 * - Dedicated RIGHT button (📷 Camera Settings) with 120fps Canvas SmoothTickRuler
 * - TRUE continuous DSLR Manual Focus Ring (0.00D ∞ .. maxD) with zero coarse jumps!
 * - Shutter mathematically centered in 3-slot symmetric bottom dock
 * - Clean default live view, Test Preview flash (no save), Pre-Shoot ETA Confirm Card, immersive anti-burn-in OLED dim
 */
@Composable
fun CaptureSetupScreen(
    lenses: List<CameraLensInfo>,
    selectedLens: CameraLensInfo?,
    selectedPreset: LapsePreset,
    config: SessionConfig,
    liveLuma: Float,
    liveHistogram: IntArray,
    actualFocusDiopters: Float = 0f,
    rollDegrees: Float,
    tripodBumped: Boolean,
    thermalLevel: ThermalStateLevel,
    uiSkin: CameraUiSkin,
    meterZone: MeterZone,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onSurfaceAvailable: (SurfaceTexture) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onSelectLens: (CameraLensInfo) -> Unit,
    onSelectPreset: (LapsePreset) -> Unit,
    onSelectSkin: (CameraUiSkin) -> Unit,
    onSelectMeterZone: (MeterZone) -> Unit,
    onUpdateConfig: (SessionConfig) -> Unit,
    onSetWhiteBalance: (Int) -> Unit = {},
    onOpenHome: () -> Unit = {},
    onOpenLibrary: () -> Unit,
    onCaptureTestPreview: suspend () -> ByteArray? = { null },
    onSetAutoFocus: (Boolean) -> Unit = {},
    onTapToFocus: (Float, Float) -> Unit = { _, _ -> },
    onStartCapture: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val palette = GrailColors.paletteFor(uiSkin)
    val accent = palette.accent

    val prefs = remember(context) {
        context.getSharedPreferences("graillapse_calibration", Context.MODE_PRIVATE)
    }
    val lensIdKey = selectedLens?.cameraId ?: "default"
    var savedStarFocus by remember(lensIdKey) {
        mutableStateOf(prefs.getFloat("star_focus_$lensIdKey", 0.0f))
    }

    // Clean default state: pure full-screen live camera!
    var deckMode by remember { mutableStateOf(BottomDeckMode.NONE) }
    var activeCamTab by remember { mutableStateOf(CameraParamTab.SHUTTER) }
    var afAutoMode by remember { mutableStateOf(true) }
    var histoVisible by remember { mutableStateOf(false) }
    var zebraOn by remember { mutableStateOf(false) }
    var zebraBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var zebraOverPct by remember { mutableStateOf(0f) }
    var zebraUnderPct by remember { mutableStateOf(0f) }
    var tapFocusPos by remember { mutableStateOf<Offset?>(null) }
    var tapFocusSeq by remember { mutableStateOf(0) }
    LaunchedEffect(tapFocusSeq) {
        if (tapFocusSeq > 0) {
            kotlinx.coroutines.delay(1300L)
            tapFocusPos = null
        }
    }
    var presetsOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var testPreviewOpen by remember { mutableStateOf(false) }
    var testPreviewLoading by remember { mutableStateOf(false) }
    var testPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var testPreviewError by remember { mutableStateOf<String?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var currentDisplayRotation by remember {
        mutableIntStateOf(resolveDisplayRotation(context, activity))
    }

    // Listen to DisplayManager so 180° flips (ROTATION_90 <-> ROTATION_270) re-orient TextureView immediately!
    DisposableEffect(context) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                val rot = resolveDisplayRotation(context, activity)
                if (rot != currentDisplayRotation) {
                    currentDisplayRotation = rot
                }
                val tv = textureViewRef
                val ps = selectedLens?.previewSize
                if (tv != null && ps != null && tv.width > 0 && tv.height > 0) {
                    applyTextureAspectTransform(tv, tv.width, tv.height, ps.width, ps.height, rot)
                }
            }
        }
        dm?.registerDisplayListener(listener, null)
        onDispose { dm?.unregisterDisplayListener(listener) }
    }

    LaunchedEffect(selectedLens?.cameraId, textureViewRef, isLandscape, configuration.orientation, currentDisplayRotation) {
        val tv = textureViewRef ?: return@LaunchedEffect
        val ps = selectedLens?.previewSize ?: return@LaunchedEffect
        val rot = resolveDisplayRotation(context, activity)
        if (rot != currentDisplayRotation) currentDisplayRotation = rot
        if (tv.width > 0 && tv.height > 0) {
            applyTextureAspectTransform(tv, tv.width, tv.height, ps.width, ps.height, rot)
        }
        // Second pass after layout settles during fast rotation / 180° flip transitions
        delay(90L)
        val rot2 = resolveDisplayRotation(context, activity)
        if (tv.width > 0 && tv.height > 0) {
            applyTextureAspectTransform(tv, tv.width, tv.height, ps.width, ps.height, rot2)
        }
    }
    var focusFineMode by remember { mutableStateOf(true) }
    var focusZoomActive by remember { mutableStateOf(false) }
    var loupePlaced by remember { mutableStateOf(false) }
    var loupeNormX by remember { mutableFloatStateOf(0.5f) }
    var loupeNormY by remember { mutableFloatStateOf(0.38f) }
    var loupeZoomLevel by remember { mutableStateOf(5) } // 5x or 10x
    var loupeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var focusPeakingOn by remember { mutableStateOf(false) }
    var peakOverlayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loupePeakBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var focusSharpnessPct by remember { mutableStateOf(0) }
    var preShootConfirmOpen by remember { mutableStateOf(false) }
    var stealthOpen by remember { mutableStateOf(false) }
    var gridMode by remember { mutableStateOf(GridOverlayMode.THIRDS) }
    var dirtySettings by remember { mutableStateOf(false) }
    var starSavedToast by remember { mutableIntStateOf(0) }
    var shutterFlash by remember { mutableStateOf(false) }

    val flashAlpha by animateFloatAsState(
        targetValue = if (shutterFlash) 0.72f else 0f,
        animationSpec = tween(durationMillis = if (shutterFlash) 45 else 180),
        label = "shutterFlash"
    )
    LaunchedEffect(zebraOn) {
        if (!zebraOn) {
            zebraBitmap = null
            zebraOverPct = 0f
            zebraUnderPct = 0f
            return@LaunchedEffect
        }
        while (zebraOn) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable) {
                val zW = if (tv.width >= tv.height) 280 else 160
                val zH = if (tv.width >= tv.height) 160 else 280
                val bmp = runCatching { captureAlignedPreviewBitmap(tv, zW, zH) }.getOrNull()
                if (bmp != null) {
                    val res = withContext(Dispatchers.Default) {
                        ZebraExposureEngine.analyze(bmp)
                    }
                    bmp.recycle()
                    zebraBitmap = res.overlayBitmap
                    zebraOverPct = res.overClipPct
                    zebraUnderPct = res.underCrushPct
                }
            }
            kotlinx.coroutines.delay(140L)
        }
    }

    LaunchedEffect(focusPeakingOn) {
        if (!focusPeakingOn) {
            peakOverlayBitmap = null
            return@LaunchedEffect
        }
        while (focusPeakingOn) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                val pW = if (tv.width >= tv.height) 320 else 240
                val pH = (pW.toFloat() * tv.height / tv.width).toInt().coerceIn(120, 480)
                val snap = runCatching { captureAlignedPreviewBitmap(tv, pW, pH) }.getOrNull()
                if (snap != null) {
                    val res = withContext(Dispatchers.Default) {
                        FocusPeakingEngine.analyze(snap, threshold = 42)
                    }
                    peakOverlayBitmap = res.overlayBitmap
                    focusSharpnessPct = res.sharpnessPct
                }
            }
            delay(110L)
        }
    }

    LaunchedEffect(focusZoomActive, loupePlaced, loupeNormX, loupeNormY, loupeZoomLevel) {
        if (!focusZoomActive || !loupePlaced) {
            loupeBitmap = null
            return@LaunchedEffect
        }
        while (focusZoomActive && loupePlaced) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                val crop = runCatching {
                    val outW = (tv.width / 2).coerceAtLeast(160)
                    val outH = (tv.height / 2).coerceAtLeast(160)
                    val full = captureAlignedPreviewBitmap(tv, outW, outH) ?: return@runCatching null
                    val fw = full.width
                    val fh = full.height
                    val zoom = loupeZoomLevel.coerceIn(2, 12)
                    val boxSize = (minOf(fw, fh) / zoom).coerceIn(28, minOf(fw, fh))
                    val cx = (loupeNormX * fw).toInt()
                    val cy = (loupeNormY * fh).toInt()
                    val left = (cx - boxSize / 2).coerceIn(0, (fw - boxSize).coerceAtLeast(0))
                    val top = (cy - boxSize / 2).coerceIn(0, (fh - boxSize).coerceAtLeast(0))
                    val cropped = Bitmap.createBitmap(full, left, top, boxSize, boxSize)
                    if (cropped !== full) full.recycle()
                    cropped
                }.getOrNull()
                if (crop != null) {
                    loupeBitmap = crop
                    if (focusPeakingOn) {
                        val lRes = withContext(Dispatchers.Default) {
                            FocusPeakingEngine.analyze(crop, threshold = 38)
                        }
                        loupePeakBitmap = lRes.overlayBitmap
                        focusSharpnessPct = lRes.sharpnessPct
                    } else {
                        loupePeakBitmap = null
                    }
                }
            }
            delay(80L)
        }
    }

    LaunchedEffect(shutterFlash) {
        if (shutterFlash) {
            delay(65L)
            shutterFlash = false
        }
    }

    val minDevExpNs = selectedLens?.minExposureNs ?: 125_000L
    val maxDevExpNs = selectedLens?.maxExposureNs ?: 15_000_000_000L
    val minIso = selectedLens?.minIso ?: 50
    val maxIso = selectedLens?.maxIso ?: 3200
    val maxFocusDiopter = (selectedLens?.minFocusDistanceDiopters ?: 10f).coerceAtLeast(1f)

    val shutterStops = remember(minDevExpNs, maxDevExpNs) {
        ShutterStops.supportedStops(minDevExpNs, maxDevExpNs)
    }
    val isoStops = remember(minIso, maxIso) {
        ISO_LADDER.filter { it in minIso..maxIso }.ifEmpty { listOf(minIso, maxIso).distinct() }
    }

    val curShutterIdx = remember(config.startExposureNs, shutterStops) {
        shutterStops.indices.minByOrNull { abs(shutterStops[it] - config.startExposureNs) } ?: 0
    }
    val curMaxShutterIdx = remember(config.maxExposureNs, shutterStops) {
        shutterStops.indices.minByOrNull { abs(shutterStops[it] - config.maxExposureNs) } ?: shutterStops.lastIndex
    }
    val curIsoIdx = remember(config.baseIso, isoStops) {
        isoStops.indices.minByOrNull { abs(isoStops[it] - config.baseIso) } ?: 0
    }
    val curMaxIsoIdx = remember(config.maxIso, isoStops) {
        isoStops.indices.minByOrNull { abs(isoStops[it] - config.maxIso) } ?: isoStops.lastIndex
    }

    // 500-Rule + Safe Interval + ETA + Finish Clock Time + 60fps Playback length
    val focal35Eq = remember(selectedLens) {
        val raw = selectedLens?.focalLengthMm ?: 4.7f
        if (raw < 10f) (raw * 5.2f).coerceIn(14f, 85f) else raw.coerceIn(14f, 200f)
    }
    val ruleMaxSec = remember(focal35Eq) { (500f / focal35Eq).roundToInt().coerceAtLeast(3) }
    val curShutterSec = config.startExposureNs / 1_000_000_000.0
    val isTrailing = curShutterSec > ruleMaxSec

    val baseIntervalSec = (config.intervalMs / 1000.0).coerceAtLeast(0.5)
    val safeIntervalSec = max(baseIntervalSec, ceil(curShutterSec + 2.0))
    val totalShootMs = (safeIntervalSec * 1_000.0 * config.targetShots.coerceAtLeast(1)).toLong()
    val estShootMinutes = (totalShootMs / 60_000.0).roundToInt().coerceAtLeast(1)
    val playback60Sec = (config.targetShots.coerceAtLeast(0) / 60f)
    val estFinishClock = remember(totalShootMs, preShootConfirmOpen, deckMode) {
        SimpleDateFormat("hh:mm a", Locale.getDefault())
            .format(Date(System.currentTimeMillis() + totalShootMs))
    }

    val batteryPct = remember(context) {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 1..100 } ?: 100
    }
    val thermalWarn = thermalLevel != ThermalStateLevel.COOL

    BackHandler(enabled = stealthOpen || preShootConfirmOpen || testPreviewOpen || presetsOpen || deckMode != BottomDeckMode.NONE) {
        when {
            stealthOpen -> stealthOpen = false
            preShootConfirmOpen -> preShootConfirmOpen = false
            testPreviewOpen -> testPreviewOpen = false
            presetsOpen -> presetsOpen = false
            deckMode != BottomDeckMode.NONE -> deckMode = BottomDeckMode.NONE
        }
    }

    val toggleOrientation = {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    val cycleLens = {
        if (lenses.size > 1) {
            val idx = lenses.indexOfFirst { it.cameraId == selectedLens?.cameraId }.coerceAtLeast(0)
            onSelectLens(lenses[(idx + 1) % lenses.size])
        }
    }

    val triggerTestPreview: () -> Unit = {
        testPreviewOpen = true
        testPreviewLoading = true
        testPreviewError = null
        dirtySettings = false
        shutterFlash = true
        scope.launch {
            val bytes = onCaptureTestPreview()
            if (bytes != null && bytes.isNotEmpty()) {
                val decoded = withContext(Dispatchers.Default) {
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        val rawBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@runCatching null
                        val exif = ExifInterface(ByteArrayInputStream(bytes))
                        val orient = exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                        val deg = when (orient) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                        if (deg != 0f) {
                            val mtx = Matrix().apply { postRotate(deg) }
                            Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, mtx, true)
                        } else rawBmp
                    }.getOrNull()
                }
                testPreviewBitmap = decoded
                if (decoded == null) testPreviewError = "Preview decode failed"
            } else {
                testPreviewBitmap = null
                testPreviewError = "Camera busy — try again"
            }
            testPreviewLoading = false
        }
    }

    // ---------- REUSABLE INTERVALOMETER PANEL (Like 1000028835.mp4 00:00-00:11) ----------
    val intervalometerPanel: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .heightIn(max = if (isLandscape) 236.dp else 440.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .background(Color(0xE009090D))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 14.dp,
                    vertical = if (isLandscape) 8.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 10.dp)
        ) {
            // Compact Summary Readout Row: INTERVAL | FRAMES | DURATION | PLAYBACK
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x52000000))
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MetricCol("INTERVAL", String.format(Locale.US, "%.1fs", baseIntervalSec), accent)
                MetricCol("FRAMES", if (config.targetShots > 0) "${config.targetShots}" else "∞", Color.White)
                MetricCol("DURATION", if (config.targetShots > 0) "${estShootMinutes}m" else "∞", Color.White)
                MetricCol("60FPS CLIP", if (config.targetShots > 0) String.format(Locale.US, "%.1fs", playback60Sec) else "∞", Color(0xFF22C55E))
            }

            // Stepper Rows (- / +)
            StepperRow(
                label = "INTERVAL",
                valueText = String.format(Locale.US, "%.1f sec", baseIntervalSec),
                onMinus = {
                    val nextMs = (config.intervalMs - 500L).coerceAtLeast(500L)
                    onUpdateConfig(config.copy(intervalMs = nextMs))
                },
                onPlus = {
                    val nextMs = (config.intervalMs + 500L).coerceAtMost(60_000L)
                    onUpdateConfig(config.copy(intervalMs = nextMs))
                }
            )
            StepperRow(
                label = "FRAMES",
                valueText = if (config.targetShots > 0) "${config.targetShots} shots" else "∞ Unlimited",
                onMinus = {
                    val next = if (config.targetShots <= 30) 0 else config.targetShots - 30
                    onUpdateConfig(config.copy(targetShots = next))
                },
                onPlus = {
                    val next = (config.targetShots + 30).coerceAtMost(2400)
                    onUpdateConfig(config.copy(targetShots = next))
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TIMER",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF9CA3AF)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 3, 5, 10).forEach { sec ->
                        val active = config.startDelaySec == sec
                        GlassPill(
                            text = if (sec == 0) "OFF" else "${sec}s",
                            active = active,
                            accent = accent,
                            heightDp = 28,
                            onClick = { onUpdateConfig(config.copy(startDelaySec = sec)) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Finishes ~$estFinishClock • Safe Int ${String.format(Locale.US, "%.1fs", safeIntervalSec)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    color = Color.White.copy(alpha = 0.68f)
                )
                GlassPill(text = "Sessions", active = false, accent = accent, heightDp = 26, onClick = onOpenLibrary)
            }
        }
    }

    // ---------- REUSABLE CAMERA SETTINGS PANEL (Like 1000028835.mp4 00:12-00:16) ----------
    val cameraPanel: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .heightIn(max = if (isLandscape) 236.dp else 440.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .background(Color(0xE009090D))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 12.dp,
                    vertical = if (isLandscape) 8.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 10.dp)
        ) {
            // Single Ultra-Smooth 120fps Canvas DSLR Tick Ruler!
            when (activeCamTab) {
                CameraParamTab.SHUTTER -> {
                    SmoothTickRuler(
                        valueText = "${ExposureFormat.formatShutter(config.startExposureNs)}${if (isTrailing) "  ⚠>${ruleMaxSec}s" else ""}",
                        value = curShutterIdx.toFloat(),
                        minValue = 0f,
                        maxValue = shutterStops.lastIndex.toFloat().coerceAtLeast(1f),
                        accentColor = accent,
                        pxPerMajorTick = 58f,
                        majorTickStep = 1f,
                        minorTicksPerMajor = 3,
                        hapticStep = 1f,
                        throttleMs = 36L,
                        onValueChange = { v ->
                            val idx = v.roundToInt().coerceIn(0, shutterStops.lastIndex)
                            if (shutterStops[idx] != config.startExposureNs) {
                                dirtySettings = true
                                onUpdateConfig(config.copy(startExposureNs = shutterStops[idx]))
                            }
                        }
                    )
                }
                CameraParamTab.ISO -> {
                    SmoothTickRuler(
                        valueText = "ISO ${config.baseIso}",
                        value = curIsoIdx.toFloat(),
                        minValue = 0f,
                        maxValue = isoStops.lastIndex.toFloat().coerceAtLeast(1f),
                        accentColor = accent,
                        pxPerMajorTick = 64f,
                        majorTickStep = 1f,
                        minorTicksPerMajor = 3,
                        hapticStep = 1f,
                        throttleMs = 36L,
                        onValueChange = { v ->
                            val idx = v.roundToInt().coerceIn(0, isoStops.lastIndex)
                            if (isoStops[idx] != config.baseIso) {
                                dirtySettings = true
                                onUpdateConfig(config.copy(baseIso = isoStops[idx]))
                            }
                        }
                    )
                }
                CameraParamTab.EV -> {
                    val autoMaxSec = ((config.intervalMs - 800L).coerceAtLeast(500L)) / 1000f
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "HOLY GRAIL DUAL EV",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF9CA3AF)
                            )
                            Text(
                                text = String.format(Locale.US, "Auto Max S %.1fs • SAFE", autoMaxSec),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF22C55E)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "☾ NIGHT EV (bright sky)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF7DD3FC)
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f EV", config.nightEvBias),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7DD3FC)
                            )
                        }
                        androidx.compose.material3.Slider(
                            value = config.nightEvBias,
                            onValueChange = {
                                dirtySettings = true
                                onUpdateConfig(config.copy(nightEvBias = (it * 10f).roundToInt() / 10f))
                            },
                            valueRange = -1.5f..1.5f,
                            modifier = Modifier.fillMaxWidth().height(26.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "☀ SUN EV (protect sky)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFFCD34D)
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f EV", config.sunEvBias),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFCD34D)
                            )
                        }
                        androidx.compose.material3.Slider(
                            value = config.sunEvBias,
                            onValueChange = {
                                dirtySettings = true
                                onUpdateConfig(config.copy(sunEvBias = (it * 10f).roundToInt() / 10f))
                            },
                            valueRange = -1.5f..1.5f,
                            modifier = Modifier.fillMaxWidth().height(26.dp)
                        )
                    }
                }
                CameraParamTab.WB -> {
                    val wbDisplay = if (config.wbKelvin in 2800..8000) "${config.wbKelvin}K" else "AUTO WB"
                    val wbSliderVal = if (config.wbKelvin in 2800..8000) config.wbKelvin.toFloat() else 5600f
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmoothTickRuler(
                            valueText = wbDisplay,
                            value = wbSliderVal,
                            minValue = 2800f,
                            maxValue = 8000f,
                            accentColor = Color(0xFFF59E0B),
                            majorTickStep = 1000f,
                            minorTicksPerMajor = 5,
                            labelFormatter = { v -> "${(v / 1000f).toInt()}K" },
                            onValueChange = { v ->
                                val k = ((v / 100f).toInt() * 100).coerceIn(2800, 8000)
                                onUpdateConfig(config.copy(wbKelvin = k, awbLocked = false))
                                onSetWhiteBalance(k)
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0 to "AWB", 3200 to "3200K", 4500 to "4500K", 5600 to "5600K", 6500 to "6500K").forEach { (k, lbl) ->
                                val active = config.wbKelvin == k
                                GlassPill(
                                    text = lbl,
                                    active = active,
                                    accent = Color(0xFFF59E0B),
                                    heightDp = 26,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onUpdateConfig(config.copy(wbKelvin = k, awbLocked = k == 0))
                                        onSetWhiteBalance(k)
                                    }
                                )
                            }
                        }
                    }
                }
                CameraParamTab.FOCUS -> {
                    val camId = selectedLens?.cameraId ?: "0"
                    val focusLabel = when {
                        config.focusDistanceDiopters <= 0.005f -> String.format(Locale.US, "∞ (0.00 D) • HW %.2f • ID %s", actualFocusDiopters, camId)
                        else -> String.format(
                            Locale.US,
                            "%.2fm (%.2f D) • HW %.2f • ID %s",
                            (1f / config.focusDistanceDiopters).coerceAtMost(99f),
                            config.focusDistanceDiopters,
                            actualFocusDiopters,
                            camId
                        )
                    }
                    // ULTRA-LONG PRECISION DSLR MANUAL FOCUS SCROLL (9,200px total travel in FINE mode!)
                    SmoothTickRuler(
                        valueText = focusLabel,
                        value = config.focusDistanceDiopters,
                        minValue = 0f,
                        maxValue = maxFocusDiopter,
                        accentColor = accent,
                        pxPerMajorTick = if (focusFineMode) 460f else 180f,
                        majorTickStep = 0.5f,
                        minorTicksPerMajor = if (focusFineMode) 10 else 5,
                        hapticStep = if (focusFineMode) 0.05f else 0.1f,
                        throttleMs = 24L,
                        labelFormatter = { String.format(Locale.US, if (focusFineMode) "%.2f" else "%.1f", it) },
                        onValueChange = { d ->
                            if (afAutoMode) {
                                afAutoMode = false
                                onSetAutoFocus(false)
                            }
                            val clean = d.coerceIn(0f, maxFocusDiopter)
                            dirtySettings = true
                            onUpdateConfig(config.copy(focusDistanceDiopters = clean))
                        }
                    )

                    // Quick Focus Presets + Per-Lens Save ★ Calibration
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassPill(
                            text = if (afAutoMode) "AF ON" else "MF",
                            active = afAutoMode,
                            accent = Color(0xFF38BDF8),
                            bgOverride = if (afAutoMode) Color(0x4038BDF8) else null,
                            heightDp = 26,
                            onClick = {
                                afAutoMode = !afAutoMode
                                onSetAutoFocus(afAutoMode)
                            }
                        )
                        GlassPill(
                            text = if (focusPeakingOn) "PEAK ${focusSharpnessPct}%" else "PEAK OFF",
                            active = focusPeakingOn,
                            accent = Color(0xFF22C55E),
                            bgOverride = if (focusPeakingOn) Color(0x4022C55E) else null,
                            heightDp = 26,
                            fixedWidthDp = 76,
                            tabularNums = true,
                            onClick = { focusPeakingOn = !focusPeakingOn }
                        )
                        GlassPill(
                            text = if (focusZoomActive) "🔍 Loupe ON" else "🔍 Focus Zoom",
                            active = focusZoomActive,
                            accent = accent,
                            heightDp = 26,
                            onClick = {
                                focusZoomActive = !focusZoomActive
                                if (focusZoomActive && !loupePlaced) {
                                    loupePlaced = true
                                    loupeNormX = 0.5f
                                    loupeNormY = 0.36f
                                }
                            }
                        )
                        GlassPill(
                            text = if (focusFineMode) "ULTRA-LONG" else "FAST",
                            active = focusFineMode,
                            accent = Color(0xFF38BDF8),
                            heightDp = 26,
                            onClick = { focusFineMode = !focusFineMode }
                        )
                        listOf(
                            "∞" to 0.0f,
                            "★ Star" to savedStarFocus,
                            "Hyper" to 0.05f,
                            "10m" to 0.10f,
                            "1.5m" to 0.66f
                        ).forEach { (lbl, diopter) ->
                            val clamped = diopter.coerceIn(0f, maxFocusDiopter)
                            val sel = abs(config.focusDistanceDiopters - clamped) < 0.03f
                            GlassPill(
                                text = lbl,
                                active = sel,
                                accent = accent,
                                heightDp = 26,
                                onClick = {
                                    dirtySettings = true
                                    onUpdateConfig(config.copy(focusDistanceDiopters = clamped))
                                }
                            )
                        }
                        GlassPill(
                            text = if (starSavedToast > 0) "Saved ✓" else "Save ★",
                            active = false,
                            accent = Color(0xFF22C55E),
                            bgOverride = Color(0x3822C55E),
                            heightDp = 26,
                            onClick = {
                                savedStarFocus = config.focusDistanceDiopters
                                prefs.edit().putFloat("star_focus_$lensIdKey", config.focusDistanceDiopters).apply()
                                starSavedToast += 1
                            }
                        )
                    }
                }
            }

            // Bottom Parameter Selector Tabs (SS | ISO | MAX S | MAX ISO | MF)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraParamTab.entries.forEach { tab ->
                    val isSel = tab == activeCamTab
                    val tabBg by animateColorAsState(
                        targetValue = if (isSel) accent else Color.White.copy(alpha = 0.09f),
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
                        label = "camTabBg"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(tabBg)
                            .bouncyClick(pressedScale = 0.89f) { activeCamTab = tab },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.shortLabel,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    // ---------- PRESETS SHEET ----------
    val presetsSheet: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .heightIn(max = if (isLandscape) 236.dp else 460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xE00A0A0E))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(if (isLandscape) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "SHOOTING PRESETS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.88f)
                )
                GlassCircle(text = "✕", sizeDp = 24, onClick = { presetsOpen = false })
            }

            PresetLibrary.all.forEach { preset ->
                val isSel = preset.id == selectedPreset.id
                val intSec = (preset.intervalMs / 1000L).coerceAtLeast(1L)
                val durMin = ((intSec * preset.targetShots) / 60.0).roundToInt().coerceAtLeast(1)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSel) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                        .border(
                            1.dp,
                            if (isSel) accent else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(12.dp)
                        )
                        .bouncyClick {
                            onSelectPreset(preset)
                            presetsOpen = false
                            dirtySettings = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(preset.name, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            "${intSec}s × ${preset.targetShots} ≈ ${durMin}m",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = if (isSel) accent else Color.White.copy(alpha = 0.68f)
                        )
                    }
                    Text(
                        preset.fieldGuide,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. FULL-BLEED LIVE CAMERA VIEWFINDER
        if (hasCameraPermission) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(focusZoomActive, deckMode, presetsOpen) {
                        detectTapGestures(
                            onTap = { pos ->
                                if (focusZoomActive && size.width > 0 && size.height > 0) {
                                    loupeNormX = (pos.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                    loupeNormY = (pos.y / size.height.toFloat()).coerceIn(0.08f, 0.72f)
                                    loupePlaced = true
                                } else if (deckMode != BottomDeckMode.NONE || presetsOpen) {
                                    deckMode = BottomDeckMode.NONE
                                    presetsOpen = false
                                } else {
                                    val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                    val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                                    afAutoMode = true
                                    tapFocusPos = Offset(pos.x, pos.y)
                                    tapFocusSeq += 1
                                    onTapToFocus(nx, ny)
                                }
                            }
                        )
                    },
                factory = { ctx ->
                    TextureView(ctx).apply {
                        textureViewRef = this
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                val ps = selectedLens?.previewSize
                                if (ps != null) {
                                    applyTextureAspectTransform(this@apply, w, h, ps.width, ps.height)
                                }
                                onSurfaceAvailable(st)
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                                val ps = selectedLens?.previewSize
                                if (ps != null) {
                                    applyTextureAspectTransform(this@apply, w, h, ps.width, ps.height)
                                }
                            }
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                onSurfaceDestroyed()
                                return true
                            }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                        }
                    }
                }
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Enable Camera Access", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 1b. REAL-TIME NEON-GREEN (#22C55E) SOBEL FOCUS PEAKING OVERLAY
        val vfPeak = peakOverlayBitmap
        if (focusPeakingOn && vfPeak != null) {
            Image(
                bitmap = vfPeak.asImageBitmap(),
                contentDescription = "Focus Peaking Overlay",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. GRID & HORIZON LEVEL
        if (gridMode != GridOverlayMode.OFF || tripodBumped) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (gridMode == GridOverlayMode.THIRDS) {
                    val lineC = Color.White.copy(alpha = 0.16f)
                    drawLine(lineC, Offset(w / 3f, 0f), Offset(w / 3f, h), 1.5f)
                    drawLine(lineC, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), 1.5f)
                    drawLine(lineC, Offset(0f, h / 3f), Offset(w, h / 3f), 1.5f)
                    drawLine(lineC, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), 1.5f)
                }
                if (tripodBumped || abs(rollDegrees) <= 18f) {
                    val levelColor = when {
                        tripodBumped -> Color(0xCCEF4444)
                        abs(rollDegrees) < 1.2f -> Color(0xB822C55E)
                        else -> Color.White.copy(alpha = 0.35f)
                    }
                    rotate(degrees = -rollDegrees, pivot = Offset(w / 2f, h / 2f)) {
                        drawLine(levelColor, Offset(w * 0.42f, h / 2f), Offset(w * 0.475f, h / 2f), 2f)
                        drawLine(levelColor, Offset(w * 0.525f, h / 2f), Offset(w * 0.58f, h / 2f), 2f)
                    }
                }
            }
        }

        // Real-Time Zebra Over/Underexposure Stripes Overlay
        val zb = zebraBitmap
        if (zebraOn && zb != null) {
            Image(
                bitmap = zb.asImageBitmap(),
                contentDescription = "Zebra Exposure Warning",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // No-Save Test Preview Shutter Flash
        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha))
            )
        }

        // Subtle Edge Gradient Scrims
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0x88000000), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000))))
        )

        // 2b. FLOATING 5x / 10x FOCUS ZOOM LOUPE (Simulation-verified TopStart — zero overlap with Camera Panel or Histogram!)
        AnimatedVisibility(
            visible = focusZoomActive && loupePlaced && deckMode == BottomDeckMode.CAMERA && activeCamTab == CameraParamTab.FOCUS,
            modifier = Modifier
                .align(Alignment.TopStart)
                .displayCutoutPadding()
                .padding(
                    top = if (isLandscape) 78.dp else 86.dp,
                    start = 12.dp
                ),
            enter = fadeIn(tween(130)) +
                scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.58f, stiffness = 480f)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.90f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // 5x / 10x zoom selector pills right ABOVE the mini loupe box
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xD80A0A0E))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPill(
                        text = "5×",
                        active = loupeZoomLevel == 5,
                        accent = accent,
                        heightDp = 22,
                        onClick = { loupeZoomLevel = 5 }
                    )
                    GlassPill(
                        text = "10×",
                        active = loupeZoomLevel == 10,
                        accent = accent,
                        heightDp = 22,
                        onClick = { loupeZoomLevel = 10 }
                    )
                    GlassPill(
                        text = "✕",
                        active = false,
                        accent = accent,
                        heightDp = 22,
                        onClick = {
                            focusZoomActive = false
                            loupePlaced = false
                        }
                    )
                }

                // Mini live magnified focus loupe box with precision center crosshair
                Box(
                    modifier = Modifier
                        .size(if (isLandscape) 114.dp else 148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF060608))
                        .border(2.dp, accent, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = loupeBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Focus Zoom Loupe",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        val lp = loupePeakBitmap
                        if (focusPeakingOn && lp != null) {
                            Image(
                                bitmap = lp.asImageBitmap(),
                                contentDescription = "Loupe Focus Peaking",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        Text(
                            "Loading loupe...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                    // Precision crosshair to nail pinpoint stars
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawLine(accent.copy(alpha = 0.85f), Offset(cx - 18f, cy), Offset(cx - 5f, cy), 2f)
                        drawLine(accent.copy(alpha = 0.85f), Offset(cx + 5f, cy), Offset(cx + 18f, cy), 2f)
                        drawLine(accent.copy(alpha = 0.85f), Offset(cx, cy - 18f), Offset(cx, cy - 5f), 2f)
                        drawLine(accent.copy(alpha = 0.85f), Offset(cx, cy + 5f), Offset(cx, cy + 18f), 2f)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xB8000000))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            "${loupeZoomLevel}× • Tap sky to move",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Tap-to-Focus animated reticle ring
        tapFocusPos?.let { fp ->
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(0xFF38BDF8),
                    radius = 34.dp.toPx(),
                    center = fp,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2.dp.toPx())
                )
                drawCircle(
                    color = Color(0xFF38BDF8),
                    radius = 3.dp.toPx(),
                    center = fp
                )
            }
        }

        // 3. TOP BAR (Anti-Break Zero-Overlap Layout — respects right shutter rail & display cutout)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(
                    start = 12.dp,
                    end = if (isLandscape) 98.dp else 12.dp,
                    top = if (isLandscape) 8.dp else 10.dp,
                    bottom = 6.dp
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(
                text = "✦ ${selectedPreset.name} ▾",
                active = presetsOpen,
                accent = accent,
                onClick = {
                    deckMode = BottomDeckMode.NONE
                    presetsOpen = !presetsOpen
                }
            )
            val topInfoText = if (deckMode == BottomDeckMode.INTERVAL) {
                val shots = config.targetShots.coerceAtLeast(1)
                val totalMs = shots * config.intervalMs
                val mins = (totalMs / 60_000L).coerceAtLeast(1L)
                val clipS = String.format(Locale.US, "%.1fs", shots / 60f)
                val endClock = java.text.SimpleDateFormat("hh:mm a", Locale.US)
                    .format(java.util.Date(System.currentTimeMillis() + totalMs))
                "${mins}m • $clipS • $endClock"
            } else {
                "${if (afAutoMode) "AF" else "MF"} • BAT ${batteryPct}%"
            }
            StatusStrip(
                dotColor = if (thermalWarn) Color(0xFFF59E0B) else if (afAutoMode) Color(0xFF38BDF8) else Color(0xFF22C55E),
                text = topInfoText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(text = "⌂", onClick = onOpenHome)
                GlassCircle(text = "◫", onClick = onOpenLibrary)
                GlassCircle(
                    text = "▦",
                    active = gridMode != GridOverlayMode.OFF,
                    accent = accent,
                    activeRotationDeg = 90f,
                    onClick = {
                        gridMode = if (gridMode == GridOverlayMode.OFF) GridOverlayMode.THIRDS else GridOverlayMode.OFF
                    }
                )
                GlassCircle(
                    text = "☾",
                    active = stealthOpen,
                    accent = accent,
                    activeRotationDeg = -22f,
                    onClick = { stealthOpen = true }
                )
            }
        }

        // 3a. Horizontal / Portrait orientation toggle + Landscape Test Preview CTA (zero overlap with Loupe or Bottom Panels!)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .displayCutoutPadding()
                .padding(top = if (isLandscape) 46.dp else 50.dp, start = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(
                text = if (isLandscape) "⟳ PORT" else "⟳ LAND",
                active = isLandscape,
                accent = accent,
                bgOverride = if (isLandscape) accent else null,
                heightDp = 26,
                onClick = toggleOrientation
            )
            if (isLandscape && (dirtySettings || deckMode == BottomDeckMode.CAMERA)) {
                GlassPill(
                    text = "◉ Test",
                    active = dirtySettings,
                    accent = accent,
                    heightDp = 26,
                    onClick = triggerTestPreview
                )
            }
        }

        // 3b. Compact HISTO + ZEBRA + PEAK Toggle Row & Live Pro Histogram Card (safe-padded left of right rail & cutout)
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .displayCutoutPadding()
                .padding(
                    top = if (isLandscape) 48.dp else 56.dp,
                    end = if (isLandscape) 98.dp else 12.dp
                ),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassPill(
                    text = if (histoVisible) "HISTO ON" else "HISTO",
                    active = histoVisible,
                    accent = Color(0xFF38BDF8),
                    bgOverride = if (histoVisible) Color(0x4038BDF8) else null,
                    heightDp = 26,
                    onClick = { histoVisible = !histoVisible }
                )
                GlassPill(
                    text = if (zebraOn) "ZEBRA ON" else "ZEBRA",
                    active = zebraOn,
                    accent = Color(0xFFFF4D1A),
                    bgOverride = if (zebraOn) Color(0x48FF4D1A) else null,
                    heightDp = 26,
                    fixedWidthDp = 72,
                    onClick = { zebraOn = !zebraOn }
                )
                GlassPill(
                    text = if (focusPeakingOn) "PEAK ${focusSharpnessPct}%" else "PEAK",
                    active = focusPeakingOn,
                    accent = Color(0xFF22C55E),
                    bgOverride = if (focusPeakingOn) Color(0x4022C55E) else null,
                    heightDp = 26,
                    fixedWidthDp = 76,
                    tabularNums = true,
                    onClick = { focusPeakingOn = !focusPeakingOn }
                )
            }

            if (histoVisible) {
                val bins = liveHistogram
                val totalSum = bins.sum().toFloat().coerceAtLeast(1f)
                val underPct = if (zebraOn) zebraUnderPct else (bins.take(4).sum() * 100f / totalSum)
                val overPct = if (zebraOn) zebraOverPct else (bins.takeLast(4).sum() * 100f / totalSum)
                val isOverWarn = overPct >= 2.0f
                val isUnderWarn = underPct >= 10.0f

                Column(
                    modifier = Modifier
                        .width(176.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xCC090A0E))
                        .border(
                            1.dp,
                            when {
                                isOverWarn -> Color(0x99FF4D1A)
                                isUnderWarn -> Color(0x9938BDF8)
                                else -> Color.White.copy(alpha = 0.16f)
                            },
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "U %.1f%%", underPct),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isUnderWarn) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.65f)
                        )
                        Text(
                            text = when {
                                isOverWarn -> "OVER!"
                                isUnderWarn -> "DARK!"
                                else -> "SAFE"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = when {
                                isOverWarn -> Color(0xFFFF4D1A)
                                isUnderWarn -> Color(0xFF38BDF8)
                                else -> Color(0xFF22C55E)
                            }
                        )
                        Text(
                            text = String.format(Locale.US, "O %.1f%%", overPct),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isOverWarn) Color(0xFFFF4D1A) else Color.White.copy(alpha = 0.65f)
                        )
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        if (bins.isNotEmpty()) {
                            val maxV = (bins.maxOrNull() ?: 1).toFloat().coerceAtLeast(1f)
                            val bw = w / bins.size.toFloat()
                            for (i in bins.indices) {
                                val bh = ((bins[i] / maxV) * (h - 2f)).coerceAtLeast(1f)
                                val barColor = when {
                                    i >= bins.size - 4 -> Color(0xFFFF4D1A) // Highlight clip warning
                                    i < 4 -> Color(0xFF38BDF8)             // Shadow crush warning
                                    else -> Color.White.copy(alpha = 0.78f)
                                }
                                drawRect(
                                    color = barColor,
                                    topLeft = Offset(i * bw, h - bh),
                                    size = androidx.compose.ui.geometry.Size(bw * 0.9f, bh)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. BOTTOM AREA — VELOCITY LAPSE 3-SLOT STRUCTURE (EXACT 50% CENTER SHUTTER!)
        if (!isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Floating Test Preview CTA (appears when settings change or camera panel is open)
                if (dirtySettings || deckMode == BottomDeckMode.CAMERA) {
                    GlassPill(
                        text = "◉ Test Preview",
                        active = dirtySettings,
                        accent = accent,
                        heightDp = 30,
                        onClick = triggerTestPreview
                    )
                }

                // Expandable Intervalometer Panel (120Hz Spring Bounce!)
                AnimatedVisibility(
                    visible = deckMode == BottomDeckMode.INTERVAL,
                    enter = fadeIn(tween(130)) +
                        scaleIn(initialScale = 0.93f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f)) +
                        slideInVertically(animationSpec = spring(dampingRatio = 0.66f, stiffness = 460f)) { it / 3 },
                    exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.95f) + slideOutVertically { it / 4 }
                ) {
                    intervalometerPanel(Modifier.fillMaxWidth())
                }

                // Expandable Camera Settings Panel (120Hz Spring Bounce!)
                AnimatedVisibility(
                    visible = deckMode == BottomDeckMode.CAMERA,
                    enter = fadeIn(tween(130)) +
                        scaleIn(initialScale = 0.93f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f)) +
                        slideInVertically(animationSpec = spring(dampingRatio = 0.66f, stiffness = 460f)) { it / 3 },
                    exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.95f) + slideOutVertically { it / 4 }
                ) {
                    cameraPanel(Modifier.fillMaxWidth())
                }

                // 3-SLOT SYMMETRIC BOTTOM DOCK: [⏱ Interval]  [SHUTTER]  [📷 Camera]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        GlassPill(
                            text = "⏱ Interval",
                            active = deckMode == BottomDeckMode.INTERVAL,
                            accent = accent,
                            heightDp = 38,
                            onClick = {
                                presetsOpen = false
                                deckMode = if (deckMode == BottomDeckMode.INTERVAL) BottomDeckMode.NONE else BottomDeckMode.INTERVAL
                            }
                        )
                    }

                    ShutterButton(
                        ringColor = palette.shutterRing,
                        coreColor = palette.shutterCore,
                        onClick = {
                            deckMode = BottomDeckMode.NONE
                            presetsOpen = false
                            preShootConfirmOpen = true
                        }
                    )

                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        GlassPill(
                            text = "⚙ Camera",
                            active = deckMode == BottomDeckMode.CAMERA,
                            accent = accent,
                            heightDp = 38,
                            onClick = {
                                presetsOpen = false
                                deckMode = if (deckMode == BottomDeckMode.CAMERA) BottomDeckMode.NONE else BottomDeckMode.CAMERA
                            }
                        )
                    }
                }
            }
        } else {
            // ---------- LANDSCAPE LAYOUT (Simulation-verified zero-overlap across Loupe, Histogram, Panels & Rail!) ----------
            val loupeShowing = focusZoomActive && loupePlaced && deckMode == BottomDeckMode.CAMERA && activeCamTab == CameraParamTab.FOCUS
            AnimatedVisibility(
                visible = deckMode == BottomDeckMode.INTERVAL,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .displayCutoutPadding()
                    .padding(bottom = 8.dp, start = 16.dp, end = 98.dp)
                    .widthIn(max = 430.dp),
                enter = fadeIn(tween(130)) +
                    scaleIn(initialScale = 0.93f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f)) +
                    slideInVertically(animationSpec = spring(dampingRatio = 0.66f, stiffness = 460f)) { it / 3 },
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.95f)
            ) {
                intervalometerPanel(Modifier.fillMaxWidth())
            }

            AnimatedVisibility(
                visible = deckMode == BottomDeckMode.CAMERA,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .displayCutoutPadding()
                    .padding(
                        bottom = 8.dp,
                        start = if (loupeShowing) 144.dp else 16.dp,
                        end = 98.dp
                    )
                    .widthIn(max = 430.dp),
                enter = fadeIn(tween(130)) +
                    scaleIn(initialScale = 0.93f, animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f)) +
                    slideInVertically(animationSpec = spring(dampingRatio = 0.66f, stiffness = 460f)) { it / 3 },
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.95f)
            ) {
                cameraPanel(Modifier.fillMaxWidth())
            }

            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .displayCutoutPadding()
                    .padding(end = 12.dp, top = 12.dp, bottom = 12.dp)
                    .width(76.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassCircle(
                    text = "⏱",
                    active = deckMode == BottomDeckMode.INTERVAL,
                    accent = accent,
                    sizeDp = 42,
                    activeRotationDeg = -18f,
                    onClick = {
                        presetsOpen = false
                        deckMode = if (deckMode == BottomDeckMode.INTERVAL) BottomDeckMode.NONE else BottomDeckMode.INTERVAL
                    }
                )
                ShutterButton(
                    ringColor = palette.shutterRing,
                    coreColor = palette.shutterCore,
                    onClick = {
                        deckMode = BottomDeckMode.NONE
                        presetsOpen = false
                        preShootConfirmOpen = true
                    }
                )
                GlassCircle(
                    text = "⚙",
                    active = deckMode == BottomDeckMode.CAMERA,
                    accent = accent,
                    sizeDp = 42,
                    activeRotationDeg = 60f,
                    onClick = {
                        presetsOpen = false
                        deckMode = if (deckMode == BottomDeckMode.CAMERA) BottomDeckMode.NONE else BottomDeckMode.CAMERA
                    }
                )
            }
        }

        // 5. PRESETS SHEET (120Hz Spring Bounce!)
        AnimatedVisibility(
            visible = presetsOpen,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(
                    top = if (isLandscape) 48.dp else 56.dp,
                    start = 14.dp,
                    end = if (isLandscape) 98.dp else 14.dp
                )
                .widthIn(max = if (isLandscape) 420.dp else 360.dp),
            enter = fadeIn(tween(130)) +
                scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.60f, stiffness = 500f)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.94f)
        ) {
            presetsSheet(Modifier.fillMaxWidth())
        }

        // 6. FULL-SCREEN TEST PREVIEW (NO SAVE — REAL CAPTURED SHOT + 1x-3x ZOOM!)
        AnimatedVisibility(
            visible = testPreviewOpen,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            var previewScale by remember { mutableFloatStateOf(1f) }
            var previewOffsetX by remember { mutableFloatStateOf(0f) }
            var previewOffsetY by remember { mutableFloatStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (previewScale > 1.2f) {
                                    previewScale = 1f
                                    previewOffsetX = 0f
                                    previewOffsetY = 0f
                                } else {
                                    previewScale = 2.8f
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (previewScale * zoom).coerceIn(1f, 4f)
                            previewScale = nextScale
                            if (nextScale > 1.05f) {
                                previewOffsetX += pan.x
                                previewOffsetY += pan.y
                            } else {
                                previewOffsetX = 0f
                                previewOffsetY = 0f
                            }
                        }
                    }
            ) {
                when {
                    testPreviewLoading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp)
                            Text(
                                "Capturing test preview (${ExposureFormat.formatShutter(config.startExposureNs)})...",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                    testPreviewBitmap != null -> {
                        Image(
                            bitmap = testPreviewBitmap!!.asImageBitmap(),
                            contentDescription = "Test Preview Shot",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = previewScale
                                    scaleY = previewScale
                                    translationX = previewOffsetX
                                    translationY = previewOffsetY
                                }
                        )
                    }
                    else -> {
                        Text(
                            testPreviewError ?: "Preview unavailable",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color(0xC8000000), Color.Transparent)))
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "TEST PREVIEW • NOT SAVED",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        val mfTxt = if (config.focusDistanceDiopters <= 0.01f) "∞" else String.format(Locale.US, "%.2fD", config.focusDistanceDiopters)
                        Text(
                            "${ExposureFormat.formatShutter(config.startExposureNs)} • ISO ${config.baseIso} • MF $mfTxt",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                    GlassCircle(text = "✕", onClick = { testPreviewOpen = false })
                }

                // Bottom Bar: Compact Histogram + Retake + Back to Live
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD8000000))))
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(34.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val maxBin = (liveHistogram.maxOrNull() ?: 1).coerceAtLeast(1)
                        liveHistogram.forEach { count ->
                            val frac = (count.toFloat() / maxBin).coerceIn(0.06f, 1f)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(frac)
                                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                    .background(accent.copy(alpha = 0.78f))
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Double-tap or pinch to inspect focus",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassPill(text = "↻ Retake", active = false, accent = accent, heightDp = 32, onClick = triggerTestPreview)
                            GlassPill(text = "Live", active = true, accent = accent, heightDp = 32, onClick = { testPreviewOpen = false })
                        }
                    }
                }
            }
        }

        // 7. PRE-SHOOT CONFIRM CARD (Shows ETA & Exact Clock Finish Time BEFORE starting!)
        AnimatedVisibility(
            visible = preShootConfirmOpen,
            modifier = Modifier.align(Alignment.Center).padding(22.dp),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .width(326.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xF00A0A0E))
                    .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "READY TO SHOOT • ${selectedPreset.name}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConfirmRow("Total Shots", if (config.targetShots > 0) "${config.targetShots} frames" else "Unlimited")
                    ConfirmRow("Safe Interval", String.format(Locale.US, "%.1fs", safeIntervalSec))
                    ConfirmRow("Start Setting", "${ExposureFormat.formatShutter(config.startExposureNs)} • ISO ${config.baseIso}")
                    ConfirmRow("Total ETA", ExposureFormat.formatDuration(totalShootMs))
                    ConfirmRow("Finishes Around", estFinishClock, highlightColor = Color(0xFF22C55E))
                    ConfirmRow("60fps Video", if (config.targetShots > 0) String.format(Locale.US, "%.1fs", playback60Sec) else "∞")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassPill(
                        text = "Cancel",
                        active = false,
                        accent = accent,
                        heightDp = 42,
                        modifier = Modifier.weight(1f),
                        onClick = { preShootConfirmOpen = false }
                    )
                    GlassPill(
                        text = "▶ START",
                        active = true,
                        accent = accent,
                        heightDp = 42,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            preShootConfirmOpen = false
                            onStartCapture()
                        }
                    )
                }
            }
        }

        // 8. IMMERSIVE ANTI-BURN-IN OLED STEALTH OVERLAY
        if (stealthOpen) {
            OledStealthOverlay(
                primaryText = "${estShootMinutes}m • ~${estFinishClock}",
                compactShotsText = "${estShootMinutes}m",
                finishClockShort = "~${estFinishClock}",
                secondaryText = "${ExposureFormat.formatShutter(config.startExposureNs)} • ISO ${config.baseIso} • BAT ${batteryPct}%",
                batteryText = "${batteryPct}%",
                shutterText = ExposureFormat.formatShutter(config.startExposureNs),
                isoText = config.baseIso.toString(),
                accentColor = accent,
                onWake = { stealthOpen = false }
            )
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor
        )
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.56f),
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .bouncyClick(onClick = onMinus),
            contentAlignment = Alignment.Center
        ) {
            Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = valueText,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontSize = 7.5.sp,
                color = Color.White.copy(alpha = 0.55f),
                letterSpacing = 0.8.sp
            )
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .bouncyClick(onClick = onPlus),
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ConfirmRow(label: String, value: String, highlightColor: Color = Color.White) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.65f))
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = highlightColor
        )
    }
}

@Composable
private fun GlassPill(
    text: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    bgOverride: Color? = null,
    heightDp: Int = 32,
    fixedWidthDp: Int? = null,
    tabularNums: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = bgOverride ?: if (active) accent else Color(0x8F0C0C10),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "pillBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) accent else Color.White.copy(alpha = 0.18f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "pillBorder"
    )
    val sizedModifier = if (fixedWidthDp != null) {
        modifier.width(fixedWidthDp.dp)
    } else {
        modifier
    }
    Box(
        modifier = sizedModifier
            .height(heightDp.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .bouncyClick(pressedScale = 0.90f, onClick = onClick)
            .padding(horizontal = if (fixedWidthDp != null) 6.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false,
            style = if (tabularNums) TextStyle(fontFeatureSettings = "tnum") else TextStyle.Default,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun GlassCircle(
    text: String,
    active: Boolean = false,
    accent: Color = Color(0xFFFF4D1A),
    sizeDp: Int = 32,
    activeRotationDeg: Float = 0f,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) accent else Color(0x8F0C0C10),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "circleBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) accent else Color.White.copy(alpha = 0.18f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "circleBorder"
    )
    val iconRotation by animateFloatAsState(
        targetValue = if (active) activeRotationDeg else 0f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
        label = "circleIconRot"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (active) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.44f, stiffness = 460f),
        label = "circleIconScale"
    )
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .bouncyClick(pressedScale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer {
                rotationZ = iconRotation
                scaleX = iconScale
                scaleY = iconScale
            }
        )
    }
}

@Composable
private fun StatusStrip(dotColor: Color, text: String) {
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x8A0C0C10))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(dotColor))
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun ShutterButton(ringColor: Color, coreColor: Color, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val ringScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.50f, stiffness = 540f),
        label = "shutterRingScale"
    )
    val coreScale by animateFloatAsState(
        targetValue = if (isPressed) 0.78f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f),
        label = "shutterCoreScale"
    )
    Box(
        modifier = Modifier
            .size(66.dp)
            .graphicsLayer {
                scaleX = ringScale
                scaleY = ringScale
            }
            .clip(CircleShape)
            .border(3.dp, ringColor, CircleShape)
            .background(Color(0x33000000))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = coreScale
                    scaleY = coreScale
                }
                .clip(CircleShape)
                .background(coreColor)
        )
    }
}

/**
 * Captures a Bitmap from [tv] that EXACTLY matches the on-screen transformed preview
 * in all 4 orientations (ROTATION_0, 90, 180, 270). Android's TextureView.getBitmap()
 * ignores setTransform(matrix), which caused the Focus Zoom Loupe, Peaking, and Zebra
 * overlays to show rotated/mismatched regions in landscape mode.
 */
private fun captureAlignedPreviewBitmap(tv: TextureView, outW: Int, outH: Int): Bitmap? {
    val tvW = tv.width
    val tvH = tv.height
    if (tvW <= 0 || tvH <= 0 || outW <= 0 || outH <= 0 || !tv.isAvailable) return null
    val raw = runCatching { tv.getBitmap(outW, outH) }.getOrNull() ?: return null
    val tx = Matrix()
    tv.getTransform(tx)
    if (tx.isIdentity) return raw
    val aligned = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(aligned)
    val map = Matrix()
    // Map raw bitmap coords -> TextureView coords -> apply active screen transform -> scale back to output coords
    map.setScale(tvW.toFloat() / raw.width.toFloat(), tvH.toFloat() / raw.height.toFloat())
    map.postConcat(tx)
    map.postScale(outW.toFloat() / tvW.toFloat(), outH.toFloat() / tvH.toFloat())
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(raw, map, paint)
    raw.recycle()
    return aligned
}

private fun resolveDisplayRotation(context: Context, activity: Activity?): Int = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity?.display?.rotation
            ?: (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.rotation
            ?: Surface.ROTATION_0
    } else {
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
            ?.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }
}.getOrDefault(Surface.ROTATION_0)

private fun applyTextureAspectTransform(
    tv: TextureView,
    viewW: Int,
    viewH: Int,
    previewW: Int,
    previewH: Int,
    explicitRotation: Int? = null
) {
    if (viewW <= 0 || viewH <= 0 || previewW <= 0 || previewH <= 0) return
    val displayRotation = explicitRotation ?: runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tv.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            (tv.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                ?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    }.getOrDefault(Surface.ROTATION_0)

    val matrix = Matrix()
    val viewRect = RectF(0f, 0f, viewW.toFloat(), viewH.toFloat())
    val centerX = viewRect.centerX()
    val centerY = viewRect.centerY()
    val longSide = maxOf(previewW, previewH).toFloat()
    val shortSide = minOf(previewW, previewH).toFloat()

    if (displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270) {
        // Camera2 TextureView buffer is portrait-aligned by default; in landscape we must
        // undo the stretch, center-crop scale to fill, and rotate upright (-90 / +90 deg).
        val bufferRect = RectF(0f, 0f, shortSide, longSide)
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(
            viewH.toFloat() / shortSide,
            viewW.toFloat() / longSide
        )
        matrix.postScale(scale, scale, centerX, centerY)
        val rotDeg = if (displayRotation == Surface.ROTATION_90) 270f else 90f
        matrix.postRotate(rotDeg, centerX, centerY)
    } else {
        // Portrait (ROTATION_0 or ROTATION_180): true center-crop without stretch
        val ratioView = viewW.toFloat() / viewH.toFloat()
        val ratioBuf = shortSide / longSide
        val sx = if (ratioBuf > ratioView) ratioBuf / ratioView else 1f
        val sy = if (ratioBuf > ratioView) 1f else ratioView / ratioBuf
        matrix.setScale(sx, sy, centerX, centerY)
        if (displayRotation == Surface.ROTATION_180) {
            matrix.postRotate(180f, centerX, centerY)
        }
    }
    tv.setTransform(matrix)
}
