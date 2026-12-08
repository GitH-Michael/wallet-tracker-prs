package app.wallettracker.domain

import app.wallettracker.data.AppData
import app.wallettracker.data.Budget
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Pseudo-category used in charts for transfer fees. */
const val FEES_ID = -1L
/** Pseudo-category for expenses whose category was deleted or never set. */
const val UNCATEGORIZED_ID = -2L

/**
 * Where a savings goal stands: [saved] so far (by hand, or the linked account's balance), share done
 * (0..1), what's [left], and how much per month is still needed to make the deadline (null = no deadline;
 * [late] = deadline passed and not reached).
 */
data class GoalProgress(val saved: Long, val fraction: Float, val left: Long, val perMonth: Long?, val monthsLeft: Long?, val late: Boolean)

object Calc {

    fun goalProgress(data: AppData, g: app.wallettracker.data.Goal, balances: Map<Long, Long> = balances(data), today: LocalDate = LocalDate.now()): GoalProgress {
        val linked = g.accountId?.takeIf { id -> data.accounts.any { it.id == id } }
        val saved = if (linked != null) (balances[linked] ?: 0L).coerceAtLeast(0L) else g.saved
        val left = (g.target - saved).coerceAtLeast(0L)
        val fraction = if (g.target <= 0) 1f else (saved.toFloat() / g.target).coerceIn(0f, 1f)
        val deadline = g.deadline?.let { LocalDate.ofEpochDay(it) }
        if (deadline == null) return GoalProgress(saved, fraction, left, null, null, false)
        if (left == 0L) return GoalProgress(saved, fraction, 0, 0, null, false)
        if (deadline.isBefore(today)) return GoalProgress(saved, fraction, left, null, null, true)
        // Months still available, counting a started month as a whole one (at least 1).
        var months = java.time.temporal.ChronoUnit.MONTHS.between(today, deadline)
        if (today.plusMonths(months).isBefore(deadline)) months++
        months = months.coerceAtLeast(1)
        return GoalProgress(saved, fraction, left, (left + months - 1) / months, months, false)
    }

    /** The card's fee on a foreign-currency payment: [pct] percent of [amount], rounded to the cent. */
    fun foreignFee(amount: Long, pct: Double): Long {
        val bp = Math.round(pct * 100) // basis points: 1% = 100
        return if (bp <= 0) 0 else (amount * bp + 5_000) / 10_000
    }

    /** Current balance of every account (id -> cents). */
    fun balances(data: AppData): Map<Long, Long> {
        val m = HashMap<Long, Long>()
        data.accounts.forEach { m[it.id] = it.startBalance }
        val crypto = data.cryptoIds
        fun add(id: Long?, v: Long) {
            if (id != null && id !in crypto) m[id] = (m[id] ?: 0L) + v
        }
        for (t in data.transactions) when (t.kind) {
            TxKind.INCOME ->
                if (t.isSplit) t.splits.forEach { add(it.accountId, it.amount) } else add(t.accountId, t.amount)
            TxKind.EXPENSE ->
                if (t.isSplit) t.splits.forEach { add(it.accountId, -it.amount) } else add(t.accountId, -t.amount)
            TxKind.TRANSFER -> {
                add(t.accountId, -(t.amount + t.fee))
                add(t.toAccountId, t.received)
            }
        }
        crypto.forEach { id -> m[id] = data.holdingsOf[id].orEmpty().sumOf { it.valueCents ?: 0L } }
        return m
    }

    /** Total balance per currency (active and archived accounts both count: the money is still yours). */
    fun totals(data: AppData, balances: Map<Long, Long> = balances(data)): Map<String, Long> =
        data.accounts.groupBy { it.currency }.mapValues { (_, list) -> list.sumOf { balances[it.id] ?: 0L } }

    /** Everything converted to the main currency with the user's rates; a currency with no rate yet is left out, not counted 1:1. */
    fun totalInMain(data: AppData, balances: Map<Long, Long> = balances(data)): Long =
        totals(data, balances).entries.sumOf { (cur, v) -> data.fx.toMain(v, cur) }

    /** Money really spent by an entry (in its own currency): expenses, plus fees on transfers. */
    fun spending(t: Txn): Long = when (t.kind) {
        TxKind.EXPENSE -> t.amount
        TxKind.TRANSFER -> t.fee
        TxKind.INCOME -> 0L
    }

    fun income(t: Txn): Long = if (t.kind == TxKind.INCOME) t.amount else 0L

