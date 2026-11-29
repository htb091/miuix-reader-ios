package io.miuixreader.engine.sync

/**
 * Self-contained pure-Kotlin ZIP reader supporting Stored (method 0) and RFC 1951 Deflate (method 8).
 * Reads the ZIP Central Directory directly so Android Legado `backupYYYY-MM-DD.zip` archives
 * can be selectively extracted on iOS with zero external dependencies or cinterop risks.
 */
object MiniZipReader {

    fun extractEntries(
        zipBytes: ByteArray,
        wantedNames: Set<String>,
    ): Map<String, ByteArray> {
        val eocdOffset = findEndOfCentralDirectory(zipBytes) ?: return emptyMap()
        val totalEntries = readU16LE(zipBytes, eocdOffset + 10)
        val cdOffset = readU32LE(zipBytes, eocdOffset + 16).toInt()
        if (cdOffset < 0 || cdOffset >= zipBytes.size) return emptyMap()

        val result = LinkedHashMap<String, ByteArray>()
        var cursor = cdOffset
        for (i in 0 until totalEntries) {
            if (cursor + 46 > zipBytes.size) break
            if (readU32LE(zipBytes, cursor) != 0x02014B50L) break

            val method = readU16LE(zipBytes, cursor + 10)
            val compSize = readU32LE(zipBytes, cursor + 20).toInt()
            val uncompSize = readU32LE(zipBytes, cursor + 24).toInt()
            val nameLen = readU16LE(zipBytes, cursor + 28)
            val extraLen = readU16LE(zipBytes, cursor + 30)
            val commentLen = readU16LE(zipBytes, cursor + 32)
            val localHeaderOffset = readU32LE(zipBytes, cursor + 42).toInt()

            val nameStart = cursor + 46
            if (nameStart + nameLen > zipBytes.size) break
            val entryName = zipBytes.copyOfRange(nameStart, nameStart + nameLen).decodeToString()
            val baseName = entryName.substringAfterLast('/')

            cursor = nameStart + nameLen + extraLen + commentLen

            if (entryName in wantedNames || baseName in wantedNames) {
                val data = readLocalEntryData(zipBytes, localHeaderOffset, method, compSize, uncompSize)
                if (data != null) {
                    result[baseName] = data
                }
            }
        }
        return result
    }

    /**
     * Lists all normalized entry paths inside a ZIP/EPUB archive in Central Directory order.
     */
    fun listEntryNames(zipBytes: ByteArray): List<String> {
        val eocdOffset = findEndOfCentralDirectory(zipBytes) ?: return emptyList()
        val totalEntries = readU16LE(zipBytes, eocdOffset + 10)
        val cdOffset = readU32LE(zipBytes, eocdOffset + 16).toInt()
        if (cdOffset < 0 || cdOffset >= zipBytes.size) return emptyList()

        val names = ArrayList<String>(totalEntries)
        var cursor = cdOffset
        for (i in 0 until totalEntries) {
            if (cursor + 46 > zipBytes.size) break
            if (readU32LE(zipBytes, cursor) != 0x02014B50L) break
            val nameLen = readU16LE(zipBytes, cursor + 28)
            val extraLen = readU16LE(zipBytes, cursor + 30)
            val commentLen = readU16LE(zipBytes, cursor + 32)
            val nameStart = cursor + 46
            if (nameStart + nameLen > zipBytes.size) break
            names.add(zipBytes.copyOfRange(nameStart, nameStart + nameLen).decodeToString())
            cursor = nameStart + nameLen + extraLen + commentLen
        }
        return names
    }

    /**
     * Extracts entries matching normalized archive paths (case-insensitive fallback) while preserving
     * the requested path key. Ideal for EPUB `META-INF/container.xml`, `.opf`, NCX/NAV, XHTML, and covers.
     */
    fun extractByExactPaths(
        zipBytes: ByteArray,
        wantedPaths: Set<String>,
    ): Map<String, ByteArray> {
        if (wantedPaths.isEmpty()) return emptyMap()
        val eocdOffset = findEndOfCentralDirectory(zipBytes) ?: return emptyMap()
        val totalEntries = readU16LE(zipBytes, eocdOffset + 10)
        val cdOffset = readU32LE(zipBytes, eocdOffset + 16).toInt()
        if (cdOffset < 0 || cdOffset >= zipBytes.size) return emptyMap()

        val normalizedWanted = HashMap<String, String>(wantedPaths.size)
        for (p in wantedPaths) {
            normalizedWanted[normalizeZipPath(p).lowercase()] = p
        }

        val result = LinkedHashMap<String, ByteArray>()
        var cursor = cdOffset
        for (i in 0 until totalEntries) {
            if (cursor + 46 > zipBytes.size) break
            if (readU32LE(zipBytes, cursor) != 0x02014B50L) break

            val method = readU16LE(zipBytes, cursor + 10)
            val compSize = readU32LE(zipBytes, cursor + 20).toInt()
            val uncompSize = readU32LE(zipBytes, cursor + 24).toInt()
            val nameLen = readU16LE(zipBytes, cursor + 28)
            val extraLen = readU16LE(zipBytes, cursor + 30)
            val commentLen = readU16LE(zipBytes, cursor + 32)
            val localHeaderOffset = readU32LE(zipBytes, cursor + 42).toInt()

            val nameStart = cursor + 46
            if (nameStart + nameLen > zipBytes.size) break
            val entryName = zipBytes.copyOfRange(nameStart, nameStart + nameLen).decodeToString()
            cursor = nameStart + nameLen + extraLen + commentLen

            val norm = normalizeZipPath(entryName).lowercase()
            val requestedKey = normalizedWanted[norm]
            if (requestedKey != null && requestedKey !in result) {
                val data = readLocalEntryData(zipBytes, localHeaderOffset, method, compSize, uncompSize)
                if (data != null) {
                    result[requestedKey] = data
                    if (result.size >= normalizedWanted.size) break
                }
            }
        }
        return result
    }

