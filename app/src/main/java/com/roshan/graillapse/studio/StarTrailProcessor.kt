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
import com.roshan.graillapse.engine.SessionStore
import com.roshan.graillapse.engine.StarTrailMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * Dedicated Star Trail Studio processor:
 * 1) exportStarTrailVideo(): Animated MP4 (COMET fade, FULL ARC max(), or METEOR boost)
 *    with speed control, skip-start trim, brightness cutoff, and soft horizon FG lock.
 * 2) exportStarTrailJpg(): High-resolution stacked JPG saved directly to Pictures/GrailLapse.
 */
object StarTrailProcessor {

    suspend fun exportStarTrailVideo(
        context: Context,
        store: SessionStore,
        sessionId: String,
        settings: ExportSettings,
        onProgress: (ExportProgress) -> Unit
    ): ExportProgress = withContext(Dispatchers.Default) {
        val allFrames = store.listFrames(sessionId)
        val trim = settings.starTrimStart.coerceIn(0, (allFrames.size - 1).coerceAtLeast(0))
        val frames = if (trim > 0 && trim < allFrames.size) allFrames.drop(trim) else allFrames
        if (frames.isEmpty()) {
            return@withContext ExportProgress(
                running = false,
                errorMessage = "No frames left after Start Trim."
            )
        }

        val fgFrames = store.listForegroundFrames(sessionId)
        val (srcW, srcH) = FrameStreamDecoder.decodeDimensions(frames.first())
        val (outW, outH) = resolveOutputSize(srcW, srcH, settings)
        val totalPixels = outW * outH

        val speed = settings.starSpeedMult.coerceIn(0.5f, 4.0f)
        val outputCount = (frames.size / speed).roundToInt().coerceAtLeast(1)
        val fps = settings.starTrailFps.coerceIn(15, 60)

        val tempFile = File(context.cacheDir, "graillapse_startrail_${System.currentTimeMillis()}.mp4")
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var gl: GlRendererPipeline? = null
        var muxerStarted = false
        var trackIndex = -1

        val accPixels = IntArray(totalPixels)
        val curPixels = IntArray(totalPixels)
        var baseFgPixels: IntArray? = null
        val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)

