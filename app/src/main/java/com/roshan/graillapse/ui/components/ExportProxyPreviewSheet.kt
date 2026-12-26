package com.roshan.graillapse.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roshan.graillapse.engine.ExportSettings
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.studio.CubeLutParser
import com.roshan.graillapse.studio.DeflickerAnalyzer
import com.roshan.graillapse.studio.FrameStreamDecoder
import com.roshan.graillapse.studio.GlRendererPipeline
import com.roshan.graillapse.studio.WindStabilizer
import com.roshan.graillapse.ui.theme.GeistMono
import com.roshan.graillapse.ui.theme.GeistSans
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

private val PxChassis = Color(0xEE0E0F11)
private val PxWell = Color(0xFF17181B)
private val PxBorder = Color(0x26FFFFFF)
private val PxText = Color(0xFFF5F5F7)
private val PxMuted = Color(0xFF838892)
private val PxEmerald = Color(0xFF22C55E)
private val PxSky = Color(0xFF38BDF8)

private data class ProxyPair(val raw: Bitmap, val graded: Bitmap)

/**
 * 15 / 20 FPS Proxy Preview Sheet inside Export Studio:
 * - Decodes max 720p RGB_565 frames into a <= 6 frame ring buffer (< 12 MB RAM).
 * - Runs the exact GlRendererPipeline shader (.cube LUT, deflicker, wind stabilization, contrast/warmth)
 *   on a dedicated single-thread EGL Pbuffer context.
 * - Releases every proxy Bitmap and GL buffer immediately on dismiss.
 */
@Composable
fun ExportProxyPreviewSheet(
    sessionId: String,
    frameFiles: List<File>,
    settings: ExportSettings,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val maxIdx = (frameFiles.size - 1).coerceAtLeast(0)
    var currentIdx by remember(frameFiles.size) { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    var targetFps by remember { mutableIntStateOf(15) }
    val splitRatio = remember { mutableFloatStateOf(0.5f) }

    var rawFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    var gradedFrame by remember { mutableStateOf<ImageBitmap?>(null) }

    // Single-thread EGL context + tiny <=6-frame ring buffer (< 12 MB RAM)
    val glExecutor = remember { Executors.newSingleThreadExecutor() }
    val glDispatcher = remember(glExecutor) { glExecutor.asCoroutineDispatcher() }
    val ringLock = remember { Any() }
    val ringBuffer = remember { LinkedHashMap<Int, ProxyPair>(8, 0.75f, true) }
    val glRef = remember { mutableStateOf<GlRendererPipeline?>(null) }
    val disposed = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val stabilizer = remember { WindStabilizer() }
    val evCorrections = remember(sessionId, frameFiles.size, settings.deflickerStrength, settings.deflickerKeyframes) {
        val telemetry = runCatching { SessionStore(context).readTelemetry(sessionId) }.getOrDefault(emptyList())
        DeflickerAnalyzer.computeEvCorrections(
            telemetry = telemetry,
            frameCount = frameFiles.size,
            strength = settings.deflickerStrength,
            keyframes = settings.deflickerKeyframes
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            synchronized(ringLock) {
                ringBuffer.clear()
            }
            rawFrame = null
            gradedFrame = null
            runCatching {
                glExecutor.execute {
                    try {
                        runCatching { glRef.value?.release() }
                        glRef.value = null
                    } finally {
                        runCatching { glDispatcher.close() }
                    }
                }
            }.onFailure {
                runCatching { glDispatcher.close() }
            }
        }
    }

    // Invalidate ring buffer when grade/LUT/deflicker settings change
    LaunchedEffect(
        settings.lutPath,
        settings.lutStrength,
        settings.exposureTrimEv,
        settings.contrast,
        settings.warmth,
        settings.sharpen,
        settings.vignette,
        settings.deflickerStrength,
        settings.stabilizeWindShake
    ) {
        if (disposed.get()) return@LaunchedEffect
        synchronized(ringLock) {
            ringBuffer.clear()
        }
        withContext(glDispatcher) {
            if (disposed.get()) return@withContext
            val lutData = settings.lutPath?.let { runCatching { CubeLutParser.parseFile(it) }.getOrNull() }
            glRef.value?.loadLut(lutData)
        }
    }

    // Render currentIdx on single-thread GL Pbuffer pipeline
    LaunchedEffect(currentIdx, frameFiles.size, settings.lutPath, settings.exposureTrimEv, settings.contrast, settings.warmth, settings.deflickerStrength) {
        if (disposed.get()) return@LaunchedEffect
        val file = frameFiles.getOrNull(currentIdx) ?: return@LaunchedEffect
        val cached = synchronized(ringLock) { ringBuffer[currentIdx] }
        if (cached != null && !cached.raw.isRecycled && !cached.graded.isRecycled) {
            if (!disposed.get()) {
                rawFrame = cached.raw.asImageBitmap()
                gradedFrame = cached.graded.asImageBitmap()
            }
            return@LaunchedEffect
        }

        val pair = withContext(glDispatcher) {
            if (disposed.get()) return@withContext null
            val raw = FrameStreamDecoder.decodeProxyRgb565(file, maxEdge = 720) ?: return@withContext null
            if (disposed.get()) {
                runCatching { if (!raw.isRecycled) raw.recycle() }
                return@withContext null
            }
            val pw = (raw.width / 2) * 2
            val ph = (raw.height / 2) * 2
            val pipeline = glRef.value ?: GlRendererPipeline(null, pw.coerceAtLeast(16), ph.coerceAtLeast(16)).also {
                val lutData = settings.lutPath?.let { p -> runCatching { CubeLutParser.parseFile(p) }.getOrNull() }
                it.loadLut(lutData)
                glRef.value = it
            }
            val (stabX, stabY) = if (settings.stabilizeWindShake) stabilizer.estimateUvOffset(raw) else 0f to 0f
            val deflickerEv = evCorrections.getOrNull(currentIdx) ?: 0f
            val normProg = if (frameFiles.size > 1) currentIdx.toFloat() / (frameFiles.size - 1) else 0f
            val graded = runCatching {
                pipeline.renderProxyBitmap(
                    bitmap = raw,
                    deflickerEv = deflickerEv,
                    settings = settings,
                    normalizedProgress = normProg,
                    stabOffsetX = stabX,
                    stabOffsetY = stabY,
                    resetTrail = !playing
                )
            }.getOrNull()
            if (graded == null) {
                runCatching { if (!raw.isRecycled) raw.recycle() }
                return@withContext null
            }
            if (disposed.get()) {
                runCatching { if (!raw.isRecycled) raw.recycle() }
                runCatching { if (!graded.isRecycled) graded.recycle() }
                return@withContext null
            }
            ProxyPair(raw, graded)
        } ?: return@LaunchedEffect

        if (disposed.get()) {
            runCatching { if (!pair.raw.isRecycled) pair.raw.recycle() }
            runCatching { if (!pair.graded.isRecycled) pair.graded.recycle() }
            return@LaunchedEffect
        }
        synchronized(ringLock) {
            if (disposed.get()) return@synchronized
            while (ringBuffer.size >= 6) {
                val eldestKey = ringBuffer.keys.firstOrNull() ?: break
                ringBuffer.remove(eldestKey)
            }
            ringBuffer[currentIdx] = pair
        }
        if (!disposed.get()) {
            rawFrame = pair.raw.asImageBitmap()
            gradedFrame = pair.graded.asImageBitmap()
        }
    }

    // Strict 15 FPS (66.7ms) / 20 FPS (50ms) playback loop
    LaunchedEffect(playing, targetFps, frameFiles.size) {
        if (!playing || frameFiles.size <= 1) return@LaunchedEffect
        val frameDelayMs = if (targetFps >= 20) 50L else 67L
        while (playing) {
            delay(frameDelayMs)
            currentIdx = if (currentIdx >= maxIdx) 0 else currentIdx + 1
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .grailSpecularCard(cornerRadius = 22.dp, surfaceColor = PxChassis, topBorderAlpha = 0.24f)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ProxyHeaderRow(
            currentIdx = currentIdx,
            total = frameFiles.size,
            targetFps = targetFps,
            onToggleFps = { targetFps = if (targetFps == 15) 20 else 15 },
            onDismiss = onDismiss
        )

        ProxyBeforeAfterViewport(
            rawBitmap = rawFrame,
            gradedBitmap = gradedFrame,
            splitRatio = splitRatio
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (playing) PxSky.copy(alpha = 0.22f) else PxWell)
                    .border(1.dp, if (playing) PxSky else PxBorder, CircleShape)
                    .bouncyClick { playing = !playing },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = if (playing) PxSky else PxText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                GrailCinemaSlider(
                    value = currentIdx.toFloat(),
                    onValueChange = {
                        playing = false
                        currentIdx = it.toInt().coerceIn(0, maxIdx)
                    },
                    valueRange = 0f..maxIdx.toFloat().coerceAtLeast(1f),
                    accentColor = PxSky
                )
            }
        }
    }
}

