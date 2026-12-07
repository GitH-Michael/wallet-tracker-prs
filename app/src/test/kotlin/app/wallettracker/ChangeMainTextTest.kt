package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.AppData
import app.wallettracker.data.Rate
import app.wallettracker.ui.screens.changeMainTextRes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The change-main-currency dialog says what will happen to the exchange rates. (Contributed by GitH-Michael, PR 4.) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChangeMainTextTest {
    private lateinit var app: WalletApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        runBlocking {
            app.repo.replaceAll(
                AppData(mainCurrency = "EUR", rates = mapOf("USD" to Rate("USD", 1.1), "GBP" to Rate("GBP", 0.0))),
            )
        }
    }

    private fun textFor(newMain: String) = app.getString(changeMainTextRes(app.repo.data.value, newMain))

    @Test
    fun aNewMainWithARateSaysTheRatesAreRecalculated() {
        assertEquals(
            "Totals will be shown in the new currency and the exchange rates will be recalculated.",
            textFor("USD"),
        )
    }

    @Test
    fun aNewMainWithoutARateSaysTheRatesAreCleared() {
        val cleared = "Totals will be shown in the new currency. There is no exchange rate for it, so all exchange " +
            "rates will be cleared: set them again or update them online."
        assertEquals(cleared, textFor("GBP"))
        assertEquals(cleared, textFor("JPY"))
    }
}
