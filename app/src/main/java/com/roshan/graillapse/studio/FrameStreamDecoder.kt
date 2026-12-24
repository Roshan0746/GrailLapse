package com.roshan.graillapse.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File

/**
 * Memory-safe streaming JPEG decoder for 2000+ frame timelapse sequences.
 * Uses power-of-two inSampleSize and optional EXIF orientation correction so
 * the app never triggers OutOfMemoryError on long Holy Grail exports.
 */
object FrameStreamDecoder {

    fun decodeDimensions(file: File): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val rotation = readRotationDegrees(file)
        return if (rotation == 90 || rotation == 270) {
            opts.outHeight to opts.outWidth
        } else {
            opts.outWidth to opts.outHeight
        }
    }

    fun decodeForTarget(file: File, maxWidth: Int, maxHeight: Int): Bitmap? {
        if (!file.exists()) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val rotation = readRotationDegrees(file)
        val srcW = if (rotation == 90 || rotation == 270) bounds.outHeight else bounds.outWidth
        val srcH = if (rotation == 90 || rotation == 270) bounds.outWidth else bounds.outHeight

        var sample = 1
        while ((srcW / sample) > maxWidth * 1.6f && (srcH / sample) > maxHeight * 1.6f) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }

        val raw = runCatching { BitmapFactory.decodeFile(file.absolutePath, decodeOpts) }.getOrNull()
            ?: return null

        if (rotation == 0) return raw

        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated != raw) raw.recycle()
        return rotated
    }

    private fun readRotationDegrees(file: File): Int {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
    }
}
