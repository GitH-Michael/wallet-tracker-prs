package app.wallettracker

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.AppTheme
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.screens.EditTransactionScreen
import app.wallettracker.ui.theme.WalletTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A transfer from a currency whose stored rate is 0 (no rate) must not turn the other currency's rate into 0. (Contributed by GitH-Michael, PR 2.) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
class TransferRateZeroTest {
    @get:Rule
    val compose = createComposeRule()
    private lateinit var app: WalletApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        app.prefs.setAllToursSeen(true)
    }

    @Test
    fun transferFromACurrencyWithAZeroRateKeepsTheOtherRate() {
        runBlocking {
            app.repo.replaceAll(
                AppData(
                    accounts = listOf(
                        Account(id = 1, name = "Franc account", currency = "CHF", color = 0),
                        Account(id = 2, name = "Dollar account", currency = "USD", color = 0),
                    ),
                    mainCurrency = "EUR",
                    rates = mapOf("CHF" to Rate("CHF", 0.0), "USD" to Rate("USD", 1.2)),
                    loaded = true,
                ),
            )
        }
        val vm = AppViewModel(app)
        var closed = false
        compose.setContent {
            WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    EditTransactionScreen(vm, 0, TxKind.TRANSFER, onClose = { closed = true })
                }
            }
        }
        // From: the franc account (first row of tiles). To: the dollar account (second row).
        compose.onAllNodesWithText("Franc account")[0].performScrollTo().performClick()
        compose.onAllNodesWithText("Dollar account")[1].performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("100")
        compose.onAllNodes(hasSetTextAction() and hasText(app.getString(R.string.received_amount)))
            .onFirst().performScrollTo().performTextInput("150")
        compose.onAllNodes(hasText(app.getString(R.string.save)) and hasClickAction()).onFirst().performScrollTo().performClick()
        compose.waitUntil(10_000) { closed }
        compose.waitUntil(10_000) { app.repo.data.value.transactions.isNotEmpty() }
        compose.waitForIdle()

        assertEquals(1.2, app.repo.data.value.rates["USD"]?.perMain ?: 0.0, 0.0)
    }
}