    /** Same, converted to the main currency. */
    fun spendingMain(data: AppData, t: Txn): Long = data.fx.toMain(spending(t), data.currencyOf(t))
    fun incomeMain(data: AppData, t: Txn): Long = data.fx.toMain(income(t), data.currencyOf(t))

    data class InOut(val income: Long, val spending: Long) {
        val net: Long get() = income - spending
    }

    /** Income and spending of [txns], in the main currency. */
    fun inOut(data: AppData, txns: List<Txn>): InOut =
        InOut(txns.sumOf { incomeMain(data, it) }, txns.sumOf { spendingMain(data, it) })

    /** One category's share of an entry, in the entry's currency. */
    data class Share(val categoryId: Long?, val subcategoryId: Long?, val amount: Long)

    /** An entry's category shares: each part of a bill divided into categories, or the whole entry. */
    fun shares(t: Txn): List<Share> =
        if (t.hasParts) t.parts.map { Share(it.categoryId, it.subcategoryId, it.amount) }
        else listOf(Share(t.categoryId, t.subcategoryId, t.amount))

    /** Spending of [txns] per category (main currency), biggest first. Fees appear as FEES_ID. */
    fun spendingByCategory(data: AppData, txns: List<Txn>): List<Pair<Long, Long>> {
        val m = HashMap<Long, Long>()
        for (t in txns) {
            when (t.kind) {
                TxKind.EXPENSE -> {
                    // A fee linked to a purchase (e.g. the bank's 1% abroad) always counts under "Commissioni".
                    if (t.link == app.wallettracker.data.LinkKind.FEE) {
                        m[FEES_ID] = (m[FEES_ID] ?: 0L) + spendingMain(data, t)
                    } else shares(t).forEach { s ->
                        val id = s.categoryId?.takeIf { data.categoryById.containsKey(it) } ?: UNCATEGORIZED_ID
                        m[id] = (m[id] ?: 0L) + data.fx.toMain(s.amount, data.currencyOf(t))
                    }
                }
                TxKind.TRANSFER -> if (t.fee > 0) m[FEES_ID] = (m[FEES_ID] ?: 0L) + spendingMain(data, t)
                TxKind.INCOME -> Unit
            }
        }
        return m.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key to it.value }
    }

    /** Same as [spendingByCategory], as paid: category → currency → amount. */
    fun spendingByCategoryAsPaid(data: AppData, txns: List<Txn>): Map<Long, Map<String, Long>> {
        val m = HashMap<Long, LinkedHashMap<String, Long>>()
        fun add(id: Long, cur: String, v: Long) { val c = m.getOrPut(id) { LinkedHashMap() }; c[cur] = (c[cur] ?: 0L) + v }
        for (t in txns) {
            val cur = data.currencyOf(t)
            when (t.kind) {
                TxKind.EXPENSE -> if (t.link == app.wallettracker.data.LinkKind.FEE) add(FEES_ID, cur, spending(t))
                    else shares(t).forEach { s -> add(s.categoryId?.takeIf { data.categoryById.containsKey(it) } ?: UNCATEGORIZED_ID, cur, s.amount) }
                TxKind.TRANSFER -> if (t.fee > 0) add(FEES_ID, cur, t.fee)
                TxKind.INCOME -> Unit
            }
        }
        return m
    }

    /** Spending per category in the period (main currency), biggest first. Fees appear as FEES_ID. */
    fun spendingByCategory(data: AppData, period: Period): List<Pair<Long, Long>> =
        spendingByCategory(data, data.transactions.filter { period.contains(it.date) })

    /** Expense shares of [txns] in the main currency, with their category and sub-category. */
    private fun expenseShares(data: AppData, txns: List<Txn>): List<Share> =
        txns.filter { it.kind == TxKind.EXPENSE && it.link != app.wallettracker.data.LinkKind.FEE }
            .flatMap { t -> shares(t).map { it.copy(amount = data.fx.toMain(it.amount, data.currencyOf(t))) } }

    // ------------------------------------------------------------------ trips

    /** Where a trip stands, in the trip's currency. */
    data class TripUse(val spent: Long, val byCategory: List<Pair<Long, Long>>, val entries: Int, val daysDone: Long, val perDay: Long)

    fun tripUse(data: AppData, trip: app.wallettracker.data.Trip, today: LocalDate = LocalDate.now()): TripUse {
        val list = data.transactions.filter { it.tripId == trip.id }
        fun toTrip(main: Long) = if (trip.currency == data.mainCurrency) main else data.fx.fromMain(main, trip.currency)
        // Spending in the trip's currency: straight from entries in that currency, converted otherwise.
        val spent = list.sumOf { t -> val cur = data.currencyOf(t); if (cur == trip.currency) spending(t) else toTrip(spendingMain(data, t)) }
        val byCat = spendingByCategory(data, list).map { (c, v) -> c to toTrip(v) }
        val t = today.toEpochDay()
        val done = when {
            t < trip.startDate -> 0L
            t > trip.endDate -> trip.days
            else -> t - trip.startDate + 1
        }
        return TripUse(spent, byCat, list.size, done, if (done > 0) spent / done else 0L)
    }

    // ------------------------------------------------------------------ places

    /**
     * Spending in one city (or online without a city): [amount] in the main currency, [byCurrency] as paid
     * (currency → amount). [key] = [app.wallettracker.data.WalletDb.pinKey], or "online".
     */
    data class CitySpend(
        val key: String, val city: String, val country: String, val amount: Long, val entries: Int,
        val byCurrency: Map<String, Long> = emptyMap(),
    )

    /**
     * Spending per city in [txns] (biggest first). An entry with a city counts there even if bought online
     * (a cinema ticket bought on its site); bought online with no city goes under key "online".
     */
    fun spendingByCity(data: AppData, txns: List<Txn>): List<CitySpend> {
        class Acc(val city: String, val country: String) { var amount = 0L; var n = 0; val cur = LinkedHashMap<String, Long>() }
        val m = LinkedHashMap<String, Acc>() // newest first: the latest spelling of a city is kept
        for (t in txns) {
            val v = spendingMain(data, t)
            if (v <= 0) continue
            val key = when {
                t.city.isNotBlank() -> app.wallettracker.data.WalletDb.pinKey(t.city, t.country)
                t.online -> "online"
                else -> continue
            }
            val a = m.getOrPut(key) { Acc(t.city.trim(), if (key == "online") "" else t.country) }
            a.amount += v
            a.n++
            val c = data.currencyOf(t)
            a.cur[c] = (a.cur[c] ?: 0L) + spending(t)
        }
        return m.map { (k, a) -> CitySpend(k, a.city, a.country, a.amount, a.n, a.cur) }.sortedByDescending { it.amount }
    }

    /** Income and spending (main currency) for each given month. */
    fun monthlyTotals(data: AppData, months: List<YearMonth>): List<InOut> {
        val byMonth = data.transactions.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.date)) }
        return months.map { m -> inOut(data, byMonth[m] ?: emptyList()) }
    }

    /** Every month from the first entry to [until], oldest first (empty if there are no entries). */
    fun monthsWithData(data: AppData, until: YearMonth = YearMonth.now()): List<YearMonth> {
        val first = data.transactions.minOfOrNull { it.date }?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } ?: return emptyList()
        val last = maxOf(until, data.transactions.maxOf { YearMonth.from(LocalDate.ofEpochDay(it.date)) })
        return generateSequence(first) { it.plusMonths(1) }.takeWhile { !it.isAfter(last) }.toList()
    }

    /** One budget and how much of it is used this month (main currency). */
    data class BudgetUse(val budget: Budget, val spent: Long) {
        val ratio: Float get() = if (budget.amount <= 0) 0f else spent.toFloat() / budget.amount
        val left: Long get() = budget.amount - spent
    }

    /** Budgets with this month's spending; the overall budget (if any) comes first. */
    fun budgetUse(data: AppData, month: Period = Period(PeriodType.MONTH)): List<BudgetUse> {
        if (data.budgets.isEmpty()) return emptyList()
        val inMonth = data.transactions.filter { month.contains(it.date) }
        val total = inMonth.sumOf { spendingMain(data, it) }
        // Each part of a bill divided into categories counts in its own category.
        val shares = data.transactions.filter { month.contains(it.date) && it.kind == TxKind.EXPENSE }.flatMap { t ->
            shares(t).map { it.copy(amount = data.fx.toMain(it.amount, data.currencyOf(t))) }
        }
        val byCat = shares.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
        val bySub = shares.filter { it.subcategoryId != null }.groupBy { it.subcategoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }
        // Overall first, then each category followed by its own sub-category budgets.
        return data.budgets.sortedWith(compareBy<Budget>({ it.categoryId != null }, { it.categoryId ?: 0 }, { it.subcategoryId != null }))
            .map { b ->
                BudgetUse(
                    b,
                    when {
                        b.categoryId == null -> total
                        b.subcategoryId != null -> bySub[b.subcategoryId] ?: 0L
                        else -> byCat[b.categoryId] ?: 0L
                    },
                )
            }
    }

    /** Spending of one category in a period, split by sub-category (null key = entries with no sub-category). */
    fun spendingBySubcategory(data: AppData, period: Period, categoryId: Long): List<Pair<Long?, Long>> =
        expenseShares(data, data.transactions.filter { period.contains(it.date) })
            .filter { it.categoryId == categoryId }
            .groupBy { it.subcategoryId?.takeIf { s -> data.subcategoryById.containsKey(s) } }
            .mapValues { (_, l) -> l.sumOf { it.amount } }
            .entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key to it.value }

    /** One bar of the "spending over time" chart. */
    data class Bucket(val start: LocalDate, val end: LocalDate, val value: Long)

    enum class BucketSize { DAY, MONTH, YEAR }

    /** Spending split into days (week, month), months (year) or months/years (all time). */
    fun spendingSeries(data: AppData, period: Period, today: LocalDate = LocalDate.now()): Pair<BucketSize, List<Bucket>> {
        val spendingTx = data.transactions.filter { spending(it) > 0 }
        val (size, ranges) = when (period.type) {
            PeriodType.WEEK, PeriodType.MONTH -> {
                val s = period.start!!
                val e = period.end!!
                BucketSize.DAY to generateSequence(s) { it.plusDays(1) }.takeWhile { !it.isAfter(e) }.map { it to it }.toList()
            }
            PeriodType.YEAR -> {
                val y = period.anchor.year
                BucketSize.MONTH to (1..12).map { m -> YearMonth.of(y, m).let { it.atDay(1) to it.atEndOfMonth() } }
            }
            PeriodType.ALL -> {
                val first = spendingTx.minOfOrNull { it.date }?.let { LocalDate.ofEpochDay(it) } ?: today
                val months = java.time.temporal.ChronoUnit.MONTHS.between(YearMonth.from(first), YearMonth.from(today)) + 1
                if (months <= 24) {
                    BucketSize.MONTH to (0 until months).map { i ->
                        YearMonth.from(first).plusMonths(i).let { it.atDay(1) to it.atEndOfMonth() }
                    }
                } else {
                    BucketSize.YEAR to (first.year..today.year).map { y -> LocalDate.of(y, 1, 1) to LocalDate.of(y, 12, 31) }
                }
            }
        }
        val buckets = ranges.map { (s, e) ->
            val sd = s.toEpochDay()
            val ed = e.toEpochDay()
            Bucket(s, e, spendingTx.filter { it.date in sd..ed }.sumOf { spendingMain(data, it) })
        }
        return size to buckets
    }
}

