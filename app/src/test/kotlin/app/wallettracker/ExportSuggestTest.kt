package app.wallettracker

import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.ExcelExport
import app.wallettracker.data.Rate
import app.wallettracker.data.SplitPart
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.data.XlsxLabels
import app.wallettracker.domain.Suggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExportSuggestTest {

    private val day = LocalDate.of(2026, 11, 17).toEpochDay()
    private val bank = Account(id = 1, name = "Conto", color = 0)
    private val brl = Account(id = 2, name = "Conto estero", currency = "BRL", color = 0)
    private val food = Category(id = 10, kind = CategoryKind.EXPENSE, name = "Mangiare fuori", icon = "restaurant", color = 0)
    private val groceries = Category(id = 11, kind = CategoryKind.EXPENSE, name = "Spesa", icon = "cart", color = 0)
    private val salary = Category(id = 20, kind = CategoryKind.INCOME, name = "Stipendio", icon = "work", color = 0)

    private fun data(vararg t: Txn) = AppData(
        listOf(bank, brl), listOf(food, groceries, salary), t.toList(),
        mainCurrency = "EUR", rates = mapOf("BRL" to Rate("BRL", 6.2)), loaded = true,
    )

    // ---------------------------------------------------------------- suggestions

    @Test
    fun suggestsCategoryFromSimilarPastNotes() {
        val d = data(
            Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 2_000, categoryId = 10, accountId = 1, note = "Pizzeria Da Mario"),
            Txn(id = 2, kind = TxKind.EXPENSE, date = day - 1, amount = 6_000, categoryId = 11, accountId = 2, note = "Supermercato"),
            Txn(id = 3, kind = TxKind.EXPENSE, date = day - 2, amount = 1_500, categoryId = 10, accountId = 1, note = "Pizza"),
        )
        val pizza = Suggest.forNote(d, TxKind.EXPENSE, "piz")
        assertEquals(10L, pizza.first().categoryId)
        assertTrue(pizza.map { it.note }.containsAll(listOf("Pizzeria Da Mario", "Pizza")))

        val sup = Suggest.forNote(d, TxKind.EXPENSE, "super")
        assertEquals(listOf("Supermercato"), sup.map { it.note })
        assertEquals(2L, sup.first().accountId)

        // Word inside the note, other kinds and too-short text.
        assertEquals(10L, Suggest.forNote(d, TxKind.EXPENSE, "mario").first().categoryId)
        assertTrue(Suggest.forNote(d, TxKind.INCOME, "piz").isEmpty())
        assertTrue(Suggest.forNote(d, TxKind.EXPENSE, "p").isEmpty())
    }

    // ---------------------------------------------------------------- Excel

    private val labels = XlsxLabels(
        sheetEntries = "Movimenti", sheetAccounts = "Conti", sheetMonths = "Mesi",
        entryHeaders = List(19) { "H$it" }, accountHeaders = List(7) { "A$it" }, monthHeaders = List(4) { "M$it" },
        kind = { it.name }, accountType = { it.name }, category = { id -> if (id == 10L) "Mangiare fuori & co" else "?" },
        yes = "Sì", no = "No",
    )

    @Test
    fun excelFileIsAValidWorkbook() {
        val d = data(
            Txn(id = 1, kind = TxKind.EXPENSE, date = day, amount = 1_975, categoryId = 10, accountId = 1, note = "Pranzo <con> \"Anna\""),
            Txn(id = 2, kind = TxKind.EXPENSE, date = day, amount = 6_200, categoryId = 11, accountId = 2, note = "Mercado"),
            Txn(id = 3, kind = TxKind.INCOME, date = day - 30, amount = 140_000, categoryId = 20, accountId = 1),
            Txn(id = 4, kind = TxKind.EXPENSE, date = day, amount = 3_000, categoryId = 10, splits = listOf(SplitPart(1, 2_000), SplitPart(2, 1_000))),
        )
        val bytes = ByteArrayOutputStream().also { ExcelExport.write(it, d, d.transactions, labels) }.toByteArray()

        val files = HashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e -> files[e.name] = zip.readBytes().toString(Charsets.UTF_8) }
        }
        val expected = listOf(
            "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml",
            "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "xl/worksheets/sheet3.xml",
        )
        assertTrue(files.keys.containsAll(expected))

        // Every part must be well-formed XML.
        val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        val docs = expected.associateWith { parser.parse(ByteArrayInputStream(files.getValue(it).toByteArray())) }

        val sheet1 = docs.getValue("xl/worksheets/sheet1.xml")
        val rows = sheet1.getElementsByTagNameNS("*", "row")
        assertEquals(5, rows.length) // header + 4 entries

        val cells = sheet1.getElementsByTagNameNS("*", "c")
        val byRef = (0 until cells.length).map { cells.item(it) as Element }.associateBy { it.getAttribute("r") }
        // Row 2 = first entry: date as Excel serial, amount negative, converted amount.
        assertEquals((day + 25_569).toString(), byRef.getValue("A2").textContent)
        assertEquals("-19.75", byRef.getValue("M2").textContent) // D = sub-category, F = store, G-I = city, country, trip, K = through
        assertTrue(files.getValue("xl/worksheets/sheet1.xml").contains("Pranzo &lt;con&gt; &quot;Anna&quot;"))
        assertTrue(files.getValue("xl/worksheets/sheet1.xml").contains("Mangiare fuori &amp; co"))
        // BRL entry converted to EUR: 62 R$ / 6.2 = 10 €
        assertEquals("-10.00", byRef.getValue("O3").textContent)

        // Months sheet: one row per month from the first entry up to today (newest first), plus the header.
        val months = docs.getValue("xl/worksheets/sheet3.xml").getElementsByTagNameNS("*", "row")
        assertEquals(app.wallettracker.domain.Calc.monthsWithData(d).size + 1, months.length)
        val workbook = files.getValue("xl/workbook.xml")
        assertTrue(workbook.contains("name=\"Movimenti\"") && workbook.contains("name=\"Mesi\""))
    }
}
