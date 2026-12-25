package com.roshan.graillapse.engine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DefectFlag(val label: String) {
    CORRUPT("CORRUPT"),
    RES_MISMATCH("MISMATCH"),
    BLACKOUT("BLACKOUT"),
    BLOWN_OUT("BLOWN OUT"),
    EXPOSURE_SPIKE("SPIKE"),
    DUPLICATE("DUPLICATE"),
    SOFT_OR_BLUR("SOFT")
}

data class ExternalFrameEntry(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val exifTimeMs: Long,
    val exposureSec: Double,
    val iso: Int,
    val fNumber: Double,
    val orientation: Int,
    val luma: Float,
    val blurScore: Float,
    val defectFlags: List<DefectFlag> = emptyList(),
    val userOverride: String = OVERRIDE_AUTO
) {
    val isCorrupt: Boolean get() = DefectFlag.CORRUPT in defectFlags

    val isFlagged: Boolean get() = defectFlags.isNotEmpty()

    val isSkipped: Boolean
        get() = when {
            isCorrupt -> true
            userOverride == OVERRIDE_SKIP -> true
            userOverride == OVERRIDE_KEEP -> false
            else -> defectFlags.any { it != DefectFlag.SOFT_OR_BLUR }
        }

    companion object {
        const val OVERRIDE_AUTO = "AUTO"
        const val OVERRIDE_SKIP = "SKIP"
        const val OVERRIDE_KEEP = "KEEP"
    }
}

data class ExternalSessionManifest(
    val sessionId: String,
    val sourceTreeUri: String,
    val detectedCameraModel: String,
    val displayTitle: String,
    val createdAt: Long,
    val isExternal: Boolean = true,
    val skippedRawCount: Int = 0,
    val gapWarnings: Int = 0,
    val aspectLabel: String = "3:2",
    val frames: List<ExternalFrameEntry> = emptyList()
) {
    val totalCount: Int get() = frames.size
    val validCount: Int get() = frames.count { !it.isSkipped }
    val corruptCount: Int get() = frames.count { DefectFlag.CORRUPT in it.defectFlags }
    val spikeCount: Int get() = frames.count { DefectFlag.EXPOSURE_SPIKE in it.defectFlags }
    val blackoutCount: Int get() = frames.count {
        DefectFlag.BLACKOUT in it.defectFlags || DefectFlag.BLOWN_OUT in it.defectFlags
    }
    val mismatchCount: Int get() = frames.count { DefectFlag.RES_MISMATCH in it.defectFlags }
    val duplicateCount: Int get() = frames.count { DefectFlag.DUPLICATE in it.defectFlags }
    val softCount: Int get() = frames.count { DefectFlag.SOFT_OR_BLUR in it.defectFlags }
    val flaggedFrames: List<ExternalFrameEntry> get() = frames.filter { it.isFlagged }
}

/**
 * Zero-copy manifest store for imported SAF folders/files.
 * Never duplicates source photos into internal storage — stores only
 * `external_session.json` + lightweight `session.json` + `spikes.txt`.
 */
class ExternalSessionStore(private val context: Context) {

    private val sessionStore = SessionStore(context)

