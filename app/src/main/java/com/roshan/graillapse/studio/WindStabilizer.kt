package com.roshan.graillapse.studio

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Lightweight Tripod Wind-Shake Micro-Stabilizer (v5.5.0).
 *
 * Uses a fast downsampled 160x90 luminance grid with coarse-to-fine SAD block matching
 * against the anchor frame (frame 0) over a central 60% ROI, returning normalized UV
 * shift compensation (dx, dy) within ±3.5% frame margin so wind gusts never jitter 60fps output.
 */
class WindStabilizer {

    private val gridW = 160
    private val gridH = 90
    private var refLuma: IntArray? = null
    private val curLuma = IntArray(gridW * gridH)
    private var smoothDx = 0f
    private var smoothDy = 0f

    /**
     * Computes normalized UV stabilization offset (dx, dy) to align [bitmap] back to frame 0.
     */
    fun estimateUvOffset(bitmap: Bitmap): Pair<Float, Float> {
        extractLumaGrid(bitmap, curLuma)
        val ref = refLuma
        if (ref == null) {
            refLuma = curLuma.copyOf()
            smoothDx = 0f
            smoothDy = 0f
            return 0f to 0f
        }

        val maxShift = 6 // up to +/- 3.75% of frame width/height
        var bestDx = 0
        var bestDy = 0
        var bestSad = Long.MAX_VALUE

        // Coarse pass (step = 2)
        for (dy in -maxShift..maxShift step 2) {
            for (dx in -maxShift..maxShift step 2) {
                val sad = computeSad(ref, curLuma, dx, dy)
                if (sad < bestSad) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }

        // Fine pass (+/- 1 around coarse winner)
        val cDx = bestDx
        val cDy = bestDy
        for (dy in (cDy - 1)..(cDy + 1)) {
            for (dx in (cDx - 1)..(cDx + 1)) {
                if (dx in -maxShift..maxShift && dy in -maxShift..maxShift) {
                    val sad = computeSad(ref, curLuma, dx, dy)
                    if (sad < bestSad) {
                        bestSad = sad
                        bestDx = dx
                        bestDy = dy
                    }
                }
            }
        }

        // Convert grid shift to normalized UV offset, clamped safely within 3.2% crop margin
        val rawUvX = (bestDx.toFloat() / gridW.toFloat()).coerceIn(-0.032f, 0.032f)
        val rawUvY = (bestDy.toFloat() / gridH.toFloat()).coerceIn(-0.032f, 0.032f)

        // Blend mildly so stabilization feels rock-steady without micro-oscillation
        smoothDx = smoothDx * 0.25f + rawUvX * 0.75f
        smoothDy = smoothDy * 0.25f + rawUvY * 0.75f
        return smoothDx to smoothDy
    }

    private fun computeSad(ref: IntArray, cur: IntArray, dx: Int, dy: Int): Long {
        val xStart = 28
        val xEnd = gridW - 28
        val yStart = 18
        val yEnd = gridH - 18
        var sum = 0L
        var y = yStart
        while (y < yEnd) {
            val refRow = y * gridW
            val curRow = (y + dy) * gridW
            var x = xStart
            while (x < xEnd) {
                sum += abs(ref[refRow + x] - cur[curRow + x + dx])
                x += 2
            }
            y += 2
        }
        return sum
    }

    private fun extractLumaGrid(src: Bitmap, dst: IntArray) {
        val scaled = if (src.width == gridW && src.height == gridH) {
            src
        } else {
            Bitmap.createScaledBitmap(src, gridW, gridH, false)
        }
        val pixels = IntArray(gridW * gridH)
        scaled.getPixels(pixels, 0, gridW, 0, 0, gridW, gridH)
        if (scaled !== src) scaled.recycle()
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            dst[i] = (r * 77 + g * 150 + b * 29) ushr 8
        }
    }
}
