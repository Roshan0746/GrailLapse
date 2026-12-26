package com.roshan.graillapse.procam

import android.content.Context
import com.roshan.graillapse.camera.Camera2Controller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Real Camera2 Auto Exposure Bracketing (AEB) Engine.
 * Fixes ISO and varies only shutter speed across ±EV steps clamped to sensor limits,
 * then runs Mertens ExposureFusionProcessor if AUTO FUSION is active.
 */
object AebCaptureEngine {

    suspend fun run(
        context: Context,
        camera: Camera2Controller,
        config: ProCamModeConfig,
        baseExposureNs: Long,
        baseIso: Int,
        focusDiopters: Float,
        onStatus: (completed: Int, total: Int, status: String) -> Unit
    ): ProCamResult = withContext(Dispatchers.IO) {
        val lens = camera.getActiveLens() ?: error("Camera not ready")
        val count = config.aebFrames.coerceIn(3, 7)
        val half = count / 2
        val folderName = ProCamSaveHelper.createRunFolderName(ProCamMode.AEB_BRACKET)
        val tempDir = File(context.cacheDir, "procam_aeb_${System.currentTimeMillis()}").apply { mkdirs() }

        val clampedBaseExp = baseExposureNs.coerceIn(lens.minExposureNs, lens.maxExposureNs)
        val clampedIso = baseIso.coerceIn(lens.minIso, lens.maxIso)
        camera.prepareForProCamCapture(clampedBaseExp, clampedIso, focusDiopters, lockAwb = true)

        val savedFiles = mutableListOf<File>()
        var lastBytes: ByteArray? = null
        var lastUri = null as android.net.Uri?

        try {
            for (i in 0 until count) {
                coroutineContext.ensureActive()
                val evOffset = (i - half) * config.aebEvStep
                val targetExp = (clampedBaseExp * 2.0.pow(evOffset.toDouble()))
                    .roundToLong()
                    .coerceIn(lens.minExposureNs, lens.maxExposureNs)

                val evTag = String.format(Locale.US, "%+.1fEV", evOffset)
                onStatus(i, count, "CAPTURING $evTag (${i + 1}/$count)")

                val frame = camera.captureSingleFrame(
                    exposureNs = targetExp,
                    iso = clampedIso,
                    captureRaw = false,
                    refreshPreview = false
                )

                val fileName = String.format(Locale.US, "AEB_%02d_%s.jpg", i + 1, evTag.replace("+", "P").replace("-", "M"))
                val tempFile = File(tempDir, fileName).apply { writeBytes(frame.jpegBytes) }
                savedFiles.add(tempFile)
                lastBytes = frame.jpegBytes
                lastUri = ProCamSaveHelper.saveJpegToDcim(context, folderName, fileName, frame.jpegBytes)
                onStatus(i + 1, count, "SAVED $evTag")
            }

            if (config.aebAutoFusion && savedFiles.size >= 2) {
                onStatus(count, count, "FUSING HDR (MERTENS)…")
                val fusedFile = File(tempDir, "FUSED_HDR.jpg")
                val ok = ExposureFusionProcessor.fuse(savedFiles, fusedFile) { frac ->
                    onStatus(count, count, "FUSING HDR ${(frac * 100).toInt()}%")
                }
                if (ok && fusedFile.exists()) {
                    val hdrBytes = fusedFile.readBytes()
                    val hdrUri = ProCamSaveHelper.saveJpegToDcim(context, folderName, "FUSED_HDR.jpg", hdrBytes)
                    val thumb = ProCamSaveHelper.decodeOrientedThumbnail(hdrBytes)
                    return@withContext ProCamResult(
                        mode = ProCamMode.AEB_BRACKET,
                        outputUri = hdrUri ?: lastUri,
                        folderLabel = folderName,
                        fileName = "FUSED_HDR.jpg",
                        previewThumb = thumb,
                        summaryText = "$count brackets + FUSED_HDR.jpg saved"
                    )
                }
            }

            val thumb = lastBytes?.let { ProCamSaveHelper.decodeOrientedThumbnail(it) }
            ProCamResult(
                mode = ProCamMode.AEB_BRACKET,
                outputUri = lastUri,
                folderLabel = folderName,
                fileName = savedFiles.lastOrNull()?.name ?: "AEB.jpg",
                previewThumb = thumb,
                summaryText = "$count bracket JPEGs saved"
            )
        } finally {
            camera.resumeAutoPreview()
            tempDir.deleteRecursively()
        }
    }
}
