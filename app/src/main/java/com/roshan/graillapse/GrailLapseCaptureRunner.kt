package com.roshan.graillapse

import android.os.SystemClock
import androidx.activity.ComponentActivity
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.engine.CaptureFsmState
import com.roshan.graillapse.engine.DualZoneFgMode
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.FgFrameMeta
import com.roshan.graillapse.engine.FloatingHudService
import com.roshan.graillapse.engine.FrameMeta
import com.roshan.graillapse.engine.HolyGrailRampEngine
import com.roshan.graillapse.engine.HorizonSensor
import com.roshan.graillapse.engine.LapseForegroundService
import com.roshan.graillapse.engine.RampDirection
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.engine.SessionConfig
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.engine.SolarEphemeris
import com.roshan.graillapse.engine.SkySnapshot
import com.roshan.graillapse.engine.TentRemoteServer
import com.roshan.graillapse.engine.ThermalStateLevel
import com.roshan.graillapse.engine.ZeroDriftScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.math.log2

/**
 * Pure Kotlin coroutine runner for the Holy Grail timelapse capture loop,
 * extracted from GrailLapseRoot to keep @Composable ART register pressure minimal.
 */
internal suspend fun runTimelapseCaptureLoop(
    activity: ComponentActivity,
    runConfig: SessionConfig,
    lens: CameraLensInfo,
    startFrameIndex: Int,
    cameraController: Camera2Controller,
    sessionStore: SessionStore,
    horizonSensor: HorizonSensor,
    tentRemoteServer: TentRemoteServer,
    ramp: HolyGrailRampEngine,
    isCapturing: () -> Boolean,
    isPaused: () -> Boolean,
    getSkySnapshot: () -> SkySnapshot,
    getThermalLevel: () -> ThermalStateLevel,
    getTripodBumped: () -> Boolean,
    isBubbleEnabled: () -> Boolean,
    getRuntimeState: () -> RuntimeState,
    updateRuntimeState: ((RuntimeState) -> RuntimeState) -> Unit,
    onReopenPreview: () -> Unit,
    onCaptureEnded: () -> Unit
) {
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
            if (!isCapturing()) break
            updateRuntimeState {
                it.copy(
                    fsmState = CaptureFsmState.PRE_DELAY,
                    delayRemainingSec = rem,
                    targetShots = runConfig.targetShots,
                    shotsCaptured = shotsTaken,
                    statusMessage = "Waiting for tripod vibration to settle…"
                )
            }
            delay(1000L)
        }
    }

    scheduler.start(SystemClock.elapsedRealtime())

    try {
        while (isCapturing()) {
            if (runConfig.targetShots > 0 && shotsTaken >= runConfig.targetShots) {
                updateRuntimeState {
                    it.copy(
                        fsmState = CaptureFsmState.COMPLETED,
                        statusMessage = "Target shot count reached. Saved session."
                    )
                }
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
                updateRuntimeState {
                    it.copy(
                        fsmState = CaptureFsmState.COMPLETED,
                        batteryPercent = bat,
                        batteryTempC = tempC,
                        freeStorageMb = freeMb,
                        statusMessage = if (bat < 5) "Low battery (<5%) — safe stop." else "Low storage (<500MB) — safe stop."
                    )
                }
                break
            }
            val thermalLevel = getThermalLevel()
            if (thermalLevel.shouldDimPreview) {
                delay(500L)
            }

            if (isPaused()) {
                updateRuntimeState {
                    it.copy(
                        fsmState = CaptureFsmState.PAUSED,
                        batteryPercent = bat,
                        batteryTempC = tempC,
                        freeStorageMb = freeMb,
                        statusMessage = "Paused. Tap RESUME to continue."
                    )
                }
                delay(200L)
                continue
            }

            val proceed = scheduler.awaitNextShot(
                isActive = { isCapturing() && !isPaused() },
                onTick = { remMs ->
                    updateRuntimeState {
                        it.copy(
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
                updateRuntimeState {
                    it.copy(statusMessage = "Recovering camera stream… (${e.message ?: "timeout"})")
                }
                onReopenPreview()
                delay(1200L)
                continue
            }

            val jb = frame.jpegBytes
            val jpegValid = jb.size >= 10_240 &&
                (jb[jb.size - 2].toInt() and 0xFF) == 0xFF &&
                (jb[jb.size - 1].toInt() and 0xFF) == 0xD9
            if (!jpegValid) {
                updateRuntimeState { it.copy(statusMessage = "⚠ Corrupt frame skipped — retrying…") }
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

            val skySnapshot = getSkySnapshot()
            ramp.syncActualExposure(frame.actualExposureNs, frame.actualIso)
            val skyRate = if (runConfig.rampDirection == RampDirection.NIGHT_TO_DAY) {
                skySnapshot.phase.evRatePerMin
            } else {
                -skySnapshot.phase.evRatePerMin
            }
            val updated = ramp.onFrameMeasured(
                measuredLuma = frame.measuredLuma,
                skyEvPerMin = skyRate,
                intervalSec = (runConfig.intervalMs / 1000f).coerceAtLeast(1f),
                highClipPct = frame.highClipPct,
                lowClipPct = frame.lowClipPct
            )
            if (runConfig.autoWbRamp) {
                val targetK = SolarEphemeris.recommendedWbKelvin(skySnapshot.sunElevationDeg)
                val curK = getRuntimeState().currentWbKelvin.takeIf { it in 2500..9000 } ?: targetK
                val nextK = when {
                    targetK > curK + 25 -> curK + 25
                    targetK < curK - 25 -> curK - 25
                    else -> targetK
                }
                if (nextK != getRuntimeState().currentWbKelvin) {
                    cameraController.setWhiteBalanceKelvin(nextK)
                }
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
            shutterHistory.add(log2((frame.actualExposureNs / 1_000_000_000.0).coerceAtLeast(1.0 / 4000.0)).toFloat())
            if (shutterHistory.size > 60) shutterHistory.removeAt(0)
            isoHistory.add(log2(frame.actualIso.coerceAtLeast(50).toDouble()).toFloat())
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
            LapseForegroundService.update(activity, shots = shotsTaken, target = runConfig.targetShots, shutter = shutterStr, iso = updated.iso)
            if (isBubbleEnabled() && FloatingHudService.canDraw(activity)) {
                val tgtStr = if (runConfig.targetShots > 0) "${runConfig.targetShots}" else "∞"
                FloatingHudService.update(activity, "$shotsTaken/$tgtStr • $shutterStr • $bat%")
            }

            val tripodBumped = getTripodBumped()
            updateRuntimeState {
                it.copy(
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
            }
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
        updateRuntimeState {
            it.copy(
                fsmState = CaptureFsmState.ERROR,
                statusMessage = t.message ?: "Capture stopped unexpectedly."
            )
        }
    } finally {
        horizonSensor.clearTripodBaseline()
        withContext(Dispatchers.IO) {
            val count = sessionStore.countFrames(runConfig.sessionId)
            sessionStore.writeManifest(runConfig, frameCount = count, completed = true)
        }
        LapseForegroundService.stop(activity)
        FloatingHudService.stop(activity)
        onCaptureEnded()
    }
}
