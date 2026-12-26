package com.roshan.graillapse.procam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.roshan.graillapse.camera.Camera2Controller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

/**
 * Real-time noise-gated LIGHTEN (max) Live Composite Engine.
 * Captures Frame 0 as locked dark base, then streams frames indefinitely at interval,
 * brightening only pixels above (baseLuma + glowThreshold) until user taps STOP.
 */
object LiveCompositeEngine {

    private const val MAX_LONG_EDGE = 2560

    suspend fun run(
        context: Context,
        camera: Camera2Controller,
        config: ProCamModeConfig,
        exposureNs: Long,
        iso: Int,
        focusDiopters: Float,
        onFramePreview: (count: Int, preview: Bitmap, status: String) -> Unit,
        onFinalSaved: (ProCamResult) -> Unit
    ) = withContext(Dispatchers.IO) {
        val lens = camera.getActiveLens() ?: error("Camera not ready")
        val clampedExp = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        val clampedIso = iso.coerceIn(lens.minIso, lens.maxIso)
        camera.prepareForProCamCapture(clampedExp, clampedIso, focusDiopters, lockAwb = true)

        val folderName = ProCamSaveHelper.createRunFolderName(ProCamMode.LIVE_COMPOSITE)
        val ts = ProCamSaveHelper.timestampTag()
        val fileName = "COMPOSITE_$ts.jpg"
        val tempExifFile = File(context.cacheDir, "procam_comp_exif_$ts.jpg")

        var width = 0
        var height = 0
        var accPixels: IntArray? = null
        var baseLuma: FloatArray? = null
        var framePixels: IntArray? = null
        var sampleSize = 1
        var rotDeg = 0f
        var frameCount = 0
        val glowThresh = config.glowSensitivity.deltaThreshold

        try {
            while (coroutineContext.isActive) {
                val iterStartMs = System.currentTimeMillis()
                val frame = camera.captureSingleFrame(
                    exposureNs = clampedExp,
                    iso = clampedIso,
                    captureRaw = false,
                    refreshPreview = false
                )

                if (frameCount == 0) {
                    tempExifFile.writeBytes(frame.jpegBytes)
                    rotDeg = runCatching {
                        val exif = ExifInterface(frame.jpegBytes.inputStream())
                        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    }.getOrDefault(0f)

                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(frame.jpegBytes, 0, frame.jpegBytes.size, bounds)
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > MAX_LONG_EDGE) {
                        sampleSize *= 2
                    }
                }

                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeByteArray(frame.jpegBytes, 0, frame.jpegBytes.size, opts)
                    ?: continue

                if (accPixels == null) {
                    width = bmp.width
                    height = bmp.height
                    val n = width * height
                    accPixels = IntArray(n)
                    baseLuma = FloatArray(n)
                    framePixels = IntArray(n)
                    bmp.getPixels(accPixels, 0, width, 0, 0, width, height)
                    val base = baseLuma
                    val acc = accPixels
                    for (i in 0 until n) {
                        val c = acc[i]
                        val r = (c shr 16) and 0xFF
                        val g = (c shr 8) and 0xFF
                        val b = c and 0xFF
                        base[i] = 0.299f * r + 0.587f * g + 0.114f * b
                    }
                    frameCount = 1
                } else if (bmp.width == width && bmp.height == height) {
                    val cur = framePixels ?: continue
                    val acc = accPixels ?: continue
                    val base = baseLuma ?: continue
                    bmp.getPixels(cur, 0, width, 0, 0, width, height)
                    for (i in cur.indices) {
                        val nc = cur[i]
                        val nr = (nc shr 16) and 0xFF
                        val ng = (nc shr 8) and 0xFF
                        val nb = nc and 0xFF
                        val lum = 0.299f * nr + 0.587f * ng + 0.114f * nb
                        if (lum > base[i] + glowThresh) {
                            val oc = acc[i]
                            val or = (oc shr 16) and 0xFF
                            val og = (oc shr 8) and 0xFF
                            val ob = oc and 0xFF
                            acc[i] = (0xFF shl 24) or
                                (maxOf(or, nr) shl 16) or
                                (maxOf(og, ng) shl 8) or
                                maxOf(ob, nb)
                        }
                    }
                    frameCount++
                }
                bmp.recycle()

                // Emit downscaled live composite preview bitmap for immediate feedback
                val acc = accPixels
                if (acc != null && width > 0 && height > 0) {
                    val fullBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    fullBmp.setPixels(acc, 0, width, 0, 0, width, height)
                    val previewW = 720
                    val previewH = (height.toFloat() / width * previewW).toInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(fullBmp, previewW, previewH, true)
                    fullBmp.recycle()
                    val previewOriented = if (rotDeg != 0f) {
                        val m = Matrix().apply { postRotate(rotDeg) }
                        val rot = Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, m, true)
                        if (rot != scaled) scaled.recycle()
                        rot
                    } else scaled
                    onFramePreview(frameCount, previewOriented, "LIGHTEN LIVE • $frameCount FRAMES")
                }

                val elapsed = System.currentTimeMillis() - iterStartMs
                val waitMs = (config.compositeIntervalMs - elapsed).coerceAtLeast(0L)
                if (waitMs > 0L) delay(waitMs)
            }
        } catch (ce: CancellationException) {
            // Normal user STOP — fall through to NonCancellable save
            throw ce
        } finally {
            withContext(NonCancellable) {
                camera.resumeAutoPreview()
                val acc = accPixels
                if (acc != null && frameCount >= 1 && width > 0 && height > 0) {
                    val outBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val outTmp = File(context.cacheDir, "procam_comp_out_$ts.jpg")
                    try {
                        outBmp.setPixels(acc, 0, width, 0, 0, width, height)
                        FileOutputStream(outTmp).use { fos ->
                            outBmp.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                            fos.flush()
                        }
                    } finally {
                        outBmp.recycle()
                    }
                    if (tempExifFile.exists()) {
                        ProCamSaveHelper.copyExifToFile(tempExifFile, outTmp)
                    }
                    val bytes = outTmp.readBytes()
                    val uri = ProCamSaveHelper.saveJpegToDcim(context, folderName, fileName, bytes)
                    val thumb = ProCamSaveHelper.decodeOrientedThumbnail(bytes)
                    outTmp.delete()
                    onFinalSaved(
                        ProCamResult(
                            mode = ProCamMode.LIVE_COMPOSITE,
                            outputUri = uri,
                            folderLabel = folderName,
                            fileName = fileName,
                            previewThumb = thumb,
                            summaryText = "Composite ($frameCount frames) saved"
                        )
                    )
                }
                tempExifFile.delete()
            }
        }
    }
}
