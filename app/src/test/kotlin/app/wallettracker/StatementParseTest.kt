package app.wallettracker

import app.wallettracker.data.statements.BankStatements
import app.wallettracker.data.statements.ColumnMapping
import app.wallettracker.data.statements.StatementDates
import app.wallettracker.data.statements.StatementFile
import app.wallettracker.data.statements.TableImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Bank files from any bank, with made-up sample data in every supported format. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StatementParseTest {

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private fun read(text: String, name: String = "file") = BankStatements.read(name, text.toByteArray())
    private fun table(text: String) = (read(text) as StatementFile.Table).table
    private fun ready(text: String) = (read(text) as StatementFile.Ready).statement

    @Test
    fun italianCsvWithSemicolonsAndDecimalComma() {
        val t = table(
            """
            Estratto conto;;;
            Saldo iniziale;1.250,00 €;;
            Data operazione;Data valuta;Descrizione;Importo
            20/11/2026;21/11/2026;Supermercato Centrale;-45,90
            19/11/2026;19/11/2026;"Stipendio; novembre";1.800,00
            18/11/2026;18/11/2026;Commissioni - Supermercato Centrale;-0,50
            18/11/2026;18/11/2026;Supermercato Centrale;-12,30
            """.trimIndent()
        )
        assertEquals(2, t.header)
        val g = t.guess
        assertEquals(0, g.date) // "Data operazione", not "Data valuta"
        assertEquals("dmy", g.dateFormat)
        assertEquals(listOf(2), g.description)
        assertEquals(3, g.amount)
        val s = TableImport.apply(t, g)
        assertEquals(3, s.lines.size) // the fee line is folded into its purchase
        assertEquals(-4590L, s.lines[0].amount)
        assertEquals("Stipendio; novembre", s.lines[1].description)
        assertEquals(180_000L, s.lines[1].amount)
        assertEquals(-1280L, s.lines[2].amount)
        assertEquals(50L, s.lines[2].fee)
        assertEquals(day(2026, 11, 20), s.lines[0].date)
        assertEquals(125_000L, s.openingBalance)
    }

    @Test
    fun usCsvWithDebitAndCreditColumns() {
        val t = table(
            """
            Date,Description,Debit,Credit,Balance
            11/25/2026,Coffee Shop,4.50,,1995.50
            11/24/2026,Paycheck,,"2,000.00",2000.00
            """.trimIndent()
        )
        val g = t.guess
        assertEquals("mdy", g.dateFormat) // 25 can't be a month
        assertNull(g.amount)
        assertEquals(2, g.debit)
        assertEquals(3, g.credit)
        assertEquals(4, g.balance)
        val s = TableImport.apply(t, g)
        assertEquals(listOf(-450L, 200_000L), s.lines.map { it.amount })
        assertEquals(199_550L, s.closingBalance) // newest row's balance
    }

    @Test
    fun csvWithoutKnownNamesIsGuessedFromContent() {
        val t = table(
            """
            Quando|Che cosa|Quanto
            2026-11-03|Farmacia del corso|-8.20
            2026-11-02|Rimborso amico|25.00
            """.trimIndent()
        )
        val g = t.guess
        assertEquals(0, g.date)
        assertEquals("ymd", g.dateFormat)
        assertEquals(listOf(1), g.description)
        assertEquals(2, g.amount)
        assertTrue(g.complete)
        val s = TableImport.apply(t, g)
        assertEquals(listOf(-820L, 2500L), s.lines.map { it.amount })
    }

    @Test
    fun pendingLinesAndInvertedSigns() {
        val t = table(
            """
            Date;Description;Amount;Status
            05.11.2026;Train ticket;19,90;Booked
            06.11.2026;Bookshop;7,50;Pending
            """.trimIndent()
        )
        val m = t.guess.copy(invert = true) // this card writes spending as positive numbers
        val s = TableImport.apply(t, m)
        assertEquals(listOf(-1990L, -750L), s.lines.map { it.amount })
        assertEquals(listOf(false, true), s.lines.map { it.pending })
        assertEquals("dmy", m.dateFormat)
    }

    @Test
    fun savedColumnsRoundTrip() {
        val m = ColumnMapping(date = 0, dateFormat = "text", description = listOf(2, 4), credit = 5, debit = 6, currency = 3, invert = true)
        assertEquals(m, ColumnMapping.fromJson(m.toJson()))
        assertTrue(m.fits(7))
        assertTrue(!m.fits(6))
    }

    @Test
    fun datesInManyWays() {
        val d = day(2026, 11, 20)
        assertEquals(d, StatementDates.parse("20 novembre 2026", "text"))
        assertEquals(d, StatementDates.parse("Nov 20, 2026", "text"))
        assertEquals(d, StatementDates.parse("20 de novembro de 2026", "text"))
        assertEquals(d, StatementDates.parse("20/11/26", "dmy"))
        assertEquals(d, StatementDates.parse("2026-11-20T10:31:00", "ymd"))
        assertEquals(d, StatementDates.parse("20261120", "compact"))
        assertEquals(d, StatementDates.parse(46_346.0, "dmy")) // Excel's own date number
        assertNull(StatementDates.parse("Pagamento del 20/11/2026", "dmy")) // a description, not a date
    }

    @Test
    fun ofx() {
        val s = ready(
            """
            OFXHEADER:100
            DATA:OFXSGML
            <OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>USD
            <BANKACCTFROM><BANKID>000000000<ACCTID>123456789</BANKACCTFROM>
            <BANKTRANLIST>
            <STMTTRN><TRNTYPE>DEBIT<DTPOSTED>20261118120000[-5:EST]<TRNAMT>-42.10<FITID>A1<NAME>GROCERY STORE<MEMO>Card purchase
            <STMTTRN><TRNTYPE>CREDIT<DTPOSTED>20261117<TRNAMT>1500.00<FITID>A2<NAME>EMPLOYER INC
            </BANKTRANLIST><LEDGERBAL><BALAMT>3210.55<DTASOF>20261118</LEDGERBAL>
            </STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>
            """.trimIndent()
        )
        assertEquals("OFX", s.format)
        assertEquals("USD", s.currency)
        assertEquals(listOf(-4210L, 150_000L), s.lines.map { it.amount })
        assertEquals("GROCERY STORE · Card purchase", s.lines[0].description)
        assertEquals("A1", s.lines[0].ref)
        assertEquals(day(2026, 11, 18), s.lines[0].date)
        assertEquals(321_055L, s.closingBalance)
    }

    @Test
    fun qif() {
        val s = ready(
            """
            !Type:Bank
            D11/18/2026
            T-42.10
            PGrocery store
            ^
            D11/30/2026
            T1,500.00
            PEmployer
            MSalary
            ^
            """.trimIndent()
        )
        assertEquals("QIF", s.format)
        assertEquals(listOf(-4210L, 150_000L), s.lines.map { it.amount })
        assertEquals(day(2026, 11, 30), s.lines[1].date)
        assertEquals("Employer · Salary", s.lines[1].description)
    }

    @Test
    fun camt053() {
        val s = ready(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt><Stmt>
                <Acct><Id><IBAN>XX00TEST0000000000</IBAN></Id><Ccy>EUR</Ccy></Acct>
                <Bal><Tp><CdOrPrtry><Cd>OPBD</Cd></CdOrPrtry></Tp><Amt Ccy="EUR">100.00</Amt><CdtDbtInd>CRDT</CdtDbtInd></Bal>
                <Bal><Tp><CdOrPrtry><Cd>CLBD</Cd></CdOrPrtry></Tp><Amt Ccy="EUR">84.50</Amt><CdtDbtInd>CRDT</CdtDbtInd></Bal>
                <Ntry>
                  <Amt Ccy="EUR">15.50</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>BOOK</Sts>
                  <BookgDt><Dt>2026-11-19</Dt></BookgDt><AcctSvcrRef>REF-1</AcctSvcrRef>
                  <NtryDtls><TxDtls><RltdPties><Cdtr><Nm>Book Shop</Nm></Cdtr></RltdPties><RmtInf><Ustrd>Order 42</Ustrd></RmtInf></TxDtls></NtryDtls>
                </Ntry>
              </Stmt></BkToCstmrStmt>
            </Document>
            """.trimIndent()
        )
        assertEquals("CAMT.053", s.format)
        assertEquals("EUR", s.currency)
        assertEquals(10_000L, s.openingBalance)
        assertEquals(8450L, s.closingBalance)
        assertEquals(-1550L, s.lines.single().amount)
        assertEquals("Book Shop · Order 42", s.lines.single().description)
        assertEquals("REF-1", s.lines.single().ref)
        assertEquals(day(2026, 11, 19), s.lines.single().date)
    }

    @Test
    fun mt940() {
        val s = ready(
            """
            :20:STATEMENT1
            :25:TESTACCOUNT01
            :28C:1/1
            :60F:C261117EUR100,00
            :61:2611181118D15,50NTRFNONREF//BANKREF01
            :86:?20Book Shop?21Order 42
            :61:2611191119C2,00NTRFNONREF
            :86:Refund
            :62F:C261119EUR86,50
            -
            """.trimIndent()
        )
        assertEquals("MT940", s.format)
        assertEquals(listOf(-1550L, 200L), s.lines.map { it.amount })
        assertEquals("Book Shop Order 42", s.lines[0].description)
        assertEquals("BANKREF01", s.lines[0].ref)
        assertEquals(10_000L, s.openingBalance)
        assertEquals(8650L, s.closingBalance)
        assertEquals(day(2026, 11, 18), s.lines[0].date)
    }
}
