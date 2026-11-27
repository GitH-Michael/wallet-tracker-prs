package app.wallettracker

import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Backup
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.SplitPart
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Calc
import app.wallettracker.domain.FEES_ID
import app.wallettracker.domain.Money
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.domain.TxFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class CalcTest {

    private val day = LocalDate.of(2026, 11, 17).toEpochDay()
    private val bank = Account(id = 1, name = "Bank", startBalance = 100_000, color = 0)
    private val card = Account(id = 2, name = "Card", startBalance = 5_000, color = 0)
    private val cash = Account(id = 3, name = "Cash", startBalance = 2_000, color = 0)
    private val food = Category(id = 10, kind = CategoryKind.EXPENSE, key = "food", icon = "restaurant", color = 0)
    private val salary = Category(id = 20, kind = CategoryKind.INCOME, key = "salary", icon = "work", color = 0)

    private fun data(vararg t: Txn) = AppData(listOf(bank, card, cash), listOf(food, salary), t.toList(), loaded = true)

    @Test
    fun startingBalancesOnly() {
        val b = Calc.balances(data())
        assertEquals(100_000L, b[1])
        assertEquals(5_000L, b[2])
        assertEquals(2_000L, b[3])
        assertEquals(107_000L, Calc.totals(data())["EUR"])
    }

    @Test
    fun expenseAndIncome() {
        val d = data(
            Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 1_250, categoryId = 10, accountId = 2),
            Txn(id = 2, kind = TxKind.INCOME, date = day, amount = 50_000, categoryId = 20, accountId = 1),
        )
        val b = Calc.balances(d)
        assertEquals(150_000L, b[1])
        assertEquals(3_750L, b[2])
        assertEquals(155_750L, Calc.totals(d)["EUR"])
    }

    @Test
    fun splitExpenseTakesOnlyEachPart() {
        val d = data(
            Txn(
                id = 1, kind = TxKind.EXPENSE, date = day, amount = 3_000, categoryId = 10,
                splits = listOf(SplitPart(2, 2_000), SplitPart(3, 1_000)),
            )
        )
        val b = Calc.balances(d)
        assertEquals(100_000L, b[1])
        assertEquals(3_000L, b[2])
        assertEquals(1_000L, b[3])
    }

    @Test
    fun transferWithFee() {
        val d = data(Txn(id = 1, kind = TxKind.TRANSFER, date = day, amount = 10_000, accountId = 1, toAccountId = 3, fee = 200))
        val b = Calc.balances(d)
        assertEquals(89_800L, b[1]) // 1000 - 100 - 2 fee
        assertEquals(12_000L, b[3]) // 20 + 100
        // Only the fee counts as spending.
        assertEquals(200L, Calc.inOut(d, d.transactions).spending)
        assertEquals(listOf(FEES_ID to 200L), Calc.spendingByCategory(d, Period(PeriodType.MONTH, LocalDate.ofEpochDay(day))))
    }

    @Test
    fun transferBetweenCurrenciesUsesReceivedAmount() {
        val brl = Account(id = 4, name = "Reais", currency = "BRL", color = 0)
        val d = AppData(
            listOf(bank, brl), emptyList(),
            listOf(Txn(id = 1, kind = TxKind.TRANSFER, date = day, amount = 10_000, accountId = 1, toAccountId = 4, amountIn = 60_000)),
            loaded = true,
        )
        val b = Calc.balances(d)
        assertEquals(90_000L, b[1])
        assertEquals(60_000L, b[4])
        assertEquals(mapOf("EUR" to 90_000L, "BRL" to 60_000L), Calc.totals(d))
    }

    @Test
    fun periodsAndSeries() {
        val anchor = LocalDate.of(2026, 11, 17) // a Tuesday
        val week = Period(PeriodType.WEEK, anchor)
        assertEquals(LocalDate.of(2026, 11, 16), week.start)
        assertEquals(LocalDate.of(2026, 11, 22), week.end)
        val month = Period(PeriodType.MONTH, anchor)
        assertEquals(LocalDate.of(2026, 11, 30), month.end)
        assertEquals(Period(PeriodType.MONTH, LocalDate.of(2026, 10, 17)), month.shift(-1))

        val d = data(Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 999, categoryId = 10, accountId = 1))
        val (_, buckets) = Calc.spendingSeries(d, month, anchor)
        assertEquals(30, buckets.size)
        assertEquals(999L, buckets[16].value)
        assertEquals(999L, buckets.sumOf { it.value })
    }

    @Test
    fun moneyParsingAndFormatting() {
        assertEquals(1_250L, Money.parse("12,5"))
        assertEquals(1_250L, Money.parse("12.50"))
        assertEquals(1_200L, Money.parse("12"))
        assertNull(Money.parse(""))
        assertNull(Money.parse("1,234,5"))
        assertFalse(Money.isValidInput("12,345"))
        assertEquals(-1_050L, Money.parseSigned("-10,5"))
        assertEquals(0L, Money.parseSigned(""))
        assertEquals("12,50", Money.toInput(1_250, Locale.ITALY))
        assertEquals("-3", Money.toInput(-300, Locale.ITALY))
        assertEquals("1.234,56 €", Money.format(123_456, "EUR", Locale.ITALY).replace(' ', ' '))
        assertEquals("•.•••,•• €", Money.mask("1.234,56 €"))
    }

    @Test
    fun filterMatchesAccountsInSplitsAndSearch() {
        val split = Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 3_000, categoryId = 10, note = "Pizza", splits = listOf(SplitPart(2, 2_000), SplitPart(3, 1_000)))
        val names = { id: Long? -> if (id == 10L) "Eating out" else "" }
        val acc = { id: Long? -> listOf(bank, card, cash).find { it.id == id }?.name ?: "" }
        assertTrue(TxFilter(accounts = setOf(3)).matches(split, names, acc))
        assertFalse(TxFilter(accounts = setOf(1)).matches(split, names, acc))
        assertTrue(TxFilter(query = "pizza").matches(split, names, acc))
        assertTrue(TxFilter(query = "eating").matches(split, names, acc))
        assertTrue(TxFilter(query = "cash").matches(split, names, acc))
        assertFalse(TxFilter(kinds = setOf(TxKind.INCOME)).matches(split, names, acc))
    }

    @Test
    fun searchFindsAmountsDatesAndSeveralWords() {
        val t = Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 123_450, categoryId = 10, note = "Uber aeroporto", subcategoryId = 7)
        val cat = { id: Long? -> if (id == 10L) "Trasporti" else "" }
        val acc = { _: Long? -> "" }
        val sub = { id: Long? -> if (id == 7L) "Taxi" else "" }
        val date = { _: Long -> "martedì 17 nov 2026 novembre 17/11/2026" }
        fun q(s: String) = TxFilter(query = s).matches(t, cat, acc, sub, date)
        assertTrue(q("1234"))            // whole euros: 1.234,xx
        assertTrue(q("1234,50"))
        assertTrue(q("1.234,50"))
        assertTrue(q("1234.5"))
        assertFalse(q("1234,51"))
        assertFalse(q("123"))
        assertTrue(q("taxi"))            // sub-category
        assertTrue(q("17/11"))           // date
        assertTrue(q("novembre"))
        assertTrue(q("uber 1234"))       // every word must match
        assertFalse(q("uber 99"))
    }

    @Test
    fun backupRoundTrip() {
        val d = data(
            Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 3_000, categoryId = 10, note = "A \"quoted\" note", splits = listOf(SplitPart(2, 2_000), SplitPart(3, 1_000)), createdAt = 5),
            Txn(id = 2, kind = TxKind.TRANSFER, date = day, amount = 10_000, accountId = 1, toAccountId = 3, fee = 200, createdAt = 6),
        )
        val restored = Backup.import(Backup.export(d))
        assertEquals(d.accounts, restored.accounts)
        assertEquals(d.categories, restored.categories)
        assertEquals(d.transactions, restored.transactions)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsOtherFiles() {
        Backup.import("{\"hello\": 1}")
    }
}
