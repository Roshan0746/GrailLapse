package com.roshan.graillapse.ui.procam

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.procam.FocusSpan
import com.roshan.graillapse.procam.GlowSensitivity
import com.roshan.graillapse.procam.ProCamMode
import com.roshan.graillapse.procam.ProCamModeConfig
import com.roshan.graillapse.procam.ProCamRunState
import com.roshan.graillapse.ui.components.GrailHaptics
import com.roshan.graillapse.ui.components.OdometerText
import com.roshan.graillapse.ui.components.PhysicsProgressBar
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import java.util.Locale

private val DeckBg = Color(0xD80E0F11)
private val ChipBg = Color(0xFF17181B)
private val ChipBorder = Color(0x1FFFFFFF)
private val TextMain = Color(0xFFF5F5F7)
private val TextMuted = Color(0xFF838892)
private val RedStop = Color(0xFFD62218)

@Composable
fun ProCamControlsDeck(
    mode: ProCamMode,
    config: ProCamModeConfig,
    runState: ProCamRunState,
    exposureLabel: String,
    outputLabel: String,
    focusSupported: Boolean,
    accentColor: Color,
    onUpdateConfig: (ProCamModeConfig) -> Unit,
    onShutterOrStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = DeckBg, topBorderAlpha = 0.20f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!runState.running) {
            ProCamModeChips(
                mode = mode,
                config = config,
                focusSupported = focusSupported,
                accentColor = accentColor,
                onUpdateConfig = onUpdateConfig
            )
        } else {
            val frac = if (runState.targetCount > 0) {
                runState.completedCount.toFloat() / runState.targetCount.toFloat()
            } else 0.5f
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = runState.statusText,
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                    OdometerText(
                        text = if (runState.targetCount > 0) {
                            String.format(Locale.US, "%02d/%02d", runState.completedCount, runState.targetCount)
                        } else {
                            String.format(Locale.US, "%02dF", runState.completedCount)
                        },
                        style = TextStyle(
                            fontFamily = GeistMono,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextMain
                        )
                    )
                }
                PhysicsProgressBar(
                    fraction = frac,
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    height = 5.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "OUTPUT  $outputLabel",
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextMain,
                        fontFeatureSettings = "tnum"
                    )
                )
                Text(
                    text = "EXPOSURE  $exposureLabel",
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            ProCamShutterButton(
                running = runState.running,
                enabled = focusSupported || mode != ProCamMode.FOCUS_STACK,
                accentColor = accentColor,
                onClick = onShutterOrStop
            )
        }
    }
}

