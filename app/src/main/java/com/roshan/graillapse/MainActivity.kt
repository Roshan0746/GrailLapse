package com.roshan.graillapse

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Bundle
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
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.FloatingHudService
import com.roshan.graillapse.engine.HolyGrailRampEngine
import com.roshan.graillapse.engine.HorizonSensor
import com.roshan.graillapse.engine.LapseForegroundService
import com.roshan.graillapse.engine.LapsePreset
import com.roshan.graillapse.engine.LapsePresetId
import com.roshan.graillapse.engine.PresetLibrary
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.engine.SessionConfig
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.engine.SolarEphemeris
import com.roshan.graillapse.engine.TentRemoteServer
import com.roshan.graillapse.engine.ThermalGuard
import com.roshan.graillapse.studio.ExportQueueManager
import com.roshan.graillapse.ui.CrashReportScreen
import com.roshan.graillapse.ui.LaunchHubScreen
import com.roshan.graillapse.ui.components.LocalHapticsEnabled
import com.roshan.graillapse.ui.theme.AstroRedLightWrapper
import com.roshan.graillapse.ui.theme.CameraUiSkin
import com.roshan.graillapse.ui.theme.GrailLapseTheme
import com.roshan.graillapse.util.CrashHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
        applyHighRefreshRateWindow(highUiRate = true)

        cameraController = Camera2Controller(this)
        sessionStore = SessionStore(this)
        horizonSensor = HorizonSensor(this)
        thermalGuard = ThermalGuard(this)

        horizonSensor.start()
        thermalGuard.start()

        setContent {
            GrailLapseTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF08080A))) {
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
        applyHighRefreshRateWindow(highUiRate = true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyHighRefreshRateWindow(highUiRate = true)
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

    fun applyHighRefreshRateWindow(highUiRate: Boolean) {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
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
            } else if (attrs.preferredDisplayModeId != bestMode.modeId) {
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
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
        val isCam = route is ScreenRoute.Setup || route is ScreenRoute.ProCamCapture || route is ScreenRoute.ActiveCapture
        (activity as? MainActivity)?.applyHighRefreshRateWindow(highUiRate = !isCam)
    }

    val lenses = remember { CapabilityProbe.probeBackLenses(activity) }
    var selectedLens by remember { mutableStateOf(lenses.firstOrNull()) }
    var selectedPreset by remember { mutableStateOf(PresetLibrary.byId(LapsePresetId.SUNSET)) }
    val appPrefs = remember(activity) { activity.getSharedPreferences("graillapse_ui", android.content.Context.MODE_PRIVATE) }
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
    var config by remember { mutableStateOf(buildConfigFromPreset(selectedPreset, selectedLens, sessionStore)) }
    var runtimeState by remember { mutableStateOf(RuntimeState()) }
    var sessions by remember { mutableStateOf(sessionStore.listSessions()) }
    var incompleteSession by remember { mutableStateOf(sessionStore.findLatestIncompleteSession()) }
    var skySnapshot by remember { mutableStateOf(SolarEphemeris.computeNow(activity)) }
    var isRefreshingLoc by remember { mutableStateOf(false) }
    var bubbleEnabled by remember { mutableStateOf(appPrefs.getBoolean("floating_bubble_enabled", false)) }
    var exportSettings by remember { mutableStateOf(ExportSettings()) }
    var exportProgress by remember { mutableStateOf(ExportProgress()) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    val exportQueueState by ExportQueueManager.state.collectAsState()
    var captureJob by remember { mutableStateOf<Job?>(null) }
    var activeRampEngine by remember { mutableStateOf<HolyGrailRampEngine?>(null) }
    var isPaused by remember { mutableStateOf(false) }
    var isCapturingFlag by remember { mutableStateOf(false) }
    var remoteUrl by remember { mutableStateOf<String?>(null) }
    var lastSurfaceTexture by remember { mutableStateOf<SurfaceTexture?>(null) }
    val tripodBumped by horizonSensor.tripodBumped.collectAsState()
    val thermalLevel by thermalGuard.thermalLevel.collectAsState()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasCameraPerm = res[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val locPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val granted = res[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            res[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            isRefreshingLoc = true
            SolarEphemeris.refreshLocationAndCompute(activity) { u, _ -> skySnapshot = u; isRefreshingLoc = false }
        } else isRefreshingLoc = false
    }
    val lutPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching {
                val lutDir = File(activity.filesDir, "luts").apply { mkdirs() }
                val rawName = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() } ?: "custom_lut.cube"
                val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val destFile = File(lutDir, if (safeName.endsWith(".cube", true)) safeName else "$safeName.cube")
                activity.contentResolver.openInputStream(uri)?.use { i -> destFile.outputStream().use { o -> i.copyTo(o) } }
                withContext(Dispatchers.Main) {
                    exportSettings = exportSettings.copy(lutPath = destFile.absolutePath, lutName = destFile.nameWithoutExtension)
                }
            }
        }
    }

    val refreshLocation: () -> Unit = {
        if (SolarEphemeris.hasLocationPermission(activity)) {
            isRefreshingLoc = true
            SolarEphemeris.refreshLocationAndCompute(activity) { u, _ -> skySnapshot = u; isRefreshingLoc = false }
        } else {
            locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
    val reopenPreview: (SurfaceTexture?, CameraLensInfo?) -> Unit = { tex, lens ->
        if (hasCameraPerm && tex != null && lens != null) {
            cameraController.openCamera(lens, tex, config.startExposureNs, config.baseIso, config.focusDistanceDiopters, config.awbLocked, config.captureRaw)
        }
    }

    LaunchedEffect(Unit) {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms.add(Manifest.permission.POST_NOTIFICATIONS)
        if (!hasCameraPerm) permLauncher.launch(perms.toTypedArray())
        while (true) {
            delay(60_000L)
            skySnapshot = SolarEphemeris.computeNow(activity)
        }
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
            cumulativeEvShift = initialEvShift,
            effectiveIntervalMs = runConfig.intervalMs,
            batteryPercent = LapseForegroundService.readBatteryPercent(activity),
            batteryTempC = LapseForegroundService.readBatteryTempC(activity),
            isCharging = LapseForegroundService.isCharging(activity),
            freeStorageMb = sessionStore.freeStorageMb(),
            statusMessage = if (runConfig.startDelaySec > 0 && startFrameIndex == 1) "Waiting for tripod vibration to settle…" else "Starting capture…"
        )
        route = ScreenRoute.ActiveCapture
        LapseForegroundService.requestIgnoreBatteryOptimizations(activity)
        LapseForegroundService.start(activity)

        val ramp = HolyGrailRampEngine(
            minExposureNs = runConfig.minExposureNs, maxExposureNs = runConfig.maxExposureNs,
            baseIso = runConfig.baseIso, maxIso = runConfig.maxIso,
            deviceMinExposureNs = lens.minExposureNs, deviceMaxExposureNs = lens.maxExposureNs,
            deviceMinIso = lens.minIso, deviceMaxIso = lens.maxIso,
            targetLuma = runConfig.targetLuma, direction = runConfig.rampDirection
        ).apply { initialize(runConfig.startExposureNs, runConfig.baseIso, initialEvShift) }
        activeRampEngine = ramp

        captureJob = scope.launch {
            runTimelapseCaptureLoop(
                activity = activity, runConfig = runConfig, lens = lens, startFrameIndex = startFrameIndex,
                cameraController = cameraController, sessionStore = sessionStore,
                horizonSensor = horizonSensor, tentRemoteServer = tentRemoteServer, ramp = ramp,
                isCapturing = { isCapturingFlag }, isPaused = { isPaused },
                getSkySnapshot = { skySnapshot }, getThermalLevel = { thermalLevel },
                getTripodBumped = { tripodBumped }, isBubbleEnabled = { bubbleEnabled },
                getRuntimeState = { runtimeState }, updateRuntimeState = { fn -> runtimeState = fn(runtimeState) },
                onReopenPreview = { reopenPreview(lastSurfaceTexture, selectedLens) },
                onCaptureEnded = {
                    isCapturingFlag = false
                    sessions = sessionStore.listSessions()
                    incompleteSession = sessionStore.findLatestIncompleteSession()
                }
            )
        }
    }

    val stopCaptureAndOpenLibrary: () -> Unit = {
        isCapturingFlag = false
        captureJob?.cancel()
        horizonSensor.clearTripodBaseline()
        LapseForegroundService.stop(activity)
        FloatingHudService.stop(activity)
        sessions = sessionStore.listSessions()
        route = ScreenRoute.Library
    }

    BackHandler(enabled = route !is ScreenRoute.Hub && route !is ScreenRoute.Splash) {
        when (route) {
            is ScreenRoute.ExportStudio -> { exportJob?.cancel(); route = ScreenRoute.Library }
            is ScreenRoute.ProCamCapture -> route = ScreenRoute.ProCamHub
            is ScreenRoute.ActiveCapture -> runtimeState = runtimeState.copy(statusMessage = "Use STOP & SAVE (tap twice) to end shoot")
            else -> route = ScreenRoute.Hub
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, route, isCapturingFlag, hasCameraPerm, selectedLens, lastSurfaceTexture, bubbleEnabled) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                FloatingHudService.stop(activity)
                if (route is ScreenRoute.Setup && !isCapturingFlag && hasCameraPerm) reopenPreview(lastSurfaceTexture, selectedLens)
            } else if (event == Lifecycle.Event.ON_STOP && isCapturingFlag && bubbleEnabled && FloatingHudService.canDraw(activity)) {
                val tgt = if (runtimeState.targetShots > 0) "${runtimeState.targetShots}" else "∞"
                FloatingHudService.show(activity, "${runtimeState.shotsCaptured}/$tgt • ${ExposureFormat.formatShutter(runtimeState.currentExposureNs)} • ${runtimeState.batteryPercent}%")
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    DisposableEffect(Unit) { onDispose { captureJob?.cancel(); exportJob?.cancel() } }

    DisposableEffect(tentRemoteServer, config, isCapturingFlag, isPaused, selectedPreset) {
        tentRemoteServer.listener = object : TentRemoteServer.RemoteCommandListener {
            override fun onStartCapture() {
                if (!isCapturingFlag && selectedLens != null) {
                    cameraController.setAutoExposure(false)
                    val fresh = config.copy(
                        sessionId = sessionStore.generateSessionId(selectedPreset.id),
                        sessionName = "${selectedPreset.name} ${SimpleDateFormat("HH:mm", Locale.US).format(Date())}"
                    )
                    config = fresh
                    startCaptureLoop(fresh)
                }
            }
            override fun onTogglePause() { if (isCapturingFlag) isPaused = !isPaused }
            override fun onStopCapture() { if (isCapturingFlag) stopCaptureAndOpenLibrary() }
            override fun onNudgeEv(steps: Int) {
                activeRampEngine?.nudge(steps)?.let { u ->
                    cameraController.updateManualParams(u.exposureNs, u.iso)
                    runtimeState = runtimeState.copy(currentExposureNs = u.exposureNs, currentIso = u.iso, cumulativeEvShift = u.cumulativeEvShift)
                }
            }
            override fun onUpdateSettings(intervalMs: Long?, targetShots: Int?) {
                config = config.copy(
                    intervalMs = intervalMs?.coerceIn(1_000L, 120_000L) ?: config.intervalMs,
                    targetShots = targetShots?.coerceIn(1, 9_999) ?: config.targetShots
                )
                tentRemoteServer.updateSnapshot(
                    shots = runtimeState.shotsCaptured, target = config.targetShots, evShift = runtimeState.cumulativeEvShift,
                    shutter = ExposureFormat.formatShutter(config.startExposureNs), iso = config.baseIso, luma = runtimeState.currentLuma,
                    batteryPct = LapseForegroundService.readBatteryPercent(activity), freeMb = sessionStore.freeStorageMb(),
                    lateCount = runtimeState.lateCount, etaText = "--", tripodBumped = tripodBumped,
                    status = "Settings updated", frameFile = null, intervalMs = config.intervalMs,
                    isCapturing = isCapturingFlag, isPaused = isPaused
                )
            }
        }
        onDispose { }
    }

    CompositionLocalProvider(LocalHapticsEnabled provides appSettings.hapticFeedbackEnabled) {
        AstroRedLightWrapper(enabled = astroRedMode) {
            AnimatedContent(
                targetState = route,
                modifier = Modifier.fillMaxSize().background(Color(0xFF08080A)),
                transitionSpec = {
                    val forward = !(targetState is ScreenRoute.Hub ||
                        (initialState is ScreenRoute.ProCamCapture && targetState is ScreenRoute.ProCamHub) ||
                        (initialState is ScreenRoute.ExportStudio && targetState is ScreenRoute.Library))
                    val enter = slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { if (forward) it / 18 else -it / 18 }
                    val exit = slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { if (forward) -it / 24 else it / 24 }
                    (enter + fadeIn(tween(200, easing = FastOutSlowInEasing))) togetherWith (exit + fadeOut(tween(180, easing = FastOutSlowInEasing)))
                },
                label = "screenTransition"
            ) { current ->
                val crashText = pendingCrashReport
                if (crashText != null) {
                    CrashReportScreen(
                        report = crashText,
                        onContinue = { pendingCrashReport = null },
                        onClearAndContinue = { CrashHandler.clearLastCrash(activity); pendingCrashReport = null }
                    )
                    return@AnimatedContent
                }
                when (current) {
                    is ScreenRoute.Hub -> LaunchHubScreen(
                        sessions = sessions, freeStorageMb = sessionStore.freeStorageMb(),
                        onOpenCapture = { cameraController.setAutoExposure(true); route = ScreenRoute.Setup },
                        onOpenProCam = { cameraController.setAutoExposure(true); route = ScreenRoute.ProCamHub },
                        onOpenProjects = { sessions = sessionStore.listSessions(); route = ScreenRoute.Library },
                        onOpenRemote = { if (remoteUrl == null) remoteUrl = tentRemoteServer.start(); route = ScreenRoute.RemoteConnect },
                        remoteActive = remoteUrl != null, skySnapshot = skySnapshot,
                        isRefreshingLoc = isRefreshingLoc, onRefreshLocation = refreshLocation,
                        onOpenSkyTimeline = { skySnapshot = SolarEphemeris.computeNow(activity); route = ScreenRoute.SkyTimeline },
                        onOpenSkyAr = { cameraController.setAutoExposure(true); route = ScreenRoute.SkyAr },
                        astroRedMode = astroRedMode, onToggleAstroRedMode = toggleAstroRedMode,
                        incompleteSession = incompleteSession,
                        onResumeIncomplete = { s ->
                            sessionStore.loadResumeCheckpoint(s.sessionId)?.let { cp ->
                                config = cp.config
                                if (cp.lastWbKelvin > 0) cameraController.setWhiteBalanceKelvin(cp.lastWbKelvin)
                                cameraController.setAutoExposure(false)
                                startCaptureLoop(cp.config, cp.nextFrameIndex, cp.lastEvShift)
                            }
                        },
                        onExportIncomplete = { s ->
                            sessionStore.markCompleted(s.sessionId); incompleteSession = sessionStore.findLatestIncompleteSession()
                            sessions = sessionStore.listSessions(); exportProgress = ExportProgress(); route = ScreenRoute.ExportStudio(s)
                        },
                        onDismissIncomplete = { s ->
                            sessionStore.markCompleted(s.sessionId); incompleteSession = sessionStore.findLatestIncompleteSession()
                            sessions = sessionStore.listSessions()
                        },
                        onQuickExportRecent = { l -> exportProgress = ExportProgress(); route = ScreenRoute.ExportStudio(l) },
                        onOpenSettings = { route = ScreenRoute.Settings }
                    )
                    is ScreenRoute.Setup -> CaptureSetupRoute(
                        activity = activity, lenses = lenses, selectedLens = selectedLens, selectedPreset = selectedPreset,
                        config = config, cameraController = cameraController, horizonSensor = horizonSensor,
                        thermalLevel = thermalLevel, uiSkin = uiSkin, meterZone = meterZone,
                        hasCameraPerm = hasCameraPerm, isCapturingFlag = isCapturingFlag, skySnapshot = skySnapshot,
                        astroRedMode = astroRedMode, sessionStore = sessionStore, exportSettings = exportSettings,
                        onRequestPerm = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                        onSurfaceAvailable = { tex -> lastSurfaceTexture = tex; reopenPreview(tex, selectedLens) },
                        onSelectLens = { lens ->
                            selectedLens = lens
                            config = config.copy(cameraId = lens.cameraId, maxIso = config.maxIso.coerceIn(lens.minIso, lens.maxIso), maxExposureNs = config.maxExposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs))
                            reopenPreview(lastSurfaceTexture, lens)
                        },
                        onSelectPreset = { preset ->
                            selectedPreset = preset
                            val built = buildConfigFromPreset(preset, selectedLens, sessionStore)
                            config = built
                            cameraController.updateManualParams(built.startExposureNs, built.baseIso, built.focusDistanceDiopters, built.awbLocked)
                        },
                        onSelectSkin = { uiSkin = it },
                        onSelectMeterZone = { z -> meterZone = z; cameraController.setMeterZone(z) },
                        onUpdateConfig = { config = it }, onUpdateExportSettings = { exportSettings = it },
                        onToggleAstroRedMode = toggleAstroRedMode, onNavigate = { route = it },
                        onRefreshSessions = { sessions = sessionStore.listSessions() },
                        onRefreshSky = { skySnapshot = SolarEphemeris.computeNow(activity) },
                        onStartCaptureLoop = { startCaptureLoop(it) }
                    )
                    is ScreenRoute.ActiveCapture -> ActiveCaptureRoute(
                        activity = activity, runtimeState = runtimeState, remoteUrl = remoteUrl, bubbleEnabled = bubbleEnabled,
                        appPrefs = appPrefs, tentRemoteServer = tentRemoteServer, activeRampEngine = activeRampEngine,
                        cameraController = cameraController, onSetBubbleEnabled = { bubbleEnabled = it },
                        onSetRemoteUrl = { remoteUrl = it }, onUpdateRuntimeState = { fn -> runtimeState = fn(runtimeState) },
                        onTogglePause = { isPaused = !isPaused }, onStopCapture = stopCaptureAndOpenLibrary
                    )
                    is ScreenRoute.ExportStudio -> ExportStudioRoute(
                        activity = activity, scope = scope, session = current.session, sessionStore = sessionStore,
                        exportSettings = exportSettings, exportProgress = exportProgress,
                        onUpdateSettings = { exportSettings = it }, onSetExportProgress = { exportProgress = it },
                        onReplaceExportJob = { next -> exportJob?.cancel(); exportJob = next },
                        onPickLut = { runCatching { lutPickerLauncher.launch(arrayOf("*/*")) } },
                        onBackToLibrary = { route = ScreenRoute.Library }
                    )
                    is ScreenRoute.Settings -> SettingsRoute(
                        activity = activity, scope = scope, appSettings = appSettings, appSettingsStore = appSettingsStore,
                        horizonSensor = horizonSensor, sessionStore = sessionStore, exportSettings = exportSettings,
                        uiSkin = uiSkin, astroRedMode = astroRedMode, onUpdateAppSettings = { appSettings = it },
                        onUpdateExportSettings = { exportSettings = it }, onSelectSkin = { uiSkin = it },
                        onToggleAstroRedMode = toggleAstroRedMode,
                        onOpenSkyAr = { cameraController.setAutoExposure(true); route = ScreenRoute.SkyAr },
                        onBack = { route = ScreenRoute.Hub }
                    )
                    is ScreenRoute.Library -> LibraryRoute(
                        sessions = sessions, exportQueueState = exportQueueState, sessionStore = sessionStore,
                        cameraController = cameraController, onUpdateConfig = { config = it },
                        onResumeLoop = { cfg, idx, ev -> startCaptureLoop(cfg, idx, ev) },
                        onOpenExport = { s -> exportProgress = ExportProgress(); route = ScreenRoute.ExportStudio(s) },
                        onRefreshSessions = { sessions = sessionStore.listSessions() },
                        onBack = { route = ScreenRoute.Setup }
                    )
                    is ScreenRoute.ProCamHub, is ScreenRoute.ProCamCapture -> ProCamRoute(
                        current = current, cameraController = cameraController, selectedLens = selectedLens,
                        horizonSensor = horizonSensor, thermalGuard = thermalGuard, uiSkin = uiSkin,
                        astroRedMode = astroRedMode, hasCameraPerm = hasCameraPerm,
                        onRequestPerm = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                        onToggleAstroRedMode = toggleAstroRedMode, onNavigate = { route = it }
                    )
                    else -> AuxiliaryRoute(
                        current = current, activity = activity, cameraController = cameraController, selectedLens = selectedLens,
                        config = config, remoteUrl = remoteUrl, tentRemoteServer = tentRemoteServer, skySnapshot = skySnapshot,
                        isRefreshingLoc = isRefreshingLoc, appSettings = appSettings, appSettingsStore = appSettingsStore,
                        hasCameraPerm = hasCameraPerm, onRequestPerm = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA)) },
                        onSetRemoteUrl = { remoteUrl = it }, onRefreshLocation = refreshLocation,
                        onUpdateAppSettings = { appSettings = it },
                        onSplashFinished = { sessions = sessionStore.listSessions(); route = ScreenRoute.Hub },
                        onNavigate = { route = it }
                    )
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
    return SessionConfig(
        sessionId = store.generateSessionId(preset.id),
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
