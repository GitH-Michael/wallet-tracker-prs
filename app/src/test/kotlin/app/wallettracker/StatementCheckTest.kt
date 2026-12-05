package app.wallettracker

import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.statements.Statement
import app.wallettracker.data.statements.StatementLine
import app.wallettracker.domain.ImportPlanner
import app.wallettracker.domain.StatementCheck
import app.wallettracker.ui.evalSum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Version 2.2: checking an account against a bank statement, and the number pad's quick sums. */
class StatementCheckTest {
    private val d0 = LocalDate.of(2026, 11, 1).toEpochDay()
    private val bank = Account(id = 1, name = "Banca", currency = "EUR", startBalance = 100_000, color = 0)
    private val cash = Account(id = 2, name = "Contanti", currency = "EUR", startBalance = 5_000, color = 0)

    private fun data(vararg t: Txn) = AppData(accounts = listOf(bank, cash), transactions = t.toList(), mainCurrency = "EUR", loaded = true)

    @Test
    fun findsForgottenExpensesAndExplainsTheDifference() {
        // Typed by hand: the supermarket (one day off from the bank) and a coffee the bank never saw (cash-like mistake).
        val shop = Txn(id = 1, kind = TxKind.EXPENSE, date = d0 + 3, amount = 4_250, accountId = 1, note = "Supermercato")
        val coffee = Txn(id = 2, kind = TxKind.EXPENSE, date = d0 + 5, amount = 150, accountId = 1, note = "Caffè")
        val other = Txn(id = 3, kind = TxKind.EXPENSE, date = d0 + 5, amount = 999, accountId = 2) // another account: not this check's business
        val d = data(shop, coffee, other)
        // The bank: the supermarket, plus a forgotten pharmacy and a forgotten refund.
        val st = Statement(
            source = "test", format = "CSV",
            lines = listOf(
                StatementLine(d0 + 4, -4_250, description = "SUPERMERCATO CENTRO"),
                StatementLine(d0 + 6, -1_800, description = "FARMACIA"),
                StatementLine(d0 + 9, 500, description = "RIMBORSO"),
            ),
            closingBalance = 100_000 - 4_250 - 1_800 + 500,
        )
        val plan = ImportPlanner.plan(st, 1, d)
        val check = StatementCheck.of(d, plan, (d0 + 4)..(d0 + 9))
        assertEquals(3, check.lines)
        assertEquals(1, check.found)
        assertEquals(listOf("FARMACIA", "RIMBORSO"), check.missing.map { it.line.description }.sorted())
        assertEquals(listOf(2L), check.onlyInApp.map { it.id }) // the coffee: in the app, not at the bank
        assertEquals(100_000L - 4_250 - 150, check.appAtEnd)
        // Bank minus app: −1.800 + 500 (missing) + 150 (the coffee the bank doesn't have).
        assertEquals(-1_800L + 500 + 150, check.difference)
        assertEquals(-1_300L, check.missingEffect)
        assertEquals(150L, check.afterAdding) // still off by the coffee
        assertTrue(!check.allGood)
    }

    @Test
    fun everythingMatches() {
        val t = Txn(id = 1, kind = TxKind.EXPENSE, date = d0, amount = 1_000, accountId = 1)
        val d = data(t)
        val st = Statement("test", "CSV", listOf(StatementLine(d0, -1_000, description = "X")), closingBalance = 99_000)
        val check = StatementCheck.of(d, ImportPlanner.plan(st, 1, d), d0..d0)
        assertTrue(check.allGood)
        assertEquals(0L, check.difference)
        // No balance in the file: the user can type it; without it there's no difference to show.
        val noBalance = StatementCheck.of(d, ImportPlanner.plan(st.copy(closingBalance = null), 1, d), d0..d0)
        assertNull(noBalance.difference)
        assertEquals(0L, StatementCheck.of(d, ImportPlanner.plan(st.copy(closingBalance = null), 1, d), d0..d0, bankTyped = 99_000).difference)
    }

    @Test
    fun transfersCountOnBothSides() {
        val topUp = Txn(id = 1, kind = TxKind.TRANSFER, date = d0, amount = 2_000, accountId = 1, toAccountId = 2, fee = 50)
        assertEquals(-2_050L, StatementCheck.effectOn(topUp, 1))
        assertEquals(2_000L, StatementCheck.effectOn(topUp, 2))
        assertEquals(100_000L - 2_050, StatementCheck.balanceAt(data(topUp), 1, d0))
        assertEquals(100_000L, StatementCheck.balanceAt(data(topUp), 1, d0 - 1))
    }

    @Test
    fun numberPadAddsUp() {
        assertEquals(0, java.math.BigDecimal("15.50").compareTo(evalSum("12,50+3")))
        assertEquals(0, java.math.BigDecimal("9").compareTo(evalSum("10−1")))
        assertEquals(0, java.math.BigDecimal("0.5").compareTo(evalSum(",5")))
        assertNull(evalSum(""))
    }
}
