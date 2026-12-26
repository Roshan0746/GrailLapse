package com.roshan.graillapse.procam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.engine.HorizonSensor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Zero-OOM Streaming Live ND Accumulator Engine (ND8 / ND16 / ND32 / ND64).
 * Never holds multiple bitmaps in RAM: allocates ONE running R/G/B IntArray accumulator,
 * adds each frame directly, immediately recycles it, and skips any frame with >0.35° tripod bump.
 */
object LiveNdEngine {

    private const val MAX_LONG_EDGE = 2560
    private const val BUMP_DEG = 0.35f

    suspend fun run(
        context: Context,
        camera: Camera2Controller,
        horizonSensor: HorizonSensor,
        config: ProCamModeConfig,
        exposureNs: Long,
        iso: Int,
        focusDiopters: Float,
        onStatus: (completed: Int, total: Int, status: String, bumpWarn: String?) -> Unit
    ): ProCamResult = withContext(Dispatchers.IO) {
        val lens = camera.getActiveLens() ?: error("Camera not ready")
        val targetFrames = config.liveNdFrames.coerceIn(4, 64)
        val clampedExp = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        val clampedIso = iso.coerceIn(lens.minIso, lens.maxIso)
        camera.prepareForProCamCapture(clampedExp, clampedIso, focusDiopters, lockAwb = true)

        val folderName = ProCamSaveHelper.createRunFolderName(ProCamMode.LIVE_ND)
        val ts = ProCamSaveHelper.timestampTag()
        val fileName = "LIVE_ND_${targetFrames}F_$ts.jpg"
        val tempExifFile = File(context.cacheDir, "procam_nd_exif_$ts.jpg")

        val startRoll = horizonSensor.rollDegrees.value
        var width = 0
        var height = 0
        var rAcc: IntArray? = null
        var gAcc: IntArray? = null
        var bAcc: IntArray? = null
        var pxBuf: IntArray? = null
        var sampleSize = 1
        var validCount = 0
        var bumpedSkipped = 0
        var attempts = 0
        val maxAttempts = targetFrames + 12

        try {
            while (validCount < targetFrames && attempts < maxAttempts) {
                coroutineContext.ensureActive()
                attempts++

                val rollBefore = horizonSensor.rollDegrees.value
                val frame = camera.captureSingleFrame(
                    exposureNs = clampedExp,
                    iso = clampedIso,
                    captureRaw = false,
                    refreshPreview = false
                )
                val rollAfter = horizonSensor.rollDegrees.value
                val maxDelta = maxOf(abs(rollBefore - startRoll), abs(rollAfter - startRoll))

                if (validCount > 0 && maxDelta > BUMP_DEG) {
                    bumpedSkipped++
                    onStatus(
                        validCount,
                        targetFrames,
                        "ND$targetFrames • $validCount/$targetFrames",
                        "TRIPOD BUMP ${String.format("%.2f°", maxDelta)} — FRAME SKIPPED"
                    )
                    continue
                }

                if (validCount == 0) {
                    tempExifFile.writeBytes(frame.jpegBytes)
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

                if (rAcc == null) {
                    width = bmp.width
                    height = bmp.height
                    val n = width * height
                    rAcc = IntArray(n)
                    gAcc = IntArray(n)
                    bAcc = IntArray(n)
                    pxBuf = IntArray(n)
                }

                if (bmp.width == width && bmp.height == height) {
                    val buf = pxBuf ?: continue
                    val rArr = rAcc ?: continue
                    val gArr = gAcc ?: continue
                    val bArr = bAcc ?: continue
                    bmp.getPixels(buf, 0, width, 0, 0, width, height)
                    for (i in buf.indices) {
                        val c = buf[i]
                        rArr[i] += (c shr 16) and 0xFF
                        gArr[i] += (c shr 8) and 0xFF
                        bArr[i] += c and 0xFF
                    }
                    validCount++
                }
                bmp.recycle()

                val warn = if (bumpedSkipped > 0) "$bumpedSkipped bumped frame(s) skipped" else null
                onStatus(validCount, targetFrames, "ND$targetFrames • $validCount/$targetFrames", warn)
            }

            if (validCount == 0 || rAcc == null || gAcc == null || bAcc == null || pxBuf == null) {
                error("No valid frames captured for Live ND")
            }

            onStatus(validCount, targetFrames, "AVERAGING $validCount FRAMES…", null)
            val outBuf = pxBuf
            val inv = 1f / validCount
            for (i in outBuf.indices) {
                val r = (rAcc[i] * inv).toInt().coerceIn(0, 255)
                val g = (gAcc[i] * inv).toInt().coerceIn(0, 255)
                val b = (bAcc[i] * inv).toInt().coerceIn(0, 255)
                outBuf[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }

            val outBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val outTmp = File(context.cacheDir, "procam_nd_out_$ts.jpg")
            try {
                outBitmap.setPixels(outBuf, 0, width, 0, 0, width, height)
                FileOutputStream(outTmp).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                    fos.flush()
                }
            } finally {
                outBitmap.recycle()
            }

            if (tempExifFile.exists()) {
                ProCamSaveHelper.copyExifToFile(tempExifFile, outTmp)
            }
            val finalBytes = outTmp.readBytes()
            val uri = ProCamSaveHelper.saveJpegToDcim(context, folderName, fileName, finalBytes)
            val thumb = ProCamSaveHelper.decodeOrientedThumbnail(finalBytes)
            outTmp.delete()

            ProCamResult(
                mode = ProCamMode.LIVE_ND,
                outputUri = uri,
                folderLabel = folderName,
                fileName = fileName,
                previewThumb = thumb,
                summaryText = "Live ND$validCount silk photo saved"
            )
        } finally {
            camera.resumeAutoPreview()
            tempExifFile.delete()
        }
    }
}
