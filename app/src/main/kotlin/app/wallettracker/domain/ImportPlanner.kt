package app.wallettracker.domain

import app.wallettracker.data.AppData
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.AccountType
import app.wallettracker.data.statements.Statement
import app.wallettracker.data.statements.StatementLine
import kotlin.math.abs

/** Why the app proposes what it proposes for a line. */
enum class Suggestion { RULE, HISTORY, KEYWORD, TRANSFER, NONE }

/** For a possible duplicate: the user's answer. */
enum class Decision { UNDECIDED, IMPORT, SKIP }

/** One bank line on the review screen, with the app's proposal (all editable by the user). */
data class ImportLine(
    val ref: String,
    val line: StatementLine,
    val kind: TxKind,
    val categoryId: Long?,
    val subcategoryId: Long?,
    /** Transfers: the other account. */
    val counterAccountId: Long?,
    /** Transfers: fee paid on top by the sending account (e.g. the 0,50 € of a card top-up). */
    val fee: Long,
    val note: String,
    val suggestion: Suggestion,
    /** An entry already in the app that looks like the same movement. */
    val duplicateOf: Long?,
    val decision: Decision = Decision.UNDECIDED,
    /** Dated on/before the account's balance date: already inside today's balance. */
    val history: Boolean,
    val include: Boolean = true,
)

data class ImportPlan(
    val source: String,
    val accountId: Long,
    val lines: List<ImportLine>,
    val alreadyImported: Int,
    /** Transfers already in the app from the other side (e.g. the bank file already showed the card top-up). */
    val alreadyRecorded: Int,
    val pendingAtBank: Int,
    val closingBalance: Long?,
    val lastDate: Long?,
    /** Entries already in the app that a line of this file matched (imported before, the other side of a transfer, typed by hand). */
    val matched: Set<Long> = emptySet(),
)

/**
 * Turns a bank statement into proposals, on the phone, using (in this order): rules learned from the
 * user's earlier imports, the user's own past entries with a similar description, a few built-in
 * keywords, and signs of transfers between the user's own accounts. Works the same for any bank.
 */
object ImportPlanner {

    /**
     * [transferRules]: what the user chose before for a shop key that was a transfer (key -> the other account).
     */
    fun plan(st: Statement, accountId: Long, data: AppData, transferRules: Map<String, Long> = emptyMap()): ImportPlan {
        val account = data.accountById[accountId]
        val pending = st.lines.count { it.pending }
        val lines = st.lines.filter { !it.pending }

        // Stable id per bank line, so the same line is never imported twice (also across overlapping files).
        val seen = HashMap<String, Int>()
        val withRef = lines.map { l ->
            val base = l.ref?.let { "${st.source}|$it" } ?: "${st.source}|${l.date}|${l.amount}|${key(l.description)}"
            val n = seen.merge(base, 1, Int::plus)!!
            (if (l.ref != null) base else "$base|$n") to l
        }
        // Already imported: the same id, or the same line (date, amount, shop, n) imported into this account from
        // a file read differently before (older app versions named the file kind differently).
        val known = (data.transactions.mapNotNull { it.importRef } + data.inbox.mapNotNull { it.importRef }).toHashSet()
        val knownTails = HashSet<String>()
        data.transactions.forEach { t -> if (t.importRef != null && t.involves(accountId)) knownTails += t.importRef.substringAfter('|') }
        data.inbox.forEach { i -> if (i.importRef != null && (i.accountId == null || i.accountId == accountId)) knownTails += i.importRef.substringAfter('|') }

        // Which entry each import id belongs to (to know which entries the file covers).
        val byRef = HashMap<String, Long>()
        data.transactions.forEach { t -> t.importRef?.let { byRef[it] = t.id; if (t.involves(accountId)) byRef["tail|" + it.substringAfter('|')] = t.id } }
        val claimed = HashSet<Long>() // existing entries already matched to a line
        var alreadyImported = 0
        var alreadyRecorded = 0
        val out = ArrayList<ImportLine>()
        for ((ref, l) in withRef) {
            if (ref in known || ref.substringAfter('|') in knownTails) {
                (byRef[ref] ?: byRef["tail|" + ref.substringAfter('|')])?.let { claimed += it }
                alreadyImported++; continue
            }
            val note = clean(l.description)
            val history = account != null && l.date <= account.balanceDate

            // 1) Transfers between the user's own accounts.
            val counter = transferCounterpart(l, accountId, data, transferRules)
            if (counter != null) {
                val other = counter.takeIf { it > 0 && it != accountId } // -1 = a transfer, but the other account is unknown
                // Already saved from the other account's file (or by hand): same money, ±3 days.
                val match = if (other != null) existingTransfer(data, accountId, other, l, claimed) else anyTransferTouching(data, accountId, l, claimed)
                if (match != null) { claimed += match.id; alreadyRecorded++; continue }
                out += ImportLine(ref, l, TxKind.TRANSFER, null, null, other, 0, note, Suggestion.TRANSFER, duplicateOf = null, history = history)
                continue
            }
            // The other side of a transfer already imported from another account's file.
            importedTransferTouching(data, st.source, accountId, l, claimed)?.let { claimed += it.id; alreadyRecorded++; continue }

            // 2) Expense or income, with a category suggestion.
            val kind = if (l.amount < 0) TxKind.EXPENSE else TxKind.INCOME
            val (cat, sub, why) = suggest(data, kind, l.description, note)
            val dup = duplicateOf(data, accountId, kind, l, claimed)?.also { claimed += it.id }
            out += ImportLine(ref, l, kind, cat, sub, null, 0, note, why, duplicateOf = dup?.id, history = history)
        }
        return ImportPlan(
            st.source, accountId, out.sortedByDescending { it.line.date }, alreadyImported, alreadyRecorded, pending,
            st.closingBalance, lines.maxOfOrNull { it.date }, claimed.toSet(),
        )
    }

