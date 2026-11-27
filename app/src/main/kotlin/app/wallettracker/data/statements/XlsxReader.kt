package app.wallettracker.data.statements

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Reads the first worksheet of an .xlsx file (zipped XML), e.g. a bank's statement export. No library. */
object XlsxReader {

    fun read(bytes: ByteArray): List<List<Any?>> {
        val files = HashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                generateSequence { zip.nextEntry }.forEach { e -> if (e.name.endsWith(".xml")) files[e.name] = zip.readBytes() }
            }
        } catch (e: java.util.zip.ZipException) {
            // Some exporters write zip entries the streaming reader rejects; the central
            // directory reader (ZipFile) handles them, so go through a short-lived temp file.
            files.clear()
            val tmp = java.io.File.createTempFile("statement", ".xlsx")
            try {
                tmp.writeBytes(bytes)
                java.util.zip.ZipFile(tmp).use { z ->
                    z.entries().asSequence().filter { it.name.endsWith(".xml") }.forEach { files[it.name] = z.getInputStream(it).readBytes() }
                }
            } finally {
                tmp.delete()
            }
        }
        val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        fun doc(name: String) = files[name]?.let { parser.parse(ByteArrayInputStream(it)) }

        val strings = doc("xl/sharedStrings.xml")?.let { d ->
            val si = d.getElementsByTagNameNS("*", "si")
            (0 until si.length).map { i ->
                val ts = (si.item(i) as Element).getElementsByTagNameNS("*", "t")
                (0 until ts.length).joinToString("") { ts.item(it).textContent }
            }
        } ?: emptyList()

        val sheetName = files.keys.filter { it.startsWith("xl/worksheets/sheet") }.minOrNull() ?: error("no worksheet")
        val sheet = doc(sheetName) ?: error("no worksheet")
        val rows = sheet.getElementsByTagNameNS("*", "row")
        val out = ArrayList<List<Any?>>()
        for (i in 0 until rows.length) {
            val row = rows.item(i) as Element
            val rIndex = (row.getAttribute("r").toIntOrNull() ?: (out.size + 1)) - 1
            while (out.size < rIndex) out += emptyList<Any?>()
            val cells = row.getElementsByTagNameNS("*", "c")
            val values = java.util.TreeMap<Int, Any?>()
            for (j in 0 until cells.length) {
                val c = cells.item(j) as Element
                val col = colIndex(c.getAttribute("r")) ?: values.size
                val t = c.getAttribute("t")
                val v = c.getElementsByTagNameNS("*", "v").item(0)?.textContent
                values[col] = when (t) {
                    "s" -> v?.toIntOrNull()?.let { strings.getOrNull(it) }
                    "inlineStr" -> c.getElementsByTagNameNS("*", "t").item(0)?.textContent
                    "str", "b" -> v
                    else -> v?.toDoubleOrNull() ?: v
                }
            }
            out += if (values.isEmpty()) emptyList() else (0..values.lastKey()).map { values[it] }
        }
        return out
    }

    /** "C12" → 2 */
    private fun colIndex(ref: String): Int? {
        val letters = ref.takeWhile { it.isLetter() }
        if (letters.isEmpty()) return null
        return letters.fold(0) { acc, ch -> acc * 26 + (ch.uppercaseChar() - 'A' + 1) } - 1
    }
}
