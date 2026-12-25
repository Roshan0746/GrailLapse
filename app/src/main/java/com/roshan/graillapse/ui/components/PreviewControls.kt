package com.roshan.graillapse.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private val PvBg = Color(0xCC0E0F11)
private val PvBorder = Color.White.copy(alpha = 0.24f)
private val PvText = Color(0xFFF5F5F7)
private val PvMuted = Color(0xFF838892)
private val PvVermilion = Color(0xFFD62218)

/**
 * Conflict-free translucent center floating pill for instant zero-save test shots.
 */
@Composable
fun TapToPreviewCenterPill(
    shutterLabel: String,
    iso: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(PvBg)
            .border(1.dp, PvBorder, RoundedCornerShape(999.dp))
            .bouncyClick(pressedScale = 0.93f, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PulseDot(color = PvVermilion, active = true, size = 8.dp)
        Text(
            text = "TAP TO PREVIEW",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            letterSpacing = 0.7.sp,
            color = PvText
        )
        Text(
            text = "$shutterLabel  •  ISO $iso",
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = PvMuted,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

/**
 * Isolated 120Hz Choreographer-driven exposure arc drawn strictly in the draw phase.
 */
@Composable
private fun ExposureSweepArc(
    shotKey: Long,
    totalExposureMs: Long,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val sweep = remember(shotKey) { Animatable(0f) }
    LaunchedEffect(shotKey, totalExposureMs) {
        sweep.snapTo(0f)
        sweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = totalExposureMs.coerceIn(100L, 120_000L).toInt(),
                easing = LinearEasing
            )
        )
    }
    Canvas(modifier = modifier.size(64.dp)) {
        val strokePx = 3.dp.toPx()
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
        drawArc(
            color = Color.White.copy(alpha = 0.16f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = stroke
        )
        drawArc(
            color = accentColor,
            startAngle = -90f,
            sweepAngle = sweep.value * 360f,
            useCenter = false,
            style = stroke
        )
    }
}

/**
 * Decoupled 100ms readout so text relayout never blocks the 120Hz countdown arc.
 */
@Composable
private fun ExposureCountdownText(
    shotKey: Long,
    totalExposureMs: Long,
    showSeconds: Boolean
) {
    var elapsedMs by remember(shotKey) { mutableLongStateOf(0L) }
    LaunchedEffect(shotKey, totalExposureMs) {
        elapsedMs = 0L
        while (elapsedMs < totalExposureMs) {
            delay(100L)
            elapsedMs = (elapsedMs + 100L).coerceAtMost(totalExposureMs)
        }
    }
    Text(
        text = if (showSeconds) {
            String.format(
                Locale.US,
                "EXPOSING %.1fs / %.1fs • NOT SAVED",
                elapsedMs / 1000f,
                totalExposureMs / 1000f
            )
        } else {
            "Capturing test preview • NOT SAVED"
        },
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            color = Color.White.copy(alpha = 0.85f),
            fontFeatureSettings = "tnum"
        )
    )
}

@Composable
private fun ExposureRemainingText(
    shotKey: Long,
    totalExposureMs: Long
) {
    var elapsedMs by remember(shotKey) { mutableLongStateOf(0L) }
    LaunchedEffect(shotKey, totalExposureMs) {
        elapsedMs = 0L
        while (elapsedMs < totalExposureMs) {
            delay(100L)
            elapsedMs = (elapsedMs + 100L).coerceAtMost(totalExposureMs)
        }
    }
    OdometerText(
        text = String.format(Locale.US, "%.1fs", (totalExposureMs - elapsedMs) / 1000f),
        style = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
    )
}

/**
 * Live long-exposure countdown ring running at 120Hz on Choreographer/VSync.
 */
@Composable
fun TestExposureCountdown(
    exposureNs: Long,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val totalMs = (exposureNs / 1_000_000L).coerceAtLeast(300L)
    val showSeconds = totalMs >= 500L

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (showSeconds) {
                ExposureSweepArc(
                    shotKey = exposureNs,
                    totalExposureMs = totalMs,
                    accentColor = accentColor
                )
                ExposureRemainingText(
                    shotKey = exposureNs,
                    totalExposureMs = totalMs
                )
            } else {
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        ExposureCountdownText(
            shotKey = exposureNs,
            totalExposureMs = totalMs,
            showSeconds = showSeconds
        )
    }
}

