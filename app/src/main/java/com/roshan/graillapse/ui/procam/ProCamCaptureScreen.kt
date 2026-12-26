package com.roshan.graillapse.ui.procam

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.camera.FocusPeakingEngine
import com.roshan.graillapse.camera.ZebraExposureEngine
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.HorizonSensor
import com.roshan.graillapse.engine.ThermalGuard
import com.roshan.graillapse.procam.AebCaptureEngine
import com.roshan.graillapse.procam.AstroStackEngine
import com.roshan.graillapse.procam.CrowdEraserEngine
import com.roshan.graillapse.procam.FocusStackEngine
import com.roshan.graillapse.procam.LiveCompositeEngine
import com.roshan.graillapse.procam.LiveNdEngine
import com.roshan.graillapse.procam.ProCamMode
import com.roshan.graillapse.procam.ProCamModeConfig
import com.roshan.graillapse.procam.ProCamResult
import com.roshan.graillapse.procam.ProCamRunState
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.theme.CameraUiSkin
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import com.roshan.graillapse.ui.theme.GrailColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private val CamWell = Color(0xCC0E0F11)
private val CamBorder = Color(0x26FFFFFF)
private val CamText = Color(0xFFF5F5F7)
private val CamMuted = Color(0xFF9AA3AF)
private val CamAmber = Color(0xFFF59E0B)
private val CamVermilion = Color(0xFFD62218)

