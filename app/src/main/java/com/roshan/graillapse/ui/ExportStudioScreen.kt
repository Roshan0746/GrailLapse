package com.roshan.graillapse.ui

import com.roshan.graillapse.ui.theme.GeistMono
import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalConfiguration

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.roshan.graillapse.ui.components.ExportProxyPreviewSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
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
import com.roshan.graillapse.engine.StarTrailMode
import com.roshan.graillapse.studio.DeflickerAnalyzer
import com.roshan.graillapse.studio.FrameStreamDecoder
import com.roshan.graillapse.ui.components.CubeLutSelectorCard
import com.roshan.graillapse.ui.components.GrailCinemaSlider
import com.roshan.graillapse.ui.components.GrailHairlineDivider
import com.roshan.graillapse.ui.components.GuideBanner
import com.roshan.graillapse.ui.components.KeyframeDeflickerCurveEditor
import com.roshan.graillapse.ui.components.PhysicsProgressBar
import com.roshan.graillapse.ui.components.PhysicsSwitch
import com.roshan.graillapse.ui.components.SpringSegmentedTabs
import com.roshan.graillapse.ui.components.bouncyClick
import com.roshan.graillapse.ui.components.grailAmbientShimmer
import com.roshan.graillapse.ui.components.grailSpecularCard
import com.roshan.graillapse.ui.components.grailStaggeredEntrance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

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
private val ExpSky = Color(0xFF38BDF8)

private enum class ExportStudioTab(val label: String) {
    VIDEO("VIDEO (60FPS)"),
    STAR_TRAIL("STAR TRAIL")
}

/**
 * 2-Tab Matte Hardware Export Studio.
 * Decomposed into small private sub-composables to keep ART register count safe on Android 16 (SDK 36).
 */
