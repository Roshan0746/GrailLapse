package com.roshan.graillapse.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

data class FocusPeakResult(
    val overlayBitmap: Bitmap,
    val sharpnessPct: Int
)

/**
 * Ultra-fast native 3x3 Sobel Focus Peaking Engine.
 * Computes luminance edge gradients on a downsampled preview/loupe bitmap and outputs:
 * - Transparent ARGB overlay with crisp Neon-Green (#22C55E) sharp edge highlights
 * - Normalized 0..100% sharpness score for dark-sky star & night focusing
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
}
