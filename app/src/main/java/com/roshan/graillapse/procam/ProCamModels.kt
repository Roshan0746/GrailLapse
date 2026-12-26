package com.roshan.graillapse.procam

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.exifinterface.media.ExifInterface
import com.roshan.graillapse.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
enum class ProCamMode(
    val id: String,
    val title: String,
    val cornerBadge: String,
    val outputSummary: String,
    val shortBenefit: String,
    val framesSpec: String,
    val tripodSpec: String,
    val timeSpec: String,
    @DrawableRes val beforeDrawable: Int,
    @DrawableRes val afterDrawable: Int,
    val guideWhatItDoes: String,
    val guideSteps: List<String>,
    val guideProTip: String,
    val guideAvoid: String
) {
    AEB_BRACKET(
        id = "AEB",
        title = "AEB Bracket HDR",
        cornerBadge = "EV LADDER",
        outputSummary = "5 JPEGs + 1 HDR",
        shortBenefit = "Locks ISO & sweeps shutter across EV stops, then fuses shadows and highlights without halos.",
        framesSpec = "3 / 5 / 7F",
        tripodSpec = "Recommended",
        timeSpec = "2–8s",
        beforeDrawable = R.drawable.procam_aeb_before,
        afterDrawable = R.drawable.procam_aeb_after,
        guideWhatItDoes = "Captures an exposure bracket (3, 5, or 7 JPEGs) at fixed ISO by varying only shutter speed, then runs Mertens multi-exposure fusion (Contrast × Saturation × Well-Exposedness) to produce a clean HDR master.",
        guideSteps = listOf(
            "Frame your high-contrast scene (sunset, sunlit interior, or window view) and lock horizon.",
            "Choose bracket count (3F / 5F / 7F), EV step (±0.7 / ±1.0 / ±2.0 EV), and AUTO FUSION.",
            "Hold steady or use a tripod, tap SHUTTER, and wait for FUSED_HDR.jpg to finish."
        ),
        guideProTip = "Use 5F at ±1.0 EV for golden hour sunsets so bright sun highlights and deep foreground stay balanced.",
        guideAvoid = "Avoid ±2.0 EV 7F handheld in low light where slow dark frames may introduce motion blur."
    ),
    LIVE_ND(
        id = "LIVE_ND",
        title = "Live ND Silk",
        cornerBadge = "NO FILTER",
        outputSummary = "ND8–64 SILK JPG",
        shortBenefit = "Streams up to 64 exposures through a zero-OOM accumulator to turn waterfalls and clouds silky without glass ND.",
        framesSpec = "8–64F",
        tripodSpec = "Required",
        timeSpec = "4–25s",
        beforeDrawable = R.drawable.procam_livend_before,
        afterDrawable = R.drawable.procam_livend_after,
        guideWhatItDoes = "Replaces physical ND8–ND64 glass filters computationally. Streams frames directly into a single RGB accumulator with HorizonSensor >0.35° tripod-bump protection.",
        guideSteps = listOf(
            "Mount phone firmly on a tripod facing moving water, waves, or fast clouds.",
            "Select ND8 (8F), ND16 (16F), ND32 (32F), or ND64 (64F) smooth strength.",
            "Tap SHUTTER. Any frame where wind/footsteps tilt >0.35° is automatically skipped."
        ),
        guideProTip = "ND32 or ND64 in bright afternoon sun produces creamy waterfall silk while keeping base ISO noise clean.",
        guideAvoid = "Never shoot Live ND handheld — even tiny wrist drift softens static rocks and trees."
    ),
    LIVE_COMPOSITE(
        id = "COMPOSITE",
        title = "Live Composite",
        cornerBadge = "LIGHTEN LIVE",
        outputSummary = "LIVE LIGHT TRAILS",
        shortBenefit = "Freezes a dark base frame, then paints only brighter light trails live until you tap STOP.",
        framesSpec = "Unlimited",
        tripodSpec = "Required",
        timeSpec = "Manual Stop",
        beforeDrawable = R.drawable.procam_composite_before,
        afterDrawable = R.drawable.procam_composite_after,
        guideWhatItDoes = "Locks Frame 0 as your dark base exposure, then applies noise-gated LIGHTEN (max) blending in real time only where pixels exceed base + sensor noise floor.",
        guideSteps = listOf(
            "Lock tripod framing road traffic, light painting, fireworks, or starry ridge.",
            "Pick base interval (0.5s / 1.0s / 2.0s) and glow threshold (LOW / MID / HIGH).",
            "Tap START, watch trails grow live on screen, then tap STOP whenever the frame looks right."
        ),
        guideProTip = "Use MID glow threshold for car light trails and HIGH threshold in noisy urban skies.",
        guideAvoid = "Do not nudge the tripod or shine flashlights near the foreground once Frame 0 is locked."
    ),
    ASTRO_STACK(
        id = "ASTRO",
        title = "Astro Star Stack",
        cornerBadge = "15s MAX CAP",
        outputSummary = "ALIGNED + CLEAN SKY",
        shortBenefit = "Aligns Earth rotation between 15s-capped night frames and sigma-clips out plane trails and sensor noise.",
        framesSpec = "5–20F",
        tripodSpec = "Required",
        timeSpec = "1–5 min",
        beforeDrawable = R.drawable.procam_astro_before,
        afterDrawable = R.drawable.procam_astro_after,
        guideWhatItDoes = "Shoots 5–20 night sky frames capped strictly at 15s max (ISO 800–3200, MF ∞, 4000K), detects star centroids to align sky drift, and removes planes/satellites via sigma-clipped mean.",
        guideSteps = listOf(
            "Point locked tripod at Milky Way or dark night sky away from streetlights.",
            "Pick stack count (5F / 10F / 15F / 20F) and shutter (8s–15s max). Enable RED mode if dark-adapted.",
            "Tap SHUTTER. Screen auto-dims during long capture and ThermalGuard watches battery heat."
        ),
        guideProTip = "Enable KEEP FRAMES if you also want to re-stack or build a Star Trail MP4 in Export Studio later.",
        guideAvoid = "Avoid heavy trees covering >50% of the frame when aligning stars if wind is blowing branches."
    ),
    CROWD_ERASER(
        id = "ERASER",
        title = "Crowd Eraser",
        cornerBadge = "MEDIAN STACK",
        outputSummary = "CLEAN EMPTY SCENE",
        shortBenefit = "Computes an OOM-proof 8-strip temporal median across spaced shots to vanish moving tourists and cars.",
        framesSpec = "5 / 7 / 11F",
        tripodSpec = "Required",
        timeSpec = "6–30s",
        beforeDrawable = R.drawable.procam_eraser_before,
        afterDrawable = R.drawable.procam_eraser_after,
        guideWhatItDoes = "Captures spaced frames (1s–3s apart) and sorts every R/G/B pixel across 8 memory-safe horizontal strips to pick the exact temporal median, leaving only static architecture.",
        guideSteps = listOf(
            "Lock tripod overlooking a busy monument, street, or tourist viewpoint.",
            "Pick frame count (5F / 7F / 11F) and gap (1.0s / 2.0s / 3.0s) so people move between shots.",
            "Tap SHUTTER and wait while the 8-strip median engine erases moving subjects."
        ),
        guideProTip = "Use 11F with 2.0s gap in slow-moving plazas so nobody occupies the exact same spot in >5 frames.",
        guideAvoid = "Someone standing completely still in one spot for over half the sequence will remain visible."
    ),
    FOCUS_STACK(
        id = "FOCUS",
        title = "Focus Stack",
        cornerBadge = "AF STEPPER",
        outputSummary = "SLICES + MERGED",
        shortBenefit = "Steps Hardware AF diopters from near foreground to ∞ and merges a tack-sharp front-to-back photo.",
        framesSpec = "3–15F",
        tripodSpec = "Recommended",
        timeSpec = "2–10s",
        beforeDrawable = R.drawable.procam_focus_before,
        afterDrawable = R.drawable.procam_focus_after,
        guideWhatItDoes = "Steps LENS_FOCUS_DISTANCE evenly in diopters from close foreground to 0.0 (∞), saves all slices, and creates a feathered Laplacian sharpness-weighted merged JPEG.",
        guideSteps = listOf(
            "Check that your selected lens supports variable manual focus (Main/UW lenses with AF motor).",
            "Choose slice count (3F / 5F / 9F / 15F) and focus span (MACRO / MID / NEAR→∞).",
            "Hold steady or tripod-mount and tap SHUTTER to sweep focus planes and merge automatically."
        ),
        guideProTip = "Use NEAR→∞ with 9F for dramatic foreground wildflowers with crisp distant mountain peaks.",
        guideAvoid = "Fixed-focus lenses (0.0 diopter minimum) cannot focus-sweep and will stay disabled safely."
    )
}

