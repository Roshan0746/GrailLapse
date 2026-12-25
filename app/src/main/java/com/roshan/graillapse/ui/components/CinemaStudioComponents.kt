package com.roshan.graillapse.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.DeflickerKeyframe
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.studio.DeflickerAnalyzer
import com.roshan.graillapse.studio.ExportQueueState
import com.roshan.graillapse.studio.QueueItemStatus
import java.util.Locale
import kotlin.math.abs

private val CsWell = Color(0xFF17181B)
private val CsTrack = Color(0xFF121316)
private val CsBorder = Color.White.copy(alpha = 0.09f)
private val CsBorderActive = Color.White.copy(alpha = 0.22f)
private val CsTextPrimary = Color(0xFFF5F5F7)
private val CsTextMuted = Color(0xFF838892)
private val CsVermilion = Color(0xFFD62218)
private val CsAmber = Color(0xFFF59E0B)
private val CsEmerald = Color(0xFF22C55E)
private val CsSky = Color(0xFF38BDF8)

/**
 * Interactive LRTimelapse-style Keyframe Deflicker Curve Editor.
 * Drag control points vertically/horizontally to sculpt smooth EV transitions across the clip.
 */
@Composable
fun KeyframeDeflickerCurveEditor(
    keyframes: List<DeflickerKeyframe>,
    onKeyframesChange: (List<DeflickerKeyframe>) -> Unit,
    modifier: Modifier = Modifier
) {
    val activePoints = remember(keyframes) {
        if (keyframes.size >= 2) keyframes.sortedBy { it.position }
        else listOf(
            DeflickerKeyframe(0f, 0f),
            DeflickerKeyframe(0.5f, 0f),
            DeflickerKeyframe(1f, 0f)
        )
    }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    val hasEdits = activePoints.any { abs(it.evOffset) > 0.02f }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CsWell)
            .border(1.dp, if (hasEdits) CsAmber.copy(alpha = 0.35f) else CsBorder, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Timeline,
                    contentDescription = null,
                    tint = if (hasEdits) CsAmber else CsSky,
                    modifier = Modifier.size(16.dp)
                )
                Column {
                    Text(
                        text = "KEYFRAME DEFLICKER CURVE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsTextPrimary
                    )
                    Text(
                        text = "Drag nodes to shape EV across timeline (±1.2 EV)",
                        fontSize = 10.sp,
                        color = CsTextMuted
                    )
                }
            }
            if (hasEdits) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(CsTrack)
                        .border(1.dp, CsBorderActive, RoundedCornerShape(999.dp))
                        .bouncyClick { onKeyframesChange(emptyList()) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset curve",
                            tint = CsTextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "RESET",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = CsTextMuted
                        )
                    }
                }
            }
        }

        // Interactive Curve Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(CsTrack)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                .pointerInput(activePoints) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val padX = 16f
                        val padY = 14f
                        val usableW = (w - padX * 2f).coerceAtLeast(1f)
                        val usableH = (h - padY * 2f).coerceAtLeast(1f)
                        val pos = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                        val ev = ((0.5f - (offset.y - padY) / usableH) * 2.4f).coerceIn(-1.2f, 1.2f)
                        val nearest = activePoints.indices.minByOrNull { abs(activePoints[it].position - pos) } ?: 1
                        val updated = activePoints.toMutableList()
                        updated[nearest] = updated[nearest].copy(evOffset = ev)
                        onKeyframesChange(updated)
                    }
                }
                .pointerInput(activePoints) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val padX = 16f
                            val usableW = (w - padX * 2f).coerceAtLeast(1f)
                            val pos = ((start.x - padX) / usableW).coerceIn(0f, 1f)
                            draggingIndex = activePoints.indices.minByOrNull {
                                abs(activePoints[it].position - pos)
                            } ?: -1
                        },
                        onDragEnd = { draggingIndex = -1 },
                        onDragCancel = { draggingIndex = -1 },
                        onDrag = { change, _ ->
                            val idx = draggingIndex
                            if (idx !in activePoints.indices) return@detectDragGestures
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val padX = 16f
                            val padY = 14f
                            val usableW = (w - padX * 2f).coerceAtLeast(1f)
                            val usableH = (h - padY * 2f).coerceAtLeast(1f)
                            val ev = ((0.5f - (change.position.y - padY) / usableH) * 2.4f).coerceIn(-1.2f, 1.2f)
                            val newPos = if (idx == 0) {
                                0f
                            } else if (idx == activePoints.lastIndex) {
                                1f
                            } else {
                                ((change.position.x - padX) / usableW).coerceIn(0.12f, 0.88f)
                            }
                            val updated = activePoints.toMutableList()
                            updated[idx] = DeflickerKeyframe(newPos, ev)
                            onKeyframesChange(updated.sortedBy { it.position })
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val padX = 16f
                val padY = 14f
                val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val midY = padY + usableH * 0.5f

                // Zero EV baseline dashed grid
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(padX, midY),
                    end = Offset(size.width - padX, midY),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(padX, padY),
                    end = Offset(size.width - padX, padY),
                    strokeWidth = 1f
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(padX, size.height - padY),
                    end = Offset(size.width - padX, size.height - padY),
                    strokeWidth = 1f
                )

                // Smooth interpolated curve path
                val samples = 48
                val strokePath = Path()
                val fillPath = Path()
                for (i in 0..samples) {
                    val t = i / samples.toFloat()
                    val ev = DeflickerAnalyzer.evaluateKeyframeCurve(activePoints, t)
                    val x = padX + t * usableW
                    val y = midY - (ev / 1.2f) * (usableH * 0.5f)
                    if (i == 0) {
                        strokePath.moveTo(x, y)
                        fillPath.moveTo(x, midY)
                        fillPath.lineTo(x, y)
                    } else {
                        strokePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(size.width - padX, midY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(CsAmber.copy(alpha = 0.22f), CsAmber.copy(alpha = 0.02f))
                    )
                )
                drawPath(
                    path = strokePath,
                    color = if (hasEdits) CsAmber else CsSky.copy(alpha = 0.75f),
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )

                // Draw draggable keyframe handles
                activePoints.forEachIndexed { idx, kf ->
                    val cx = padX + kf.position * usableW
                    val cy = midY - (kf.evOffset / 1.2f) * (usableH * 0.5f)
                    val isDragging = idx == draggingIndex
                    drawCircle(
                        color = (if (hasEdits) CsAmber else CsSky).copy(alpha = if (isDragging) 0.4f else 0.2f),
                        radius = if (isDragging) 18f else 12f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = if (isDragging) Color.White else if (hasEdits) CsAmber else CsSky,
                        radius = if (isDragging) 8.5f else 6.5f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = CsTrack,
                        radius = 3f,
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        // Readout labels for Start / Mid / End
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("START", "MID", "END").forEachIndexed { i, label ->
                val valEv = activePoints.getOrNull(i)?.evOffset ?: 0f
                Text(
                    text = "$label ${String.format(Locale.US, "%+.2f EV", valEv)}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    color = if (abs(valEv) > 0.02f) CsAmber else CsTextMuted
                )
            }
        }
    }
}

