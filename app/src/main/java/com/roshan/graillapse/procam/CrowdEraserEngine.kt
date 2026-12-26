package com.roshan.graillapse.procam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import com.roshan.graillapse.camera.Camera2Controller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Arrays
import kotlin.coroutines.coroutineContext
import kotlin.math.min

/**
 * OOM-Proof 8-Strip Temporal Median Crowd Eraser Engine.
 * Saves burst JPEGs temporarily, decodes in 8 horizontal strips via BitmapRegionDecoder
 * (< 60 MB peak RAM), selects exact per-pixel R/G/B median across N frames, and cleans temp cache.
 */
object CrowdEraserEngine {

    private const val STRIP_COUNT = 8
    private const val MAX_LONG_EDGE = 3072

    suspend fun run(
        context: Context,
        camera: Camera2Controller,
        config: ProCamModeConfig,
        exposureNs: Long,
        iso: Int,
        focusDiopters: Float,
        onStatus: (completed: Int, total: Int, status: String) -> Unit
    ): ProCamResult = withContext(Dispatchers.IO) {
        val lens = camera.getActiveLens() ?: error("Camera not ready")
        val count = config.eraserFrames.coerceIn(5, 11)
        val clampedExp = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        val clampedIso = iso.coerceIn(lens.minIso, lens.maxIso)
        camera.prepareForProCamCapture(clampedExp, clampedIso, focusDiopters, lockAwb = true)

        val folderName = ProCamSaveHelper.createRunFolderName(ProCamMode.CROWD_ERASER)
        val ts = ProCamSaveHelper.timestampTag()
        val fileName = "ERASER_$ts.jpg"
        val tempDir = File(context.cacheDir, "procam_eraser_$ts").apply { mkdirs() }

        val tempFiles = mutableListOf<File>()
        try {
            for (i in 0 until count) {
                coroutineContext.ensureActive()
                onStatus(i, count, "SHOT ${i + 1}/$count • WAITING FOR MOTION")
                val frame = camera.captureSingleFrame(
                    exposureNs = clampedExp,
                    iso = clampedIso,
                    captureRaw = false,
                    refreshPreview = false
                )
                val f = File(tempDir, "burst_$i.jpg").apply { writeBytes(frame.jpegBytes) }
                tempFiles.add(f)
                onStatus(i + 1, count, "CAPTURED ${i + 1}/$count")
                if (i < count - 1) {
                    delay(config.eraserGapMs.coerceIn(500L, 5000L))
                }
            }

            onStatus(count, count, "MEDIAN STACKING (8 STRIPS)…")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFiles.first().absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) error("Invalid burst dimensions")

            var sample = 1
            while (maxOf(rawW, rawH) / sample > MAX_LONG_EDGE) {
                sample *= 2
            }
            val outW = (rawW / sample).coerceAtLeast(1)
            val outH = (rawH / sample).coerceAtLeast(1)

            val decoders = tempFiles.mapNotNull { file ->
                runCatching { BitmapRegionDecoder.newInstance(file.absolutePath, false) }.getOrNull()
            }
            if (decoders.isEmpty()) error("Unable to open region decoders")

            val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val outTmp = File(tempDir, fileName)
            try {
                val stripRawH = (rawH + STRIP_COUNT - 1) / STRIP_COUNT
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val n = decoders.size
                val rSort = IntArray(n)
                val gSort = IntArray(n)
                val bSort = IntArray(n)
                val mid = n / 2

                for (s in 0 until STRIP_COUNT) {
                    coroutineContext.ensureActive()
                    val rawTop = s * stripRawH
                    if (rawTop >= rawH) break
                    val rawBottom = min(rawH, rawTop + stripRawH)
                    val rect = Rect(0, rawTop, rawW, rawBottom)

                    val strips = decoders.mapNotNull { dec ->
                        runCatching { dec.decodeRegion(rect, opts) }.getOrNull()
                    }
                    if (strips.isEmpty()) continue
                    val sw = strips.first().width
                    val sh = strips.first().height
                    val stripPixels = sw * sh

                    val buffers = Array(strips.size) { idx ->
                        val b = strips[idx]
                        val arr = IntArray(stripPixels)
                        if (b.width == sw && b.height == sh) {
                            b.getPixels(arr, 0, sw, 0, 0, sw, sh)
                        }
                        b.recycle()
                        arr
                    }

                    val outStrip = IntArray(stripPixels)
                    val validN = buffers.size
                    val validMid = validN / 2
                    for (p in 0 until stripPixels) {
                        for (k in 0 until validN) {
                            val c = buffers[k][p]
                            rSort[k] = (c shr 16) and 0xFF
                            gSort[k] = (c shr 8) and 0xFF
                            bSort[k] = c and 0xFF
                        }
                        Arrays.sort(rSort, 0, validN)
                        Arrays.sort(gSort, 0, validN)
                        Arrays.sort(bSort, 0, validN)
                        outStrip[p] = (0xFF shl 24) or
                            (rSort[validMid] shl 16) or
                            (gSort[validMid] shl 8) or
                            bSort[validMid]
                    }

                    val destY = rawTop / sample
                    val writeH = min(sh, outH - destY)
                    if (writeH > 0) {
                        outBitmap.setPixels(outStrip, 0, sw, 0, destY, min(sw, outW), writeH)
                    }
                    onStatus(count, count, "ERASING CROWD • STRIP ${s + 1}/$STRIP_COUNT")
                }

                FileOutputStream(outTmp).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                    fos.flush()
                }
            } finally {
                outBitmap.recycle()
                decoders.forEach { runCatching { it.recycle() } }
            }

            ProCamSaveHelper.copyExifToFile(tempFiles.first(), outTmp)
            val bytes = outTmp.readBytes()
            val uri = ProCamSaveHelper.saveJpegToDcim(context, folderName, fileName, bytes)
            val thumb = ProCamSaveHelper.decodeOrientedThumbnail(bytes)

            ProCamResult(
                mode = ProCamMode.CROWD_ERASER,
                outputUri = uri,
                folderLabel = folderName,
                fileName = fileName,
                previewThumb = thumb,
                summaryText = "$count-frame median crowd-free photo saved"
            )
        } finally {
            camera.resumeAutoPreview()
            tempDir.deleteRecursively()
        }
    }
}
