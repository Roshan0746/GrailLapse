package com.roshan.graillapse.ui.components

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.ui.theme.GrailColors

private val HardwareWellBg = Color(0xFF17181B)
private val HardwareWellBorder = Color.White.copy(alpha = 0.09f)
private val HardwareMutedText = Color(0xFF838892)
private val HardwareTextPrimary = Color(0xFFF5F5F7)
private val MatteVermilion = Color(0xFFD62218)

@Composable
fun LivePreviewBox(
    onSurfaceAvailable: (SurfaceTexture) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String = "LIVE",
    badgeColor: Color = GrailColors.Green,
    overlayBottom: @Composable (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(HardwareWellBg)
            .border(1.dp, HardwareWellBorder, RoundedCornerShape(22.dp))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surface: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            onSurfaceAvailable(surface)
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surface: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) = Unit

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            onSurfaceDestroyed()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            }
        )

        // Subtle pro viewfinder corner ticks
        Canvas(modifier = Modifier.fillMaxSize()) {
            val len = 22f
            val stroke = 2f
            val color = Color.White.copy(alpha = 0.22f)
            drawLine(color.copy(alpha = 0.10f), Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
            drawLine(color.copy(alpha = 0.10f), Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
            drawLine(color.copy(alpha = 0.10f), Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
            drawLine(color.copy(alpha = 0.10f), Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
            val p = 18f
            drawLine(color, Offset(p, p), Offset(p + len, p), stroke)
            drawLine(color, Offset(p, p), Offset(p, p + len), stroke)
            drawLine(color, Offset(size.width - p, p), Offset(size.width - p - len, p), stroke)
            drawLine(color, Offset(size.width - p, p), Offset(size.width - p, p + len), stroke)
            drawLine(color, Offset(p, size.height - p), Offset(p + len, size.height - p), stroke)
            drawLine(color, Offset(p, size.height - p), Offset(p, size.height - p - len), stroke)
            drawLine(color, Offset(size.width - p, size.height - p), Offset(size.width - p - len, size.height - p), stroke)
            drawLine(color, Offset(size.width - p, size.height - p), Offset(size.width - p, size.height - p - len), stroke)
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xB80E0F11))
                .border(1.dp, HardwareWellBorder, RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(badgeColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                color = HardwareTextPrimary
            )
        }

        if (overlayBottom != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xC20E0F11))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                overlayBottom()
            }
        }
    }
}

@Composable
fun GuideBanner(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = MatteVermilion
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF121316))
            .border(1.dp, HardwareWellBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = text,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = HardwareMutedText,
            maxLines = 2
        )
    }
}

@Composable
fun ExposureDial(
    exposureNs: Long,
    iso: Int,
    luma: Float,
    evShift: Float,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DialMetric("SHUTTER", ExposureFormat.formatShutter(exposureNs), HardwareTextPrimary)
        DialMetric("ISO", iso.toString(), HardwareTextPrimary)
        DialMetric("LUMA", String.format("%.0f", luma), Color(0xFF38BDF8))
        DialMetric(
            "RAMP EV",
            ExposureFormat.formatEv(evShift),
            if (evShift != 0f) Color(0xFFF59E0B) else GrailColors.Green
        )
    }
}

@Composable
private fun DialMetric(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.sp,
            letterSpacing = 0.8.sp,
            color = HardwareMutedText
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = valueColor,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

@Composable
fun FocusSlider(
    focusDiopters: Float,
    maxDiopters: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "MANUAL FOCUS",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = HardwareMutedText
            )
            Text(
                text = if (focusDiopters <= 0.02f) "∞ INFINITY LOCK" else String.format("%.2f D", focusDiopters),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = if (focusDiopters <= 0.02f) GrailColors.Green else HardwareTextPrimary
            )
        }
        Slider(
            value = focusDiopters.coerceIn(0f, maxDiopters.coerceAtLeast(0.1f)),
            onValueChange = onValueChange,
            valueRange = 0f..maxDiopters.coerceAtLeast(0.1f),
            colors = SliderDefaults.colors(
                thumbColor = HardwareTextPrimary,
                activeTrackColor = HardwareTextPrimary,
                inactiveTrackColor = Color(0xFF2B2D32)
            )
        )
    }
}

@Composable
fun MiniLumaGraph(
    lumaHistory: List<Float>,
    evHistory: List<Float>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(HardwareWellBg)
            .border(1.dp, HardwareWellBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(),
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
                        .background(Color(0xFF38BDF8))
                )
                Text(
                    text = "LUMA (TRIMMED Y)",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = HardwareMutedText
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF59E0B))
                )
                Text(
                    text = "EV RAMP",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = HardwareMutedText
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 18.dp)
        ) {
            val w = size.width
            val h = size.height

            // Subtle hardware oscilloscope guide lines
            val guideColor = Color.White.copy(alpha = 0.06f)
            drawLine(guideColor, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), 1f)
            drawLine(Color.White.copy(alpha = 0.11f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 1f)
            drawLine(guideColor, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), 1f)

            if (lumaHistory.size >= 2) {
                val path = Path()
                val step = w / (lumaHistory.size - 1).coerceAtLeast(1)
                lumaHistory.forEachIndexed { idx, value ->
                    val x = idx * step
                    val y = h - ((value / 255f).coerceIn(0f, 1f) * h)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = Color(0xFF38BDF8), style = Stroke(width = 2.8f, cap = StrokeCap.Round))
            }

            if (evHistory.size >= 2) {
                val path = Path()
                val step = w / (evHistory.size - 1).coerceAtLeast(1)
                val maxRange = 6f
                evHistory.forEachIndexed { idx, ev ->
                    val x = idx * step
                    val norm = ((ev / maxRange) * 0.5f + 0.5f).coerceIn(0f, 1f)
                    val y = h - (norm * h)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = Color(0xFFF59E0B), style = Stroke(width = 2.4f, cap = StrokeCap.Round))
            }
        }
    }
}
