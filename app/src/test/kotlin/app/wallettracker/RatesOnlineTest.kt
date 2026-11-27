package app.wallettracker

import app.wallettracker.data.RatesOnline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RatesOnlineTest {
    // Same shape as the ECB's daily file.
    private val sample = """
        <gesmes:Envelope xmlns:gesmes="http://www.gesmes.org/xml/2002-08-01" xmlns="http://www.ecb.int/vocabulary/2002-08-01/eurofxref">
          <Cube>
            <Cube time='2026-11-17'>
              <Cube currency='USD' rate='1.0800'/>
              <Cube currency='GBP' rate='0.8400'/>
              <Cube currency='BRL' rate='6.2110'/>
            </Cube>
          </Cube>
        </gesmes:Envelope>
    """.trimIndent()

    @Test
    fun parsesTheEcbFile() {
        val r = RatesOnline.parse(sample)
        assertEquals("2026-11-17", r.day)
        assertEquals(6.211, r.perEur["BRL"]!!, 1e-9)
        assertEquals(1.0, r.perEur["EUR"]!!, 1e-9)
    }

    @Test
    fun convertsToAnyMainCurrency() {
        val r = RatesOnline.parse(sample)
        assertEquals(6.211, RatesOnline.perMain(r, "EUR", "BRL")!!, 1e-9) // main EUR: 6.211 BRL per 1 EUR
        assertEquals(6.211 / 1.08, RatesOnline.perMain(r, "USD", "BRL")!!, 1e-9) // main USD
        assertEquals(1 / 1.08, RatesOnline.perMain(r, "USD", "EUR")!!, 1e-9)
        assertNull(RatesOnline.perMain(r, "EUR", "ARS")) // not published by the ECB
    }
}
