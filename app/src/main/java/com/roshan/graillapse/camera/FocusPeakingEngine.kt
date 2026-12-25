package com.roshan.graillapse.camera

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.sqrt

data class FocusPeakResult(
    val overlayBitmap: Bitmap,
    val sharpnessPct: Int
)

data class StarFocusMetrics(
    val sharpnessPct: Int,
    val fwhmPx: Float,
    val peakLuma: Int,
    val tackSharp: Boolean
)

/**
 * Ultra-fast native 3x3 Sobel Focus Peaking + Star Focus Sharpness (FWHM) Engine.
 * - analyze(): Transparent ARGB overlay with Neon-Green sharp edge highlights + 0..100% score
 * - analyzeStarFocus(): Finds brightest star / point-source in crop and measures its
 *   FWHM (Full Width at Half Maximum in px) + Laplacian micro-contrast sharpness score.
 */
object FocusPeakingEngine {

    private const val NEON_GREEN_HIGH = 0xFF22C55E.toInt()
    private const val NEON_GREEN_MID = 0xB84ADE80.toInt()

    fun analyze(
        source: Bitmap,
        threshold: Int = 46
    ): FocusPeakResult {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (w < 4 || h < 4) return FocusPeakResult(out, 0)

        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        val outPixels = IntArray(w * h)
        val highThresh = (threshold * 1.55f).toInt()
        var sharpSum = 0L
        var sharpCount = 0

        for (y in 1 until h - 1) {
            val rowPrev = (y - 1) * w
            val rowCurr = y * w
            val rowNext = (y + 1) * w
            for (x in 1 until w - 1) {
                val tl = luma[rowPrev + x - 1]
                val tc = luma[rowPrev + x]
                val tr = luma[rowPrev + x + 1]
                val ml = luma[rowCurr + x - 1]
                val mr = luma[rowCurr + x + 1]
                val bl = luma[rowNext + x - 1]
                val bc = luma[rowNext + x]
                val br = luma[rowNext + x + 1]

                val gx = -tl + tr - (ml shl 1) + (mr shl 1) - bl + br
                val gy = -tl - (tc shl 1) - tr + bl + (bc shl 1) + br
                val mag = (abs(gx) + abs(gy)) shr 2

                if (mag >= threshold) {
                    outPixels[rowCurr + x] = if (mag >= highThresh) NEON_GREEN_HIGH else NEON_GREEN_MID
                    sharpSum += mag.coerceAtMost(255)
                    sharpCount++
                }
            }
        }

        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        val avgMag = if (sharpCount > 0) (sharpSum.toFloat() / sharpCount) else 0f
        val coverageBoost = ((sharpCount.toFloat() / (w * h).coerceAtLeast(1)) * 420f).coerceIn(0f, 35f)
        val pct = (((avgMag - threshold * 0.6f) / 110f) * 75f + coverageBoost).toInt().coerceIn(0, 100)
        return FocusPeakResult(overlayBitmap = out, sharpnessPct = pct)
    }

    /**
     * Measures point-source star sharpness (FWHM in pixels) & Laplacian micro-contrast
     * on a center or focus-loupe crop. Lower FWHM (<= 2.6px) + higher contrast = tack sharp infinity!
     */
    fun analyzeStarFocus(crop: Bitmap): StarFocusMetrics {
        val w = crop.width
        val h = crop.height
        if (w < 12 || h < 12) return StarFocusMetrics(0, 9.9f, 0, false)

        val pixels = IntArray(w * h)
        crop.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(w * h)
        var sumLuma = 0L
        var peakLuma = 0
        var peakX = w / 2
        var peakY = h / 2

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val c = pixels[row + x]
                val yVal = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                luma[row + x] = yVal
                sumLuma += yVal
                if (x in 4 until (w - 4) && y in 4 until (h - 4) && yVal > peakLuma) {
                    peakLuma = yVal
                    peakX = x
                    peakY = y
                }
            }
        }

        val bgFloor = (sumLuma / (w * h).coerceAtLeast(1)).toInt()
        val halfMax = bgFloor + ((peakLuma - bgFloor) * 0.5f)

        // Measure FWHM around brightest point-source within +/- 8px window
        var aboveHalfCount = 0
        val win = 7
        val x0 = (peakX - win).coerceAtLeast(0)
        val x1 = (peakX + win).coerceAtMost(w - 1)
        val y0 = (peakY - win).coerceAtLeast(0)
        val y1 = (peakY + win).coerceAtMost(h - 1)
        for (y in y0..y1) {
            val row = y * w
            for (x in x0..x1) {
                if (luma[row + x] >= halfMax && (peakLuma - bgFloor) >= 18) {
                    aboveHalfCount++
                }
            }
        }

        // Equivalent circular diameter: d = 2 * sqrt(area / pi)
        val fwhmPx = if (aboveHalfCount > 0) {
            (2.0 * sqrt(aboveHalfCount.toDouble() / Math.PI)).toFloat().coerceIn(1.1f, 9.9f)
        } else {
            9.9f
        }

        // Laplacian micro-contrast energy across crop
        var lapSum = 0L
        var lapCount = 0
        for (y in 2 until h - 2 step 2) {
            val rowPrev = (y - 1) * w
            val rowCurr = y * w
            val rowNext = (y + 1) * w
            for (x in 2 until w - 2 step 2) {
                val center = luma[rowCurr + x]
                val lap = abs((center shl 2) - luma[rowPrev + x] - luma[rowNext + x] - luma[rowCurr + x - 1] - luma[rowCurr + x + 1])
                lapSum += lap
                lapCount++
            }
        }
        val avgLap = if (lapCount > 0) lapSum.toFloat() / lapCount else 0f
        val lapScore = ((avgLap / 36f) * 65f).coerceIn(0f, 65f)
        val fwhmScore = if (peakLuma - bgFloor >= 18) {
            ((6.5f - fwhmPx) / 5.2f * 35f).coerceIn(0f, 35f)
        } else {
            ((avgLap / 48f) * 35f).coerceIn(0f, 35f)
        }
        val sharpnessPct = (lapScore + fwhmScore).toInt().coerceIn(0, 100)
        val tackSharp = sharpnessPct >= 82 || (peakLuma - bgFloor >= 28 && fwhmPx <= 2.6f && sharpnessPct >= 65)
        return StarFocusMetrics(
            sharpnessPct = sharpnessPct,
            fwhmPx = fwhmPx,
            peakLuma = peakLuma,
            tackSharp = tackSharp
        )
    }
}
