package com.roshan.graillapse.camera

import android.graphics.Bitmap

data class ZebraResult(
    val overlayBitmap: Bitmap,
    val overClipPct: Float,
    val underCrushPct: Float
)

/**
 * Fast real-time Zebra Exposure Warning Engine.
 * Highlights:
 * - Overexposed pixels (luma >= 242) with crisp diagonal Red-Orange (#FF4D1A) stripes
 * - Underexposed pixels (luma <= 14) with crisp diagonal Sky-Blue (#38BDF8) stripes
 * Returns normalized clip/crush percentages for live histogram warning readouts.
 */
object ZebraExposureEngine {

    private const val OVER_COLOR = 0xAAFF4D1A.toInt()
    private const val UNDER_COLOR = 0x9938BDF8.toInt()

    fun analyze(
        source: Bitmap,
        overThreshold: Int = 242,
        underThreshold: Int = 14
    ): ZebraResult {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        if (w < 2 || h < 2) return ZebraResult(out, 0f, 0f)

        val srcPixels = IntArray(w * h)
        val outPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        var overCount = 0
        var underCount = 0
        val total = (w * h).coerceAtLeast(1)

        var idx = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = srcPixels[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = (77 * r + 150 * g + 29 * b) shr 8

                val stripe = ((x + y) and 7) < 3
                if (luma >= overThreshold) {
                    overCount++
                    if (stripe) outPixels[idx] = OVER_COLOR
                } else if (luma <= underThreshold) {
                    underCount++
                    if (stripe) outPixels[idx] = UNDER_COLOR
                }
                idx++
            }
        }

        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        val overPct = (overCount * 100f) / total
        val underPct = (underCount * 100f) / total
        return ZebraResult(out, overPct, underPct)
    }
}
