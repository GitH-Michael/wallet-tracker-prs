package app.wallettracker.data

import app.wallettracker.domain.Calc
import java.io.OutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Texts used in the spreadsheet, in the app's language. */
data class XlsxLabels(
    val sheetEntries: String,
    val sheetAccounts: String,
    val sheetMonths: String,
    /** date, type, category, sub-category, note, store, city, country, trip, account, through (platform), to account, amount, currency, amount in main, fee, split, categories (bill divided), recurring */
    val entryHeaders: List<String>,
    /** name, type, currency, starting balance, current balance, balance in main, archived */
    val accountHeaders: List<String>,
    /** month, income, spent, net */
    val monthHeaders: List<String>,
    val kind: (TxKind) -> String,
    val accountType: (AccountType) -> String,
    val category: (Long?) -> String,
    val yes: String,
    val no: String,
    val subcategory: (Long?) -> String = { "" },
    val online: String = "Online",
)

/**
 * Writes a real Excel file (.xlsx = zipped XML, the Office Open XML format) without any library.
 * Three sheets: entries, accounts, month-by-month totals. Amounts are numbers (so Excel can sum them),
 * dates are real dates, the header row is bold, frozen and has filters.
 */
object ExcelExport {

    private const val MAIN_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    // Style indexes defined in styles.xml
    private const val S_HEADER = 1
    private const val S_DATE = 2
    private const val S_MONEY = 3
    private const val S_MONTH = 4

    private sealed interface Cell
    private class Text(val value: String) : Cell
    private class Num(val value: BigDecimal, val style: Int = S_MONEY) : Cell
    private class DateCell(val epochDay: Long, val style: Int = S_DATE) : Cell
    private object Empty : Cell

    private class Sheet(val name: String, val widths: List<Int>, val rows: List<List<Cell>>)

    fun write(out: OutputStream, data: AppData, txns: List<Txn>, labels: XlsxLabels) {
        val balances = Calc.balances(data)
        fun money(cents: Long) = Num(BigDecimal.valueOf(cents, 2))
        fun accName(id: Long?) = id?.let { data.accountById[it]?.name } ?: ""

        val entryRows = txns.map { t ->
            val cur = data.currencyOf(t)
            val signed = when (t.kind) {
                TxKind.EXPENSE -> -t.amount
                TxKind.INCOME -> t.amount
                TxKind.TRANSFER -> t.amount
            }
            // No rate for that currency yet: the main-currency cell stays blank (not a 1:1 value).
            val signedMain = when (t.kind) {
                TxKind.TRANSFER -> 0L
                else -> data.fx.toMainOrNull(signed, cur)
            }
            val to = if (t.kind == TxKind.TRANSFER) {
                val toAcc = data.accountById[t.toAccountId]
                val received = t.amountIn?.let { " (${BigDecimal.valueOf(it, 2).toPlainString()} ${toAcc?.currency ?: ""})" } ?: ""
                (toAcc?.name ?: "") + received
            } else ""
            listOf(
                DateCell(t.date),
                Text(labels.kind(t.kind)),
                Text(if (t.kind == TxKind.TRANSFER) "" else labels.category(t.categoryId)),
                Text(if (t.kind == TxKind.TRANSFER) "" else labels.subcategory(t.subcategoryId)),
                Text(t.note),
                Text(t.place),
                // The city; bought online adds "(Online)", or says "Online" when there is no city.
                Text(when { t.online && t.city.isNotBlank() -> "${t.city} (${labels.online})"; t.online -> labels.online; else -> t.city }),
                Text(t.country),
                Text(t.tripId?.let { data.tripById[it]?.name } ?: ""),
                Text(if (t.isSplit) t.splits.joinToString(" + ") { accName(it.accountId) } else accName(t.accountId)),
                Text(t.viaId?.let { data.platformById[it]?.name } ?: ""),
                Text(to),
                money(signed),
                Text(cur),
                signedMain?.let { money(it) } ?: Empty,
                if (t.fee > 0) money(t.fee) else Empty,
                Text(t.splits.joinToString("; ") { "${accName(it.accountId)}: ${BigDecimal.valueOf(it.amount, 2).toPlainString()}" }),
                Text(if (!t.hasParts) "" else t.parts.joinToString("; ") { p ->
                    val sub = labels.subcategory(p.subcategoryId)
                    labels.category(p.categoryId) + (if (sub.isNotEmpty()) " › $sub" else "") + ": " + BigDecimal.valueOf(p.amount, 2).toPlainString()
                }),
                Text(if (t.recurringId != null) labels.yes else ""),
            )
        }
        val entries = Sheet(
            labels.sheetEntries,
            listOf(12, 15, 20, 18, 30, 22, 18, 8, 18, 18, 14, 22, 13, 8, 15, 12, 30, 34, 10),
            listOf(labels.entryHeaders.map { Text(it) }) + entryRows,
        )

        val accounts = Sheet(
            labels.sheetAccounts,
            listOf(22, 18, 9, 16, 16, 16, 10),
            listOf(labels.accountHeaders.map { Text(it) }) + data.accounts.map { a ->
                val b = balances[a.id] ?: 0L
                listOf(
                    Text(a.name), Text(labels.accountType(a.type)), Text(a.currency),
                    money(a.startBalance), money(b), data.fx.toMainOrNull(b, a.currency)?.let { money(it) } ?: Empty,
                    Text(if (a.archived) labels.yes else labels.no),
                )
            },
        )

        val months = Calc.monthsWithData(data).reversed()
        val totals = Calc.monthlyTotals(data, months)
        val monthSheet = Sheet(
            labels.sheetMonths,
            listOf(14, 16, 16, 16),
            listOf(labels.monthHeaders.map { Text(it) }) + months.zip(totals).map { (m, io) ->
                listOf(DateCell(m.atDay(1).toEpochDay(), S_MONTH), money(io.income), money(io.spending), money(io.net))
            },
        )

        writeWorkbook(out, listOf(entries, accounts, monthSheet))
    }

