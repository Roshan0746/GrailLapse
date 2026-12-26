package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.components.PresetStudioSheet

import com.roshan.graillapse.ui.components.EvCoordinatedHint
import com.roshan.graillapse.ui.components.FocusCoordinatedHint
import com.roshan.graillapse.ui.components.IntervalTrafficBanner
import com.roshan.graillapse.ui.components.IsoCoordinatedHint
import com.roshan.graillapse.ui.components.ShutterCoordinatedHint
import com.roshan.graillapse.ui.components.WbCoordinatedHint
import com.roshan.graillapse.ui.components.computeSafeIntervalSec
import com.roshan.graillapse.ui.components.intervalTrafficColor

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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.blur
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.Path
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.camera.FocusPeakingEngine
import com.roshan.graillapse.camera.ZebraExposureEngine
import com.roshan.graillapse.camera.MeterZone
import com.roshan.graillapse.camera.RgbHistogramData
import com.roshan.graillapse.engine.DualZoneFgMode
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.LapsePreset
import com.roshan.graillapse.engine.PresetLibrary
import com.roshan.graillapse.engine.SessionConfig
import com.roshan.graillapse.engine.SkySnapshot
import com.roshan.graillapse.engine.ShutterStops
import com.roshan.graillapse.engine.ThermalStateLevel
import com.roshan.graillapse.ui.components.GrailCinemaSlider
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.LocalHapticsEnabled
import com.roshan.graillapse.ui.components.OledStealthOverlay
import com.roshan.graillapse.ui.components.SessionEstimatorBar
import com.roshan.graillapse.ui.components.SmoothTickRuler
import com.roshan.graillapse.ui.components.CameraSkyPhasePill
import com.roshan.graillapse.ui.components.DirectFramesInputDialog
import com.roshan.graillapse.ui.components.FramesControlRow
import com.roshan.graillapse.ui.components.StarFocusMeterHud
import com.roshan.graillapse.ui.components.TapToPreviewCenterPill
import com.roshan.graillapse.ui.components.TestExposureCountdown
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailFrostedGlass
import com.roshan.graillapse.ui.components.grailGlassChrome
import com.roshan.graillapse.ui.components.grailSpecularCard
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
    liveRgbHistogram: RgbHistogramData? = null,
    onToggleRgbHistogram: (Boolean) -> Unit = {},
    actualFocusDiopters: Float = 0f,
    liveAutoExposureNs: Long = 0L,
    liveAutoIso: Int = 0,
    isAutoExposure: Boolean = true,
    onHandoffAutoToManual: () -> Boolean = { true },
    onResetAutoExposure: () -> Unit = {},
    isWbLocked: Boolean = false,
    onLockLiveWb: () -> Boolean = { false },
    onUnlockAutoWb: () -> Unit = {},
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
    skySnapshot: SkySnapshot? = null,
    onOpenSkyTimeline: () -> Unit = {},
    astroRedMode: Boolean = false,
    onToggleAstroRedMode: () -> Unit = {},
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
    LaunchedEffect(histoVisible) { onToggleRgbHistogram(histoVisible) }
    DisposableEffect(Unit) { onDispose { onToggleRgbHistogram(false) } }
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
    var framesDialogOpen by remember { mutableStateOf(false) }
    var lastFixedShots by remember { mutableIntStateOf(if (config.targetShots > 0) config.targetShots else 300) }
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
    val setupView = LocalView.current
    val setupHapticsEnabled = LocalHapticsEnabled.current
    val isHorizonLevel = kotlin.math.abs(rollDegrees) <= 0.40f
    var prevHorizonLevel by remember { mutableStateOf(false) }
    LaunchedEffect(isHorizonLevel) {
        if (isHorizonLevel && !prevHorizonLevel && setupHapticsEnabled) {
            GrailHaptics.tick(setupView)
        }
        prevHorizonLevel = isHorizonLevel
    }
    var starFocusSharpPct by remember { mutableIntStateOf(0) }
    var starFocusPeakPct by remember { mutableIntStateOf(0) }
    var starFocusFwhmPx by remember { mutableFloatStateOf(9.9f) }
    var starFocusTackSharp by remember { mutableStateOf(false) }
    LaunchedEffect(activeCamTab, textureViewRef) {
        if (activeCamTab != CameraParamTab.FOCUS) return@LaunchedEffect
        while (activeCamTab == CameraParamTab.FOCUS) {
            val tv = textureViewRef
            if (tv != null && tv.isAvailable && tv.width > 40 && tv.height > 40) {
                val snap = runCatching { tv.getBitmap(240, 180) }.getOrNull()
                if (snap != null) {
                    val cw = (snap.width / 3).coerceAtLeast(32)
                    val ch = (snap.height / 3).coerceAtLeast(32)
                    val cx = ((snap.width - cw) / 2).coerceAtLeast(0)
                    val cy = ((snap.height - ch) / 2).coerceAtLeast(0)
                    val crop = runCatching { Bitmap.createBitmap(snap, cx, cy, cw, ch) }.getOrNull()
                    if (crop != null) {
                        val m = withContext(Dispatchers.Default) { FocusPeakingEngine.analyzeStarFocus(crop) }
                        starFocusSharpPct = m.sharpnessPct
                        if (m.sharpnessPct > starFocusPeakPct) starFocusPeakPct = m.sharpnessPct
                        starFocusFwhmPx = m.fwhmPx
                        starFocusTackSharp = m.tackSharp
                        crop.recycle()
                    }
                    snap.recycle()
                }
            }
            kotlinx.coroutines.delay(420L)
        }
    }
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

    val displayExpNs = if (isAutoExposure && liveAutoExposureNs > 0L) liveAutoExposureNs else config.startExposureNs
    val displayIso = if (isAutoExposure && liveAutoIso > 0) liveAutoIso else config.baseIso
    val displayConfig = remember(config, displayExpNs, displayIso) {
        config.copy(startExposureNs = displayExpNs, baseIso = displayIso)
    }

    val curShutterIdx = remember(displayExpNs, shutterStops) {
        shutterStops.indices.minByOrNull { abs(shutterStops[it] - displayExpNs) } ?: 0
    }
    val curMaxShutterIdx = remember(config.maxExposureNs, shutterStops) {
        shutterStops.indices.minByOrNull { abs(shutterStops[it] - config.maxExposureNs) } ?: shutterStops.lastIndex
    }
    val curIsoIdx = remember(displayIso, isoStops) {
        isoStops.indices.minByOrNull { abs(isoStops[it] - displayIso) } ?: 0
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
    val safeIntervalSec = computeSafeIntervalSec(config.intervalMs, config.startExposureNs)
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

    if (framesDialogOpen) {
        DirectFramesInputDialog(
            initialShots = config.targetShots,
            safeIntervalSec = safeIntervalSec,
            onDismiss = { framesDialogOpen = false },
            onConfirmShots = { chosen ->
                if (chosen > 0) lastFixedShots = chosen
                onUpdateConfig(config.copy(targetShots = chosen))
                framesDialogOpen = false
            }
        )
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
                            val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, mtx, true)
                            if (rotated !== rawBmp) {
                                rawBmp.recycle()
                            }
                            rotated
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
                .heightIn(max = if (isLandscape) (configuration.screenHeightDp - 102).coerceAtLeast(258).dp else 440.dp)
                .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = Color(0xEB15171B), topBorderAlpha = 0.16f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 14.dp,
                    vertical = if (isLandscape) 6.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 10.dp)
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
                MetricCol("INTERVAL", String.format(Locale.US, "%.1fs", baseIntervalSec), intervalTrafficColor(config.intervalMs, config.startExposureNs))
                MetricCol("FRAMES", if (config.targetShots > 0) "${config.targetShots}" else "∞", Color.White)
                MetricCol("DURATION", if (config.targetShots > 0) "${estShootMinutes}m" else "∞", Color.White)
                MetricCol("60FPS CLIP", if (config.targetShots > 0) String.format(Locale.US, "%.1fs", playback60Sec) else "∞", Color(0xFF22C55E))
            }

            SessionEstimatorBar(
                intervalMs = config.intervalMs,
                targetShots = config.targetShots,
                captureRaw = config.captureRaw
            )

            IntervalTrafficBanner(intervalMs = config.intervalMs, startExposureNs = config.startExposureNs)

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
            FramesControlRow(
                targetShots = config.targetShots,
                lastFixedShots = lastFixedShots,
                onChangeShots = { next ->
                    if (next > 0) lastFixedShots = next
                    onUpdateConfig(config.copy(targetShots = next))
                },
                onOpenDirectInput = { framesDialogOpen = true }
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TIMER",
                    fontFamily = GeistMono,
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
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FG ZONE",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF9CA3AF)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    DualZoneFgMode.entries.forEach { mode ->
                        val active = config.fgMode == mode
                        val lbl = when (mode) {
                            DualZoneFgMode.OFF -> "OFF"
                            DualZoneFgMode.START_1X -> "1×"
                            DualZoneFgMode.EVERY_15 -> "15F"
                            DualZoneFgMode.EVERY_1 -> "1F"
                        }
                        GlassPill(
                            text = lbl,
                            active = active,
                            accent = Color(0xFF38BDF8),
                            heightDp = 28,
                            onClick = { onUpdateConfig(config.copy(fgMode = mode)) }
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
                    text = if (config.targetShots > 0) "Finishes ~$estFinishClock • Safe Int ${String.format(Locale.US, "%.1fs", safeIntervalSec)}" else "Runs until STOP • Safe 5% / 500MB",
                    fontFamily = GeistMono,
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
                .heightIn(max = if (isLandscape) (configuration.screenHeightDp - 102).coerceAtLeast(258).dp else 440.dp)
                .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = Color(0xEB15171B), topBorderAlpha = 0.16f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 12.dp,
                    vertical = if (isLandscape) 6.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 10.dp)
        ) {
            // Single Ultra-Smooth 120fps Canvas DSLR Tick Ruler with AnimatedContent morph!
            AnimatedContent(
                targetState = activeCamTab,
                transitionSpec = {
                    (fadeIn(tween(170, easing = FastOutSlowInEasing)) + scaleIn(tween(190), initialScale = 0.98f)) togetherWith
                        fadeOut(tween(110))
                },
                label = "camTabMorph"
            ) { camTab ->
                Column(verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 10.dp)) {
            when (camTab) {
                CameraParamTab.SHUTTER -> {
                    AeStatusResetBar(
                        isAutoExposure = isAutoExposure,
                        expLabel = if (isAutoExposure && liveAutoExposureNs <= 0L) "…" else ExposureFormat.formatShutter(displayExpNs),
                        isoLabel = if (isAutoExposure && liveAutoIso <= 0) "…" else "ISO $displayIso",
                        accent = accent,
                        onResetAuto = onResetAutoExposure
                    )
                    val ssText = if (isAutoExposure) {
                        if (liveAutoExposureNs > 0L) "AUTO • ${ExposureFormat.formatShutter(displayExpNs)}" else "AUTO • METERING…"
                    } else {
                        "${ExposureFormat.formatShutter(config.startExposureNs)}${if (isTrailing) "  ⚠>${ruleMaxSec}s" else ""}"
                    }
                    SmoothTickRuler(
                        valueText = ssText,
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
                            if (isAutoExposure && !onHandoffAutoToManual()) return@SmoothTickRuler
                            val idx = v.roundToInt().coerceIn(0, shutterStops.lastIndex)
                            if (shutterStops[idx] != config.startExposureNs) {
                                dirtySettings = true
                                onUpdateConfig(config.copy(startExposureNs = shutterStops[idx]))
                            }
                        }
                    )
                    ShutterCoordinatedHint(config = displayConfig, liveLuma = liveLuma, lens = selectedLens)
                }
                CameraParamTab.ISO -> {
                    AeStatusResetBar(
                        isAutoExposure = isAutoExposure,
                        expLabel = if (isAutoExposure && liveAutoExposureNs <= 0L) "…" else ExposureFormat.formatShutter(displayExpNs),
                        isoLabel = if (isAutoExposure && liveAutoIso <= 0) "…" else "ISO $displayIso",
                        accent = accent,
                        onResetAuto = onResetAutoExposure
                    )
                    val isoText = if (isAutoExposure) {
                        if (liveAutoIso > 0) "AUTO • ISO $displayIso" else "AUTO • METERING…"
                    } else {
                        "ISO ${config.baseIso}"
                    }
                    SmoothTickRuler(
                        valueText = isoText,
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
                            if (isAutoExposure && !onHandoffAutoToManual()) return@SmoothTickRuler
                            val idx = v.roundToInt().coerceIn(0, isoStops.lastIndex)
                            if (isoStops[idx] != config.baseIso) {
                                dirtySettings = true
                                onUpdateConfig(config.copy(baseIso = isoStops[idx]))
                            }
                        }
                    )
                    IsoCoordinatedHint(config = displayConfig, liveLuma = liveLuma, lens = selectedLens)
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
                                fontFamily = GeistMono,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF9CA3AF)
                            )
                            Text(
                                text = String.format(Locale.US, "Auto Max S %.1fs • SAFE", autoMaxSec),
                                fontFamily = GeistMono,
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
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF7DD3FC)
                            )
                        }
                        GrailCinemaSlider(
                            value = config.nightEvBias,
                            onValueChange = {
                                dirtySettings = true
                                onUpdateConfig(config.copy(nightEvBias = (it * 10f).roundToInt() / 10f))
                            },
                            valueRange = -1.5f..1.5f,
                            accentColor = Color(0xFF7DD3FC),
                            hapticDetents = 30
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
                                fontFamily = GeistMono,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFCD34D)
                            )
                        }
                        GrailCinemaSlider(
                            value = config.sunEvBias,
                            onValueChange = {
                                dirtySettings = true
                                onUpdateConfig(config.copy(sunEvBias = (it * 10f).roundToInt() / 10f))
                            },
                            valueRange = -1.5f..1.5f,
                            accentColor = Color(0xFFFCD34D),
                            hapticDetents = 30
                        )
                        EvCoordinatedHint(config = config, liveLuma = liveLuma)
                    }
                }
                CameraParamTab.WB -> {
                    val wbDisplay = when {
                        config.wbKelvin in 2500..8500 -> "${config.wbKelvin}K"
                        isWbLocked -> "WB LOCKED"
                        else -> "AUTO WB"
                    }
                    val wbSliderVal = if (config.wbKelvin in 2500..8500) config.wbKelvin.toFloat() else 5600f
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmoothTickRuler(
                            valueText = wbDisplay,
                            value = wbSliderVal,
                            minValue = 2500f,
                            maxValue = 8500f,
                            accentColor = Color(0xFFF59E0B),
                            majorTickStep = 1000f,
                            minorTicksPerMajor = 5,
                            labelFormatter = { v -> "${(v / 1000f).toInt()}K" },
                            onValueChange = { v ->
                                val k = ((v / 100f).toInt() * 100).coerceIn(2500, 8500)
                                onUpdateConfig(config.copy(wbKelvin = k, awbLocked = true, autoWbRamp = false))
                                onSetWhiteBalance(k)
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            GlassPill(
                                text = if (isWbLocked && config.wbKelvin == 0) "LOCKED ✓" else "LOCK WB",
                                active = isWbLocked && config.wbKelvin == 0,
                                accent = Color(0xFF22C55E),
                                heightDp = 26,
                                modifier = Modifier.weight(1.1f),
                                onClick = {
                                    if (onLockLiveWb()) {
                                        onUpdateConfig(config.copy(wbKelvin = 0, awbLocked = true, autoWbRamp = false))
                                    }
                                }
                            )
                            GlassPill(
                                text = "AUTO",
                                active = !config.autoWbRamp && !isWbLocked && config.wbKelvin == 0,
                                accent = Color(0xFFF59E0B),
                                heightDp = 26,
                                modifier = Modifier.weight(0.85f),
                                onClick = {
                                    onUpdateConfig(config.copy(wbKelvin = 0, awbLocked = false, autoWbRamp = false))
                                    onUnlockAutoWb()
                                }
                            )
                            listOf(3200 to "3200K", 5600 to "5600K").forEach { (k, lbl) ->
                                val active = !config.autoWbRamp && config.wbKelvin == k
                                GlassPill(
                                    text = lbl,
                                    active = active,
                                    accent = Color(0xFFF59E0B),
                                    heightDp = 26,
                                    modifier = Modifier.weight(0.95f),
                                    onClick = {
                                        onUpdateConfig(config.copy(wbKelvin = k, awbLocked = true, autoWbRamp = false))
                                        onSetWhiteBalance(k)
                                    }
                                )
                            }
                            GlassPill(
                                text = "RAMP",
                                active = config.autoWbRamp,
                                accent = Color(0xFF38BDF8),
                                heightDp = 26,
                                modifier = Modifier.weight(0.85f),
                                onClick = {
                                    val next = !config.autoWbRamp
                                    onUpdateConfig(config.copy(autoWbRamp = next, awbLocked = false))
                                }
                            )
                        }
                        WbCoordinatedHint(wbKelvin = config.wbKelvin)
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
                    FocusCoordinatedHint(afAutoMode = afAutoMode, focusDiopters = config.focusDistanceDiopters)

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
                }
            }

            // Parameter tabs live in the matte hardware center ring above this recessed bay
        }
    }

    // ---------- PRESETS SHEET ----------
    val presetsSheet: @Composable (Modifier) -> Unit = { mod ->
        Column(
            modifier = mod
                .heightIn(max = if (isLandscape) (configuration.screenHeightDp - 102).coerceAtLeast(258).dp else 460.dp)
                .grailFrostedGlass(cornerRadius = 22.dp, topColor = Color(0xE8171920), bottomColor = Color(0xF20A0B0E))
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
                    fontFamily = GeistMono,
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
                            fontFamily = GeistMono,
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

    // Reusable Matte Hardware Viewfinder Window (Rounded 24dp Inset Frame with ALL Live Overlays)
    val hardwareViewfinder: @Composable (Modifier) -> Unit = { vfMod ->
        Box(
            modifier = vfMod
                .clip(RoundedCornerShape(if (isLandscape) 20.dp else 24.dp))
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(if (isLandscape) 20.dp else 24.dp))
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(focusZoomActive, deckMode, presetsOpen) {
                            detectTapGestures(
                                onTap = { pos ->
                                    if (focusZoomActive && size.width > 0 && size.height > 0) {
                                        loupeNormX = (pos.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                                        loupeNormY = (pos.y / size.height.toFloat()).coerceIn(0.08f, 0.85f)
                                        loupePlaced = true
                                    } else if (presetsOpen) {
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
                                        applyTextureAspectTransform(this@apply, w, h, ps.width, ps.height, currentDisplayRotation)
                                    }
                                    onSurfaceAvailable(st)
                                }
                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                                    val ps = selectedLens?.previewSize
                                    if (ps != null) {
                                        applyTextureAspectTransform(this@apply, w, h, ps.width, ps.height, currentDisplayRotation)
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD62218))
                    ) {
                        Text("Enable Camera Access", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Live Focus Peaking Overlay
            val vfPeak = peakOverlayBitmap
            if (focusPeakingOn && vfPeak != null) {
                Image(
                    bitmap = vfPeak.asImageBitmap(),
                    contentDescription = "Focus Peaking Overlay",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Grid & Horizon Level
            if (gridMode != GridOverlayMode.OFF || tripodBumped) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (gridMode == GridOverlayMode.THIRDS) {
                        val lineC = Color.White.copy(alpha = 0.16f)
                        drawLine(lineC, Offset(w / 3f, 0f), Offset(w / 3f, h), 1f)
                        drawLine(lineC, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), 1f)
                        drawLine(lineC, Offset(0f, h / 3f), Offset(w, h / 3f), 1f)
                        drawLine(lineC, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), 1f)
                        val levelColor = when {
                            tripodBumped -> Color(0xFFD62218)
                            abs(rollDegrees) < 0.8f -> Color(0xFF22C55E)
                            else -> Color.White.copy(alpha = 0.72f)
                        }
                        // Fixed center horizon reference ticks
                        drawLine(Color.White.copy(alpha = 0.30f), Offset(w * 0.40f, h / 2f), Offset(w * 0.415f, h / 2f), 1.5f)
                        drawLine(Color.White.copy(alpha = 0.30f), Offset(w * 0.585f, h / 2f), Offset(w * 0.60f, h / 2f), 1.5f)
                        if (abs(rollDegrees) < 0.8f && !tripodBumped) {
                            drawCircle(Color(0x3322C55E), radius = 12f, center = Offset(w / 2f, h / 2f))
                        }
                        rotate(degrees = -rollDegrees, pivot = Offset(w / 2f, h / 2f)) {
                            drawLine(levelColor, Offset(w * 0.425f, h / 2f), Offset(w * 0.478f, h / 2f), 2.4f)
                            drawLine(levelColor, Offset(w * 0.522f, h / 2f), Offset(w * 0.575f, h / 2f), 2.4f)
                            drawCircle(levelColor, radius = 3.2f, center = Offset(w / 2f, h / 2f))
                        }
                    }
                }
            }

            // Zebra Exposure Warning Overlay
            val zb = zebraBitmap
            if (zebraOn && zb != null) {
                Image(
                    bitmap = zb.asImageBitmap(),
                    contentDescription = "Zebra Exposure Warning",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tap-to-Focus Reticle
            val fp = tapFocusPos
            if (fp != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = 34f,
                        center = fp,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5f)
                    )
                    drawCircle(color = Color(0xFFD62218), radius = 4f, center = fp)
                }
            }

            // Test Preview Flash
            if (flashAlpha > 0.01f) {
                Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
            }

            // Star Focus Sharpness Meter HUD (live FWHM + Peak-Hold in MF mode)
            AnimatedVisibility(
                visible = activeCamTab == CameraParamTab.FOCUS && !testPreviewOpen && !presetsOpen && !stealthOpen,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp),
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(110))
            ) {
                StarFocusMeterHud(
                    sharpnessPct = starFocusSharpPct,
                    peakHoldPct = starFocusPeakPct,
                    fwhmPx = starFocusFwhmPx,
                    tackSharp = starFocusTackSharp,
                    onResetPeak = { starFocusPeakPct = starFocusSharpPct }
                )
            }

            // Sky Brain Live Phase Pill + 10s auto-minimizing Next-Event Mini-Log
            if (skySnapshot != null && !(focusZoomActive && loupePlaced && activeCamTab == CameraParamTab.FOCUS)) {
                CameraSkyPhasePill(
                    snapshot = skySnapshot,
                    onOpenTimeline = onOpenSkyTimeline,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 10.dp, start = 10.dp)
                )
            }

            // Floating 5x / 10x Focus Zoom Loupe (TopStart inside Viewfinder — ZERO overlap!)
            AnimatedVisibility(
                visible = focusZoomActive && loupePlaced && activeCamTab == CameraParamTab.FOCUS,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 10.dp, start = 10.dp),
                enter = fadeIn(tween(130)) +
                    scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = 0.58f, stiffness = 480f)),
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.90f)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD8141518))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 5.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassPill(text = "5×", active = loupeZoomLevel == 5, accent = Color(0xFF2B2D32), heightDp = 22, onClick = { loupeZoomLevel = 5 })
                        GlassPill(text = "10×", active = loupeZoomLevel == 10, accent = Color(0xFF2B2D32), heightDp = 22, onClick = { loupeZoomLevel = 10 })
                        GlassPill(text = "✕", active = false, accent = Color(0xFF2B2D32), heightDp = 22, onClick = { focusZoomActive = false; loupePlaced = false })
                    }
                    Box(
                        modifier = Modifier
                            .size(if (isLandscape) 108.dp else 132.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF060608))
                            .border(1.5.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = loupeBitmap
                        if (bmp != null) {
                            Image(bitmap = bmp.asImageBitmap(), contentDescription = "Focus Zoom Loupe", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            val lp = loupePeakBitmap
                            if (focusPeakingOn && lp != null) {
                                Image(bitmap = lp.asImageBitmap(), contentDescription = "Loupe Focus Peaking", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        } else {
                            Text("Loading...", fontFamily = GeistMono, fontSize = 9.sp, color = Color.White.copy(alpha = 0.6f))
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - 16f, cy), Offset(cx - 4f, cy), 1.6f)
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx + 4f, cy), Offset(cx + 16f, cy), 1.6f)
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy - 16f), Offset(cx, cy - 4f), 1.6f)
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy + 4f), Offset(cx, cy + 16f), 1.6f)
                        }
                    }
                }
            }

            // Live Pro RGB + Luma Histogram Card (TopEnd inside Viewfinder, collapsible)
            if (histoVisible) {
                MiniRgbHistogramCard(
                    lumaBins = liveHistogram,
                    rgbHist = liveRgbHistogram,
                    zebraOn = zebraOn,
                    zebraOverPct = zebraOverPct,
                    zebraUnderPct = zebraUnderPct,
                    onCollapse = { histoVisible = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 10.dp)
                )
            }

            // Ultra-Clean Viewfinder Bottom Utility Bar (LAND/PORT, HISTO, ZEBRA | PEAK, Test)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000))))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassPill(
                        text = if (isLandscape) "⟳ PORT" else "⟳ LAND",
                        active = isLandscape,
                        accent = Color(0xFF2B2D32),
                        heightDp = 24,
                        onClick = toggleOrientation
                    )
                    GlassPill(
                        text = "HISTO",
                        active = histoVisible,
                        accent = Color(0xFF38BDF8),
                        bgOverride = if (histoVisible) Color(0x4538BDF8) else Color(0x880E0F11),
                        heightDp = 24,
                        onClick = { histoVisible = !histoVisible }
                    )
                    GlassPill(
                        text = if (zebraOn) "ZEBRA" else "ZEBRA",
                        active = zebraOn,
                        accent = Color(0xFFD62218),
                        bgOverride = if (zebraOn) Color(0x55D62218) else Color(0x880E0F11),
                        heightDp = 24,
                        onClick = { zebraOn = !zebraOn }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassPill(
                        text = "◉ Test",
                        active = dirtySettings,
                        accent = if (dirtySettings) Color(0xFFD62218) else Color(0xFF2B2D32),
                        bgOverride = if (dirtySettings) Color(0x55D62218) else Color(0x880E0F11),
                        heightDp = 24,
                        onClick = triggerTestPreview
                    )
                    GlassPill(
                        text = if (focusPeakingOn) "PEAK ${focusSharpnessPct}%" else "PEAK",
                        active = focusPeakingOn,
                        accent = Color(0xFF22C55E),
                        bgOverride = if (focusPeakingOn) Color(0x4022C55E) else Color(0x880E0F11),
                        heightDp = 24,
                        fixedWidthDp = 70,
                        tabularNums = true,
                        onClick = { focusPeakingOn = !focusPeakingOn }
                    )
                }
            }
        }
    }

    // Reusable Top Matte Hardware Bar: [⌂ | ☾]   [ ✦ PRESET ▾ • BAT ]   [▦ | ◫]
    val topHardwareBar: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Dual Hardware Well: Home + OLED Stealth Dim
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF17181B))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(999.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassCircle(text = "⌂", sizeDp = 30, onClick = onOpenHome)
                GlassCircle(
                    text = "☾",
                    active = stealthOpen,
                    accent = Color(0xFF2B2D32),
                    sizeDp = 30,
                    activeRotationDeg = -22f,
                    onClick = { stealthOpen = true }
                )
                GlassCircle(
                    text = "◉",
                    active = astroRedMode,
                    accent = Color(0xFFD62218),
                    sizeDp = 30,
                    onClick = onToggleAstroRedMode
                )
            }

            // Prominent Vermilion PRESET Studio Button (impossible to miss in Portrait & Landscape!)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x2EE53924))
                    .border(1.2.dp, Color(0xB8E53924), RoundedCornerShape(999.dp))
                    .bouncyClick(pressedScale = 0.93f) { presetsOpen = !presetsOpen }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (thermalWarn) Color(0xFFF59E0B) else Color(0xFF22C55E))
                )
                Text(
                    text = "PRESET: ${selectedPreset.name.uppercase(Locale.US)} ▾",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = "${batteryPct}%",
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Right Dual Hardware Well: Grid + Library/Export
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF17181B))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(999.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassCircle(
                    text = "▦",
                    active = gridMode != GridOverlayMode.OFF,
                    accent = Color(0xFF2B2D32),
                    sizeDp = 30,
                    activeRotationDeg = 90f,
                    onClick = {
                        gridMode = if (gridMode == GridOverlayMode.OFF) GridOverlayMode.THIRDS else GridOverlayMode.OFF
                    }
                )
                GlassCircle(text = "◫", sizeDp = 30, onClick = onOpenLibrary)
            }
        }
    }

    // Reusable Middle Hardware Selector Row: [4.0s]  [ SS | ISO | EV | WB | MF ]  [450F]
    val middleSelectorRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(
                text = String.format(Locale.US, "%.1fs", baseIntervalSec),
                active = true,
                accent = intervalTrafficColor(config.intervalMs, config.startExposureNs),
                bgOverride = intervalTrafficColor(config.intervalMs, config.startExposureNs).copy(alpha = if (deckMode == BottomDeckMode.INTERVAL) 0.28f else 0.16f),
                heightDp = 30,
                onClick = {
                    presetsOpen = false
                    deckMode = if (deckMode == BottomDeckMode.INTERVAL) BottomDeckMode.NONE else BottomDeckMode.INTERVAL
                }
            )

            // Center Matte Hardware Ring: SS | ISO | EV | WB | MF
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF17181B))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 3.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraParamTab.entries.forEach { tab ->
                    val isSel = deckMode != BottomDeckMode.INTERVAL && tab == activeCamTab
                    val tabBg by animateColorAsState(
                        targetValue = if (isSel) Color(0xFF2B2D32) else Color.Transparent,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
                        label = "hwRingBg"
                    )
                    val chipText = when (tab) {
                        CameraParamTab.SHUTTER -> if (isAutoExposure && liveAutoExposureNs <= 0L) "SS" else ExposureFormat.formatShutter(displayExpNs)
                        CameraParamTab.ISO -> if (isAutoExposure && liveAutoIso <= 0) "ISO" else if (isLandscape) "$displayIso" else "ISO $displayIso"
                        else -> tab.shortLabel
                    }
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(tabBg)
                            .border(
                                1.dp,
                                if (isSel) Color.White.copy(alpha = 0.24f) else Color.Transparent,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick(pressedScale = 0.90f) {
                                presetsOpen = false
                                deckMode = BottomDeckMode.NONE
                                if ((tab == CameraParamTab.SHUTTER || tab == CameraParamTab.ISO) && isAutoExposure) {
                                    onHandoffAutoToManual()
                                }
                                activeCamTab = tab
                            }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chipText,
                            fontFamily = GeistMono,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isSel) Color.White else if (isAutoExposure && (tab == CameraParamTab.SHUTTER || tab == CameraParamTab.ISO)) Color(0xFF4ADE80) else Color(0xFF838892),
                            maxLines = 1
                        )
                    }
                }
            }

            GlassPill(
                text = if (config.targetShots > 0) "${config.targetShots}F" else "∞",
                active = deckMode == BottomDeckMode.INTERVAL,
                accent = Color(0xFF2B2D32),
                bgOverride = if (deckMode == BottomDeckMode.INTERVAL) Color(0xFF2B2D32) else Color(0xFF17181B),
                heightDp = 30,
                onClick = {
                    presetsOpen = false
                    deckMode = if (deckMode == BottomDeckMode.INTERVAL) BottomDeckMode.NONE else BottomDeckMode.INTERVAL
                }
            )
        }
    }

    // ==================== MAIN MATTE HARDWARE CHASSIS ====================
    val anyModalOpen = presetsOpen || preShootConfirmOpen || framesDialogOpen
    val modalBlurRadius by animateDpAsState(
        targetValue = if (anyModalOpen) 14.dp else 0.dp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "modalBackdropBlur"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (anyModalOpen) 0.36f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "modalScrimAlpha"
    )

    val showDockPreviewChip = !testPreviewOpen &&
        !preShootConfirmOpen &&
        !presetsOpen &&
        !stealthOpen &&
        (dirtySettings || (liveLuma < 28f && config.startExposureNs >= 500_000_000L))

    val ssReadout = if (isAutoExposure && liveAutoExposureNs <= 0L) "AUTO" else ExposureFormat.formatShutter(displayExpNs)
    val isoReadout = if (isAutoExposure) "ISO $displayIso · AUTO" else "ISO $displayIso"
    val intReadout = "${String.format(Locale.US, "%.1fs", baseIntervalSec)} · ${if (config.targetShots > 0) "${config.targetShots}F" else "∞"}"
    val handleToggleWbLock: () -> Unit = {
        if (isWbLocked) {
            onUpdateConfig(config.copy(wbKelvin = 0, awbLocked = false, autoWbRamp = false))
            onUnlockAutoWb()
        } else {
            if (onLockLiveWb()) {
                onUpdateConfig(config.copy(wbKelvin = 0, awbLocked = true, autoWbRamp = false))
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08080A))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (modalBlurRadius > 0.5.dp) Modifier.blur(modalBlurRadius) else Modifier)
        ) {
        if (!isLandscape) {
            // PORTRAIT MATTE HARDWARE CAMERA CHASSIS (16dp edge rails, 10dp gap, floating frosted glass dock)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                topHardwareBar()
                hardwareViewfinder(Modifier.fillMaxWidth().weight(1f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .grailGlassChrome(
                            cornerRadius = 20.dp,
                            tintColor = Color(0xCC121318),
                            borderAccent = Color.White,
                            borderTopAlpha = 0.22f,
                            borderBottomAlpha = 0.06f
                        )
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DockNumericReadoutRow(
                        ssText = ssReadout,
                        isoText = isoReadout,
                        intervalText = intReadout,
                        isAuto = isAutoExposure
                    )
                    middleSelectorRow()
                    if (deckMode == BottomDeckMode.INTERVAL) {
                        intervalometerPanel(Modifier.fillMaxWidth())
                    } else {
                        cameraPanel(Modifier.fillMaxWidth())
                    }
                    DockShutterActionRow(
                        wbLocked = isWbLocked,
                        dirtyPreview = showDockPreviewChip,
                        ringColor = palette.shutterRing,
                        coreColor = palette.shutterCore,
                        onPreview = triggerTestPreview,
                        onToggleWbLock = handleToggleWbLock,
                        onShutter = {
                            presetsOpen = false
                            preShootConfirmOpen = true
                        }
                    )
                }
            }
        } else {
            // LANDSCAPE MATTE HARDWARE MONITOR CHASSIS (Left: Top Bar + Unobstructed Viewfinder | Right: Frosted Glass Control Column)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    topHardwareBar()
                    hardwareViewfinder(Modifier.fillMaxWidth().weight(1f))
                }

                Column(
                    modifier = Modifier
                        .widthIn(max = 276.dp)
                        .fillMaxHeight()
                        .grailGlassChrome(
                            cornerRadius = 20.dp,
                            tintColor = Color(0xCC121318),
                            borderAccent = Color.White,
                            borderTopAlpha = 0.22f,
                            borderBottomAlpha = 0.06f
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DockNumericReadoutRow(
                        ssText = ssReadout,
                        isoText = isoReadout,
                        intervalText = intReadout,
                        isAuto = isAutoExposure
                    )
                    middleSelectorRow()
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        if (deckMode == BottomDeckMode.INTERVAL) {
                            intervalometerPanel(Modifier.fillMaxWidth())
                        } else {
                            cameraPanel(Modifier.fillMaxWidth())
                        }
                    }
                    DockShutterActionRow(
                        wbLocked = isWbLocked,
                        dirtyPreview = showDockPreviewChip,
                        ringColor = palette.shutterRing,
                        coreColor = palette.shutterCore,
                        onPreview = triggerTestPreview,
                        onToggleWbLock = handleToggleWbLock,
                        onShutter = {
                            presetsOpen = false
                            preShootConfirmOpen = true
                        }
                    )
                }
            }
        }
        }

        if (scrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        presetsOpen = false
                        preShootConfirmOpen = false
                    }
            )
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
            PresetStudioSheet(
                selectedPreset = selectedPreset,
                currentConfig = config,
                maxHeightDp = if (isLandscape) (configuration.screenHeightDp - 64).coerceAtLeast(240) else 470,
                onApplyBuiltIn = { p -> onSelectPreset(p) },
                onApplyCustom = { cp ->
                    onUpdateConfig(
                        config.copy(
                            intervalMs = cp.intervalMs,
                            targetShots = cp.targetShots,
                            startExposureNs = cp.startExposureNs,
                            maxExposureNs = cp.maxExposureNs,
                            baseIso = cp.baseIso,
                            maxIso = cp.maxIso,
                            wbKelvin = cp.wbKelvin,
                            focusDistanceDiopters = cp.focusDistanceDiopters,
                            rampDirection = cp.rampDirection,
                            targetLuma = cp.targetLuma
                        )
                    )
                    if (cp.wbKelvin in 2800..8000) onSetWhiteBalance(cp.wbKelvin)
                },
                onClose = { presetsOpen = false },
                modifier = Modifier.fillMaxWidth()
            )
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
                        TestExposureCountdown(
                            exposureNs = config.startExposureNs,
                            accentColor = accent,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    testPreviewBitmap != null -> {
                        val safeBmp = testPreviewBitmap
                        if (safeBmp != null) Image(
                            bitmap = safeBmp.asImageBitmap(),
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
                            fontFamily = GeistMono,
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
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        val mfTxt = if (config.focusDistanceDiopters <= 0.01f) "∞" else String.format(Locale.US, "%.2fD", config.focusDistanceDiopters)
                        Text(
                            "${ExposureFormat.formatShutter(config.startExposureNs)} • ISO ${config.baseIso} • MF $mfTxt",
                            fontFamily = GeistMono,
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
                            fontFamily = GeistMono,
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
            enter = fadeIn(tween(170)) + scaleIn(spring(dampingRatio = 0.65f, stiffness = 480f), initialScale = 0.90f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.94f)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 326.dp)
                    .grailFrostedGlass(cornerRadius = 24.dp, topColor = Color(0xEB181B22), bottomColor = Color(0xF50A0B0E))
                    .border(1.dp, accent.copy(alpha = 0.60f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "READY TO SHOOT • ${selectedPreset.name}",
                    fontFamily = GeistMono,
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
            fontFamily = GeistMono,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor
        )
        Text(
            text = label,
            fontFamily = GeistMono,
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
                fontFamily = GeistMono,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = label,
                fontFamily = GeistMono,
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
            fontFamily = GeistMono,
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
            fontFamily = GeistMono,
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
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val pillScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.46f, stiffness = 540f),
        label = "matteShutterScale"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (isPressed) 0.78f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f),
        label = "matteDotScale"
    )
    val matteFill by animateColorAsState(
        targetValue = if (isPressed) Color(0xFFBD1D14) else Color(0xFFD62218),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 650f),
        label = "matteRedFill"
    )
    Box(
        modifier = Modifier
            .width(148.dp)
            .height(50.dp)
            .graphicsLayer {
                scaleX = pillScale
                scaleY = pillScale
            }
            .clip(RoundedCornerShape(999.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(matteFill, Color(0xFFAB1911))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.06f))
                ),
                RoundedCornerShape(999.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (hapticsEnabled) GrailHaptics.confirm(view)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .graphicsLayer {
                    scaleX = dotScale
                    scaleY = dotScale
                }
                .clip(CircleShape)
                .background(Color(0xFF0E0F11))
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

@Composable
private fun AeStatusResetBar(
    isAutoExposure: Boolean,
    expLabel: String,
    isoLabel: String,
    accent: Color,
    onResetAuto: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF101215))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (isAutoExposure) "AE LIVE • $expLabel • $isoLabel" else "MANUAL • $expLabel • $isoLabel",
            fontFamily = GeistMono,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isAutoExposure) Color(0xFF4ADE80) else Color(0xFFD1D5DB),
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (isAutoExposure) Color(0x2E22C55E) else accent.copy(alpha = 0.16f))
                .border(
                    1.dp,
                    if (isAutoExposure) Color(0x8822C55E) else accent.copy(alpha = 0.5f),
                    RoundedCornerShape(999.dp)
                )
                .bouncyClick(pressedScale = 0.92f, onClick = onResetAuto)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (isAutoExposure) "AUTO ON" else "RESET AUTO",
                fontFamily = GeistMono,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isAutoExposure) Color(0xFF4ADE80) else accent
            )
        }
    }
}

