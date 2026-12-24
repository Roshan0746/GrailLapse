package com.roshan.graillapse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.roshan.graillapse.ui.components.bouncyClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val ExpChassis = Color(0xFF0E0F11)
private val ExpWell = Color(0xFF17181B)
private val ExpTrack = Color(0xFF121316)
private val ExpActivePill = Color(0xFF2B2D32)
private val ExpBorder = Color.White.copy(alpha = 0.09f)
private val ExpBorderActive = Color.White.copy(alpha = 0.24f)
private val ExpTextPrimary = Color(0xFFF5F5F7)
private val ExpTextMuted = Color(0xFF838892)
private val ExpVermilion = Color(0xFFD62218)
private val ExpEmerald = Color(0xFF22C55E)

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
            runCatching { previewFile?.let { FrameStreamDecoder.decodeForTarget(it, 960, 540)?.asImageBitmap() } }.getOrNull()
        }
    }

    val estDurationSec = if (settings.fps > 0) frameFiles.size.toFloat() / settings.fps.toFloat() else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExpChassis)
            .displayCutoutPadding()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Matte Hardware Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ExpWell)
                        .border(1.dp, ExpBorder, CircleShape)
                        .bouncyClick(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = ExpTextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXPORT STUDIO",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
                        color = ExpTextPrimary
                    )
                    Text(
                        text = "${session.name}  •  ${frameFiles.size}F",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = ExpTextMuted,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ExpWell)
                    .border(1.dp, ExpBorder, CircleShape)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%.1fs @ %d", estDurationSec, settings.fps),
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExpTextPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        // Inset Matte Hardware Viewfinder Preview + Scrub Well
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(ExpWell)
                .border(1.dp, ExpBorder, RoundedCornerShape(24.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(216.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ExpChassis)
                    .border(1.dp, ExpBorder, RoundedCornerShape(18.dp)),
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
                    Text(
                        text = "LOADING FRAME…",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = ExpTextMuted
                    )
                }

                // Subtle viewfinder framing corners
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = 14f
                    val len = 18f
                    val c = Color.White.copy(alpha = 0.28f)
                    drawLine(c, Offset(p, p), Offset(p + len, p), 1.8f)
                    drawLine(c, Offset(p, p), Offset(p, p + len), 1.8f)
                    drawLine(c, Offset(size.width - p, p), Offset(size.width - p - len, p), 1.8f)
                    drawLine(c, Offset(size.width - p, p), Offset(size.width - p, p + len), 1.8f)
                    drawLine(c, Offset(p, size.height - p), Offset(p + len, size.height - p), 1.8f)
                    drawLine(c, Offset(p, size.height - p), Offset(p, size.height - p - len), 1.8f)
                    drawLine(c, Offset(size.width - p, size.height - p), Offset(size.width - p - len, size.height - p), 1.8f)
                    drawLine(c, Offset(size.width - p, size.height - p), Offset(size.width - p, size.height - p - len), 1.8f)
                }

                // Top-left matte frame HUD pill
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xC80E0F11))
                        .border(1.dp, ExpBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ExpVermilion)
                    )
                    Text(
                        text = "F${scrubIndex + 1}/${frameFiles.size}  •  ${settings.aspectPreset.label}",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ExpTextPrimary,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            if (frameFiles.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "SCRUB",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = ExpTextMuted
                    )
                    Slider(
                        value = scrubIndex.toFloat(),
                        onValueChange = { scrubIndex = it.toInt() },
                        valueRange = 0f..(frameFiles.size - 1).toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = ExpTextPrimary,
                            activeTrackColor = ExpTextPrimary,
                            inactiveTrackColor = ExpActivePill
                        )
                    )
                }
            }
        }

        // Format Toggles: FPS, Resolution, Codec, Aspect
        StudioSection("OUTPUT FORMAT") {
            ToggleRow("FPS", listOf(24, 30, 60), settings.fps, { "${it}fps" }) {
                onUpdateSettings(settings.copy(fps = it))
            }
            ToggleRow("RES", ExportResolution.entries, settings.resolution, { it.label }) {
                onUpdateSettings(settings.copy(resolution = it))
            }
            ToggleRow("CODEC", ExportCodec.entries, settings.codec, { it.label }) {
                onUpdateSettings(settings.copy(codec = it))
            }
            ToggleRow("ASPECT", AspectPreset.entries, settings.aspectPreset, { it.label }) {
                onUpdateSettings(settings.copy(aspectPreset = it))
            }
        }

        // Deflicker & Motion Trails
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
                guide = "Frame blending for silky clouds, traffic, and star trails.",
                value = settings.motionBlurTrail,
                range = 0f..0.92f,
                onValueChange = { onUpdateSettings(settings.copy(motionBlurTrail = it)) }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ExpTrack)
                    .border(1.dp, ExpBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "STAR TRAIL STACK (MAX BLEND)",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        color = ExpTextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "OpenGL max() lighten blend for Milky Way & comet streaks.",
                        fontSize = 10.sp,
                        color = ExpTextMuted
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = settings.starTrailLightenBlend,
                    onCheckedChange = { onUpdateSettings(settings.copy(starTrailLightenBlend = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = ExpVermilion,
                        uncheckedThumbColor = ExpTextMuted,
                        uncheckedTrackColor = ExpActivePill,
                        uncheckedBorderColor = ExpBorder
                    )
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
                    .clip(RoundedCornerShape(999.dp))
                    .background(ExpTrack)
                    .border(1.dp, ExpBorder, RoundedCornerShape(999.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SpeedRampType.entries.forEach { curve ->
                    val selected = curve == settings.speedRampType
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) ExpActivePill else Color.Transparent)
                            .border(
                                1.dp,
                                if (selected) ExpBorderActive else Color.Transparent,
                                RoundedCornerShape(999.dp)
                            )
                            .bouncyClick { onUpdateSettings(settings.copy(speedRampType = curve)) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = curve.label,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (selected) ExpTextPrimary else ExpTextMuted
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
                valueText = String.format(Locale.US, "%+.2f EV", settings.exposureTrimEv),
                guide = "Overall brightness lift or pull across the whole export.",
                value = settings.exposureTrimEv,
                range = -1.5f..1.5f,
                onValueChange = { onUpdateSettings(settings.copy(exposureTrimEv = it)) }
            )
            StudioSlider(
                label = "CONTRAST",
                valueText = String.format(Locale.US, "%.2fx", settings.contrast),
                guide = "Adds punch to sunset clouds and twilight silhouettes.",
                value = settings.contrast,
                range = 0.75f..1.40f,
                onValueChange = { onUpdateSettings(settings.copy(contrast = it)) }
            )
            StudioSlider(
                label = "WARMTH / WB",
                valueText = String.format(Locale.US, "%+.0f", settings.warmth * 100f),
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

        // Export Progress / Status Banner (CANCEL EXPORT only — MediaCodec/MediaMuxer safe)
        if (exportProgress.running) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ExpWell)
                    .border(1.dp, ExpVermilion.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = exportProgress.statusText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExpTextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${(exportProgress.fraction * 100).toInt()}%",
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ExpVermilion,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
                LinearProgressIndicator(
                    progress = { exportProgress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = ExpVermilion,
                    trackColor = ExpActivePill
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(ExpChassis)
                        .border(1.dp, ExpVermilion.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .bouncyClick(onClick = onCancelExport),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = ExpVermilion,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "CANCEL EXPORT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = ExpVermilion
                    )
                }
            }
        } else if (exportProgress.completed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ExpWell)
                    .border(1.dp, ExpEmerald.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = ExpEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = exportProgress.statusText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = ExpEmerald
                )
            }
        } else if (exportProgress.errorMessage != null) {
            GuideBanner(text = "Export error: ${exportProgress.errorMessage}", accent = ExpVermilion)
        }

        // Flat Matte Vermilion Stadium Export CTA
        if (!exportProgress.running) {
            val enabled = frameFiles.isNotEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .alpha(if (enabled) 1f else 0.4f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ExpVermilion)
                    .then(if (enabled) Modifier.bouncyClick(onClick = onStartExport) else Modifier),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.MovieCreation,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = "EXPORT ${settings.fps}FPS ${settings.resolution.label} TO GALLERY",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.7.sp,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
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
            .clip(RoundedCornerShape(22.dp))
            .background(ExpWell)
            .border(1.dp, ExpBorder, RoundedCornerShape(22.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.9.sp,
            color = ExpTextMuted
        )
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
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 0.6.sp,
            color = ExpTextMuted
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(ExpTrack)
                .border(1.dp, ExpBorder, RoundedCornerShape(999.dp))
                .horizontalScroll(rememberScrollState())
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEach { opt ->
                val isSelected = opt == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isSelected) ExpActivePill else Color.Transparent)
                        .border(
                            1.dp,
                            if (isSelected) ExpBorderActive else Color.Transparent,
                            RoundedCornerShape(999.dp)
                        )
                        .bouncyClick { onSelect(opt) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = display(opt),
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isSelected) ExpTextPrimary else ExpTextMuted,
                            fontFeatureSettings = "tnum"
                        )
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
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
                color = ExpTextPrimary
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(ExpTrack)
                    .border(1.dp, ExpBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = valueText,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = ExpTextPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = guide, fontSize = 10.sp, color = ExpTextMuted)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = ExpTextPrimary,
                activeTrackColor = ExpTextPrimary,
                inactiveTrackColor = ExpActivePill
            )
        )
    }
}
