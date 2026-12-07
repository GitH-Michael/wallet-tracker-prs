package app.wallettracker

import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceSource
import app.wallettracker.data.WalletSource
import app.wallettracker.ui.AppViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** #28: adding a wallet asks the servers (through Orbot) only for that new wallet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AddWalletRefreshTest {
    private val first = "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"
    private val second = "bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq"

    @After fun restore() {
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
    }

    @Test
    fun addingASecondWalletFetchesOnlyThatOne() {
        val app: WalletApp = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        runBlocking {
            app.repo.replaceAll(AppData(
                accounts = listOf(Account(id = 2, name = "Cold", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET,
                    chain = Chain.BITCOIN, watchKey = first)),
                mainCurrency = "EUR",
            ))
        }
        val asked = java.util.Collections.synchronizedList(mutableListOf<String>())
        CryptoSources.walletSource = { WalletSource { key -> asked += key; listOf(AssetAmount("BTC", "Bitcoin", "0.5")) } }
        CryptoSources.priceSource = PriceSource { mapOf("BTC" to "56152.8") }
        val vm = AppViewModel(app)

        vm.addWallet(Account(name = "Hot", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET,
            chain = Chain.BITCOIN, watchKey = second))
        val deadline = System.nanoTime() + 10_000_000_000
        while (app.repo.data.value.holdings.none { h -> app.repo.data.value.accountById[h.accountId]?.watchKey == second }) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            check(System.nanoTime() < deadline) { "the new wallet was never refreshed" }
            Thread.sleep(20)
        }
        assertEquals(listOf(second), asked.toList())
    }
}
