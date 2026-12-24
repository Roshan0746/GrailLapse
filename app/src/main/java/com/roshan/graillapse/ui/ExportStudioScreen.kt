package com.roshan.graillapse.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.AspectPreset
import com.roshan.graillapse.engine.ExportCodec
import com.roshan.graillapse.engine.ExportProgress
import com.roshan.graillapse.engine.ExportResolution
import com.roshan.graillapse.engine.ExportSettings
import com.roshan.graillapse.engine.SessionSummary
import com.roshan.graillapse.engine.SpeedRampType
import com.roshan.graillapse.studio.FrameStreamDecoder
import com.roshan.graillapse.ui.components.GuideBanner
import com.roshan.graillapse.ui.theme.GrailColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ExportStudioScreen(
    session: SessionSummary,
    frameFiles: List<File>,
    settings: ExportSettings,
    exportProgress: ExportProgress,
    onUpdateSettings: (ExportSettings) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onBack: () -> Unit
) {
    var scrubIndex by remember(frameFiles.size) { mutableIntStateOf(0) }
    val previewFile = frameFiles.getOrNull(scrubIndex.coerceIn(0, (frameFiles.size - 1).coerceAtLeast(0)))

    val previewBitmap = produceState<ImageBitmap?>(initialValue = null, key1 = previewFile?.absolutePath) {
        value = withContext(Dispatchers.IO) {
            previewFile?.let { FrameStreamDecoder.decodeForTarget(it, 960, 540)?.asImageBitmap() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GrailColors.Black)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GrailColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "EXPORT STUDIO",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = GrailColors.TextPrimary
                )
                Text(
                    text = "${session.name}  •  ${frameFiles.size} frames",
                    style = MaterialTheme.typography.labelSmall,
                    color = GrailColors.TextMuted
                )
            }
        }

        // Scrubbable Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(GrailColors.Surface)
                .border(1.dp, GrailColors.Border, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            val bmp = previewBitmap.value
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Frame preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text("Loading frame…", style = MaterialTheme.typography.bodyMedium)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "FRAME ${scrubIndex + 1} / ${frameFiles.size}  •  ${settings.aspectPreset.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = GrailColors.Yellow
                )
            }
        }

        if (frameFiles.size > 1) {
            Slider(
                value = scrubIndex.toFloat(),
                onValueChange = { scrubIndex = it.toInt() },
                valueRange = 0f..(frameFiles.size - 1).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = GrailColors.Yellow,
                    activeTrackColor = GrailColors.Yellow,
                    inactiveTrackColor = GrailColors.Border
                )
            )
        }

        // Format Toggles: FPS, Resolution, Codec, Aspect
        StudioSection("OUTPUT FORMAT") {
            ToggleRow("FPS", listOf(24, 30, 60), settings.fps, { "${it}fps" }) {
                onUpdateSettings(settings.copy(fps = it))
            }
            ToggleRow("RESOLUTION", ExportResolution.entries, settings.resolution, { it.label }) {
                onUpdateSettings(settings.copy(resolution = it))
            }
            ToggleRow("CODEC", ExportCodec.entries, settings.codec, { it.label }) {
                onUpdateSettings(settings.copy(codec = it))
            }
            ToggleRow("ASPECT", AspectPreset.entries, settings.aspectPreset, { it.label }) {
                onUpdateSettings(settings.copy(aspectPreset = it))
            }
        }

        // Velocity Lapse Style Pipeline: Deflicker & Motion Blur Trails
        StudioSection("DEFLICKER & MOTION TRAILS") {
            StudioSlider(
                label = "DEFLICKER STRENGTH",
                valueText = "${(settings.deflickerStrength * 100).toInt()}%",
                guide = "Smooths micro-brightness jumps from Holy Grail exposure steps.",
                value = settings.deflickerStrength,
                range = 0f..1f,
                onValueChange = { onUpdateSettings(settings.copy(deflickerStrength = it)) }
            )
            StudioSlider(
                label = "MOTION BLUR TRAILS",
                valueText = "${(settings.motionBlurTrail * 100).toInt()}%",
                guide = "Velocity Lapse frame blending — silky clouds, traffic, and star trails.",
                value = settings.motionBlurTrail,
                range = 0f..0.92f,
                onValueChange = { onUpdateSettings(settings.copy(motionBlurTrail = it)) }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("STAR TRAIL STACK (MAX BLEND)", style = MaterialTheme.typography.labelSmall, color = GrailColors.TextPrimary)
                    Text("Uses OpenGL max() lighten blend for Milky Way & comet streaks.", fontSize = 10.sp, color = GrailColors.TextMuted)
                }
                Switch(
                    checked = settings.starTrailLightenBlend,
                    onCheckedChange = { onUpdateSettings(settings.copy(starTrailLightenBlend = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = GrailColors.Black, checkedTrackColor = GrailColors.Yellow)
                )
            }
            StudioSlider(
                label = "KEN BURNS ZOOM",
                valueText = if (settings.kenBurnsZoom <= 0.005f) "OFF" else "+${(settings.kenBurnsZoom * 100).toInt()}%",
                guide = "Adds a subtle cinematic push-in across the whole clip.",
                value = settings.kenBurnsZoom,
                range = 0f..0.15f,
                onValueChange = { onUpdateSettings(settings.copy(kenBurnsZoom = it)) }
            )
        }

        // Speed Ramp Curve Selector
        StudioSection("SPEED RAMP CURVE") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeedRampType.entries.forEach { curve ->
                    val selected = curve == settings.speedRampType
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) GrailColors.Yellow else GrailColors.SurfaceElevated)
                            .border(1.dp, if (selected) GrailColors.Yellow else GrailColors.Border, RoundedCornerShape(8.dp))
                            .clickable { onUpdateSettings(settings.copy(speedRampType = curve)) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = curve.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) GrailColors.Black else GrailColors.TextPrimary
                        )
                    }
                }
            }
            GuideBanner(text = settings.speedRampType.fieldGuide)
        }

        // Color Grade Sliders
        StudioSection("COLOR GRADE (OPENGL ES 3.0)") {
            StudioSlider(
                label = "EXPOSURE TRIM",
                valueText = String.format("%+.2f EV", settings.exposureTrimEv),
                guide = "Overall brightness lift or pull across the whole export.",
                value = settings.exposureTrimEv,
                range = -1.5f..1.5f,
                onValueChange = { onUpdateSettings(settings.copy(exposureTrimEv = it)) }
            )
            StudioSlider(
                label = "CONTRAST",
                valueText = String.format("%.2fx", settings.contrast),
                guide = "Adds punch to sunset clouds and twilight silhouettes.",
                value = settings.contrast,
                range = 0.75f..1.40f,
                onValueChange = { onUpdateSettings(settings.copy(contrast = it)) }
            )
            StudioSlider(
                label = "WARMTH / WB",
                valueText = String.format("%+.0f", settings.warmth * 100f),
                guide = "Positive warms golden hour; negative cools night sky.",
                value = settings.warmth,
                range = -0.35f..0.35f,
                onValueChange = { onUpdateSettings(settings.copy(warmth = it)) }
            )
            StudioSlider(
                label = "SHARPEN",
                valueText = "${(settings.sharpen * 100).toInt()}%",
                guide = "Crisps up city skylines and Milky Way stars.",
                value = settings.sharpen,
                range = 0f..0.60f,
                onValueChange = { onUpdateSettings(settings.copy(sharpen = it)) }
            )
            StudioSlider(
                label = "VIGNETTE",
                valueText = "${(settings.vignette * 100).toInt()}%",
                guide = "Gently darkens corners to frame the horizon.",
                value = settings.vignette,
                range = 0f..0.55f,
                onValueChange = { onUpdateSettings(settings.copy(vignette = it)) }
            )
        }

        // Export Progress / Status Banner
        if (exportProgress.running) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GrailColors.SurfaceElevated)
                    .border(1.dp, GrailColors.Yellow, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(exportProgress.statusText, style = MaterialTheme.typography.labelSmall, color = GrailColors.Yellow)
                    Text("${(exportProgress.fraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = GrailColors.TextPrimary)
                }
                LinearProgressIndicator(
                    progress = { exportProgress.fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = GrailColors.Yellow,
                    trackColor = GrailColors.Border
                )
                OutlinedButton(onClick = onCancelExport, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = GrailColors.Red, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("CANCEL EXPORT", color = GrailColors.Red, style = MaterialTheme.typography.labelSmall)
                }
            }
        } else if (exportProgress.completed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(GrailColors.SurfaceElevated)
                    .border(1.dp, GrailColors.Green, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GrailColors.Green)
                Spacer(modifier = Modifier.width(8.dp))
                Text(exportProgress.statusText, style = MaterialTheme.typography.bodyMedium, color = GrailColors.Green)
            }
        } else if (exportProgress.errorMessage != null) {
            GuideBanner(text = "Export error: ${exportProgress.errorMessage}", accent = GrailColors.Red)
        }

        // Export CTA
        if (!exportProgress.running) {
            Button(
                onClick = onStartExport,
                enabled = frameFiles.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GrailColors.Yellow)
            ) {
                Icon(Icons.Default.MovieCreation, contentDescription = null, tint = GrailColors.Black)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "EXPORT ${settings.fps}FPS ${settings.resolution.label} TO GALLERY",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = GrailColors.Black
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun StudioSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GrailColors.Surface)
            .border(1.dp, GrailColors.Border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = GrailColors.TextMuted)
        content()
    }
}

@Composable
private fun <T> ToggleRow(
    label: String,
    options: List<T>,
    selected: T,
    display: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = GrailColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { opt ->
                val isSelected = opt == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) GrailColors.Yellow else GrailColors.SurfaceElevated)
                        .border(1.dp, if (isSelected) GrailColors.Yellow else GrailColors.Border, RoundedCornerShape(6.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = display(opt),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (isSelected) GrailColors.Black else GrailColors.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSlider(
    label: String,
    valueText: String,
    guide: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = GrailColors.TextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = GrailColors.Yellow)
        }
        Text(guide, fontSize = 10.sp, color = GrailColors.TextMuted)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = GrailColors.Yellow,
                activeTrackColor = GrailColors.Yellow,
                inactiveTrackColor = GrailColors.Border
            )
        )
    }
}
