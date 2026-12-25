package com.roshan.graillapse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.camera.CameraLensInfo
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.engine.SessionConfig
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

private val HintRed = Color(0xFFEF4444)
private val HintAmber = Color(0xFFF59E0B)
private val HintGreen = Color(0xFF22C55E)
private val HintSky = Color(0xFF38BDF8)

/**
 * Traffic-light status for Interval vs Starting Shutter:
 * - RED: interval < shutter (physically impossible, causes dropped/overrun shots)
 * - ORANGE: interval >= shutter && interval < shutter + 1.0s (edge-to-edge, tight buffer)
 * - GREEN: interval >= shutter + 1.0s (safe buffer for readout & disk write)
 */
fun intervalTrafficColor(intervalMs: Long, startExposureNs: Long): Color {
    val intSec = intervalMs / 1000f
    val shutterSec = startExposureNs / 1_000_000_000f
    return when {
        intSec < shutterSec -> HintRed
        intSec < shutterSec + 1.0f -> HintAmber
        else -> HintGreen
    }
}

/**
 * Single shared Safe Interval formula across the setup panel pill, traffic banner,
 * and "READY TO SHOOT" confirm dialog (green safe buffer = shutter + 1.0s).
 */
fun computeSafeIntervalSec(intervalMs: Long, startExposureNs: Long): Double {
    val baseIntervalSec = (intervalMs / 1000.0).coerceAtLeast(0.5)
    val shutterSec = startExposureNs / 1_000_000_000.0
    return maxOf(baseIntervalSec, ceil(shutterSec + 1.0))
}

@Composable
fun IntervalTrafficBanner(
    intervalMs: Long,
    startExposureNs: Long,
    modifier: Modifier = Modifier
) {
    val intSec = intervalMs / 1000f
    val shutterSec = startExposureNs / 1_000_000_000f
    val shutterStr = ExposureFormat.formatShutter(startExposureNs)
    val safeTargetSec = ceil(shutterSec + 1.0f).toInt().coerceAtLeast(1)
    val gapSec = (intSec - shutterSec).coerceAtLeast(0f)

    val (color, message) = when {
        intSec < shutterSec -> HintRed to "TOO SHORT • USE ${safeTargetSec}s+ (SS $shutterStr)"
        intSec < shutterSec + 1.0f -> HintAmber to "EDGE-TO-EDGE • USE ${safeTargetSec}s+"
        else -> HintGreen to "SAFE +${String.format(Locale.US, "%.1fs", gapSec)} • READY"
    }

    SmartHintPill(color = color, text = message, modifier = modifier)
}

@Composable
fun ShutterCoordinatedHint(
    config: SessionConfig,
    liveLuma: Float,
    lens: CameraLensInfo?,
    modifier: Modifier = Modifier
) {
    val intSec = config.intervalMs / 1000f
    val shutterSec = config.startExposureNs / 1_000_000_000f
    val minExp = lens?.minExposureNs ?: 100_000L
    val maxExp = lens?.maxExposureNs ?: 30_000_000_000L

    if (shutterSec > intSec) {
        val safeSec = ceil(shutterSec + 1.0f).toInt()
        SmartHintPill(
            color = HintRed,
            text = "SS > INT • SET ${safeSec}s+",
            modifier = modifier
        )
        return
    }
    if (shutterSec > intSec - 1.0f && shutterSec >= 0.5f) {
        val safeSec = ceil(shutterSec + 1.0f).toInt()
        SmartHintPill(
            color = HintAmber,
            text = "TIGHT GAP • USE ${safeSec}s+",
            modifier = modifier
        )
        return
    }

    val luma = liveLuma.coerceIn(1f, 254f)
    val target = config.targetLuma.coerceIn(60f, 145f)
    val evErr = log2((target / luma).toDouble()).toFloat()
    val recNs = (config.startExposureNs * 2.0.pow(evErr.toDouble())).toLong().coerceIn(minExp, maxExp)
    val recStr = ExposureFormat.formatShutter(recNs)

    val (color, msg) = when {
        abs(evErr) <= 0.35f -> HintGreen to "BALANCED • ISO ${config.baseIso} (Y ${luma.toInt()})"
        evErr > 0.35f -> HintSky to "DARK • TRY ~$recStr"
        else -> HintAmber to "BRIGHT • TRY ~$recStr"
    }
    SmartHintPill(color = color, text = msg, modifier = modifier)
}

