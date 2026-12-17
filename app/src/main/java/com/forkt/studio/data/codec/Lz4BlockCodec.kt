package com.forkt.studio.data.codec

import java.io.ByteArrayOutputStream

/**
 * Pure-Kotlin implementation of raw LZ4 block decompression & compression
 * matching the framing used by Roblox binary (.rbxm / .rbxl) chunks.
 */
object Lz4BlockCodec {

    fun decompress(src: ByteArray, uncompressedLength: Int): ByteArray {
        val dst = ByteArray(uncompressedLength)
        var sIdx = 0
        var dIdx = 0

        while (sIdx < src.size) {
            val token = src[sIdx++].toInt() and 0xFF

            // Literal length
            var literalLen = token ushr 4
            if (literalLen == 15) {
                while (sIdx < src.size) {
                    val add = src[sIdx++].toInt() and 0xFF
                    literalLen += add
                    if (add != 255) break
                }
            }

            if (literalLen > 0) {
                if (sIdx + literalLen > src.size || dIdx + literalLen > dst.size) {
                    error("LZ4 literal out of bounds (sIdx=$sIdx, literalLen=$literalLen, dIdx=$dIdx, out=${dst.size})")
                }
                System.arraycopy(src, sIdx, dst, dIdx, literalLen)
                sIdx += literalLen
                dIdx += literalLen
            }

            if (sIdx >= src.size || dIdx >= uncompressedLength) {
                break
            }

            // Match offset (16-bit little endian)
            if (sIdx + 2 > src.size) {
                error("LZ4 truncated match offset")
            }
            val offset = (src[sIdx++].toInt() and 0xFF) or ((src[sIdx++].toInt() and 0xFF) shl 8)
            if (offset == 0 || offset > dIdx) {
                error("LZ4 invalid match offset: $offset at dIdx=$dIdx")
            }

            // Match length
            var matchLen = (token and 0x0F) + 4
            if ((token and 0x0F) == 15) {
                while (sIdx < src.size) {
                    val add = src[sIdx++].toInt() and 0xFF
                    matchLen += add
                    if (add != 255) break
                }
            }

            if (dIdx + matchLen > dst.size) {
                error("LZ4 match exceeds uncompressed length ($dIdx + $matchLen > ${dst.size})")
            }

            // Byte-by-byte copy handles overlapping matches (offset < matchLen)
            var matchPos = dIdx - offset
            for (i in 0 until matchLen) {
                dst[dIdx++] = dst[matchPos++]
            }
        }

        if (dIdx != uncompressedLength) {
            error("LZ4 decompressed size mismatch: expected $uncompressedLength, got $dIdx")
        }
        return dst
    }

    /**
     * Compresses data using raw LZ4 block format.
     * Uses a fast hash-table matcher for clean compression ratios.
     */
    fun compress(src: ByteArray): ByteArray {
        if (src.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream(src.size)
        if (src.size < 13) {
            writeLiteralsOnly(out, src, 0, src.size)
            return out.toByteArray()
        }

        val hashTable = IntArray(1 shl 14) { -1 }
        var anchor = 0
        var idx = 0
        val limit = src.size - 12

        while (idx < limit) {
            val seq = readIntLE(src, idx)
            val hash = ((seq * -1640531535) ushr 18) and 0x3FFF
            val ref = hashTable[hash]
            hashTable[hash] = idx

            if (ref >= 0 && (idx - ref) <= 65535 && readIntLE(src, ref) == seq) {
                var matchLen = 4
                val maxMatch = src.size - 5 - idx
                while (matchLen < maxMatch && src[ref + matchLen] == src[idx + matchLen]) {
                    matchLen++
                }
                val literalLen = idx - anchor
                val tokenLit = if (literalLen >= 15) 15 else literalLen
                val matchBase = matchLen - 4
                val tokenMatch = if (matchBase >= 15) 15 else matchBase
                out.write((tokenLit shl 4) or tokenMatch)

                if (literalLen >= 15) writeExtraLength(out, literalLen - 15)
                if (literalLen > 0) out.write(src, anchor, literalLen)

                val offset = idx - ref
                out.write(offset and 0xFF)
                out.write((offset ushr 8) and 0xFF)

                if (matchBase >= 15) writeExtraLength(out, matchBase - 15)

                idx += matchLen
                anchor = idx
            } else {
                idx++
            }
        }

        if (anchor < src.size) {
            writeLiteralsOnly(out, src, anchor, src.size - anchor)
        }
        return out.toByteArray()
    }

    private fun writeLiteralsOnly(out: ByteArrayOutputStream, src: ByteArray, offset: Int, length: Int) {
        val tokenLit = if (length >= 15) 15 else length
        out.write(tokenLit shl 4)
        if (length >= 15) writeExtraLength(out, length - 15)
        if (length > 0) out.write(src, offset, length)
    }

    private fun writeExtraLength(out: ByteArrayOutputStream, extra: Int) {
        var rem = extra
        while (rem >= 255) {
            out.write(255)
            rem -= 255
        }
        out.write(rem)
    }

    private fun readIntLE(src: ByteArray, idx: Int): Int {
        return (src[idx].toInt() and 0xFF) or
            ((src[idx + 1].toInt() and 0xFF) shl 8) or
            ((src[idx + 2].toInt() and 0xFF) shl 16) or
            ((src[idx + 3].toInt() and 0xFF) shl 24)
    }
}