    fun extractSinglePath(zipBytes: ByteArray, path: String): ByteArray? =
        extractByExactPaths(zipBytes, setOf(path))[path]

    private fun normalizeZipPath(raw: String): String =
        raw.replace('\\', '/').trimStart('/')

    private fun readLocalEntryData(
        zip: ByteArray,
        localOffset: Int,
        method: Int,
        compSize: Int,
        uncompSize: Int,
    ): ByteArray? {
        if (localOffset < 0 || localOffset + 30 > zip.size) return null
        if (readU32LE(zip, localOffset) != 0x04034B50L) return null
        val nameLen = readU16LE(zip, localOffset + 26)
        val extraLen = readU16LE(zip, localOffset + 28)
        val dataStart = localOffset + 30 + nameLen + extraLen
        val dataEnd = dataStart + compSize
        if (dataStart < 0 || dataEnd > zip.size || compSize < 0) return null

        return when (method) {
            0 -> zip.copyOfRange(dataStart, dataEnd)
            8 -> runCatching { inflateRaw(zip, dataStart, compSize, uncompSize.coerceAtLeast(compSize)) }.getOrNull()
            else -> null
        }
    }

    private fun findEndOfCentralDirectory(zip: ByteArray): Int? {
        val minOffset = (zip.size - 65557).coerceAtLeast(0)
        for (i in (zip.size - 22) downTo minOffset) {
            if (zip[i] == 0x50.toByte() &&
                zip[i + 1] == 0x4B.toByte() &&
                zip[i + 2] == 0x05.toByte() &&
                zip[i + 3] == 0x06.toByte()
            ) {
                return i
            }
        }
        return null
    }

    private fun readU16LE(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun readU32LE(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFFL) or
            ((b[off + 1].toLong() and 0xFFL) shl 8) or
            ((b[off + 2].toLong() and 0xFFL) shl 16) or
            ((b[off + 3].toLong() and 0xFFL) shl 24)

    // --- Pure Kotlin RFC 1951 Raw Deflate (Inflate) Decoder ---

    private val LENGTH_BASE = intArrayOf(
        3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31,
        35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258,
    )
    private val LENGTH_EXTRA = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2,
        3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
    )
    private val DIST_BASE = intArrayOf(
        1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193,
        257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577,
    )
    private val DIST_EXTRA = intArrayOf(
        0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6,
        7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13,
    )
    private val CODE_LENGTH_ORDER = intArrayOf(
        16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15,
    )

    private class BitReader(private val data: ByteArray, start: Int, length: Int) {
        private var pos = start
        private val end = start + length
        private var bitBuf = 0
        private var bitCount = 0

        fun readBits(count: Int): Int {
            while (bitCount < count) {
                if (pos >= end) error("Unexpected EOF in deflate stream")
                bitBuf = bitBuf or ((data[pos++].toInt() and 0xFF) shl bitCount)
                bitCount += 8
            }
            val result = bitBuf and ((1 shl count) - 1)
            bitBuf = bitBuf ushr count
            bitCount -= count
            return result
        }

        fun alignToByte() {
            bitBuf = 0
            bitCount = 0
        }

        fun readAlignedU16LE(): Int {
            alignToByte()
            if (pos + 2 > end) error("Unexpected EOF in stored block")
            val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
            pos += 2
            return v
        }

        fun readAlignedBytes(dest: ByteArray, destOffset: Int, len: Int) {
            alignToByte()
            if (pos + len > end) error("Unexpected EOF copying stored bytes")
            data.copyInto(dest, destOffset, pos, pos + len)
            pos += len
        }
    }

    private class HuffmanTree(lengths: IntArray) {
        private val maxBits: Int
        private val count: IntArray
        private val symbols: IntArray