/**
 * 3D .cube LUT import & intensity card for Export Studio.
 */
@Composable
fun CubeLutSelectorCard(
    lutName: String?,
    lutStrength: Float,
    onPickLut: () -> Unit,
    onClearLut: () -> Unit,
    onStrengthChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = !lutName.isNullOrBlank()
    val borderColor by animateColorAsState(
        targetValue = if (active) CsSky.copy(alpha = 0.42f) else CsBorder,
        label = "lutBorder"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CsWell)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) CsSky.copy(alpha = 0.16f) else CsTrack)
                        .border(1.dp, if (active) CsSky.copy(alpha = 0.4f) else CsBorder, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ColorLens,
                        contentDescription = null,
                        tint = if (active) CsSky else CsTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (active) lutName!! else "3D .CUBE LUT",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (active) "Active on GLES 3.0 hardware export" else "Import DaVinci / Premiere cinema LUT",
                        fontSize = 10.sp,
                        color = CsTextMuted
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (active) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(CsTrack)
                            .border(1.dp, CsBorder, CircleShape)
                            .bouncyClick(onClick = onClearLut),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove LUT",
                            tint = CsTextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (active) CsSky.copy(alpha = 0.18f) else CsTrack)
                        .border(1.dp, if (active) CsSky else CsBorderActive, RoundedCornerShape(999.dp))
                        .bouncyClick(onClick = onPickLut)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (active) "SWAP" else "IMPORT",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) CsSky else CsTextPrimary
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = active,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LUT INTENSITY",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        color = CsTextMuted
                    )
                    Text(
                        text = "${(lutStrength * 100f).toInt()}%",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsSky
                    )
                }
                Slider(
                    value = lutStrength,
                    onValueChange = onStrengthChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = CsSky,
                        activeTrackColor = CsSky,
                        inactiveTrackColor = CsTrack
                    ),
                    modifier = Modifier.height(26.dp)
                )
            }
        }
    }
}

