package com.roshan.graillapse.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

/**
 * Staggered spring entrance animation for cards, decks, and rows.
 * Gives screens a tactile, hardware-calibrated settling motion.
 */
fun Modifier.grailStaggeredEntrance(
    index: Int,
    delayStepMs: Long = 45L,
    offsetY: Float = 26f
): Modifier = composed {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (index > 0) delay(index * delayStepMs)
        visible = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "staggerAlpha_$index"
    )
    val transY by animateFloatAsState(
        targetValue = if (visible) 0f else offsetY,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "staggerY_$index"
    )
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.965f,
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "staggerScale_$index"
    )
    this.graphicsLayer {
        this.alpha = alpha
        this.translationY = transY
        this.scaleX = scale
        this.scaleY = scale
    }
}

/**
 * Subtle living sheen sweep across hero cinema surfaces or active rendering bars.
 */
fun Modifier.grailAmbientShimmer(
    enabled: Boolean = true,
    tint: Color = Color.White,
    alpha: Float = 0.06f,
    durationMs: Int = 2600
): Modifier = composed {
    if (!enabled) return@composed this
    val transition = rememberInfiniteTransition(label = "ambientShimmer")
    val progress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )
    this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        val startX = w * (progress - 0.35f)
        val endX = w * (progress + 0.35f)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, tint.copy(alpha = alpha), Color.Transparent),
                start = Offset(startX, 0f),
                end = Offset(endX, h)
            )
        )
    }
}

/**
 * Smooth breathing alpha pulse for live recording / queue indicators.
 */
@Composable
fun rememberGrailPulseAlpha(
    minAlpha: Float = 0.42f,
    maxAlpha: Float = 1f,
    durationMs: Int = 1100
): Float {
    val transition = rememberInfiniteTransition(label = "grailPulse")
    val pulse by transition.animateFloat(
        initialValue = minAlpha,
        targetValue = maxAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    return pulse
}