@Composable
private fun MiniRgbHistogramCard(
    lumaBins: IntArray,
    rgbHist: RgbHistogramData?,
    zebraOn: Boolean,
    zebraOverPct: Float,
    zebraUnderPct: Float,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalSum = lumaBins.sum().toFloat().coerceAtLeast(1f)
    val underPct = if (zebraOn) zebraUnderPct else (lumaBins.take(4).sum() * 100f / totalSum)
    val overPct = if (zebraOn) zebraOverPct else (lumaBins.takeLast(4).sum() * 100f / totalSum)
    val isOverWarn = overPct >= 2.0f
    val isUnderWarn = underPct >= 10.0f

    Column(
        modifier = modifier
            .width(172.dp)
            .grailGlassChrome(
                cornerRadius = 12.dp,
                tintColor = Color(0xCC0C0D12),
                borderAccent = when {
                    isOverWarn -> Color(0xFFD62218)
                    isUnderWarn -> Color(0xFF38BDF8)
                    else -> Color.White
                },
                borderTopAlpha = if (isOverWarn || isUnderWarn) 0.75f else 0.22f,
                borderBottomAlpha = if (isOverWarn || isUnderWarn) 0.40f else 0.08f
            )
            .bouncyClick(pressedScale = 0.96f, onClick = onCollapse)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (rgbHist != null) "RGB · Y" else "LUMA",
                fontFamily = GeistMono,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.80f),
                maxLines = 1
            )
            Text(
                text = if (isOverWarn) "CLIP ${String.format(Locale.US, "%.1f%%", overPct)} ×" else "SAFE ×",
                maxLines = 1,
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isOverWarn) Color(0xFFD62218) else Color(0xFF22C55E),
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
            if (rgbHist != null && rgbHist.luma32.size >= 32) {
                val n = 32
                val dx = size.width / (n - 1).toFloat()
                val bw = size.width / n.toFloat()
                for (i in 0 until n) {
                    val lh = rgbHist.luma32[i].coerceIn(0f, 1f) * size.height
                    drawRect(
                        color = Color.White.copy(alpha = 0.24f),
                        topLeft = Offset(i * bw, size.height - lh),
                        size = androidx.compose.ui.geometry.Size(bw * 0.9f, lh)
                    )
                }
                fun drawCurve(arr: FloatArray, strokeColor: Color) {
                    val p = Path()
                    for (i in 0 until n) {
                        val x = i * dx
                        val y = size.height - (arr[i].coerceIn(0f, 1f) * size.height)
                        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    drawPath(
                        path = p,
                        color = strokeColor,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                    )
                }
                drawCurve(rgbHist.r32, Color(0xFFEF4444).copy(alpha = 0.9f))
                drawCurve(rgbHist.g32, Color(0xFF22C55E).copy(alpha = 0.9f))
                drawCurve(rgbHist.b32, Color(0xFF38BDF8).copy(alpha = 0.9f))
            } else {
                val maxBin = (lumaBins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
                val bw = size.width / lumaBins.size.coerceAtLeast(1)
                lumaBins.forEachIndexed { idx, v ->
                    val bh = (v / maxBin) * size.height
                    drawRect(
                        color = when {
                            idx >= lumaBins.size - 4 -> Color(0xFFD62218)
                            idx < 4 -> Color(0xFF38BDF8)
                            else -> Color.White.copy(alpha = 0.80f)
                        },
                        topLeft = Offset(idx * bw, size.height - bh),
                        size = androidx.compose.ui.geometry.Size(bw * 0.88f, bh)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockNumericReadoutRow(
    ssText: String,
    isoText: String,
    intervalText: String,
    isAuto: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color(0xFF0B0C10))
            .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = ssText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontFeatureSettings = "tnum"
            )
        )
        Text(
            text = isoText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isAuto) Color(0xFF4ADE80) else Color(0xFFE5E7EB),
                fontFeatureSettings = "tnum"
            )
        )
        Text(
            text = intervalText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF9CA3AF),
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
private fun DockShutterActionRow(
    wbLocked: Boolean,
    dirtyPreview: Boolean,
    ringColor: Color,
    coreColor: Color,
    onPreview: () -> Unit,
    onToggleWbLock: () -> Unit,
    onShutter: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(84.dp)
                .height(38.dp)
                .clip(CircleShape)
                .background(if (dirtyPreview) Color(0x33D62218) else Color(0xFF17181E))
                .border(
                    1.dp,
                    if (dirtyPreview) Color(0xFFD62218) else Color.White.copy(alpha = 0.14f),
                    CircleShape
                )
                .bouncyClick(pressedScale = 0.94f, onClick = onPreview),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "PREVIEW",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = if (dirtyPreview) Color(0xFFFF8A80) else Color(0xFFE5E7EB),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        ShutterButton(
            ringColor = ringColor,
            coreColor = coreColor,
            onClick = onShutter
        )

        Box(
            modifier = Modifier
                .width(84.dp)
                .height(38.dp)
                .clip(CircleShape)
                .background(if (wbLocked) Color(0x2822C55E) else Color(0xFF17181E))
                .border(
                    1.dp,
                    if (wbLocked) Color(0xFF22C55E) else Color.White.copy(alpha = 0.14f),
                    CircleShape
                )
                .bouncyClick(pressedScale = 0.94f, onClick = onToggleWbLock),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (wbLocked) "WB LOCK ✓" else "WB LOCK",
                fontFamily = GeistMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                color = if (wbLocked) Color(0xFF4ADE80) else Color(0xFFE5E7EB),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


