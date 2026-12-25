package com.roshan.graillapse.studio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.roshan.graillapse.engine.AspectPreset
import com.roshan.graillapse.engine.ExportProgress
import com.roshan.graillapse.engine.ExportSettings
import com.roshan.graillapse.engine.FgFrameMeta
import com.roshan.graillapse.engine.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Hardware-accelerated MediaCodec (H.264 / HEVC) + MediaMuxer MP4 exporter (v5.5.0)
 * delivering smooth 24 / 30 / 60 fps output with:
 * - 2-pass Holy Grail Deflicker
 * - Tripod Wind-Shake Micro-Stabilizer
 * - Software ND-Filter (gamma-linearized GPU frame-blending motion blur)
 * - Optional Dual-Zone Foreground horizon blending
 */
object VideoExporter60 {

    suspend fun exportSession(
        context: Context,
        store: SessionStore,
        sessionId: String,
        settings: ExportSettings,
        onProgress: (ExportProgress) -> Unit
    ): ExportProgress {
        val glDispatcher = Executors.newSingleThreadExecutor { r ->
            Thread(r, "GrailGL-Export").apply { isDaemon = true }
        }.asCoroutineDispatcher()
        return try {
            val primary = withContext(glDispatcher) {
        val allFrames = store.listFrames(sessionId)
        val spikeNames = if (settings.skipSpikeFrames) store.readSpikeFrameNames(sessionId) else emptySet()
        val filteredFrames = if (spikeNames.isNotEmpty()) {
            allFrames.filter { it.name !in spikeNames }
        } else {
            allFrames
        }
        val frames = if (filteredFrames.size >= 2) filteredFrames else allFrames
        if (frames.isEmpty()) {
            return@withContext ExportProgress(
                running = false,
                errorMessage = "No frames found in this session."
            )
        }

        val fgFrames = if (settings.dualZoneFgBlend) store.listForegroundFrames(sessionId) else emptyList()
        val fgLog = if (fgFrames.isNotEmpty()) store.readFgLog(sessionId) else emptyList()
        val fgByName = fgFrames.associateBy { it.name }

        val (srcW, srcH) = FrameStreamDecoder.decodeDimensions(frames.first())
        val (outW, outH) = resolveOutputSize(srcW, srcH, settings)

        val telemetry = store.readTelemetry(sessionId)
        val deflickerEvs = DeflickerAnalyzer.computeEvCorrections(
            telemetry = telemetry,
            frameCount = frames.size,
            strength = settings.deflickerStrength,
            keyframes = settings.deflickerKeyframes
        )

        val outputCount = frames.size
        val frameMap = SpeedRampCurve.buildFrameMap(
            sourceCount = frames.size,
            outputFrames = outputCount,
            rampType = settings.speedRampType,
            customStartSpeed = settings.customStartSpeed,
            customMidSpeed = settings.customMidSpeed,
            customEndSpeed = settings.customEndSpeed
        )

        val tempFile = File(context.cacheDir, "graillapse_export_${System.currentTimeMillis()}.mp4")
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var gl: GlRendererPipeline? = null
        var muxerStarted = false
        var trackIndex = -1
        var encodedSamples = 0

        val useFgBlend = settings.dualZoneFgBlend && fgFrames.isNotEmpty()
        var skyPixels: IntArray? = null
        var fgPixels: IntArray? = null
        var fgLoadedFile: String? = null
        var blendBitmap: Bitmap? = null
        val stabilizer = if (settings.stabilizeWindShake) WindStabilizer() else null

        try {
            val mime = settings.codec.mimeType
            val format = MediaFormat.createVideoFormat(mime, outW, outH).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrateMbps.coerceIn(8, 80) * 1_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, settings.fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(mime)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            gl = GlRendererPipeline(inputSurface, outW, outH)
            val lutData = settings.lutPath?.let { CubeLutParser.parseFile(it) }
            if (lutData != null) {
                gl.loadLut(lutData)
            }

            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationNs = 1_000_000_000L / settings.fps.coerceAtLeast(1)

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec?.signalEndOfInputStream()
                val enc = codec ?: return
                val mx = muxer ?: return
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!muxerStarted) { "Format changed twice" }
                            trackIndex = mx.addTrack(enc.outputFormat)
                            mx.start()
                            muxerStarted = true
                        }
                        outIdx >= 0 -> {
                            val data = enc.getOutputBuffer(outIdx) ?: continue
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size > 0 && muxerStarted) {
                                data.position(bufferInfo.offset)
                                data.limit(bufferInfo.offset + bufferInfo.size)
                                mx.writeSampleData(trackIndex, data, bufferInfo)
                                encodedSamples += 1
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                }
            }

            var lastDecodedIdx = -1
            var lastBitmap: Bitmap? = null
            var lastStabOffset = 0f to 0f

            if (useFgBlend) {
                skyPixels = IntArray(outW * outH)
                fgPixels = IntArray(outW * outH)
                blendBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            }

            data class DecodedSlot(val srcIdx: Int, val bitmap: Bitmap?)
            val decodeChannel = Channel<DecodedSlot>(capacity = 4)

            coroutineScope {
                val producer = launch(Dispatchers.IO) {
                    var prevSrc = -1
                    try {
                        for (j in 0 until outputCount) {
                            coroutineContext.ensureActive()
                            val idx = frameMap[j].roundToInt().coerceIn(0, frames.lastIndex)
                            if (idx != prevSrc) {
                                val bmp = FrameStreamDecoder.decodeForTarget(frames[idx], outW, outH)
                                prevSrc = idx
                                decodeChannel.send(DecodedSlot(idx, bmp))
                            }
                        }
                    } finally {
                        decodeChannel.close()
                    }
                }

                try {
                    for (i in 0 until outputCount) {
                        if (i > 0 && i % 250 == 0) {
                            System.gc()
                        }
                        coroutineContext.ensureActive()
                        val srcIdx = frameMap[i].roundToInt().coerceIn(0, frames.lastIndex)
                        if (srcIdx != lastDecodedIdx || lastBitmap == null) {
                            val slot = decodeChannel.receiveCatching().getOrNull() ?: break
                            lastBitmap?.recycle()
                            lastBitmap = slot.bitmap
                            lastDecodedIdx = slot.srcIdx
                            val bmp = lastBitmap
                            if (stabilizer != null && bmp != null) {
                                lastStabOffset = stabilizer.estimateUvOffset(bmp)
                            }
                        }
                        val rawSkyBmp = lastBitmap ?: continue

                var renderBmp = rawSkyBmp
                if (useFgBlend && skyPixels != null && fgPixels != null && blendBitmap != null) {
                    val chosenFg = resolveNearestFgFile(srcIdx + 1, fgFrames, fgLog, fgByName)
                    if (chosenFg != null) {
                        if (chosenFg.absolutePath != fgLoadedFile) {
                            val decodedFg = runCatching {
                                FrameStreamDecoder.decodeForTarget(chosenFg, outW, outH)
                            }.getOrNull()
                            if (decodedFg != null) {
                                readScaledPixels(decodedFg, outW, outH, fgPixels)
                                decodedFg.recycle()
                                fgLoadedFile = chosenFg.absolutePath
                            }
                        }
                        if (fgLoadedFile != null) {
                            runCatching {
                                readScaledPixels(rawSkyBmp, outW, outH, skyPixels)
                                compositeHorizonBlend(
                                    sky = skyPixels,
                                    fg = fgPixels,
                                    width = outW,
                                    height = outH,
                                    horizonNorm = settings.dualZoneHorizon
                                )
                                blendBitmap.setPixels(skyPixels, 0, outW, 0, 0, outW, outH)
                                renderBmp = blendBitmap
                            }
                        }
                    }
                }

                val ptsNs = i * frameDurationNs
                val progressFrac = if (outputCount > 1) i.toFloat() / (outputCount - 1) else 0f
                val localVelocity = if (i > 0) kotlin.math.abs(frameMap[i] - frameMap[i - 1]) else 1f
                val adaptiveTrail = if (settings.adaptiveMotionBlur && settings.motionBlurTrail > 0.01f) {
                    val scale = (0.72f + (localVelocity.coerceIn(0.4f, 2.5f) - 1f) * 0.28f).coerceIn(0.55f, 1.35f)
                    (settings.motionBlurTrail * scale).coerceIn(0f, 0.92f)
                } else {
                    null
                }
                gl.renderFrame(
                    bitmap = renderBmp,
                    deflickerEv = deflickerEvs.getOrElse(srcIdx) { 0f },
                    settings = settings,
                    normalizedProgress = progressFrac,
                    presentationTimeNs = ptsNs,
                    stabOffsetX = lastStabOffset.first,
                    stabOffsetY = lastStabOffset.second,
                    trailWeightOverride = adaptiveTrail
                )
                drainEncoder(endOfStream = false)

                        if (i % 3 == 0 || i == outputCount - 1) {
                            val fgTag = if (useFgBlend) " +FG" else ""
                            val stabTag = if (settings.stabilizeWindShake) " +STAB" else ""
                            onProgress(
                                ExportProgress(
                                    running = true,
                                    currentOutputFrame = i + 1,
                                    totalOutputFrames = outputCount,
                                    statusText = "Rendering ${settings.fps}fps ${settings.resolution.label}$fgTag$stabTag…"
                                )
                            )
                        }
                    }
                } finally {
                    producer.cancel()
                    while (true) {
                        val leftover = decodeChannel.tryReceive().getOrNull() ?: break
                        runCatching { leftover.bitmap?.recycle() }
                    }
                }
            }

            lastBitmap?.recycle()
            drainEncoder(endOfStream = true)

            gl.release()
            gl = null
            codec.stop()
            codec.release()
            codec = null
            if (muxerStarted) muxer.stop()
            muxer.release()
            muxer = null

            if (!muxerStarted || encodedSamples <= 0 || tempFile.length() < 8_192L) {
                tempFile.delete()
                return@withContext ExportProgress(
                    running = false,
                    errorMessage = "Encoder wrote 0 video frames. Try 1080p H.264."
                )
            }

            val savedUri = publishToGallery(context, tempFile, sessionId, settings.fps)
            tempFile.delete()

            ExportProgress(
                running = false,
                completed = true,
                currentOutputFrame = outputCount,
                totalOutputFrames = outputCount,
                statusText = "Saved to Gallery → Movies/GrailLapse ($encodedSamples frames)",
                outputUriString = savedUri?.toString()
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            ExportProgress(running = false, cancelled = true, statusText = "Export cancelled.")
        } catch (t: Throwable) {
            tempFile.delete()
            ExportProgress(
                running = false,
                errorMessage = t.message ?: "Export failed on this codec/resolution."
            )
        } finally {
            runCatching { blendBitmap?.recycle() }
            runCatching { gl?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
            }
            if (primary.completed || primary.cancelled ||
                (settings.codec == com.roshan.graillapse.engine.ExportCodec.H264 &&
                    settings.resolution == com.roshan.graillapse.engine.ExportResolution.FHD_1080P)
            ) {
                primary
            } else {
                val fallback = settings.copy(
                    codec = com.roshan.graillapse.engine.ExportCodec.H264,
                    resolution = com.roshan.graillapse.engine.ExportResolution.FHD_1080P
                )
                onProgress(ExportProgress(running = true, statusText = "Retrying with compatible H.264 1080p…"))
                exportSession(context, store, sessionId, fallback, onProgress)
            }
        } finally {
            runCatching { glDispatcher.close() }
        }
    }

