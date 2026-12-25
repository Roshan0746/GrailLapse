package com.roshan.graillapse.camera

import android.graphics.BitmapFactory
import android.media.Image

enum class MeterZone(val label: String) {
    SKY("SKY"),
    CENTER("CENTER"),
    FULL("FULL")
}

data class LumaReading(
    val trimmedMeanY: Float,
    val bins24: IntArray,
    val highClipPct: Float = 0f,
    val lowClipPct: Float = 0f
)

/**
 * Fast histogram-based trimmed-mean luminance + Zebra highlight/shadow clip meter.
 * - Drops top 15% & bottom 15% for stable trimmed mean luminance
 * - Computes exact highClipPct (% pixels >= 245, Zebra overexposure trigger)
 * - Computes exact lowClipPct (% pixels <= 12, pitch-black shadow trigger)
 */
object LumaMeter {

    private const val TRIM_FRACTION = 0.15

    fun measureTrimmedMeanY(
        image: Image,
        sampleStep: Int = 4,
        zone: MeterZone = MeterZone.SKY
    ): LumaReading {
        val plane = image.planes.firstOrNull() ?: return LumaReading(0f, IntArray(24))
        val buffer = plane.buffer.duplicate()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return LumaReading(0f, IntArray(24))

        val (startX, endX, startY, endY) = zoneBounds(width, height, zone)
        val histogram = IntArray(256)
        var totalSamples = 0

        var y = startY
        while (y < endY) {
            val rowOffset = y * rowStride
            var x = startX
            while (x < endX) {
                val pos = rowOffset + x * pixelStride
                if (pos in 0 until buffer.limit()) {
                    val luma = buffer.get(pos).toInt() and 0xFF
                    histogram[luma]++
                    totalSamples++
                }
                x += sampleStep
            }
            y += sampleStep
        }

        return computeReadingFromHistogram(histogram, totalSamples)
    }

    /**
     * Measures ground-truth trimmed-mean luminance + highlight/shadow clip % directly from
     * every captured JPEG frame (fast ~4ms at inSampleSize = 8).
     */
    fun measureFromJpegBytes(
        jpegBytes: ByteArray,
        zone: MeterZone = MeterZone.SKY
    ): LumaReading {
        val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
        val bmp = runCatching {
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, opts)
        }.getOrNull() ?: return LumaReading(0f, IntArray(24))

        try {
            val w = bmp.width
            val h = bmp.height
            if (w <= 0 || h <= 0) return LumaReading(0f, IntArray(24))
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)

            val (startX, endX, startY, endY) = zoneBounds(w, h, zone)
            val histogram = IntArray(256)
            var total = 0

            var y = startY
            while (y < endY) {
                val row = y * w
                var x = startX
                while (x < endX) {
                    val p = pixels[row + x]
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF
                    val luma = ((0.2126f * r) + (0.7152f * g) + (0.0722f * b)).toInt().coerceIn(0, 255)
                    histogram[luma]++
                    total++
                    x += 2
                }
                y += 2
            }
            return computeReadingFromHistogram(histogram, total)
        } finally {
            bmp.recycle()
        }
    }

    private fun zoneBounds(w: Int, h: Int, zone: MeterZone): IntArray {
        return when (zone) {
            MeterZone.SKY -> intArrayOf((w * 0.08f).toInt(), (w * 0.92f).toInt(), 0, (h * 0.52f).toInt())
            MeterZone.CENTER -> intArrayOf((w * 0.25f).toInt(), (w * 0.75f).toInt(), (h * 0.25f).toInt(), (h * 0.75f).toInt())
            MeterZone.FULL -> intArrayOf(0, w, 0, h)
        }
    }

    private fun computeReadingFromHistogram(histogram: IntArray, totalSamples: Int): LumaReading {
        if (totalSamples == 0) return LumaReading(0f, IntArray(24))

        val bins24 = IntArray(24)
        var highClipCount = 0
        var lowClipCount = 0
        for (v in 0..255) {
            val c = histogram[v]
            val bIdx = ((v * 24) / 256).coerceIn(0, 23)
            bins24[bIdx] += c
            if (v >= 245) highClipCount += c
            if (v <= 12) lowClipCount += c
        }

        val highClipPct = (highClipCount * 100f) / totalSamples.toFloat()
        val lowClipPct = (lowClipCount * 100f) / totalSamples.toFloat()

        val trimCount = (totalSamples * TRIM_FRACTION).toInt()
        val validCount = (totalSamples - 2 * trimCount).coerceAtLeast(1)

        var skipped = 0
        var accumulated = 0
        var sum = 0L

        for (value in 0..255) {
            val count = histogram[value]
            if (count == 0) continue

            val toSkip = (trimCount - skipped).coerceAtLeast(0)
            val afterSkip = if (count <= toSkip) {
                skipped += count
                0
            } else {
                skipped += toSkip
                count - toSkip
            }
            if (afterSkip <= 0) continue

            val take = minOf(afterSkip, validCount - accumulated)
            sum += value.toLong() * take.toLong()
            accumulated += take
            if (accumulated >= validCount) break
        }

        val mean = if (accumulated > 0) sum.toFloat() / accumulated.toFloat() else 0f
        return LumaReading(mean, bins24, highClipPct, lowClipPct)
    }
}
