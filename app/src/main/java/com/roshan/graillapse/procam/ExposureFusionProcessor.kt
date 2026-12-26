package com.roshan.graillapse.procam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Mertens-style Multi-Exposure Fusion processor (Contrast * Saturation * Well-Exposedness)
 * operating tile/strip-by-strip at bounded <= 12MP resolution for zero OOM and halo-free HDR.
 */
object ExposureFusionProcessor {

    private const val STRIP_COUNT = 8
    private const val MAX_WIDTH = 4000
    private const val MAX_HEIGHT = 3000

    suspend fun fuse(
        bracketFiles: List<File>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.Default) {
        if (bracketFiles.size < 2) return@withContext false

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(bracketFiles.first().absolutePath, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext false

        var sample = 1
        while ((rawW / sample) > MAX_WIDTH || (rawH / sample) > MAX_HEIGHT) {
            sample *= 2
        }

        val decoders = bracketFiles.mapNotNull { file ->
            runCatching { BitmapRegionDecoder.newInstance(file.absolutePath, false) }.getOrNull()
        }
        if (decoders.size < 2) {
            decoders.forEach { runCatching { it.recycle() } }
            return@withContext false
        }

        val outW = (rawW / sample).coerceAtLeast(1)
        val outH = (rawH / sample).coerceAtLeast(1)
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

                val stripBitmaps = decoders.mapNotNull { dec ->
                    runCatching { dec.decodeRegion(rect, opts) }.getOrNull()
                }
                if (stripBitmaps.isEmpty()) continue

                val sw = stripBitmaps.first().width
                val sh = stripBitmaps.first().height
                val nPixels = sw * sh
                val wSum = FloatArray(nPixels)
                val rAcc = FloatArray(nPixels)
                val gAcc = FloatArray(nPixels)
                val bAcc = FloatArray(nPixels)

                val pxBuf = IntArray(nPixels)
                val lumaBuf = FloatArray(nPixels)

                for (bmp in stripBitmaps) {
                    if (bmp.width != sw || bmp.height != sh) {
                        bmp.recycle()
                        continue
                    }
                    bmp.getPixels(pxBuf, 0, sw, 0, 0, sw, sh)
                    bmp.recycle()

                    for (i in 0 until nPixels) {
                        val c = pxBuf[i]
                        val r = ((c shr 16) and 0xFF) / 255f
                        val g = ((c shr 8) and 0xFF) / 255f
                        val b = (c and 0xFF) / 255f
                        lumaBuf[i] = 0.299f * r + 0.587f * g + 0.114f * b
                    }

                    for (y in 0 until sh) {
                        val rowOffset = y * sw
                        val yUp = if (y > 0) (y - 1) * sw else rowOffset
                        val yDn = if (y < sh - 1) (y + 1) * sw else rowOffset

                        for (x in 0 until sw) {
                            val idx = rowOffset + x
                            val c = pxBuf[idx]
                            val r = ((c shr 16) and 0xFF) / 255f
                            val g = ((c shr 8) and 0xFF) / 255f
                            val b = (c and 0xFF) / 255f

                            // 1) Contrast (Laplacian magnitude)
                            val yL = lumaBuf[rowOffset + max(0, x - 1)]
                            val yR = lumaBuf[rowOffset + min(sw - 1, x + 1)]
                            val yU = lumaBuf[yUp + x]
                            val yD = lumaBuf[yDn + x]
                            val contrast = abs(4f * lumaBuf[idx] - yL - yR - yU - yD) + 0.01f

                            // 2) Saturation (RGB channel spread)
                            val mean = (r + g + b) / 3f
                            val sat = kotlin.math.sqrt(
                                ((r - mean) * (r - mean) + (g - mean) * (g - mean) + (b - mean) * (b - mean)) / 3f
                            ) + 0.01f

                            // 3) Well-Exposedness Gaussian around 0.5
                            val dr = (r - 0.5f) / 0.2f
                            val dg = (g - 0.5f) / 0.2f
                            val db = (b - 0.5f) / 0.2f
                            val wellExp = exp(-0.5f * (dr * dr + dg * dg + db * db))

                            val weight = (contrast * sat * wellExp) + 1e-4f
                            wSum[idx] += weight
                            rAcc[idx] += weight * r
                            gAcc[idx] += weight * g
                            bAcc[idx] += weight * b
                        }
                    }
                }

                val outStrip = IntArray(nPixels)
                for (i in 0 until nPixels) {
                    val inv = 1f / wSum[i].coerceAtLeast(1e-5f)
                    val r = (rAcc[i] * inv * 255f).toInt().coerceIn(0, 255)
                    val g = (gAcc[i] * inv * 255f).toInt().coerceIn(0, 255)
                    val b = (bAcc[i] * inv * 255f).toInt().coerceIn(0, 255)
                    outStrip[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }

                val destY = rawTop / sample
                val writeH = min(sh, outH - destY)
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
            val midFile = bracketFiles[bracketFiles.size / 2]
            ProCamSaveHelper.copyExifToFile(midFile, outputFile)
            true
        } finally {
            outBitmap.recycle()
            decoders.forEach { runCatching { it.recycle() } }
        }
    }
}
