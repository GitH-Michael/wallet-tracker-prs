package app.wallettracker.data.statements

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Reads the first worksheet of an old binary Excel file (.xls = BIFF8 inside an OLE2 container),
 * which is what many banks still export. No library, no internet: just enough of the
 * format to get cell values (text and numbers) out, row by row.
 */
object XlsReader {

    /** Rows of the first sheet; each cell is a String, a Double, or null. */
    fun read(bytes: ByteArray): List<List<Any?>> = parseBiff(workbookStream(bytes))

    // ---------------------------------------------------------------- OLE2 container

    private fun workbookStream(file: ByteArray): ByteArray {
        val b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        require(file.size >= 512 && b.getLong(0) == 0xE11AB1A1E011CFD0uL.toLong()) { "not an .xls file" }
        val sectorSize = 1 shl b.getShort(30).toInt()
        val miniSectorSize = 1 shl b.getShort(32).toInt()
        val dirStart = b.getInt(48)
        val miniCutoff = b.getInt(56)
        val miniFatStart = b.getInt(60)
        var difatStart = b.getInt(68)
        val difatCount = b.getInt(72)

        fun sectorOffset(s: Int) = 512 + s.toLong() * sectorSize

        // FAT sector list: 109 in the header, the rest in the DIFAT chain.
        val fatSectors = ArrayList<Int>()
        for (i in 0 until 109) b.getInt(76 + i * 4).let { if (it >= 0) fatSectors += it }
        repeat(difatCount) {
            if (difatStart < 0) return@repeat
            val off = sectorOffset(difatStart).toInt()
            for (i in 0 until sectorSize / 4 - 1) b.getInt(off + i * 4).let { if (it >= 0) fatSectors += it }
            difatStart = b.getInt(off + sectorSize - 4)
        }
        val perSector = sectorSize / 4
        val fat = IntArray(fatSectors.size * perSector)
        fatSectors.forEachIndexed { i, s ->
            val off = sectorOffset(s).toInt()
            for (j in 0 until perSector) if (off + j * 4 + 4 <= file.size) fat[i * perSector + j] = b.getInt(off + j * 4)
        }

        fun chain(start: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var s = start
            var guard = 0
            while (s >= 0 && s < fat.size && guard++ < 1_000_000) {
                val off = sectorOffset(s).toInt()
                out.write(file, off, minOf(sectorSize, file.size - off))
                s = fat[s]
            }
            return out.toByteArray()
        }

        // Directory: 128-byte entries. Find "Workbook" (or old "Book"), and the root (for the mini stream).
        val dir = ByteBuffer.wrap(chain(dirStart)).order(ByteOrder.LITTLE_ENDIAN)
        var rootStart = -1
        var rootSize = 0L
        for (e in 0 until dir.capacity() / 128) {
            val base = e * 128
            val nameLen = dir.getShort(base + 64).toInt()
            if (nameLen <= 0) continue
            val name = String(CharArray((nameLen / 2 - 1).coerceAtLeast(0)) { dir.getChar(base + it * 2) })
            val type = dir.get(base + 66).toInt()
            val start = dir.getInt(base + 116)
            val size = dir.getInt(base + 120).toLong() and 0xFFFFFFFFL
            if (type == 5) { rootStart = start; rootSize = size }
            if (type == 2 && (name == "Workbook" || name == "Book")) {
                if (size >= miniCutoff) return chain(start).copyOf(size.toInt())
                // Small stream: stored in the mini stream.
                val mini = chain(rootStart).copyOf(rootSize.toInt())
                val miniFatBytes = ByteBuffer.wrap(chain(miniFatStart)).order(ByteOrder.LITTLE_ENDIAN)
                val miniFat = IntArray(miniFatBytes.capacity() / 4) { miniFatBytes.getInt(it * 4) }
                val out = java.io.ByteArrayOutputStream()
                var s = start
                while (s >= 0 && s < miniFat.size) {
                    out.write(mini, s * miniSectorSize, minOf(miniSectorSize, mini.size - s * miniSectorSize))
                    s = miniFat[s]
                }
                return out.toByteArray().copyOf(size.toInt())
            }
        }
        error("no workbook inside the file")
    }

    // ---------------------------------------------------------------- BIFF8 records

