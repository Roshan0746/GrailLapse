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
 * Manages app-scoped external storage sessions with crash/thermal-proof resume checkpoints:
 * Movies/GrailLapse/<sessionId>/
 *   ├── session.json   (atomic manifest + live last_exposure_ns / last_iso / last_wb_kelvin checkpoint)
 *   ├── telemetry.csv  (idx,timestamp_ns,exposure_ns,iso,luma,ev_shift,file_name)
 *   ├── fg_log.csv     (fg_idx,sky_idx,timestamp_ns,exposure_ns,iso,file_name)
 *   ├── frames/        (Priority 1 sky/star stream — untouchable)
 *   └── fg/            (Optional Dual-Zone foreground reference frames)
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
    fun fgDir(sessionId: String): File = File(sessionDir(sessionId), "fg")
    fun manifestFile(sessionId: String): File = File(sessionDir(sessionId), "session.json")
    fun telemetryFile(sessionId: String): File = File(sessionDir(sessionId), "telemetry.csv")
    fun fgLogFile(sessionId: String): File = File(sessionDir(sessionId), "fg_log.csv")
    fun spikeLogFile(sessionId: String): File = File(sessionDir(sessionId), "spikes.txt")

    fun appendSpikeFrame(sessionId: String, frameIndex: Int, reason: String, fileName: String = "") {
        val f = spikeLogFile(sessionId)
        runCatching {
            f.parentFile?.mkdirs()
            val name = if (fileName.isNotBlank()) fileName else String.format(Locale.US, "IMG_%06d.jpg", frameIndex)
            BufferedWriter(FileWriter(f, true)).use { bw ->
                bw.write("$name,$reason\n")
            }
        }
    }

    fun readSpikeFrameNames(sessionId: String): Set<String> {
        val f = spikeLogFile(sessionId)
        if (!f.exists()) return emptySet()
        return runCatching {
            f.readLines().mapNotNull { line ->
                val tok = line.substringBefore(',').trim()
                when {
                    tok.endsWith(".jpg", ignoreCase = true) || tok.endsWith(".jpeg", ignoreCase = true) -> tok
                    tok.toIntOrNull() != null -> String.format(Locale.US, "IMG_%06d.jpg", tok.toInt())
                    else -> null
                }
            }.toSet()
        }.getOrDefault(emptySet())
    }

    fun readSpikeFrameIndices(sessionId: String): Set<Int> {
        return readSpikeFrameNames(sessionId)
            .mapNotNull { name -> Regex("\\d+").find(name)?.value?.toIntOrNull() }
            .toSet()
    }

    fun createOrOpenSession(config: SessionConfig): File {
        val dir = sessionDir(config.sessionId).apply { mkdirs() }
        framesDir(config.sessionId).mkdirs()
        if (config.fgMode != DualZoneFgMode.OFF) {
            fgDir(config.sessionId).mkdirs()
            val fgCsv = fgLogFile(config.sessionId)
            if (!fgCsv.exists()) {
                fgCsv.writeText("fg_idx,sky_idx,timestamp_ns,exposure_ns,iso,file_name\n")
            }
        }
        writeManifest(
            config = config,
            frameCount = countFrames(config.sessionId),
            completed = false,
            lastExposureNs = config.startExposureNs,
            lastIso = config.baseIso,
            lastEvShift = 0f
        )

        val csv = telemetryFile(config.sessionId)
        if (!csv.exists()) {
            csv.writeText("idx,timestamp_ns,exposure_ns,iso,luma,ev_shift,file_name\n")
        }
        return dir
    }

    private fun writeAtomic(target: File, writeBody: (FileOutputStream) -> Unit): File {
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
        return target
    }

    fun saveJpegFrame(sessionId: String, index: Int, jpegBytes: ByteArray): File {
        val fileName = String.format(Locale.US, "IMG_%06d.jpg", index)
        return writeAtomic(File(framesDir(sessionId), fileName)) { out ->
            out.write(jpegBytes)
        }
    }

    fun saveForegroundFrame(sessionId: String, fgIndex: Int, jpegBytes: ByteArray): File {
        val fileName = String.format(Locale.US, "FG_%06d.jpg", fgIndex)
        return writeAtomic(File(fgDir(sessionId), fileName)) { out ->
            out.write(jpegBytes)
        }
    }

    fun saveDngFrame(sessionId: String, index: Int, writer: (FileOutputStream) -> Unit): File {
        val fileName = String.format(Locale.US, "IMG_%06d.dng", index)
        return writeAtomic(File(framesDir(sessionId), fileName), writer)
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

    fun appendFgLog(sessionId: String, meta: FgFrameMeta) {
        val csv = fgLogFile(sessionId)
        if (!csv.exists()) {
            csv.parentFile?.mkdirs()
            csv.writeText("fg_idx,sky_idx,timestamp_ns,exposure_ns,iso,file_name\n")
        }
        BufferedWriter(FileWriter(csv, true)).use { bw ->
            bw.write(
                String.format(
                    Locale.US,
                    "%d,%d,%d,%d,%d,%s\n",
                    meta.fgIndex,
                    meta.skyFrameIndex,
                    meta.timestampNs,
                    meta.exposureNs,
                    meta.iso,
                    meta.fileName
                )
            )
        }
    }

    fun writeManifest(
        config: SessionConfig,
        frameCount: Int,
        completed: Boolean,
        createdAtMs: Long = System.currentTimeMillis(),
        lastExposureNs: Long = config.startExposureNs,
        lastIso: Int = config.baseIso,
        lastEvShift: Float = 0f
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
            put("wb_kelvin", config.wbKelvin)
            put("capture_raw", config.captureRaw)
            put("jpeg_quality", config.jpegQuality)
            put("fg_mode", config.fgMode.name)
            put("frame_count", frameCount)
            put("completed", completed)
            put("last_exposure_ns", lastExposureNs)
            put("last_iso", lastIso)
            put("last_ev_shift", lastEvShift.toDouble())
            put("created_at_ms", existingCreated)
            put("updated_at_ms", System.currentTimeMillis())
        }
        val bytes = json.toString(2).toByteArray(Charsets.UTF_8)
        writeAtomic(manifestFile(config.sessionId)) { out -> out.write(bytes) }
    }

    fun markCompleted(sessionId: String) {
        val cfg = loadConfig(sessionId) ?: return
        val count = countFrames(sessionId)
        writeManifest(cfg, frameCount = count, completed = true)
    }

    fun loadConfig(sessionId: String): SessionConfig? {
        val f = manifestFile(sessionId)
        if (!f.exists()) return null
        return runCatching {
            val j = JSONObject(f.readText())
            val fgRaw = j.optString("fg_mode", DualZoneFgMode.OFF.name)
            val parsedFg = runCatching { DualZoneFgMode.valueOf(fgRaw) }.getOrDefault(DualZoneFgMode.OFF)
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
                wbKelvin = j.optInt("wb_kelvin", 0),
                captureRaw = j.optBoolean("capture_raw", false),
                jpegQuality = j.optInt("jpeg_quality", 95),
                fgMode = parsedFg
            )
        }.getOrNull()
    }

    /**
     * Loads full crash/thermal resume checkpoint restoring the exact last exposure, ISO, WB,
     * and cumulative EV shift recorded before interruption.
     */
    fun loadResumeCheckpoint(sessionId: String): ResumeCheckpoint? {
        val cfg = loadConfig(sessionId) ?: return null
        val f = manifestFile(sessionId)
        val j = runCatching { JSONObject(f.readText()) }.getOrNull()
        val lastTelemetry = readTelemetry(sessionId).lastOrNull()
        val lastExp = lastTelemetry?.exposureNs
            ?: j?.optLong("last_exposure_ns", cfg.startExposureNs)?.takeIf { it > 0L }
            ?: cfg.startExposureNs
        val lastIso = lastTelemetry?.iso
            ?: j?.optInt("last_iso", cfg.baseIso)?.takeIf { it > 0 }
            ?: cfg.baseIso
        val lastEv = lastTelemetry?.evShift
            ?: j?.optDouble("last_ev_shift", 0.0)?.toFloat()
            ?: 0f
        val nextIdx = countFrames(sessionId) + 1
        val resumedConfig = cfg.copy(
            startExposureNs = lastExp,
            baseIso = lastIso
        )
        return ResumeCheckpoint(
            config = resumedConfig,
            nextFrameIndex = nextIdx,
            lastExposureNs = lastExp,
            lastIso = lastIso,
            lastWbKelvin = cfg.wbKelvin,
            lastEvShift = lastEv
        )
    }

    /**
     * Finds the most recent incomplete session with >= 1 captured frame for crash/thermal recovery banner.
     */
    fun findLatestIncompleteSession(): SessionSummary? {
        return listSessions().firstOrNull { !it.completed && it.frameCount > 0 }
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

    fun listForegroundFrames(sessionId: String): List<File> {
        val dir = fgDir(sessionId)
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

    fun readFgLog(sessionId: String): List<FgFrameMeta> {
        val csv = fgLogFile(sessionId)
        if (!csv.exists()) return emptyList()
        val result = mutableListOf<FgFrameMeta>()
        runCatching {
            csv.readLines().drop(1).forEach { line ->
                val parts = line.split(",")
                if (parts.size >= 5) {
                    runCatching {
                        result.add(
                            FgFrameMeta(
                                fgIndex = parts[0].toInt(),
                                skyFrameIndex = parts[1].toInt(),
                                timestampNs = parts[2].toLong(),
                                exposureNs = parts[3].toLong(),
                                iso = parts[4].toInt(),
                                fileName = parts.getOrNull(5) ?: String.format(Locale.US, "FG_%06d.jpg", parts[0].toInt())
                            )
                        )
                    }
                }
            }
        }
        return result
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
            val frames = listFrames(dir.name)
            val parsed = if (manifest.exists()) {
                runCatching {
                    val j = JSONObject(manifest.readText())
                    val isExternal = j.optBoolean("is_external", false)
                    val thumb = if (isExternal) {
                        j.optString("thumbnail_uri").takeIf { it.isNotBlank() }
                    } else {
                        frames.lastOrNull()?.absolutePath ?: frames.firstOrNull()?.absolutePath
                    }
                    val count = if (isExternal) j.optInt("target_shots", frames.size) else frames.size
                    SessionSummary(
                        sessionId = dir.name,
                        name = j.optString("session_name", dir.name),
                        presetId = runCatching {
                            LapsePresetId.valueOf(j.optString("preset_id", LapsePresetId.SUNSET.name))
                        }.getOrDefault(LapsePresetId.SUNSET),
                        frameCount = count,
                        targetShots = j.optInt("target_shots", 0),
                        intervalMs = j.optLong("interval_ms", 4000L),
                        createdAtMs = j.optLong("created_at_ms", dir.lastModified()),
                        folderPath = dir.absolutePath,
                        thumbnailPath = thumb,
                        completed = j.optBoolean("completed", false),
                        isExternal = isExternal,
                        cameraModel = j.optString("camera_model", ""),
                        defectCount = j.optInt("defect_count", 0)
                    )
                }.getOrNull()
            } else null
            // Self-healing recovery: if session.json is missing/corrupt but valid JPEGs exist, rebuild summary!
            parsed ?: if (frames.isNotEmpty()) {
                SessionSummary(
                    sessionId = dir.name,
                    name = "${dir.name} (RECOVERED)",
                    presetId = LapsePresetId.SUNSET,
                    frameCount = frames.size,
                    targetShots = frames.size,
                    intervalMs = 4000L,
                    createdAtMs = dir.lastModified(),
                    folderPath = dir.absolutePath,
                    thumbnailPath = frames.lastOrNull()?.absolutePath ?: frames.firstOrNull()?.absolutePath,
                    completed = false
                )
            } else null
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
