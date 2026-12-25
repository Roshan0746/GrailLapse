package com.roshan.graillapse.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Butter-smooth horizontal scrub ruler:
 * - Zero gesture restarts while dragging (rememberUpdatedState keeps drag alive across every step!)
 * - Tall 44dp row with includeFontPadding = false so values are NEVER clipped
 * - Clean top & bottom accent ticks (never overlaps center text)
 * - Smooth fade-out of inactive rows during Solo Focus scrubbing
 */
@Composable
fun SoloScrubRuler(
    label: String,
    values: List<String>,
    selectedIndex: Int,
    accentColor: Color,
    isSoloActive: Boolean,
    dimOthers: Boolean,
    onIndexChange: (Int) -> Unit,
    onScrubStateChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (values.isEmpty()) return
    val clampedIndex = selectedIndex.coerceIn(0, values.lastIndex)
    val latestIndex by rememberUpdatedState(clampedIndex)
    val latestOnChange by rememberUpdatedState(onIndexChange)
    val latestOnScrub by rememberUpdatedState(onScrubStateChanged)
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    var dragAccumPx by remember { mutableFloatStateOf(0f) }
    val stepPx = 42f

    val targetAlpha = if (dimOthers && !isSoloActive) 0f else 1f
    val rowAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(140),
        label = "rulerAlpha"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .alpha(rowAlpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left label & value (generous height, zero vertical clipping!)
        Column(
            modifier = Modifier
                .width(66.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.5.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = Color.White.copy(alpha = 0.58f),
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1
            )
            Text(
                text = values[clampedIndex],
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (isSoloActive) 14.sp else 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        // Right continuous drag ruler (keyed ONLY on values.size -> 120fps silky smooth!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSoloActive) Color(0x73000000) else Color(0x47000000))
                .pointerInput(values.size) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragAccumPx = 0f
                            latestOnScrub(true)
                        },
                        onDragEnd = {
                            dragAccumPx = 0f
                            latestOnScrub(false)
                        },
                        onDragCancel = {
                            dragAccumPx = 0f
                            latestOnScrub(false)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumPx -= dragAmount
                            val deltaSteps = (dragAccumPx / stepPx).toInt()
                            if (deltaSteps != 0) {
                                val next = (latestIndex + deltaSteps).coerceIn(0, values.lastIndex)
                                if (next != latestIndex) {
                                    if (latestHapticsEnabled) GrailHaptics.tick(view)
                                    latestOnChange(next)
                                }
                                dragAccumPx -= deltaSteps * stepPx
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Subtle continuous horizontal follow while dragging between steps
            val visualShiftPx = (-dragAccumPx * 0.45f).coerceIn(-18f, 18f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = visualShiftPx },
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (offset in -2..2) {
                    val idx = clampedIndex + offset
                    val text = if (idx in values.indices) values[idx] else ""
                    val isCenter = offset == 0
                    val fadeAlpha = when (abs(offset)) {
                        0 -> 1f
                        1 -> 0.56f
                        else -> 0.28f
                    }
                    Text(
                        text = text,
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = if (isCenter) 11.5.sp else 9.sp,
                            lineHeight = 14.sp,
                            fontWeight = if (isCenter) FontWeight.ExtraBold else FontWeight.Medium,
                            color = Color.White.copy(alpha = fadeAlpha),
                            textAlign = TextAlign.Center,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Clean TOP accent tick (zero text overlap)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(3.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                    .background(accentColor)
            )

            // Clean BOTTOM accent tick (zero text overlap)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .width(3.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(accentColor)
            )
        }
    }
}
