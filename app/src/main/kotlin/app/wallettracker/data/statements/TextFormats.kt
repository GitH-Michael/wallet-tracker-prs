package app.wallettracker.data.statements

import java.time.LocalDate

/** CSV with any separator (; , tab |), quoted fields and line breaks inside quotes. */
object CsvReader {
    fun read(text: String): List<List<Any?>> {
        val sep = separator(text)
        val rows = ArrayList<List<Any?>>()
        var row = ArrayList<Any?>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row.add(cell.toString().trim()); cell.setLength(0) }
        fun endRow() { endCell(); if (row.any { (it as String).isNotEmpty() }) rows.add(row); row = ArrayList() }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isBlank()) -> quoted = !quoted
                !quoted && c == sep -> endCell()
                !quoted && (c == '\n' || c == '\r') -> { if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++; endRow() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /** The separator used the same number of times on most of the first lines (outside quotes). */
    private fun separator(text: String): Char {
        val lines = text.lineSequence().filter { it.isNotBlank() }.take(30).toList()
        return listOf(';', ',', '\t', '|').maxByOrNull { sep ->
            val counts = lines.map { l -> var q = false; l.count { ch -> if (ch == '"') q = !q; !q && ch == sep } }.filter { it > 0 }
            if (counts.isEmpty()) 0 else counts.groupingBy { it }.eachCount().maxOf { it.value } * 10 + counts.max()
        } ?: ';'
    }
}

/** OFX / QFX (the old SGML kind and the XML kind): bank and card statements. */
object OfxReader {
    fun read(text: String): Statement {
        val account = tag(text, "ACCTID").orEmpty()
        val currency = tag(text, "CURDEF")?.uppercase()
        val blocks = Regex("(?is)<STMTTRN>(.*?)(?=</STMTTRN>|<STMTTRN>|</BANKTRANLIST>)").findAll(text).map { it.groupValues[1] }.toList()
        val lines = blocks.mapNotNull { b ->
            val date = (tag(b, "DTPOSTED") ?: tag(b, "DTUSER"))?.let { d -> StatementDates.parse(d.take(8), "compact") } ?: return@mapNotNull null
            val amount = Values.number(tag(b, "TRNAMT")) ?: return@mapNotNull null
            val name = tag(b, "NAME")
            val memo = tag(b, "MEMO")
            val description = when {
                name == null -> memo.orEmpty()
                memo == null || name.contains(memo, true) -> name
                memo.contains(name, true) -> memo
                else -> "$name · $memo"
            }
            StatementLine(date = date, amount = Values.cents(amount), description = description, bankType = tag(b, "TRNTYPE").orEmpty(), ref = tag(b, "FITID"))
        }
        val ledger = Regex("(?is)<LEDGERBAL>(.*?)(?=</LEDGERBAL>|<AVAILBAL>|</STMTRS>|</CCSTMTRS>|$)").find(text)?.groupValues?.get(1)
        val closing = ledger?.let { tag(it, "BALAMT") }?.let { Values.number(it) }?.let { Values.cents(it) }
        return Statement("ofx:" + Values.key(account), "OFX", lines, closingBalance = closing, currency = currency)
    }

    private fun tag(s: String, name: String): String? =
        Regex("(?is)<$name>\\s*([^<\\r\\n]*)").find(s)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
            ?.replace("&amp;", "&")?.replace("&lt;", "<")?.replace("&gt;", ">")?.replace("&quot;", "\"")?.replace("&apos;", "'")?.replace("&#39;", "'")
}

/** QIF (Quicken Interchange Format): one record per transaction, fields by first letter, "^" ends a record. */
object QifReader {
    private data class Rec(val date: String, val amount: String, val payee: String, val memo: String, val number: String)