        try {
            val mime = settings.codec.mimeType
            val format = MediaFormat.createVideoFormat(mime, outW, outH).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrateMbps.coerceIn(8, 80) * 1_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(mime)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            gl = GlRendererPipeline(inputSurface, outW, outH)

            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationNs = 1_000_000_000L / fps

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) codec?.signalEndOfInputStream()
                val enc = codec ?: return
                val mx = muxer ?: return
                while (true) {
                    val outIdx = enc.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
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
                            }
                            enc.releaseOutputBuffer(outIdx, false)
                            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                }
            }

            // Prepare optional soft FG mask base from dedicated FG frame or first sky frame
            if (settings.starSoftFgMask) {
                val fgSource = fgFrames.firstOrNull() ?: frames.first()
                val fgBmp = FrameStreamDecoder.decodeForTarget(fgSource, outW, outH)
                if (fgBmp != null) {
                    baseFgPixels = IntArray(totalPixels)
                    readScaledPixels(fgBmp, outW, outH, baseFgPixels)
                    fgBmp.recycle()
                }
            }

            val cutoff255 = (settings.starBrightnessCutoff.coerceIn(0f, 0.7f) * 255f).roundToInt()
            val tailDecay = settings.cometTailLength.coerceIn(0.20f, 0.985f)
            val horizonY = (outH * settings.dualZoneHorizon.coerceIn(0.35f, 0.85f)).roundToInt()
            val feather = (outH * 0.08f).roundToInt().coerceAtLeast(16)

            // Disable extra GL double-stacking since StarTrailProcessor owns the trail buffer
            val cleanGlSettings = settings.copy(
                fps = fps,
                starTrailLightenBlend = false,
                motionBlurTrail = 0f
            )

            var initialized = false
            for (outIdx in 0 until outputCount) {
                if (outIdx > 0 && outIdx % 180 == 0) System.gc()
                coroutineContext.ensureActive()

                val srcIdx = ((outIdx * speed).roundToInt()).coerceIn(0, frames.lastIndex)
                val decoded = FrameStreamDecoder.decodeForTarget(frames[srcIdx], outW, outH) ?: continue
                readScaledPixels(decoded, outW, outH, curPixels)
                decoded.recycle()

                if (!initialized) {
                    System.arraycopy(curPixels, 0, accPixels, 0, totalPixels)
                    initialized = true
                } else {
                    blendTrailFrame(
                        acc = accPixels,
                        cur = curPixels,
                        fgBase = baseFgPixels,
                        width = outW,
                        height = outH,
                        mode = settings.starTrailMode,
                        decay = tailDecay,
                        cutoff = cutoff255,
                        horizonY = horizonY,
                        feather = feather
                    )
                }

                outBitmap.setPixels(accPixels, 0, outW, 0, 0, outW, outH)
                val ptsNs = outIdx * frameDurationNs
                val frac = if (outputCount > 1) outIdx.toFloat() / (outputCount - 1) else 0f
                gl.renderFrame(
                    bitmap = outBitmap,
                    deflickerEv = 0f,
                    settings = cleanGlSettings,
                    normalizedProgress = frac,
                    presentationTimeNs = ptsNs
                )
                drainEncoder(endOfStream = false)

                if (outIdx % 3 == 0 || outIdx == outputCount - 1) {
                    onProgress(
                        ExportProgress(
                            running = true,
                            currentOutputFrame = outIdx + 1,
                            totalOutputFrames = outputCount,
                            statusText = "Stacking ${settings.starTrailMode.label} Star Trail @ ${fps}fps…"
                        )
                    )
                }
            }

            drainEncoder(endOfStream = true)
            gl.release()
            gl = null
            codec.stop()
            codec.release()
            codec = null
            if (muxerStarted) muxer.stop()
            muxer.release()
            muxer = null

            val savedUri = publishVideoToGallery(context, tempFile, sessionId, settings.starTrailMode, fps)
            tempFile.delete()

            ExportProgress(
                running = false,
                completed = true,
                currentOutputFrame = outputCount,
                totalOutputFrames = outputCount,
                statusText = "Star Trail saved → Movies/GrailLapse",
                outputUriString = savedUri?.toString()
            )
        } catch (_: CancellationException) {
            tempFile.delete()
            ExportProgress(running = false, cancelled = true, statusText = "Star Trail cancelled.")
        } catch (t: Throwable) {
            tempFile.delete()
            ExportProgress(
                running = false,
                errorMessage = t.message ?: "Star Trail render failed."
            )
        } finally {
            runCatching { outBitmap.recycle() }
            runCatching { gl?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
            runCatching { muxer?.release() }
        }
    }

    suspend fun exportStarTrailJpg(
        context: Context,
        store: SessionStore,
        sessionId: String,
        settings: ExportSettings,
        onProgress: (ExportProgress) -> Unit
    ): ExportProgress = withContext(Dispatchers.Default) {
        val allFrames = store.listFrames(sessionId)
        val trim = settings.starTrimStart.coerceIn(0, (allFrames.size - 1).coerceAtLeast(0))
        val frames = if (trim > 0 && trim < allFrames.size) allFrames.drop(trim) else allFrames
        if (frames.isEmpty()) {
            return@withContext ExportProgress(
                running = false,
                errorMessage = "No frames left after Start Trim."
            )
        }

        val fgFrames = store.listForegroundFrames(sessionId)
        val (srcW, srcH) = FrameStreamDecoder.decodeDimensions(frames.first())
        // High-res photo cap: keep memory safe on phones (~2560–3200px long side)
        val maxLong = if (settings.resolution.longSide >= 3840) 3200 else 2560
        val scale = if (maxOf(srcW, srcH) > maxLong) maxLong.toFloat() / maxOf(srcW, srcH) else 1f
        val outW = ((srcW * scale).roundToInt() / 2 * 2).coerceAtLeast(64)
        val outH = ((srcH * scale).roundToInt() / 2 * 2).coerceAtLeast(64)
        val totalPixels = outW * outH

        val accPixels = IntArray(totalPixels)
        val curPixels = IntArray(totalPixels)
        var baseFgPixels: IntArray? = null

        try {
            if (settings.starSoftFgMask) {
                val fgSource = fgFrames.firstOrNull() ?: frames.first()
                val fgBmp = FrameStreamDecoder.decodeForTarget(fgSource, outW, outH)
                if (fgBmp != null) {
                    baseFgPixels = IntArray(totalPixels)
                    readScaledPixels(fgBmp, outW, outH, baseFgPixels)
                    fgBmp.recycle()
                }
            }

            val cutoff255 = (settings.starBrightnessCutoff.coerceIn(0f, 0.7f) * 255f).roundToInt()
            val tailDecay = settings.cometTailLength.coerceIn(0.20f, 0.985f)
            val horizonY = (outH * settings.dualZoneHorizon.coerceIn(0.35f, 0.85f)).roundToInt()
            val feather = (outH * 0.08f).roundToInt().coerceAtLeast(16)

            // For huge sessions (>600 frames), step cleanly so photo stack finishes fast & crisp
            val stride = if (frames.size > 600) (frames.size / 450).coerceAtLeast(1) else 1
            val indices = (0 until frames.size step stride).toList()

            var initialized = false
            indices.forEachIndexed { step, idx ->
                if (step > 0 && step % 150 == 0) System.gc()
                coroutineContext.ensureActive()

                val decoded = FrameStreamDecoder.decodeForTarget(frames[idx], outW, outH) ?: return@forEachIndexed
                readScaledPixels(decoded, outW, outH, curPixels)
                decoded.recycle()

                if (!initialized) {
                    System.arraycopy(curPixels, 0, accPixels, 0, totalPixels)
                    initialized = true
                } else {
                    blendTrailFrame(
                        acc = accPixels,
                        cur = curPixels,
                        fgBase = baseFgPixels,
                        width = outW,
                        height = outH,
                        mode = settings.starTrailMode,
                        decay = tailDecay,
                        cutoff = cutoff255,
                        horizonY = horizonY,
                        feather = feather
                    )
                }

                if (step % 4 == 0 || step == indices.lastIndex) {
                    onProgress(
                        ExportProgress(
                            running = true,
                            currentOutputFrame = step + 1,
                            totalOutputFrames = indices.size,
                            statusText = "Building JPG stack (${step + 1}/${indices.size})…"
                        )
                    )
                }
            }

            val finalBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            finalBitmap.setPixels(accPixels, 0, outW, 0, 0, outW, outH)
            val uri = publishJpgToGallery(context, finalBitmap, sessionId, settings.starTrailMode)
            finalBitmap.recycle()

            ExportProgress(
                running = false,
                completed = true,
                currentOutputFrame = indices.size,
                totalOutputFrames = indices.size,
                statusText = "Photo saved → Pictures/GrailLapse",
                outputUriString = uri?.toString()
            )
        } catch (_: CancellationException) {
            ExportProgress(running = false, cancelled = true, statusText = "Photo stack cancelled.")
        } catch (t: Throwable) {
            ExportProgress(
                running = false,
                errorMessage = t.message ?: "JPG stack failed."
            )
        }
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

    private fun blendTrailFrame(
        acc: IntArray,
        cur: IntArray,
        fgBase: IntArray?,
        width: Int,
        height: Int,
        mode: StarTrailMode,
        decay: Float,
        cutoff: Int,
        horizonY: Int,
        feather: Int
    ) {
        val decayInt = (decay * 256f).roundToInt().coerceIn(0, 255)
        val hasFg = fgBase != null
        val fadeStart = (horizonY - feather).coerceAtLeast(0)
        val fadeEnd = (horizonY + feather).coerceAtMost(height)

        for (y in 0 until height) {
            val rowOff = y * width
            val groundLock = hasFg && y >= fadeEnd
            val inFeather = hasFg && y in fadeStart until fadeEnd
            val fgWeight = if (inFeather) {
                ((y - fadeStart).toFloat() / (fadeEnd - fadeStart).coerceAtLeast(1)).coerceIn(0f, 1f)
            } else 0f

            for (x in 0 until width) {
                val i = rowOff + x
                if (groundLock && fgBase != null) {
                    acc[i] = fgBase[i]
                    continue
                }

                val ap = acc[i]
                val cp = cur[i]

                val ar = (ap ushr 16) and 0xFF
                val ag = (ap ushr 8) and 0xFF
                val ab = ap and 0xFF

                val cr = (cp ushr 16) and 0xFF
                val cg = (cp ushr 8) and 0xFF
                val cb = cp and 0xFF

                val luma = (cr * 30 + cg * 59 + cb * 11) / 100
                val dr: Int
                val dg: Int
                val db: Int

                when (mode) {
                    StarTrailMode.FULL_ARC -> {
                        if (luma >= cutoff) {
                            dr = if (cr > ar) cr else ar
                            dg = if (cg > ag) cg else ag
                            db = if (cb > ab) cb else ab
                        } else {
                            dr = ar; dg = ag; db = ab
                        }
                    }
                    StarTrailMode.COMET -> {
                        val far = (ar * decayInt) ushr 8
                        val fag = (ag * decayInt) ushr 8
                        val fab = (ab * decayInt) ushr 8
                        val baseR = if (luma >= cutoff && cr > far) cr else far
                        val baseG = if (luma >= cutoff && cg > fag) cg else fag
                        val baseB = if (luma >= cutoff && cb > fab) cb else fab
                        dr = baseR
                        dg = baseG
                        db = baseB
                    }
                    StarTrailMode.METEOR -> {
                        val far = (ar * 238) ushr 8
                        val fag = (ag * 238) ushr 8
                        val fab = (ab * 238) ushr 8
                        val spike = luma > (cutoff + 90).coerceAtMost(240)
                        val br = if (spike) (cr + 35).coerceAtMost(255) else cr
                        val bg = if (spike) (cg + 35).coerceAtMost(255) else cg
                        val bb = if (spike) (cb + 35).coerceAtMost(255) else cb
                        dr = if (luma >= cutoff && br > far) br else far
                        dg = if (luma >= cutoff && bg > fag) bg else fag
                        db = if (luma >= cutoff && bb > fab) bb else fab
                    }
                }

                if (inFeather && fgBase != null) {
                    val fp = fgBase[i]
                    val fr = (fp ushr 16) and 0xFF
                    val fg = (fp ushr 8) and 0xFF
                    val fb = fp and 0xFF
                    val mr = (dr * (1f - fgWeight) + fr * fgWeight).roundToInt().coerceIn(0, 255)
                    val mg = (dg * (1f - fgWeight) + fg * fgWeight).roundToInt().coerceIn(0, 255)
                    val mb = (db * (1f - fgWeight) + fb * fgWeight).roundToInt().coerceIn(0, 255)
                    acc[i] = (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
                } else {
                    acc[i] = (0xFF shl 24) or (dr shl 16) or (dg shl 8) or db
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
                    val s = settings.resolution.shortSide.toFloat() / srcH.coerceAtLeast(1)
                    (srcW * s).roundToInt() to settings.resolution.shortSide
                } else {
                    val s = settings.resolution.shortSide.toFloat() / srcW.coerceAtLeast(1)
                    settings.resolution.shortSide to (srcH * s).roundToInt()
                }
            }
        }
        return ((rawW / 2) * 2).coerceAtLeast(16) to ((rawH / 2) * 2).coerceAtLeast(16)
    }

    private fun publishVideoToGallery(
        context: Context,
        mp4File: File,
        sessionId: String,
        mode: StarTrailMode,
        fps: Int
    ): Uri? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "GrailLapse_StarTrail_${mode.name}_${sessionId}_${fps}fps_$stamp.mp4"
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
            mp4File.inputStream().use { input -> input.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }

    private fun publishJpgToGallery(
        context: Context,
        bitmap: Bitmap,
        sessionId: String,
        mode: StarTrailMode
    ): Uri? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "GrailLapse_StarTrail_${mode.name}_${sessionId}_$stamp.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GrailLapse")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
