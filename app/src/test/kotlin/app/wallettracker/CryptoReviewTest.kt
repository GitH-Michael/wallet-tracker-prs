package app.wallettracker

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AppTheme
import app.wallettracker.data.CryptoPrices
import app.wallettracker.data.Debt
import app.wallettracker.data.DebtDirection
import app.wallettracker.data.Holding
import app.wallettracker.data.Person
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.screens.AccountEditScreen
import app.wallettracker.ui.screens.EditTransactionScreen
import app.wallettracker.ui.screens.settleDefaultAccount
import app.wallettracker.ui.theme.WalletTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
class CryptoReviewTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var app: WalletApp
    private val bank = Account(id = 1, name = "Bank", currency = "EUR", startBalance = 100_000, color = 0)
    private val wallet = Account(id = 2, name = "Coins", type = AccountType.CRYPTO, color = 0, sort = 1)
    private val savedFetch = CryptoPrices.fetch
    private val requests = mutableListOf<String>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(5, java.util.concurrent.TimeUnit.MINUTES)
        androidx.test.espresso.IdlingPolicies.setIdlingResourceTimeout(5, java.util.concurrent.TimeUnit.MINUTES)
        runBlocking { withTimeout(20_000) { app.repo.data.first { it.loaded } } }
        app.prefs.setOnboarded(true)
        app.prefs.setAllToursSeen(true)
        val ticker = javaClass.getResource("/crypto/price-kraken-ticker.json")!!.readText()
        CryptoPrices.fetch = { url -> requests += url; ticker }
    }

    @After
    fun restoreFetch() {
        CryptoPrices.fetch = savedFetch
    }

    private fun load(holdings: List<Holding>, main: String = "EUR"): AppViewModel {
        val base = app.repo.data.value
        runBlocking {
            app.repo.replaceAll(AppData(accounts = listOf(bank, wallet), categories = base.categories, mainCurrency = main, holdings = holdings, loaded = true))
            withTimeout(20_000) { app.repo.data.first { d -> d.accounts.map { it.id } == listOf(bank.id, wallet.id) } }
        }
        return AppViewModel(app)
    }

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) { content() } }

    private fun shows(text: String) =
        assertTrue("\"$text\" not shown", compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())

    @Test
    fun settlingNeverDefaultsToACryptoAccount() {
        val sale = Txn(id = 1, kind = TxKind.TRANSFER, date = 20_400, amount = 30_000, accountId = wallet.id, toAccountId = bank.id)
        val debt = Debt(id = 1, personId = 1, direction = DebtDirection.OWED_TO_ME, amount = 700, currency = "EUR")
        val data = AppData(accounts = listOf(wallet, bank), transactions = listOf(sale), people = listOf(Person(1, "Anna")), debts = listOf(debt), mainCurrency = "EUR")
        assertEquals(bank.id, settleDefaultAccount(data, debt))
    }

    @Test
    fun refundSheetOffersNoCryptoAccount() {
        val vm = load(emptyList())
        show { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onNodeWithText(app.getString(R.string.more_options)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.refund_row)).performClick()
        compose.waitForIdle()
        shows(app.getString(R.string.extra_refund_to))
        compose.onAllNodesWithText(wallet.name, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun coinsOutsideTheListAreNotDownloaded() {
        val vm = load(listOf(Holding(wallet.id, "DOGE", "100")))
        show { AccountEditScreen(vm, wallet.id) {} }
        shows(app.getString(R.string.crypto_not_in_list))
        compose.onNodeWithText(app.getString(R.string.crypto_update_prices)).performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), requests)
        assertEquals(AppViewModel.PricesResult.NOTHING_TO_UPDATE, runBlocking { vm.priceCoins(listOf(Holding(wallet.id, "DOGE", "100"))) }.second)
    }

    @Test
    fun cryptoEditorAsksForTheEuroRateWhenTheMainCurrencyIsNotEuro() {
        val vm = load(listOf(Holding(wallet.id, "BTC", "1", "60000")), main = "USD")
        show { AccountEditScreen(vm, wallet.id) {} }
        shows("1 ${Money.symbol("USD")} =")
    }

    @Test
    fun downloadedPricesOnAnExistingAccountAreSavedRightAway() {
        val vm = load(listOf(Holding(wallet.id, "BTC", "1")))
        show { AccountEditScreen(vm, wallet.id) {} }
        compose.onNodeWithText(app.getString(R.string.crypto_update_prices)).performClick()
        val saved = runBlocking { withTimeout(20_000) { app.repo.data.first { d -> d.holdings.any { it.priceEur != null } } } }
        assertEquals(CryptoPrices.KRAKEN, saved.holdings.single().priceSource)
    }
}
