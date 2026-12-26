package com.roshan.graillapse.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File

/**
 * Memory-safe streaming image decoder for 2000+ frame timelapse sequences.
 * Supports both local File paths and SAF content:// Uris with power-of-two
 * inSampleSize and EXIF orientation correction to prevent OOM on high-MP DSLR files.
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

    fun decodeDimensions(context: Context, uri: Uri): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }
        val rotation = readRotationDegrees(context, uri)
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

        return applyRotation(raw, rotation)
    }

    fun decodeForTarget(context: Context, uri: Uri, maxWidth: Int, maxHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val rotation = readRotationDegrees(context, uri)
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

        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        }.getOrNull() ?: return null

        return applyRotation(raw, rotation)
    }

    fun decodeProxyRgb565(file: File, maxEdge: Int = 720): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val rotation = readRotationDegrees(file)
        val srcW = if (rotation == 90 || rotation == 270) bounds.outHeight else bounds.outWidth
        val srcH = if (rotation == 90 || rotation == 270) bounds.outWidth else bounds.outHeight

        var sample = 1
        while (maxOf(srcW / sample, srcH / sample) > maxEdge * 1.4f) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
            inMutable = false
        }
        val raw = runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull() ?: return null
        return applyRotation(raw, rotation)
    }

    private fun applyRotation(raw: Bitmap, rotation: Int): Bitmap {
        if (rotation == 0) return raw
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated != raw) raw.recycle()
        return rotated
    }

    private fun readRotationDegrees(file: File): Int {
        return runCatching {
            exifToDegrees(ExifInterface(file.absolutePath))
        }.getOrDefault(0)
    }

    private fun readRotationDegrees(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                exifToDegrees(ExifInterface(stream))
            } ?: 0
        }.getOrDefault(0)
    }

    private fun exifToDegrees(exif: ExifInterface): Int =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
}
