package com.roshan.graillapse.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Staggered spring entrance animation for cards, decks, and rows.
 * Gives screens a tactile, hardware-calibrated settling motion at 120Hz.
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
 * 3-Layer Matte Hardware Bevel: translucent elevated surface with
 * crisp top-edge specular highlight gradient for Leica/Apple Pro depth.
 */
fun Modifier.grailSpecularCard(
    cornerRadius: Dp = 24.dp,
    surfaceColor: Color = Color(0xE014161A),
    topBorderAlpha: Float = 0.16f,
    bottomBorderAlpha: Float = 0.04f
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(surfaceColor)
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = topBorderAlpha),
                Color.White.copy(alpha = bottomBorderAlpha)
            )
        ),
        shape = RoundedCornerShape(cornerRadius)
    )

/**
 * Center-bright, edge-faded hairline divider for clean visual separation.
 */
@Composable
fun GrailHairlineDivider(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    alpha: Float = 0.14f
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(0.8.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        color.copy(alpha = alpha),
                        Color.Transparent
                    )
                )
            )
    )
}

/**
 * Smooth vertical rolling odometer text for live frame counters,
 * shutter speeds, ISO values, and telemetry readouts.
 */
@Composable
fun RollingNumberText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(tween(180, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(160))) togetherWith
                (slideOutVertically(tween(140, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(120)))
        },
        modifier = modifier,
        label = "rollingNumber"
    ) { value ->
        Text(text = value, style = style)
    }
}

/**
 * Hardware-calibrated haptic feedback helpers for dials, toggles, and shutter actions.
 */
object GrailHaptics {
    private fun vibrator(context: Context): Vibrator? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    private fun pulse(view: View, predefinedEffect: Int, fallbackMs: Long, fallbackAmp: Int, viewFlag: Int) {
        val vib = vibrator(view.context)
        if (vib != null && vib.hasVibrator()) {
            val handled = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vib.vibrate(VibrationEffect.createPredefined(predefinedEffect))
                } else {
                    vib.vibrate(VibrationEffect.createOneShot(fallbackMs, fallbackAmp))
                }
                true
            }.getOrDefault(false)
            if (handled) return
        }
        view.performHapticFeedback(viewFlag, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
    }

    fun tick(view: View) {
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_TICK else 0
        pulse(view, effect, fallbackMs = 12L, fallbackAmp = 85, viewFlag = HapticFeedbackConstants.CLOCK_TICK)
    }

    fun tap(view: View) {
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_CLICK else 0
        pulse(view, effect, fallbackMs = 18L, fallbackAmp = 140, viewFlag = HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun confirm(view: View) {
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.EFFECT_HEAVY_CLICK else 0
        pulse(view, effect, fallbackMs = 32L, fallbackAmp = 220, viewFlag = HapticFeedbackConstants.LONG_PRESS)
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
