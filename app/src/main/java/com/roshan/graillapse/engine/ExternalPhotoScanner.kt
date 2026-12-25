package com.roshan.graillapse.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt

data class ExternalScanProgress(
    val scanned: Int = 0,
    val total: Int = 0,
    val currentFileName: String = "",
    val corruptCount: Int = 0,
    val spikeCount: Int = 0,
    val blackoutCount: Int = 0,
    val mismatchCount: Int = 0,
    val duplicateCount: Int = 0,
    val softCount: Int = 0,
    val rawSkipped: Int = 0
)

private data class RawDocCandidate(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

/**
 * Bounded-parallelism, OOM-safe SAF photo scanner for external cameras
 * (Canon EOS 1200D, mirrorless, GoPro, phones). Never copies source files.
 */
object ExternalPhotoScanner {

    private val SUPPORTED_EXT = setOf("jpg", "jpeg", "png", "webp", "heic")
    private val RAW_EXT = setOf("cr2", "cr3", "nef", "arw", "dng", "raf", "rw2")
    private const val MIN_VALID_BYTES = 10_240L
    private const val TARGET_TINY_WIDTH = 160
    private const val MAX_CONCURRENCY = 3

    suspend fun scanTree(
        context: Context,
        treeUri: Uri,
        onProgress: (ExternalScanProgress) -> Unit
    ): ExternalSessionManifest = withContext(Dispatchers.Default) {
        val (candidates, rawSkipped) = listTreeCandidates(context, treeUri)
        scanCandidates(
            context = context,
            sourceTreeUri = treeUri.toString(),
            candidates = candidates,
            rawSkipped = rawSkipped,
            onProgress = onProgress
        )
    }

    suspend fun scanUris(
        context: Context,
        uris: List<Uri>,
        onProgress: (ExternalScanProgress) -> Unit
    ): ExternalSessionManifest = withContext(Dispatchers.Default) {
        val candidates = mutableListOf<RawDocCandidate>()
        var rawSkipped = 0
        uris.forEach { uri ->
            val (name, size) = queryDisplayNameAndSize(context, uri)
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            when {
                ext in RAW_EXT -> rawSkipped++
                ext in SUPPORTED_EXT || ext.isEmpty() -> candidates.add(RawDocCandidate(uri, name, size))
            }
        }
        scanCandidates(
            context = context,
            sourceTreeUri = uris.firstOrNull()?.toString() ?: "",
            candidates = candidates,
            rawSkipped = rawSkipped,
            onProgress = onProgress
        )
    }

    private suspend fun scanCandidates(
        context: Context,
        sourceTreeUri: String,
        candidates: List<RawDocCandidate>,
        rawSkipped: Int,
        onProgress: (ExternalScanProgress) -> Unit
    ): ExternalSessionManifest = coroutineScope {
        val total = candidates.size
        val semaphore = Semaphore(MAX_CONCURRENCY)
        val scannedCounter = AtomicInteger(0)
        val corruptCounter = AtomicInteger(0)
        val blackoutCounter = AtomicInteger(0)
        var lastEmitMs = 0L

        val modelCounts = mutableMapOf<String, Int>()
        val modelLock = Any()

        val scannedEntries = candidates.map { candidate ->
            async {
                semaphore.withPermit {
                    val (entry, model) = inspectSingleFrame(context, candidate)
                    if (!model.isNullOrBlank()) {
                        synchronized(modelLock) {
                            modelCounts[model] = (modelCounts[model] ?: 0) + 1
                        }
                    }
                    if (DefectFlag.CORRUPT in entry.defectFlags) corruptCounter.incrementAndGet()
                    if (DefectFlag.BLACKOUT in entry.defectFlags || DefectFlag.BLOWN_OUT in entry.defectFlags) {
                        blackoutCounter.incrementAndGet()
                    }
                    val done = scannedCounter.incrementAndGet()
                    val now = System.currentTimeMillis()
                    if (done == total || now - lastEmitMs >= 50L) {
                        lastEmitMs = now
                        onProgress(
                            ExternalScanProgress(
                                scanned = done,
                                total = total,
                                currentFileName = candidate.displayName,
                                corruptCount = corruptCounter.get(),
                                blackoutCount = blackoutCounter.get(),
                                rawSkipped = rawSkipped
                            )
                        )
                    }
                    entry
                }
            }
        }.awaitAll()

        // Sort by EXIF DateTimeOriginal when available; fallback to natural numeric filename order.
        val sorted = scannedEntries.sortedWith(
            compareBy<ExternalFrameEntry>(
                { if (it.exifTimeMs > 0L) 0 else 1 },
                { if (it.exifTimeMs > 0L) it.exifTimeMs else 0L },
                { naturalKey(it.displayName) },
                { it.displayName }
            )
        )

        val (analyzed, gapWarnings, aspectLabel) = applySequenceChecks(sorted)

        val cameraModel = modelCounts.maxByOrNull { it.value }?.key?.trim().orEmpty()
            .ifBlank { "External Camera" }
        val store = ExternalSessionStore(context)
        val sessionId = store.generateExternalSessionId()
        val displayTitle = "$cameraModel (${analyzed.size})"

        onProgress(
            ExternalScanProgress(
                scanned = total,
                total = total,
                currentFileName = "Done",
                corruptCount = analyzed.count { DefectFlag.CORRUPT in it.defectFlags },
                spikeCount = analyzed.count { DefectFlag.EXPOSURE_SPIKE in it.defectFlags },
                blackoutCount = analyzed.count {
                    DefectFlag.BLACKOUT in it.defectFlags || DefectFlag.BLOWN_OUT in it.defectFlags
                },
                mismatchCount = analyzed.count { DefectFlag.RES_MISMATCH in it.defectFlags },
                duplicateCount = analyzed.count { DefectFlag.DUPLICATE in it.defectFlags },
                softCount = analyzed.count { DefectFlag.SOFT_OR_BLUR in it.defectFlags },
                rawSkipped = rawSkipped
            )
        )

        ExternalSessionManifest(
            sessionId = sessionId,
            sourceTreeUri = sourceTreeUri,
            detectedCameraModel = cameraModel,
            displayTitle = displayTitle,
            createdAt = System.currentTimeMillis(),
            isExternal = true,
            skippedRawCount = rawSkipped,
            gapWarnings = gapWarnings,
            aspectLabel = aspectLabel,
            frames = analyzed
        )
    }

    private fun inspectSingleFrame(
        context: Context,
        candidate: RawDocCandidate
    ): Pair<ExternalFrameEntry, String?> {
        val flags = mutableListOf<DefectFlag>()
        val ext = candidate.displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val isJpeg = ext == "jpg" || ext == "jpeg"

        if (candidate.sizeBytes in 1 until MIN_VALID_BYTES) {
            flags.add(DefectFlag.CORRUPT)
        }
        if (isJpeg && !hasValidJpegEoi(context, candidate.uri, candidate.sizeBytes)) {
            if (DefectFlag.CORRUPT !in flags) flags.add(DefectFlag.CORRUPT)
        }

        // Parse EXIF metadata
        var model: String? = null
        var exifTimeMs = 0L
        var exposureSec = 0.0
        var iso = 0
        var fNumber = 0.0
        var orientation = 0

        runCatching {
            context.contentResolver.openInputStream(candidate.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                val dt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                val sub = exif.getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL)
                exifTimeMs = parseExifTimeMs(dt, sub)
                exposureSec = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
                iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)
                fNumber = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
                orientation = when (
                    exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        }

        // Decode bounds + tiny ~160px thumbnail for luma & blur variance
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(candidate.uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
        var width = bounds.outWidth
        var height = bounds.outHeight
        if (orientation == 90 || orientation == 270) {
            val tmp = width; width = height; height = tmp
        }

        var luma = 0f
        var blurScore = 0f

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            if (DefectFlag.CORRUPT !in flags) flags.add(DefectFlag.CORRUPT)
        } else if (DefectFlag.CORRUPT !in flags) {
            var sample = 1
            while ((bounds.outWidth / sample) > TARGET_TINY_WIDTH * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val tiny = runCatching {
                context.contentResolver.openInputStream(candidate.uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()

            if (tiny == null) {
                flags.add(DefectFlag.CORRUPT)
            } else {
                val stats = computeLumaAndSharpness(tiny)
                luma = stats.first
                blurScore = stats.second
                tiny.recycle()

                if (luma < 3f) flags.add(DefectFlag.BLACKOUT)
                if (luma > 250f) flags.add(DefectFlag.BLOWN_OUT)
            }
        }

        return ExternalFrameEntry(
            uri = candidate.uri.toString(),
            displayName = candidate.displayName,
            sizeBytes = candidate.sizeBytes,
            width = width.coerceAtLeast(0),
            height = height.coerceAtLeast(0),
            exifTimeMs = exifTimeMs,
            exposureSec = exposureSec,
            iso = iso,
            fNumber = fNumber,
            orientation = orientation,
            luma = luma,
            blurScore = blurScore,
            defectFlags = flags
        ) to model
    }

    private fun applySequenceChecks(
        sorted: List<ExternalFrameEntry>
    ): Triple<List<ExternalFrameEntry>, Int, String> {
        if (sorted.isEmpty()) return Triple(emptyList(), 0, "3:2")

        // Mode resolution check
        val validDims = sorted.filter { !it.isCorrupt && it.width > 0 && it.height > 0 }
        val modeDim = validDims
            .groupingBy { it.width to it.height }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: (16 to 9)
        val modeAspect = modeDim.first.toFloat() / modeDim.second.coerceAtLeast(1).toFloat()
        val aspectLabel = formatAspectLabel(modeDim.first, modeDim.second)

        // Median sharpness for optional SOFT_OR_BLUR check
        val sharpValues = validDims.map { it.blurScore }.filter { it > 0.1f }.sorted()
        val medianSharp = if (sharpValues.isNotEmpty()) sharpValues[sharpValues.size / 2] else 0f

        // Duplicate detection (exifTimeMs, sizeBytes)
        val seenKeys = mutableSetOf<Pair<Long, Long>>()

        // Sequence gaps (> 3x median interval)
        val times = sorted.map { it.exifTimeMs }.filter { it > 0L }.sorted()
        val deltas = times.zipWithNext { a, b -> b - a }.filter { it > 0L }.sorted()
        val medianDelta = if (deltas.isNotEmpty()) deltas[deltas.size / 2] else 0L
        val gapWarnings = if (medianDelta > 0L) {
            deltas.count { it > medianDelta * 3L }
        } else 0

        val result = sorted.mapIndexed { idx, entry ->
            if (entry.isCorrupt) return@mapIndexed entry
            val updatedFlags = entry.defectFlags.toMutableList()

            if (entry.width > 0 && entry.height > 0) {
                val aspect = entry.width.toFloat() / entry.height.toFloat()
                if (abs(aspect - modeAspect) > 0.08f ||
                    abs(entry.width - modeDim.first) > modeDim.first * 0.1f
                ) {
                    updatedFlags.add(DefectFlag.RES_MISMATCH)
                }
            }

            if (entry.exifTimeMs > 0L && entry.sizeBytes > 0L) {
                val key = entry.exifTimeMs to entry.sizeBytes
                if (!seenKeys.add(key)) {
                    updatedFlags.add(DefectFlag.DUPLICATE)
                }
            }

            // Local median EV jump > 1.5 EV -> EXPOSURE_SPIKE
            val neighbors = mutableListOf<Float>()
            for (j in maxOf(0, idx - 2)..minOf(sorted.lastIndex, idx + 2)) {
                if (j != idx && !sorted[j].isCorrupt && sorted[j].luma > 1f) {
                    neighbors.add(sorted[j].luma)
                }
            }
            if (neighbors.isNotEmpty() && entry.luma > 1f) {
                neighbors.sort()
                val localMed = neighbors[neighbors.size / 2]
                val evJump = abs(log2((entry.luma / localMed).toDouble()))
                if (evJump > 1.5) {
                    updatedFlags.add(DefectFlag.EXPOSURE_SPIKE)
                }
            }

            if (medianSharp > 1f && entry.blurScore < medianSharp * 0.25f) {
                updatedFlags.add(DefectFlag.SOFT_OR_BLUR)
            }

            entry.copy(defectFlags = updatedFlags)
        }

        return Triple(result, gapWarnings, aspectLabel)
    }

    private fun computeLumaAndSharpness(bmp: Bitmap): Pair<Float, Float> {
        val w = bmp.width
        val h = bmp.height
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val lumaBuf = FloatArray(w * h)
        var sumY = 0.0
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            lumaBuf[i] = y
            sumY += y
        }
        val meanY = (sumY / pixels.size.coerceAtLeast(1)).toFloat()

        // Fast discrete Laplacian variance
        var sumLap = 0.0
        var sumLapSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val lap = 4f * lumaBuf[i] -
                    lumaBuf[i - 1] - lumaBuf[i + 1] -
                    lumaBuf[i - w] - lumaBuf[i + w]
                sumLap += lap
                sumLapSq += lap * lap
                count++
            }
        }
        val variance = if (count > 0) {
            val m = sumLap / count
            ((sumLapSq / count) - m * m).coerceAtLeast(0.0).toFloat()
        } else 0f

        return meanY to variance
    }

    private fun hasValidJpegEoi(context: Context, uri: Uri, sizeBytes: Long): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val toSkip = (sizeBytes - 64L).coerceAtLeast(0L)
                if (toSkip > 0L) {
                    var skipped = 0L
                    while (skipped < toSkip) {
                        val s = stream.skip(toSkip - skipped)
                        if (s <= 0L) break
                        skipped += s
                    }
                }
                val tail = stream.readBytes()
                for (i in tail.lastIndex downTo 1) {
                    if (tail[i - 1] == 0xFF.toByte() && tail[i] == 0xD9.toByte()) {
                        return@use true
                    }
                }
                tail.size < 2 // Fallback true if stream couldn't seek cleanly
            } ?: false
        }.getOrDefault(true)
    }

    private fun listTreeCandidates(
        context: Context,
        treeUri: Uri
    ): Pair<List<RawDocCandidate>, Int> {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val candidates = mutableListOf<RawDocCandidate>()
        var rawSkipped = 0
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val mime = c.getString(3) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: id
                    val size = c.getLong(2)
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    when {
                        ext in RAW_EXT -> rawSkipped++
                        ext in SUPPORTED_EXT -> {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            candidates.add(RawDocCandidate(docUri, name, size))
                        }
                    }
                }
            }
        }
        return candidates to rawSkipped
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "frame.jpg"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        return name to size
    }

    private fun parseExifTimeMs(dt: String?, sub: String?): Long {
        if (dt.isNullOrBlank()) return 0L
        return runCatching {
            val base = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(dt)?.time ?: 0L
            val ms = sub?.take(3)?.padEnd(3, '0')?.toLongOrNull() ?: 0L
            base + ms
        }.getOrDefault(0L)
    }

    private fun naturalKey(name: String): Long {
        val matches = Regex("\\d+").findAll(name).lastOrNull()?.value ?: return Long.MAX_VALUE
        return matches.toLongOrNull() ?: Long.MAX_VALUE
    }

    private fun formatAspectLabel(w: Int, h: Int): String {
        if (w <= 0 || h <= 0) return "3:2"
        val r = w.toFloat() / h.toFloat()
        return when {
            abs(r - (16f / 9f)) < 0.08f -> "16:9"
            abs(r - 1.5f) < 0.08f -> "3:2"
            abs(r - (4f / 3f)) < 0.08f -> "4:3"
            abs(r - 1f) < 0.08f -> "1:1"
            abs(r - (9f / 16f)) < 0.08f -> "9:16"
            abs(r - (2f / 3f)) < 0.08f -> "2:3"
            else -> "${(r * 10f).roundToInt() / 10f}:1"
        }
    }
}
