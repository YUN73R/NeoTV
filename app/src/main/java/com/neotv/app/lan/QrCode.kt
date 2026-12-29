package com.neotv.app.lan

import kotlin.math.abs
import kotlin.math.max

/**
 * 精简二维码编码器：Byte 模式、纠错级别 M、版本 1~10（UTF-8 最多 213 字节）。
 * 纯 Kotlin 实现、无第三方依赖，仅用于把电视局域网地址编码成二维码供手机扫码。
 * 依据 ISO/IEC 18004：GF(256) 多项式 0x11D、BCH 格式/版本信息、8 种掩码择优。
 */
object QrCode {
    // 纠错级别 M 下各版本的码字总数、每块纠错码字数、分块数
    private val TOTAL_CODEWORDS = intArrayOf(0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346)
    private val EC_PER_BLOCK = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
    private val NUM_BLOCKS = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5)
    private val ALIGNMENT = arrayOf(
        intArrayOf(),
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50),
    )

    /** 编码为二维码矩阵（true = 黑块，不含四周空白静区）；内容超长返回 null */
    fun encodeM(text: String): Array<BooleanArray>? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty() || bytes.size > 213) return null
        for (version in 1..10) {
            val dataCapacity = TOTAL_CODEWORDS[version] - EC_PER_BLOCK[version] * NUM_BLOCKS[version]
            val countBits = if (version <= 9) 8 else 16
            if (4 + countBits + bytes.size * 8 > dataCapacity * 8) continue
            return build(version, bytes, dataCapacity)
        }
        return null
    }

    private fun build(version: Int, bytes: ByteArray, dataCapacity: Int): Array<BooleanArray> {
        val bb = BitBuffer()
        bb.appendBits(0b0100, 4) // Byte 模式
        bb.appendBits(bytes.size, if (version <= 9) 8 else 16)
        for (b in bytes) bb.appendBits(b.toInt() and 0xFF, 8)
        bb.appendBits(0, minOf(4, dataCapacity * 8 - bb.size))
        while (bb.size % 8 != 0) bb.appendBits(0, 1)
        val data = bb.bytes()
        val pad = byteArrayOf(0xEC.toByte(), 0x11.toByte())
        var p = 0
        while (data.size < dataCapacity) data.add(pad[p++ and 1])

        // 分块 + Reed-Solomon 纠错
        val numBlocks = NUM_BLOCKS[version]
        val ecLen = EC_PER_BLOCK[version]
        val shortLen = dataCapacity / numBlocks
        val numLong = dataCapacity % numBlocks
        val numShort = numBlocks - numLong
        val generator = rsDivisor(ecLen)
        val dataBlocks = ArrayList<ByteArray>(numBlocks)
        val ecBlocks = ArrayList<ByteArray>(numBlocks)
        var offset = 0
        for (b in 0 until numBlocks) {
            val len = shortLen + if (b >= numShort) 1 else 0
            val block = ByteArray(len) { data[offset + it] }
            offset += len
            dataBlocks.add(block)
            ecBlocks.add(rsRemainder(block, generator))
        }

        // 交织数据码字与纠错码字
        val result = ByteArray(TOTAL_CODEWORDS[version])
        var k = 0
        val maxDataLen = shortLen + if (numLong > 0) 1 else 0
        for (i in 0 until maxDataLen) {
            for (b in 0 until numBlocks) {
                if (i < dataBlocks[b].size) result[k++] = dataBlocks[b][i]
            }
        }
        for (i in 0 until ecLen) {
            for (b in 0 until numBlocks) result[k++] = ecBlocks[b][i]
        }

        val size = 17 + 4 * version
        val modules = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }
        fun setFunc(col: Int, row: Int, dark: Boolean) {
            if (col in 0 until size && row in 0 until size) {
                modules[row][col] = dark
                isFunc[row][col] = true
            }
        }

        // 三个定位图形 + 分隔符
        drawFinder(3, 3, ::setFunc)
        drawFinder(size - 4, 3, ::setFunc)
        drawFinder(3, size - 4, ::setFunc)
        // 时序图形
        for (i in 0 until size) {
            val dark = (i and 1) == 0
            if (!isFunc[6][i]) setFunc(i, 6, dark)
            if (!isFunc[i][6]) setFunc(6, i, dark)
        }
        // 校正图形
        val centers = ALIGNMENT[version]
        for (cy in centers) for (cx in centers) {
            if ((cx == 6 && cy == 6) ||
                (cx == 6 && cy == size - 7) ||
                (cx == size - 7 && cy == 6)
            ) continue
            for (dy in -2..2) for (dx in -2..2) {
                setFunc(cx + dx, cy + dy, max(abs(dx), abs(dy)) != 1)
            }
        }
        // 预留格式信息位置（最终选定掩码后再填）
        for (i in 0..8) {
            if (!isFunc[8][i]) setFunc(i, 8, false)
            if (!isFunc[i][8]) setFunc(8, i, false)
        }
        for (i in 0..7) {
            if (!isFunc[8][size - 1 - i]) setFunc(size - 1 - i, 8, false)
            if (!isFunc[size - 1 - i][8]) setFunc(8, size - 1 - i, false)
        }
        // 版本信息（版本 7 起）
        if (version >= 7) {
            val vBits = versionBits(version)
            for (i in 0 until 18) {
                val dark = ((vBits ushr i) and 1) != 0
                val a = size - 11 + i % 3
                val b = i / 3
                setFunc(a, b, dark)
                setFunc(b, a, dark)
            }
        }

        // 按 Zig-Zag 从右下向左上放置数据位；第 6 列（时序列）整列跳过，
        // 因此列对为 (size-1,size-2) … (8,7)、(5,4)、(3,2)、(1,0)
        var bitIdx = 0
        var upward = true
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunc[y][x]) {
                        val dark = if (bitIdx < result.size * 8) {
                            ((result[bitIdx ushr 3].toInt() and 0xFF) ushr (7 - (bitIdx and 7))) and 1 != 0
                        } else false
                        modules[y][x] = dark
                        bitIdx++
                    }
                }
            }
            upward = !upward
            right -= 2
        }

        // 8 种掩码按罚分择优
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            for (y in 0 until size) for (x in 0 until size) {
                if (!isFunc[y][x] && maskCondition(mask, x, y)) modules[y][x] = !modules[y][x]
            }
            drawFormat(::setFunc, size, mask)
            val penalty = penalty(modules)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
            }
            for (y in 0 until size) for (x in 0 until size) {
                if (!isFunc[y][x] && maskCondition(mask, x, y)) modules[y][x] = !modules[y][x]
            }
        }
        for (y in 0 until size) for (x in 0 until size) {
            if (!isFunc[y][x] && maskCondition(bestMask, x, y)) modules[y][x] = !modules[y][x]
        }
        drawFormat(::setFunc, size, bestMask)
        return modules
    }

    private fun drawFinder(cx: Int, cy: Int, set: (Int, Int, Boolean) -> Unit) {
        for (dy in -4..4) for (dx in -4..4) {
            val dist = max(abs(dx), abs(dy))
            set(cx + dx, cy + dy, dist != 2 && dist != 4)
        }
    }

    private fun drawFormat(set: (Int, Int, Boolean) -> Unit, size: Int, mask: Int) {
        val data = mask // 纠错级别 M 的格式位为 0
        var rem = data
        for (i in 0 until 10) rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        val bits = ((data shl 10) or rem) xor 0x5412
        fun bit(i: Int) = ((bits ushr i) and 1) != 0
        for (i in 0..5) set(8, i, bit(i))
        set(8, 7, bit(6))
        set(8, 8, bit(7))
        set(7, 8, bit(8))
        for (i in 9..14) set(14 - i, 8, bit(i))
        for (i in 0..7) set(size - 1 - i, 8, bit(i))
        for (i in 8..14) set(8, size - 15 + i, bit(i))
        set(8, size - 8, true) // 固定暗模块
    }

    private fun versionBits(version: Int): Int {
        var rem = version
        for (i in 0 until 12) rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        return (version shl 12) or rem
    }

    private fun maskCondition(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> (x + y) and 1 == 0
        1 -> y and 1 == 0
        2 -> x % 3 == 0
        3 -> (x + y) % 3 == 0
        4 -> (y / 2 + x / 3) and 1 == 0
        5 -> (x * y) % 2 + (x * y) % 3 == 0
        6 -> ((x * y) % 2 + (x * y) % 3) and 1 == 0
        7 -> (((x + y) and 1) + (x * y) % 3) and 1 == 0
        else -> false
    }

    private fun runPenalty(line: BooleanArray): Int {
        var result = 0
        var count = 1
        for (i in 1 until line.size) {
            if (line[i] == line[i - 1]) {
                count++
            } else {
                if (count >= 5) result += 3 + (count - 5)
                count = 1
            }
        }
        if (count >= 5) result += 3 + (count - 5)
        return result
    }

    private fun penalty(m: Array<BooleanArray>): Int {
        val n = m.size
        var result = 0
        for (line in m) result += runPenalty(line)
        for (x in 0 until n) result += runPenalty(BooleanArray(n) { m[it][x] })
        for (y in 0 until n - 1) for (x in 0 until n - 1) {
            val v = m[y][x]
            if (v == m[y][x + 1] && v == m[y + 1][x] && v == m[y + 1][x + 1]) result += 3
        }
        val finderLike = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
        for (y in 0 until n) for (x in 0 until n - 10) {
            var matchA = true
            var matchB = true
            for (i in 0..10) {
                val v = m[y][x + i]
                if (v != finderLike[i]) matchA = false
                if (v != finderLike[10 - i]) matchB = false
            }
            if (matchA || matchB) result += 40
        }
        for (x in 0 until n) for (y in 0 until n - 10) {
            var matchA = true
            var matchB = true
            for (i in 0..10) {
                val v = m[y + i][x]
                if (v != finderLike[i]) matchA = false
                if (v != finderLike[10 - i]) matchB = false
            }
            if (matchA || matchB) result += 40
        }
        var dark = 0
        for (row in m) for (v in row) if (v) dark++
        val total = n * n
        result += 10 * (abs(dark * 20 - total * 10) / total)
        return result
    }

    private fun gfMultiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun rsDivisor(degree: Int): IntArray {
        var result = intArrayOf(1)
        var root = 1
        for (i in 0 until degree) {
            val next = IntArray(result.size + 1)
            for (j in result.indices) {
                next[j] = next[j] xor result[j]
                next[j + 1] = next[j + 1] xor gfMultiply(result[j], root)
            }
            result = next
            root = gfMultiply(root, 0x02)
        }
        return result
    }

    private fun rsRemainder(data: ByteArray, divisor: IntArray): ByteArray {
        val degree = divisor.size - 1
        val rem = IntArray(degree)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            for (i in 0 until degree - 1) rem[i] = rem[i + 1]
            rem[degree - 1] = 0
            for (i in 0 until degree) rem[i] = rem[i] xor gfMultiply(divisor[i + 1], factor)
        }
        return ByteArray(degree) { rem[it].toByte() }
    }

    private class BitBuffer {
        private val data = ArrayList<Byte>()
        var size: Int = 0
            private set

        fun appendBits(value: Int, len: Int) {
            for (i in len - 1 downTo 0) {
                if (data.size * 8 == size) data.add(0)
                if (((value ushr i) and 1) != 0) {
                    data[size / 8] = (data[size / 8].toInt() or (1 shl (7 - (size and 7)))).toByte()
                }
                size++
            }
        }

        fun bytes(): ArrayList<Byte> = data
    }
}
