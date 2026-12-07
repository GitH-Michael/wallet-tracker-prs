package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.AppData
import app.wallettracker.data.Rate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A rate of 0 or less (or not finite) is no rate: it is never stored and never divided by. (Contributed by GitH-Michael, PR 2.) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RateZeroTest {
    private lateinit var app: WalletApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
    }

    /** Runs one background write and waits for the data it reloads (an unchanged reload emits nothing: 3 s at most). */
    private fun awaitWrite(write: () -> Unit) = runBlocking {
        val next = async(start = CoroutineStart.UNDISPATCHED) { withTimeoutOrNull(3_000) { app.repo.data.drop(1).first() } }
        write()
        next.await()
    }

    @Test
    fun aZeroRateIsNotStored() {
        runBlocking { app.repo.replaceAll(AppData(mainCurrency = "EUR", rates = mapOf("USD" to Rate("USD", 1.1)))) }
        awaitWrite { app.repo.setRate("USD", 0.0) }
        awaitWrite { app.repo.setRate("GBP", -2.0) }
        awaitWrite { app.repo.setRates(mapOf("CHF" to 0.0, "JPY" to Double.POSITIVE_INFINITY, "SEK" to 11.5)) }
        val rates = app.repo.data.value.rates
        assertNull(rates["USD"]) // the old 1.1 is removed, not replaced by 0
        assertNull(rates["GBP"])
        assertNull(rates["CHF"])
        assertNull(rates["JPY"])
        assertEquals(11.5, rates.getValue("SEK").perMain, 0.0)
    }

    @Test
    fun switchingMainToACurrencyWithAZeroRateLeavesNoWrongRates() {
        runBlocking {
            app.repo.replaceAll(
                AppData(mainCurrency = "EUR", rates = mapOf("USD" to Rate("USD", 1.1), "GBP" to Rate("GBP", 0.0))),
            )
        }
        awaitWrite { app.repo.setMainCurrency("GBP") }
        val d = app.repo.data.value
        assertEquals("GBP", d.mainCurrency)
        // USD's 1.1 was per euro: with no known GBP value it can't be re-expressed, so it is no rate now.
        assertNull(d.rates["USD"])
        assertNull(d.rates["EUR"])
        assertNull(d.rates["GBP"])
    }

    @Test
    fun switchingMainToACurrencyWithARateReExpressesTheOthers() {
        runBlocking {
            app.repo.replaceAll(
                AppData(mainCurrency = "EUR", rates = mapOf("USD" to Rate("USD", 1.25), "GBP" to Rate("GBP", 0.5))),
            )
        }
        awaitWrite { app.repo.setMainCurrency("GBP") }
        val d = app.repo.data.value
        assertEquals("GBP", d.mainCurrency)
        assertEquals(2.5, d.rates.getValue("USD").perMain, 1e-9) // 1.25 per euro / 0.5 per euro
        assertEquals(2.0, d.rates.getValue("EUR").perMain, 1e-9)
        assertNull(d.rates["GBP"])
    }
}