    fun read(text: String): Statement {
        var type = ""
        var inTransactions = false
        val recs = ArrayList<Rec>()
        var d = ""; var t = ""; var p = ""; var m = ""; var n = ""
        text.lineSequence().forEach { raw ->
            val line = raw.trimEnd()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("!")) {
                inTransactions = line.startsWith("!Type:", true) && !line.substringAfter(':').trim().lowercase().let { it.startsWith("cat") || it.startsWith("class") || it.startsWith("memorized") }
                if (inTransactions) type = line.substringAfter(':').trim()
                return@forEach
            }
            if (!inTransactions) return@forEach
            val v = line.drop(1).trim()
            when (line[0]) {
                'D' -> d = v.replace('\'', '/')
                'T', 'U' -> if (t.isEmpty()) t = v
                'P' -> p = v
                'M' -> m = v
                'N' -> n = v
                '^' -> { if (d.isNotEmpty() && t.isNotEmpty()) recs += Rec(d, t, p, m, n); d = ""; t = ""; p = ""; m = ""; n = "" }
            }
        }
        val format = StatementDates.detect(recs.map { it.date }) ?: "dmy"
        val lines = recs.mapNotNull { r ->
            val date = StatementDates.parse(r.date, format) ?: return@mapNotNull null
            val amount = Values.number(r.amount) ?: return@mapNotNull null
            val desc = listOf(r.payee, r.memo).filter { it.isNotBlank() }.distinct().joinToString(" · ")
            StatementLine(date = date, amount = Values.cents(amount), description = desc, ref = r.number.takeIf { it.length >= 4 })
        }
        return Statement("qif:" + Values.key(type), "QIF", lines)
    }
}

/** MT940 (SWIFT bank statement): :61: is a movement, :86: its description, :60F:/:62F: the balances. */
object Mt940Reader {
    private val line61 = Regex("^(\\d{6})(\\d{4})?(R?[CD])([A-Z])?(\\d+,\\d{0,2})(.*)$", RegexOption.DOT_MATCHES_ALL)
    private val balance = Regex("^([CD])(\\d{6})([A-Z]{3})(\\d+,\\d{0,2})")

    fun read(text: String): Statement {
        // Fields start with ":NN:" (or ":NNA:") at the start of a line; other lines continue the previous field.
        val fields = ArrayList<Pair<String, StringBuilder>>()
        text.lineSequence().forEach { raw ->
            val l = raw.trimEnd()
            val m = Regex("^:(\\d{2}[A-Z]?):(.*)$").find(l)
            if (m != null) fields += m.groupValues[1] to StringBuilder(m.groupValues[2])
            else if (fields.isNotEmpty() && l.isNotBlank() && l != "-") fields.last().second.append('\n').append(l)
        }
        var account = ""
        var opening: Long? = null
        var closing: Long? = null
        var currency: String? = null
        val lines = ArrayList<StatementLine>()
        fun bal(v: String): Long? = balance.find(v.trim())?.let { m ->
            currency = m.groupValues[3]
            val c = Values.cents(Values.number(m.groupValues[4], decimalComma = true) ?: return null)
            if (m.groupValues[1] == "D") -c else c
        }
        fields.forEach { (tag, sb) ->
            val v = sb.toString()
            when (tag) {
                "25" -> account = v.trim()
                "60F", "60M" -> if (opening == null) opening = bal(v)
                "62F", "62M" -> closing = bal(v)
                "61" -> line61.find(v.trim())?.let { m ->
                    val vy = 2000 + m.groupValues[1].substring(0, 2).toInt()
                    val vm = m.groupValues[1].substring(2, 4).toInt()
                    val vd = m.groupValues[1].substring(4, 6).toInt()
                    // The booking date (MMDD) when given, else the value date.
                    val date = m.groupValues[2].takeIf { it.length == 4 }?.let { e ->
                        val em = e.substring(0, 2).toInt()
                        val y = when { em == 12 && vm == 1 -> vy - 1; em == 1 && vm == 12 -> vy + 1; else -> vy }
                        runCatching { LocalDate.of(y, em, e.substring(2, 4).toInt()).toEpochDay() }.getOrNull()
                    } ?: runCatching { LocalDate.of(vy, vm, vd).toEpochDay() }.getOrNull() ?: return@let
                    val amount = Values.cents(Values.number(m.groupValues[5], decimalComma = true) ?: return@let)
                    val sign = when (m.groupValues[3]) { "C", "RD" -> 1; else -> -1 }
                    val ref = m.groupValues[6].substringAfter("//", "").lineSequence().first().trim().takeIf { it.length >= 4 }
                    lines += StatementLine(date = date, amount = sign * amount, description = "", ref = ref)
                }
                "86" -> if (lines.isNotEmpty() && lines.last().description.isEmpty()) {
                    val desc = v.replace(Regex("\\?\\d{2}"), " ").replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
                    lines[lines.lastIndex] = lines.last().copy(description = desc)
                }
            }
        }
        return Statement("mt940:" + Values.key(account), "MT940", lines, opening, closing, currency)
    }
}