    private fun resolveNearestFgFile(
        skyIndex1Based: Int,
        fgFrames: List<File>,
        fgLog: List<FgFrameMeta>,
        fgByName: Map<String, File>
    ): File? {
        if (fgLog.isNotEmpty()) {
            val match = fgLog.lastOrNull { it.skyFrameIndex <= skyIndex1Based } ?: fgLog.first()
            return fgByName[match.fileName] ?: fgFrames.firstOrNull()
        }
        return fgFrames.firstOrNull()
    }

    private fun readScaledPixels(src: Bitmap, outW: Int, outH: Int, dst: IntArray) {
        if (src.width == outW && src.height == outH) {
            src.getPixels(dst, 0, outW, 0, 0, outW, outH)
        } else {
            val scaled = Bitmap.createScaledBitmap(src, outW, outH, true)
            scaled.getPixels(dst, 0, outW, 0, 0, outW, outH)
            if (scaled !== src) scaled.recycle()
        }
    }

    private fun compositeHorizonBlend(
        sky: IntArray,
        fg: IntArray,
        width: Int,
        height: Int,
        horizonNorm: Float
    ) {
        val horizonY = (height * horizonNorm.coerceIn(0.35f, 0.85f)).roundToInt()
        val feather = (height * 0.08f).roundToInt().coerceAtLeast(16)
        val fadeStart = (horizonY - feather).coerceAtLeast(0)
        val fadeEnd = (horizonY + feather).coerceAtMost(height)

        for (y in fadeStart until height) {
            val rowOff = y * width
            if (y >= fadeEnd) {
                System.arraycopy(fg, rowOff, sky, rowOff, width)
            } else {
                val w = ((y - fadeStart).toFloat() / (fadeEnd - fadeStart).coerceAtLeast(1)).coerceIn(0f, 1f)
                val invW = 1f - w
                for (x in 0 until width) {
                    val i = rowOff + x
                    val sp = sky[i]
                    val fp = fg[i]
                    val sr = (sp ushr 16) and 0xFF
                    val sg = (sp ushr 8) and 0xFF
                    val sb = sp and 0xFF
                    val fr = (fp ushr 16) and 0xFF
                    val fgc = (fp ushr 8) and 0xFF
                    val fb = fp and 0xFF
                    val mr = (sr * invW + fr * w).roundToInt().coerceIn(0, 255)
                    val mg = (sg * invW + fgc * w).roundToInt().coerceIn(0, 255)
                    val mb = (sb * invW + fb * w).roundToInt().coerceIn(0, 255)
                    sky[i] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                }
            }
        }
    }