enum class PeriodType { WEEK, MONTH, YEAR, ALL }

/** A time window used by charts and summaries. Weeks start on Monday. */
data class Period(val type: PeriodType, val anchor: LocalDate = LocalDate.now()) {
    val start: LocalDate?
        get() = when (type) {
            PeriodType.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            PeriodType.MONTH -> anchor.withDayOfMonth(1)
            PeriodType.YEAR -> anchor.withDayOfYear(1)
            PeriodType.ALL -> null
        }

    val end: LocalDate?
        get() = when (type) {
            PeriodType.WEEK -> start!!.plusDays(6)
            PeriodType.MONTH -> anchor.withDayOfMonth(anchor.lengthOfMonth())
            PeriodType.YEAR -> anchor.withDayOfYear(anchor.lengthOfYear())
            PeriodType.ALL -> null
        }

    fun shift(steps: Int): Period = when (type) {
        PeriodType.WEEK -> copy(anchor = anchor.plusWeeks(steps.toLong()))
        PeriodType.MONTH -> copy(anchor = anchor.plusMonths(steps.toLong()))
        PeriodType.YEAR -> copy(anchor = anchor.plusYears(steps.toLong()))
        PeriodType.ALL -> this
    }

    fun contains(epochDay: Long): Boolean {
        val s = start
        val e = end
        return (s == null || epochDay >= s.toEpochDay()) && (e == null || epochDay <= e.toEpochDay())
    }

    /** True if this period includes today (so the "next" arrow can be hidden). */
    fun isCurrentOrFuture(today: LocalDate = LocalDate.now()): Boolean {
        val e = end ?: return true
        return !e.isBefore(today)
    }
}
