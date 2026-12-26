package com.roshan.graillapse

import android.Manifest
import android.content.SharedPreferences
import android.graphics.SurfaceTexture
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.camera.MeterZone
import com.roshan.graillapse.engine.AppSettings
import com.roshan.graillapse.engine.AppSettingsStore
import com.roshan.graillapse.engine.ExportProgress
import com.roshan.graillapse.engine.ExportSettings
import com.roshan.graillapse.engine.FloatingHudService
import com.roshan.graillapse.engine.HolyGrailRampEngine
import com.roshan.graillapse.engine.HorizonSensor
import com.roshan.graillapse.engine.LapseForegroundService
import com.roshan.graillapse.engine.LapsePreset
import com.roshan.graillapse.engine.LapsePresetId
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.engine.SessionConfig
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.engine.SkySnapshot
import com.roshan.graillapse.engine.SolarEphemeris
import com.roshan.graillapse.engine.TentRemoteServer
import com.roshan.graillapse.engine.ThermalGuard
import com.roshan.graillapse.engine.ThermalStateLevel
import com.roshan.graillapse.procam.ProCamMode
import com.roshan.graillapse.studio.ExportQueueManager
import com.roshan.graillapse.studio.ExportQueueState
import com.roshan.graillapse.studio.StarTrailProcessor
import com.roshan.graillapse.studio.VideoExporter60
import com.roshan.graillapse.ui.ActiveCaptureScreen
import com.roshan.graillapse.ui.CaptureSetupScreen
import com.roshan.graillapse.ui.ExportStudioScreen
import com.roshan.graillapse.ui.LaunchHubScreen
import com.roshan.graillapse.ui.RemoteConnectScreen
import com.roshan.graillapse.ui.SessionsLibraryScreen
import com.roshan.graillapse.ui.SettingsScreen
import com.roshan.graillapse.ui.SkyArScreen
import com.roshan.graillapse.ui.SkyTimelineScreen
import com.roshan.graillapse.ui.SplashScreen
import com.roshan.graillapse.ui.procam.ProCamCaptureScreen
import com.roshan.graillapse.ui.procam.ProCamHubScreen
import com.roshan.graillapse.ui.theme.CameraUiSkin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal sealed interface ScreenRoute {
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

@Composable
internal fun CaptureSetupRoute(
    activity: ComponentActivity,
    lenses: List<CameraLensInfo>,
    selectedLens: CameraLensInfo?,
    selectedPreset: LapsePreset,
    config: SessionConfig,
    cameraController: Camera2Controller,
    horizonSensor: HorizonSensor,
    thermalLevel: ThermalStateLevel,
    uiSkin: CameraUiSkin,
    meterZone: MeterZone,
    hasCameraPerm: Boolean,
    isCapturingFlag: Boolean,
    skySnapshot: SkySnapshot,
    astroRedMode: Boolean,
    sessionStore: SessionStore,
    exportSettings: ExportSettings,
    onRequestPerm: () -> Unit,
    onSurfaceAvailable: (SurfaceTexture) -> Unit,
    onSelectLens: (CameraLensInfo) -> Unit,
    onSelectPreset: (LapsePreset) -> Unit,
    onSelectSkin: (CameraUiSkin) -> Unit,
    onSelectMeterZone: (MeterZone) -> Unit,
    onUpdateConfig: (SessionConfig) -> Unit,
    onUpdateExportSettings: (ExportSettings) -> Unit,
    onToggleAstroRedMode: () -> Unit,
    onNavigate: (ScreenRoute) -> Unit,
    onRefreshSessions: () -> Unit,
    onRefreshSky: () -> Unit,
    onStartCaptureLoop: (SessionConfig) -> Unit
) {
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
                onUpdateConfig(config.copy(startExposureNs = handed.first, baseIso = handed.second))
                true
            } else false
        },
        onResetAutoExposure = { cameraController.setAutoExposure(true) },
        isWbLocked = isWbLocked,
        onLockLiveWb = { cameraController.lockLiveWhiteBalance() },
        onUnlockAutoWb = { cameraController.unlockAutoWhiteBalance() },
        rollDegrees = rollDegrees,
        tripodBumped = tripodBumped,
        thermalLevel = thermalLevel,
        uiSkin = uiSkin,
        meterZone = meterZone,
        hasCameraPermission = hasCameraPerm,
        onRequestPermission = onRequestPerm,
        onSurfaceAvailable = onSurfaceAvailable,
        onSurfaceDestroyed = { if (!isCapturingFlag) cameraController.closeCamera() },
        onSelectLens = onSelectLens,
        onSelectPreset = { preset ->
            onSelectPreset(preset)
            onUpdateExportSettings(
                exportSettings.copy(
                    motionBlurTrail = preset.suggestedTrailWeight,
                    deflickerStrength = preset.suggestedDeflickerStrength
                )
            )
        },
        onSelectSkin = onSelectSkin,
        onSelectMeterZone = onSelectMeterZone,
        onUpdateConfig = { updated ->
            val touched = updated.startExposureNs != config.startExposureNs || updated.baseIso != config.baseIso
            if (touched && cameraController.isAutoExposure()) cameraController.setAutoExposure(false)
            onUpdateConfig(updated)
            cameraController.updateManualParams(
                exposureNs = updated.startExposureNs,
                iso = updated.baseIso,
                focusDiopters = updated.focusDistanceDiopters,
                lockAwb = updated.awbLocked
            )
        },
        onSetWhiteBalance = { kelvin ->
            onUpdateConfig(config.copy(wbKelvin = kelvin, awbLocked = kelvin in 2500..8500))
            cameraController.setWhiteBalanceKelvin(kelvin)
        },
        onOpenHome = { onNavigate(ScreenRoute.Hub) },
        onOpenLibrary = {
            onRefreshSessions()
            onNavigate(ScreenRoute.Library)
        },
        onCaptureTestPreview = {
            val astroCap = if (selectedPreset.id == LapsePresetId.ASTRO) 15_000_000_000L else null
            if (cameraController.isAutoExposure()) {
                cameraController.handoffAutoToManual(astroMaxCapNs = astroCap)?.let { (exp, iso) ->
                    onUpdateConfig(config.copy(startExposureNs = exp, baseIso = iso))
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
        onSetAutoFocus = { cameraController.setAutoFocus(it) },
        onTapToFocus = { nx, ny -> cameraController.triggerTapToFocus(nx, ny) },
        skySnapshot = skySnapshot,
        onOpenSkyTimeline = {
            onRefreshSky()
            onNavigate(ScreenRoute.SkyTimeline)
        },
        astroRedMode = astroRedMode,
        onToggleAstroRedMode = onToggleAstroRedMode,
        onStartCapture = {
            val astroCap = if (selectedPreset.id == LapsePresetId.ASTRO) 15_000_000_000L else null
            var effective = config
            if (cameraController.isAutoExposure()) {
                cameraController.handoffAutoToManual(astroMaxCapNs = astroCap)?.let { (exp, iso) ->
                    effective = effective.copy(startExposureNs = exp, baseIso = iso)
                } ?: cameraController.setAutoExposure(false)
            } else {
                cameraController.setAutoExposure(false)
            }
            cameraController.setAutoFocus(false)
            val fresh = effective.copy(
                awbLocked = if (effective.wbKelvin == 0) true else effective.awbLocked,
                sessionId = sessionStore.generateSessionId(selectedPreset.id),
                sessionName = "${selectedPreset.name} ${SimpleDateFormat("HH:mm", Locale.US).format(Date())}"
            )
            onUpdateConfig(fresh)
            onStartCaptureLoop(fresh)
        }
    )
}

@Composable
internal fun ActiveCaptureRoute(
    activity: ComponentActivity,
    runtimeState: RuntimeState,
    remoteUrl: String?,
    bubbleEnabled: Boolean,
    appPrefs: SharedPreferences,
    tentRemoteServer: TentRemoteServer,
    activeRampEngine: HolyGrailRampEngine?,
    cameraController: Camera2Controller,
    onSetBubbleEnabled: (Boolean) -> Unit,
    onSetRemoteUrl: (String?) -> Unit,
    onUpdateRuntimeState: ((RuntimeState) -> RuntimeState) -> Unit,
    onTogglePause: () -> Unit,
    onStopCapture: () -> Unit
) {
    ActiveCaptureScreen(
        state = runtimeState,
        remoteUrl = remoteUrl,
        bubbleEnabled = bubbleEnabled && FloatingHudService.canDraw(activity),
        onToggleBubble = {
            if (!FloatingHudService.canDraw(activity)) {
                onSetBubbleEnabled(true)
                appPrefs.edit().putBoolean("floating_bubble_enabled", true).apply()
                FloatingHudService.requestPermission(activity)
            } else {
                val next = !bubbleEnabled
                onSetBubbleEnabled(next)
                appPrefs.edit().putBoolean("floating_bubble_enabled", next).apply()
                if (!next) FloatingHudService.stop(activity)
            }
        },
        onToggleRemote = {
            onSetRemoteUrl(
                if (tentRemoteServer.isRunning) {
                    tentRemoteServer.stop(); null
                } else {
                    tentRemoteServer.start()
                }
            )
        },
        onNudgeEv = { steps ->
            activeRampEngine?.nudge(steps)?.let { updated ->
                cameraController.updateManualParams(updated.exposureNs, updated.iso)
                onUpdateRuntimeState {
                    it.copy(
                        currentExposureNs = updated.exposureNs,
                        currentIso = updated.iso,
                        cumulativeEvShift = updated.cumulativeEvShift,
                        evNudgeSteps = it.evNudgeSteps + steps,
                        statusMessage = "Live nudge ${if (steps > 0) "+" else "-"}1/3 EV applied"
                    )
                }
            }
        },
        onTogglePause = onTogglePause,
        onStop = onStopCapture
    )
}

@Composable
internal fun ExportStudioRoute(
    activity: ComponentActivity,
    scope: CoroutineScope,
    session: SessionSummary,
    sessionStore: SessionStore,
    exportSettings: ExportSettings,
    exportProgress: ExportProgress,
    onUpdateSettings: (ExportSettings) -> Unit,
    onSetExportProgress: (ExportProgress) -> Unit,
    onReplaceExportJob: (Job?) -> Unit,
    onPickLut: () -> Unit,
    onBackToLibrary: () -> Unit
) {
    val frameFiles: List<File> = remember(session.sessionId) { sessionStore.listFrames(session.sessionId) }
    val fgFrameCount: Int = remember(session.sessionId) { sessionStore.listForegroundFrames(session.sessionId).size }
    val spikeFrameCount: Int = remember(session.sessionId) { sessionStore.readSpikeFrameIndices(session.sessionId).size }

    ExportStudioScreen(
        session = session,
        frameFiles = frameFiles,
        fgFrameCount = fgFrameCount,
        spikeFrameCount = spikeFrameCount,
        settings = exportSettings,
        exportProgress = exportProgress,
        onUpdateSettings = onUpdateSettings,
        onStartExport = {
            onSetExportProgress(ExportProgress(running = true, statusText = "Preparing OpenGL ES 3.0 pipeline…"))
            onReplaceExportJob(
                scope.launch {
                    onSetExportProgress(
                        VideoExporter60.exportSession(
                            context = activity,
                            store = sessionStore,
                            sessionId = session.sessionId,
                            settings = exportSettings,
                            onProgress = onSetExportProgress
                        )
                    )
                }
            )
        },
        onStartStarTrailVideo = {
            onSetExportProgress(ExportProgress(running = true, statusText = "Preparing Star Trail stacker…"))
            onReplaceExportJob(
                scope.launch {
                    onSetExportProgress(
                        StarTrailProcessor.exportStarTrailVideo(
                            context = activity,
                            store = sessionStore,
                            sessionId = session.sessionId,
                            settings = exportSettings,
                            onProgress = onSetExportProgress
                        )
                    )
                }
            )
        },
        onSaveStarTrailJpg = {
            onSetExportProgress(ExportProgress(running = true, statusText = "Stacking high-res Star Trail JPG…"))
            onReplaceExportJob(
                scope.launch {
                    onSetExportProgress(
                        StarTrailProcessor.exportStarTrailJpg(
                            context = activity,
                            store = sessionStore,
                            sessionId = session.sessionId,
                            settings = exportSettings,
                            onProgress = onSetExportProgress
                        )
                    )
                }
            )
        },
        onPickLut = onPickLut,
        onAddToQueue = { isStarTrail ->
            ExportQueueManager.enqueue(
                context = activity,
                store = sessionStore,
                session = session,
                settings = exportSettings,
                isStarTrail = isStarTrail
            )
            onBackToLibrary()
        },
        onCancelExport = {
            onReplaceExportJob(null)
            onSetExportProgress(ExportProgress(cancelled = true, statusText = "Export cancelled."))
        },
        onBack = {
            onReplaceExportJob(null)
            onBackToLibrary()
        }
    )
}

@Composable
internal fun SettingsRoute(
    activity: ComponentActivity,
    scope: CoroutineScope,
    appSettings: AppSettings,
    appSettingsStore: AppSettingsStore,
    horizonSensor: HorizonSensor,
    sessionStore: SessionStore,
    exportSettings: ExportSettings,
    uiSkin: CameraUiSkin,
    astroRedMode: Boolean,
    onUpdateAppSettings: (AppSettings) -> Unit,
    onUpdateExportSettings: (ExportSettings) -> Unit,
    onSelectSkin: (CameraUiSkin) -> Unit,
    onToggleAstroRedMode: () -> Unit,
    onOpenSkyAr: () -> Unit,
    onBack: () -> Unit
) {
    SettingsScreen(
        settings = appSettings,
        uiSkin = uiSkin,
        astroRedMode = astroRedMode,
        freeStorageMb = sessionStore.freeStorageMb(),
        onUpdateSettings = { updated ->
            onUpdateAppSettings(updated)
            appSettingsStore.save(updated)
            horizonSensor.bumpThresholdDeg = updated.bumpThresholdDeg
            horizonSensor.calibrationOffsetDeg = updated.horizonCalibrationDeg
            onUpdateExportSettings(
                exportSettings.copy(
                    fps = updated.defaultExportFps,
                    codec = updated.defaultExportCodec,
                    resolution = updated.defaultExportRes,
                    deflickerStrength = updated.defaultDeflickerStrength,
                    adaptiveMotionBlur = updated.defaultAdaptiveBlur
                )
            )
        },
        onSelectSkin = onSelectSkin,
        onToggleAstroRedMode = onToggleAstroRedMode,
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
            onUpdateAppSettings(fresh)
            horizonSensor.resetCalibration()
            horizonSensor.bumpThresholdDeg = fresh.bumpThresholdDeg
        },
        onOpenSkyAr = onOpenSkyAr,
        onBack = onBack
    )
}