data class ProCamResult(
    val mode: ProCamMode,
    val outputUri: Uri?,
    val folderLabel: String,
    val fileName: String,
    val previewThumb: Bitmap?,
    val summaryText: String
)

data class ProCamRunState(
    val running: Boolean = false,
    val completedCount: Int = 0,
    val targetCount: Int = 0,
    val statusText: String = "READY",
    val bumpWarning: String? = null,
    val oledDimmed: Boolean = false,
    val liveCompositeThumb: Bitmap? = null,
    val lastResult: ProCamResult? = null,
    val errorMessage: String? = null
)

enum class GlowSensitivity(val label: String, val deltaThreshold: Float) {
    LOW("LOW", 18f),
    MID("MID", 10f),
    HIGH("HIGH", 5f)
}

enum class FocusSpan(val label: String, val startRatio: Float) {
    MACRO("MACRO", 0.95f),
    MID("MID", 0.50f),
    NEAR_INF("NEAR→∞", 0.80f)
}

data class ProCamModeConfig(
    // AEB
    val aebFrames: Int = 5,
    val aebEvStep: Float = 1.0f,
    val aebAutoFusion: Boolean = true,
    // Live ND
    val liveNdFrames: Int = 16,
    // Live Composite
    val compositeIntervalMs: Long = 1000L,
    val glowSensitivity: GlowSensitivity = GlowSensitivity.MID,
    // Astro Stack (strict 15s max cap)
    val astroFrames: Int = 10,
    val astroShutterSec: Int = 12,
    val astroIso: Int = 1600,
    val astroKeepFrames: Boolean = false,
    // Crowd Eraser
    val eraserFrames: Int = 7,
    val eraserGapMs: Long = 1500L,
    // Focus Stack
    val focusSlices: Int = 5,
    val focusSpan: FocusSpan = FocusSpan.NEAR_INF
)

