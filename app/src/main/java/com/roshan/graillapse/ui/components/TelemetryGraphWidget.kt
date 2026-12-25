package com.roshan.graillapse.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val TelWell = Color(0xFF17181B)
private val TelTrack = Color(0xFF121316)
private val TelBorder = Color.White.copy(alpha = 0.09f)
private val TelTextPrimary = Color(0xFFF5F5F7)
private val TelTextMuted = Color(0xFF838892)
private val TelAmber = Color(0xFFF59E0B)
private val TelSky = Color(0xFF38BDF8)
private val TelEmerald = Color(0xFF22C55E)

/**
 * Collapsible Live Holy Grail Telemetry Graph (v5.5.0).
 * Plots real-time Shutter (Amber), ISO (Sky), and Sky Luma (Emerald) curves on a matte
 * oscilloscope canvas so you can verify smooth ramp behavior at a glance during capture.
 */
@Composable
fun HolyGrailTelemetryDrawer(
    shutterHistory: List<Float>,
    isoHistory: List<Float>,
    lumaHistory: List<Float>,
    outliersRejected: Int,
    predictiveEvRate: Float
) {
    var expanded by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(TelWell)
            .border(1.dp, TelBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .bouncyClick { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "HOLY GRAIL TELEMETRY",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = TelTextPrimary
                )
                if (outliersRejected > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(TelAmber.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${outliersRejected}× SPIKE BLOCKED",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TelAmber
                        )
                    }
                }
            }
            Text(
                text = if (expanded) "HIDE ▴" else "GRAPH ▾",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = TelTextMuted
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendChip("SHUTTER", TelAmber)
                        LegendChip("ISO", TelSky)
                        LegendChip("LUMA", TelEmerald)
                    }
                    val rateStr = String.format(Locale.US, "%+.2f EV/m", predictiveEvRate)
                    Text(
                        text = "SKY $rateStr",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = TelTextMuted,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TelTrack)
                        .border(1.dp, TelBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(62.dp)) {
                        val w = size.width
                        val h = size.height
                        // Subtle oscilloscope grid
                        val gridColor = Color.White.copy(alpha = 0.06f)
                        for (row in 1..3) {
                            val y = h * (row / 4f)
                            drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f)
                        }

                        fun drawSeries(values: List<Float>, minVal: Float, maxVal: Float, color: Color) {
                            if (values.size < 2) return
                            val span = (maxVal - minVal).coerceAtLeast(0.01f)
                            val path = Path()
                            values.forEachIndexed { idx, v ->
                                val x = (idx.toFloat() / (values.size - 1).coerceAtLeast(1)) * w
                                val norm = ((v - minVal) / span).coerceIn(0f, 1f)
                                val y = h - norm * h
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = color,
                                style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }

                        // Luma 0..255
                        drawSeries(lumaHistory, 0f, 255f, TelEmerald)
                        // Shutter log2(sec): approx 1/2000s (-11) .. 16s (+4)
                        drawSeries(shutterHistory, -11f, 4f, TelAmber)
                        // ISO log2(iso): ISO 50 (5.6) .. ISO 6400 (12.6)
                        drawSeries(isoHistory, 5.5f, 12.6f, TelSky)
                    }
                    if (lumaHistory.size < 2) {
                        Text(
                            text = "COLLECTING TELEMETRY…",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = TelTextMuted,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = TelTextMuted
        )
    }
}
