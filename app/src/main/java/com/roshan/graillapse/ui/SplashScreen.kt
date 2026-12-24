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
 * Fast 900ms Matte Hardware Aperture-Iris Splash Screen:
 * - Matte obsidian #0E0F11 chassis with crisp hairline aperture iris + flat matte vermilion core
 * - Smooth wordmark rise & fade-in
 * - Tap anywhere to skip immediately to Launch Hub
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    var started by remember { mutableStateOf(false) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    val irisScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.72f,
        animationSpec = tween(durationMillis = 580, easing = smoothOut),
        label = "irisScale"
    )
    val irisRotate by animateFloatAsState(
        targetValue = if (started) 0f else -45f,
        animationSpec = tween(durationMillis = 640, easing = smoothOut),
        label = "irisRotate"
    )
    val arcSweep by animateFloatAsState(
        targetValue = if (started) 180f else 0f,
        animationSpec = tween(durationMillis = 660, easing = smoothOut),
        label = "arcSweep"
    )
    val wordAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 500, delayMillis = 110, easing = FastOutSlowInEasing),
        label = "wordAlpha"
    )
    val wordShift by animateFloatAsState(
        targetValue = if (started) 0f else 18f,
        animationSpec = tween(durationMillis = 500, delayMillis = 110, easing = smoothOut),
        label = "wordShift"
    )
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 840, easing = FastOutSlowInEasing),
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
            .background(Color(0xFF0E0F11))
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
                    .size(118.dp)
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

                    // Matte recessed lens barrel well
                    drawCircle(
                        color = Color(0xFF17181B),
                        radius = outerR,
                        center = c
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = outerR,
                        center = c,
                        style = Stroke(width = 2.5f)
                    )

                    // Precision flat matte vermilion horizon arc
                    val arcSize = outerR * 1.92f
                    drawArc(
                        color = Color(0xFFD62218),
                        startAngle = 180f,
                        sweepAngle = arcSweep.coerceIn(0f, 360f),
                        useCenter = false,
                        topLeft = Offset(c.x - arcSize / 2f, c.y - arcSize / 2f),
                        size = Size(arcSize, arcSize),
                        style = Stroke(width = 6.5f, cap = StrokeCap.Round)
                    )

                    // 4 precision aperture blades
                    repeat(4) { idx ->
                        rotate(degrees = idx * 90f, pivot = c) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.42f),
                                start = Offset(c.x, c.y - outerR * 0.66f),
                                end = Offset(c.x + outerR * 0.46f, c.y - outerR * 0.22f),
                                strokeWidth = 3f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Flat matte vermilion shutter core + dark recess dot
                    drawCircle(color = Color(0xFFD62218), radius = outerR * 0.24f, center = c)
                    drawCircle(color = Color(0xFF0E0F11), radius = outerR * 0.09f, center = c)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = wordAlpha
                    translationY = wordShift
                }
            ) {
                Text(
                    text = "GrailLapse",
                    color = Color(0xFFF5F5F7),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "MATTE HARDWARE TIMELAPSE ENGINE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.6.sp,
                    color = Color(0xFF838892)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF23252A))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFD62218))
                )
            }
        }
    }
}
