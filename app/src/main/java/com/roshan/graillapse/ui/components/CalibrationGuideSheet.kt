package com.roshan.graillapse.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CgChassis = Color(0xEE0E0F11)
private val CgWell = Color(0xFF17181B)
private val CgBorder = Color(0x24FFFFFF)
private val CgText = Color(0xFFF5F5F7)
private val CgMuted = Color(0xFF838892)
private val CgAmber = Color(0xFFFF9F0A)
private val CgGreen = Color(0xFF22C55E)
private val CgRed = Color(0xFFEF4444)
private val CgSky = Color(0xFF38BDF8)

private enum class AlignTargetPreview(val label: String, val color: Color) {
    SUN("SUN", CgAmber),
    MOON("MOON", Color(0xFFD1D5DB)),
    POLARIS("POLARIS", CgSky)
}

/**
 * Silky 120Hz 3-step Compose Canvas Animated Sky AR Calibration Guide (zero GIF/Lottie).
 */
@Composable
fun CalibrationGuideSheet(
    onOpenSkyAr: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var step by remember { mutableIntStateOf(0) }
    var autoLoop by remember { mutableStateOf(true) }
    var alignTarget by remember { mutableStateOf(AlignTargetPreview.SUN) }

    val inf = rememberInfiniteTransition(label = "calGuideLoop")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "calPhase"
    )
    val effectivePhase = if (autoLoop) phase else 0.78f

    LaunchedEffect(autoLoop, step) {
        if (!autoLoop) return@LaunchedEffect
        delay(3400L)
        step = (step + 1) % 3
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .grailSpecularCard(cornerRadius = 24.dp, surfaceColor = CgChassis, topBorderAlpha = 0.24f)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GuideHeaderRow(
            autoLoop = autoLoop,
            onToggleLoop = {
                GrailHaptics.tick(view)
                autoLoop = !autoLoop
            },
            onClose = {
                GrailHaptics.tick(view)
                onClose()
            }
        )

        GuideStepPillsRow(
            currentStep = step,
            onSelectStep = {
                GrailHaptics.tick(view)
                step = it
            }
        )

        when (step) {
            0 -> Figure8CanvasCard(phase = effectivePhase)
            1 -> AlignSkyCanvasCard(
                phase = effectivePhase,
                target = alignTarget,
                onSelectTarget = {
                    GrailHaptics.tick(view)
                    alignTarget = it
                }
            )
            else -> TripodGyroHoldCanvasCard(phase = effectivePhase)
        }

        PhysicsProgressBar(
            fraction = (step + 1) / 3f,
            color = CgSky,
            trackColor = Color.White.copy(alpha = 0.12f),
            height = 4.dp,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(CgWell)
                    .border(1.dp, CgBorder, RoundedCornerShape(12.dp))
                    .bouncyClick(pressedScale = 0.94f) {
                        GrailHaptics.tick(view)
                        step = (step + 1) % 3
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NEXT",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = CgText
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CgGreen)
                    .bouncyClick(pressedScale = 0.96f) {
                        GrailHaptics.confirm(view)
                        onOpenSkyAr()
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "GOT IT • OPEN SKY AR",
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = Color.Black
                )
            }
        }
    }
}

@Composable
private fun GuideHeaderRow(
    autoLoop: Boolean,
    onToggleLoop: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "SKY AR CALIBRATION GUIDE",
                fontFamily = GeistSans,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = CgText
            )
            Text(
                text = "60/120HZ LIVE VECTOR ANIMATION",
                fontFamily = GeistMono,
                fontSize = 9.5.sp,
                color = CgMuted
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (autoLoop) CgSky.copy(alpha = 0.2f) else CgWell)
                    .border(1.dp, if (autoLoop) CgSky else CgBorder, RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onToggleLoop)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (autoLoop) "AUTO LOOP" else "PAUSED",
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoLoop) CgSky else CgMuted
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(CgWell)
                    .border(1.dp, CgBorder, CircleShape)
                    .bouncyClick(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = CgText, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun GuideStepPillsRow(currentStep: Int, onSelectStep: (Int) -> Unit) {
    val titles = listOf("01 FIGURE-8", "02 ALIGN SKY", "03 GYRO HOLD")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        titles.forEachIndexed { idx, lbl ->
            val sel = idx == currentStep
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) Color(0xFF2B2D32) else CgWell)
                    .border(1.dp, if (sel) Color.White.copy(alpha = 0.3f) else CgBorder, RoundedCornerShape(10.dp))
                    .bouncyClick(pressedScale = 0.94f) { onSelectStep(idx) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lbl,
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sel) CgText else CgMuted
                )
            }
        }
    }
}

