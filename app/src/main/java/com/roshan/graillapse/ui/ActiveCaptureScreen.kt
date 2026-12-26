package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
import android.content.res.Configuration
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.CaptureFsmState
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.studio.FrameStreamDecoder
import com.roshan.graillapse.ui.components.ExposureDial
import com.roshan.graillapse.ui.components.HolyGrailTelemetryDrawer
import com.roshan.graillapse.ui.components.OdometerText
import com.roshan.graillapse.ui.components.OledStealthOverlay
import com.roshan.graillapse.ui.components.PhysicsProgressBar
import com.roshan.graillapse.ui.components.PulseDot
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailAmbientShimmer
import com.roshan.graillapse.ui.components.grailGlassChrome
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.components.grailStaggeredEntrance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CapChassis = Color(0xFF08080A)
private val CapWell = Color(0xFF121218)
private val CapActivePill = Color(0xFF23252B)
private val CapBorder = Color(0x17FFFFFF)
private val CapBorderActive = Color(0x28FFFFFF)
private val CapTextPrimary = Color(0xFFF4F4F6)
private val CapTextMuted = Color(0xFF8B909A)
private val CapVermilion = Color(0xFFE53924)
private val CapEmerald = Color(0xFF22C55E)
private val CapAmber = Color(0xFFF59E0B)
private val CapSky = Color(0xFF38BDF8)

