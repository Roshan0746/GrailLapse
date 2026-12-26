package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.ui.components.grailAmbientShimmer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cinema Hardware Aperture-Iris Splash Screen (120Hz GPU-accelerated).
 * - Deep OLED #0A0B0D chassis with subtle radial vermilion ambient aura
 * - 6-blade iris + counter-rotating lens barrel focus ticks
 * - Dual opposing Day↔Night horizon arcs
 * - Kinetic letter-spacing lock-in + pulsing REC dot
 * - Seamless scale-out dissolve into Launch Hub (tap anywhere to skip)
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    var started by remember { mutableStateOf(true) }
    var exiting by remember { mutableStateOf(false) }

    val smoothOut = remember { CubicBezierEasing(0.18f, 1f, 0.30f, 1f) }

    val irisScale by animateFloatAsState(
        targetValue = if (exiting) 1.06f else if (started) 1f else 0.88f,
        animationSpec = tween(durationMillis = if (exiting) 140 else 300, easing = smoothOut),
        label = "irisScale"
    )
    val outerRingRotate by animateFloatAsState(
        targetValue = if (started) 0f else -28f,
        animationSpec = tween(durationMillis = 340, easing = smoothOut),
        label = "outerRingRotate"
    )
    val innerIrisRotate by animateFloatAsState(
        targetValue = if (started) 0f else 22f,
        animationSpec = tween(durationMillis = 320, easing = smoothOut),
        label = "innerIrisRotate"
    )
    val arcSweep by animateFloatAsState(
        targetValue = if (started) 156f else 72f,
        animationSpec = tween(durationMillis = 300, easing = smoothOut),
        label = "arcSweep"
    )
    val auraAlpha by animateFloatAsState(
        targetValue = if (exiting) 0f else 1f,
        animationSpec = tween(durationMillis = if (exiting) 120 else 240, easing = FastOutSlowInEasing),
        label = "auraAlpha"
    )
    val wordAlpha by animateFloatAsState(
        targetValue = if (exiting) 0f else 1f,
        animationSpec = tween(durationMillis = if (exiting) 120 else 220, easing = FastOutSlowInEasing),
        label = "wordAlpha"
    )
    val wordShift by animateFloatAsState(
        targetValue = if (exiting) -6f else 0f,
        animationSpec = tween(durationMillis = 220, easing = smoothOut),
        label = "wordShift"
    )
    val trackingProgress by animateFloatAsState(
        targetValue = if (started) 1f else 0.4f,
        animationSpec = tween(durationMillis = 280, easing = smoothOut),
        label = "wordTracking"
    )
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0.25f,
        animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
        label = "bootProgress"
    )
    val screenAlpha by animateFloatAsState(
        targetValue = if (exiting) 0f else 1f,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "screenAlpha"
    )

    LaunchedEffect(Unit) {
        started = true
        delay(340L)
        exiting = true
        delay(130L)
        onFinished()
    }

    val vermilion = Color(0xFFD62218)
    val warmAmber = Color(0xFFF59E0B)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screenAlpha }
            .background(Color(0xFF08080A))
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .clickable { onFinished() },
        contentAlignment = Alignment.Center
    ) {
        // Subtle ambient OLED lens aura
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = auraAlpha }
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        vermilion.copy(alpha = 0.20f),
                        warmAmber.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.62f
                ),
                radius = size.minDimension * 0.62f,
                center = center
            )
            // Hairline horizontal horizon line across the screen
            val lineHalfW = size.width * 0.34f * progress.coerceIn(0f, 1f)
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent),
                    startX = center.x - lineHalfW,
                    endX = center.x + lineHalfW
                ),
                start = Offset(center.x - lineHalfW, center.y - 68.dp.toPx()),
                end = Offset(center.x + lineHalfW, center.y - 68.dp.toPx()),
                strokeWidth = 1.2f
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(142.dp)
                    .graphicsLayer {
                        scaleX = irisScale
                        scaleY = irisScale
                    },
                contentAlignment = Alignment.Center
            ) {
                // Outer counter-rotating lens barrel focus tick ring
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = outerRingRotate }
                ) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val tickR = size.minDimension * 0.485f
                    val ticks = 36
                    for (i in 0 until ticks) {
                        val isMajor = i % 6 == 0
                        val angle = (i * (360f / ticks)) * (PI / 180.0)
                        val inner = if (isMajor) tickR - 9f else tickR - 4.5f
                        val sx = c.x + cos(angle).toFloat() * inner
                        val sy = c.y + sin(angle).toFloat() * inner
                        val ex = c.x + cos(angle).toFloat() * tickR
                        val ey = c.y + sin(angle).toFloat() * tickR
                        drawLine(
                            color = Color.White.copy(alpha = if (isMajor) 0.34f else 0.12f),
                            start = Offset(sx, sy),
                            end = Offset(ex, ey),
                            strokeWidth = if (isMajor) 2f else 1f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Inner precision aperture barrel & blades
                Canvas(
                    modifier = Modifier
                        .size(118.dp)
                        .graphicsLayer { rotationZ = innerIrisRotate }
                ) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.minDimension * 0.44f

                    drawCircle(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF1E2025), Color(0xFF121316))
                        ),
                        radius = outerR,
                        center = c
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = outerR,
                        center = c,
                        style = Stroke(width = 2.2f)
                    )

                    // Dual opposing Day (warm amber) ↔ Night (vermilion) horizon arcs
                    val arcSize = outerR * 1.92f
                    val topLeft = Offset(c.x - arcSize / 2f, c.y - arcSize / 2f)
                    drawArc(
                        color = vermilion,
                        startAngle = 180f,
                        sweepAngle = arcSweep.coerceIn(0f, 360f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 5.5f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = warmAmber.copy(alpha = 0.72f),
                        startAngle = 0f,
                        sweepAngle = (arcSweep * 0.85f).coerceIn(0f, 360f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                    )

                    // 6 precision aperture iris blades
                    repeat(6) { idx ->
                        rotate(degrees = idx * 60f, pivot = c) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.44f),
                                start = Offset(c.x, c.y - outerR * 0.68f),
                                end = Offset(c.x + outerR * 0.42f, c.y - outerR * 0.24f),
                                strokeWidth = 2.4f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Matte vermilion shutter core + dark recess ring
                    drawCircle(color = vermilion.copy(alpha = 0.25f), radius = outerR * 0.30f, center = c)
                    drawCircle(color = vermilion, radius = outerR * 0.22f, center = c)
                    drawCircle(color = Color(0xFF0A0B0D), radius = outerR * 0.085f, center = c)
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = wordAlpha
                    translationY = wordShift
                }
            ) {
                val letterSpacingSp = (4.8f * (1f - trackingProgress) - 0.5f * trackingProgress).sp
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(vermilion)
                    )
                    Text(
                        text = "GrailLapse",
                        color = Color(0xFFF5F5F7),
                        fontSize = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = letterSpacingSp
                    )
                }
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = "PRO HOLY GRAIL TIMELAPSE STUDIO",
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.8.sp,
                    color = Color(0xFF838892)
                )
            }

            Spacer(modifier = Modifier.height(30.dp))

            Box(
                modifier = Modifier
                    .width(136.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF1E2025))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(vermilion, warmAmber)
                            )
                        )
                        .grailAmbientShimmer(enabled = true, tint = Color.White, alpha = 0.25f, durationMs = 900)
                )
            }
        }
    }
}