@Composable
fun ExportStudioScreen(
    session: SessionSummary,
    frameFiles: List<File>,
    fgFrameCount: Int = 0,
    spikeFrameCount: Int = 0,
    settings: ExportSettings,
    exportProgress: ExportProgress,
    onUpdateSettings: (ExportSettings) -> Unit,
    onStartExport: () -> Unit,
    onStartStarTrailVideo: () -> Unit = onStartExport,
    onSaveStarTrailJpg: () -> Unit = {},
    onPickLut: () -> Unit = {},
    onAddToQueue: (isStarTrail: Boolean) -> Unit = {},
    onCancelExport: () -> Unit,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(ExportStudioTab.VIDEO) }
    var scrubIndex by remember(frameFiles.size) { mutableIntStateOf(0) }
    var showOriginalPreview by remember { mutableStateOf(false) }
    var proxyPreviewOpen by remember { mutableStateOf(false) }
    val previewFile = frameFiles.getOrNull(scrubIndex.coerceIn(0, (frameFiles.size - 1).coerceAtLeast(0)))

    val previewBitmap = produceState<ImageBitmap?>(initialValue = null, key1 = previewFile?.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching { previewFile?.let { FrameStreamDecoder.decodeForTarget(it, 960, 540)?.asImageBitmap() } }.getOrNull()
        }
    }

    val badgeDuration = if (activeTab == ExportStudioTab.VIDEO) {
        val sec = if (settings.fps > 0) frameFiles.size.toFloat() / settings.fps.toFloat() else 0f
        String.format(Locale.US, "%.1fs @ %d", sec, settings.fps)
    } else {
        val usable = (frameFiles.size - settings.starTrimStart).coerceAtLeast(0)
        val outF = usable / settings.starSpeedMult.coerceIn(0.5f, 4.0f)
        val sec = if (settings.starTrailFps > 0) outF / settings.starTrailFps else 0f
        String.format(Locale.US, "%.1fs @ %.1f×", sec, settings.starSpeedMult)
    }

    val normScrub = if (frameFiles.size > 1) scrubIndex.toFloat() / (frameFiles.size - 1).toFloat() else 0f
    val kfEvAtScrub = if (activeTab == ExportStudioTab.VIDEO) {
        DeflickerAnalyzer.evaluateKeyframeCurve(settings.deflickerKeyframes, normScrub)
    } else 0f

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val previewWellContent: @Composable () -> Unit = {
        ExportPreviewWell(
            previewBitmap = previewBitmap.value,
            scrubIndex = scrubIndex,
            frameCount = frameFiles.size,
            aspectLabel = settings.aspectPreset.label,
            horizonNorm = if (
                (activeTab == ExportStudioTab.VIDEO && settings.dualZoneFgBlend) ||
                (activeTab == ExportStudioTab.STAR_TRAIL && settings.starSoftFgMask)
            ) settings.dualZoneHorizon else null,
            modeTag = if (activeTab == ExportStudioTab.STAR_TRAIL) settings.starTrailMode.label else null,
            exposureEv = settings.exposureTrimEv + kfEvAtScrub,
            contrast = settings.contrast,
            warmth = settings.warmth,
            showOriginal = showOriginalPreview,
            onToggleOriginal = { showOriginalPreview = !showOriginalPreview },
            onScrubChange = { scrubIndex = it }
        )
    }

    val controlsContent: @Composable () -> Unit = {
        if (spikeFrameCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x22F59E0B))
                    .border(1.dp, Color(0x66F59E0B), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "⚠ $spikeFrameCount SPIKE FRAMES FLAGGED",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = Color(0xFFF59E0B)
                    )
                    Text(
                        text = if (settings.skipSpikeFrames) "Auto-skipping car/torch/flash frames" else "Keeping all frames in export",
                        fontSize = 10.sp,
                        color = ExpTextMuted
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (settings.skipSpikeFrames) ExpEmerald.copy(alpha = 0.22f) else ExpWell)
                        .border(
                            1.dp,
                            if (settings.skipSpikeFrames) ExpEmerald else ExpBorderActive,
                            RoundedCornerShape(999.dp)
                        )
                        .bouncyClick {
                            onUpdateSettings(settings.copy(skipSpikeFrames = !settings.skipSpikeFrames))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (settings.skipSpikeFrames) "AUTO-SKIP" else "KEEP ALL",
                        fontFamily = GeistMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        color = if (settings.skipSpikeFrames) ExpEmerald else ExpTextPrimary
                    )
                }
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "exportTabAnim"
        ) { tab ->
            if (tab == ExportStudioTab.VIDEO) {
                VideoExportTab(
                    settings = settings,
                    fgFrameCount = fgFrameCount,
                    onPickLut = onPickLut,
                    onUpdateSettings = onUpdateSettings
                )
            } else {
                StarTrailExportTab(
                    settings = settings,
                    frameCount = frameFiles.size,
                    fgFrameCount = fgFrameCount,
                    onUpdateSettings = onUpdateSettings
                )
            }
        }

        ExportStatusBlock(
            progress = exportProgress,
            onCancel = onCancelExport
        )

        if (!exportProgress.running) {
            val enabled = frameFiles.isNotEmpty()
            if (activeTab == ExportStudioTab.VIDEO) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrimaryStudioButton(
                            icon = Icons.Default.PlayArrow,
                            label = "PREVIEW",
                            enabled = enabled,
                            bgColor = ExpWell,
                            borderColor = ExpBorderActive,
                            modifier = Modifier.weight(0.45f),
                            onClick = { proxyPreviewOpen = true }
                        )
                        PrimaryStudioButton(
                            icon = Icons.Default.MovieCreation,
                            label = "EXPORT ${settings.fps}FPS ${settings.resolution.label}",
                            enabled = enabled,
                            bgColor = ExpVermilion,
                            borderColor = Color.Transparent,
                            modifier = Modifier.weight(1f),
                            onClick = onStartExport
                        )
                    }
                    PrimaryStudioButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "ADD TO BACKGROUND EXPORT QUEUE",
                        enabled = enabled,
                        bgColor = ExpWell,
                        borderColor = ExpBorderActive,
                        onClick = { onAddToQueue(false) }
                    )
                }
            } else if (settings.starTrailMode == StarTrailMode.CLEAN_PLATE) {
                PrimaryStudioButton(
                    icon = Icons.Default.AutoAwesome,
                    label = "BUILD CLEAN ASTRO PLATE (ERASE TRAILS)",
                    enabled = enabled,
                    bgColor = ExpVermilion,
                    borderColor = Color.Transparent,
                    onClick = onSaveStarTrailJpg
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryStudioButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "EXPORT STAR TRAIL VIDEO (${settings.starTrailMode.label})",
                        enabled = enabled,
                        bgColor = ExpVermilion,
                        borderColor = Color.Transparent,
                        onClick = onStartStarTrailVideo
                    )
                    PrimaryStudioButton(
                        icon = Icons.Default.Image,
                        label = "SAVE FINAL STAR TRAIL JPG",
                        enabled = enabled,
                        bgColor = ExpWell,
                        borderColor = ExpBorderActive,
                        onClick = onSaveStarTrailJpg
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ExpChassis)
                .displayCutoutPadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = if (isLandscape) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 12.dp)
        ) {
            // Pinned header — never clipped by scroll or camera cutout
            ExportHeader(
                sessionName = session.name,
                frameCount = frameFiles.size,
                fgFrameCount = fgFrameCount,
                badgeText = badgeDuration,
                onBack = onBack
            )

            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1.05f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        previewWellContent()
                    }
                    Column(
                        modifier = Modifier
                            .weight(1.0f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExportModeTabs(
                            activeTab = activeTab,
                            onSelect = { activeTab = it }
                        )
                        controlsContent()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExportModeTabs(
                        activeTab = activeTab,
                        onSelect = { activeTab = it }
                    )
                    previewWellContent()
                    controlsContent()
                }
            }
        }

        if (proxyPreviewOpen) {
            ExportProxyPreviewSheet(
                sessionId = session.sessionId,
                frameFiles = frameFiles,
                settings = settings,
                onDismiss = { proxyPreviewOpen = false }
            )
        }
    }
}