@Composable
fun ActiveCaptureScreen(
    state: RuntimeState,
    remoteUrl: String?,
    bubbleEnabled: Boolean = false,
    onToggleBubble: () -> Unit = {},
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    onNudgeEv: (Int) -> Unit,
    onToggleRemote: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var oledDimmed by remember { mutableStateOf(false) }
    var showLiveView by remember { mutableStateOf(false) }
    var stopArmed by remember { mutableStateOf(false) }
    LaunchedEffect(stopArmed) {
        if (stopArmed) {
            delay(3_000L)
            stopArmed = false
        }
    }

    val chargeAnim = rememberInfiniteTransition(label = "capCharge")
    val chargePulse by chargeAnim.animateFloat(
        initialValue = 0.40f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "capChargeAlpha"
    )

    // EXIF-aware cached live preview — never flashes 'Waiting...' when switching INFO <-> LIVE
    var latestBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(state.latestFramePath, showLiveView) {
        if (showLiveView && state.latestFramePath.isNotEmpty()) {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    FrameStreamDecoder.decodeForTarget(File(state.latestFramePath), 1280, 720)?.asImageBitmap()
                }.getOrNull()
            }
            if (decoded != null) latestBmp = decoded
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CapChassis)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = if (isLandscape) 8.dp else 12.dp),
            verticalArrangement = if (isLandscape) Arrangement.spacedBy(8.dp) else Arrangement.SpaceBetween
        ) {
            CaptureTopBar(
                state = state,
                showLiveView = showLiveView,
                chargePulse = chargePulse,
                onToggleLive = { showLiveView = !showLiveView }
            )

            if (isLandscape) {
                if (showLiveView) {
                    CaptureLiveViewWell(
                        bmp = latestBmp,
                        state = state,
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                    CaptureActionButtonsRow(
                        state = state,
                        stopArmed = stopArmed,
                        compact = true,
                        onTogglePause = onTogglePause,
                        onStopClick = {
                            if (stopArmed) {
                                stopArmed = false
                                onStop()
                            } else {
                                stopArmed = true
                            }
                        }
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.0f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CaptureHeroCard(state = state, compact = true)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .grailStaggeredEntrance(index = 1)
                                    .grailSpecularCard(cornerRadius = 18.dp, surfaceColor = CapWell)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                ExposureDial(
                                    exposureNs = state.currentExposureNs,
                                    iso = state.currentIso,
                                    luma = state.currentLuma,
                                    evShift = state.cumulativeEvShift
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1.0f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HolyGrailTelemetryDrawer(
                                shutterHistory = state.shutterHistory,
                                isoHistory = state.isoHistory,
                                lumaHistory = state.lumaHistory,
                                outliersRejected = state.outliersRejected,
                                predictiveEvRate = state.predictiveEvRate
                            )
                            CaptureEvDimDock(
                                compact = true,
                                onNudgeEv = onNudgeEv,
                                onDim = { oledDimmed = true }
                            )
                            CaptureStatusAndRemoteRow(
                                state = state,
                                remoteUrl = remoteUrl,
                                bubbleEnabled = bubbleEnabled,
                                onToggleBubble = onToggleBubble,
                                onToggleRemote = onToggleRemote
                            )
                            CaptureActionButtonsRow(
                                state = state,
                                stopArmed = stopArmed,
                                compact = true,
                                onTogglePause = onTogglePause,
                                onStopClick = {
                                    if (stopArmed) {
                                        stopArmed = false
                                        onStop()
                                    } else {
                                        stopArmed = true
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                if (showLiveView) {
                    CaptureLiveViewWell(
                        bmp = latestBmp,
                        state = state,
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 12.dp)
                    )
                } else {
                    CaptureHeroCard(state = state, compact = false)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .grailStaggeredEntrance(index = 1)
                                .grailSpecularCard(cornerRadius = 20.dp, surfaceColor = CapWell)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            ExposureDial(
                                exposureNs = state.currentExposureNs,
                                iso = state.currentIso,
                                luma = state.currentLuma,
                                evShift = state.cumulativeEvShift
                            )
                        }
                        HolyGrailTelemetryDrawer(
                            shutterHistory = state.shutterHistory,
                            isoHistory = state.isoHistory,
                            lumaHistory = state.lumaHistory,
                            outliersRejected = state.outliersRejected,
                            predictiveEvRate = state.predictiveEvRate
                        )
                        CaptureEvDimDock(
                            compact = false,
                            onNudgeEv = onNudgeEv,
                            onDim = { oledDimmed = true }
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CaptureStatusAndRemoteRow(
                        state = state,
                        remoteUrl = remoteUrl,
                        bubbleEnabled = bubbleEnabled,
                        onToggleBubble = onToggleBubble,
                        onToggleRemote = onToggleRemote
                    )
                    if (remoteUrl != null) {
                        Text(
                            text = "Tent Browser: $remoteUrl",
                            fontFamily = GeistMono,
                            fontSize = 10.sp,
                            color = CapSky,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CaptureActionButtonsRow(
                        state = state,
                        stopArmed = stopArmed,
                        compact = false,
                        onTogglePause = onTogglePause,
                        onStopClick = {
                            if (stopArmed) {
                                stopArmed = false
                                onStop()
                            } else {
                                stopArmed = true
                            }
                        }
                    )
                }
            }
        }

        if (oledDimmed) {
            val remainingShots = (state.targetShots - state.shotsCaptured).coerceAtLeast(0)
            val etaMs = if (state.targetShots > 0) remainingShots * state.effectiveIntervalMs.coerceAtLeast(1_000L) else 0L
            val finishStr = if (etaMs > 0L) {
                "ETA ${ExposureFormat.formatDuration(etaMs)} • ~" +
                    SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(System.currentTimeMillis() + etaMs))
            } else {
                "INTERVAL ${String.format(Locale.US, "%.1fs", state.effectiveIntervalMs / 1000f)}"
            }
            val prog = if (state.targetShots > 0) {
                state.shotsCaptured.toFloat() / state.targetShots.toFloat()
            } else null
            val targetDisplay = if (state.targetShots > 0) state.targetShots.toString() else "∞"
            val finishShort = if (etaMs > 0L) {
                "~" + SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date(System.currentTimeMillis() + etaMs))
            } else ""
            val intMs = state.effectiveIntervalMs.coerceAtLeast(1L)
            val nextFrac = (1f - (state.nextShotInMs.toFloat() / intMs.toFloat())).coerceIn(0f, 1f)
            val storageLabel = if (state.freeStorageMb >= 1024L) {
                String.format(Locale.US, "%.1f GB", state.freeStorageMb / 1024f)
            } else {
                "${state.freeStorageMb} MB"
            }
            OledStealthOverlay(
                primaryText = "${state.shotsCaptured} / $targetDisplay",
                compactShotsText = "${state.shotsCaptured}/$targetDisplay",
                finishClockShort = finishShort,
                secondaryText = finishStr,
                elapsedText = ExposureFormat.formatDuration(state.elapsedMs),
                evText = String.format(Locale.US, "%+.2f EV", state.cumulativeEvShift),
                shutterText = ExposureFormat.formatShutter(state.currentExposureNs),
                isoText = state.currentIso.toString(),
                lumaText = state.currentLuma.toInt().toString(),
                intervalText = String.format(Locale.US, "%.1fs", intMs / 1000f),
                nextShotText = String.format(Locale.US, "%.1fs", state.nextShotInMs.coerceAtLeast(0L) / 1000f),
                nextShotFraction = nextFrac,
                batteryText = "${state.batteryPercent}%",
                tempText = if (state.batteryTempC > 0f) String.format(Locale.US, "%.1f°C", state.batteryTempC) else "",
                isCharging = state.isCharging,
                storageText = storageLabel,
                lateCountText = state.lateCount.toString(),
                progressFraction = prog,
                accentColor = CapVermilion,
                onWake = { oledDimmed = false }
            )
        }
    }
}

@Composable
private fun CaptureTopBar(
    state: RuntimeState,
    showLiveView: Boolean,
    chargePulse: Float,
    onToggleLive: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .grailGlassChrome(cornerRadius = 999.dp, tintColor = Color(0xCC121419))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            val dotColor = when (state.fsmState) {
                CaptureFsmState.CAPTURING -> CapVermilion
                CaptureFsmState.PAUSED, CaptureFsmState.PRE_DELAY -> CapAmber
                else -> CapEmerald
            }
            PulseDot(color = dotColor, active = state.fsmState == CaptureFsmState.CAPTURING, size = 8.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (state.fsmState == CaptureFsmState.PRE_DELAY) "DELAY ${state.delayRemainingSec}s" else state.fsmState.displayLabel,
                maxLines = 1,
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = CapTextPrimary,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .grailGlassChrome(
                        cornerRadius = 999.dp,
                        tintColor = if (showLiveView) CapSky.copy(alpha = 0.24f) else Color(0xCC121419),
                        borderAccent = if (showLiveView) CapSky else Color.White,
                        borderTopAlpha = if (showLiveView) 0.72f else 0.22f
                    )
                    .bouncyClick(pressedScale = 0.92f, onClick = onToggleLive)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (showLiveView) "INFO" else "LIVE",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (showLiveView) CapSky else CapTextPrimary,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier
                    .grailGlassChrome(
                        cornerRadius = 999.dp,
                        tintColor = if (state.isCharging) CapEmerald.copy(alpha = 0.16f) else Color(0xCC121419),
                        borderAccent = when {
                            state.chargerDropped -> CapAmber
                            state.isCharging -> CapEmerald
                            else -> Color.White
                        },
                        borderTopAlpha = if (state.isCharging) chargePulse else 0.20f
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (state.isCharging) {
                    Text(text = "⚡", fontSize = 10.sp, color = CapEmerald.copy(alpha = chargePulse))
                }
                val lowResource = state.batteryPercent <= 15 || state.freeStorageMb < 500L
                Text(
                    text = if (state.chargerDropped) "⚠ ${state.batteryPercent}%" else "BAT ${state.batteryPercent}%",
                    maxLines = 1,
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            state.chargerDropped -> CapAmber
                            state.isCharging -> CapEmerald
                            lowResource -> CapVermilion
                            else -> CapTextMuted
                        },
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

@Composable
private fun CaptureLiveViewWell(
    bmp: ImageBitmap?,
    state: RuntimeState,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(CapWell)
            .border(1.dp, CapBorderActive, RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "Latest captured frame",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Text(
                text = "Waiting for first captured frame…",
                fontFamily = GeistMono,
                fontSize = 11.sp,
                color = CapTextMuted
            )
        }
        val tStr = if (state.targetShots > 0) "${state.targetShots}" else "∞"
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xD90E0F11))
                .border(1.dp, CapBorderActive, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = "${state.shotsCaptured}/$tStr • ${ExposureFormat.formatShutter(state.currentExposureNs)} • ISO ${state.currentIso} • Y ${state.currentLuma.toInt()}",
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = CapTextPrimary,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun CaptureHeroCard(state: RuntimeState, compact: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .grailStaggeredEntrance(index = 0)
            .grailSpecularCard(
                cornerRadius = if (compact) 20.dp else 26.dp,
                surfaceColor = CapWell,
                topBorderAlpha = 0.18f
            )
            .grailAmbientShimmer(
                enabled = state.fsmState == CaptureFsmState.CAPTURING,
                tint = CapVermilion,
                alpha = 0.05f,
                durationMs = 2800
            )
            .padding(horizontal = if (compact) 14.dp else 18.dp, vertical = if (compact) 14.dp else 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val targetStr = if (state.targetShots > 0) String.format(Locale.US, "%03d", state.targetShots) else "∞"
        val shotStr = String.format(Locale.US, "%03d", state.shotsCaptured)
        Row(verticalAlignment = Alignment.Bottom) {
            OdometerText(
                text = shotStr,
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 48.sp else 68.sp,
                    letterSpacing = (-2).sp,
                    color = CapTextPrimary
                )
            )
            Text(
                text = "/$targetStr",
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = if (compact) 18.sp else 24.sp,
                    color = CapTextMuted,
                    fontFeatureSettings = "tnum"
                ),
                modifier = Modifier.padding(bottom = if (compact) 8.dp else 12.dp, start = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(if (compact) 8.dp else 10.dp))
        val progress = if (state.targetShots > 0) {
            (state.shotsCaptured.toFloat() / state.targetShots).coerceIn(0f, 1f)
        } else {
            ((state.shotsCaptured % 60) / 60f)
        }
        PhysicsProgressBar(
            fraction = progress,
            color = if (state.fsmState == CaptureFsmState.CAPTURING) CapVermilion else CapAmber,
            trackColor = CapActivePill,
            height = 6.dp
        )
        Spacer(modifier = Modifier.height(if (compact) 10.dp else 14.dp))

        val remainingShots = (state.targetShots - state.shotsCaptured).coerceAtLeast(0)
        val etaRemainingMs = if (state.targetShots > 0) {
            remainingShots * state.effectiveIntervalMs.coerceAtLeast(1_000L)
        } else 0L
        val finishClock = remember(etaRemainingMs, state.shotsCaptured) {
            if (etaRemainingMs > 0L) {
                SimpleDateFormat("hh:mm a", Locale.getDefault())
                    .format(Date(System.currentTimeMillis() + etaRemainingMs))
            } else "∞"
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "ELAPSED ${ExposureFormat.formatDuration(state.elapsedMs)}",
                style = TextStyle(fontFamily = GeistMono, fontSize = 9.5.sp, color = CapTextMuted, fontFeatureSettings = "tnum")
            )
            Text(
                text = if (etaRemainingMs > 0L) "ETA ${ExposureFormat.formatDuration(etaRemainingMs)}" else "UNLIMITED",
                style = TextStyle(fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CapTextPrimary, fontFeatureSettings = "tnum")
            )
            Text(
                text = if (etaRemainingMs > 0L) "DONE ~$finishClock" else "INT ${String.format(Locale.US, "%.1fs", state.effectiveIntervalMs / 1000f)}",
                style = TextStyle(fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = CapEmerald, fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun CaptureEvDimDock(compact: Boolean, onNudgeEv: (Int) -> Unit, onDim: () -> Unit) {
    val h = if (compact) 40.dp else 48.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(h)
                .clip(RoundedCornerShape(14.dp))
                .background(CapWell)
                .border(1.dp, CapBorder, RoundedCornerShape(14.dp))
                .bouncyClick { onNudgeEv(-1) },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Remove, contentDescription = null, tint = CapTextPrimary, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("1/3 EV", fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = CapTextPrimary)
        }
        Row(
            modifier = Modifier
                .height(h)
                .clip(RoundedCornerShape(14.dp))
                .background(CapActivePill)
                .border(1.dp, CapBorderActive, RoundedCornerShape(14.dp))
                .bouncyClick(onClick = onDim)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.DarkMode, contentDescription = "Blackout OLED", tint = CapAmber, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("BLACKOUT", fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = CapTextPrimary)
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .height(h)
                .clip(RoundedCornerShape(14.dp))
                .background(CapWell)
                .border(1.dp, CapBorder, RoundedCornerShape(14.dp))
                .bouncyClick { onNudgeEv(+1) },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = CapTextPrimary, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("1/3 EV", fontFamily = GeistMono, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, color = CapTextPrimary)
        }
    }
}

@Composable
private fun CaptureStatusAndRemoteRow(
    state: RuntimeState,
    remoteUrl: String?,
    bubbleEnabled: Boolean,
    onToggleBubble: () -> Unit,
    onToggleRemote: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = state.statusMessage,
            fontFamily = GeistMono,
            fontSize = 10.sp,
            color = CapTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (bubbleEnabled) CapSky.copy(alpha = 0.16f) else CapWell)
                .border(1.dp, if (bubbleEnabled) CapSky.copy(alpha = 0.55f) else CapBorder, RoundedCornerShape(999.dp))
                .bouncyClick(onClick = onToggleBubble)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (bubbleEnabled) CapSky else CapTextMuted))
            Text(
                text = if (bubbleEnabled) "BUBBLE" else "HUD",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (bubbleEnabled) CapSky else CapTextMuted
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (remoteUrl != null) CapEmerald.copy(alpha = 0.16f) else CapWell)
                .border(1.dp, if (remoteUrl != null) CapEmerald.copy(alpha = 0.55f) else CapBorder, RoundedCornerShape(999.dp))
                .bouncyClick(onClick = onToggleRemote)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (remoteUrl != null) CapEmerald else CapTextMuted))
            Text(
                text = if (remoteUrl != null) "REMOTE ON" else "REMOTE OFF",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (remoteUrl != null) CapEmerald else CapTextMuted
            )
        }
    }
}

@Composable
private fun CaptureActionButtonsRow(
    state: RuntimeState,
    stopArmed: Boolean,
    compact: Boolean,
    onTogglePause: () -> Unit,
    onStopClick: () -> Unit
) {
    val h = if (compact) 46.dp else 54.dp
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val isPaused = state.fsmState == CaptureFsmState.PAUSED
        Row(
            modifier = Modifier
                .weight(1f)
                .height(h)
                .clip(RoundedCornerShape(999.dp))
                .background(CapWell)
                .border(1.dp, if (isPaused) CapAmber.copy(alpha = 0.55f) else CapBorderActive, RoundedCornerShape(999.dp))
                .bouncyClick(onClick = onTogglePause),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = null,
                tint = if (isPaused) CapAmber else CapTextPrimary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (isPaused) "RESUME" else "PAUSE",
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                letterSpacing = 0.7.sp,
                color = if (isPaused) CapAmber else CapTextPrimary
            )
        }

        Row(
            modifier = Modifier
                .weight(1.15f)
                .height(h)
                .clip(RoundedCornerShape(999.dp))
                .background(if (stopArmed) CapAmber else CapVermilion)
                .bouncyClick(onClick = onStopClick),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Stop,
                contentDescription = null,
                tint = if (stopArmed) Color(0xFF0E0F11) else Color.White,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (stopArmed) "TAP TO CONFIRM" else "STOP & SAVE",
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp,
                color = if (stopArmed) Color(0xFF0E0F11) else Color.White
            )
        }
    }
}