    /** True when the line can't be saved yet: the user must decide something (else it goes to "Da gestire"). */
    fun needsAttention(l: ImportLine, data: AppData): Boolean = when {
        l.duplicateOf != null && l.decision == Decision.UNDECIDED -> true
        l.kind == TxKind.TRANSFER -> l.counterAccountId == null
        l.categoryId == null -> true
        else -> data.subsOf(l.categoryId).let { subs -> subs.isNotEmpty() && subs.none { it.id == l.subcategoryId } }
    }

    /** Safety net: the same internal transfer (same accounts, same money, ±3 days) is already saved. */
    fun sameTransferExists(existing: List<Txn>, t: Txn): Boolean =
        t.kind == TxKind.TRANSFER && existing.any { e ->
            e.kind == TxKind.TRANSFER && e.accountId == t.accountId && e.toAccountId == t.toAccountId &&
                abs(e.date - t.date) <= 3 && close(e.amount, t.amount)
        }

    /** Builds the entry to save for a line imported into [accountId]. */
    fun toTxn(l: ImportLine, accountId: Long, platforms: List<app.wallettracker.data.Platform> = emptyList()): Txn {
        val amount = abs(l.line.amount)
        return when (l.kind) {
            TxKind.TRANSFER -> {
                val out = l.line.amount < 0
                Txn(
                    kind = TxKind.TRANSFER, date = l.line.date, amount = amount,
                    accountId = if (out) accountId else l.counterAccountId, toAccountId = if (out) l.counterAccountId else accountId,
                    fee = l.fee, note = l.note, importRef = l.ref,
                )
            }
            else -> Txn(
                kind = l.kind, date = l.line.date, amount = amount, categoryId = l.categoryId, subcategoryId = l.subcategoryId,
                accountId = accountId, note = l.note, importRef = l.ref,
                viaId = platformIn(l.line.description, platforms),
            )
        }
    }

    /** A payment platform named in the bank's description ("PAYPAL *UBER" -> PayPal), if the user has it. */
    fun platformIn(description: String, platforms: List<app.wallettracker.data.Platform>): Long? {
        val d = description.lowercase().replace(Regex("[^a-z0-9]+"), " ")
        return platforms.firstOrNull { p ->
            val n = p.name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
            n.length >= 3 && Regex("\\b${Regex.escape(n)}\\b").containsMatchIn(d)
        }?.id
    }

    // ---------------------------------------------------------------- transfers

