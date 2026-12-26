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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Global toggle controlling hardware vibration/haptic detents across all dials, pills, sliders, and shutters.
 */
val LocalHapticsEnabled = compositionLocalOf { true }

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
 * Rich multi-stop Frosted Glass surface for floating HUD pills, drawers, and modal overlays.
 * Uses vertical luminance sheen + specular glass border so elements feel suspended over the scene.
 */
fun Modifier.grailFrostedGlass(
    cornerRadius: Dp = 22.dp,
    topColor: Color = Color(0xD81B1D23),
    bottomColor: Color = Color(0xEC0D0E12),
    topBorderAlpha: Float = 0.24f,
    bottomBorderAlpha: Float = 0.06f
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(
        Brush.verticalGradient(
            colors = listOf(topColor, bottomColor)
        )
    )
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
 * Floating frosted glass chrome (zero-dependency Apache 2.0 pattern inspired by chrisbanes/haze).
 * Designed ONLY for fixed floating bars, pills, and HUD docks — never inside scrolling LazyColumn items.
 * Pairs with [grailNativeBackdropBlur] on the static backdrop layer behind floating chrome on API 31+.
 */
fun Modifier.grailGlassChrome(
    cornerRadius: Dp = 20.dp,
    tintColor: Color = Color(0xCC14161B),
    borderAccent: Color = Color.White,
    borderTopAlpha: Float = 0.22f,
    borderBottomAlpha: Float = 0.06f
): Modifier = this
    .clip(RoundedCornerShape(cornerRadius))
    .background(
        Brush.verticalGradient(
            colors = listOf(
                tintColor.copy(alpha = (tintColor.alpha + 0.06f).coerceAtMost(0.94f)),
                Color(0xD80A0B0F)
            )
        )
    )
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                borderAccent.copy(alpha = borderTopAlpha),
                borderAccent.copy(alpha = borderBottomAlpha)
            )
        ),
        shape = RoundedCornerShape(cornerRadius)
    )

/**
 * Applies native Android 12+ (API 31+) hardware RenderEffect blur to a static backdrop surface
 * behind fixed chrome or modals, falling back cleanly to no-op on API < 31.
 */
fun Modifier.grailNativeBackdropBlur(
    enabled: Boolean,
    radiusPx: Float = 26f
): Modifier = if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    this.graphicsLayer {
        renderEffect = android.graphics.RenderEffect.createBlurEffect(
            radiusPx,
            radiusPx,
            android.graphics.Shader.TileMode.CLAMP
        ).asComposeRenderEffect()
    }
} else {
    this
}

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
 * Rich 120Hz Custom Cinema Slider:
 * - Zero-stutter local drag tracking + spring-interpolated thumb expand & glowing aura
 * - Recessed dark hardware track with luminous active gradient fill
 * - Center zero-detent tick automatically drawn for bipolar ranges (e.g. -1.5..+1.5 EV)
 * - Crisp hardware VibratorManager haptic ticks along steps
 */