    private fun resolveOutputSize(srcW: Int, srcH: Int, settings: ExportSettings): Pair<Int, Int> {
        val (rawW, rawH) = when (settings.aspectPreset) {
            AspectPreset.RATIO_16_9 -> settings.resolution.longSide to settings.resolution.shortSide
            AspectPreset.RATIO_9_16 -> settings.resolution.shortSide to settings.resolution.longSide
            AspectPreset.ORIGINAL -> {
                if (srcW >= srcH) {
                    val scale = settings.resolution.shortSide.toFloat() / srcH.coerceAtLeast(1)
                    (srcW * scale).roundToInt() to settings.resolution.shortSide
                } else {
                    val scale = settings.resolution.shortSide.toFloat() / srcW.coerceAtLeast(1)
                    settings.resolution.shortSide to (srcH * scale).roundToInt()
                }
            }
        }
        val alignedW = (rawW / 16) * 16
        val alignedH = (rawH / 16) * 16
        return alignedW.coerceAtLeast(16) to alignedH.coerceAtLeast(16)
    }

    private fun publishToGallery(
        context: Context,
        mp4File: File,
        sessionId: String,
        fps: Int
    ): Uri? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "GrailLapse_${sessionId}_${fps}fps_$stamp.mp4"

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/GrailLapse")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null

        resolver.openOutputStream(uri)?.use { out ->
            mp4File.inputStream().use { input ->
                input.copyTo(out)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
