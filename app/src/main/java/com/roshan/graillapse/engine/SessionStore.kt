package com.roshan.graillapse.engine

import android.content.Context
import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages app-scoped external storage sessions:
 * Movies/GrailLapse/<sessionId>/
 *   ├── session.json
 *   ├── telemetry.csv  (idx,timestamp_ns,exposure_ns,iso,luma,ev_shift,file_name)
 *   └── frames/
 *       ├── IMG_00001.jpg
 *       └── ...
 */
class SessionStore(private val context: Context) {

    val rootDir: File by lazy {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(context.filesDir, "Movies")
        File(base, "GrailLapse").apply { mkdirs() }
    }

    fun generateSessionId(presetId: LapsePresetId): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${presetId.name}_$ts"
    }

    fun sessionDir(sessionId: String): File = File(rootDir, sessionId)
    fun framesDir(sessionId: String): File = File(sessionDir(sessionId), "frames")
    fun manifestFile(sessionId: String): File = File(sessionDir(sessionId), "session.json")
    fun telemetryFile(sessionId: String): File = File(sessionDir(sessionId), "telemetry.csv")

    fun createOrOpenSession(config: SessionConfig): File {
        val dir = sessionDir(config.sessionId).apply { mkdirs() }
        framesDir(config.sessionId).mkdirs()
        writeManifest(config, frameCount = countFrames(config.sessionId), completed = false)

        val csv = telemetryFile(config.sessionId)
        if (!csv.exists()) {
            csv.writeText("idx,timestamp_ns,exposure_ns,iso,luma,ev_shift,file_name\n")
        }
        return dir
    }

    fun saveJpegFrame(sessionId: String, index: Int, jpegBytes: ByteArray): File {
        val fileName = String.format(Locale.US, "IMG_%06d.jpg", index)
        val target = File(framesDir(sessionId), fileName)
        val tmp = File(framesDir(sessionId), "$fileName.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(jpegBytes)
            out.flush()
            try { out.fd.sync() } catch (_: Exception) {}
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    fun saveDngFrame(sessionId: String, index: Int, writer: (FileOutputStream) -> Unit): File {
        val fileName = String.format(Locale.US, "IMG_%06d.dng", index)
        val target = File(framesDir(sessionId), fileName)
        val tmp = File(framesDir(sessionId), "$fileName.tmp")
        FileOutputStream(tmp).use { out ->
            writer(out)
            out.flush()
            try { out.fd.sync() } catch (_: Exception) {}
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    fun appendTelemetry(sessionId: String, meta: FrameMeta) {
        val csv = telemetryFile(sessionId)
        BufferedWriter(FileWriter(csv, true)).use { bw ->
            bw.write(
                String.format(
                    Locale.US,
                    "%d,%d,%d,%d,%.3f,%.3f,%s\n",
                    meta.index,
                    meta.timestampNs,
                    meta.exposureNs,
                    meta.iso,
                    meta.luma,
                    meta.evShift,
                    meta.fileName
                )
            )
        }
    }

    fun writeManifest(
        config: SessionConfig,
        frameCount: Int,
        completed: Boolean,
        createdAtMs: Long = System.currentTimeMillis()
    ) {
        val existingCreated = readCreatedAt(config.sessionId) ?: createdAtMs
        val json = JSONObject().apply {
            put("session_id", config.sessionId)
            put("session_name", config.sessionName)
            put("preset_id", config.presetId.name)
            put("camera_id", config.cameraId)
            put("ramp_direction", config.rampDirection.name)
            put("interval_ms", config.intervalMs)
            put("target_shots", config.targetShots)
            put("start_delay_sec", config.startDelaySec)
            put("start_exposure_ns", config.startExposureNs)
            put("min_exposure_ns", config.minExposureNs)
            put("max_exposure_ns", config.maxExposureNs)
            put("base_iso", config.baseIso)
            put("max_iso", config.maxIso)
            put("target_luma", config.targetLuma.toDouble())
            put("focus_distance", config.focusDistanceDiopters.toDouble())
            put("awb_locked", config.awbLocked)
            put("capture_raw", config.captureRaw)
            put("jpeg_quality", config.jpegQuality)
            put("frame_count", frameCount)
            put("completed", completed)
            put("created_at_ms", existingCreated)
            put("updated_at_ms", System.currentTimeMillis())
        }
        manifestFile(config.sessionId).writeText(json.toString(2))
    }

    fun loadConfig(sessionId: String): SessionConfig? {
        val f = manifestFile(sessionId)
        if (!f.exists()) return null
        return runCatching {
            val j = JSONObject(f.readText())
            SessionConfig(
                sessionId = j.getString("session_id"),
                sessionName = j.optString("session_name", sessionId),
                presetId = LapsePresetId.valueOf(j.optString("preset_id", LapsePresetId.SUNSET.name)),
                cameraId = j.optString("camera_id", "0"),
                rampDirection = RampDirection.valueOf(j.optString("ramp_direction", RampDirection.DAY_TO_NIGHT.name)),
                intervalMs = j.optLong("interval_ms", 4000L),
                targetShots = j.optInt("target_shots", 300),
                startDelaySec = j.optInt("start_delay_sec", 0),
                startExposureNs = j.optLong("start_exposure_ns", 10_000_000L),
                minExposureNs = j.optLong("min_exposure_ns", 100_000L),
                maxExposureNs = j.optLong("max_exposure_ns", 2_000_000_000L),
                baseIso = j.optInt("base_iso", 100),
                maxIso = j.optInt("max_iso", 1600),
                targetLuma = j.optDouble("target_luma", 108.0).toFloat(),
                focusDistanceDiopters = j.optDouble("focus_distance", 0.0).toFloat(),
                awbLocked = j.optBoolean("awb_locked", true),
                captureRaw = j.optBoolean("capture_raw", false),
                jpegQuality = j.optInt("jpeg_quality", 95)
            )
        }.getOrNull()
    }

    fun listFrames(sessionId: String): List<File> {
        val dir = framesDir(sessionId)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f ->
            f.isFile && f.length() > 0L && (f.name.endsWith(".jpg", ignoreCase = true) || f.name.endsWith(".jpeg", ignoreCase = true))
        }?.sortedWith(
            compareBy<File>(
                { Regex("\\d+").find(it.name)?.value?.toLongOrNull() ?: Long.MAX_VALUE },
                { it.name }
            )
        ) ?: emptyList()
    }

    fun readTelemetry(sessionId: String): List<FrameMeta> {
        val csv = telemetryFile(sessionId)
        if (!csv.exists()) return emptyList()
        val result = mutableListOf<FrameMeta>()
        csv.readLines().drop(1).forEach { line ->
            val parts = line.split(",")
            if (parts.size >= 6) {
                runCatching {
                    result.add(
                        FrameMeta(
                            index = parts[0].toInt(),
                            timestampNs = parts[1].toLong(),
                            exposureNs = parts[2].toLong(),
                            iso = parts[3].toInt(),
                            luma = parts[4].toFloat(),
                            evShift = parts[5].toFloat(),
                            fileName = parts.getOrNull(6) ?: String.format(Locale.US, "IMG_%06d.jpg", parts[0].toInt())
                        )
                    )
                }
            }
        }
        return result
    }

    fun listSessions(): List<SessionSummary> {
        val dirs = rootDir.listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val manifest = File(dir, "session.json")
            if (!manifest.exists()) return@mapNotNull null
            runCatching {
                val j = JSONObject(manifest.readText())
                val frames = listFrames(dir.name)
                SessionSummary(
                    sessionId = dir.name,
                    name = j.optString("session_name", dir.name),
                    presetId = LapsePresetId.valueOf(j.optString("preset_id", LapsePresetId.SUNSET.name)),
                    frameCount = frames.size,
                    targetShots = j.optInt("target_shots", 0),
                    intervalMs = j.optLong("interval_ms", 4000L),
                    createdAtMs = j.optLong("created_at_ms", dir.lastModified()),
                    folderPath = dir.absolutePath,
                    thumbnailPath = frames.lastOrNull()?.absolutePath ?: frames.firstOrNull()?.absolutePath,
                    completed = j.optBoolean("completed", false)
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAtMs }
    }

    fun deleteSession(sessionId: String): Boolean {
        return sessionDir(sessionId).deleteRecursively()
    }

    fun countFrames(sessionId: String): Int = listFrames(sessionId).size

    fun freeStorageMb(): Long {
        return runCatching {
            val stat = StatFs(rootDir.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(0L)
    }

    private fun readCreatedAt(sessionId: String): Long? {
        val f = manifestFile(sessionId)
        if (!f.exists()) return null
        return runCatching { JSONObject(f.readText()).optLong("created_at_ms") }.getOrNull()
    }
}