@Composable
private fun ExportHeader(
    sessionName: String,
    frameCount: Int,
    fgFrameCount: Int,
    badgeText: String,
    onBack: () -> Unit
) {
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
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.8.sp,
                    color = ExpTextPrimary
                )
                val fgMeta = if (fgFrameCount > 0) "  •  ${fgFrameCount}FG" else ""
                Text(
                    text = "$sessionName  •  ${frameCount}F$fgMeta",
                    style = TextStyle(
                        fontFamily = GeistMono,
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
                text = badgeText,
                style = TextStyle(
                    fontFamily = GeistMono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = ExpTextPrimary,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun ExportModeTabs(
    activeTab: ExportStudioTab,
    onSelect: (ExportStudioTab) -> Unit
) {
    SpringSegmentedTabs(
        items = ExportStudioTab.entries,
        selectedItem = activeTab,
        labelFor = { it.label },
        dotColorFor = { if (it == ExportStudioTab.STAR_TRAIL) ExpSky else ExpVermilion },
        onSelect = onSelect
    )
}

@Composable
private fun ExportPreviewWell(
    previewBitmap: ImageBitmap?,
    scrubIndex: Int,
    frameCount: Int,
    aspectLabel: String,
    horizonNorm: Float?,
    modeTag: String?,
    exposureEv: Float = 0f,
    contrast: Float = 1f,
    warmth: Float = 0f,
    showOriginal: Boolean = false,
    onToggleOriginal: () -> Unit = {},
    onScrubChange: (Int) -> Unit
) {
    val gradeFilter = remember(exposureEv, contrast, warmth, showOriginal) {
        if (showOriginal) {
            null
        } else {
            val gain = 2.0.pow(exposureEv.toDouble()).toFloat().coerceIn(0.35f, 2.8f)
            val c = contrast.coerceIn(0.6f, 1.6f)
            val t = (-0.5f * c + 0.5f) * 255f
            val warmR = (warmth * 36f)
            val warmB = (-warmth * 36f)
            ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        gain * c, 0f, 0f, 0f, t + warmR,
                        0f, gain * c, 0f, 0f, t,
                        0f, 0f, gain * c, 0f, t + warmB,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }

    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var wipeActive by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .grailStaggeredEntrance(index = 0)
            .grailSpecularCard(cornerRadius = 24.dp, surfaceColor = ExpWell)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ExpChassis)
                .border(1.dp, ExpBorder, RoundedCornerShape(18.dp))
                .then(
                    if (wipeActive) {
                        Modifier.pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                splitFraction = (change.position.x / w).coerceIn(0.06f, 0.94f)
                            }
                        }
                    } else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap != null) {
                if (wipeActive) {
                    // Left side: RAW ORIG
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Original frame",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Right side: GRADED (clipped from splitFraction to right edge)
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Graded frame",
                        contentScale = ContentScale.Fit,
                        colorFilter = gradeFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(left = size.width * splitFraction) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    )
                } else {
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Frame preview",
                        contentScale = ContentScale.Fit,
                        colorFilter = gradeFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Text(
                    text = "LOADING FRAME…",
                    fontFamily = GeistMono,
                    fontSize = 11.sp,
                    color = ExpTextMuted
                )
            }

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

                if (horizonNorm != null) {
                    val hy = size.height * horizonNorm.coerceIn(0.35f, 0.85f)
                    drawLine(ExpSky.copy(alpha = 0.85f), Offset(0f, hy), Offset(size.width, hy), 2.5f)
                }

                if (wipeActive) {
                    val sx = size.width * splitFraction
                    drawLine(Color.White.copy(alpha = 0.90f), Offset(sx, 0f), Offset(sx, size.height), 2.4f)
                    drawCircle(Color(0xD90E0F11), radius = 14f, center = Offset(sx, size.height * 0.5f))
                    drawCircle(Color.White, radius = 14f, center = Offset(sx, size.height * 0.5f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
                    drawCircle(ExpSky, radius = 4f, center = Offset(sx, size.height * 0.5f))
                }
            }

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
                        .background(if (modeTag != null) ExpSky else ExpVermilion)
                )
                val extra = if (modeTag != null) "  •  $modeTag" else ""
                Text(
                    text = "F${scrubIndex + 1}/$frameCount  •  $aspectLabel$extra",
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExpTextPrimary,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            // Interactive Before/After Grade toggle pill (GRADED -> WIPE -> RAW ORIG)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (wipeActive) ExpSky.copy(alpha = 0.9f) else Color(0xC80E0F11))
                        .border(1.dp, if (wipeActive) ExpSky else ExpBorderActive, RoundedCornerShape(999.dp))
                        .bouncyClick {
                            wipeActive = !wipeActive
                            if (wipeActive && showOriginal) onToggleOriginal()
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (wipeActive) "WIPE ON" else "WIPE",
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (wipeActive) Color.Black else ExpSky
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (showOriginal && !wipeActive) Color(0xD9F59E0B) else Color(0xC80E0F11))
                        .border(1.dp, if (showOriginal && !wipeActive) Color(0xFFF59E0B) else ExpBorderActive, RoundedCornerShape(999.dp))
                        .bouncyClick {
                            wipeActive = false
                            onToggleOriginal()
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (showOriginal && !wipeActive) "RAW ORIG" else "GRADED",
                        fontFamily = GeistMono,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showOriginal && !wipeActive) Color.Black else ExpEmerald
                    )
                }
            }
        }

        if (frameCount > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "SCRUB",
                    fontFamily = GeistMono,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = ExpTextMuted
                )
                GrailCinemaSlider(
                    value = scrubIndex.toFloat(),
                    onValueChange = { onScrubChange(it.roundToInt()) },
                    valueRange = 0f..(frameCount - 1).toFloat(),
                    accentColor = ExpSky,
                    hapticDetents = 30,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VideoExportTab(
    settings: ExportSettings,
    fgFrameCount: Int,
    onPickLut: () -> Unit = {},
    onUpdateSettings: (ExportSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

        // Interactive LRTimelapse-style Keyframe Deflicker Curve
        KeyframeDeflickerCurveEditor(
            keyframes = settings.deflickerKeyframes,
            onKeyframesChange = { onUpdateSettings(settings.copy(deflickerKeyframes = it)) }
        )

        // 3D .cube LUT Import & Intensity
        CubeLutSelectorCard(
            lutName = settings.lutName,
            lutStrength = settings.lutStrength,
            onPickLut = onPickLut,
            onClearLut = { onUpdateSettings(settings.copy(lutPath = null, lutName = null)) },
            onStrengthChange = { onUpdateSettings(settings.copy(lutStrength = it)) }
        )

        StudioSection("DEFLICKER, STABILIZER & SOFTWARE ND") {
            StudioSlider(
                label = "2-PASS HOLY GRAIL DEFLICKER",
                valueText = "${(settings.deflickerStrength * 100).toInt()}%",
                guide = "Exposure-step aware 2-pass curve eliminates sunset/sunrise ramp flicker.",
                value = settings.deflickerStrength,
                range = 0f..1f,
                onValueChange = { onUpdateSettings(settings.copy(deflickerStrength = it)) }
            )
            StudioSwitchRow(
                title = "ADAPTIVE MOTION BLUR",
                subtitle = "Scales silky ND blur strength automatically during fast speed-ramp sections.",
                checked = settings.adaptiveMotionBlur,
                enabled = true,
                accentColor = ExpSky,
                onCheckedChange = { onUpdateSettings(settings.copy(adaptiveMotionBlur = it)) }
            )
            StudioSwitchRow(
                title = "WIND-SHAKE MICRO-STABILIZER",
                subtitle = "Sub-pixel tripod alignment locks jittery wind-blown frames (4% safe margin).",
                checked = settings.stabilizeWindShake,
                enabled = true,
                accentColor = ExpEmerald,
                onCheckedChange = { onUpdateSettings(settings.copy(stabilizeWindShake = it)) }
            )
            ToggleRow(
                label = "ND BLUR",
                options = listOf(0f, 0.35f, 0.60f, 0.80f),
                selected = when {
                    settings.motionBlurTrail <= 0.05f -> 0f
                    settings.motionBlurTrail <= 0.48f -> 0.35f
                    settings.motionBlurTrail <= 0.70f -> 0.60f
                    else -> 0.80f
                },
                display = { w ->
                    when (w) {
                        0f -> "OFF"
                        0.35f -> "ND4"
                        0.60f -> "ND8"
                        else -> "ND16"
                    }
                }
            ) { presetWeight ->
                onUpdateSettings(settings.copy(motionBlurTrail = presetWeight, softwareNdLinearBlend = true))
            }
            StudioSlider(
                label = "SOFTWARE ND MOTION BLUR",
                valueText = "${(settings.motionBlurTrail * 100).toInt()}%",
                guide = "Gamma-linearized GPU frame-blend for silky clouds & traffic without physical ND.",
                value = settings.motionBlurTrail,
                range = 0f..0.92f,
                onValueChange = { onUpdateSettings(settings.copy(motionBlurTrail = it)) }
            )
            StudioSwitchRow(
                title = "DUAL-ZONE FG BLEND",
                subtitle = if (fgFrameCount > 0) {
                    "Blends $fgFrameCount saved FG frames softly below horizon."
                } else {
                    "No FG frames in this session (enable FG during capture)."
                },
                checked = settings.dualZoneFgBlend && fgFrameCount > 0,
                enabled = fgFrameCount > 0,
                accentColor = ExpSky,
                onCheckedChange = { onUpdateSettings(settings.copy(dualZoneFgBlend = it)) }
            )
            if (settings.dualZoneFgBlend && fgFrameCount > 0) {
                StudioSlider(
                    label = "HORIZON SPLIT LINE",
                    valueText = "${(settings.dualZoneHorizon * 100).toInt()}%",
                    guide = "Blue line in preview marks sky-to-foreground feather.",
                    value = settings.dualZoneHorizon,
                    range = 0.35f..0.85f,
                    onValueChange = { onUpdateSettings(settings.copy(dualZoneHorizon = it)) }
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
                            fontFamily = GeistMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (selected) ExpTextPrimary else ExpTextMuted
                        )
                    }
                }
            }
            GuideBanner(text = settings.speedRampType.fieldGuide)
        }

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
    }
}