@Composable
internal fun LibraryRoute(
    sessions: List<SessionSummary>,
    exportQueueState: ExportQueueState,
    sessionStore: SessionStore,
    cameraController: Camera2Controller,
    onUpdateConfig: (SessionConfig) -> Unit,
    onResumeLoop: (SessionConfig, Int, Float) -> Unit,
    onOpenExport: (SessionSummary) -> Unit,
    onRefreshSessions: () -> Unit,
    onBack: () -> Unit
) {
    SessionsLibraryScreen(
        sessions = sessions,
        queueState = exportQueueState,
        onCancelQueue = { ExportQueueManager.cancelAll() },
        onClearQueue = { ExportQueueManager.clearFinished() },
        onBack = onBack,
        onExportSession = onOpenExport,
        onResumeSession = { summary ->
            val cp = sessionStore.loadResumeCheckpoint(summary.sessionId)
            if (cp != null) {
                onUpdateConfig(cp.config)
                if (cp.lastWbKelvin > 0) cameraController.setWhiteBalanceKelvin(cp.lastWbKelvin)
                cameraController.setAutoExposure(false)
                onResumeLoop(cp.config, cp.nextFrameIndex, cp.lastEvShift)
            }
        },
        onDeleteSession = { summary ->
            sessionStore.deleteSession(summary.sessionId)
            onRefreshSessions()
        }
    )
}

