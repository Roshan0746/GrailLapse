package com.roshan.graillapse.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Machined Hardware Physics System for GrailLapse (v5.6.0).
 * 3 unified damped spring profiles tuned for 120Hz OLED displays using GPU-only graphicsLayer transforms.
 */
object GrailPhysics {
    fun <T> snapSpring() = spring<T>(
        dampingRatio = 0.72f,
        stiffness = 580f
    )

    fun <T> weightedSpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = 360f
    )

    fun <T> detentSpring() = spring<T>(
        dampingRatio = 0.62f,
        stiffness = 700f
    )

    fun floatFillSpring() = spring<Float>(
        dampingRatio = 0.86f,
        stiffness = 420f
    )

    fun dpSlideSpring() = spring<Dp>(
        dampingRatio = 0.74f,
        stiffness = 520f
    )

    val subtleSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
}

/**
 * Odometer-style vertical spring roll for tabular numbers (frame counters, shutter, ISO, countdowns).
 */
@Composable
fun OdometerText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            (slideInVertically(animationSpec = GrailPhysics.snapSpring()) { height -> height / 3 } +
                fadeIn(tween(110))) togetherWith
                (slideOutVertically(animationSpec = GrailPhysics.snapSpring()) { height -> -height / 3 } +
                    fadeOut(tween(90)))
        },
        label = "odometerRoll"
    ) { value ->
        Text(
            text = value,
            style = style.copy(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

/**
 * Spring-smoothed liquid fill progress bar (GPU scaleX, zero layout thrash) with living shimmer sheen.
 */
@Composable
fun PhysicsProgressBar(
    fraction: Float,
    color: Color,
    trackColor: Color,
    height: Dp = 6.dp,
    modifier: Modifier = Modifier
) {
    val smoothFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = GrailPhysics.floatFillSpring(),
        label = "liquidFill"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(smoothFraction.coerceIn(0.01f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(color)
                .grailAmbientShimmer(enabled = smoothFraction > 0.02f && smoothFraction < 0.995f, tint = Color.White, alpha = 0.25f, durationMs = 1500)
        )
    }
}

/**
 * Tactile squish-and-stretch hardware toggle switch replacing flat Material Switch.
 */
@Composable
fun PhysicsSwitch(
    checked: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current

    val trackColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color(0xFF2B2D32),
        animationSpec = tween(160),
        label = "swTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = GrailPhysics.dpSlideSpring(),
        label = "swOffset"
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isPressed) 24.dp else 18.dp,
        animationSpec = GrailPhysics.dpSlideSpring(),
        label = "swStretch"
    )

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .width(44.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor)
            .border(1.dp, Color.White.copy(alpha = if (checked) 0.22f else 0.10f), RoundedCornerShape(999.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null
            ) {
                if (hapticsEnabled) GrailHaptics.tap(view)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val safeOffset = if (checked && isPressed) 16.dp else thumbOffset
        Box(
            modifier = Modifier
                .offset(x = safeOffset)
                .width(thumbWidth)
                .height(18.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (checked) Color.White else Color(0xFF9CA3AF))
        )
    }
}

/**
 * Liquid sliding segmented tabs with spring-interpolated active pill.
 */
@Composable
fun <T> SpringSegmentedTabs(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    dotColorFor: (T) -> Color,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .grailSpecularCard(cornerRadius = 999.dp, surfaceColor = Color(0xFF17181B), topBorderAlpha = 0.14f)
            .padding(4.dp)
    ) {
        val slotWidth = maxWidth / items.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = slotWidth * selectedIndex,
            animationSpec = GrailPhysics.dpSlideSpring(),
            label = "tabSlide"
        )

        // Sliding liquid pill background
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(slotWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF2B2D32))
                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSelected) {
                                if (hapticsEnabled) GrailHaptics.tap(view)
                                onSelect(item)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSelected) {
                            PulseDot(color = dotColorFor(item), active = true, size = 6.dp)
                        }
                        Text(
                            text = labelFor(item),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            letterSpacing = 0.6.sp,
                            color = if (isSelected) Color(0xFFF5F5F7) else Color(0xFF838892)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Gentle GPU-only breathing status indicator dot (REC / TACK SHARP / LIVE).
 */
@Composable
fun PulseDot(
    color: Color,
    active: Boolean,
    size: Dp = 7.dp,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "pulseDot")
    val pulse by inf.animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { alpha = if (active) pulse else 1f }
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Weighted card press depression modifier for Hub deck cards.
 */
fun Modifier.weightedCardClick(
    onClick: () -> Unit
): Modifier = bouncyClick(
    pressedScale = 0.968f,
    haptic = true,
    onClick = onClick
)