@Composable
fun ProCamCaptureScreen(
    mode: ProCamMode,
    cameraController: Camera2Controller,
    selectedLens: CameraLensInfo?,
    horizonSensor: HorizonSensor,
    thermalGuard: ThermalGuard,
    uiSkin: CameraUiSkin,
    astroRedMode: Boolean,
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onToggleAstroRedMode: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val palette = GrailColors.paletteFor(uiSkin)
    val accentColor = palette.accent

    var config by remember(mode) { mutableStateOf(ProCamModeConfig()) }
    var runState by remember(mode) { mutableStateOf(ProCamRunState()) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var guideOpen by remember { mutableStateOf(false) }

    var showGrid by remember { mutableStateOf(true) }
    var showZebra by remember { mutableStateOf(false) }
    var showPeak by remember { mutableStateOf(false) }
    var zebraBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var peakBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var baseTiltRoll by remember { mutableFloatStateOf(0f) }

    val rollDeg by horizonSensor.rollDegrees.collectAsState()
    val liveExpNs by cameraController.liveExposureNs.collectAsState()
    val liveIso by cameraController.liveIso.collectAsState()
    val actualFocus by cameraController.actualFocusDiopters.collectAsState()
    val focusSupported = (selectedLens?.minFocusDistanceDiopters ?: 0f) > 0.05f

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
            cameraController.closeCamera()
        }
    }

    BackHandler {
        if (guideOpen) guideOpen = false else {
            activeJob?.cancel()
            onBack()
        }
    }

    LaunchedEffect(showZebra, showPeak, runState.running) {
        if ((!showZebra && !showPeak) || runState.running) {
            zebraBitmap = null
            peakBitmap = null
            return@LaunchedEffect
        }
        while (showZebra || showPeak) {
            val tv = textureViewRef
            val snap = if (tv != null && tv.isAvailable) runCatching { tv.getBitmap(240, 135) }.getOrNull() else null
            if (snap != null) {
                withContext(Dispatchers.Default) {
                    if (showZebra) zebraBitmap = ZebraExposureEngine.analyze(snap).overlayBitmap
                    if (showPeak) peakBitmap = FocusPeakingEngine.analyze(snap).overlayBitmap
                }
                snap.recycle()
            }
            delay(450L)
        }
    }

    val startOrStopCapture: () -> Unit = {
        if (runState.running) {
            GrailHaptics.tick(view)
            activeJob?.cancel()
            if (mode != ProCamMode.LIVE_COMPOSITE) {
                runState = runState.copy(running = false, oledDimmed = false, statusText = "CANCELLED")
            }
        } else if (hasCameraPermission && selectedLens != null) {
            GrailHaptics.confirm(view)
            baseTiltRoll = rollDeg
            val expToUse = if (liveExpNs > 0L) liveExpNs else 20_000_000L
            val isoToUse = if (liveIso > 0) liveIso else 200
            activeJob = scope.launch {
                runState = ProCamRunState(running = true, statusText = "LOCKING AE/AF/AWB…")
                try {
                    runProCamModeCapture(
                        context = context,
                        mode = mode,
                        cameraController = cameraController,
                        horizonSensor = horizonSensor,
                        thermalGuard = thermalGuard,
                        config = config,
                        expToUse = expToUse,
                        isoToUse = isoToUse,
                        focusToUse = actualFocus,
                        onStateUpdate = { transform -> runState = transform(runState) }
                    )
                    GrailHaptics.confirm(view)
                } catch (_: CancellationException) {
                    runState = runState.copy(running = false, oledDimmed = false)
                } catch (t: Throwable) {
                    runState = ProCamRunState(errorMessage = t.message ?: "Capture failed")
                }
            }
        } else {
            onRequestPermission()
        }
    }

    val expText = if (mode == ProCamMode.ASTRO_STACK) {
        "${config.astroShutterSec}s • ISO ${config.astroIso} • MF ∞"
    } else {
        "${ExposureFormat.formatShutter(liveExpNs)} • ISO $liveIso"
    }
    val outText = proCamOutputLabel(mode, config)

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Single blur pass on one parent wrapper instead of blurring camera & HUD separately
        Box(modifier = Modifier.fillMaxSize().then(if (guideOpen) Modifier.blur(14.dp) else Modifier)) {
            ProCamViewfinderLayer(
                mode = mode,
                cameraController = cameraController,
                selectedLens = selectedLens,
                hasCameraPermission = hasCameraPermission,
                isRunning = runState.running,
                liveCompositeThumb = runState.liveCompositeThumb,
                showGrid = showGrid,
                showZebra = showZebra,
                showPeak = showPeak,
                zebraBitmap = zebraBitmap,
                peakBitmap = peakBitmap,
                accentColor = accentColor,
                onTextureViewReady = { textureViewRef = it },
                onRequestPermission = onRequestPermission
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .displayCutoutPadding()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                ProCamTopBar(
                    title = mode.title,
                    astroRedMode = astroRedMode,
                    onBack = {
                        activeJob?.cancel()
                        onBack()
                    },
                    onOpenGuide = { guideOpen = true },
                    onToggleAstroRedMode = onToggleAstroRedMode
                )

                ProCamCenterBanners(
                    runState = runState,
                    rollDeg = rollDeg,
                    baseTiltRoll = baseTiltRoll,
                    accentColor = accentColor,
                    onDismissResult = { runState = runState.copy(lastResult = null) },
                    onViewResult = { res ->
                        res.outputUri?.let { uri ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "image/jpeg")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(intent)
                            }
                        }
                    }
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverlayToggleRow(
                        rollDeg = rollDeg,
                        showGrid = showGrid,
                        showZebra = showZebra,
                        showPeak = showPeak,
                        accentColor = accentColor,
                        onToggleGrid = { showGrid = !showGrid },
                        onToggleZebra = { showZebra = !showZebra },
                        onTogglePeak = { showPeak = !showPeak }
                    )
                    ProCamControlsDeck(
                        mode = mode,
                        config = config,
                        runState = runState,
                        exposureLabel = expText,
                        outputLabel = outText,
                        focusSupported = focusSupported,
                        accentColor = accentColor,
                        onUpdateConfig = { config = it },
                        onShutterOrStop = startOrStopCapture
                    )
                }
            }
        }

        if (runState.oledDimmed) {
            ProCamOledDimOverlay(
                statusText = runState.statusText,
                onWake = { runState = runState.copy(oledDimmed = false) }
            )
        }

        if (guideOpen) {
            ProCamGuideModal(
                mode = mode,
                accentColor = accentColor,
                onClose = { guideOpen = false }
            )
        }
    }
}

private fun proCamOutputLabel(mode: ProCamMode, config: ProCamModeConfig): String = when (mode) {
    ProCamMode.AEB_BRACKET -> if (config.aebAutoFusion) "${config.aebFrames}F + HDR" else "${config.aebFrames}F SET"
    ProCamMode.LIVE_ND -> "ND${config.liveNdFrames} SILK JPG"
    ProCamMode.LIVE_COMPOSITE -> "LIGHTEN LIVE"
    ProCamMode.ASTRO_STACK -> "${config.astroFrames}F STACK"
    ProCamMode.CROWD_ERASER -> "${config.eraserFrames}F MEDIAN"
    ProCamMode.FOCUS_STACK -> "${config.focusSlices}F + MERGED"
}

