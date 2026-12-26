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
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hardware Diopter Focus-Stepping Stack Engine:
 * - Verifies lens supports manual focus (minFocusDistanceDiopters > 0f).
 * - Steps LENS_FOCUS_DISTANCE evenly in diopters from near distance to 0.0f (∞).
 * - Saves all crisp focus slices + computes feathered Laplacian sharpness-weighted FOCUS_MERGED.jpg.
 */
object FocusStackEngine {

    private const val MAX_LONG_EDGE = 3072
    private const val MAP_MAX_DIM = 480
    private const val STRIP_COUNT = 8

    suspend fun run(
        context: Context,
        camera: Camera2Controller,
        config: ProCamModeConfig,
        exposureNs: Long,
        iso: Int,
        onStatus: (completed: Int, total: Int, status: String) -> Unit
    ): ProCamResult = withContext(Dispatchers.IO) {
        val lens = camera.getActiveLens() ?: error("Camera not ready")
        if (lens.minFocusDistanceDiopters <= 0.05f) {
            error("Fixed-focus lens detected — Focus Stack requires an AF/MF focusable lens")
        }

        val count = config.focusSlices.coerceIn(3, 15)
        val clampedExp = exposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        val clampedIso = iso.coerceIn(lens.minIso, lens.maxIso)
        val nearDiopters = (lens.minFocusDistanceDiopters * config.focusSpan.startRatio)
            .coerceIn(0.1f, lens.minFocusDistanceDiopters)

        val folderName = ProCamSaveHelper.createRunFolderName(ProCamMode.FOCUS_STACK)
        val tempDir = File(context.cacheDir, "procam_focus_${System.currentTimeMillis()}").apply { mkdirs() }
        val sliceFiles = mutableListOf<File>()

        try {
            for (i in 0 until count) {
                coroutineContext.ensureActive()
                val frac = if (count == 1) 1f else i.toFloat() / (count - 1).toFloat()
                val diopters = (nearDiopters * (1f - frac)).coerceAtLeast(0f)

                camera.prepareForProCamCapture(
                    exposureNs = clampedExp,
                    iso = clampedIso,
                    focusDiopters = diopters,
                    lockAwb = true
                )
                // Allow AF voice-coil motor to settle cleanly on the diopter plane
                delay(150L)

                val distLabel = if (diopters <= 0.05f) "∞" else String.format(Locale.US, "%.2fD", diopters)
                onStatus(i, count, "SLICE ${i + 1}/$count ($distLabel)")

                val frame = camera.captureSingleFrame(
                    exposureNs = clampedExp,
                    iso = clampedIso,
                    captureRaw = false,
                    refreshPreview = false
                )
                val sliceName = String.format(Locale.US, "FOCUS_SLICE_%02d.jpg", i + 1)
                val tmp = File(tempDir, sliceName).apply { writeBytes(frame.jpegBytes) }
                sliceFiles.add(tmp)
                ProCamSaveHelper.saveJpegToDcim(context, folderName, sliceName, frame.jpegBytes)
                onStatus(i + 1, count, "SAVED $sliceName")
            }

            onStatus(count, count, "COMPUTING FEATHERED FOCUS MERGE…")
            val mergedTmp = File(tempDir, "FOCUS_MERGED.jpg")
            mergeSlicesFeathered(sliceFiles, mergedTmp) { frac ->
                onStatus(count, count, "MERGING FOCUS ${(frac * 100).toInt()}%")
            }

            val mergedBytes = mergedTmp.readBytes()
            val uri = ProCamSaveHelper.saveJpegToDcim(context, folderName, "FOCUS_MERGED.jpg", mergedBytes)
            val thumb = ProCamSaveHelper.decodeOrientedThumbnail(mergedBytes)

            ProCamResult(
                mode = ProCamMode.FOCUS_STACK,
                outputUri = uri,
                folderLabel = folderName,
                fileName = "FOCUS_MERGED.jpg",
                previewThumb = thumb,
                summaryText = "$count focus slices + FOCUS_MERGED.jpg saved"
            )
        } finally {
            camera.resumeAutoPreview()
            tempDir.deleteRecursively()
        }
    }

    private suspend fun mergeSlicesFeathered(
        sliceFiles: List<File>,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sliceFiles.first().absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) error("Invalid focus slice dimensions")

        // 1) Build feathered Laplacian sharpness weight maps at compact MAP_MAX_DIM scale
        var mapW = 0
        var mapH = 0
        val energyMaps = sliceFiles.map { file ->
            coroutineContext.ensureActive()
            val tiny = ProCamSaveHelper.decodeFileBounded(file, MAP_MAX_DIM)
                ?: error("Failed decoding focus map")
            if (mapW == 0) {
                mapW = tiny.width
                mapH = tiny.height
            }
            val energy = computeBlurredLaplacianMap(tiny)
            tiny.recycle()
            energy
        }

        // Normalize sharpness weights smoothly across slices (soft winner-take-most p=2.5)
        val mapSize = mapW * mapH
        val nSlices = energyMaps.size
        val sumMap = FloatArray(mapSize)
        for (i in 0 until mapSize) {
            var s = 0f
            for (k in 0 until nSlices) {
                val e = energyMaps[k][i]
                val w = e * e + 1e-4f
                energyMaps[k][i] = w
                s += w
            }
            sumMap[i] = s.coerceAtLeast(1e-5f)
        }
        for (k in 0 until nSlices) {
            for (i in 0 until mapSize) {
                energyMaps[k][i] /= sumMap[i]
            }
        }

