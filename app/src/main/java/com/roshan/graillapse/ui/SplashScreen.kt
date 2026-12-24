package com.roshan.graillapse.ui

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Fast 900ms Pro Aperture-Iris Splash Screen:
 * - Rotating 4-blade aperture iris + sweeping celestial horizon arc
 * - Smooth wordmark rise & fade-in
 * - Tap anywhere to skip immediately to Launch Hub
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    var started by remember { mutableStateOf(false) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    val irisScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.65f,
        animationSpec = tween(durationMillis = 620, easing = smoothOut),
        label = "irisScale"
    )
    val irisRotate by animateFloatAsState(
        targetValue = if (started) 0f else -55f,
        animationSpec = tween(durationMillis = 680, easing = smoothOut),
        label = "irisRotate"
    )
    val arcSweep by animateFloatAsState(
        targetValue = if (started) 180f else 0f,
        animationSpec = tween(durationMillis = 700, easing = smoothOut),
        label = "arcSweep"
    )
    val wordAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 520, delayMillis = 120, easing = FastOutSlowInEasing),
        label = "wordAlpha"
    )
    val wordShift by animateFloatAsState(
        targetValue = if (started) 0f else 22f,
        animationSpec = tween(durationMillis = 520, delayMillis = 120, easing = smoothOut),
        label = "wordShift"
    )
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 860, easing = FastOutSlowInEasing),
        label = "bootProgress"
    )

    LaunchedEffect(Unit) {
        started = true
        delay(900L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF24120D), Color(0xFF08080B), Color(0xFF030304)),
                    radius = 900f
                )
            )
            .clickable { onFinished() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(124.dp)
                    .graphicsLayer {
                        scaleX = irisScale
                        scaleY = irisScale
                        rotationZ = irisRotate
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val outerR = size.minDimension * 0.44f

                    // Ambient glow halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x38FF4D1A), Color.Transparent),
                            center = c,
                            radius = outerR * 1.35f
                        ),
                        radius = outerR * 1.35f,
                        center = c
                    )

                    // Outer ring
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = outerR,
                        center = c,
                        style = Stroke(width = 3f)
                    )

                    // Sweeping celestial horizon arc
                    val arcSize = outerR * 1.92f
                    drawArc(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFF7A1A), Color(0xFFFF4D1A), Color(0xFF38BDF8))
                        ),
                        startAngle = 180f,
                        sweepAngle = arcSweep,
                        useCenter = false,
                        topLeft = Offset(c.x - arcSize / 2f, c.y - arcSize / 2f),
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 9f, cap = StrokeCap.Round)
                    )

                    // 4 crisp aperture blades
                    repeat(4) { idx ->
                        rotate(degrees = idx * 90f, pivot = c) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.52f),
                                start = Offset(c.x, c.y - outerR * 0.68f),
                                end = Offset(c.x + outerR * 0.48f, c.y - outerR * 0.24f),
                                strokeWidth = 3.5f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Center shutter core
                    drawCircle(color = Color(0xFFFF4D1A), radius = outerR * 0.22f, center = c)
                    drawCircle(color = Color(0xFF08080B), radius = outerR * 0.09f, center = c)

                    // Zenith star accent
                    drawCircle(
                        color = Color(0xFFF59E0B),
                        radius = 6f,
                        center = Offset(c.x, c.y - outerR * 0.80f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "GRAILLAPSE",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 26.sp,
                letterSpacing = 6.sp,
                color = Color.White,
                modifier = Modifier.graphicsLayer {
                    alpha = wordAlpha
                    translationY = wordShift
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "HOLY GRAIL • 60 FPS • PRO",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 2.6.sp,
                color = Color(0xFF9CA3AF),
                modifier = Modifier.graphicsLayer { alpha = wordAlpha }
            )

            Spacer(modifier = Modifier.height(30.dp))

            Box(
                modifier = Modifier
                    .width(148.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFF4D1A), Color(0xFFF59E0B), Color(0xFF38BDF8))
                            )
                        )
                )
            }
        }
    }
}
