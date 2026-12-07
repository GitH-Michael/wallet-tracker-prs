package app.wallettracker

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.Chain
import app.wallettracker.data.Holding
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceSource
import app.wallettracker.data.WalletRefresh
import app.wallettracker.data.WalletSource
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.screens.AccountEditScreen
import app.wallettracker.data.AppTheme
import app.wallettracker.ui.theme.WalletTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Story 25: renaming (or recolouring, archiving) a crypto wallet must keep it a working wallet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
class WalletEditTest {
    @get:Rule
    val warmUp = ComposeWarmUp()

    @get:Rule val compose = createComposeRule()
    private val address = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"

    @Test
    fun renamingAWalletKeepsChainAndAddress() {
        val app: WalletApp = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        runBlocking {
            app.repo.replaceAll(AppData(
                accounts = listOf(Account(id = 2, name = "Cold", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET,
                    chain = Chain.BITCOIN, watchKey = address)),
                holdings = listOf(Holding(2, "BTC", "Bitcoin", null, "0.5", "56152.8", 7)),
                mainCurrency = "EUR",
            ))
        }
        val vm = AppViewModel(app)
        compose.setContent {
            WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) { AccountEditScreen(vm, 2L) {} }
            }
        }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Cold storage")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) { app.repo.data.value.accountById[2]?.name == "Cold storage" }
        val w = app.repo.data.value.accountById[2]!!
        assertEquals(Chain.BITCOIN, w.chain)   // today: null, so WalletRefresh skips it forever
        assertEquals(address, w.watchKey)      // today: ""
        assertEquals("EUR", w.currency)
        assertEquals(AccountType.CRYPTO_WALLET, w.type)
        assertEquals(0L, w.startBalance)

        // The renamed wallet is still refreshed from its address.
        val asked = mutableListOf<String>()
        CryptoSources.walletSource = { WalletSource { key -> asked += key; listOf(AssetAmount("BTC", "Bitcoin", "0.5")) } }
        CryptoSources.priceSource = PriceSource { mapOf("BTC" to "56152.8") }
        try {
            assertEquals(1, runBlocking { WalletRefresh.refresh(app.repo) })
        } finally {
            CryptoSources.walletSource = CryptoSources.defaultWalletSource
            CryptoSources.priceSource = CryptoSources.prices
        }
        assertEquals(listOf(address), asked)
    }

    @Test
    fun deletingAWalletRemovesItsHoldings() {
        val app: WalletApp = ApplicationProvider.getApplicationContext()
        runBlocking {
            app.repo.replaceAll(AppData(
                accounts = listOf(
                    Account(id = 2, name = "Cold", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET, chain = Chain.BITCOIN, watchKey = address),
                    Account(id = 3, name = "Hot", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET, chain = Chain.BITCOIN, watchKey = address),
                ),
                holdings = listOf(Holding(2, "BTC", "Bitcoin", null, "0.5", "56152.8", 7), Holding(3, "BTC", "Bitcoin", null, "1", "56152.8", 7)),
                mainCurrency = "EUR",
            ))
        }
        app.repo.deleteAccount(2)
        runBlocking { withTimeout(20_000) { app.repo.data.first { d -> d.accounts.none { it.id == 2L } } } }
        assertEquals(listOf(3L), app.repo.data.value.holdings.map { it.accountId })
    }
}