private suspend fun runProCamModeCapture(
    context: android.content.Context,
    mode: ProCamMode,
    cameraController: Camera2Controller,
    horizonSensor: HorizonSensor,
    thermalGuard: ThermalGuard,
    config: ProCamModeConfig,
    expToUse: Long,
    isoToUse: Int,
    focusToUse: Float,
    onStateUpdate: ((ProCamRunState) -> ProCamRunState) -> Unit
) {
    when (mode) {
        ProCamMode.AEB_BRACKET -> {
            val res = AebCaptureEngine.run(context, cameraController, config, expToUse, isoToUse, focusToUse) { c, t, msg ->
                onStateUpdate { it.copy(completedCount = c, targetCount = t, statusText = msg) }
            }
            onStateUpdate { ProCamRunState(lastResult = res, statusText = "DONE") }
        }
        ProCamMode.LIVE_ND -> {
            val res = LiveNdEngine.run(context, cameraController, horizonSensor, config, expToUse, isoToUse, focusToUse) { c, t, msg, warn ->
                onStateUpdate { it.copy(completedCount = c, targetCount = t, statusText = msg, bumpWarning = warn) }
            }
            onStateUpdate { ProCamRunState(lastResult = res, statusText = "DONE") }
        }
        ProCamMode.LIVE_COMPOSITE -> {
            LiveCompositeEngine.run(
                context, cameraController, config, expToUse, isoToUse, focusToUse,
                onFramePreview = { cnt, bmp, msg ->
                    onStateUpdate { it.copy(completedCount = cnt, targetCount = 0, statusText = msg, liveCompositeThumb = bmp) }
                },
                onFinalSaved = { res ->
                    onStateUpdate { ProCamRunState(lastResult = res, statusText = "DONE") }
                }
            )
        }
        ProCamMode.ASTRO_STACK -> {
            val res = AstroStackEngine.run(context, cameraController, thermalGuard, config) { c, t, msg, dim ->
                onStateUpdate { it.copy(completedCount = c, targetCount = t, statusText = msg, oledDimmed = dim) }
            }
            onStateUpdate { ProCamRunState(lastResult = res, statusText = "DONE") }
        }
        ProCamMode.CROWD_ERASER -> {
            val res = CrowdEraserEngine.run(context, cameraController, config, expToUse, isoToUse, focusToUse) { c, t, msg ->
                onStateUpdate { it.copy(completedCount = c, targetCount = t, statusText = msg) }
            }
            onStateUpdate { ProCamRunState(lastResult = res, statusText = "DONE") }
        }
        ProCamMode.FOCUS_STACK -> {
            val res = FocusStackEngine.run(context, cameraController, config, expToUse, isoToUse) { c, t, msg ->
                onStateUpdate { it.copy(completedCount = c, targetCount = t, statusText = msg) }
            }
            onStateUpdate { ProCamRunState(lastResult = res, statusText = "DONE") }
        }
    }
}

@Composable
private fun ProCamViewfinderLayer(
    mode: ProCamMode,
    cameraController: Camera2Controller,
    selectedLens: CameraLensInfo?,
    hasCameraPermission: Boolean,
    isRunning: Boolean,
    liveCompositeThumb: Bitmap?,
    showGrid: Boolean,
    showZebra: Boolean,
    showPeak: Boolean,
    zebraBitmap: Bitmap?,
    peakBitmap: Bitmap?,
    accentColor: Color,
    onTextureViewReady: (TextureView) -> Unit,
    onRequestPermission: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (hasCameraPermission && selectedLens != null) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        onTextureViewReady(this)
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                cameraController.openCamera(
                                    lens = selectedLens,
                                    texture = st,
                                    exposureNs = 10_000_000L,
                                    iso = 200,
                                    focusDiopters = 0f,
                                    lockAwb = false,
                                    enableRaw = false
                                )
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                cameraController.closeCamera()
                                return true
                            }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isRunning) {
                        detectTapGestures { offset ->
                            if (!isRunning && size.width > 0 && size.height > 0) {
                                cameraController.triggerTapToFocus(offset.x / size.width, offset.y / size.height)
                            }
                        }
                    }
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "TAP TO GRANT CAMERA PERMISSION",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.bouncyClick(onClick = onRequestPermission)
                )
            }
        }

        if (mode == ProCamMode.LIVE_COMPOSITE && isRunning && liveCompositeThumb != null) {
            Image(
                bitmap = liveCompositeThumb.asImageBitmap(),
                contentDescription = "Live Composite Preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (showGrid) RuleOfThirdsGridOverlay(modifier = Modifier.fillMaxSize())
        if (showZebra && !isRunning && zebraBitmap != null) {
            Image(bitmap = zebraBitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
        if (showPeak && !isRunning && peakBitmap != null) {
            Image(bitmap = peakBitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ProCamCenterBanners(
    runState: ProCamRunState,
    rollDeg: Float,
    baseTiltRoll: Float,
    accentColor: Color,
    onDismissResult: () -> Unit,
    onViewResult: (ProCamResult) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        val liveBump = if (runState.running && abs(rollDeg - baseTiltRoll) > 0.35f) {
            "TILT BUMP ${String.format(Locale.US, "%.2f°", abs(rollDeg - baseTiltRoll))} (>0.35°)"
        } else runState.bumpWarning
        if (!liveBump.isNullOrBlank()) StatusWarningBanner(text = liveBump, color = CamAmber)
        runState.errorMessage?.let { err -> StatusWarningBanner(text = err, color = CamVermilion) }
        runState.lastResult?.let { res ->
            ProCamResultToast(
                result = res,
                accentColor = accentColor,
                onDismiss = onDismissResult,
                onView = { onViewResult(res) }
            )
        }
    }
}

@Composable
private fun ProCamOledDimOverlay(statusText: String, onWake: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.90f))
            .clickable(onClick = onWake),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text = statusText, fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFEF4444))
            Text(text = "OLED STEALTH ACTIVE • TAP TO PEEK", fontFamily = GeistMono, fontSize = 9.5.sp, color = Color(0xFF636B78))
        }
    }
}

