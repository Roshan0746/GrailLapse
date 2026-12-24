package com.roshan.graillapse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.CaptureFsmState
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.RuntimeState
import com.roshan.graillapse.ui.components.ExposureDial
import com.roshan.graillapse.ui.components.MiniLumaGraph
import com.roshan.graillapse.ui.components.OledStealthOverlay
import com.roshan.graillapse.ui.theme.GrailColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ActiveCaptureScreen(
    state: RuntimeState,
    remoteUrl: String? = null,
    onToggleRemote: () -> Unit = {},
    onNudgeEv: (Int) -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit
) {
    var oledDimmed by remember { mutableStateOf(false) }
    var autoDimArmed by remember { mutableStateOf(true) }
    // True overnight OLED Blackout: auto-dims to 0% black 15s after capture starts
    LaunchedEffect(state.fsmState, oledDimmed, autoDimArmed) {
        if (state.fsmState == CaptureFsmState.CAPTURING && !oledDimmed && autoDimArmed) {
            kotlinx.coroutines.delay(15_000L)
            oledDimmed = true
            autoDimArmed = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GrailColors.Black)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Status Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(GrailColors.SurfaceElevated)
                        .border(1.dp, GrailColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    val dotColor = when (state.fsmState) {
                        CaptureFsmState.CAPTURING -> GrailColors.Red
                        CaptureFsmState.PAUSED -> GrailColors.Yellow
                        CaptureFsmState.PRE_DELAY -> GrailColors.Yellow
                        else -> GrailColors.Green
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.fsmState == CaptureFsmState.PRE_DELAY) {
                            "DELAY ${state.delayRemainingSec}s"
                        } else {
                            state.fsmState.displayLabel
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = GrailColors.TextPrimary
                    )
                }

                Text(
                    text = "BAT ${state.batteryPercent}%  •  ${state.freeStorageMb}MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.batteryPercent <= 15 || state.freeStorageMb < 500L) {
                        GrailColors.Red
                    } else {
                        GrailColors.TextSecondary
                    }
                )
            }

            // Giant Monospace Shot Counter
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val targetStr = if (state.targetShots > 0) String.format(Locale.US, "%03d", state.targetShots) else "∞"
                val shotStr = String.format(Locale.US, "%03d", state.shotsCaptured)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = shotStr,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 68.sp,
                        letterSpacing = (-2).sp,
                        color = GrailColors.TextPrimary
                    )
                    Text(
                        text = "/$targetStr",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        fontSize = 26.sp,
                        color = GrailColors.TextMuted,
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Red/Yellow Progress Rail
                val progress = if (state.targetShots > 0) {
                    (state.shotsCaptured.toFloat() / state.targetShots).coerceIn(0f, 1f)
                } else {
                    ((state.shotsCaptured % 60) / 60f)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (state.fsmState == CaptureFsmState.CAPTURING) GrailColors.Red else GrailColors.Yellow,
                    trackColor = GrailColors.Border
                )

                Spacer(modifier = Modifier.height(10.dp))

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
                        style = MaterialTheme.typography.labelSmall,
                        color = GrailColors.TextSecondary
                    )
                    Text(
                        text = if (etaRemainingMs > 0L) "ETA ${ExposureFormat.formatDuration(etaRemainingMs)}" else "UNLIMITED",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFF7A52)
                    )
                    Text(
                        text = if (etaRemainingMs > 0L) "DONE ~$finishClock" else "INT ${String.format("%.1fs", state.effectiveIntervalMs / 1000f)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GrailColors.Green
                    )
                }
            }

            // Exposure Dial + Live EV/Luma Graph
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GrailColors.Surface)
                        .border(1.dp, GrailColors.Border, RoundedCornerShape(12.dp))
                        .padding(14.dp)
                ) {
                    ExposureDial(
                        exposureNs = state.currentExposureNs,
                        iso = state.currentIso,
                        luma = state.currentLuma,
                        evShift = state.cumulativeEvShift
                    )
                }

                MiniLumaGraph(
                    lumaHistory = state.lumaHistory,
                    evHistory = state.evHistory
                )

                // Live +/- 1/3 EV Nudge Row (without pausing capture)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onNudgeEv(-1) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = null, tint = GrailColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("1/3 EV", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = GrailColors.TextPrimary)
                    }

                    OutlinedButton(
                        onClick = { oledDimmed = true },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.DarkMode, contentDescription = "Dim OLED", tint = GrailColors.Yellow, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DIM", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = GrailColors.Yellow)
                    }

                    OutlinedButton(
                        onClick = { onNudgeEv(+1) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = GrailColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("1/3 EV", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = GrailColors.TextPrimary)
                    }
                }
            }

            // Bottom Controls: Status + Pause + Emergency STOP
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = GrailColors.TextMuted,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (remoteUrl != null) "REMOTE ON" else "REMOTE OFF",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (remoteUrl != null) GrailColors.Green else GrailColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (remoteUrl != null) Color(0x2822C55E) else GrailColors.SurfaceElevated)
                            .border(
                                1.dp,
                                if (remoteUrl != null) GrailColors.Green.copy(alpha = 0.6f) else GrailColors.Border,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = onToggleRemote)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                if (remoteUrl != null) {
                    Text(
                        text = "Tent Browser: $remoteUrl",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = Color(0xFF38BDF8),
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onTogglePause,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        val isPaused = state.fsmState == CaptureFsmState.PAUSED
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null,
                            tint = GrailColors.Yellow
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPaused) "RESUME" else "PAUSE",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = GrailColors.Yellow
                        )
                    }

                    Button(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GrailColors.Red)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "STOP & SAVE",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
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
                "INTERVAL ${String.format("%.1fs", state.effectiveIntervalMs / 1000f)}"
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
                storageText = storageLabel,
                lateCountText = state.lateCount.toString(),
                progressFraction = prog,
                accentColor = Color(0xFFFF4D1A),
                onWake = { oledDimmed = false }
            )
        }
    }
}
