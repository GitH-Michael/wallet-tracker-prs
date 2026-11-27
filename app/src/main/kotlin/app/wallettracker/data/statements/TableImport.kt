package app.wallettracker.data.statements

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.floor

/**
 * Which column of a table holds what. -1 / null = not used. Indexes count from 0.
 * Either [amount] (one column, + and −) or [credit] / [debit] (money in / money out in two columns).
 */
data class ColumnMapping(
    val date: Int = -1,
    val dateFormat: String = "dmy",
    val description: List<Int> = emptyList(),
    val amount: Int? = null,
    val credit: Int? = null,
    val debit: Int? = null,
    val currency: Int? = null,
    val balance: Int? = null,
    val ref: Int? = null,
    val status: Int? = null,
    val type: Int? = null,
    /** Spending written as positive numbers in the file (some card statements): signs are flipped. */
    val invert: Boolean = false,
) {
    val complete: Boolean get() = date >= 0 && description.isNotEmpty() && (amount != null || credit != null || debit != null)

    /** Every column it uses exists in [columns]. */
    fun fits(columns: Int): Boolean = (listOf(date) + description + listOfNotNull(amount, credit, debit, currency, balance, ref, status, type)).all { it in 0 until columns }

    fun toJson(): String = JSONObject().apply {
        put("date", date); put("dateFormat", dateFormat); put("description", JSONArray(description))
        amount?.let { put("amount", it) }; credit?.let { put("credit", it) }; debit?.let { put("debit", it) }
        currency?.let { put("currency", it) }; balance?.let { put("balance", it) }; ref?.let { put("ref", it) }
        status?.let { put("status", it) }; type?.let { put("type", it) }; put("invert", invert)
    }.toString()

    companion object {
        fun fromJson(s: String): ColumnMapping? = runCatching {
            val o = JSONObject(s)
            fun opt(k: String) = if (o.has(k)) o.getInt(k) else null
            val d = o.getJSONArray("description")
            ColumnMapping(
                date = o.getInt("date"), dateFormat = o.optString("dateFormat", "dmy"), description = (0 until d.length()).map { d.getInt(it) },
                amount = opt("amount"), credit = opt("credit"), debit = opt("debit"), currency = opt("currency"), balance = opt("balance"),
                ref = opt("ref"), status = opt("status"), type = opt("type"), invert = o.optBoolean("invert", false),
            )
        }.getOrNull()
    }
}

/** A table read from a CSV or Excel file, with the app's guess of its columns. */
data class StatementTable(
    val rows: List<List<Any?>>,
    val format: String,
    /** Index of the row with the column names; -1 = the file has none. */
    val header: Int,
    val guess: ColumnMapping,
    /** The file's layout (its column names): the next file with the same layout reuses the confirmed columns. */
    val signature: String,
) {
    val columns: Int = rows.maxOfOrNull { it.size } ?: 0
    val dataRows: List<List<Any?>> get() = rows.drop(header + 1)

    /** The column's name in the file ("" when the file has no names). */
    fun name(i: Int): String = if (header >= 0) TableImport.text(rows[header].getOrNull(i)) else ""

    /** The first value in that column, as an example. */
    fun sample(i: Int): String = dataRows.asSequence().map { TableImport.text(it.getOrNull(i)) }.firstOrNull { it.isNotEmpty() }.orEmpty()
}

/** Reads any bank's table: finds the column names, guesses what each column is, and turns rows into lines. */
object TableImport {

    enum class Role { DATE, DESCRIPTION, AMOUNT, CREDIT, DEBIT, CURRENCY, BALANCE, REF, STATUS, TYPE }