object ProCamSaveHelper {

    fun createRunFolderName(mode: ProCamMode): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${mode.id}_$ts"
    }

    fun timestampTag(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    fun saveJpegToDcim(
        context: Context,
        subFolder: String,
        fileName: String,
        jpegBytes: ByteArray
    ): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DCIM}/GrailLapse/PRO_CAM/$subFolder"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                runCatching {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(jpegBytes)
                        out.flush()
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }.onFailure {
                    runCatching { resolver.delete(uri, null, null) }
                }
                return uri
            }
        }

        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            "GrailLapse/PRO_CAM/$subFolder"
        ).apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            out.write(jpegBytes)
            out.flush()
        }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
        return Uri.fromFile(file)
    }

    fun compressBitmapToJpegBytes(bitmap: Bitmap, quality: Int = 95): ByteArray {
        val baos = ByteArrayOutputStream(512 * 1024)
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(70, 100), baos)
        return baos.toByteArray()
    }

    fun copyExifToFile(srcFile: File, dstFile: File, overrideOrientation: Int? = null) {
        runCatching {
            val src = ExifInterface(srcFile.absolutePath)
            val dst = ExifInterface(dstFile.absolutePath)
            val tags = arrayOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_ORIENTATION
            )
            tags.forEach { tag ->
                src.getAttribute(tag)?.let { dst.setAttribute(tag, it) }
            }
            if (overrideOrientation != null) {
                dst.setAttribute(ExifInterface.TAG_ORIENTATION, overrideOrientation.toString())
            }
            dst.saveAttributes()
        }
    }

    fun saveFileViaMediaStore(
        context: Context,
        subFolder: String,
        fileName: String,
        sourceFile: File
    ): Uri? {
        val bytes = sourceFile.readBytes()
        return saveJpegToDcim(context, subFolder, fileName, bytes)
    }

    fun decodeOrientedThumbnail(bytes: ByteArray, maxDim: Int = 360): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val rot = runCatching {
            val exif = ExifInterface(bytes.inputStream())
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (rot == 0f) return raw
        val m = Matrix().apply { postRotate(rot) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (rotated != raw) raw.recycle()
        return rotated
    }

    fun decodeFileBounded(file: File, maxLongEdge: Int = 3072): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxLongEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}

/**
 * Off-main-thread LruCache holding all 12 Pro Cam Before/After WebP bitmaps
 * pre-decoded in RGB_565 (inScaled = false) so LazyColumn scroll hits zero decode jank.
 */
object ProCamDrawableCache {
    private const val MAX_CACHE_BYTES = 18 * 1024 * 1024
    private val cache = object : LruCache<Int, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: Int, value: ImageBitmap): Int {
            return value.asAndroidBitmap().allocationByteCount.coerceAtLeast(1)
        }
    }

    fun get(resId: Int): ImageBitmap? = cache.get(resId)

    suspend fun loadIfNeeded(context: Context, resId: Int): ImageBitmap? {
        cache.get(resId)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(resId)?.let { return@withContext it }
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
                inScaled = false
            }
            val bmp = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return@withContext null
            val img = bmp.asImageBitmap()
            cache.put(resId, img)
            img
        }
    }

    suspend fun preloadAll(context: Context) {
        withContext(Dispatchers.IO) {
            ProCamMode.entries.forEach { mode ->
                loadIfNeeded(context, mode.beforeDrawable)
                loadIfNeeded(context, mode.afterDrawable)
            }
        }
    }
}