@Composable
private fun StarTrailExportTab(
    settings: ExportSettings,
    frameCount: Int,
    fgFrameCount: Int,
    onUpdateSettings: (ExportSettings) -> Unit
) {
    val maxTrim = (frameCount - 10).coerceAtLeast(0).coerceAtMost(200)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioSection("STAR TRAIL MODE") {
            ToggleRow("STYLE", StarTrailMode.entries, settings.starTrailMode, { it.label }) {
                onUpdateSettings(settings.copy(starTrailMode = it))
            }
            GuideBanner(text = settings.starTrailMode.guide)
            ToggleRow("FPS", listOf(24, 30, 60), settings.starTrailFps, { "${it}fps" }) {
                onUpdateSettings(settings.copy(starTrailFps = it))
            }
            ToggleRow("RES", ExportResolution.entries, settings.resolution, { it.label }) {
                onUpdateSettings(settings.copy(resolution = it))
            }
        }

        StudioSection("TRAIL PHYSICS & SPEED") {
            StudioSlider(
                label = "VIDEO SPEED / PLAYBACK",
                valueText = String.format(Locale.US, "%.1f×", settings.starSpeedMult),
                guide = "Higher speed makes shorter, snappier star trail videos.",
                value = settings.starSpeedMult,
                range = 0.5f..4.0f,
                onValueChange = { onUpdateSettings(settings.copy(starSpeedMult = (it * 10f).roundToInt() / 10f)) }
            )
            if (settings.starTrailMode == StarTrailMode.COMET) {
                StudioSlider(
                    label = "COMET TAIL LENGTH",
                    valueText = "${(settings.cometTailLength * 100).toInt()}%",
                    guide = "Higher keeps longer fading streaks behind moving stars.",
                    value = settings.cometTailLength,
                    range = 0.25f..0.98f,
                    onValueChange = { onUpdateSettings(settings.copy(cometTailLength = it)) }
                )
            }
            StudioSlider(
                label = "SKY BRIGHTNESS CUTOFF",
                valueText = "${(settings.starBrightnessCutoff * 100).toInt()}%",
                guide = "Blocks dim sensor noise & light pollution haze before stacking.",
                value = settings.starBrightnessCutoff,
                range = 0f..0.55f,
                onValueChange = { onUpdateSettings(settings.copy(starBrightnessCutoff = it)) }
            )
            if (maxTrim > 0) {
                StudioSlider(
                    label = "SKIP BAD START FRAMES",
                    valueText = "${settings.starTrimStart}F",
                    guide = "Trims torch/shake frames from the beginning of the shoot.",
                    value = settings.starTrimStart.toFloat(),
                    range = 0f..maxTrim.toFloat(),
                    onValueChange = { onUpdateSettings(settings.copy(starTrimStart = it.roundToInt())) }
                )
            }
        }

        StudioSection("FOREGROUND MASK") {
            StudioSwitchRow(
                title = "SOFT HORIZON LOCK",
                subtitle = if (fgFrameCount > 0) {
                    "Uses clean saved FG frame below blue line so ground stays sharp."
                } else {
                    "Locks ground from first clean frame so foreground won't over-brighten."
                },
                checked = settings.starSoftFgMask,
                enabled = true,
                accentColor = ExpSky,
                onCheckedChange = { onUpdateSettings(settings.copy(starSoftFgMask = it)) }
            )
            if (settings.starSoftFgMask) {
                StudioSlider(
                    label = "HORIZON SPLIT LINE",
                    valueText = "${(settings.dualZoneHorizon * 100).toInt()}%",
                    guide = "Drag to align with trees, mountains, or tent roof.",
                    value = settings.dualZoneHorizon,
                    range = 0.35f..0.85f,
                    onValueChange = { onUpdateSettings(settings.copy(dualZoneHorizon = it)) }
                )
            }
        }
    }
}