    /** Column names in Italian, English, Portuguese, Spanish, French, German and Dutch (no accents). Earlier = better. */
    private val names: Map<Role, List<String>> = mapOf(
        Role.DATE to listOf(
            "data operazione", "data contabile", "data movimento", "data registrazione", "transaction date", "booking date", "posting date",
            "posted date", "date posted", "data de lancamento", "data do lancamento", "data lancamento", "fecha operacion", "fecha", "buchungstag",
            "buchungsdatum", "date operation", "date", "data", "datum", "dato",
        ),
        Role.DESCRIPTION to listOf(
            "descrizione", "description", "causale", "dettagli", "details", "merchant", "beneficiario", "payee", "memo", "narrative", "concepto",
            "descricao", "historico", "libelle", "verwendungszweck", "buchungstext", "omschrijving", "controparte", "counterparty", "name", "nome",
        ),
        Role.AMOUNT to listOf("importo", "amount", "valor", "importe", "montant", "betrag", "bedrag", "ammontare", "totale"),
        Role.CREDIT to listOf("entrate", "accrediti", "avere", "credit", "credito", "entrada", "entradas", "money in", "paid in", "deposit", "income", "haben", "credits"),
        Role.DEBIT to listOf("uscite", "addebiti", "dare", "debit", "debito", "saida", "saidas", "money out", "paid out", "withdrawal", "soll", "debits"),
        Role.CURRENCY to listOf("currency", "divisa", "moneda", "moeda", "wahrung", "devise", "ccy", "valuta"),
        Role.BALANCE to listOf("saldo", "balance", "running balance", "solde", "kontostand"),
        Role.REF to listOf("id", "transaction id", "reference", "riferimento", "ref", "referencia"),
        Role.STATUS to listOf("stato", "status", "state", "estado"),
        Role.TYPE to listOf("transaction details type", "categoria", "category", "tipo", "type", "transaction type"),
    )

    private val openingLabels = listOf("saldo iniziale", "opening balance", "saldo inicial", "solde initial", "anfangssaldo", "saldo di apertura", "beginsaldo")
    private val closingLabels = listOf("saldo finale", "saldo contabile", "closing balance", "saldo final", "solde final", "endsaldo", "saldo di chiusura", "eindsaldo")
    private val pendingWords = Regex("pending|in sospeso|da contabilizzare|non contabilizzat|in attesa|in lavorazione|pendente|em processamento|autorizzat|authori[sz]ed|reserved|vorgemerkt|en attente")
    private val doneWords = Regex("contabilizzat|booked|completed|posted|eseguit|settled|cleared|efetivad|concluid|gebucht|comptabilise")

