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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.roshan.graillapse.engine.ExposureFormat
import com.roshan.graillapse.ui.theme.GrailColors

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
            .clip(RoundedCornerShape(14.dp))
            .background(GrailColors.Surface)
            .border(1.dp, GrailColors.Border, RoundedCornerShape(14.dp))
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
            val color = Color.White.copy(alpha = 0.25f)
            // Rule of thirds hairline guides
            drawLine(color.copy(alpha = 0.12f), Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
            drawLine(color.copy(alpha = 0.12f), Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
            drawLine(color.copy(alpha = 0.12f), Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
            drawLine(color.copy(alpha = 0.12f), Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
            // Corners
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

        // Top-left status pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                color = GrailColors.TextPrimary
            )
        }

        if (overlayBottom != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.58f))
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
    accent: Color = GrailColors.Yellow
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GrailColors.SurfaceElevated)
            .border(1.dp, GrailColors.Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = GrailColors.TextPrimary,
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
        DialMetric("SHUTTER", ExposureFormat.formatShutter(exposureNs), GrailColors.Yellow)
        DialMetric("ISO", iso.toString(), GrailColors.TextPrimary)
        DialMetric("LUMA", String.format("%.0f", luma), GrailColors.Cyan)
        DialMetric("RAMP EV", ExposureFormat.formatEv(evShift), if (evShift != 0f) GrailColors.Yellow else GrailColors.Green)
    }
}

@Composable
private fun DialMetric(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = GrailColors.TextMuted)
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = valueColor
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
            Text("MANUAL FOCUS", style = MaterialTheme.typography.labelSmall, color = GrailColors.TextSecondary)
            Text(
                text = if (focusDiopters <= 0.02f) "∞ INFINITY LOCK" else String.format("%.2f D", focusDiopters),
                style = MaterialTheme.typography.labelSmall,
                color = if (focusDiopters <= 0.02f) GrailColors.Green else GrailColors.Yellow
            )
        }
        Slider(
            value = focusDiopters.coerceIn(0f, maxDiopters.coerceAtLeast(0.1f)),
            onValueChange = onValueChange,
            valueRange = 0f..maxDiopters.coerceAtLeast(0.1f),
            colors = SliderDefaults.colors(
                thumbColor = GrailColors.Yellow,
                activeTrackColor = GrailColors.Yellow,
                inactiveTrackColor = GrailColors.Border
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
            .height(92.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(GrailColors.Surface)
            .border(1.dp, GrailColors.Border, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("LUMA (TRIMMED Y)", style = MaterialTheme.typography.labelSmall, color = GrailColors.Cyan)
            Text("EV RAMP", style = MaterialTheme.typography.labelSmall, color = GrailColors.Yellow)
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp)
        ) {
            val w = size.width
            val h = size.height

            // Midline guide
            drawLine(
                color = GrailColors.Border,
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 1f
            )

            if (lumaHistory.size >= 2) {
                val path = Path()
                val step = w / (lumaHistory.size - 1).coerceAtLeast(1)
                lumaHistory.forEachIndexed { idx, value ->
                    val x = idx * step
                    val y = h - ((value / 255f).coerceIn(0f, 1f) * h)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = GrailColors.Cyan, style = Stroke(width = 3f, cap = StrokeCap.Round))
            }

            if (evHistory.size >= 2) {
                val path = Path()
                val step = w / (evHistory.size - 1).coerceAtLeast(1)
                val maxRange = 6f // +/- 6 EV displayed cleanly
                evHistory.forEachIndexed { idx, ev ->
                    val x = idx * step
                    val norm = ((ev / maxRange) * 0.5f + 0.5f).coerceIn(0f, 1f)
                    val y = h - (norm * h)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = GrailColors.Yellow, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
            }
        }
    }
}
