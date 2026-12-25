package com.roshan.graillapse.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Long scrollable 120fps DSLR tape ruler (Velocity Lapse style):
 * - True continuous momentum fling decay (zero jerky jumps)
 * - Pending-sync lock prevents external state echo from snapping back to 0.00 D on finger lift
 * - Major tick numeric labels drawn directly on Canvas (zero Compose recomposition)
 * - Subtle edge vignette fade + crisp center Red-Orange needle + VibratorManager detents
 */
@Composable
fun SmoothTickRuler(
    valueText: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    accentColor: Color,
    pxPerMajorTick: Float = 96f,
    majorTickStep: Float = 1f,
    minorTicksPerMajor: Int = 5,
    hapticStep: Float = majorTickStep / minorTicksPerMajor.coerceAtLeast(1),
    throttleMs: Long = 24L,
    labelFormatter: ((Float) -> String)? = null,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeMin = minValue
    val safeMax = maxValue.coerceAtLeast(minValue + 0.0001f)
    val clampedExternal = value.coerceIn(safeMin, safeMax)

    // Local float value drives Canvas at 120fps independently of parent recomposition
    var localValue by remember(safeMin, safeMax) { mutableFloatStateOf(clampedExternal) }
    var isDragging by remember { mutableStateOf(false) }
    var pendingLockUntilMs by remember { mutableLongStateOf(0L) }
    var lastEmitMs by remember { mutableLongStateOf(0L) }
    var lastHapticBucket by remember { mutableLongStateOf((clampedExternal / hapticStep).toLong()) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    // Sync only from deliberate external updates (presets/quick chips), NEVER snapping back right after drag/fling
    LaunchedEffect(clampedExternal) {
        val now = System.currentTimeMillis()
        if (!isDragging && flingJob?.isActive != true && now > pendingLockUntilMs) {
            if (abs(localValue - clampedExternal) > 0.002f) {
                localValue = clampedExternal
                lastHapticBucket = (clampedExternal / hapticStep).toLong()
            }
        } else if (abs(localValue - clampedExternal) <= 0.005f) {
            // External caught up cleanly — release lock early
            pendingLockUntilMs = 0L
        }
    }

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestLabelFormatter by rememberUpdatedState(labelFormatter)
    val view = LocalView.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val scope = rememberCoroutineScope()
    val valuePerPx = (majorTickStep / pxPerMajorTick).coerceAtLeast(0.00001f)

    val pillScale by animateFloatAsState(
        targetValue = if (isDragging) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "rulerPillScale"
    )

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            textSize = 26f
            color = android.graphics.Color.argb(205, 255, 255, 255)
        }
    }

    val hasLabels = labelFormatter != null
    val rulerHeight = if (hasLabels) 64.dp else 48.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Crisp floating frosted readout pill above the center needle
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = if (isDragging) 0.30f else 0.20f))
                .border(
                    1.dp,
                    accentColor.copy(alpha = if (isDragging) 0.65f else 0.25f),
                    RoundedCornerShape(10.dp)
                )
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(
                text = valueText,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 0.4.sp
            )
        }
        Spacer(modifier = Modifier.height(5.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rulerHeight)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x780A0B0E))
                .border(
                    1.dp,
                    if (isDragging) accentColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f),
                    RoundedCornerShape(14.dp)
                )
                .pointerInput(safeMin, safeMax, valuePerPx) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            flingJob?.cancel()
                            isDragging = true
                            pendingLockUntilMs = System.currentTimeMillis() + 600L
                            velocityTracker.resetTracking()
                            if (latestHapticsEnabled) GrailHaptics.tick(view)
                        },
                        onDragEnd = {
                            isDragging = false
                            pendingLockUntilMs = System.currentTimeMillis() + 450L
                            val vx = velocityTracker.calculateVelocity().x
                            if (abs(vx) > 140f) {
                                // Smooth exponential fling decay for DSLR-like long scroll
                                flingJob = scope.launch {
                                    var curVx = vx
                                    var prevNanos = withFrameNanos { it }
                                    while (abs(curVx) > 22f) {
                                        val nowNanos = withFrameNanos { it }
                                        val dt = ((nowNanos - prevNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                                        prevNanos = nowNanos

                                        val deltaVal = -curVx * dt * valuePerPx
                                        val next = (localValue + deltaVal).coerceIn(safeMin, safeMax)
                                        val hitBound = (next == safeMin || next == safeMax)
                                        localValue = next
                                        pendingLockUntilMs = System.currentTimeMillis() + 450L

                                        val bucket = (next / hapticStep).toLong()
                                        if (bucket != lastHapticBucket) {
                                            lastHapticBucket = bucket
                                            if (latestHapticsEnabled) GrailHaptics.tick(view)
                                        }

                                        val nowMs = System.currentTimeMillis()
                                        if (nowMs - lastEmitMs >= throttleMs) {
                                            lastEmitMs = nowMs
                                            latestOnChange(next)
                                        }

                                        if (hitBound) break
                                        curVx *= exp(-4.8f * dt)
                                    }
                                    pendingLockUntilMs = System.currentTimeMillis() + 450L
                                    latestOnChange(localValue)
                                }
                            } else {
                                latestOnChange(localValue)
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            pendingLockUntilMs = System.currentTimeMillis() + 450L
                            latestOnChange(localValue)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val next = (localValue - dragAmount * valuePerPx).coerceIn(safeMin, safeMax)
                            localValue = next
                            pendingLockUntilMs = System.currentTimeMillis() + 600L

                            val bucket = (next / hapticStep).toLong()
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                if (latestHapticsEnabled) GrailHaptics.tick(view)
                            }

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= throttleMs) {
                                lastEmitMs = now
                                latestOnChange(next)
                            }
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val centerX = w / 2f
                val safeMinorCount = minorTicksPerMajor.coerceAtLeast(1)
                val minorStep = (majorTickStep / safeMinorCount).coerceAtLeast(0.0001f)

                val visibleHalfRange = (centerX + 36f) * valuePerPx
                val startTickIdx = floor(((localValue - visibleHalfRange) - safeMin) / minorStep).toInt()
                    .coerceAtLeast(0)
                val endTickIdx = ((localValue + visibleHalfRange - safeMin) / minorStep).roundToInt()
                    .coerceAtMost(((safeMax - safeMin) / minorStep).roundToInt() + 1)

                val tickTopMajor = if (hasLabels) h * 0.16f else h * 0.22f
                val tickTopMinor = if (hasLabels) h * 0.30f else h * 0.42f
                val tickBot = if (hasLabels) h * 0.62f else h * 0.80f
                val labelBaseline = h * 0.90f

                for (i in startTickIdx..endTickIdx) {
                    val tickVal = safeMin + i * minorStep
                    if (tickVal > safeMax + minorStep * 0.01f) break
                    val dx = (tickVal - localValue) / valuePerPx
                    val x = centerX + dx
                    if (x < -12f || x > w + 12f) continue

                    val isMajor = (i % safeMinorCount) == 0
                    val distFrac = (abs(dx) / centerX).coerceIn(0f, 1f)
                    val alpha = (1f - distFrac * 0.78f).coerceIn(0.14f, 1f)

                    drawLine(
                        color = Color.White.copy(alpha = if (isMajor) alpha else alpha * 0.55f),
                        start = Offset(x, if (isMajor) tickTopMajor else tickTopMinor),
                        end = Offset(x, tickBot),
                        strokeWidth = if (isMajor) 2.6f else 1.5f,
                        cap = StrokeCap.Round
                    )

                    if (isMajor && latestLabelFormatter != null) {
                        val txt = latestLabelFormatter?.invoke(tickVal) ?: ""
                        labelPaint.alpha = (alpha * 235f).toInt().coerceIn(30, 235)
                        drawContext.canvas.nativeCanvas.drawText(txt, x, labelBaseline, labelPaint)
                    }
                }

                // Fixed center Red-Orange needle tick
                drawLine(
                    color = accentColor,
                    start = Offset(centerX, if (hasLabels) h * 0.06f else h * 0.10f),
                    end = Offset(centerX, if (hasLabels) h * 0.68f else h * 0.90f),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round
                )
            }

            // Subtle left & right edge fades so the long tape glides out cleanly
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .height(rulerHeight)
                    .fillMaxWidth(0.12f)
                    .background(Brush.horizontalGradient(listOf(Color(0xB0000000), Color.Transparent)))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(rulerHeight)
                    .fillMaxWidth(0.12f)
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xB0000000))))
            )
        }
    }
}