@Composable
internal fun ProCamRoute(
    current: ScreenRoute,
    cameraController: Camera2Controller,
    selectedLens: CameraLensInfo?,
    horizonSensor: HorizonSensor,
    thermalGuard: ThermalGuard,
    uiSkin: CameraUiSkin,
    astroRedMode: Boolean,
    hasCameraPerm: Boolean,
    onRequestPerm: () -> Unit,
    onToggleAstroRedMode: () -> Unit,
    onNavigate: (ScreenRoute) -> Unit
) {
    when (current) {
        is ScreenRoute.ProCamHub -> ProCamHubScreen(
            uiSkin = uiSkin,
            astroRedMode = astroRedMode,
            onToggleAstroRedMode = onToggleAstroRedMode,
            onOpenMode = { mode ->
                cameraController.setAutoExposure(true)
                onNavigate(ScreenRoute.ProCamCapture(mode))
            },
            onBack = { onNavigate(ScreenRoute.Hub) }
        )
        is ScreenRoute.ProCamCapture -> ProCamCaptureScreen(
            mode = current.mode,
            cameraController = cameraController,
            selectedLens = selectedLens,
            horizonSensor = horizonSensor,
            thermalGuard = thermalGuard,
            uiSkin = uiSkin,
            astroRedMode = astroRedMode,
            hasCameraPermission = hasCameraPerm,
            onRequestPermission = onRequestPerm,
            onToggleAstroRedMode = onToggleAstroRedMode,
            onBack = { onNavigate(ScreenRoute.ProCamHub) }
        )
        else -> Unit
    }
}