    private fun parseBiff(w: ByteArray): List<List<Any?>> {
        val b = ByteBuffer.wrap(w).order(ByteOrder.LITTLE_ENDIAN)
        val sst = ArrayList<String>()
        val cells = java.util.TreeMap<Int, java.util.TreeMap<Int, Any?>>()
        var pos = 0
        var sheetIndex = -1 // each BOF adds 1: 0 = workbook globals, 1 = first worksheet
        var pendingFormula: Pair<Int, Int>? = null

        fun put(r: Int, c: Int, v: Any?) { cells.getOrPut(r) { java.util.TreeMap() }[c] = v }

        while (pos + 4 <= w.size) {
            val type = b.getShort(pos).toInt() and 0xFFFF
            val len = b.getShort(pos + 2).toInt() and 0xFFFF
            val data = pos + 4
            when (type) {
                0x0809 -> sheetIndex++ // BOF
                0x00FC -> { // SST, possibly continued
                    val parts = arrayListOf(data to len)
                    var next = data + len
                    while (next + 4 <= w.size && (b.getShort(next).toInt() and 0xFFFF) == 0x003C) {
                        val l = b.getShort(next + 2).toInt() and 0xFFFF
                        parts += (next + 4) to l
                        next += 4 + l
                    }
                    sst.addAll(readSst(w, parts))
                }
            }
            if (sheetIndex == 1) when (type) {
                0x00FD -> put(b.getShort(data).u(), b.getShort(data + 2).u(), sst.getOrNull(b.getInt(data + 6))) // LABELSST
                0x0203 -> put(b.getShort(data).u(), b.getShort(data + 2).u(), b.getDouble(data + 6)) // NUMBER
                0x027E -> put(b.getShort(data).u(), b.getShort(data + 2).u(), rk(b.getInt(data + 6))) // RK
                0x00BD -> { // MULRK
                    val r = b.getShort(data).u()
                    val first = b.getShort(data + 2).u()
                    val n = (len - 6) / 6
                    for (i in 0 until n) put(r, first + i, rk(b.getInt(data + 4 + i * 6 + 2)))
                }
                0x0204 -> { // LABEL (old-style string)
                    val n = b.getShort(data + 6).u()
                    val wide = w[data + 8].toInt() and 1
                    put(b.getShort(data).u(), b.getShort(data + 2).u(), chars(w, data + 9, n, wide == 1))
                }
                0x0006 -> { // FORMULA: cached result
                    val r = b.getShort(data).u(); val c = b.getShort(data + 2).u()
                    if ((b.getShort(data + 12).toInt() and 0xFFFF) == 0xFFFF) {
                        if (w[data + 6].toInt() == 0) pendingFormula = r to c // string result follows in STRING
                    } else put(r, c, b.getDouble(data + 6))
                }
                0x0207 -> pendingFormula?.let { (r, c) -> // STRING
                    val n = b.getShort(data).u(); val wide = w[data + 2].toInt() and 1
                    put(r, c, chars(w, data + 3, n, wide == 1)); pendingFormula = null
                }
                0x000A -> break // EOF of the first sheet
            }
            pos = data + len
        }
        if (cells.isEmpty()) return emptyList()
        val maxRow = cells.lastKey()
        return (0..maxRow).map { r ->
            val row = cells[r] ?: return@map emptyList()
            (0..row.lastKey()).map { row[it] }
        }
    }

    private fun Short.u() = toInt() and 0xFFFF

    private fun rk(v: Int): Double {
        val d = if (v and 0x02 != 0) (v shr 2).toDouble()
        else java.lang.Double.longBitsToDouble((v.toLong() and 0xFFFFFFFCL) shl 32)
        return if (v and 0x01 != 0) d / 100 else d
    }

    private fun chars(w: ByteArray, at: Int, n: Int, wide: Boolean): String =
        if (wide) String(CharArray(n) { ((w[at + it * 2].toInt() and 0xFF) or ((w[at + it * 2 + 1].toInt() and 0xFF) shl 8)).toChar() })
        else String(CharArray(n) { (w[at + it].toInt() and 0xFF).toChar() })

    /** The shared-string table; strings may continue across CONTINUE records (each restarting with a width flag). */
    private fun readSst(w: ByteArray, parts: List<Pair<Int, Int>>): List<String> {
        var part = 0
        var p = parts[0].first
        var end = p + parts[0].second
        fun ensure() { while (p >= end && part + 1 < parts.size) { part++; p = parts[part].first; end = p + parts[part].second } }
        fun byte(): Int { ensure(); return w[p++].toInt() and 0xFF }
        fun short(): Int = byte() or (byte() shl 8)
        fun int(): Int = short() or (short() shl 16)
        fun skip(n: Int) { var left = n; while (left > 0) { ensure(); val k = minOf(left, end - p); p += k; left -= k } }

        p += 4 // total count
        val unique = int()
        val out = ArrayList<String>(unique)
        repeat(unique) {
            if (p >= end && part + 1 >= parts.size) return out
            val n = short()
            var flags = byte()
            val runs = if (flags and 0x08 != 0) short() else 0
            val ext = if (flags and 0x04 != 0) int() else 0
            val sb = StringBuilder(n)
            var left = n
            while (left > 0) {
                if (p >= end) { // continues in the next record, which starts with a new width flag
                    part++; p = parts[part].first; end = p + parts[part].second
                    flags = w[p++].toInt() and 0xFF
                }
                val wide = flags and 0x01 != 0
                val avail = if (wide) (end - p) / 2 else end - p
                val k = minOf(left, avail)
                sb.append(chars(w, p, k, wide))
                p += if (wide) k * 2 else k
                left -= k
            }
            skip(runs * 4 + ext)
            out += sb.toString()
        }
        return out
    }
}
