package com.roshan.graillapse.studio

import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Lightweight, zero-dependency Adobe/DaVinci `.cube` 3D LUT parser.
 * Produces an RGBA8 ByteBuffer ready for direct upload via GLES30.glTexImage3D.
 */
data class CubeLutData(
    val name: String,
    val size: Int,
    val rgbaBytes: ByteBuffer
)

object CubeLutParser {

    fun parseFile(path: String): CubeLutData? {
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 16L) return null
        return runCatching {
            BufferedReader(FileReader(file)).use { reader ->
                parseReader(file.nameWithoutExtension, reader)
            }
        }.getOrNull()
    }

    fun parseReader(fallbackName: String, reader: BufferedReader): CubeLutData? {
        var title = fallbackName
        var size = 0
        var domMinR = 0f
        var domMinG = 0f
        var domMinB = 0f
        var domMaxR = 1f
        var domMaxG = 1f
        var domMaxB = 1f

        val entries = ArrayList<Float>()

        var line: String? = reader.readLine()
        while (line != null) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                line = reader.readLine()
                continue
            }
            when {
                trimmed.startsWith("TITLE", ignoreCase = true) -> {
                    val quoted = trimmed.substringAfter(" ", "").trim().trim('"')
                    if (quoted.isNotEmpty()) title = quoted
                }
                trimmed.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    val parsed = trimmed.substringAfter(" ").trim().toIntOrNull() ?: 0
                    if (parsed in 2..65) size = parsed
                }
                trimmed.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                    val p = trimmed.split(Regex("\\s+"))
                    if (p.size >= 4) {
                        domMinR = p[1].toFloatOrNull() ?: 0f
                        domMinG = p[2].toFloatOrNull() ?: 0f
                        domMinB = p[3].toFloatOrNull() ?: 0f
                    }
                }
                trimmed.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                    val p = trimmed.split(Regex("\\s+"))
                    if (p.size >= 4) {
                        domMaxR = p[1].toFloatOrNull() ?: 1f
                        domMaxG = p[2].toFloatOrNull() ?: 1f
                        domMaxB = p[3].toFloatOrNull() ?: 1f
                    }
                }
                trimmed.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                    // Only 3D LUTs are supported by the GLES3 sampler3D pipeline
                    return null
                }
                else -> {
                    val p = trimmed.split(Regex("\\s+"))
                    if (p.size >= 3) {
                        val r = p[0].toFloatOrNull()
                        val g = p[1].toFloatOrNull()
                        val b = p[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            entries.add(r)
                            entries.add(g)
                            entries.add(b)
                        }
                    }
                }
            }
            line = reader.readLine()
        }

        if (size < 2) return null
        val expectedPixels = size * size * size
        if (entries.size < expectedPixels * 3) return null

        val spanR = (domMaxR - domMinR).takeIf { it > 1e-4f } ?: 1f
        val spanG = (domMaxG - domMinG).takeIf { it > 1e-4f } ?: 1f
        val spanB = (domMaxB - domMinB).takeIf { it > 1e-4f } ?: 1f

        val buffer = ByteBuffer.allocateDirect(expectedPixels * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until expectedPixels) {
            val base = i * 3
            val nr = ((entries[base] - domMinR) / spanR).coerceIn(0f, 1f)
            val ng = ((entries[base + 1] - domMinG) / spanG).coerceIn(0f, 1f)
            val nb = ((entries[base + 2] - domMinB) / spanB).coerceIn(0f, 1f)
            buffer.put((nr * 255f).roundToInt().toByte())
            buffer.put((ng * 255f).roundToInt().toByte())
            buffer.put((nb * 255f).roundToInt().toByte())
            buffer.put(0xFF.toByte())
        }
        buffer.position(0)
        return CubeLutData(name = title, size = size, rgbaBytes = buffer)
    }
}