    fun text(v: Any?): String = when (v) {
        null -> ""
        is String -> v.trim()
        is Double -> if (v == floor(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()
        else -> v.toString().trim()
    }

    // ---------------------------------------------------------------- reading the table

    fun table(raw: List<List<Any?>>, format: String): StatementTable {
        val rows = raw.dropLastWhile { r -> r.all { text(it).isEmpty() } }
        require(rows.isNotEmpty()) { "empty file" }
        val header = findHeader(rows)
        val signature = if (header >= 0) rows[header].joinToString("|") { Values.plain(text(it)) }.trimEnd('|') else "nohdr:" + (rows.maxOfOrNull { it.size } ?: 0)
        return StatementTable(rows, format, header, guess(rows, header), signature)
    }

    private fun score(role: Role, name: String): Int {
        if (name.isEmpty()) return 0
        val words = Regex("[a-z]+").findAll(name).map { it.value }.toSet()
        // "Data valuta" / "Value date" is a second date, not the currency (nor the main date).
        val valueDate = (words.any { it in setOf("data", "date", "fecha", "datum") }) && words.any { it in setOf("valuta", "value", "valor") }
        if (valueDate) return if (role == Role.DATE) 1 else 0
        names.getValue(role).forEachIndexed { i, w ->
            val base = 100 - i
            if (name == w) return base + 100
            if (Regex("(^|[^a-z])${Regex.escape(w)}([^a-z]|$)").containsMatchIn(name)) return base
        }
        return 0
    }

    /** The row with the column names: the best-named row among the first 40 that is followed by a dated row. */
    private fun findHeader(rows: List<List<Any?>>): Int {
        var best = -1
        var bestScore = 0
        for (i in 0 until minOf(rows.size, 40)) {
            val cells = rows[i].map { Values.plain(text(it)) }
            if (cells.count { it.isNotEmpty() && Values.number(it) == null } < 2) continue
            val s = cells.sumOf { c -> Role.entries.maxOf { score(it, c) }.coerceAtMost(1) }
            val datedBelow = rows.drop(i + 1).take(5).any { r -> r.any { c -> StatementDates.formats.any { StatementDates.parse(c, it) != null } } }
            if (s >= 2 && datedBelow && s > bestScore) { best = i; bestScore = s }
        }
        if (best >= 0) return best
        // Names in a language the app doesn't know: a row of plain words right above the first dated row.
        for (i in 0 until minOf(rows.size - 1, 40)) {
            val cells = rows[i].map { text(it) }.filter { it.isNotEmpty() }
            val plainWords = cells.size >= 2 && cells.none { c -> Values.number(c) != null || StatementDates.formats.any { StatementDates.parse(c, it) != null } }
            val datedNext = rows[i + 1].any { c -> StatementDates.formats.any { StatementDates.parse(c, it) != null } }
            if (plainWords && datedNext) return i
        }
        return -1
    }

    /** The app's guess of every column. Missing parts stay empty (the user fills them in). */
    fun guess(rows: List<List<Any?>>, header: Int): ColumnMapping {
        val data = rows.drop(header + 1).filter { r -> r.any { text(it).isNotEmpty() } }.take(200)
        val n = rows.maxOfOrNull { it.size } ?: 0
        val colNames = (0 until n).map { i -> if (header >= 0) Values.plain(text(rows[header].getOrNull(i))) else "" }
        fun values(c: Int) = data.map { it.getOrNull(c) }.filter { text(it).isNotEmpty() }
        val numericShare = (0 until n).map { c -> values(c).let { v -> if (v.isEmpty()) 0.0 else v.count { Values.number(it) != null }.toDouble() / v.size } }
        val dateFormats = (0 until n).map { c -> StatementDates.detect(values(c)) }
        val used = HashSet<Int>()
        fun best(role: Role, ok: (Int) -> Boolean): Int? =
            (0 until n).filter { it !in used && ok(it) }.map { it to score(role, colNames[it]) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first?.also { used += it }

        val date = best(Role.DATE) { dateFormats[it] != null } ?: (0 until n).firstOrNull { dateFormats[it] != null }?.also { used += it }
        val amount = best(Role.AMOUNT) { numericShare[it] >= 0.5 }
        val credit = if (amount == null) best(Role.CREDIT) { numericShare[it] >= 0.5 } else null
        val debit = if (amount == null) best(Role.DEBIT) { numericShare[it] >= 0.5 } else null
        val balance = best(Role.BALANCE) { numericShare[it] >= 0.5 }
        // No names to go by: a numeric column with both + and − is the amount.
        val amountByContent = if (amount == null && credit == null && debit == null) {
            (0 until n).filter { it !in used && numericShare[it] >= 0.8 }.let { cands ->
                cands.firstOrNull { c -> values(c).mapNotNull { Values.number(it) }.let { v -> v.any { it < 0 } && v.any { it > 0 } } } ?: cands.firstOrNull()
            }?.also { used += it }
        } else null
        val texty = { c: Int -> numericShare[c] < 0.5 && dateFormats[c] == null }
        val description = best(Role.DESCRIPTION, texty)
            ?: (0 until n).filter { it !in used && texty(it) }.maxByOrNull { c -> values(c).map { text(it).length }.average().takeIf { !it.isNaN() } ?: 0.0 }?.also { used += it }
        val currency = best(Role.CURRENCY) { c -> values(c).let { v -> v.isNotEmpty() && v.count { text(it).matches(Regex("[A-Za-z]{3}")) } >= v.size * 0.8 } }
        val ref = best(Role.REF) { true }
        val status = best(Role.STATUS, texty)
        val type = best(Role.TYPE, texty)
        return ColumnMapping(
            date = date ?: -1, dateFormat = date?.let { dateFormats[it] } ?: "dmy", description = listOfNotNull(description),
            amount = amount ?: amountByContent, credit = credit, debit = debit, currency = currency, balance = balance,
            ref = ref, status = status, type = type,
        )
    }

    // ---------------------------------------------------------------- rows -> lines

    /** The table read with [m]: one line per row that has a date and an amount. */
    fun apply(t: StatementTable, m: ColumnMapping): Statement {
        val rows = t.dataRows
        val dc = Values.decimalComma(listOfNotNull(m.amount, m.credit, m.debit, m.balance).flatMap { c -> rows.map { it.getOrNull(c) } })
        val statusDone = m.status?.let { s -> rows.any { doneWords.containsMatchIn(Values.plain(text(it.getOrNull(s)))) } } ?: false
        val lines = rows.mapNotNull { r ->
            val date = StatementDates.parse(r.getOrNull(m.date), m.dateFormat) ?: return@mapNotNull null
            var cents = if (m.amount != null) {
                Values.cents(Values.number(r.getOrNull(m.amount), dc) ?: return@mapNotNull null)
            } else {
                val inc = m.credit?.let { Values.number(r.getOrNull(it), dc) }
                val out = m.debit?.let { Values.number(r.getOrNull(it), dc) }
                when {
                    inc != null && inc != 0.0 -> Values.cents(abs(inc))
                    out != null -> -Values.cents(abs(out))
                    else -> return@mapNotNull null
                }
            }
            if (m.invert) cents = -cents
            val status = m.status?.let { Values.plain(text(r.getOrNull(it))) }.orEmpty()
            StatementLine(
                date = date, amount = cents,
                currency = m.currency?.let { text(r.getOrNull(it)).uppercase().takeIf { c -> c.matches(Regex("[A-Z]{3}")) } }.orEmpty(),
                description = m.description.map { text(r.getOrNull(it)) }.filter { it.isNotEmpty() }.distinct().joinToString(" · "),
                bankType = m.type?.let { text(r.getOrNull(it)) }.orEmpty(),
                pending = status.isNotEmpty() && (pendingWords.containsMatchIn(status) || (statusDone && !doneWords.containsMatchIn(status))),
                balanceAfter = m.balance?.let { Values.number(r.getOrNull(it), dc) }?.let { Values.cents(it) },
                ref = m.ref?.let { text(r.getOrNull(it)) }?.takeIf { it.isNotEmpty() },
            )
        }.let(Values::foldFees)
        // Balances written above the table ("Saldo iniziale 1.250,00 €"), else the balance column's newest row.
        fun labelled(labels: List<String>): Long? = labels.firstNotNullOfOrNull { label ->
            t.rows.take(maxOf(t.header, 0)).firstNotNullOfOrNull { r ->
                val i = r.indexOfFirst { Values.plain(text(it)).trimEnd(':') == label }
                if (i < 0) null else r.drop(i + 1).firstNotNullOfOrNull { v -> Values.number(v)?.let { Values.cents(it) } }
            }
        }
        val withBalance = lines.filter { it.balanceAfter != null }
        val newestFirst = lines.size < 2 || lines.first().date >= lines.last().date
        val balanceColumn = (if (newestFirst) withBalance.firstOrNull() else withBalance.lastOrNull())?.balanceAfter
        val currency = lines.map { it.currency }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return Statement(
            "tab:" + Values.key(t.signature), t.format, lines,
            openingBalance = labelled(openingLabels), closingBalance = labelled(closingLabels) ?: balanceColumn, currency = currency,
        )
    }
}
