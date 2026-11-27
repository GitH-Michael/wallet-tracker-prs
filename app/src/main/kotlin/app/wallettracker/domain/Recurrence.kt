package app.wallettracker.domain

import app.wallettracker.data.Frequency
import app.wallettracker.data.Recurring
import app.wallettracker.data.Txn
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Dates of recurring entries. Monthly ones keep their day; on short months they fall on the last day. */
object Recurrence {

    /** The n-th occurrence (0 = start date). */
    fun occurrence(frequency: Frequency, start: LocalDate, n: Long): LocalDate = when (frequency) {
        Frequency.WEEKLY -> start.plusWeeks(n)
        Frequency.MONTHLY -> {
            val ym = YearMonth.from(start).plusMonths(n)
            ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
        }
        Frequency.YEARLY -> {
            val ym = YearMonth.of(start.year + n.toInt(), start.month)
            ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
        }
    }

    /** First occurrence strictly after [day]. */
    fun after(frequency: Frequency, start: LocalDate, day: LocalDate): LocalDate {
        if (day.isBefore(start)) return start
        var n = when (frequency) {
            Frequency.WEEKLY -> ChronoUnit.WEEKS.between(start, day)
            Frequency.MONTHLY -> ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(day))
            Frequency.YEARLY -> (day.year - start.year).toLong()
        }.coerceAtLeast(0)
        while (!occurrence(frequency, start, n).isAfter(day)) n++
        return occurrence(frequency, start, n)
    }

    /** Does this (active) recurring entry fall on [day]? Used for reminders. */
    fun fallsOn(r: Recurring, day: LocalDate): Boolean {
        if (!r.active) return false
        val start = LocalDate.ofEpochDay(r.startDate)
        if (day.isBefore(start)) return false
        return after(r.frequency, start, day.minusDays(1)) == day
    }

    /**
     * Entries that are due up to [today], plus the updated recurring item (with its new next date).
     * Nothing is created for inactive items.
     */
    fun due(r: Recurring, today: LocalDate, now: Long = System.currentTimeMillis()): Pair<List<Txn>, Recurring> {
        if (!r.active) return emptyList<Txn>() to r
        val start = LocalDate.ofEpochDay(r.startDate)
        var next = LocalDate.ofEpochDay(r.nextDate)
        val out = mutableListOf<Txn>()
        var guard = 0
        while (!next.isAfter(today) && guard < 1000) {
            out += Txn(
                kind = r.kind, date = next.toEpochDay(), amount = r.amount, categoryId = r.categoryId,
                accountId = r.accountId, toAccountId = r.toAccountId, fee = r.fee, note = r.note,
                createdAt = now + guard, recurringId = r.id, subcategoryId = r.subcategoryId,
            )
            next = after(r.frequency, start, next)
            guard++
        }
        return out to r.copy(nextDate = next.toEpochDay())
    }
}