@Composable
private fun ProxyHeaderRow(
    currentIdx: Int,
    total: Int,
    targetFps: Int,
    onToggleFps: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("PROXY PREVIEW (GL SHADER)", fontFamily = GeistSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PxText)
            Text(
                text = String.format(Locale.US, "FRAME %03d / %03d  •  720P RING", currentIdx + 1, total.coerceAtLeast(1)),
                style = TextStyle(fontFamily = GeistMono, fontSize = 9.5.sp, color = PxMuted, fontFeatureSettings = "tnum")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(PxWell)
                    .border(1.dp, PxSky.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .bouncyClick(onClick = onToggleFps)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("${targetFps} FPS", fontFamily = GeistMono, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = PxSky)
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(PxWell)
                    .border(1.dp, PxBorder, CircleShape)
                    .bouncyClick(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close Preview", tint = PxText, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ProxyBeforeAfterViewport(
    rawBitmap: ImageBitmap?,
    gradedBitmap: ImageBitmap?,
    splitRatio: androidx.compose.runtime.MutableFloatState
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val w = size.width.coerceAtLeast(1)
                    splitRatio.floatValue = (splitRatio.floatValue + dragAmount / w).coerceIn(0.06f, 0.94f)
                }
            }
    ) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }

        gradedBitmap?.let { bmp ->
            Image(bitmap = bmp, contentDescription = "After", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        rawBitmap?.let { bmp ->
            Image(
                bitmap = bmp,
                contentDescription = "Before",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * splitRatio.floatValue) {
                            this@drawWithContent.drawContent()
                        }
                    }
            )
        }

        Box(
            modifier = Modifier
                .graphicsLayer { translationX = splitRatio.floatValue * wPx - 1.dp.toPx() }
                .width(2.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.9f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { translationX = splitRatio.floatValue * wPx }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-58).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC0E0F11))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("BEFORE", fontFamily = GeistMono, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PxEmerald)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("AFTER", fontFamily = GeistMono, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            }
            Box(
                modifier = Modifier
                    .offset(x = (-12).dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(PxChassis)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("↔", fontFamily = GeistMono, fontSize = 10.sp, color = Color.White)
            }
        }
    }
}