/**
 * Compact live Session Estimator bar showing real-world shoot duration,
 * 60fps clip output, estimated storage (GB), and estimated battery drain.
 */
@Composable
fun SessionEstimatorBar(
    intervalMs: Long,
    targetShots: Int,
    captureRaw: Boolean,
    modifier: Modifier = Modifier
) {
    val effectiveShots = if (targetShots > 0) targetShots else 300
    val shootMs = effectiveShots * intervalMs.coerceAtLeast(1_000L)
    val clipSec = effectiveShots / 60f
    val mbPerFrame = if (captureRaw) 28.0f else 4.2f
    val estGb = (effectiveShots * mbPerFrame) / 1024f
    val estBatteryPct = ((shootMs / 60_000f) * 0.42f).toInt().coerceIn(2, 99)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xD9121316))
            .border(1.dp, CsBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        EstimatorPill("SHOOT", if (targetShots > 0) ExposureFormat.formatDuration(shootMs) else "∞")
        EstimatorDivider()
        EstimatorPill("60FPS", String.format(Locale.US, "%.1fs", clipSec), accent = CsSky)
        EstimatorDivider()
        EstimatorPill("SPACE", String.format(Locale.US, "~%.1f GB", estGb), accent = if (estGb > 10f) CsAmber else CsTextPrimary)
        EstimatorDivider()
        EstimatorPill("BAT", "~$estBatteryPct%", accent = if (estBatteryPct > 55) CsVermilion else CsEmerald)
    }
}

@Composable
private fun EstimatorPill(label: String, value: String, accent: Color = CsTextPrimary) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            letterSpacing = 0.6.sp,
            color = CsTextMuted
        )
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun EstimatorDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(20.dp)
            .background(Color.White.copy(alpha = 0.08f))
    )
}

/**
 * Live Multi-Session Export Queue status card displayed in Sessions Library.
 */
@Composable
fun ExportQueueBanner(
    state: ExportQueueState,
    onCancelAll: () -> Unit,
    onClearFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.items.isEmpty()) return
    val active = state.activeItem
    val progressAnim by animateFloatAsState(
        targetValue = active?.progress ?: if (state.pendingCount == 0) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "queueProgress"
    )
    val pulseAlpha = rememberGrailPulseAlpha(minAlpha = 0.45f, maxAlpha = 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CsWell)
            .border(
                1.dp,
                if (state.isProcessing) CsSky.copy(alpha = 0.4f) else CsBorderActive,
                RoundedCornerShape(18.dp)
            )
            .grailAmbientShimmer(enabled = state.isProcessing, tint = CsSky, alpha = 0.07f)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isProcessing) CsSky.copy(alpha = pulseAlpha)
                            else if (state.items.any { it.status == QueueItemStatus.FAILED }) CsVermilion
                            else CsEmerald
                        )
                )
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = null,
                    tint = CsTextPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "EXPORT QUEUE • ${state.completedCount}/${state.items.size} DONE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CsTextPrimary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(CsTrack)
                    .border(1.dp, CsBorder, RoundedCornerShape(999.dp))
                    .bouncyClick {
                        if (state.isProcessing) onCancelAll() else onClearFinished()
                    }
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (state.isProcessing) "STOP" else "CLEAR",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isProcessing) CsVermilion else CsTextMuted
                )
            }
        }

        if (active != null) {
            Text(
                text = "${active.session.name} — ${active.statusText}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = CsSky,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = "All queued exports finished.",
                fontSize = 10.sp,
                color = CsEmerald
            )
        }

        PhysicsProgressBar(
            fraction = progressAnim,
            color = if (state.isProcessing) CsSky else CsEmerald,
            trackColor = CsTrack,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