@Composable
fun GrailCinemaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    accentColor: Color = Color(0xFF38BDF8),
    hapticDetents: Int = 24,
    modifier: Modifier = Modifier
) {
    val safeMin = valueRange.start
    val safeMax = valueRange.endInclusive.coerceAtLeast(safeMin + 0.0001f)
    val span = safeMax - safeMin
    val clampedExternal = value.coerceIn(safeMin, safeMax)

    var isDragging by remember { mutableStateOf(false) }
    var localFraction by remember(safeMin, safeMax) {
        mutableFloatStateOf(((clampedExternal - safeMin) / span).coerceIn(0f, 1f))
    }
    var widthPx by remember { mutableFloatStateOf(1f) }
    var lastBucket by remember { mutableIntStateOf(-1) }

    LaunchedEffect(clampedExternal, isDragging) {
        if (!isDragging) {
            localFraction = ((clampedExternal - safeMin) / span).coerceIn(0f, 1f)
        }
    }

    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.30f else 1f,
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f),
        label = "sliderThumbScale"
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isDragging) 0.30f else 0.12f,
        animationSpec = tween(180),
        label = "sliderHaloAlpha"
    )
    val smoothFraction by animateFloatAsState(
        targetValue = localFraction,
        animationSpec = if (isDragging) spring(stiffness = 1400f) else GrailPhysics.floatFillSpring(),
        label = "sliderFrac"
    )

    val hasZeroTick = safeMin < 0f && safeMax > 0f
    val zeroFrac = if (hasZeroTick) (-safeMin / span).coerceIn(0.05f, 0.95f) else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { sz ->
                widthPx = sz.width.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(safeMin, safeMax, hapticDetents) {
                detectTapGestures { tapOffset ->
                    val pad = 12.dp.toPx()
                    val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
                    val frac = ((tapOffset.x - pad) / usable).coerceIn(0f, 1f)
                    localFraction = frac
                    if (latestHapticsEnabled) GrailHaptics.tick(view)
                    latestOnChange(safeMin + frac * span)
                }
            }
            .pointerInput(safeMin, safeMax, hapticDetents) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        isDragging = true
                        val pad = 12.dp.toPx()
                        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
                        val frac = ((startOffset.x - pad) / usable).coerceIn(0f, 1f)
                        localFraction = frac
                        lastBucket = (frac * hapticDetents).roundToInt()
                        if (latestHapticsEnabled) GrailHaptics.tick(view)
                        latestOnChange(safeMin + frac * span)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val pad = 12.dp.toPx()
                        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
                        val frac = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        localFraction = frac
                        val bucket = (frac * hapticDetents).roundToInt()
                        if (bucket != lastBucket) {
                            lastBucket = bucket
                            if (latestHapticsEnabled) GrailHaptics.tick(view)
                        }
                        latestOnChange(safeMin + frac * span)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val pad = 12.dp.toPx()
            val trackW = (size.width - pad * 2f).coerceAtLeast(1f)
            val cy = size.height * 0.5f
            val trackH = 6.dp.toPx()
            val trackTop = cy - trackH * 0.5f

            // Recessed matte track
            drawRoundRect(
                color = Color(0xFF1F2228),
                topLeft = Offset(pad, trackTop),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            )
            // Subtle inner top shadow/border
            drawRoundRect(
                color = Color.White.copy(alpha = 0.08f),
                topLeft = Offset(pad, trackTop),
                size = Size(trackW, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f)
            )

            val thumbX = pad + smoothFraction * trackW

            // Active glowing gradient fill (from zero mark if bipolar, else from left)
            val fillStartX = if (hasZeroTick) pad + zeroFrac * trackW else pad
            val segLeft = minOf(fillStartX, thumbX)
            val segWidth = kotlin.math.abs(thumbX - fillStartX).coerceAtLeast(1f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.55f), accentColor),
                    startX = segLeft,
                    endX = segLeft + segWidth
                ),
                topLeft = Offset(segLeft, trackTop),
                size = Size(segWidth, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            )

            // Zero center tick if bipolar
            if (hasZeroTick) {
                val zx = pad + zeroFrac * trackW
                drawLine(
                    color = Color.White.copy(alpha = 0.45f),
                    start = Offset(zx, cy - 8.dp.toPx()),
                    end = Offset(zx, cy + 8.dp.toPx()),
                    strokeWidth = 1.6f
                )
            }

            // Outer ambient touch halo
            val baseThumbR = 8.dp.toPx()
            drawCircle(
                color = accentColor.copy(alpha = haloAlpha),
                radius = baseThumbR * thumbScale * 1.65f,
                center = Offset(thumbX, cy)
            )

            // Machined metallic hardware thumb
            drawCircle(
                color = Color.White,
                radius = baseThumbR * thumbScale,
                center = Offset(thumbX, cy)
            )
            // Center precision accent core
            drawCircle(
                color = accentColor,
                radius = (baseThumbR * 0.40f) * thumbScale,
                center = Offset(thumbX, cy)
            )
        }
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
