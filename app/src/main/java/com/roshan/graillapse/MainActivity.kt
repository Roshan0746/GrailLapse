package com.roshan.graillapse

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.camera.CapabilityProbe
import com.roshan.graillapse.camera.MeterZone
import com.roshan.graillapse.engine.AppSettingsStore
import com.roshan.graillapse.engine.CaptureFsmState
import com.roshan.graillapse.engine.ExportProgress
import com.roshan.graillapse.engine.ExportSettings
import com.roshan.graillapse.engine.DualZoneFgMode
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.FloatingHudService
import com.roshan.graillapse.engine.FgFrameMeta
import com.roshan.graillapse.engine.FrameMeta
import com.roshan.graillapse.engine.HolyGrailRampEngine
import com.roshan.graillapse.engine.HorizonSensor
import com.roshan.graillapse.engine.LapseForegroundService
import com.roshan.graillapse.engine.LapsePreset
import com.roshan.graillapse.engine.LapsePresetId
import com.roshan.graillapse.engine.PresetLibrary
import com.roshan.graillapse.engine.RampDirection
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.engine.SessionConfig
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.engine.SolarEphemeris
import com.roshan.graillapse.engine.TentRemoteServer
import com.roshan.graillapse.engine.ThermalGuard
import com.roshan.graillapse.engine.ZeroDriftScheduler
import com.roshan.graillapse.studio.ExportQueueManager
import com.roshan.graillapse.studio.StarTrailProcessor
import com.roshan.graillapse.studio.VideoExporter60
import com.roshan.graillapse.ui.ActiveCaptureScreen
import com.roshan.graillapse.ui.CaptureSetupScreen
import com.roshan.graillapse.ui.CrashReportScreen
import com.roshan.graillapse.util.CrashHandler
import com.roshan.graillapse.ui.ExportStudioScreen
import com.roshan.graillapse.ui.LaunchHubScreen
import com.roshan.graillapse.ui.RemoteConnectScreen
import com.roshan.graillapse.ui.SessionsLibraryScreen
import com.roshan.graillapse.ui.SettingsScreen
import com.roshan.graillapse.ui.SkyArScreen
import com.roshan.graillapse.ui.SkyTimelineScreen
import com.roshan.graillapse.ui.SplashScreen
import com.roshan.graillapse.procam.ProCamMode
import com.roshan.graillapse.ui.components.LocalHapticsEnabled
import com.roshan.graillapse.ui.procam.ProCamCaptureScreen
import com.roshan.graillapse.ui.procam.ProCamHubScreen
import com.roshan.graillapse.ui.theme.AstroRedLightWrapper
import com.roshan.graillapse.ui.theme.CameraUiSkin
import com.roshan.graillapse.ui.theme.GrailColors
import com.roshan.graillapse.ui.theme.GrailLapseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.math.log2

private sealed interface ScreenRoute {
    data object Splash : ScreenRoute
    data object Hub : ScreenRoute
    data object Setup : ScreenRoute
    data object ProCamHub : ScreenRoute
    data class ProCamCapture(val mode: ProCamMode) : ScreenRoute
    data object ActiveCapture : ScreenRoute
    data object RemoteConnect : ScreenRoute
    data object Library : ScreenRoute
    data object SkyTimeline : ScreenRoute
    data object SkyAr : ScreenRoute
    data object Settings : ScreenRoute
    data class ExportStudio(val session: SessionSummary) : ScreenRoute
}

class MainActivity : ComponentActivity() {

    private lateinit var cameraController: Camera2Controller
    private lateinit var sessionStore: SessionStore
    private lateinit var horizonSensor: HorizonSensor
    private lateinit var thermalGuard: ThermalGuard
    private val tentRemoteServer = TentRemoteServer()

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashHandler.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableDisplayCutoutLayout()
        enableHighRefreshRate()

        cameraController = Camera2Controller(this)
        sessionStore = SessionStore(this)
        horizonSensor = HorizonSensor(this)
        thermalGuard = ThermalGuard(this)

        horizonSensor.start()
        thermalGuard.start()

        setContent {
            GrailLapseTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF08080A))
                ) {
                    GrailLapseRoot(
                        activity = this@MainActivity,
                        cameraController = cameraController,
                        sessionStore = sessionStore,
                        horizonSensor = horizonSensor,
                        thermalGuard = thermalGuard,
                        tentRemoteServer = tentRemoteServer
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableHighRefreshRate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableHighRefreshRate()
        }
    }

    private fun enableDisplayCutoutLayout() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
    }

    private fun enableHighRefreshRate() {
        applyHighRefreshRateWindow(highUiRate = true)
    }

    fun applyHighRefreshRateWindow(highUiRate: Boolean) {
        runCatching {
            val activeDisplay = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: activeDisplay.supportedModes.maxByOrNull { it.refreshRate }
                ?: return
            val attrs = window.attributes
            if (highUiRate) {
                if (attrs.preferredDisplayModeId != bestMode.modeId || attrs.preferredRefreshRate != bestMode.refreshRate) {
                    attrs.preferredDisplayModeId = bestMode.modeId
                    attrs.preferredRefreshRate = bestMode.refreshRate
                    window.attributes = attrs
                }
                if (Build.VERSION.SDK_INT >= 35) {
                    runCatching {
                        val m = android.view.View::class.java.getMethod("setRequestedFrameRate", Float::class.javaPrimitiveType)
                        m.invoke(window.decorView, bestMode.refreshRate.coerceAtLeast(120f))
                    }
                }
            } else {
                // Keep UI compositor smooth without locking camera preview HAL to 120fps sensor stream
                if (attrs.preferredDisplayModeId != bestMode.modeId) {
                    attrs.preferredDisplayModeId = bestMode.modeId
                    window.attributes = attrs
                }
            }
        }
    }

    override fun onDestroy() {
        horizonSensor.stop()
        thermalGuard.stop()
        LapseForegroundService.stop(this)
        FloatingHudService.stop(this)
        tentRemoteServer.stop()
        cameraController.release()
        super.onDestroy()
    }
}