@Composable
internal fun AuxiliaryRoute(
    current: ScreenRoute,
    activity: ComponentActivity,
    cameraController: Camera2Controller,
    selectedLens: CameraLensInfo?,
    config: SessionConfig,
    remoteUrl: String?,
    tentRemoteServer: TentRemoteServer,
    skySnapshot: SkySnapshot,
    isRefreshingLoc: Boolean,
    appSettings: AppSettings,
    appSettingsStore: AppSettingsStore,
    hasCameraPerm: Boolean,
    onRequestPerm: () -> Unit,
    onSetRemoteUrl: (String?) -> Unit,
    onRefreshLocation: () -> Unit,
    onUpdateAppSettings: (AppSettings) -> Unit,
    onSplashFinished: () -> Unit,
    onNavigate: (ScreenRoute) -> Unit
) {
    when (current) {
        is ScreenRoute.Splash -> SplashScreen(onFinished = onSplashFinished)
        is ScreenRoute.RemoteConnect -> RemoteConnectScreen(
            remoteUrl = remoteUrl,
            pin = tentRemoteServer.pin,
            intervalMs = config.intervalMs,
            targetShots = config.targetShots,
            onToggleServer = {
                onSetRemoteUrl(
                    if (tentRemoteServer.isRunning) {
                        tentRemoteServer.stop(); null
                    } else {
                        tentRemoteServer.start()
                    }
                )
            },
            onOpenCapture = {
                cameraController.setAutoExposure(true)
                onNavigate(ScreenRoute.Setup)
            },
            onBack = { onNavigate(ScreenRoute.Hub) }
        )
        is ScreenRoute.SkyTimeline -> SkyTimelineScreen(
            snapshot = skySnapshot,
            isRefreshingLoc = isRefreshingLoc,
            onRefreshLocation = onRefreshLocation,
            onOpenSkyAr = {
                cameraController.setAutoExposure(true)
                onNavigate(ScreenRoute.SkyAr)
            },
            onBack = { onNavigate(ScreenRoute.Hub) }
        )
        is ScreenRoute.SkyAr -> SkyArScreen(
            cameraController = cameraController,
            selectedLens = selectedLens,
            initialAzimuthOffsetDeg = appSettings.skyArAzimuthOffsetDeg,
            hasCameraPermission = hasCameraPerm,
            onRequestPermission = onRequestPerm,
            onSaveAzimuthOffset = { offsetDeg ->
                val updated = appSettings.copy(skyArAzimuthOffsetDeg = offsetDeg)
                onUpdateAppSettings(updated)
                appSettingsStore.save(updated)
            },
            onBack = { onNavigate(ScreenRoute.Hub) }
        )
        else -> Unit
    }
}
