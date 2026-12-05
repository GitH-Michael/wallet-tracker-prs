package app.wallettracker.domain

import app.wallettracker.data.LinkKind
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn

/** Extra filters about how an entry is connected to others. */
enum class LinkFilter {
    /** Money back for a purchase (a refund linked to it). */
    REFUNDS,
    /** Purchases that have a fee or a refund linked to them. */
    WITH_LINKED,
    /** Entries that repay a credit or a debt. */
    DEBTS,
}

/**
 * Filters for the entries list. Empty sets mean "no filter".
 * [categories] may hold [FEES_ID] for "Commissioni" (fees linked to a purchase and transfer fees).
 * A category and its sub-categories: an entry matches if its category OR its sub-category is chosen.
 */
data class TxFilter(
    val query: String = "",
    val kinds: Set<TxKind> = emptySet(),
    val accounts: Set<Long> = emptySet(),
    val categories: Set<Long> = emptySet(),
    val from: Long? = null,
    val to: Long? = null,
    val subcategories: Set<Long> = emptySet(),
    /** Places, compared without caring about upper/lower case. */
    val places: Set<String> = emptySet(),
    /** Payment platforms ("tramite"). */
    val platforms: Set<Long> = emptySet(),
    /** People: entries that repay their credits/debts, and the purchases split with them. */
    val people: Set<Long> = emptySet(),
    val links: Set<LinkFilter> = emptySet(),
    /** Cities, as [app.wallettracker.data.WalletDb.pinKey] keys, or "online". */
    val cities: Set<String> = emptySet(),
    /** Trips: only their entries. */
    val trips: Set<Long> = emptySet(),
    /** Hide the entries that belong to a trip. */
    val hideTrips: Boolean = false,
) {
    /** Number of active filters (search text not counted), for the badge on the filter button. */
    val count: Int
        get() = listOf(
            kinds.isNotEmpty(), accounts.isNotEmpty(), categories.isNotEmpty() || subcategories.isNotEmpty(), from != null || to != null,
            places.isNotEmpty(), platforms.isNotEmpty(), people.isNotEmpty(), links.isNotEmpty(), cities.isNotEmpty(),
            trips.isNotEmpty() || hideTrips,
        ).count { it }

    val isActive: Boolean get() = count > 0 || query.isNotBlank()

    /**
     * Search: every word typed must match. A word matches the note, place, category, sub-category, accounts
     * or the date as written on screen ([dateText]: "17 nov 2026", "17/11/2026", "martedì"…), or the amount:
     * "85" finds 85,00–85,99, "85,90" (or "85.90", "1.234,50") finds exactly that amount.
     * [categoryName] etc. turn ids into the names shown on screen, so search matches what the user sees.
     * [hasLinked]: does this entry have a fee/refund linked to it; [peopleOf]: the people this entry concerns.
     */
    fun matches(
        t: Txn,
        categoryName: (Long?) -> String,
        accountName: (Long?) -> String,
        subcategoryName: (Long?) -> String = { "" },
        dateText: (Long) -> String = { "" },
        platformName: (Long?) -> String = { "" },
        hasLinked: (Long) -> Boolean = { false },
        peopleOf: (Txn) -> Set<Long> = { emptySet() },
    ): Boolean {
        if (kinds.isNotEmpty() && t.kind !in kinds) return false
        if (accounts.isNotEmpty() && accounts.none { t.involves(it) }) return false
        if (categories.isNotEmpty() || subcategories.isNotEmpty()) {
            val fee = isFee(t)
            // A bill divided into categories matches if any of its parts does.
            val ok = if (fee) FEES_ID in categories else Calc.shares(t).any { s ->
                (s.categoryId != null && s.categoryId in categories) || (s.subcategoryId != null && s.subcategoryId in subcategories)
            }
            if (!ok) return false
        }
        if (from != null && t.date < from) return false
        if (to != null && t.date > to) return false
        if (places.isNotEmpty() && places.none { it.equals(t.place.trim(), ignoreCase = true) }) return false
        if (cities.isNotEmpty()) {
            val key = if (t.city.isNotBlank()) app.wallettracker.data.WalletDb.pinKey(t.city, t.country) else if (t.online) "online" else ""
            if (key !in cities) return false
        }
        if (hideTrips && t.tripId != null) return false
        if (trips.isNotEmpty() && (t.tripId == null || t.tripId !in trips)) return false
        if (platforms.isNotEmpty() && (t.viaId == null || t.viaId !in platforms)) return false
        if (people.isNotEmpty() && peopleOf(t).none { it in people }) return false
        if (links.isNotEmpty()) {
            val ok = links.any { l ->
                when (l) {
                    LinkFilter.REFUNDS -> t.link == LinkKind.REFUND
                    LinkFilter.WITH_LINKED -> hasLinked(t.id)
                    LinkFilter.DEBTS -> t.debtId != null
                }
            }
            if (!ok) return false
        }
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isNotEmpty()) {
            val haystack = buildString {
                append(t.note).append(' ')
                append(t.place).append(' ')
                append(t.city).append(' ')
                append(platformName(t.viaId)).append(' ')
                append(categoryName(if (isFee(t) && t.kind != TxKind.TRANSFER) FEES_ID else t.categoryId)).append(' ')
                append(subcategoryName(t.subcategoryId)).append(' ')
                if (t.hasParts) t.parts.drop(1).forEach { append(categoryName(it.categoryId)).append(' ').append(subcategoryName(it.subcategoryId)).append(' ') }
                append(accountName(t.accountId)).append(' ')
                append(accountName(t.toAccountId)).append(' ')
                t.splits.forEach { append(accountName(it.accountId)).append(' ') }
                append(dateText(t.date))
            }
            if (!words.all { w -> haystack.contains(w, ignoreCase = true) || amountMatches(t, w) }) return false
        }
        return true
    }

    companion object {
        private val plain = Regex("^\\d+([.,]\\d{1,2})?$")
        private val withThousands = Regex("^\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?$")

        /** A fee: linked to a purchase as its fee, or a transfer that cost something. */
        fun isFee(t: Txn): Boolean = t.link == LinkKind.FEE || (t.kind == TxKind.TRANSFER && t.fee > 0)

        /** Does [word] look like an amount of this entry (total, received amount, fee or a split part)? */
        fun amountMatches(t: Txn, word: String): Boolean {
            var w = word.trim().trimStart('+', '-', '−').trimEnd('€').trim()
            if (withThousands.matches(w)) w = w.replace(".", "")
            if (!plain.matches(w)) return false
            val amounts = buildList {
                add(kotlin.math.abs(t.amount))
                t.amountIn?.let { add(kotlin.math.abs(it)) }
                if (t.fee > 0) add(t.fee)
                t.splits.forEach { add(kotlin.math.abs(it.amount)) }
                if (t.hasParts) t.parts.forEach { add(it.amount) }
            }
            val parts = w.split(',', '.')
            return if (parts.size == 2) {
                val cents = parts[0].toLong() * 100 + parts[1].padEnd(2, '0').toLong()
                amounts.any { it == cents }
            } else {
                val whole = parts[0].toLongOrNull() ?: return false
                amounts.any { it / 100 == whole }
            }
        }
    }
}