@Composable
private fun ProCamShutterButton(
    running: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val inf = rememberInfiniteTransition(label = "proCamRing")
    val spin by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringAngle"
    )

    Box(
        modifier = Modifier
            .size(62.dp)
            .bouncyClick(enabled = enabled, pressedScale = 0.90f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(62.dp)) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(
                color = if (running) RedStop.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.24f),
                style = stroke
            )
            if (running) {
                drawArc(
                    color = accentColor,
                    startAngle = spin,
                    sweepAngle = 110f,
                    useCenter = false,
                    style = stroke
                )
            }
        }
        Box(
            modifier = Modifier
                .size(if (running) 24.dp else 46.dp)
                .clip(RoundedCornerShape(if (running) 6.dp else 999.dp))
                .background(
                    when {
                        !enabled -> TextMuted.copy(alpha = 0.4f)
                        running -> RedStop
                        else -> Color.White
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (running) {
                Text(
                    text = "STOP",
                    fontFamily = GeistMono,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun ProCamModeChips(
    mode: ProCamMode,
    config: ProCamModeConfig,
    focusSupported: Boolean,
    accentColor: Color,
    onUpdateConfig: (ProCamModeConfig) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (mode) {
            ProCamMode.AEB_BRACKET -> {
                listOf(3, 5, 7).forEach { f ->
                    SelectorChip("${f}F", config.aebFrames == f, accentColor) {
                        onUpdateConfig(config.copy(aebFrames = f))
                    }
                }
                listOf(0.7f, 1.0f, 2.0f).forEach { ev ->
                    SelectorChip("±${ev}EV", config.aebEvStep == ev, accentColor) {
                        onUpdateConfig(config.copy(aebEvStep = ev))
                    }
                }
                SelectorChip(
                    if (config.aebAutoFusion) "AUTO FUSION" else "SAVE SET",
                    config.aebAutoFusion,
                    accentColor
                ) {
                    onUpdateConfig(config.copy(aebAutoFusion = !config.aebAutoFusion))
                }
            }
            ProCamMode.LIVE_ND -> {
                listOf(8 to "ND8 (8F)", 16 to "ND16 (16F)", 32 to "ND32 (32F)", 64 to "ND64 (64F)").forEach { (f, lbl) ->
                    SelectorChip(lbl, config.liveNdFrames == f, accentColor) {
                        onUpdateConfig(config.copy(liveNdFrames = f))
                    }
                }
            }
            ProCamMode.LIVE_COMPOSITE -> {
                listOf(500L to "0.5s", 1000L to "1.0s", 2000L to "2.0s").forEach { (ms, lbl) ->
                    SelectorChip(lbl, config.compositeIntervalMs == ms, accentColor) {
                        onUpdateConfig(config.copy(compositeIntervalMs = ms))
                    }
                }
                GlowSensitivity.entries.forEach { g ->
                    SelectorChip("GLOW ${g.label}", config.glowSensitivity == g, accentColor) {
                        onUpdateConfig(config.copy(glowSensitivity = g))
                    }
                }
            }
            ProCamMode.ASTRO_STACK -> {
                listOf(5, 10, 15, 20).forEach { f ->
                    SelectorChip("${f}F", config.astroFrames == f, accentColor) {
                        onUpdateConfig(config.copy(astroFrames = f))
                    }
                }
                listOf(8, 10, 12, 15).forEach { sec ->
                    SelectorChip("${sec}s", config.astroShutterSec == sec, accentColor) {
                        onUpdateConfig(config.copy(astroShutterSec = sec))
                    }
                }
                listOf(800, 1600, 3200).forEach { iso ->
                    SelectorChip("ISO $iso", config.astroIso == iso, accentColor) {
                        onUpdateConfig(config.copy(astroIso = iso))
                    }
                }
                SelectorChip("KEEP RAW/JPG OFF • KEEP", config.astroKeepFrames, accentColor) {
                    onUpdateConfig(config.copy(astroKeepFrames = !config.astroKeepFrames))
                }
            }
            ProCamMode.CROWD_ERASER -> {
                listOf(5, 7, 11).forEach { f ->
                    SelectorChip("${f}F", config.eraserFrames == f, accentColor) {
                        onUpdateConfig(config.copy(eraserFrames = f))
                    }
                }
                listOf(1000L to "1.0s GAP", 2000L to "2.0s GAP", 3000L to "3.0s GAP").forEach { (ms, lbl) ->
                    SelectorChip(lbl, config.eraserGapMs == ms, accentColor) {
                        onUpdateConfig(config.copy(eraserGapMs = ms))
                    }
                }
            }
            ProCamMode.FOCUS_STACK -> {
                if (!focusSupported) {
                    Text(
                        text = "FIXED-FOCUS LENS DETECTED — FOCUS STACK UNAVAILABLE",
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = RedStop
                    )
                } else {
                    listOf(3, 5, 9, 15).forEach { f ->
                        SelectorChip("${f}F", config.focusSlices == f, accentColor) {
                            onUpdateConfig(config.copy(focusSlices = f))
                        }
                    }
                    FocusSpan.entries.forEach { span ->
                        SelectorChip(span.label, config.focusSpan == span, accentColor) {
                            onUpdateConfig(config.copy(focusSpan = span))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accentColor.copy(alpha = 0.22f) else ChipBg)
            .border(
                1.dp,
                if (selected) accentColor else ChipBorder,
                RoundedCornerShape(10.dp)
            )
            .bouncyClick(pressedScale = 0.94f) {
                GrailHaptics.tick(view)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontFamily = GeistMono,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) accentColor else TextMain
        )
    }
}