@Composable
private fun ProCamGuideModal(mode: ProCamMode, accentColor: Color, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        ProCamTextGuideSheet(mode = mode, accentColor = accentColor, onClose = onClose)
    }
}

@Composable
private fun ProCamTopBar(
    title: String,
    astroRedMode: Boolean,
    onBack: () -> Unit,
    onOpenGuide: () -> Unit,
    onToggleAstroRedMode: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(CamWell)
                    .border(1.dp, CamBorder, CircleShape)
                    .bouncyClick(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = CamText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    fontFamily = GeistSans,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = CamText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "JPG • NO RAW",
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CamMuted
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(CamWell)
                    .border(1.dp, CamBorder, CircleShape)
                    .bouncyClick(onClick = onOpenGuide)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "TEXT",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CamText
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (astroRedMode) CamVermilion.copy(alpha = 0.28f) else CamWell)
                    .border(1.dp, if (astroRedMode) CamVermilion else CamBorder, CircleShape)
                    .bouncyClick(onClick = onToggleAstroRedMode)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "RED",
                    fontFamily = GeistMono,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (astroRedMode) Color.White else CamMuted
                )
            }
        }
    }
}

@Composable
private fun OverlayToggleRow(
    rollDeg: Float,
    showGrid: Boolean,
    showZebra: Boolean,
    showPeak: Boolean,
    accentColor: Color,
    onToggleGrid: () -> Unit,
    onToggleZebra: () -> Unit,
    onTogglePeak: () -> Unit
) {
    val leveled = abs(rollDeg) <= 0.4f
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CamWell)
                .border(1.dp, if (leveled) Color(0x6622C55E) else CamBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = String.format(Locale.US, "HORIZON %+.1f°", rollDeg),
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (leveled) Color(0xFF22C55E) else CamText,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniTogglePill("GRID", showGrid, accentColor, onToggleGrid)
            MiniTogglePill("ZEBRA", showZebra, accentColor, onToggleZebra)
            MiniTogglePill("PEAK", showPeak, accentColor, onTogglePeak)
        }
    }
}

@Composable
private fun MiniTogglePill(
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) accentColor.copy(alpha = 0.24f) else CamWell)
            .border(1.dp, if (active) accentColor else CamBorder, RoundedCornerShape(999.dp))
            .bouncyClick(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) accentColor else CamMuted
        )
    }
}

@Composable
private fun StatusWarningBanner(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            fontFamily = GeistMono,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun ProCamResultToast(
    result: ProCamResult,
    accentColor: Color,
    onDismiss: () -> Unit,
    onView: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .grailSpecularCard(cornerRadius = 16.dp, surfaceColor = Color(0xEC14161A), topBorderAlpha = 0.24f)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        result.previewThumb?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = result.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = result.fileName,
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                color = CamText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = result.summaryText,
                fontFamily = GeistSans,
                fontSize = 10.5.sp,
                color = CamMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor)
                .bouncyClick(onClick = onView)
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = "VIEW",
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        }
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = "✕",
            fontFamily = GeistMono,
            fontSize = 11.sp,
            color = CamMuted,
            modifier = Modifier.bouncyClick(onClick = onDismiss)
        )
    }
}

@Composable
private fun RuleOfThirdsGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val c = Color.White.copy(alpha = 0.18f)
        val sw = 1.dp.toPx()
        drawLine(c, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeWidth = sw)
        drawLine(c, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeWidth = sw)
        drawLine(c, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeWidth = sw)
        drawLine(c, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeWidth = sw)
    }
}
