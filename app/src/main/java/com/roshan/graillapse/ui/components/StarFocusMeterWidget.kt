package com.roshan.graillapse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val SfBg = Color(0xDC0E0F11)
private val SfBorder = Color.White.copy(alpha = 0.16f)
private val SfEmerald = Color(0xFF22C55E)
private val SfAmber = Color(0xFFF59E0B)
private val SfText = Color(0xFFF5F5F7)
private val SfMuted = Color(0xFF838892)

/**
 * Star Focus Sharpness Meter HUD (v5.5.0).
 * Displays live FWHM pixel diameter + micro-contrast sharpness score + Peak-Hold bar
 * while in MF mode so infinity star focus locks tack-sharp without guesswork.
 */
@Composable
fun StarFocusMeterHud(
    sharpnessPct: Int,
    peakHoldPct: Int,
    fwhmPx: Float,
    tackSharp: Boolean,
    onResetPeak: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (tackSharp) SfEmerald else SfAmber
    Column(
        modifier = modifier
            .width(196.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SfBg)
            .border(1.dp, if (tackSharp) SfEmerald.copy(alpha = 0.6f) else SfBorder, RoundedCornerShape(14.dp))
            .bouncyClick(onClick = onResetPeak)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = if (tackSharp) "TACK SHARP" else "STAR FOCUS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = accent
                )
            }
            Text(
                text = "FWHM ${String.format(Locale.US, "%.1f", fwhmPx)}px",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = SfText,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        // Sharpness progress bar with Peak-Hold marker
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.10f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((peakHoldPct / 100f).coerceIn(0.02f, 1f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(SfEmerald.copy(alpha = 0.30f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth((sharpnessPct / 100f).coerceIn(0.02f, 1f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "NOW ${sharpnessPct}%",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = SfText,
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = "PEAK ${peakHoldPct}% • TAP RST",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.5.sp,
                    color = SfMuted,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}