@Composable
private fun ExportStatusBlock(
    progress: ExportProgress,
    onCancel: () -> Unit
) {
    if (progress.running) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = ExpWell, topBorderAlpha = 0.24f)
                .border(1.dp, ExpVermilion.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                .grailAmbientShimmer(enabled = true, tint = ExpVermilion, alpha = 0.08f)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = progress.statusText,
                    fontFamily = GeistMono,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = ExpTextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${(progress.fraction * 100).toInt()}%",
                    style = TextStyle(
                        fontFamily = GeistMono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ExpVermilion,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
            PhysicsProgressBar(
                fraction = progress.fraction.coerceIn(0f, 1f),
                color = ExpVermilion,
                trackColor = ExpActivePill,
                height = 6.dp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ExpChassis)
                    .border(1.dp, ExpVermilion.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onCancel),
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
                    fontFamily = GeistMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    color = ExpVermilion
                )
            }
        }
    } else if (progress.completed) {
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
                text = progress.statusText,
                fontFamily = GeistMono,
                fontSize = 12.sp,
                color = ExpEmerald
            )
        }
    } else if (progress.errorMessage != null) {
        GuideBanner(text = "Export error: ${progress.errorMessage}", accent = ExpVermilion)
    }
}

@Composable
private fun PrimaryStudioButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    bgColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .then(if (enabled) Modifier.bouncyClick(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = label,
            fontFamily = GeistMono,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            letterSpacing = 0.7.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(16.dp))
            .background(ExpTrack)
            .border(1.dp, ExpBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = GeistMono,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp,
                color = ExpTextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = subtitle, fontSize = 10.sp, color = ExpTextMuted)
        }
        Spacer(modifier = Modifier.width(8.dp))
        PhysicsSwitch(
            checked = checked,
            enabled = enabled,
            accentColor = accentColor,
            onCheckedChange = onCheckedChange
        )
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
            .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = ExpWell)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            fontFamily = GeistMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.9.sp,
            color = ExpTextMuted
        )
        GrailHairlineDivider()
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
            fontFamily = GeistMono,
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
                            fontFamily = GeistMono,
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
                fontFamily = GeistMono,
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
                        fontFamily = GeistMono,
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
        Spacer(modifier = Modifier.height(4.dp))
        GrailCinemaSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            accentColor = ExpSky,
            hapticDetents = 24
        )
    }
}
