package app.wallettracker

import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Debt
import app.wallettracker.data.DebtDirection
import app.wallettracker.data.ExcelExport
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.XlsxLabels
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Fx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * An amount in a currency with no exchange rate has no converted value anywhere (not 1:1), until the rate arrives.
 * (Contributed by GitH-Michael, PR 3.)
 */
class NoRateConvertedTest {

    private val eur = Account(id = 1, name = "Bank", currency = "EUR", startBalance = 100_000, color = 0)
    private val brl = Account(id = 2, name = "Conta", currency = "BRL", startBalance = 62_000, color = 0)
    private val brlRate = mapOf("BRL" to Rate("BRL", 6.2))
    private val today = LocalDate.now().toEpochDay()

    private fun data(rates: Map<String, Rate>, vararg t: Txn, debts: List<Debt> = emptyList()) = AppData(
        accounts = listOf(eur, brl), categories = emptyList(), transactions = t.toList(), mainCurrency = "EUR", rates = rates, debts = debts, loaded = true,
    )

    @Test
    fun noConvertedValueWithoutRateAndOneOnceItArrives() {
        val none = Fx("EUR", emptyMap())
        assertNull(none.toMainOrNull(6_200, "BRL"))
        assertEquals(0L, none.toMain(6_200, "BRL")) // left out of sums, not 1:1
        assertEquals(0L, none.fromMain(1_000, "BRL"))
        assertNull(none.convertOrNull(1_000, "EUR", "BRL"))
        assertEquals(6_200L, none.toMainOrNull(6_200, "EUR"))
        assertEquals(1_000L, Fx("EUR", brlRate).toMainOrNull(6_200, "BRL"))
        assertEquals(6_200L, Fx("EUR", brlRate).convertOrNull(1_000, "EUR", "BRL"))
    }

    @Test
    fun aRateOfZeroOrLessIsNoRate() {
        val zero = Fx("EUR", mapOf("BRL" to Rate("BRL", 0.0), "USD" to Rate("USD", -1.0)))
        assertFalse(zero.hasRate("BRL"))
        assertFalse(zero.hasRate("USD"))
        assertTrue(zero.hasRate("EUR"))
        assertNull(zero.toMainOrNull(6_200, "BRL"))
        val d = data(mapOf("BRL" to Rate("BRL", 0.0)))
        assertEquals(listOf("BRL"), d.missingRates)
        assertEquals(100_000L, Calc.totalInMain(d))
    }

    @Test
    fun totalLeavesAccountWithoutRateOutUntilRateArrives() {
        val noRate = data(emptyMap())
        assertEquals(100_000L, Calc.totalInMain(noRate)) // only the 1000 €, not + 620 "€"
        assertEquals(listOf("BRL"), noRate.missingRates)
        assertEquals(110_000L, Calc.totalInMain(data(brlRate))) // 1000 € + 620 R$ / 6.2
        assertTrue(data(brlRate).missingRates.isEmpty())
    }

    @Test
    fun spendingAndIncomeLeaveNoRateEntriesOutUntilRateArrives() {
        val txns = arrayOf(
            Txn(id = 1, kind = TxKind.EXPENSE, date = today, amount = 6_200, accountId = 2),
            Txn(id = 2, kind = TxKind.EXPENSE, date = today, amount = 500, accountId = 1),
            Txn(id = 3, kind = TxKind.INCOME, date = today, amount = 12_400, accountId = 2),
        )
        val none = data(emptyMap(), *txns)
        assertEquals(Calc.InOut(income = 0, spending = 500), Calc.inOut(none, none.transactions))
        val rated = data(brlRate, *txns)
        assertEquals(Calc.InOut(income = 2_000, spending = 1_500), Calc.inOut(rated, rated.transactions))
    }

    @Test
    fun repaymentInNoRateCurrencyDoesNotChangeTheDebtUntilRateArrives() {
        val debt = Debt(id = 9, personId = 1, direction = DebtDirection.OWED_TO_ME, amount = 5_000, currency = "EUR")
        val pay = Txn(id = 1, kind = TxKind.INCOME, date = today, amount = 6_200, accountId = 2, debtId = 9)
        assertEquals(0L, data(emptyMap(), pay, debts = listOf(debt)).debtPaid(debt))
        assertEquals(1_000L, data(brlRate, pay, debts = listOf(debt)).debtPaid(debt))
    }

    private val labels = XlsxLabels(
        sheetEntries = "E", sheetAccounts = "A", sheetMonths = "M",
        entryHeaders = List(19) { "H$it" }, accountHeaders = List(7) { "A$it" }, monthHeaders = List(4) { "M$it" },
        kind = { it.name }, accountType = { it.name }, category = { "?" }, yes = "Y", no = "N",
    )

    /** Cell text by reference ("O2") of one sheet of the exported workbook; a blank cell is missing or "". */
    private fun exportCells(d: AppData, sheet: Int): Map<String, String> {
        val bytes = ByteArrayOutputStream().also { ExcelExport.write(it, d, d.transactions, labels) }.toByteArray()
        var xml = ""
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e -> val b = zip.readBytes(); if (e.name == "xl/worksheets/sheet$sheet.xml") xml = b.toString(Charsets.UTF_8) }
        }
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
        val cells = doc.getElementsByTagNameNS("*", "c")
        return (0 until cells.length).map { cells.item(it) as Element }.associate { it.getAttribute("r") to it.textContent }
    }

    @Test
    fun excelConvertedCellsAreBlankWithoutRateAndFilledOnceItArrives() {
        val entry = Txn(id = 1, kind = TxKind.EXPENSE, date = today, amount = 6_200, accountId = 2)
        // Entries sheet, row 2 = the BRL entry, O = amount in main currency. Accounts sheet, row 3 = the BRL account, F = balance in main.
        assertEquals("", exportCells(data(emptyMap(), entry), 1)["O2"].orEmpty())
        assertEquals("", exportCells(data(emptyMap(), entry), 2)["F3"].orEmpty())
        assertEquals("-10.00", exportCells(data(brlRate, entry), 1)["O2"])
        assertEquals("90.00", exportCells(data(brlRate, entry), 2)["F3"]) // (620 - 62) R$ / 6.2
    }
}