    /** Words that name a kind of account, not a particular one (they appear in ordinary bank texts). */
    private val genericAccountWords = setOf(
        "conto", "carta", "contanti", "banca", "bancario", "corrente", "prepagata", "credito", "debito", "risparmi", "portafoglio",
        "account", "card", "cash", "bank", "credit", "debit", "savings", "checking", "current", "wallet", "prepaid",
        "conta", "cartao", "dinheiro", "poupanca", "cuenta", "tarjeta", "efectivo", "compte", "carte", "especes", "konto", "karte", "bargeld",
        "main", "principale", "personal", "personale", "the", "mio", "mia", "my",
    )

    /** Cash withdrawals, in several languages. */
    private val withdrawal = Regex("\\b(prelievo|prelievi|bancomat|atm|cash withdrawal|withdrawal|saque|retiro|retrait|abhebung|geldautomat|geldopname)\\b")
    /** Money moved between own accounts / card top-ups, in several languages. */
    private val ownTransfer = Regex("\\b(ricarica|ric\\.? ?prep|giroconto|giro conto|trasferimento tra conti|top ?up|topped up|money added|recarga|rechargement|aufladung|umbuchung|overboeking eigen)\\b")

    /**
     * Is this line money moving between the user's own accounts? Returns the other account, -1 when it looks
     * like a transfer but the other account isn't known yet, or null when it's not a transfer. In this order:
     * what the user chose before for this shop; another account of the user named in the text; words for cash
     * withdrawals (the cash account, if there's exactly one) and for top-ups / own transfers.
     */
    private fun transferCounterpart(l: StatementLine, accountId: Long, data: AppData, rules: Map<String, Long>): Long? {
        rules[key(l.description)]?.takeIf { id -> id != accountId && data.activeAccounts.any { it.id == id } }?.let { return it }
        val d = " " + app.wallettracker.data.statements.TableImport.text(l.description + " " + l.bankType.replace('_', ' ')).lowercase() + " "
        // Another of the user's accounts named in the text: every word of its name, and at least one distinctive word
        // ("Viaggi", "1234"), so plain names like "Carta" or "Conto" never match ordinary card payments.
        data.activeAccounts.filter { it.id != accountId }.firstOrNull { a ->
            val words = a.name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }
            val distinctive = words.filter { it !in genericAccountWords }
            distinctive.isNotEmpty() && distinctive.sumOf { it.length } >= 4 &&
                words.all { w -> Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(w)}([^\\p{L}\\p{N}]|$)").containsMatchIn(d) }
        }?.let { return it.id }
        if (withdrawal.containsMatchIn(d) && l.amount < 0) {
            return data.activeAccounts.filter { it.type == AccountType.CASH && it.id != accountId }.singleOrNull()?.id ?: -1
        }
        if (ownTransfer.containsMatchIn(d)) return -1
        return null
    }

    /** The same transfer already in the app (e.g. from the other bank's statement): same accounts, same money, ±3 days. */
    private fun existingTransfer(data: AppData, accountId: Long, other: Long, l: StatementLine, claimed: Set<Long>): Txn? {
        val amount = abs(l.amount)
        return data.transactions.firstOrNull { t ->
            t.kind == TxKind.TRANSFER && t.id !in claimed && abs(t.date - l.date) <= 3 &&
                (if (l.amount < 0) t.accountId == accountId && t.toAccountId == other else t.accountId == other && t.toAccountId == accountId) &&
                close(if (l.amount < 0) t.amount else t.received, amount)
        }
    }

    /** A transfer already in the app, with any other account, that moved this money in/out of this account (±3 days). */
    private fun anyTransferTouching(data: AppData, accountId: Long, l: StatementLine, claimed: Set<Long>): Txn? {
        val amount = abs(l.amount)
        return data.transactions.firstOrNull { t ->
            t.kind == TxKind.TRANSFER && t.id !in claimed && abs(t.date - l.date) <= 3 &&
                (if (l.amount < 0) t.accountId == accountId && close(t.amount, amount) else t.toAccountId == accountId && close(t.received, amount))
        }
    }

    /** A transfer imported from a different file that moved this money in/out of this account. */
    private fun importedTransferTouching(data: AppData, source: String, accountId: Long, l: StatementLine, claimed: Set<Long>): Txn? {
        val amount = abs(l.amount)
        return data.transactions.firstOrNull { t ->
            t.kind == TxKind.TRANSFER && t.id !in claimed && t.importRef != null && !t.importRef.startsWith("$source|") &&
                abs(t.date - l.date) <= 3 &&
                (if (l.amount < 0) t.accountId == accountId && close(t.amount, amount) else t.toAccountId == accountId && close(t.received, amount))
        }
    }

    /** Equal, or within a small fee (some services keep a little of each top-up). */
    private fun close(a: Long, b: Long) = abs(a - b) <= maxOf(100L, maxOf(a, b) * 3 / 100)

    /** An entry typed by hand that looks like the same movement: same account and kind, same amount, ±3 days. */
    private fun duplicateOf(data: AppData, accountId: Long, kind: TxKind, l: StatementLine, claimed: Set<Long>): Txn? {
        val amount = abs(l.amount)
        return data.transactions.firstOrNull { t ->
            t.importRef == null && t.id !in claimed && t.kind == kind && abs(t.date - l.date) <= 3 &&
                (t.accountId == accountId && t.amount == amount || t.splits.any { it.accountId == accountId && it.amount == amount })
        }
    }

    // ---------------------------------------------------------------- categories

    private fun suggest(data: AppData, kind: TxKind, raw: String, note: String): Triple<Long?, Long?, Suggestion> {
        val catKind = if (kind == TxKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        fun valid(cat: Long?) = cat != null && data.categoryById[cat]?.let { it.kind == catKind && !it.archived } == true
        fun validSub(cat: Long?, sub: Long?) = sub?.takeIf { s -> data.subcategoryById[s]?.categoryId == cat }

        // a) What the user chose last time for this shop.
        data.importRules.firstOrNull { it.key == key(raw) && it.kind == kind && valid(it.categoryId) }?.let {
            return Triple(it.categoryId, validSub(it.categoryId, it.subcategoryId), Suggestion.RULE)
        }
        // b) The user's own entries with a similar description.
        Suggest.forNote(data, kind, note, 1).firstOrNull()?.takeIf { it.score >= 3.0 && valid(it.categoryId) }?.let {
            return Triple(it.categoryId, validSub(it.categoryId, it.subcategoryId), Suggestion.HISTORY)
        }
        // c) Built-in keywords.
        val d = " " + raw.uppercase().replace(Regex("[^A-Z0-9À-Ù ]"), " ") + " "
        keywords.firstOrNull { (words, _, _) -> words.any { it in d } }?.let { (_, catKey, subName) ->
            val cat = data.categories.firstOrNull { it.key == catKey && it.kind == catKind && !it.archived } ?: return@let
            val sub = subName?.let { n -> data.subcategories.firstOrNull { it.categoryId == cat.id && it.name.equals(n, true) } }
            return Triple(cat.id, sub?.id, Suggestion.KEYWORD)
        }
        return Triple(null, null, Suggestion.NONE)
    }

    /** words (with spaces around to match whole words) → category key, sub-category name. */
    private val keywords: List<Triple<List<String>, String, String?>> = listOf(
        Triple(listOf(" UBER "), "transport", "Uber"),
        Triple(listOf(" TRENITALIA ", " ITALO ", " TRENORD ", " TRENO "), "transport", "Treno"),
        Triple(listOf(" METRO ", " ATAC ", " BUS ", " SUBWAY "), "transport", "Bus / Metro"),
        Triple(listOf(" CARBURANT", " ENI ", " Q8 ", " ESSO ", " TAMOIL ", " SHELL ", " IP STATION "), "transport", "Carburante"),
        Triple(listOf(" PARCHEGG", " PARKING ", " EASYPARK "), "transport", "Parcheggio"),
        Triple(listOf(" AUTOSTRAD", " TELEPASS "), "transport", "Pedaggi"),
        Triple(listOf(" TAXI ", " DIDI "), "transport", null),
        Triple(listOf(" ILIAD ", " VODAFONE ", " WINDTRE ", " FASTWEB ", " TIM "), "bills", "Internet"),
        Triple(listOf(" ENEL ", " HERA ", " EDISON "), "bills", "Luce"),
        Triple(listOf(" NETFLIX ", " DISNEY ", " PRIME VIDEO ", " HBO ", " YOUTUBE PREMIUM "), "subscriptions", "Streaming"),
        Triple(listOf(" SPOTIFY ", " DEEZER ", " TIDAL ", " APPLE MUSIC "), "subscriptions", "Musica"),
        Triple(listOf(" OPENAI ", " CHATGPT ", " ANTHROPIC ", " ADOBE ", " MICROSOFT ", " GOOGLE STORAGE ", " ICLOUD "), "subscriptions", "App e software"),
        Triple(listOf(" BURGER", " MCDONALD", " KFC "), "food", "Fast Food"),
        Triple(listOf(" DELIVEROO ", " GLOVO ", " JUST EAT ", " IFOOD ", " UBER EATS ", " DOORDASH "), "food", "Delivery"),
        Triple(listOf(" RISTORANTE", " RESTAURA", " PIZZERIA", " TRATTORIA", " OSTERIA", " BISTRO"), "food", "Ristorante"),
        Triple(listOf(" BAR ", " CAFFE", " CAFE ", " STARBUCKS "), "food", "Bar"),
        Triple(listOf(" FARMACIA", " PHARMA", " DROGARIA "), "health", "Farmacia"),
        Triple(listOf(" HOTEL ", " BOOKING ", " AIRBNB ", " HOSTEL "), "travel", "Alloggio"),
        Triple(listOf(" RYANAIR ", " EASYJET ", " LATAM ", " AZUL ", " ITA AIRWAYS ", " AIRLINES "), "travel", "Voli"),
        Triple(listOf(" ESSELUNGA ", " CONAD ", " COOP ", " LIDL ", " CARREFOUR ", " EUROSPIN ", " ALDI ", " SUPERMERC"), "groceries", null),
        Triple(listOf(" CINEMA "), "leisure", "Cinema"),
        Triple(listOf(" CLUB "), "leisure", "Club / Eventi"),
        Triple(listOf(" PALESTRA ", " FITNESS ", " GYM "), "sport", "Palestra"),
    )

    // ---------------------------------------------------------------- text

    /** Shop key for learned rules: letters only, no numbers or references ("PAYPAL *UBER BR 123" → "PAYPAL UBER BR"). */
    fun key(desc: String): String =
        clean(desc).uppercase().replace(Regex("[^A-ZÀ-Ù ]"), " ").split(' ').filter { it.length > 1 }.take(5).joinToString(" ")

    /** A readable description: bank references, masked card numbers and boilerplate removed. */
    fun clean(desc: String): String {
        var s = desc.replace(Regex("\\s+"), " ").trim()
        // Italian bank transfers ("Disposizione bonifico a favore di …"): keep who/what, drop the reference tail.
        Regex("^DISPOSIZIONE BONIFICO (?:ISTANTANEO )?a favore di (.+?) EUR\\s+[\\d.,]+\\s*(.*?)(?:Comm\\. di maggiorazione|Num\\. Bonifico|$)", RegexOption.IGNORE_CASE)
            .find(s)?.let { m -> s = "Bonifico a ${m.groupValues[1].trim()}" + m.groupValues[2].trim().let { if (it.isNotBlank()) " – $it" else "" } }
        Regex("^BONIFICO (?:ISTANTANEO |ESTERI )?o/c:\\s*(.+?)\\s+(?:ABI-CAB|BIC|a favore)", RegexOption.IGNORE_CASE)
            .find(s)?.let { m -> s = "Bonifico da ${m.groupValues[1].trim()}" }
        listOf("Operazione carta", "Num. Bon", "-RIF.", "Comm. di maggiorazione", " CC:", "Spese:").forEach { marker ->
            val i = s.indexOf(marker, ignoreCase = true)
            if (i > 0) s = s.substring(0, i)
        }
        s = s.replace(Regex("\\d{4,}\\*{2,}\\d{3,4}"), "").replace(Regex("\\*{2,}\\d{3,4}"), "") // masked card numbers
        s = s.replace(Regex("\\s+P\\d{6,}"), "") // long membership / reference numbers
        return s.replace(Regex("\\s+"), " ").trim().trimEnd('-', '–', ' ').ifBlank { desc.trim() }
    }
}
