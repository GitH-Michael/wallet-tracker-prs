package app.wallettracker

import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import app.wallettracker.ui.AppNav
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.AppTheme
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.Holding
import app.wallettracker.data.PriceProvider
import app.wallettracker.data.PriceQuote
import app.wallettracker.data.PriceSource
import app.wallettracker.data.RatesOnline
import app.wallettracker.data.WalletRefresh
import app.wallettracker.data.WalletSource
import app.wallettracker.data.WalletStatus
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.screens.WalletScreen
import app.wallettracker.ui.theme.WalletTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Locale

/** Ticket #15: a crypto wallet's own screen, for each chain, its failures, hidden mode and its edge cases. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
class WalletScreenTest {
    @get:Rule
    val warmUp = ComposeWarmUp()

    @get:Rule
    val compose = createComposeRule()
    private lateinit var app: WalletApp
    private lateinit var vm: AppViewModel
    private var wentBack = false
    private val walletId = 2L

    /** What the fake chain source answers, or throws, on the next refresh. */
    private var fetch: () -> List<AssetAmount> = { emptyList() }
    private var prices = mapOf<String, String>()
    private var priceSourceName: PriceProvider? = null

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.prefs.setOnboarded(true)
        WalletRefresh.lastRun = Long.MAX_VALUE / 2 // no automatic refresh: each test refreshes by tapping
        WalletRefresh.clearResults()
        CryptoSources.walletSource = { WalletSource { fetch() } }
        CryptoSources.priceSource = object : PriceSource {
            override fun pricesEur(symbols: Set<String>) = prices.filterKeys { it in symbols }
            override fun quote(symbols: Set<String>) = PriceQuote(pricesEur(symbols), priceSourceName)
        }
    }

    @After
    fun tearDown() {
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
        WalletRefresh.clearResults()
        WalletRefresh.lastRun = 0
    }

    private fun open(
        chain: Chain, holdings: List<Holding> = emptyList(), archived: Boolean = false, privacy: Boolean = false,
        screen: @Composable () -> Unit = { WalletScreen(vm, walletId, onBack = { wentBack = true }, onEdit = {}) },
    ) {
        val wallet = Account(
            id = walletId, name = "My ${chain.name.lowercase()}", currency = "EUR", color = 0, type = AccountType.CRYPTO_WALLET,
            chain = chain, watchKey = "key", archived = archived,
        )
        runBlocking {
            app.repo.replaceAll(AppData(accounts = listOf(Account(id = 1, name = "Bank", color = 0), wallet), mainCurrency = "EUR", loaded = true))
            if (holdings.isNotEmpty()) app.repo.setHoldings(walletId, holdings)
        }
        vm = AppViewModel(app)
        compose.setContent {
            WalletTheme(AppTheme.LIME, followPhone = false, privacy = privacy) {
                Surface(color = MaterialTheme.colorScheme.background) { screen() }
            }
        }
    }

    private fun tapRefresh(until: () -> Boolean) {
        compose.onNodeWithTag("wallet_refresh").performClick()
        compose.waitUntil(30_000) { shadowOf(Looper.getMainLooper()).idle(); until() }
        compose.waitForIdle()
    }

    private fun top(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    @Test
    fun ethereumWithTokensShowsEachValueAndADashWithoutPrice() {
        fetch = {
            listOf(
                AssetAmount("ETH", "Ether", "1.5"),
                AssetAmount("USDC", "USD Coin", "250.5", "0xA0b8", "USDC"),
                AssetAmount("SPAM", "Free money", "1000000", "0xdead", null),
            )
        }
        prices = mapOf("ETH" to "2000", "USDC" to "0.92")
        open(Chain.ETHEREUM)
        compose.onNodeWithTag("wallet_total").assertTextEquals("–")
        compose.onNodeWithText("Not updated yet").assertExists()
        compose.onNodeWithTag("wallet_empty").assertExists()

        tapRefresh { app.repo.data.value.holdings.size == 3 }
        compose.onNodeWithTag("wallet_total").assertTextEquals("€3,230.46")
        compose.onNodeWithText("Updated just now").assertExists()
        compose.onNodeWithText("€3,000.00").assertExists()
        compose.onNodeWithText("€230.46").assertExists()
        compose.onNodeWithText("1,000,000").assertExists()
        compose.onNodeWithContentDescription("No price").assertExists()
        compose.onNodeWithTag("wallet_empty").assertDoesNotExist()
        compose.onNodeWithTag("wallet_credit").assertDoesNotExist()
        // Highest value first, the unpriced token last.
        assertTrue(top("holding_ETH") < top("holding_USDC"))
        assertTrue(top("holding_USDC") < top("holding_SPAM"))
    }

    @Test
    fun solanaWithAnUnknownTokenAndCoinGeckoCredit() {
        fetch = {
            listOf(
                AssetAmount("SOL", "Solana", "12.345678919"),
                AssetAmount("Abcd…", "AbcdMintAddress", "42", "AbcdMintAddress", null),
            )
        }
        prices = mapOf("SOL" to "150")
        priceSourceName = PriceProvider.COINGECKO
        open(Chain.SOLANA)
        tapRefresh { app.repo.data.value.holdings.size == 2 }
        compose.onNodeWithTag("wallet_total").assertTextEquals("€1,851.85")
        compose.onNodeWithText("12.34567891").assertExists() // 8 decimals, cut, not rounded up
        compose.onNodeWithText("Abcd…").assertExists()
        compose.onNodeWithContentDescription("No price").assertExists()
        compose.onNodeWithText("Prices by CoinGecko").assertExists()
    }

    @Test
    fun torDownKeepsTheValueAndShowsTheBanner() {
        fetch = { listOf(AssetAmount("BTC", "Bitcoin", "0.5")) }
        prices = mapOf("BTC" to "56152.8")
        open(Chain.BITCOIN)
        tapRefresh { app.repo.data.value.holdings.isNotEmpty() }
        compose.onNodeWithTag("wallet_total").assertTextEquals("€28,076.40")
        compose.onNodeWithTag("wallet_error").assertDoesNotExist()

        fetch = { throw RatesOnline.TorUnavailable() }
        tapRefresh { WalletRefresh.results.value[walletId]?.status == WalletStatus.TOR_DOWN }
        compose.onNodeWithTag("wallet_error").assertExists()
        compose.onNodeWithText("Tor doesn't answer: open Orbot, connect, then try again.").assertExists()
        compose.onNodeWithTag("wallet_total").assertTextEquals("€28,076.40")
        compose.onNodeWithText("Updated just now").assertExists()

        // The same failure again: the banner can't change, so a message says the retry failed too.
        compose.onNodeWithTag("wallet_refresh").performClick()
        compose.waitUntil(30_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodes(hasText("Tor doesn't answer: open Orbot, connect, then try again.")).fetchSemanticsNodes().size == 2
        }
    }

    @Test
    fun serverBusyKeepsTheValueAndSaysSo() {
        open(Chain.BITCOIN, listOf(Holding(walletId, "BTC", "Bitcoin", null, "0.5", "56152.8", AppClock.millis() - 12 * 60_000)))
        compose.onNodeWithText("Updated 12 minutes ago").assertExists()
        fetch = { throw IOException("busy") }
        tapRefresh { WalletRefresh.results.value[walletId] != null }
        compose.onNodeWithText("The server is busy. Try again later.").assertExists()
        compose.onNodeWithTag("wallet_total").assertTextEquals("€28,076.40")
        compose.onNodeWithText("Updated 12 minutes ago").assertExists()
    }

    @Test
    fun hiddenModeMasksAmountsAndValues() {
        open(Chain.BITCOIN, listOf(Holding(walletId, "BTC", "Bitcoin", null, "0.5214", "84210.55", AppClock.millis())), privacy = true)
        compose.onNodeWithText("0.5214").assertDoesNotExist()
        compose.onNodeWithText("•.••••").assertExists()
        compose.onNodeWithText("€43,907.38").assertDoesNotExist()
        compose.onNodeWithText("BTC").assertExists()
    }

    @Test
    fun archivedWalletShowsArchivedInsteadOfRefresh() {
        open(Chain.BITCOIN, listOf(Holding(walletId, "BTC", "Bitcoin", null, "0.5", "56152.8", AppClock.millis())), archived = true)
        compose.onNodeWithTag("wallet_refresh").assertDoesNotExist()
        compose.onNodeWithTag("wallet_archived").assertExists()
        compose.onNodeWithTag("wallet_total").assertTextEquals("€28,076.40")
    }

    @Test
    fun deletedWalletGoesBack() {
        open(Chain.BITCOIN)
        runBlocking { app.repo.replaceAll(AppData(accounts = listOf(Account(id = 1, name = "Bank", color = 0)), mainCurrency = "EUR", loaded = true)) }
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); wentBack }
    }

    /** Home's accounts card: a wallet row opens the wallet's screen, not the entries filtered by it. */
    @Test
    fun homeWalletRowOpensTheWalletScreen() {
        open(Chain.BITCOIN, listOf(Holding(walletId, "BTC", "Bitcoin", null, "0.5", "56152.8", AppClock.millis()))) { AppNav(vm) }
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); compose.onAllNodes(hasText("My bitcoin") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("My bitcoin") and hasClickAction()).onFirst().performClick()
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); compose.onAllNodesWithTag("wallet_screen").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("wallet_total").assertTextEquals("€28,076.40")
    }

    @Test
    fun coinAmountsAreCutForDisplay() {
        assertEquals("0.5214", Money.coin("0.52140000", Locale.US))
        assertEquals("1,234,567.12345678", Money.coin("1234567.123456789", Locale.US))
        assertEquals("1.234.567,12345678", Money.coin("1234567.123456789", Locale.ITALY))
        assertEquals("< 0.00000001", Money.coin("0.000000001", Locale.US))
        assertEquals("0", Money.coin("0", Locale.US))
        assertEquals("not a number", Money.coin("not a number", Locale.US))
    }

    /** Ticket #30: after a restart (no refresh result in memory) CoinGecko's saved prices still show its credit. */
    @Test
    fun coinGeckoCreditShowsWithoutARefresh() {
        open(Chain.BITCOIN, listOf(Holding(walletId, "BTC", "Bitcoin", null, "0.5", "56152.8", 7, PriceProvider.COINGECKO)))
        assertTrue(WalletRefresh.results.value.isEmpty())
        compose.onNodeWithTag("wallet_credit").assertExists()
    }

    @Test
    fun krakenPricesShowNoCreditWithoutARefresh() {
        open(Chain.BITCOIN, listOf(Holding(walletId, "BTC", "Bitcoin", null, "0.5", "56152.8", 7, PriceProvider.KRAKEN)))
        compose.onNodeWithTag("wallet_credit").assertDoesNotExist()
    }
}