@Composable
private fun Figure8CanvasCard(phase: Float) {
    val uT = (92f - phase * 50f).toInt().coerceIn(42, 92)
    val healthy = uT <= 58
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CgWell)
            .border(1.dp, CgBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(138.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val rx = size.width * 0.28f
            val ry = size.height * 0.28f

            val path = Path()
            for (i in 0..90) {
                val t = (i / 90f) * (2f * PI.toFloat())
                val denom = 1f + sin(t) * sin(t)
                val x = cx + (rx * cos(t)) / denom
                val y = cy + (ry * sin(t) * cos(t) * 1.45f) / denom
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = (if (healthy) CgGreen else CgAmber).copy(alpha = 0.35f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                color = if (healthy) CgGreen else CgAmber,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            val tNow = phase * 2f * PI.toFloat()
            val dNow = 1f + sin(tNow) * sin(tNow)
            val px = cx + (rx * cos(tNow)) / dNow
            val py = cy + (ry * sin(tNow) * cos(tNow) * 1.45f) / dNow
            val tiltDeg = 28f * sin(tNow)

            rotate(tiltDeg, pivot = Offset(px, py)) {
                drawRoundRect(
                    color = Color(0xFF0E0F11),
                    topLeft = Offset(px - 14.dp.toPx(), py - 24.dp.toPx()),
                    size = Size(28.dp.toPx(), 48.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(px - 14.dp.toPx(), py - 24.dp.toPx()),
                    size = Size(28.dp.toPx(), 48.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Wave phone in a figure-8 away from steel.",
                fontFamily = GeistSans,
                fontSize = 11.5.sp,
                color = CgMuted
            )
            Text(
                text = if (healthy) "$uT µT NORMAL ✓" else "$uT µT INTERFERENCE",
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (healthy) CgGreen else CgRed,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun AlignSkyCanvasCard(
    phase: Float,
    target: AlignTargetPreview,
    onSelectTarget: (AlignTargetPreview) -> Unit
) {
    val locked = phase >= 0.72f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CgWell)
            .border(1.dp, CgBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AlignTargetPreview.entries.forEach { t ->
                val sel = t == target
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) t.color.copy(alpha = 0.22f) else CgChassis)
                        .border(1.dp, if (sel) t.color else CgBorder, RoundedCornerShape(8.dp))
                        .bouncyClick { onSelectTarget(t) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = t.label,
                        fontFamily = GeistMono,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) t.color else CgMuted
                    )
                }
            }
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(112.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val reticleColor = if (locked) CgGreen else CgAmber
            val r = 22.dp.toPx()

            drawCircle(color = reticleColor, radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
            drawLine(reticleColor, Offset(cx - r * 1.4f, cy), Offset(cx + r * 1.4f, cy), 1.5.dp.toPx())
            drawLine(reticleColor, Offset(cx, cy - r * 1.4f), Offset(cx, cy + r * 1.4f), 1.5.dp.toPx())

            val prog = (phase / 0.72f).coerceIn(0f, 1f)
            val objX = cx - (1f - prog) * size.width * 0.30f
            val objY = cy - (1f - prog) * size.height * 0.22f
            drawCircle(color = target.color.copy(alpha = 0.28f), radius = 16.dp.toPx(), center = Offset(objX, objY))
            drawCircle(color = target.color, radius = 9.dp.toPx(), center = Offset(objX, objY))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Center ${target.label} inside reticle & tap LOCK.",
                fontFamily = GeistSans,
                fontSize = 11.5.sp,
                color = CgMuted
            )
            Text(
                text = if (locked) "LOCKED <1° ✓" else "ALIGNING…",
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (locked) CgGreen else CgAmber
            )
        }
    }
}

@Composable
private fun TripodGyroHoldCanvasCard(phase: Float) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CgWell)
            .border(1.dp, CgBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(138.dp)) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.44f

            // Red magnetic interference arcs deflected outward from tripod head
            val waveR = 32.dp.toPx() + phase * 36.dp.toPx()
            drawCircle(
                color = CgRed.copy(alpha = (1f - phase) * 0.65f),
                radius = waveR,
                center = Offset(cx, cy + 28.dp.toPx()),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )
            )

            // Steady green GYRO HOLD spinning arc around phone
            drawCircle(
                color = CgGreen.copy(alpha = 0.25f),
                radius = 34.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(2.dp.toPx())
            )
            drawArc(
                color = CgGreen,
                startAngle = phase * 360f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(cx - 34.dp.toPx(), cy - 34.dp.toPx()),
                size = Size(68.dp.toPx(), 68.dp.toPx()),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Tripod legs
            drawLine(CgMuted, Offset(cx, cy + 18.dp.toPx()), Offset(cx - 26.dp.toPx(), cy + 54.dp.toPx()), 2.5.dp.toPx())
            drawLine(CgMuted, Offset(cx, cy + 18.dp.toPx()), Offset(cx + 26.dp.toPx(), cy + 54.dp.toPx()), 2.5.dp.toPx())
            drawLine(CgMuted, Offset(cx, cy + 18.dp.toPx()), Offset(cx, cy + 56.dp.toPx()), 2.dp.toPx())

            // Mounted phone outline
            drawRoundRect(
                color = Color(0xFF0E0F11),
                topLeft = Offset(cx - 12.dp.toPx(), cy - 20.dp.toPx()),
                size = Size(24.dp.toPx(), 40.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx())
            )
            drawRoundRect(
                color = CgGreen,
                topLeft = Offset(cx - 12.dp.toPx(), cy - 20.dp.toPx()),
                size = Size(24.dp.toPx(), 40.dp.toPx()),
                cornerRadius = CornerRadius(5.dp.toPx()),
                style = Stroke(2.dp.toPx())
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Gyro Hold ignores metal tripod distortion.",
                fontFamily = GeistSans,
                fontSize = 11.5.sp,
                color = CgMuted
            )
            Text(
                text = "GYRO HOLD ACTIVE ✓",
                fontFamily = GeistMono,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = CgGreen
            )
        }
    }
}