@Composable
private fun GrailLapseRoot(
    activity: ComponentActivity,
    cameraController: Camera2Controller,
    sessionStore: SessionStore,
    horizonSensor: HorizonSensor,
    thermalGuard: ThermalGuard,
    tentRemoteServer: TentRemoteServer
) {
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<ScreenRoute>(ScreenRoute.Splash) }
    var pendingCrashReport by remember { mutableStateOf(CrashHandler.readLastCrash(activity)) }
    LaunchedEffect(route) {
        CrashHandler.currentRoute = route::class.java.simpleName
        val isCameraPreviewRoute = route is ScreenRoute.Setup ||
            route is ScreenRoute.ProCamCapture ||
            route is ScreenRoute.ActiveCapture
        (activity as? MainActivity)?.applyHighRefreshRateWindow(highUiRate = !isCameraPreviewRoute)
    }

    val lenses = remember { CapabilityProbe.probeBackLenses(activity) }
    var selectedLens by remember { mutableStateOf(lenses.firstOrNull()) }
    var selectedPreset by remember { mutableStateOf(PresetLibrary.byId(LapsePresetId.SUNSET)) }
    // Default theme = Astro Night-Red
    val appPrefs = remember(activity) {
        activity.getSharedPreferences("graillapse_ui", android.content.Context.MODE_PRIVATE)
    }
    val appSettingsStore = remember(activity) { AppSettingsStore(activity) }
    var appSettings by remember { mutableStateOf(appSettingsStore.load()) }
    LaunchedEffect(appSettings.horizonCalibrationDeg, appSettings.tripodBumpSensitivity) {
        horizonSensor.calibrationOffsetDeg = appSettings.horizonCalibrationDeg
        horizonSensor.bumpThresholdDeg = appSettings.bumpThresholdDeg
    }
    var astroRedMode by remember { mutableStateOf(appPrefs.getBoolean("astro_red_mode", false)) }
    val toggleAstroRedMode: () -> Unit = {
        astroRedMode = !astroRedMode
        appPrefs.edit().putBoolean("astro_red_mode", astroRedMode).apply()
    }
    var uiSkin by remember { mutableStateOf(CameraUiSkin.ASTRO) }
    var meterZone by remember { mutableStateOf(MeterZone.SKY) }

    var config by remember {
        mutableStateOf(buildConfigFromPreset(selectedPreset, selectedLens, sessionStore))
    }

    var runtimeState by remember { mutableStateOf(RuntimeState()) }
    var sessions by remember { mutableStateOf(sessionStore.listSessions()) }
    var incompleteSession by remember { mutableStateOf(sessionStore.findLatestIncompleteSession()) }
    var skySnapshot by remember { mutableStateOf(SolarEphemeris.computeNow(activity)) }
    var isRefreshingLoc by remember { mutableStateOf(false) }
    var bubbleEnabled by remember { mutableStateOf(appPrefs.getBoolean("floating_bubble_enabled", false)) }

    fun doRefreshSkyLocation() {
        isRefreshingLoc = true
        SolarEphemeris.refreshLocationAndCompute(activity) { updated, _ ->
            skySnapshot = updated
            isRefreshingLoc = false
        }
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) doRefreshSkyLocation() else isRefreshingLoc = false
    }

    fun requestOrRefreshLocation() {
        if (SolarEphemeris.hasLocationPermission(activity)) {
            doRefreshSkyLocation()
        } else {
            locPermLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            skySnapshot = SolarEphemeris.computeNow(activity)
        }
    }

    var exportSettings by remember { mutableStateOf(ExportSettings()) }
    var exportProgress by remember { mutableStateOf(ExportProgress()) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    val exportQueueState by ExportQueueManager.state.collectAsState()

    val lutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                runCatching {
                    val lutDir = File(activity.filesDir, "luts").apply { mkdirs() }
                    val displayName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                        ?.takeIf { it.isNotBlank() } ?: "custom_lut.cube"
                    val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val destFile = File(lutDir, if (safeName.endsWith(".cube", true)) safeName else "$safeName.cube")
                    activity.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    withContext(Dispatchers.Main) {
                        exportSettings = exportSettings.copy(
                            lutPath = destFile.absolutePath,
                            lutName = destFile.nameWithoutExtension
                        )
                    }
                }
            }
        }
    }

    var captureJob by remember { mutableStateOf<Job?>(null) }
    var activeRampEngine by remember { mutableStateOf<HolyGrailRampEngine?>(null) }
    var isPaused by remember { mutableStateOf(false) }
    var isCapturingFlag by remember { mutableStateOf(false) }
    var remoteUrl by remember { mutableStateOf<String?>(null) }
    var lastSurfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }

    val liveLuma by cameraController.liveLuma.collectAsState()
    val liveHistogram by cameraController.liveHistogram.collectAsState()
    val liveRgbHistogram by cameraController.liveRgbHistogram.collectAsState()
    val isWbLocked by cameraController.isWbLockedFlow.collectAsState()
    val actualFocusDiopters by cameraController.actualFocusDiopters.collectAsState()
    val liveAutoExposureNs by cameraController.liveExposureNs.collectAsState()
    val liveAutoIso by cameraController.liveIso.collectAsState()
    val isAutoExposure by cameraController.isAutoExposureFlow.collectAsState()
    val rollDegrees by horizonSensor.rollDegrees.collectAsState()
    val tripodBumped by horizonSensor.tripodBumped.collectAsState()
    val thermalLevel by thermalGuard.thermalLevel.collectAsState()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCameraPerm = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    BackHandler(enabled = route !is ScreenRoute.Hub && route !is ScreenRoute.Splash) {
        when (route) {
            is ScreenRoute.ExportStudio -> {
                exportJob?.cancel()
                route = ScreenRoute.Library
            }
            is ScreenRoute.ProCamCapture -> route = ScreenRoute.ProCamHub
            is ScreenRoute.ProCamHub -> route = ScreenRoute.Hub
            is ScreenRoute.RemoteConnect -> route = ScreenRoute.Hub
            is ScreenRoute.Setup -> route = ScreenRoute.Hub
            is ScreenRoute.Library -> route = ScreenRoute.Hub
            is ScreenRoute.SkyTimeline -> route = ScreenRoute.Hub
            is ScreenRoute.SkyAr -> route = ScreenRoute.Hub
            is ScreenRoute.Settings -> route = ScreenRoute.Hub
            is ScreenRoute.ActiveCapture -> {
                runtimeState = runtimeState.copy(statusMessage = "Use STOP & SAVE (tap twice) to end shoot")
            }
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!hasCameraPerm) permLauncher.launch(perms.toTypedArray())
    }

    fun reopenPreviewIfReady(texture: SurfaceTexture? = lastSurfaceTexture, lens: CameraLensInfo? = selectedLens) {
        if (hasCameraPerm && texture != null && lens != null) {
            cameraController.openCamera(
                lens = lens,
                texture = texture,
                exposureNs = config.startExposureNs,
                iso = config.baseIso,
                focusDiopters = config.focusDistanceDiopters,
                lockAwb = config.awbLocked,
                enableRaw = config.captureRaw
            )
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, route, isCapturingFlag, hasCameraPerm, selectedLens, lastSurfaceTexture, bubbleEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    FloatingHudService.stop(activity)
                    if (route is ScreenRoute.Setup && !isCapturingFlag && hasCameraPerm) {
                        reopenPreviewIfReady(lastSurfaceTexture, selectedLens)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    // Keep captureJob + LapseForegroundService 100% alive for emergency calls/SMS.
                    // Optionally surface draggable floating bubble if user enabled it.
                    if (isCapturingFlag && bubbleEnabled && FloatingHudService.canDraw(activity)) {
                        val tgt = if (runtimeState.targetShots > 0) "${runtimeState.targetShots}" else "∞"
                        val sh = ExposureFormat.formatShutter(runtimeState.currentExposureNs)
                        FloatingHudService.show(
                            activity,
                            "${runtimeState.shotsCaptured}/$tgt • $sh • ${runtimeState.batteryPercent}%"
                        )
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun startCaptureLoop(runConfig: SessionConfig, startFrameIndex: Int = 1, initialEvShift: Float = 0f) {
        val lens = selectedLens ?: return
        captureJob?.cancel()
        isPaused = false
        isCapturingFlag = true
        horizonSensor.lockTripodBaseline()
        runtimeState = RuntimeState(
            fsmState = if (runConfig.startDelaySec > 0 && startFrameIndex == 1) CaptureFsmState.PRE_DELAY else CaptureFsmState.CAPTURING,
            sessionId = runConfig.sessionId,
            shotsCaptured = (startFrameIndex - 1).coerceAtLeast(0),
            targetShots = runConfig.targetShots,
            delayRemainingSec = if (startFrameIndex == 1) runConfig.startDelaySec else 0,
            currentExposureNs = runConfig.startExposureNs,
            currentIso = runConfig.baseIso,
            currentLuma = 0f,
            cumulativeEvShift = initialEvShift,
            effectiveIntervalMs = runConfig.intervalMs,
            elapsedMs = 0L,
            outliersRejected = 0,
            batteryPercent = LapseForegroundService.readBatteryPercent(activity),
            batteryTempC = LapseForegroundService.readBatteryTempC(activity),
            isCharging = LapseForegroundService.isCharging(activity),
            freeStorageMb = sessionStore.freeStorageMb(),
            lumaHistory = emptyList(),
            evHistory = emptyList(),
            shutterHistory = emptyList(),
            isoHistory = emptyList(),
            statusMessage = if (runConfig.startDelaySec > 0 && startFrameIndex == 1) "Waiting for tripod vibration to settle…" else "Starting capture…"
        )
        route = ScreenRoute.ActiveCapture

        LapseForegroundService.requestIgnoreBatteryOptimizations(activity)
        LapseForegroundService.start(activity)

        val ramp = HolyGrailRampEngine(
            minExposureNs = runConfig.minExposureNs,
            maxExposureNs = runConfig.maxExposureNs,
            baseIso = runConfig.baseIso,
            maxIso = runConfig.maxIso,
            deviceMinExposureNs = lens.minExposureNs,
            deviceMaxExposureNs = lens.maxExposureNs,
            deviceMinIso = lens.minIso,
            deviceMaxIso = lens.maxIso,
            targetLuma = runConfig.targetLuma,
            direction = runConfig.rampDirection
        ).apply {
            initialize(runConfig.startExposureNs, runConfig.baseIso, initialEvShift)
        }
        activeRampEngine = ramp

        captureJob = scope.launch {
            withContext(Dispatchers.IO) { sessionStore.createOrOpenSession(runConfig) }
            val scheduler = ZeroDriftScheduler(baseIntervalMs = runConfig.intervalMs)
            val lumaHistory = mutableListOf<Float>()
            val evHistory = mutableListOf<Float>()
            val shutterHistory = mutableListOf<Float>()
            val isoHistory = mutableListOf<Float>()
            var shotIndex = startFrameIndex
            var shotsTaken = startFrameIndex - 1
            var fgShotsTaken = 0
            var spikeFramesCount = 0
            var wasCharging = false
            var chargerDropped = false
            var zeroLightCount = 0
            val startedAtMs = SystemClock.elapsedRealtime()

            if (runConfig.startDelaySec > 0 && startFrameIndex == 1) {
                for (rem in runConfig.startDelaySec downTo 1) {
                    if (!isCapturingFlag) break
                    runtimeState = runtimeState.copy(
                        fsmState = CaptureFsmState.PRE_DELAY,
                        delayRemainingSec = rem,
                        targetShots = runConfig.targetShots,
                        shotsCaptured = shotsTaken,
                        statusMessage = "Waiting for tripod vibration to settle…"
                    )
                    delay(1000L)
                }
            }

            scheduler.start(SystemClock.elapsedRealtime())

            try {
                while (isCapturingFlag) {
                    if (runConfig.targetShots > 0 && shotsTaken >= runConfig.targetShots) {
                        runtimeState = runtimeState.copy(
                            fsmState = CaptureFsmState.COMPLETED,
                            statusMessage = "Target shot count reached. Saved session."
                        )
                        break
                    }

                    val bat = LapseForegroundService.readBatteryPercent(activity)
                    val tempC = LapseForegroundService.readBatteryTempC(activity)
                    val chargingNow = LapseForegroundService.isCharging(activity)
                    if (wasCharging && !chargingNow) chargerDropped = true
                    if (chargingNow) chargerDropped = false
                    wasCharging = chargingNow
                    val freeMb = sessionStore.freeStorageMb()
                    if (bat < 5 || freeMb < 400L) {
                        runtimeState = runtimeState.copy(
                            fsmState = CaptureFsmState.COMPLETED,
                            batteryPercent = bat,
                            batteryTempC = tempC,
                            freeStorageMb = freeMb,
                            statusMessage = if (bat < 5) "Low battery (<5%) — safe stop." else "Low storage (<500MB) — safe stop."
                        )
                        break
                    }
                    if (thermalLevel.shouldDimPreview) {
                        delay(500L)
                    }

                    if (isPaused) {
                        runtimeState = runtimeState.copy(
                            fsmState = CaptureFsmState.PAUSED,
                            batteryPercent = bat,
                            batteryTempC = tempC,
                            freeStorageMb = freeMb,
                            statusMessage = "Paused. Tap RESUME to continue."
                        )
                        delay(200L)
                        continue
                    }

                    val proceed = scheduler.awaitNextShot(
                        isActive = { isCapturingFlag && !isPaused },
                        onTick = { remMs ->
                            runtimeState = runtimeState.copy(
                                fsmState = CaptureFsmState.CAPTURING,
                                nextShotInMs = remMs,
                                elapsedMs = SystemClock.elapsedRealtime() - startedAtMs,
                                batteryPercent = bat,
                                batteryTempC = tempC,
                                isCharging = chargingNow,
                                chargerDropped = chargerDropped,
                                freeStorageMb = freeMb
                            )
                        }
                    )
                    if (!proceed) continue

                    val shotTimeoutMs = (runConfig.intervalMs + 8_000L).coerceAtLeast(15_000L)
                    val frame = try {
                        withTimeout(shotTimeoutMs) {
                            cameraController.captureSingleFrame(
                                exposureNs = ramp.currentExposureNs,
                                iso = ramp.currentIso,
                                captureRaw = false
                            )
                        }
                    } catch (e: Exception) {
                        runtimeState = runtimeState.copy(
                            statusMessage = "Recovering camera stream… (${e.message ?: "timeout"})"
                        )
                        reopenPreviewIfReady(lastSurfaceTexture, selectedLens)
                        delay(1200L)
                        continue
                    }

                    // JPEG EOI magic-byte integrity guard (0xFF 0xD9)
                    val jb = frame.jpegBytes
                    val jpegValid = jb.size >= 10_240 &&
                        (jb[jb.size - 2].toInt() and 0xFF) == 0xFF &&
                        (jb[jb.size - 1].toInt() and 0xFF) == 0xD9
                    if (!jpegValid) {
                        runtimeState = runtimeState.copy(statusMessage = "⚠ Corrupt frame skipped — retrying…")
                        delay(400L)
                        continue
                    }

                    val savedFile = withContext(Dispatchers.IO) {
                        val jpg = sessionStore.saveJpegFrame(runConfig.sessionId, shotIndex, jb)
                        if (frame.dngBytes != null) {
                            sessionStore.saveDngFrame(runConfig.sessionId, shotIndex) { out -> out.write(frame.dngBytes) }
                        }
                        jpg
                    }

                    ramp.syncActualExposure(frame.actualExposureNs, frame.actualIso)
                    val skyRate = if (runConfig.rampDirection == RampDirection.NIGHT_TO_DAY) skySnapshot.phase.evRatePerMin else -skySnapshot.phase.evRatePerMin
                    val updated = ramp.onFrameMeasured(
                        measuredLuma = frame.measuredLuma,
                        skyEvPerMin = skyRate,
                        intervalSec = (runConfig.intervalMs / 1000f).coerceAtLeast(1f),
                        highClipPct = frame.highClipPct,
                        lowClipPct = frame.lowClipPct
                    )
                    // Smooth Day-to-Night Kelvin White Balance ramp driven by solar elevation
                    val appliedWbKelvin = if (runConfig.autoWbRamp) {
                        val targetK = SolarEphemeris.recommendedWbKelvin(skySnapshot.sunElevationDeg)
                        val curK = runtimeState.currentWbKelvin.takeIf { it in 2500..9000 } ?: targetK
                        val nextK = when {
                            targetK > curK + 25 -> curK + 25
                            targetK < curK - 25 -> curK - 25
                            else -> targetK
                        }
                        if (nextK != runtimeState.currentWbKelvin) {
                            cameraController.setWhiteBalanceKelvin(nextK)
                        }
                        nextK
                    } else {
                        runConfig.wbKelvin
                    }
                    shotsTaken += 1
                    shotIndex += 1
                    if (updated.isSpikeFrame) {
                        spikeFramesCount += 1
                        withContext(Dispatchers.IO) {
                            sessionStore.appendSpikeFrame(runConfig.sessionId, shotsTaken, updated.spikeReason, savedFile.name)
                        }
                    }
                    val atCeiling = updated.exposureNs >= (runConfig.maxExposureNs * 0.98).toLong() && updated.iso >= runConfig.maxIso
                    zeroLightCount = if (atCeiling && frame.measuredLuma < 8f) zeroLightCount + 1 else 0

                    lumaHistory.add(frame.measuredLuma)
                    if (lumaHistory.size > 60) lumaHistory.removeAt(0)
                    evHistory.add(updated.cumulativeEvShift)
                    if (evHistory.size > 60) evHistory.removeAt(0)
                    val shutterLog = log2((frame.actualExposureNs / 1_000_000_000.0).coerceAtLeast(1.0 / 4000.0)).toFloat()
                    val isoLog = log2(frame.actualIso.coerceAtLeast(50).toDouble()).toFloat()
                    shutterHistory.add(shutterLog)
                    if (shutterHistory.size > 60) shutterHistory.removeAt(0)
                    isoHistory.add(isoLog)
                    if (isoHistory.size > 60) isoHistory.removeAt(0)

                    withContext(Dispatchers.IO) {
                        sessionStore.appendTelemetry(
                            runConfig.sessionId,
                            FrameMeta(
                                index = shotsTaken,
                                timestampNs = frame.timestampNs,
                                exposureNs = frame.actualExposureNs,
                                iso = frame.actualIso,
                                luma = frame.measuredLuma,
                                evShift = updated.cumulativeEvShift,
                                fileName = savedFile.name
                            )
                        )
                        sessionStore.writeManifest(
                            config = runConfig,
                            frameCount = shotsTaken,
                            completed = false,
                            lastExposureNs = updated.exposureNs,
                            lastIso = updated.iso,
                            lastEvShift = updated.cumulativeEvShift
                        )
                    }

                    scheduler.advanceAfterCapture(frame.actualExposureNs)

                    // Fail-Proof Sky-First Dual-Zone FG Capture (isolated fg/ folder, never blocks main sky shoot)
                    val shouldTryFg = when (runConfig.fgMode) {
                        DualZoneFgMode.OFF -> false
                        DualZoneFgMode.START_1X -> fgShotsTaken == 0 && shotsTaken == 1
                        DualZoneFgMode.EVERY_15 -> shotsTaken == 1 || shotsTaken % 15 == 0
                        DualZoneFgMode.EVERY_1 -> true
                    }
                    var fgGuardNote = ""
                    if (shouldTryFg) {
                        val fgExpCapNs = 4_000_000_000L
                        val targetFgExpNs = (frame.actualExposureNs * 2L)
                            .coerceIn(lens.minExposureNs, lens.maxExposureNs.coerceAtMost(fgExpCapNs))
                        val fgBudgetMs = runConfig.intervalMs - (frame.actualExposureNs / 1_000_000L) - 1_200L
                        val storageSafe = freeMb >= 1024L
                        val thermalSafe = !thermalLevel.shouldDimPreview
                        val timingSafe = (runConfig.fgMode == DualZoneFgMode.START_1X && fgShotsTaken == 0) ||
                            fgBudgetMs >= (targetFgExpNs / 1_000_000L + 600L)

                        when {
                            !storageSafe -> fgGuardNote = "FG paused (<1GB free)"
                            !thermalSafe -> fgGuardNote = "FG paused (thermal)"
                            !timingSafe -> fgGuardNote = "FG skipped (interval tight)"
                            else -> {
                                val nextFgIdx = fgShotsTaken + 1
                                try {
                                    val fgFrame = withTimeout(12_000L) {
                                        cameraController.captureSingleFrame(
                                            exposureNs = targetFgExpNs,
                                            iso = frame.actualIso,
                                            captureRaw = false
                                        )
                                    }
                                    val savedFg = withContext(Dispatchers.IO) {
                                        sessionStore.saveForegroundFrame(runConfig.sessionId, nextFgIdx, fgFrame.jpegBytes)
                                    }
                                    withContext(Dispatchers.IO) {
                                        sessionStore.appendFgLog(
                                            runConfig.sessionId,
                                            FgFrameMeta(
                                                fgIndex = nextFgIdx,
                                                skyFrameIndex = shotsTaken,
                                                timestampNs = fgFrame.timestampNs,
                                                exposureNs = fgFrame.actualExposureNs,
                                                iso = fgFrame.actualIso,
                                                fileName = savedFg.name
                                            )
                                        )
                                    }
                                    fgShotsTaken = nextFgIdx
                                    fgGuardNote = "FG #$fgShotsTaken saved"
                                } catch (_: Throwable) {
                                    fgGuardNote = "FG skipped (fallback to sky)"
                                } finally {
                                    // Always restore exact Sky exposure/ISO immediately
                                    cameraController.updateManualParams(
                                        exposureNs = updated.exposureNs,
                                        iso = updated.iso,
                                        focusDiopters = runConfig.focusDistanceDiopters,
                                        lockAwb = runConfig.awbLocked
                                    )
                                }
                            }
                        }
                    }

                    val shutterStr = ExposureFormat.formatShutter(updated.exposureNs)
                    LapseForegroundService.update(
                        activity,
                        shots = shotsTaken,
                        target = runConfig.targetShots,
                        shutter = shutterStr,
                        iso = updated.iso
                    )
                    if (bubbleEnabled && FloatingHudService.canDraw(activity)) {
                        val tgtStr = if (runConfig.targetShots > 0) "${runConfig.targetShots}" else "∞"
                        FloatingHudService.update(activity, "$shotsTaken/$tgtStr • $shutterStr • $bat%")
                    }

                    runtimeState = runtimeState.copy(
                        fsmState = CaptureFsmState.CAPTURING,
                        sessionId = runConfig.sessionId,
                        shotsCaptured = shotsTaken,
                        targetShots = runConfig.targetShots,
                        currentExposureNs = updated.exposureNs,
                        currentIso = updated.iso,
                        currentLuma = frame.measuredLuma,
                        cumulativeEvShift = updated.cumulativeEvShift,
                        effectiveIntervalMs = scheduler.effectiveIntervalMs,
                        lateCount = scheduler.lateCount,
                        elapsedMs = SystemClock.elapsedRealtime() - startedAtMs,
                        lumaHistory = lumaHistory.toList(),
                        evHistory = evHistory.toList(),
                        shutterHistory = shutterHistory.toList(),
                        isoHistory = isoHistory.toList(),
                        outliersRejected = ramp.totalOutliersRejected,
                        predictiveEvRate = skyRate,
                        fgShotsCaptured = fgShotsTaken,
                        fgGuardNote = fgGuardNote,
                        latestFramePath = savedFile.absolutePath,
                        spikeFramesCount = spikeFramesCount,
                        statusMessage = when {
                            chargerDropped -> "⚠ Charger dropped! Check power bank • $shutterStr"
                            zeroLightCount >= 3 -> "⚠ No light / lens cap? • $shutterStr • ISO ${updated.iso}"
                            tripodBumped -> "⚠ Tripod moved! Check framing • $shutterStr • ISO ${updated.iso}"
                            thermalLevel.shouldDimPreview -> "Thermal ${thermalLevel.label} — tap DIM to cool"
                            updated.autoBrainTag.isNotEmpty() -> "${updated.autoBrainTag} • $shutterStr • ISO ${updated.iso}"
                            else -> "Capturing ${runConfig.presetId.name} • $shutterStr • ISO ${updated.iso}"
                        }
                    )
                    val remShots = (runConfig.targetShots - shotsTaken).coerceAtLeast(0)
                    val etaTxt = if (runConfig.targetShots > 0) {
                        ExposureFormat.formatDuration(remShots * scheduler.effectiveIntervalMs.coerceAtLeast(1_000L))
                    } else "∞"
                    tentRemoteServer.updateSnapshot(
                        shots = shotsTaken,
                        target = runConfig.targetShots,
                        evShift = updated.cumulativeEvShift,
                        shutter = shutterStr,
                        iso = updated.iso,
                        luma = frame.measuredLuma,
                        batteryPct = bat,
                        freeMb = freeMb,
                        lateCount = scheduler.lateCount,
                        etaText = etaTxt,
                        tripodBumped = tripodBumped,
                        status = if (tripodBumped) "Tripod moved!" else "Running • BG Safe",
                        frameFile = savedFile
                    )
                }
            } catch (t: Throwable) {
                runtimeState = runtimeState.copy(
                    fsmState = CaptureFsmState.ERROR,
                    statusMessage = t.message ?: "Capture stopped unexpectedly."
                )
            } finally {
                isCapturingFlag = false
                horizonSensor.clearTripodBaseline()
                withContext(Dispatchers.IO) {
                    val count = sessionStore.countFrames(runConfig.sessionId)
                    sessionStore.writeManifest(runConfig, frameCount = count, completed = true)
                }
                LapseForegroundService.stop(activity)
                FloatingHudService.stop(activity)
                sessions = sessionStore.listSessions()
                incompleteSession = sessionStore.findLatestIncompleteSession()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            captureJob?.cancel()
            exportJob?.cancel()
        }
    }

    DisposableEffect(tentRemoteServer, config, isCapturingFlag, isPaused, selectedPreset) {
        tentRemoteServer.listener = object : TentRemoteServer.RemoteCommandListener {
            override fun onStartCapture() {
                if (!isCapturingFlag && selectedLens != null) {
                    cameraController.setAutoExposure(false)
                    val fresh = config.copy(
                        sessionId = sessionStore.generateSessionId(selectedPreset.id),
                        sessionName = "${selectedPreset.name} ${java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date())}"
                    )
                    config = fresh
                    startCaptureLoop(fresh, startFrameIndex = 1)
                }
            }
            override fun onTogglePause() {
                if (isCapturingFlag) isPaused = !isPaused
            }
            override fun onStopCapture() {
                if (isCapturingFlag) {
                    isCapturingFlag = false
                    captureJob?.cancel()
                    horizonSensor.clearTripodBaseline()
                    LapseForegroundService.stop(activity)
                    FloatingHudService.stop(activity)
                    sessions = sessionStore.listSessions()
                    route = ScreenRoute.Library
                }
            }
            override fun onNudgeEv(steps: Int) {
                val updated = activeRampEngine?.nudge(steps)
                if (updated != null) {
                    cameraController.updateManualParams(updated.exposureNs, updated.iso)
                    runtimeState = runtimeState.copy(
                        currentExposureNs = updated.exposureNs,
                        currentIso = updated.iso,
                        cumulativeEvShift = updated.cumulativeEvShift
                    )
                }
            }
            override fun onUpdateSettings(intervalMs: Long?, targetShots: Int?) {
                config = config.copy(
                    intervalMs = intervalMs?.coerceIn(1_000L, 120_000L) ?: config.intervalMs,
                    targetShots = targetShots?.coerceIn(1, 9_999) ?: config.targetShots
                )
                tentRemoteServer.updateSnapshot(
                    shots = runtimeState.shotsCaptured,
                    target = config.targetShots,
                    evShift = runtimeState.cumulativeEvShift,
                    shutter = ExposureFormat.formatShutter(config.startExposureNs),
                    iso = config.baseIso,
                    luma = runtimeState.currentLuma,
                    batteryPct = LapseForegroundService.readBatteryPercent(activity),
                    freeMb = sessionStore.freeStorageMb(),
                    lateCount = runtimeState.lateCount,
                    etaText = "--",
                    tripodBumped = tripodBumped,
                    status = "Settings updated",
                    frameFile = null,
                    intervalMs = config.intervalMs,
                    isCapturing = isCapturingFlag,
                    isPaused = isPaused
                )
            }
        }
        onDispose { }
    }

    CompositionLocalProvider(LocalHapticsEnabled provides appSettings.hapticFeedbackEnabled) {
    AstroRedLightWrapper(enabled = astroRedMode) {
    AnimatedContent(
        targetState = route,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08080A)),
        transitionSpec = {
            val forward = when {
                initialState is ScreenRoute.Splash -> true
                targetState is ScreenRoute.Hub -> false
                initialState is ScreenRoute.Hub -> true
                initialState is ScreenRoute.ProCamHub && targetState is ScreenRoute.ProCamCapture -> true
                initialState is ScreenRoute.ProCamCapture && targetState is ScreenRoute.ProCamHub -> false
                initialState is ScreenRoute.Library && targetState is ScreenRoute.ExportStudio -> true
                initialState is ScreenRoute.ExportStudio && targetState is ScreenRoute.Library -> false
                else -> true
            }
            val enterSlide = if (forward) {
                slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 18 }
            } else {
                slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 18 }
            }
            val exitSlide = if (forward) {
                slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it / 24 }
            } else {
                slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 24 }
            }
            (enterSlide + fadeIn(tween(200, easing = FastOutSlowInEasing))) togetherWith
                (exitSlide + fadeOut(tween(180, easing = FastOutSlowInEasing)))
        },
        label = "screenTransition"
    ) { current ->
        val crashText = pendingCrashReport
        if (crashText != null) {
            CrashReportScreen(
                report = crashText,
                onContinue = { pendingCrashReport = null },
                onClearAndContinue = {
                    CrashHandler.clearLastCrash(activity)
                    pendingCrashReport = null
                }
            )
            return@AnimatedContent
        }
        when (current) {
            is ScreenRoute.Splash -> {
                SplashScreen(onFinished = {
                    sessions = sessionStore.listSessions()
                    route = ScreenRoute.Hub
                })
            }

            is ScreenRoute.Hub -> {
                LaunchHubScreen(
                    sessions = sessions,
                    freeStorageMb = sessionStore.freeStorageMb(),
                    onOpenCapture = {
                        cameraController.setAutoExposure(true)
                        route = ScreenRoute.Setup
                    },
                    onOpenProCam = {
                        cameraController.setAutoExposure(true)
                        route = ScreenRoute.ProCamHub
                    },
                    onOpenProjects = {
                        sessions = sessionStore.listSessions()
                        route = ScreenRoute.Library
                    },
                    onOpenRemote = {
                        if (remoteUrl == null) {
                            remoteUrl = tentRemoteServer.start()
                        }
                        route = ScreenRoute.RemoteConnect
                    },
                    remoteActive = remoteUrl != null,
                    skySnapshot = skySnapshot,
                    isRefreshingLoc = isRefreshingLoc,
                    onRefreshLocation = { requestOrRefreshLocation() },
                    onOpenSkyTimeline = {
                        skySnapshot = SolarEphemeris.computeNow(activity)
                        route = ScreenRoute.SkyTimeline
                    },
                    onOpenSkyAr = { route = ScreenRoute.SkyAr },
                    astroRedMode = astroRedMode,
                    onToggleAstroRedMode = toggleAstroRedMode,
                    incompleteSession = incompleteSession,
                    onResumeIncomplete = { summary ->
                        val cp = sessionStore.loadResumeCheckpoint(summary.sessionId)
                        if (cp != null) {
                            config = cp.config
                            if (cp.lastWbKelvin > 0) cameraController.setWhiteBalanceKelvin(cp.lastWbKelvin)
                            cameraController.setAutoExposure(false)
                            startCaptureLoop(cp.config, startFrameIndex = cp.nextFrameIndex, initialEvShift = cp.lastEvShift)
                        }
                    },
                    onExportIncomplete = { summary ->
                        sessionStore.markCompleted(summary.sessionId)
                        incompleteSession = sessionStore.findLatestIncompleteSession()
                        sessions = sessionStore.listSessions()
                        exportProgress = ExportProgress()
                        route = ScreenRoute.ExportStudio(summary)
                    },
                    onDismissIncomplete = { summary ->
                        sessionStore.markCompleted(summary.sessionId)
                        incompleteSession = sessionStore.findLatestIncompleteSession()
                        sessions = sessionStore.listSessions()
                    },
                    onQuickExportRecent = { latest ->
                        exportProgress = ExportProgress()
                        route = ScreenRoute.ExportStudio(latest)
                    },
                    onOpenSettings = { route = ScreenRoute.Settings }
                )
            }

            is ScreenRoute.ProCamHub -> {
                ProCamHubScreen(
                    uiSkin = uiSkin,
                    astroRedMode = astroRedMode,
                    onToggleAstroRedMode = toggleAstroRedMode,
                    onOpenMode = { mode ->
                        cameraController.setAutoExposure(true)
                        route = ScreenRoute.ProCamCapture(mode)
                    },
                    onBack = { route = ScreenRoute.Hub }
                )
            }

            is ScreenRoute.ProCamCapture -> {
                ProCamCaptureScreen(
                    mode = current.mode,
                    cameraController = cameraController,
                    selectedLens = selectedLens,
                    horizonSensor = horizonSensor,
                    thermalGuard = thermalGuard,
                    uiSkin = uiSkin,
                    astroRedMode = astroRedMode,
                    hasCameraPermission = hasCameraPerm,
                    onRequestPermission = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                    onToggleAstroRedMode = toggleAstroRedMode,
                    onBack = { route = ScreenRoute.ProCamHub }
                )
            }

            is ScreenRoute.RemoteConnect -> {
                RemoteConnectScreen(
                    remoteUrl = remoteUrl,
                    pin = tentRemoteServer.pin,
                    intervalMs = config.intervalMs,
                    targetShots = config.targetShots,
                    onToggleServer = {
                        remoteUrl = if (tentRemoteServer.isRunning) {
                            tentRemoteServer.stop()
                            null
                        } else {
                            tentRemoteServer.start()
                        }
                    },
                    onOpenCapture = {
                        cameraController.setAutoExposure(true)
                        route = ScreenRoute.Setup
                    },
                    onBack = { route = ScreenRoute.Hub }
                )
            }

            is ScreenRoute.Setup -> {
                CaptureSetupScreen(
                    lenses = lenses,
                    selectedLens = selectedLens,
                    selectedPreset = selectedPreset,
                    config = config,
                    liveLuma = liveLuma,
                    liveHistogram = liveHistogram,
                    liveRgbHistogram = liveRgbHistogram,
                    onToggleRgbHistogram = { cameraController.setRgbHistogramEnabled(it) },
                    actualFocusDiopters = actualFocusDiopters,
                    liveAutoExposureNs = liveAutoExposureNs,
                    liveAutoIso = liveAutoIso,
                    isAutoExposure = isAutoExposure,
                    onHandoffAutoToManual = {
                        val astroCap = if (selectedPreset.id == LapsePresetId.ASTRO) 15_000_000_000L else null
                        val handed = cameraController.handoffAutoToManual(astroMaxCapNs = astroCap)
                        if (handed != null) {
                            val (exp, iso) = handed
                            config = config.copy(startExposureNs = exp, baseIso = iso)
                            true
                        } else {
                            false
                        }
                    },
                    onResetAutoExposure = {
                        cameraController.setAutoExposure(true)
                    },
                    isWbLocked = isWbLocked,
                    onLockLiveWb = { cameraController.lockLiveWhiteBalance() },
                    onUnlockAutoWb = { cameraController.unlockAutoWhiteBalance() },
                    rollDegrees = rollDegrees,
                    tripodBumped = tripodBumped,
                    thermalLevel = thermalLevel,
                    uiSkin = uiSkin,
                    meterZone = meterZone,
                    hasCameraPermission = hasCameraPerm,
                    onRequestPermission = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                    onSurfaceAvailable = { tex ->
                        lastSurfaceTexture = tex
                        reopenPreviewIfReady(tex, selectedLens)
                    },
                    onSurfaceDestroyed = {
                        if (!isCapturingFlag) cameraController.closeCamera()
                    },
                    onSelectLens = { lens ->
                        selectedLens = lens
                        config = config.copy(
                            cameraId = lens.cameraId,
                            maxIso = config.maxIso.coerceIn(lens.minIso, lens.maxIso),
                            maxExposureNs = config.maxExposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
                        )
                        reopenPreviewIfReady(lastSurfaceTexture, lens)
                    },
                    onSelectPreset = { preset ->
                        selectedPreset = preset
                        config = buildConfigFromPreset(preset, selectedLens, sessionStore)
                        exportSettings = exportSettings.copy(
                            motionBlurTrail = preset.suggestedTrailWeight,
                            deflickerStrength = preset.suggestedDeflickerStrength
                        )
                        cameraController.updateManualParams(
                            exposureNs = config.startExposureNs,
                            iso = config.baseIso,
                            focusDiopters = config.focusDistanceDiopters,
                            lockAwb = config.awbLocked
                        )
                    },
                    onSelectSkin = { uiSkin = it },
                    onSelectMeterZone = { zone ->
                        meterZone = zone
                        cameraController.setMeterZone(zone)
                    },
                    onUpdateConfig = { updated ->
                        val exposureTouched = updated.startExposureNs != config.startExposureNs || updated.baseIso != config.baseIso
                        if (exposureTouched && cameraController.isAutoExposure()) {
                            cameraController.setAutoExposure(false)
                        }
                        config = updated
                        cameraController.updateManualParams(
                            exposureNs = updated.startExposureNs,
                            iso = updated.baseIso,
                            focusDiopters = updated.focusDistanceDiopters,
                            lockAwb = updated.awbLocked
                        )
                    },
                    onSetWhiteBalance = { kelvin ->
                        config = config.copy(wbKelvin = kelvin, awbLocked = kelvin in 2500..8500)
                        cameraController.setWhiteBalanceKelvin(kelvin)
                    },
                    onOpenHome = { route = ScreenRoute.Hub },
                    onOpenLibrary = {
                        sessions = sessionStore.listSessions()
                        route = ScreenRoute.Library
                    },
                    onCaptureTestPreview = {
                        val astroCap = if (selectedPreset.id == LapsePresetId.ASTRO) 15_000_000_000L else null
                        if (cameraController.isAutoExposure()) {
                            cameraController.handoffAutoToManual(astroMaxCapNs = astroCap)?.let { (exp, iso) ->
                                config = config.copy(startExposureNs = exp, baseIso = iso)
                            }
                        }
                        runCatching {
                            cameraController.captureSingleFrame(
                                exposureNs = config.startExposureNs,
                                iso = config.baseIso,
                                captureRaw = false
                            ).jpegBytes
                        }.getOrNull()
                    },
                    onSetAutoFocus = { enabled -> cameraController.setAutoFocus(enabled) },
                    onTapToFocus = { nx, ny -> cameraController.triggerTapToFocus(nx, ny) },
                    skySnapshot = skySnapshot,
                    onOpenSkyTimeline = {
                        skySnapshot = SolarEphemeris.computeNow(activity)
                        route = ScreenRoute.SkyTimeline
                    },
                    astroRedMode = astroRedMode,
                    onToggleAstroRedMode = toggleAstroRedMode,
                    onStartCapture = {
                        val astroCap = if (selectedPreset.id == LapsePresetId.ASTRO) 15_000_000_000L else null
                        if (cameraController.isAutoExposure()) {
                            cameraController.handoffAutoToManual(astroMaxCapNs = astroCap)?.let { (exp, iso) ->
                                config = config.copy(startExposureNs = exp, baseIso = iso)
                            } ?: cameraController.setAutoExposure(false)
                        } else {
                            cameraController.setAutoExposure(false)
                        }
                        cameraController.setAutoFocus(false) // Auto-lock focus on REC start to prevent night AF hunting
                        val fresh = config.copy(
                            awbLocked = if (config.wbKelvin == 0) true else config.awbLocked,
                            sessionId = sessionStore.generateSessionId(selectedPreset.id),
                            sessionName = "${selectedPreset.name} ${java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date())}"
                        )
                        config = fresh
                        startCaptureLoop(fresh, startFrameIndex = 1)
                    }
                )
            }

            is ScreenRoute.ActiveCapture -> {
                ActiveCaptureScreen(
                    state = runtimeState,
                    remoteUrl = remoteUrl,
                    bubbleEnabled = bubbleEnabled && FloatingHudService.canDraw(activity),
                    onToggleBubble = {
                        if (!FloatingHudService.canDraw(activity)) {
                            bubbleEnabled = true
                            appPrefs.edit().putBoolean("floating_bubble_enabled", true).apply()
                            FloatingHudService.requestPermission(activity)
                        } else {
                            bubbleEnabled = !bubbleEnabled
                            appPrefs.edit().putBoolean("floating_bubble_enabled", bubbleEnabled).apply()
                            if (!bubbleEnabled) FloatingHudService.stop(activity)
                        }
                    },
                    onToggleRemote = {
                        remoteUrl = if (tentRemoteServer.isRunning) {
                            tentRemoteServer.stop()
                            null
                        } else {
                            tentRemoteServer.start()
                        }
                    },
                    onNudgeEv = { steps ->
                        val updated = activeRampEngine?.nudge(steps)
                        if (updated != null) {
                            cameraController.updateManualParams(updated.exposureNs, updated.iso)
                            runtimeState = runtimeState.copy(
                                currentExposureNs = updated.exposureNs,
                                currentIso = updated.iso,
                                cumulativeEvShift = updated.cumulativeEvShift,
                                evNudgeSteps = runtimeState.evNudgeSteps + steps,
                                statusMessage = "Live nudge ${if (steps > 0) "+" else "-"}1/3 EV applied"
                            )
                        }
                    },
                    onTogglePause = { isPaused = !isPaused },
                    onStop = {
                        isCapturingFlag = false
                        captureJob?.cancel()
                        horizonSensor.clearTripodBaseline()
                        LapseForegroundService.stop(activity)
                        FloatingHudService.stop(activity)
                        sessions = sessionStore.listSessions()
                        route = ScreenRoute.Library
                    }
                )
            }

            is ScreenRoute.SkyTimeline -> {
                SkyTimelineScreen(
                    snapshot = skySnapshot,
                    isRefreshingLoc = isRefreshingLoc,
                    onRefreshLocation = { requestOrRefreshLocation() },
                    onOpenSkyAr = { route = ScreenRoute.SkyAr },
                    onBack = { route = ScreenRoute.Hub }
                )
            }

            is ScreenRoute.SkyAr -> {
                SkyArScreen(
                    cameraController = cameraController,
                    selectedLens = selectedLens,
                    initialAzimuthOffsetDeg = appSettings.skyArAzimuthOffsetDeg,
                    hasCameraPermission = hasCameraPerm,
                    onRequestPermission = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                    onSaveAzimuthOffset = { offsetDeg ->
                        val updated = appSettings.copy(skyArAzimuthOffsetDeg = offsetDeg)
                        appSettings = updated
                        appSettingsStore.save(updated)
                    },
                    onBack = { route = ScreenRoute.Hub }
                )
            }

            is ScreenRoute.Settings -> {
                SettingsScreen(
                    settings = appSettings,
                    uiSkin = uiSkin,
                    astroRedMode = astroRedMode,
                    freeStorageMb = sessionStore.freeStorageMb(),
                    onUpdateSettings = { updated ->
                        appSettings = updated
                        appSettingsStore.save(updated)
                        horizonSensor.bumpThresholdDeg = updated.bumpThresholdDeg
                        horizonSensor.calibrationOffsetDeg = updated.horizonCalibrationDeg
                        exportSettings = exportSettings.copy(
                            fps = updated.defaultExportFps,
                            codec = updated.defaultExportCodec,
                            resolution = updated.defaultExportRes,
                            deflickerStrength = updated.defaultDeflickerStrength,
                            adaptiveMotionBlur = updated.defaultAdaptiveBlur
                        )
                    },
                    onSelectSkin = { uiSkin = it },
                    onToggleAstroRedMode = toggleAstroRedMode,
                    onCalibrateHorizon = { horizonSensor.calibrateZero() },
                    onResetHorizon = { horizonSensor.resetCalibration() },
                    onClearCache = {
                        scope.launch(Dispatchers.IO) {
                            runCatching {
                                activity.cacheDir.listFiles()?.forEach { file ->
                                    if (file.isFile && (file.name.startsWith("graillapse_") || file.extension.equals("mp4", true))) {
                                        file.delete()
                                    }
                                }
                            }
                        }
                    },
                    onResetAllSettings = {
                        val fresh = appSettingsStore.reset()
                        appSettings = fresh
                        horizonSensor.resetCalibration()
                        horizonSensor.bumpThresholdDeg = fresh.bumpThresholdDeg
                    },
                    onOpenSkyAr = { route = ScreenRoute.SkyAr },
                    onBack = { route = ScreenRoute.Hub }
                )
            }

            is ScreenRoute.Library -> {
                SessionsLibraryScreen(
                    sessions = sessions,
                    queueState = exportQueueState,
                    onCancelQueue = { ExportQueueManager.cancelAll() },
                    onClearQueue = { ExportQueueManager.clearFinished() },
                    onBack = { route = ScreenRoute.Setup },
                    onExportSession = { summary ->
                        exportProgress = ExportProgress()
                        route = ScreenRoute.ExportStudio(summary)
                    },
                    onResumeSession = { summary ->
                        val cp = sessionStore.loadResumeCheckpoint(summary.sessionId)
                        if (cp != null) {
                            config = cp.config
                            if (cp.lastWbKelvin > 0) cameraController.setWhiteBalanceKelvin(cp.lastWbKelvin)
                            cameraController.setAutoExposure(false)
                            startCaptureLoop(cp.config, startFrameIndex = cp.nextFrameIndex, initialEvShift = cp.lastEvShift)
                        }
                    },
                    onDeleteSession = { summary ->
                        sessionStore.deleteSession(summary.sessionId)
                        sessions = sessionStore.listSessions()
                    }
                )
            }

            is ScreenRoute.ExportStudio -> {
                val frameFiles: List<File> = remember(current.session.sessionId) {
                    sessionStore.listFrames(current.session.sessionId)
                }
                val fgFrameCount: Int = remember(current.session.sessionId) {
                    sessionStore.listForegroundFrames(current.session.sessionId).size
                }
                val spikeFrameCount: Int = remember(current.session.sessionId) {
                    sessionStore.readSpikeFrameIndices(current.session.sessionId).size
                }
                ExportStudioScreen(
                    session = current.session,
                    frameFiles = frameFiles,
                    fgFrameCount = fgFrameCount,
                    spikeFrameCount = spikeFrameCount,
                    settings = exportSettings,
                    exportProgress = exportProgress,
                    onUpdateSettings = { exportSettings = it },
                    onStartExport = {
                        exportJob?.cancel()
                        exportProgress = ExportProgress(running = true, statusText = "Preparing OpenGL ES 3.0 pipeline…")
                        exportJob = scope.launch {
                            exportProgress = VideoExporter60.exportSession(
                                context = activity,
                                store = sessionStore,
                                sessionId = current.session.sessionId,
                                settings = exportSettings,
                                onProgress = { p -> exportProgress = p }
                            )
                        }
                    },
                    onStartStarTrailVideo = {
                        exportJob?.cancel()
                        exportProgress = ExportProgress(running = true, statusText = "Preparing Star Trail stacker…")
                        exportJob = scope.launch {
                            exportProgress = StarTrailProcessor.exportStarTrailVideo(
                                context = activity,
                                store = sessionStore,
                                sessionId = current.session.sessionId,
                                settings = exportSettings,
                                onProgress = { p -> exportProgress = p }
                            )
                        }
                    },
                    onSaveStarTrailJpg = {
                        exportJob?.cancel()
                        exportProgress = ExportProgress(running = true, statusText = "Stacking high-res Star Trail JPG…")
                        exportJob = scope.launch {
                            exportProgress = StarTrailProcessor.exportStarTrailJpg(
                                context = activity,
                                store = sessionStore,
                                sessionId = current.session.sessionId,
                                settings = exportSettings,
                                onProgress = { p -> exportProgress = p }
                            )
                        }
                    },
                    onPickLut = {
                        runCatching { lutPickerLauncher.launch(arrayOf("*/*")) }
                    },
                    onAddToQueue = { isStarTrail ->
                        ExportQueueManager.enqueue(
                            context = activity,
                            store = sessionStore,
                            session = current.session,
                            settings = exportSettings,
                            isStarTrail = isStarTrail
                        )
                        route = ScreenRoute.Library
                    },
                    onCancelExport = {
                        exportJob?.cancel()
                        exportProgress = ExportProgress(cancelled = true, statusText = "Export cancelled.")
                    },
                    onBack = {
                        exportJob?.cancel()
                        route = ScreenRoute.Library
                    }
                )
            }
        }
    }
    }
    }
}