    fun generateExternalSessionId(): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "EXT_$ts"
    }

    fun externalManifestFile(sessionId: String): File =
        File(sessionStore.sessionDir(sessionId), "external_session.json")

    fun save(manifest: ExternalSessionManifest): SessionSummary {
        val dir = sessionStore.sessionDir(manifest.sessionId).apply { mkdirs() }
        writeAtomic(externalManifestFile(manifest.sessionId)) { out ->
            out.write(manifestToJson(manifest).toString(2).toByteArray(Charsets.UTF_8))
        }

        // Write spikes.txt so Export Studio's existing AUTO-SKIP / KEEP ALL works out of the box.
        val spikeFile = sessionStore.spikeLogFile(manifest.sessionId)
        BufferedWriter(FileWriter(spikeFile, false)).use { bw ->
            manifest.frames.filter { it.isSkipped }.forEach { entry ->
                val reason = entry.defectFlags.joinToString("+") { it.name }.ifBlank { "USER_SKIP" }
                bw.write("${entry.displayName},$reason\n")
            }
        }

        // Write compatible session.json so SessionStore.listSessions() picks it up seamlessly.
        val sessionJson = JSONObject().apply {
            put("session_id", manifest.sessionId)
            put("session_name", manifest.displayTitle)
            put("preset_id", LapsePresetId.SUNSET.name)
            put("target_shots", manifest.validCount)
            put("frame_count", manifest.totalCount)
            put("interval_ms", 4000L)
            put("created_at_ms", manifest.createdAt)
            put("completed", true)
            put("is_external", true)
            put("camera_model", manifest.detectedCameraModel)
            put("aspect_label", manifest.aspectLabel)
            put("skipped_raw_count", manifest.skippedRawCount)
            put("gap_count", manifest.gapWarnings)
            put("defect_count", manifest.flaggedFrames.size)
            put("capture_raw", false)
            put("thumbnail_uri", manifest.frames.firstOrNull { !it.isCorrupt }?.uri ?: "")
        }
        writeAtomic(sessionStore.manifestFile(manifest.sessionId)) { out ->
            out.write(sessionJson.toString(2).toByteArray(Charsets.UTF_8))
        }

        return SessionSummary(
            sessionId = manifest.sessionId,
            name = manifest.displayTitle,
            presetId = LapsePresetId.SUNSET,
            frameCount = manifest.validCount,
            targetShots = manifest.totalCount,
            intervalMs = 4000L,
            createdAtMs = manifest.createdAt,
            folderPath = dir.absolutePath,
            thumbnailPath = manifest.frames.firstOrNull { !it.isCorrupt }?.uri,
            completed = true,
            isExternal = true,
            cameraModel = manifest.detectedCameraModel,
            defectCount = manifest.flaggedFrames.size
        )
    }

    fun load(sessionId: String): ExternalSessionManifest? {
        val f = externalManifestFile(sessionId)
        if (!f.exists()) return null
        return runCatching {
            val j = JSONObject(f.readText())
            val arr = j.optJSONArray("frames") ?: JSONArray()
            val frames = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val flagsArr = o.optJSONArray("defect_flags") ?: JSONArray()
                    val flags = buildList {
                        for (k in 0 until flagsArr.length()) {
                            runCatching { add(DefectFlag.valueOf(flagsArr.getString(k))) }
                        }
                    }
                    add(
                        ExternalFrameEntry(
                            uri = o.getString("uri"),
                            displayName = o.optString("display_name", "frame_$i.jpg"),
                            sizeBytes = o.optLong("size_bytes", 0L),
                            width = o.optInt("width", 0),
                            height = o.optInt("height", 0),
                            exifTimeMs = o.optLong("exif_time_ms", 0L),
                            exposureSec = o.optDouble("exposure_sec", 0.0),
                            iso = o.optInt("iso", 0),
                            fNumber = o.optDouble("f_number", 0.0),
                            orientation = o.optInt("orientation", 0),
                            luma = o.optDouble("luma", 0.0).toFloat(),
                            blurScore = o.optDouble("blur_score", 0.0).toFloat(),
                            defectFlags = flags,
                            userOverride = o.optString("user_override", ExternalFrameEntry.OVERRIDE_AUTO)
                        )
                    )
                }
            }
            ExternalSessionManifest(
                sessionId = j.optString("session_id", sessionId),
                sourceTreeUri = j.optString("source_tree_uri", ""),
                detectedCameraModel = j.optString("detected_camera_model", "External Camera"),
                displayTitle = j.optString("display_title", sessionId),
                createdAt = j.optLong("created_at", System.currentTimeMillis()),
                isExternal = true,
                skippedRawCount = j.optInt("skipped_raw_count", 0),
                gapWarnings = j.optInt("gap_warnings", 0),
                aspectLabel = j.optString("aspect_label", "3:2"),
                frames = frames
            )
        }.getOrNull()
    }

    private fun manifestToJson(m: ExternalSessionManifest): JSONObject {
        val arr = JSONArray()
        m.frames.forEach { entry ->
            val flags = JSONArray()
            entry.defectFlags.forEach { flags.put(it.name) }
            arr.put(
                JSONObject().apply {
                    put("uri", entry.uri)
                    put("display_name", entry.displayName)
                    put("size_bytes", entry.sizeBytes)
                    put("width", entry.width)
                    put("height", entry.height)
                    put("exif_time_ms", entry.exifTimeMs)
                    put("exposure_sec", entry.exposureSec)
                    put("iso", entry.iso)
                    put("f_number", entry.fNumber)
                    put("orientation", entry.orientation)
                    put("luma", entry.luma.toDouble())
                    put("blur_score", entry.blurScore.toDouble())
                    put("defect_flags", flags)
                    put("user_override", entry.userOverride)
                }
            )
        }
        return JSONObject().apply {
            put("session_id", m.sessionId)
            put("source_tree_uri", m.sourceTreeUri)
            put("detected_camera_model", m.detectedCameraModel)
            put("display_title", m.displayTitle)
            put("created_at", m.createdAt)
            put("is_external", true)
            put("skipped_raw_count", m.skippedRawCount)
            put("gap_warnings", m.gapWarnings)
            put("aspect_label", m.aspectLabel)
            put("frames", arr)
        }
    }

    private fun writeAtomic(target: File, writeBody: (FileOutputStream) -> Unit) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            writeBody(out)
            out.flush()
            try { out.fd.sync() } catch (_: Exception) {}
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }
}
