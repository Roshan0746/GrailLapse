package com.roshan.graillapse.ui

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Pure-Kotlin, zero-dependency QR Code generator (Byte mode, ECC Level L, Version 3 — 29x29 modules).
 * Supports URLs up to 53 ASCII characters (e.g. "http://192.168.43.1:8080/?k=4829").
 * Zero external Gradle dependencies required.
 */
object QrCodeGenerator {

    private const val VERSION = 3
    private const val SIZE = 17 + VERSION * 4 // 29x29
    private const val DATA_CODEWORDS = 55
    private const val EC_CODEWORDS = 15

    fun encodeToBitmap(text: String, sizePx: Int = 512): Bitmap? {
        return try {
            val matrix = encode(text)
            val quiet = 2
            val total = SIZE + quiet * 2
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
            for (py in 0 until sizePx) {
                val my = (py * total) / sizePx - quiet
                for (px in 0 until sizePx) {
                    val mx = (px * total) / sizePx - quiet
                    val dark = mx in 0 until SIZE && my in 0 until SIZE && matrix[my][mx]
                    bmp.setPixel(px, py, if (dark) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    private fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.ISO_8859_1)
        require(bytes.size <= 53) { "URL too long for QR v3-L" }

        // 1. Build data bitstream: mode(0100) + len(8) + bytes + terminator + pad
        val bits = StringBuilder()
        bits.append("0100")
        bits.append(bytes.size.toString(2).padStart(8, '0'))
        for (b in bytes) {
            bits.append((b.toInt() and 0xFF).toString(2).padStart(8, '0'))
        }
        val maxDataBits = DATA_CODEWORDS * 8
        val term = minOf(4, maxDataBits - bits.length)
        repeat(term) { bits.append('0') }
        while (bits.length % 8 != 0) bits.append('0')
        val data = IntArray(DATA_CODEWORDS)
        var idx = 0
        var pos = 0
        while (pos < bits.length && idx < DATA_CODEWORDS) {
            data[idx++] = bits.substring(pos, pos + 8).toInt(2)
            pos += 8
        }
        val pads = intArrayOf(0xEC, 0x11)
        var p = 0
        while (idx < DATA_CODEWORDS) {
            data[idx++] = pads[p % 2]
            p++
        }

        // 2. Reed-Solomon ECC over GF(256)
        val ec = rsCompute(data, EC_CODEWORDS)
        val all = IntArray(DATA_CODEWORDS + EC_CODEWORDS)
        System.arraycopy(data, 0, all, 0, DATA_CODEWORDS)
        System.arraycopy(ec, 0, all, DATA_CODEWORDS, EC_CODEWORDS)

        // 3. Function patterns
        val modules = Array(SIZE) { BooleanArray(SIZE) }
        val isFunc = Array(SIZE) { BooleanArray(SIZE) }

        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until SIZE && y in 0 until SIZE) {
                modules[y][x] = dark
                isFunc[y][x] = true
            }
        }

        // Finder patterns + separators
        val finders = arrayOf(0 to 0, SIZE - 7 to 0, 0 to SIZE - 7)
        for ((fx, fy) in finders) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val dark = dx in 0..6 && dy in 0..6 &&
                        (dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4))
                    setFunc(fx + dx, fy + dy, dark)
                }
            }
        }

        // Timing patterns
        for (i in 8 until SIZE - 8) {
            val d = i % 2 == 0
            setFunc(i, 6, d)
            setFunc(6, i, d)
        }

        // Alignment pattern at (22, 22) for Version 3
        val ax = 22
        val ay = 22
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setFunc(ax + dx, ay + dy, dist != 1)
            }
        }

        // Dark module
        setFunc(8, SIZE - 8, true)

        // Reserve format info bits
        for (i in 0..8) {
            if (!isFunc[8][i]) setFunc(i, 8, false)
            if (!isFunc[i][8]) setFunc(8, i, false)
        }
        for (i in 0..7) {
            setFunc(SIZE - 1 - i, 8, false)
            setFunc(8, SIZE - 1 - i, false)
        }

        // 4. Zig-zag data placement
        var bitIdx = 0
        val totalBits = all.size * 8
        var up = true
        var right = SIZE - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until SIZE) {
                val y = if (up) SIZE - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunc[y][x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((all[bitIdx / 8] ushr (7 - (bitIdx % 8))) and 1) != 0
                        } else false
                        // Mask pattern 0: (x + y) % 2 == 0
                        modules[y][x] = if ((x + y) % 2 == 0) !dark else dark
                        bitIdx++
                    }
                }
            }
            up = !up
            right -= 2
        }

        // 5. Format info for ECC Level L (01) + Mask 0 (000) -> 0x77C4 (15 bits, masked with 0x5412)
        val fmt = 0x77C4
        for (i in 0..5) modules[i][8] = ((fmt ushr i) and 1) != 0
        modules[7][8] = ((fmt ushr 6) and 1) != 0
        modules[8][8] = ((fmt ushr 7) and 1) != 0
        modules[8][7] = ((fmt ushr 8) and 1) != 0
        for (i in 9..14) modules[8][14 - i] = ((fmt ushr i) and 1) != 0

        for (i in 0..7) modules[8][SIZE - 1 - i] = ((fmt ushr i) and 1) != 0
        for (i in 8..14) modules[SIZE - 15 + i][8] = ((fmt ushr i) and 1) != 0
        modules[SIZE - 8][8] = true

        return modules
    }

    private fun gfMul(a: Int, b: Int): Int {
        var r = 0
        var x = a
        var y = b
        for (i in 0 until 8) {
            if ((y and 1) != 0) r = r xor x
            val hi = x and 0x80
            x = (x shl 1) and 0xFF
            if (hi != 0) x = x xor 0x1D
            y = y ushr 1
        }
        return r
    }

    private fun rsCompute(data: IntArray, ecLen: Int): IntArray {
        val gen = IntArray(ecLen + 1)
        gen[0] = 1
        var root = 1
        for (i in 0 until ecLen) {
            for (j in i + 1 downTo 1) {
                gen[j] = gen[j - 1] xor gfMul(gen[j], root)
            }
            gen[0] = gfMul(gen[0], root)
            root = gfMul(root, 2)
        }
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                rem[j] = rem[j] xor gfMul(gen[ecLen - 1 - j], factor)
            }
        }
        return rem
    }
}
