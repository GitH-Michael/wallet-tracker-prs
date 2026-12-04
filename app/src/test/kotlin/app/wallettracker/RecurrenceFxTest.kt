package app.wallettracker

import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Budget
import app.wallettracker.data.Frequency
import app.wallettracker.data.Rate
import app.wallettracker.data.Recurring
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecurrenceFxTest {

    @Test
    fun monthlyOn31stFallsOnLastDayOfShortMonths() {
        val start = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 28), Recurrence.occurrence(Frequency.MONTHLY, start, 1))
        assertEquals(LocalDate.of(2026, 3, 31), Recurrence.occurrence(Frequency.MONTHLY, start, 2)) // back to the 31st, no drift
        assertEquals(LocalDate.of(2026, 4, 30), Recurrence.after(Frequency.MONTHLY, start, LocalDate.of(2026, 3, 31)))
    }

    @Test
    fun weeklyAndYearly() {
        val start = LocalDate.of(2026, 11, 2)
        assertEquals(LocalDate.of(2026, 11, 16), Recurrence.after(Frequency.WEEKLY, start, LocalDate.of(2026, 11, 10)))
        assertEquals(LocalDate.of(2027, 11, 2), Recurrence.after(Frequency.YEARLY, start, LocalDate.of(2026, 11, 2)))
        assertEquals(start, Recurrence.after(Frequency.MONTHLY, start, LocalDate.of(2026, 10, 1)))
    }

    @Test
    fun dueCreatesEveryMissedEntryAndMovesNextDate() {
        val start = LocalDate.of(2026, 9, 1).toEpochDay()
        val r = Recurring(id = 7, kind = TxKind.EXPENSE, amount = 55_000, categoryId = 1, accountId = 1, note = "Rent", startDate = start)
        val (entries, updated) = Recurrence.due(r, LocalDate.of(2026, 11, 17))
        assertEquals(listOf("2026-09-01", "2026-10-01", "2026-11-01"), entries.map { LocalDate.ofEpochDay(it.date).toString() })
        assertTrue(entries.all { it.recurringId == 7L && it.amount == 55_000L })
        assertEquals(LocalDate.of(2026, 12, 1).toEpochDay(), updated.nextDate)
        // Nothing for inactive items.
        assertEquals(0, Recurrence.due(r.copy(active = false), LocalDate.of(2026, 11, 17)).first.size)
    }

    private val eur = Account(id = 1, name = "Bank", currency = "EUR", startBalance = 100_000, color = 0)
    private val brl = Account(id = 2, name = "Conta", currency = "BRL", startBalance = 62_000, color = 0)
    private fun data(vararg t: Txn, budgets: List<Budget> = emptyList()) = AppData(
        listOf(eur, brl), emptyList(), t.toList(), mainCurrency = "EUR",
        rates = mapOf("BRL" to Rate("BRL", 6.2)), budgets = budgets, loaded = true,
    )

    @Test
    fun accountWithoutRateIsLeftOutOfTotalUntilRateArrives() {
        // No BRL rate yet: the 620 R$ are not counted 1:1, only the 1000 €.
        val noRate = data().copy(rates = emptyMap())
        assertEquals(100_000L, Calc.totalInMain(noRate))
        assertEquals(listOf("BRL"), noRate.missingRates)
        // Once the rate arrives, it counts: 1000 € + 620 R$ / 6.2 = 1100 €.
        assertEquals(110_000L, Calc.totalInMain(data()))
    }

    @Test
    fun totalAndSpendingAreConvertedToMainCurrency() {
        val today = LocalDate.now().toEpochDay()
        val d = data(Txn(id = 1, kind = TxKind.EXPENSE, date = today, amount = 6_200, accountId = 2))
        // 1000 € + (620 - 62) R$ / 6.2 = 1000 + 90 = 1090 €
        assertEquals(109_000L, Calc.totalInMain(d))
        assertEquals(1_000L, Calc.inOut(d, d.transactions).spending) // 62 R$ = 10 €
    }

    @Test
    fun budgetUsesMainCurrency() {
        val today = LocalDate.now().toEpochDay()
        val d = data(
            Txn(id = 1, kind = TxKind.EXPENSE, date = today, amount = 6_200, accountId = 2, categoryId = 5),
            Txn(id = 2, kind = TxKind.EXPENSE, date = today, amount = 2_000, accountId = 1, categoryId = 6),
            budgets = listOf(Budget(null, 10_000), Budget(5, 1_500)),
        )
        val use = Calc.budgetUse(d)
        assertEquals(3_000L, use[0].spent) // overall: 10 € + 20 €
        assertEquals(1_000L, use[1].spent) // category 5: 10 €
        assertEquals(500L, use[1].left)
    }

    @Test
    fun backupV2KeepsCurrenciesBudgetsAndRecurring() {
        val d = data(budgets = listOf(Budget(null, 80_000))).copy(
            recurring = listOf(Recurring(id = 3, kind = TxKind.INCOME, amount = 1_000, accountId = 2, startDate = 20_000, nextDate = 20_030)),
        )
        val back = Backup.import(Backup.export(d))
        assertEquals("EUR", back.mainCurrency)
        assertEquals(6.2, back.rates.getValue("BRL").perMain, 1e-9)
        assertEquals(d.budgets, back.budgets)
        assertEquals(d.recurring, back.recurring)
        assertEquals(d.accounts, back.accounts)
    }
}
