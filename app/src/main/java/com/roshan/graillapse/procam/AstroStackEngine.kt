package com.roshan.graillapse.procam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import com.roshan.graillapse.camera.Camera2Controller
import com.roshan.graillapse.engine.ThermalGuard
import com.roshan.graillapse.engine.ThermalStateLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Arrays
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Astro Star Stack Engine:
 * - Strict 15.0s MAX shutter cap, fixed ISO 800-3200, MF = ∞ (0.0f), WB = 4000K.
 * - Integrates ThermalGuard + auto OLED screen dimming during long exposures.
 * - Detects bright star centroids to align Earth-rotation drift (dx, dy) relative to Frame 0,
 *   then stacks 8 horizontal strips using iterative Sigma-Clipped Mean (erasing planes/satellites/hot pixels).
 */
object AstroStackEngine {

    private const val MAX_ASTRO_SHUTTER_NS = 15_000_000_000L
    private const val MAX_LONG_EDGE = 3072
    private const val STRIP_COUNT = 8
    private const val ALIGN_WIDTH = 480

    private data class StarPt(val x: Float, val y: Float, val peak: Float)

    suspend fun run(
        context: Context,
        camera: Camera2Controller,
        thermalGuard: ThermalGuard,
        config: ProCamModeConfig,
        onStatus: (completed: Int, total: Int, status: String, oledDim: Boolean) -> Unit
    ): ProCamResult = withContext(Dispatchers.IO) {
        val lens = camera.getActiveLens() ?: error("Camera not ready")
        val targetFrames = config.astroFrames.coerceIn(5, 20)
        val requestedExpNs = (config.astroShutterSec.coerceIn(1, 15) * 1_000_000_000L)
            .coerceAtMost(MAX_ASTRO_SHUTTER_NS)
            .coerceIn(lens.minExposureNs, minOf(lens.maxExposureNs, MAX_ASTRO_SHUTTER_NS))
        val clampedIso = config.astroIso.coerceIn(800, 3200).coerceIn(lens.minIso, lens.maxIso)

        camera.prepareForProCamCapture(
            exposureNs = requestedExpNs,
            iso = clampedIso,
            focusDiopters = 0.0f,
            wbKelvinOverride = 4000,
            lockAwb = true
        )
        camera.stopRepeatingPreview()

        val folderName = ProCamSaveHelper.createRunFolderName(ProCamMode.ASTRO_STACK)
        val ts = ProCamSaveHelper.timestampTag()
        val fileName = "ASTRO_STACK_$ts.jpg"
        val tempDir = File(context.cacheDir, "procam_astro_$ts").apply { mkdirs() }
        val capturedFiles = mutableListOf<File>()

        try {
            for (i in 0 until targetFrames) {
                coroutineContext.ensureActive()
                val thermal = thermalGuard.thermalLevel.value
                if (thermal == ThermalStateLevel.CRITICAL && capturedFiles.size >= 3) {
                    onStatus(i, targetFrames, "THERMAL CRITICAL — STACKING ${capturedFiles.size}F", true)
                    break
                }
                val secLabel = requestedExpNs / 1_000_000_000L
                onStatus(i, targetFrames, "EXPOSING ${secLabel}s (${i + 1}/$targetFrames)", true)

                val frame = camera.captureSingleFrame(
                    exposureNs = requestedExpNs,
                    iso = clampedIso,
                    captureRaw = false,
                    refreshPreview = false
                )
                val sliceName = String.format("ASTRO_%02d.jpg", i + 1)
                val tmpFile = File(tempDir, sliceName).apply { writeBytes(frame.jpegBytes) }
                capturedFiles.add(tmpFile)

                if (config.astroKeepFrames) {
                    ProCamSaveHelper.saveJpegToDcim(context, folderName, sliceName, frame.jpegBytes)
                }
                onStatus(i + 1, targetFrames, "CAPTURED ${i + 1}/$targetFrames", true)
            }

            if (capturedFiles.isEmpty()) error("No astro frames captured")

            onStatus(capturedFiles.size, targetFrames, "ALIGNING STAR DRIFT…", false)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(capturedFiles.first().absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) error("Invalid astro frame dimensions")

            var sample = 1
            while (maxOf(rawW, rawH) / sample > MAX_LONG_EDGE) {
                sample *= 2
            }
            val outW = (rawW / sample).coerceAtLeast(1)
            val outH = (rawH / sample).coerceAtLeast(1)

            // Detect star centroids on reference Frame 0 and compute translation (dx, dy) in outW x outH space
            val refStars = extractStarCentroids(capturedFiles.first())
            val scaleToOut = outW.toFloat() / ALIGN_WIDTH.toFloat()
            val shifts = capturedFiles.mapIndexed { idx, file ->
                if (idx == 0 || refStars.isEmpty()) {
                    0 to 0
                } else {
                    val curStars = extractStarCentroids(file)
                    val (dxSmall, dySmall) = estimateTranslation(refStars, curStars)
                    (dxSmall * scaleToOut).roundToInt() to (dySmall * scaleToOut).roundToInt()
                }
            }

            val decoders = capturedFiles.mapNotNull { file ->
                runCatching { BitmapRegionDecoder.newInstance(file.absolutePath, false) }.getOrNull()
            }
            if (decoders.isEmpty()) error("Unable to open astro region decoders")

            val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val outTmp = File(tempDir, fileName)
            try {
                val stripRawH = (rawH + STRIP_COUNT - 1) / STRIP_COUNT
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val n = decoders.size
                val rVals = FloatArray(n)
                val gVals = FloatArray(n)
                val bVals = FloatArray(n)
                val rSort = FloatArray(n)
                val gSort = FloatArray(n)
                val bSort = FloatArray(n)

                for (s in 0 until STRIP_COUNT) {
                    coroutineContext.ensureActive()
                    val rawTop = s * stripRawH
                    if (rawTop >= rawH) break
                    val rawBottom = min(rawH, rawTop + stripRawH)
                    val destY = rawTop / sample
                    val targetSh = ((rawBottom - rawTop) / sample).coerceAtLeast(1)
                    val writeH = min(targetSh, outH - destY)
                    if (writeH <= 0) break

                    // Decode slightly padded vertical strips so shifted star alignment stays in-bounds
                    val padRaw = (36 * sample).coerceAtLeast(sample * 4)
                    val paddedTop = (rawTop - padRaw).coerceAtLeast(0)
                    val paddedBottom = (rawBottom + padRaw).coerceAtMost(rawH)
                    val paddedRect = Rect(0, paddedTop, rawW, paddedBottom)
                    val padOffsetY = (rawTop - paddedTop) / sample

                    val frameData = decoders.mapIndexedNotNull { idx, dec ->
                        val bmp = runCatching { dec.decodeRegion(paddedRect, opts) }.getOrNull() ?: return@mapIndexedNotNull null
                        val arr = IntArray(bmp.width * bmp.height)
                        bmp.getPixels(arr, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                        val bw = bmp.width
                        val bh = bmp.height
                        bmp.recycle()
                        Triple(idx, arr, bw to bh)
                    }

                    val outStrip = IntArray(outW * writeH)
                    for (y in 0 until writeH) {
                        val rowOut = y * outW
                        for (x in 0 until outW) {
                            var valid = 0
                            for ((idx, arr, dims) in frameData) {
                                val bw = dims.first
                                val bh = dims.second
                                val (dx, dy) = shifts[idx]
                                // Sample aligned source coordinate: (x - dx, y - dy)
                                val sx = (x - dx).coerceIn(0, bw - 1)
                                val sy = (y + padOffsetY - dy).coerceIn(0, bh - 1)
                                val c = arr[sy * bw + sx]
                                val rf = ((c shr 16) and 0xFF).toFloat()
                                val gf = ((c shr 8) and 0xFF).toFloat()
                                val bf = (c and 0xFF).toFloat()
                                rVals[valid] = rf
                                gVals[valid] = gf
                                bVals[valid] = bf
                                rSort[valid] = rf
                                gSort[valid] = gf
                                bSort[valid] = bf
                                valid++
                            }
                            if (valid == 0) continue
                            val rOut = sigmaClippedMean(rVals, rSort, valid)
                            val gOut = sigmaClippedMean(gVals, gSort, valid)
                            val bOut = sigmaClippedMean(bVals, bSort, valid)
                            outStrip[rowOut + x] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
                        }
                    }

                    outBitmap.setPixels(outStrip, 0, outW, 0, destY, outW, writeH)
                    onStatus(capturedFiles.size, targetFrames, "SIGMA STACK • STRIP ${s + 1}/$STRIP_COUNT", false)
                }

                FileOutputStream(outTmp).use { fos ->
                    outBitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
                    fos.flush()
                }
            } finally {
                outBitmap.recycle()
                decoders.forEach { runCatching { it.recycle() } }
            }

            ProCamSaveHelper.copyExifToFile(capturedFiles.first(), outTmp)
            val bytes = outTmp.readBytes()
            val uri = ProCamSaveHelper.saveJpegToDcim(context, folderName, fileName, bytes)
            val thumb = ProCamSaveHelper.decodeOrientedThumbnail(bytes)

            ProCamResult(
                mode = ProCamMode.ASTRO_STACK,
                outputUri = uri,
                folderLabel = folderName,
                fileName = fileName,
                previewThumb = thumb,
                summaryText = "${capturedFiles.size}F aligned & sigma-stacked"
            )
        } finally {
            camera.resumeAutoPreview()
            tempDir.deleteRecursively()
        }
    }

    private fun sigmaClippedMean(vals: FloatArray, sorted: FloatArray, count: Int): Int {
        if (count == 1) return vals[0].toInt().coerceIn(0, 255)
        Arrays.sort(sorted, 0, count)
        val med = sorted[count / 2]
        var sumSq = 0f
        for (i in 0 until count) {
            val d = vals[i] - med
            sumSq += d * d
        }
        val sigma = sqrt((sumSq / count).toDouble()).toFloat().coerceAtLeast(3.5f)
        val cutoff = 2.0f * sigma
        var acc = 0f
        var kept = 0
        for (i in 0 until count) {
            if (abs(vals[i] - med) <= cutoff) {
                acc += vals[i]
                kept++
            }
        }
        val finalVal = if (kept > 0) acc / kept else med
        return finalVal.roundToInt().coerceIn(0, 255)
    }

    private fun extractStarCentroids(file: File): List<StarPt> {
        val bmp = ProCamSaveHelper.decodeFileBounded(file, ALIGN_WIDTH) ?: return emptyList()
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        bmp.recycle()

        val luma = FloatArray(w * h)
        for (i in px.indices) {
            val c = px[i]
            luma[i] = 0.299f * ((c shr 16) and 0xFF) +
                0.587f * ((c shr 8) and 0xFF) +
                0.114f * (c and 0xFF)
        }

        val candidates = mutableListOf<StarPt>()
        for (y in 4 until h - 4) {
            val row = y * w
            for (x in 4 until w - 4) {
                val v = luma[row + x]
                if (v < 70f) continue
                var isMax = true
                for (dy in -2..2) {
                    val r2 = (y + dy) * w
                    for (dx in -2..2) {
                        if ((dx != 0 || dy != 0) && luma[r2 + x + dx] > v) {
                            isMax = false
                            break
                        }
                    }
                    if (!isMax) break
                }
                if (isMax) {
                    // Sub-pixel weighted centroid in 3x3 window
                    var wx = 0f
                    var wy = 0f
                    var wSum = 0f
                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            val lv = (luma[(y + dy) * w + (x + dx)] - 40f).coerceAtLeast(0f)
                            wx += (x + dx) * lv
                            wy += (y + dy) * lv
                            wSum += lv
                        }
                    }
                    if (wSum > 0f) {
                        candidates.add(StarPt(wx / wSum, wy / wSum, v))
                    }
                }
            }
        }
        return candidates.sortedByDescending { it.peak }.take(32)
    }

    private fun estimateTranslation(ref: List<StarPt>, cur: List<StarPt>): Pair<Float, Float> {
        if (ref.isEmpty() || cur.isEmpty()) return 0f to 0f
        val dxs = mutableListOf<Float>()
        val dys = mutableListOf<Float>()
        for (r in ref) {
            var bestDist = 36f * 36f
            var bestDx = 0f
            var bestDy = 0f
            var found = false
            for (c in cur) {
                val dx = c.x - r.x
                val dy = c.y - r.y
                val d2 = dx * dx + dy * dy
                if (d2 < bestDist) {
                    bestDist = d2
                    bestDx = dx
                    bestDy = dy
                    found = true
                }
            }
            if (found) {
                dxs.add(bestDx)
                dys.add(bestDy)
            }
        }
        if (dxs.size < 3) return 0f to 0f
        dxs.sort()
        dys.sort()
        return dxs[dxs.size / 2] to dys[dys.size / 2]
    }
}