        init {
            var max = 0
            for (l in lengths) if (l > max) max = l
            maxBits = max
            count = IntArray(maxBits + 1)
            for (l in lengths) if (l > 0) count[l]++
            val offsets = IntArray(maxBits + 1)
            var sum = 0
            for (bits in 1..maxBits) {
                offsets[bits] = sum
                sum += count[bits]
            }
            symbols = IntArray(sum)
            for (sym in lengths.indices) {
                val l = lengths[sym]
                if (l > 0) {
                    symbols[offsets[l]++] = sym
                }
            }
        }

        fun decode(reader: BitReader): Int {
            var code = 0
            var first = 0
            var index = 0
            for (len in 1..maxBits) {
                code = (code shl 1) or reader.readBits(1)
                val c = count[len]
                if (code - first < c) {
                    return symbols[index + (code - first)]
                }
                index += c
                first = (first + c) shl 1
            }
            error("Invalid Huffman code in deflate stream")
        }
    }

    private val FIXED_LIT_TREE: HuffmanTree by lazy {
        val lengths = IntArray(288) { i ->
            when {
                i <= 143 -> 8
                i <= 255 -> 9
                i <= 279 -> 7
                else -> 8
            }
        }
        HuffmanTree(lengths)
    }

    private val FIXED_DIST_TREE: HuffmanTree by lazy {
        HuffmanTree(IntArray(32) { 5 })
    }

    private fun inflateRaw(src: ByteArray, start: Int, length: Int, initialCap: Int): ByteArray {
        val reader = BitReader(src, start, length)
        var out = ByteArray(initialCap.coerceAtLeast(256))
        var outPos = 0

        fun ensureCapacity(needed: Int) {
            if (outPos + needed <= out.size) return
            var newCap = out.size * 2
            while (newCap < outPos + needed) newCap *= 2
            out = out.copyOf(newCap)
        }

        while (true) {
            val bfinal = reader.readBits(1)
            when (val btype = reader.readBits(2)) {
                0 -> {
                    val len = reader.readAlignedU16LE()
                    reader.readAlignedU16LE() // nlen complement
                    ensureCapacity(len)
                    reader.readAlignedBytes(out, outPos, len)
                    outPos += len
                }

                1, 2 -> {
                    val litTree: HuffmanTree
                    val distTree: HuffmanTree
                    if (btype == 1) {
                        litTree = FIXED_LIT_TREE
                        distTree = FIXED_DIST_TREE
                    } else {
                        val hlit = reader.readBits(5) + 257
                        val hdist = reader.readBits(5) + 1
                        val hclen = reader.readBits(4) + 4
                        val codeLenLengths = IntArray(19)
                        for (i in 0 until hclen) {
                            codeLenLengths[CODE_LENGTH_ORDER[i]] = reader.readBits(3)
                        }
                        val codeLenTree = HuffmanTree(codeLenLengths)
                        val allLengths = IntArray(hlit + hdist)
                        var idx = 0
                        while (idx < allLengths.size) {
                            when (val sym = codeLenTree.decode(reader)) {
                                in 0..15 -> allLengths[idx++] = sym
                                16 -> {
                                    val repeat = reader.readBits(2) + 3
                                    val prev = if (idx > 0) allLengths[idx - 1] else 0
                                    repeat(repeat) { if (idx < allLengths.size) allLengths[idx++] = prev }
                                }

                                17 -> {
                                    val repeat = reader.readBits(3) + 3
                                    repeat(repeat) { if (idx < allLengths.size) allLengths[idx++] = 0 }
                                }

                                18 -> {
                                    val repeat = reader.readBits(7) + 11
                                    repeat(repeat) { if (idx < allLengths.size) allLengths[idx++] = 0 }
                                }

                                else -> error("Invalid code-length symbol $sym")
                            }
                        }
                        litTree = HuffmanTree(allLengths.copyOfRange(0, hlit))
                        distTree = HuffmanTree(allLengths.copyOfRange(hlit, hlit + hdist))
                    }

                    while (true) {
                        val sym = litTree.decode(reader)
                        if (sym < 256) {
                            ensureCapacity(1)
                            out[outPos++] = sym.toByte()
                        } else if (sym == 256) {
                            break
                        } else {
                            val lenIdx = sym - 257
                            val matchLen = LENGTH_BASE[lenIdx] + reader.readBits(LENGTH_EXTRA[lenIdx])
                            val distSym = distTree.decode(reader)
                            val dist = DIST_BASE[distSym] + reader.readBits(DIST_EXTRA[distSym])
                            ensureCapacity(matchLen)
                            for (k in 0 until matchLen) {
                                out[outPos] = out[outPos - dist]
                                outPos++
                            }
                        }
                    }
                }

                else -> error("Invalid deflate block type $btype")
            }
            if (bfinal != 0) break
        }

        return if (outPos == out.size) out else out.copyOf(outPos)
    }
}