        // 2) Blend full/bounded slices strip-by-strip using bilinearly upsampled feathered weights
        var sample = 1
        while (maxOf(rawW, rawH) / sample > MAX_LONG_EDGE) {
            sample *= 2
        }
        val outW = (rawW / sample).coerceAtLeast(1)
        val outH = (rawH / sample).coerceAtLeast(1)

        val decoders = sliceFiles.mapNotNull { f ->
            runCatching { BitmapRegionDecoder.newInstance(f.absolutePath, false) }.getOrNull()
        }
        if (decoders.isEmpty()) error("Unable to open focus slice decoders")

        val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        try {
            val stripRawH = (rawH + STRIP_COUNT - 1) / STRIP_COUNT
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            for (s in 0 until STRIP_COUNT) {
                coroutineContext.ensureActive()
                val rawTop = s * stripRawH
                if (rawTop >= rawH) break
                val rawBottom = min(rawH, rawTop + stripRawH)
                val rect = Rect(0, rawTop, rawW, rawBottom)

                val strips = decoders.mapNotNull { d ->
                    runCatching { d.decodeRegion(rect, opts) }.getOrNull()
                }
                if (strips.isEmpty()) continue
                val sw = strips.first().width
                val sh = strips.first().height
                val nPx = sw * sh
                val destY = rawTop / sample
                val writeH = min(sh, outH - destY)

                val rAcc = FloatArray(nPx)
                val gAcc = FloatArray(nPx)
                val bAcc = FloatArray(nPx)
                val pxBuf = IntArray(nPx)

                strips.forEachIndexed { sliceIdx, bmp ->
                    if (bmp.width == sw && bmp.height == sh) {
                        bmp.getPixels(pxBuf, 0, sw, 0, 0, sw, sh)
                        val weightMap = energyMaps[sliceIdx.coerceAtMost(nSlices - 1)]
                        for (y in 0 until sh) {
                            val my = ((destY + y).toFloat() / outH * (mapH - 1)).coerceIn(0f, (mapH - 1).toFloat())
                            val y0 = my.toInt()
                            val y1 = min(mapH - 1, y0 + 1)
                            val fy = my - y0
                            val rowOffset = y * sw

                            for (x in 0 until sw) {
                                val mx = (x.toFloat() / outW * (mapW - 1)).coerceIn(0f, (mapW - 1).toFloat())
                                val x0 = mx.toInt()
                                val x1 = min(mapW - 1, x0 + 1)
                                val fx = mx - x0

                                val w00 = weightMap[y0 * mapW + x0]
                                val w10 = weightMap[y0 * mapW + x1]
                                val w01 = weightMap[y1 * mapW + x0]
                                val w11 = weightMap[y1 * mapW + x1]
                                val w = (w00 * (1f - fx) + w10 * fx) * (1f - fy) +
                                    (w01 * (1f - fx) + w11 * fx) * fy

                                val idx = rowOffset + x
                                val c = pxBuf[idx]
                                rAcc[idx] += w * ((c shr 16) and 0xFF)
                                gAcc[idx] += w * ((c shr 8) and 0xFF)
                                bAcc[idx] += w * (c and 0xFF)
                            }
                        }
                    }
                    bmp.recycle()
                }

                val outStrip = IntArray(nPx)
                for (i in 0 until nPx) {
                    val r = rAcc[i].roundToInt().coerceIn(0, 255)
                    val g = gAcc[i].roundToInt().coerceIn(0, 255)
                    val b = bAcc[i].roundToInt().coerceIn(0, 255)
                    outStrip[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                if (writeH > 0) {
                    outBitmap.setPixels(outStrip, 0, sw, 0, destY, min(sw, outW), writeH)
                }
                onProgress((s + 1).toFloat() / STRIP_COUNT)
            }

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { fos ->
                outBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                fos.flush()
            }
            ProCamSaveHelper.copyExifToFile(sliceFiles.first(), outputFile)
        } finally {
            outBitmap.recycle()
            decoders.forEach { runCatching { it.recycle() } }
        }
    }

    private fun computeBlurredLaplacianMap(bmp: Bitmap): FloatArray {
        val w = bmp.width
        val h = bmp.height
        val n = w * h
        val px = IntArray(n)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        val luma = FloatArray(n)
        for (i in 0 until n) {
            val c = px[i]
            luma[i] = 0.299f * ((c shr 16) and 0xFF) +
                0.587f * ((c shr 8) and 0xFF) +
                0.114f * (c and 0xFF)
        }

        val energy = FloatArray(n)
        for (y in 1 until h - 1) {
            val r = y * w
            for (x in 1 until w - 1) {
                val i = r + x
                val lap = 4f * luma[i] - luma[i - 1] - luma[i + 1] - luma[i - w] - luma[i + w]
                energy[i] = abs(lap)
            }
        }

        // Separable box blur feathering (radius = 4) for zero hard seams
        val tmp = FloatArray(n)
        val blurred = FloatArray(n)
        val rad = 4
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sum = 0f
                var cnt = 0
                for (dx in -rad..rad) {
                    val xx = x + dx
                    if (xx in 0 until w) {
                        sum += energy[row + xx]
                        cnt++
                    }
                }
                tmp[row + x] = sum / cnt.coerceAtLeast(1)
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0f
                var cnt = 0
                for (dy in -rad..rad) {
                    val yy = y + dy
                    if (yy in 0 until h) {
                        sum += tmp[yy * w + x]
                        cnt++
                    }
                }
                blurred[y * w + x] = sum / cnt.coerceAtLeast(1)
            }
        }
        return blurred
    }
}