    private fun writeWorkbook(out: OutputStream, sheets: List<Sheet>) {
        val zip = ZipOutputStream(out)
        fun put(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val header = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""

        put(
            "[Content_Types].xml",
            header + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                """<Default Extension="xml" ContentType="application/xml"/>""" +
                """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                sheets.indices.joinToString("") {
                    """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
                } +
                """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                "</Types>",
        )
        put(
            "_rels/.rels",
            header + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                """<Relationship Id="rId1" Type="$REL_NS/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
        )
        val names = uniqueSheetNames(sheets.map { it.name })
        put(
            "xl/workbook.xml",
            header + """<workbook xmlns="$MAIN_NS" xmlns:r="$REL_NS"><sheets>""" +
                names.mapIndexed { i, n -> """<sheet name="${esc(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
                "</sheets><definedNames>" +
                sheets.mapIndexed { i, s ->
                    val ref = "'${names[i].replace("'", "''")}'!\$A\$1:\$${col(s.widths.size - 1)}\$${maxOf(1, s.rows.size)}"
                    """<definedName name="_xlnm._FilterDatabase" localSheetId="$i" hidden="1">${esc(ref)}</definedName>"""
                }.joinToString("") +
                "</definedNames></workbook>",
        )
        put(
            "xl/_rels/workbook.xml.rels",
            header + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                sheets.indices.joinToString("") {
                    """<Relationship Id="rId${it + 1}" Type="$REL_NS/worksheet" Target="worksheets/sheet${it + 1}.xml"/>"""
                } +
                """<Relationship Id="rId${sheets.size + 1}" Type="$REL_NS/styles" Target="styles.xml"/></Relationships>""",
        )
        put("xl/styles.xml", header + STYLES)
        sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", header + sheetXml(s)) }
        zip.finish()
        zip.flush()
    }

    private fun sheetXml(s: Sheet): String = buildString {
        append("""<worksheet xmlns="$MAIN_NS">""")
        append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        append("<cols>")
        s.widths.forEachIndexed { i, w -> append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""") }
        append("</cols><sheetData>")
        s.rows.forEachIndexed { r, row ->
            val rowNum = r + 1
            append("""<row r="$rowNum">""")
            row.forEachIndexed { c, cell ->
                val ref = "${col(c)}$rowNum"
                when (cell) {
                    is Text -> {
                        val style = if (r == 0) """ s="$S_HEADER"""" else ""
                        if (cell.value.isNotEmpty() || r == 0) {
                            append("""<c r="$ref" t="inlineStr"$style><is><t xml:space="preserve">${esc(cell.value)}</t></is></c>""")
                        }
                    }
                    is Num -> append("""<c r="$ref" s="${cell.style}"><v>${cell.value.toPlainString()}</v></c>""")
                    is DateCell -> append("""<c r="$ref" s="${cell.style}"><v>${cell.epochDay + EXCEL_EPOCH_OFFSET}</v></c>""")
                    Empty -> Unit
                }
            }
            append("</row>")
        }
        append("</sheetData>")
        append("""<autoFilter ref="A1:${col(s.widths.size - 1)}${maxOf(1, s.rows.size)}"/>""")
        append("</worksheet>")
    }

    /** Excel counts days from 30 Dec 1899; LocalDate.toEpochDay counts from 1 Jan 1970. */
    private val EXCEL_EPOCH_OFFSET = -LocalDate.of(1899, 12, 30).toEpochDay()

    /** 0 -> A, 25 -> Z, 26 -> AA. */
    private fun col(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val m = (n - 1) % 26
            sb.insert(0, ('A' + m))
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    /** Sheet names: max 31 chars, no []:*?/\ and unique. */
    private fun uniqueSheetNames(names: List<String>): List<String> {
        val used = mutableSetOf<String>()
        return names.map { raw ->
            var n = raw.replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().take(31).ifBlank { "Sheet" }
            var i = 2
            while (!used.add(n.lowercase())) n = (raw.take(28) + " " + i++)
            n
        }
    }

    /** Escapes XML special characters and drops characters XML can't contain. */
    private fun esc(s: String): String = buildString {
        for (ch in s) {
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                ch == '\t' || ch == '\n' || ch == '\r' -> append(ch)
                ch < ' ' -> Unit
                else -> append(ch)
            }
        }
    }

    private const val STYLES =
        """<styleSheet xmlns="$MAIN_NS">""" +
            """<numFmts count="2"><numFmt numFmtId="164" formatCode="#,##0.00"/><numFmt numFmtId="165" formatCode="mmm yyyy"/></numFmts>""" +
            """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="5">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
            """<xf numFmtId="14" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
