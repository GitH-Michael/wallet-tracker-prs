package app.wallettracker.domain

import app.wallettracker.data.AppData
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn

/**
 * "Does the app match the bank?" for one account and one statement (the user's request, 5 Dec 2026): the
 * app never checks balances by itself, but when a statement is opened it can say what's missing.
 *
 * - [missing]: bank lines with no entry in the app (forgotten expenses, income…), ready to be added;
 * - [onlyInApp]: the account's entries in the statement's days that no bank line matches (typed twice, on
 *   the wrong account, a wrong amount, or not at the bank yet);
 * - the bank's balance at the end of the statement next to the app's balance on that day.
 */
data class StatementCheck(
    val accountId: Long,
    val from: Long,
    val to: Long,
    val lines: Int,
    val missing: List<ImportLine>,
    val onlyInApp: List<Txn>,
    /** The bank's balance at the end of the statement (from the file, or typed by the user); null if unknown. */
    val bank: Long?,
    /** The app's balance of the account at the end of the statement's last day. */
    val appAtEnd: Long,
) {
    /** Lines of the statement already in the app. */
    val found: Int get() = lines - missing.size

    /** What the missing lines would change on the account (as the bank shows them: money out is negative). */
    val missingEffect: Long get() = missing.sumOf { it.line.amount }

    /** Bank minus app; null without the bank's balance. */
    val difference: Long? get() = bank?.let { it - appAtEnd }

    /** The difference left once the missing lines are added (0 = everything explained). */
    val afterAdding: Long? get() = difference?.let { it - missingEffect }

    val allGood: Boolean get() = missing.isEmpty() && onlyInApp.isEmpty() && (difference ?: 0L) == 0L

    companion object {
        /** How [t] moves [accountId]'s balance. */
        fun effectOn(t: Txn, accountId: Long): Long = when (t.kind) {
            TxKind.EXPENSE -> -(if (t.isSplit) t.splits.filter { it.accountId == accountId }.sumOf { it.amount } else if (t.accountId == accountId) t.amount else 0L)
            TxKind.INCOME -> if (t.isSplit) t.splits.filter { it.accountId == accountId }.sumOf { it.amount } else if (t.accountId == accountId) t.amount else 0L
            TxKind.TRANSFER -> (if (t.accountId == accountId) -(t.amount + t.fee) else 0L) + (if (t.toAccountId == accountId) t.received else 0L)
        }

        /** The account's balance at the end of [day]. */
        fun balanceAt(data: AppData, accountId: Long, day: Long): Long {
            val a = data.accountById[accountId] ?: return 0L
            return a.startBalance + data.transactions.filter { it.date <= day }.sumOf { effectOn(it, accountId) }
        }

        /** The check for a statement already planned for [plan]'s account. [bankTyped]: the balance the user typed, if the file has none. */
        fun of(data: AppData, plan: ImportPlan, statementDays: LongRange?, bankTyped: Long? = null): StatementCheck {
            val acc = plan.accountId
            val from = statementDays?.first ?: plan.lastDate ?: 0L
            val to = statementDays?.last ?: plan.lastDate ?: 0L
            val missing = plan.lines.filter { it.duplicateOf == null }
            val matched = plan.matched + plan.lines.mapNotNull { it.duplicateOf }
            val onlyInApp = data.transactions.filter { t ->
                t.date in from..to && t.id !in matched && effectOn(t, acc) != 0L
            }.sortedByDescending { it.date }
            val lines = plan.lines.size + plan.alreadyImported + plan.alreadyRecorded
            return StatementCheck(acc, from, to, lines, missing, onlyInApp, plan.closingBalance ?: bankTyped, balanceAt(data, acc, to))
        }
    }
}