@Composable
fun IsoCoordinatedHint(
    config: SessionConfig,
    liveLuma: Float,
    lens: CameraLensInfo?,
    modifier: Modifier = Modifier
) {
    val minIso = lens?.minIso ?: 50
    val maxIso = lens?.maxIso ?: 6400
    val luma = liveLuma.coerceIn(1f, 254f)
    val target = config.targetLuma.coerceIn(60f, 145f)
    val evErr = log2((target / luma).toDouble()).toFloat()
    val rawRecIso = (config.baseIso * 2.0.pow(evErr.toDouble())).roundToInt().coerceIn(minIso, maxIso)
    val snappedIso = ((rawRecIso + 25) / 50 * 50).coerceIn(minIso, maxIso)

    val (color, msg) = when {
        abs(evErr) <= 0.35f && config.baseIso <= 1600 ->
            HintGreen to "BALANCED • CLEAN NOISE"
        abs(evErr) <= 0.35f ->
            HintAmber to "ISO ${config.baseIso} NOISY • SLOWER SS"
        evErr > 0.35f ->
            HintSky to "DARK • TRY ISO ~$snappedIso"
        else ->
            HintAmber to "BRIGHT • TRY ISO ~$snappedIso"
    }
    SmartHintPill(color = color, text = msg, modifier = modifier)
}

@Composable
fun EvCoordinatedHint(
    config: SessionConfig,
    liveLuma: Float,
    modifier: Modifier = Modifier
) {
    val luma = liveLuma.coerceIn(1f, 254f)
    val target = config.targetLuma.coerceIn(60f, 145f)
    val evErr = log2((luma / target).toDouble()).toFloat()
    val (color, msg) = when {
        abs(evErr) <= 0.35f -> HintGreen to "METER 0.0 EV • ACCURATE"
        evErr > 0.35f -> HintAmber to "${String.format(Locale.US, "%+.1f EV", evErr)} BRIGHT • LOWER SS/ISO"
        else -> HintSky to "${String.format(Locale.US, "%+.1f EV", evErr)} DARK • RAISE SS/ISO"
    }
    SmartHintPill(color = color, text = msg, modifier = modifier)
}

@Composable
fun WbCoordinatedHint(
    wbKelvin: Int,
    modifier: Modifier = Modifier
) {
    val (color, msg) = when {
        wbKelvin !in 2800..8000 -> HintGreen to "AWB LOCKS ON REC • NO FLICKER"
        wbKelvin <= 3800 -> HintSky to "${wbKelvin}K • MILKY WAY / NIGHT"
        wbKelvin <= 4800 -> HintSky to "${wbKelvin}K • BLUE HOUR / TWILIGHT"
        wbKelvin <= 5800 -> HintGreen to "${wbKelvin}K • DAYLIGHT / CLOUDS"
        else -> HintAmber to "${wbKelvin}K • GOLDEN HOUR / SUNSET"
    }
    SmartHintPill(color = color, text = msg, modifier = modifier)
}

@Composable
fun FocusCoordinatedHint(
    afAutoMode: Boolean,
    focusDiopters: Float,
    modifier: Modifier = Modifier
) {
    val (color, msg) = when {
        afAutoMode -> HintSky to "AF ON • LOCKS ON REC"
        focusDiopters <= 0.02f -> HintGreen to "∞ INFINITY • SKY & STARS"
        else -> HintGreen to "MF ${String.format(Locale.US, "%.2fm", (1f / focusDiopters).coerceAtMost(99f))} • LOCKED"
    }
    SmartHintPill(color = color, text = msg, modifier = modifier)
}

@Composable
private fun SmartHintPill(
    color: Color,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