private fun buildConfigFromPreset(
    preset: LapsePreset,
    lens: CameraLensInfo?,
    store: SessionStore
): SessionConfig {
    val minExp = lens?.minExposureNs ?: 100_000L
    val maxExp = lens?.maxExposureNs ?: 4_000_000_000L
    val minIso = lens?.minIso ?: 50
    val maxIso = lens?.maxIso ?: 3200
    val id = store.generateSessionId(preset.id)
    return SessionConfig(
        sessionId = id,
        sessionName = preset.name,
        presetId = preset.id,
        cameraId = lens?.cameraId ?: "0",
        rampDirection = preset.rampDirection,
        intervalMs = preset.intervalMs,
        targetShots = preset.targetShots,
        startDelaySec = 3,
        startExposureNs = preset.startExposureNs.coerceIn(minExp, maxExp),
        minExposureNs = preset.minExposureNs.coerceIn(minExp, maxExp),
        maxExposureNs = preset.maxExposureNs.coerceIn(minExp, maxExp),
        baseIso = preset.baseIso.coerceIn(minIso, maxIso),
        maxIso = preset.maxIso.coerceIn(minIso, maxIso),
        targetLuma = preset.targetLuma,
        focusDistanceDiopters = if (preset.focusInfinity) 0f else (lens?.minFocusDistanceDiopters ?: 0f) * 0.25f,
        awbLocked = false,
        captureRaw = false
    )
}
