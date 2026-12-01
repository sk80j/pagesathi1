package com.example.util

import java.net.URLEncoder

/**
 * Pure-Kotlin scannable QR Code encoder (ISO/IEC 18004, Byte Mode, Level L, Versions 1..10)
 * plus UPI URI builder for amount-specific manual UPI payment QR codes.
 */
object UpiQrHelper {
    fun buildUpiPaymentUri(
        vpa: String,
        payeeName: String,
        amountInr: Int,
        referenceNote: String
    ): String {
        val pa = URLEncoder.encode(vpa.trim(), "UTF-8")
        val pn = URLEncoder.encode(payeeName.trim().ifBlank { "Page Sathi" }, "UTF-8")
        val tn = URLEncoder.encode(referenceNote.trim(), "UTF-8")
        return "upi://pay?pa=$pa&pn=$pn&am=$amountInr&cu=INR&tn=$tn"
    }

    // Minimal ISO/IEC 18004 QR Code Matrix generator (Versions 1-10, EC Level L, single-block for v1-2 & multi-block for v3-10)
    // Capacity in bytes (Level L): v1=17, v2=32, v3=53, v4=78, v5=106, v6=134, v7=154, v8=192, v9=230, v10=271
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocksG1: Int,
        val dataCwG1: Int,
        val numBlocksG2: Int = 0,
        val dataCwG2: Int = 0,
        val alignmentCenters: IntArray = intArrayOf()
    )

    private val specs = listOf(
        VersionSpec(1, 26, 7, 1, 19, alignmentCenters = intArrayOf()),
        VersionSpec(2, 44, 10, 1, 34, alignmentCenters = intArrayOf(6, 18)),
        VersionSpec(3, 70, 15, 1, 55, alignmentCenters = intArrayOf(6, 22)),
        VersionSpec(4, 100, 20, 1, 80, alignmentCenters = intArrayOf(6, 26)),
        VersionSpec(5, 134, 26, 1, 108, alignmentCenters = intArrayOf(6, 30)),
        VersionSpec(6, 172, 18, 2, 68, alignmentCenters = intArrayOf(6, 34)),
        VersionSpec(7, 196, 20, 2, 78, alignmentCenters = intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 24, 2, 97, alignmentCenters = intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 30, 2, 116, alignmentCenters = intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 18, 2, 68, 2, 69, alignmentCenters = intArrayOf(6, 28, 50))
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGenerator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsComputeRemainder(data: ByteArray, ecCount: Int): ByteArray {
        val gen = rsGenerator(ecCount)
        val rem = IntArray(ecCount)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecCount - 1)
            rem[ecCount - 1] = 0
            for (i in 0 until ecCount) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return ByteArray(ecCount) { rem[it].toByte() }
    }

    fun generateQrMatrix(content: String): Array<BooleanArray>? {
        val dataBytes = content.toByteArray(Charsets.UTF_8)
        val spec = specs.firstOrNull { spec ->
            val totalDataCw = spec.numBlocksG1 * spec.dataCwG1 + spec.numBlocksG2 * spec.dataCwG2
            val countBits = if (spec.version <= 9) 8 else 16
            val neededBits = 4 + countBits + dataBytes.size * 8
            neededBits <= totalDataCw * 8
        } ?: return null

        val totalDataCw = spec.numBlocksG1 * spec.dataCwG1 + spec.numBlocksG2 * spec.dataCwG2
        val bits = ArrayList<Int>(totalDataCw * 8)
        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits.add((value ushr i) and 1)
        }

        // Byte mode indicator (0100)
        appendBits(0b0100, 4)
        appendBits(dataBytes.size, if (spec.version <= 9) 8 else 16)
        for (b in dataBytes) appendBits(b.toInt() and 0xFF, 8)
        val terminator = minOf(4, totalDataCw * 8 - bits.size)
        appendBits(0, terminator)
        while (bits.size % 8 != 0) bits.add(0)
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < totalDataCw * 8) {
            appendBits(padBytes[padIdx % 2], 8)
            padIdx++
        }

        val rawData = ByteArray(totalDataCw) { idx ->
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[idx * 8 + b]
            v.toByte()
        }

        // Split into blocks & compute RS error correction
        val dataBlocks = mutableListOf<ByteArray>()
        val ecBlocks = mutableListOf<ByteArray>()
        var offset = 0
        repeat(spec.numBlocksG1) {
            val block = rawData.copyOfRange(offset, offset + spec.dataCwG1)
            offset += spec.dataCwG1
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, spec.ecCodewordsPerBlock))
        }
        repeat(spec.numBlocksG2) {
            val block = rawData.copyOfRange(offset, offset + spec.dataCwG2)
            offset += spec.dataCwG2
            dataBlocks.add(block)
            ecBlocks.add(rsComputeRemainder(block, spec.ecCodewordsPerBlock))
        }

        // Interleave codewords
        val finalCw = ByteArray(spec.totalCodewords)
        var pos = 0
        val maxDataLen = maxOf(spec.dataCwG1, spec.dataCwG2)
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) {
                if (i < blk.size) finalCw[pos++] = blk[i]
            }
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (ec in ecBlocks) finalCw[pos++] = ec[i]
        }

        val size = 17 + 4 * spec.version
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        fun drawFinder(row: Int, col: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = row + dr
                    val c = col + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dr - 3), kotlin.math.abs(dc - 3))
                    val dark = dist != 2 && dist != 4
                    setFunc(r, c, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            setFunc(6, i, dark)
            setFunc(i, 6, dark)
        }

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (r in centers) {
            for (c in centers) {
                if ((r == 6 && c == 6) || (r == 6 && c == size - 7) || (r == size - 7 && c == 6)) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                        setFunc(r + dr, c + dc, dist != 1)
                    }
                }
            }
        }

        // Reserve format info + dark module
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in 0..7) {
            setFunc(8, size - 1 - i, false)
            setFunc(size - 1 - i, 8, false)
        }
        setFunc(size - 8, 8, true)

        // Reserve version info for v7..10
        if (spec.version >= 7) {
            var rem = spec.version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val vBits = (spec.version shl 12) or rem
            for (i in 0 until 18) {
                val dark = ((vBits ushr i) and 1) == 1
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunc(a, b, dark)
                setFunc(b, a, dark)
            }
        }

        // Place data bits with mask 0 ((r + c) % 2 == 0)
        var bitIdx = 0
        val totalBits = finalCw.size * 8
        var col = size - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (i in 0 until size) {
                val r = if (upward) size - 1 - i else i
                for (dc in 0..1) {
                    val c = col - dc
                    if (!isFunction[r][c]) {
                        val dark = if (bitIdx < totalBits) {
                            ((finalCw[bitIdx ushr 3].toInt() ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else false
                        bitIdx++
                        val masked = if ((r + c) % 2 == 0) !dark else dark
                        modules[r][c] = masked
                    }
                }
            }
            col -= 2
            upward = !upward
        }

        // Format bits for Level L (01) + Mask 0 (000) -> 01000 -> BCH encoded & XOR 0x5412 = 0x77C4
        val formatBits = 0x77C4
        for (i in 0..5) setFunc(8, i, ((formatBits ushr (14 - i)) and 1) == 1)
        setFunc(8, 7, ((formatBits ushr 8) and 1) == 1)
        setFunc(8, 8, ((formatBits ushr 7) and 1) == 1)
        setFunc(7, 8, ((formatBits ushr 6) and 1) == 1)
        for (i in 9..14) setFunc(14 - i, 8, ((formatBits ushr (14 - i)) and 1) == 1)

        for (i in 0..7) setFunc(8, size - 1 - i, ((formatBits ushr i) and 1) == 1)
        for (i in 0..6) setFunc(size - 1 - i, 8, ((formatBits ushr (14 - i)) and 1) == 1)
        setFunc(size - 8, 8, true)

        return modules
    }
}
