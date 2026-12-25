package com.roshan.graillapse.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.CaptureFsmState
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.ui.components.ExposureDial
import com.roshan.graillapse.ui.components.HolyGrailTelemetryDrawer
import com.roshan.graillapse.ui.components.OledStealthOverlay
import com.roshan.graillapse.ui.components.OdometerText
import com.roshan.graillapse.ui.components.PhysicsProgressBar
import com.roshan.graillapse.ui.components.PulseDot
import com.roshan.graillapse.ui.components.bouncyClick
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CapChassis = Color(0xFF0E0F11)
private val CapWell = Color(0xFF17181B)
private val CapActivePill = Color(0xFF2B2D32)
private val CapBorder = Color.White.copy(alpha = 0.09f)
private val CapBorderActive = Color.White.copy(alpha = 0.24f)
private val CapTextPrimary = Color(0xFFF5F5F7)
private val CapTextMuted = Color(0xFF838892)
private val CapVermilion = Color(0xFFD62218)
private val CapEmerald = Color(0xFF22C55E)
private val CapAmber = Color(0xFFF59E0B)
private val CapSky = Color(0xFF38BDF8)

@Composable
fun ActiveCaptureScreen(
    state: RuntimeState,
    remoteUrl: String? = null,
    bubbleEnabled: Boolean = false,
    onToggleBubble: () -> Unit = {},
    onToggleRemote: () -> Unit = {},
    onNudgeEv: (Int) -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit
) {
    var oledDimmed by remember { mutableStateOf(false) }
    var showLiveView by remember { mutableStateOf(false) }
    var stopArmed by remember { mutableStateOf(false) }
    LaunchedEffect(stopArmed) {
        if (stopArmed) {
            kotlinx.coroutines.delay(3_000L)
            stopArmed = false
        }
    }
    val chargeInf = rememberInfiniteTransition(label = "capCharge")
    val chargePulse by chargeInf.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "capChargeAlpha"
    )
    val latestBmp by produceState<ImageBitmap?>(initialValue = null, key1 = state.latestFramePath, key2 = showLiveView) {
        value = if (showLiveView && state.latestFramePath.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeFile(state.latestFramePath, opts)?.asImageBitmap()
                }.getOrNull()
            }
        } else {
            null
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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Matte Hardware Status Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(CapWell)
                        .border(1.dp, CapBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    val dotColor = when (state.fsmState) {
                        CaptureFsmState.CAPTURING -> CapVermilion
                        CaptureFsmState.PAUSED -> CapAmber
                        CaptureFsmState.PRE_DELAY -> CapAmber
                        else -> CapEmerald
                    }
                    PulseDot(
                        color = dotColor,
                        active = state.fsmState == CaptureFsmState.CAPTURING,
                        size = 8.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.fsmState == CaptureFsmState.PRE_DELAY) {
                            "DELAY ${state.delayRemainingSec}s"
                        } else {
                            state.fsmState.displayLabel
                        },
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = CapTextPrimary
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (showLiveView) CapSky.copy(alpha = 0.22f) else CapWell)
                            .border(
                                1.dp,
                                if (showLiveView) CapSky.copy(alpha = 0.70f) else CapBorderActive,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick(pressedScale = 0.92f) { showLiveView = !showLiveView }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (showLiveView) "INFO" else "LIVE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (showLiveView) CapSky else CapTextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (state.isCharging) CapEmerald.copy(alpha = 0.14f) else CapWell)
                            .border(
                                1.dp,
                                when {
                                    state.chargerDropped -> CapAmber
                                    state.isCharging -> CapEmerald.copy(alpha = chargePulse)
                                    else -> CapBorder
                                },
                                RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (state.isCharging) {
                            Text(
                                text = "⚡",
                                fontSize = 10.sp,
                                color = CapEmerald.copy(alpha = chargePulse)
                            )
                        }
                        val lowResource = state.batteryPercent <= 15 || state.freeStorageMb < 500L
                        Text(
                            text = if (state.chargerDropped) "⚠ ${state.batteryPercent}%" else "BAT ${state.batteryPercent}%",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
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

            if (showLiveView) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(CapWell)
                        .border(1.dp, CapBorderActive, RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = latestBmp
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
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = CapTextMuted
                        )
                    }
                    val tStr = if (state.targetShots > 0) "${state.targetShots}" else "∞"
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD90E0F11))
                            .border(1.dp, CapBorderActive, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${state.shotsCaptured}/$tStr • ${ExposureFormat.formatShutter(state.currentExposureNs)} • ISO ${state.currentIso} • Y ${state.currentLuma.toInt()}",
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CapTextPrimary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            } else {
            // Hero Hardware Counter Well
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(CapWell)
                    .border(1.dp, CapBorder, RoundedCornerShape(26.dp))
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val targetStr = if (state.targetShots > 0) String.format(Locale.US, "%03d", state.targetShots) else "∞"
                val shotStr = String.format(Locale.US, "%03d", state.shotsCaptured)
                Row(verticalAlignment = Alignment.Bottom) {
                    OdometerText(
                        text = shotStr,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 68.sp,
                            letterSpacing = (-2).sp,
                            color = CapTextPrimary
                        )
                    )
                    Text(
                        text = "/$targetStr",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 24.sp,
                            color = CapTextMuted,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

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

                Spacer(modifier = Modifier.height(14.dp))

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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "ELAPSED ${ExposureFormat.formatDuration(state.elapsedMs)}",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = CapTextMuted,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        text = if (etaRemainingMs > 0L) "ETA ${ExposureFormat.formatDuration(etaRemainingMs)}" else "UNLIMITED",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CapTextPrimary,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        text = if (etaRemainingMs > 0L) "DONE ~$finishClock" else "INT ${String.format(Locale.US, "%.1fs", state.effectiveIntervalMs / 1000f)}",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CapEmerald,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            // Exposure Dial + Live EV/Luma Scope + Hardware Nudge Dock
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CapWell)
                        .border(1.dp, CapBorder, RoundedCornerShape(20.dp))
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

                // Tactile +/- 1/3 EV & OLED Dim Hardware Wells
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CapWell)
                            .border(1.dp, CapBorder, RoundedCornerShape(16.dp))
                            .bouncyClick { onNudgeEv(-1) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = null, tint = CapTextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "1/3 EV",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = CapTextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CapActivePill)
                            .border(1.dp, CapBorderActive, RoundedCornerShape(16.dp))
                            .bouncyClick { oledDimmed = true }
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.DarkMode, contentDescription = "Dim OLED", tint = CapAmber, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "DIM",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = CapTextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CapWell)
                            .border(1.dp, CapBorder, RoundedCornerShape(16.dp))
                            .bouncyClick { onNudgeEv(+1) },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = CapTextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "1/3 EV",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = CapTextPrimary
                        )
                    }
                }
            }
            }

            // Bottom Controls: Status + Remote + Pause + Flat Matte Vermilion STOP
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.statusMessage,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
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
                            .border(
                                1.dp,
                                if (bubbleEnabled) CapSky.copy(alpha = 0.55f) else CapBorder,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick(onClick = onToggleBubble)
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (bubbleEnabled) CapSky else CapTextMuted)
                        )
                        Text(
                            text = if (bubbleEnabled) "BUBBLE" else "HUD",
                            fontFamily = FontFamily.Monospace,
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
                            .border(
                                1.dp,
                                if (remoteUrl != null) CapEmerald.copy(alpha = 0.55f) else CapBorder,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick(onClick = onToggleRemote)
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (remoteUrl != null) CapEmerald else CapTextMuted)
                        )
                        Text(
                            text = if (remoteUrl != null) "REMOTE ON" else "REMOTE OFF",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (remoteUrl != null) CapEmerald else CapTextMuted
                        )
                    }
                }

                if (remoteUrl != null) {
                    Text(
                        text = "Tent Browser: $remoteUrl",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = CapSky,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val isPaused = state.fsmState == CaptureFsmState.PAUSED
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(CapWell)
                            .border(
                                1.dp,
                                if (isPaused) CapAmber.copy(alpha = 0.55f) else CapBorderActive,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick(onClick = onTogglePause),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = if (isPaused) CapAmber else CapTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPaused) "RESUME" else "PAUSE",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.7.sp,
                            color = if (isPaused) CapAmber else CapTextPrimary
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1.15f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (stopArmed) CapAmber else CapVermilion)
                            .bouncyClick {
                                if (stopArmed) {
                                    stopArmed = false
                                    onStop()
                                } else {
                                    stopArmed = true
                                }
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = null,
                            tint = if (stopArmed) Color(0xFF0E0F11) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (stopArmed) "TAP TO CONFIRM" else "STOP & SAVE",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            letterSpacing = 0.6.sp,
                            color = if (stopArmed) Color(0xFF0E0F11) else Color.White
                        )
                    }
                }
            }
        }

        // Immersive true-black OLED dim overlay (hides status & nav bars + anti-burn-in drift)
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
            } else {
                ""
            }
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
