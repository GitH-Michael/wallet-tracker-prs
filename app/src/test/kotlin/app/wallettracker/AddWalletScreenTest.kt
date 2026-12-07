package app.wallettracker

import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.AppTheme
import app.wallettracker.data.Chain
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceSource
import app.wallettracker.data.WalletSource
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.screens.AddWalletScreen
import app.wallettracker.ui.theme.WalletTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Ticket #14: the add-wallet screen refuses a bad address and saves a good one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
class AddWalletScreenTest {
    @get:Rule
    val warmUp = ComposeWarmUp()

    @get:Rule
    val compose = createComposeRule()
    private lateinit var app: WalletApp
    private lateinit var vm: AppViewModel
    private var closed = false

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        runBlocking { app.repo.replaceAll(AppData(accounts = listOf(Account(id = 1, name = "Bank", color = 0)), mainCurrency = "EUR")) }
        app.prefs.setOnboarded(true)
        CryptoSources.walletSource = { WalletSource { listOf(AssetAmount("BTC", "Bitcoin", "0.5")) } }
        CryptoSources.priceSource = PriceSource { mapOf("BTC" to "56152.8") }
        vm = AppViewModel(app)
        compose.setContent {
            WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) { AddWalletScreen(vm) { closed = true } }
            }
        }
    }

    @After
    fun tearDown() {
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
    }

    @Test
    fun badAddressIsRefused() {
        compose.onNodeWithTag("wallet_address").performTextReplacement("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNb")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("This is not a valid Bitcoin address").assertExists()
        assertFalse(closed)
        assertEquals(1, app.repo.data.value.accounts.size)
    }

    private val zpub = "zpub6rFR7y4Q2AijBEqTUquhVz398htDFrtymD9xYYfG1m4wAcvPhXNfE3EfH1r1ADqtfSdVCToUG868RvUUkgDKf31mGDtKsAYz2oz2AGutZYs"
    private val keyRefused = "This is not a valid Bitcoin xpub, ypub or zpub (Taproot, testnet and multisig keys are not supported)"

    @Test
    fun badChecksumKeyIsRefused() {
        compose.onNodeWithTag("wallet_address").performTextReplacement(zpub.dropLast(1) + "t")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText(keyRefused).assertExists()
        assertFalse(closed)
    }

    @Test
    fun taprootKeyIsRefused() {
        compose.onNodeWithTag("wallet_address").performTextReplacement("tr($zpub/0/*)")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText(keyRefused).assertExists()
        assertFalse(closed)
        assertEquals(1, app.repo.data.value.accounts.size)
    }

    @Test
    fun goodKeyIsSaved() {
        compose.onNodeWithTag("wallet_address").performTextReplacement(zpub)
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(120_000) { app.repo.data.value.accounts.any { it.isWallet } }
        assertEquals(zpub, app.repo.data.value.accounts.single { it.isWallet }.watchKey)
    }

    @Test
    fun goodAddressIsSavedAndValued() {
        compose.onNodeWithTag("wallet_name").performTextReplacement("Cold")
        compose.onNodeWithTag("wallet_address").performTextReplacement("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(120_000) { app.repo.data.value.accounts.any { it.isWallet } }
        compose.waitUntil(120_000) { shadowOf(Looper.getMainLooper()).idle(); app.repo.data.value.holdings.isNotEmpty() }
        val d = app.repo.data.value
        val w = d.accounts.single { it.isWallet }
        assertEquals("Cold", w.name)
        assertEquals(Chain.BITCOIN, w.chain)
        assertEquals(2_807_640L, d.walletValue(w.id))
    }

    @Test
    fun ethereumAddressIsCheckedAsEthereum() {
        compose.onNodeWithTag("chain_ethereum").performClick()
        compose.onNodeWithTag("wallet_address").performTextReplacement("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("This is not a valid Ethereum address").assertExists()
        assertFalse(closed)
        compose.onNodeWithTag("wallet_address").performTextReplacement("0xde0B295669a9FD93d5F28D9Ec85E40f4cb697BAe")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(120_000) { app.repo.data.value.accounts.any { it.isWallet } }
        val w = app.repo.data.value.accounts.single { it.isWallet }
        assertEquals(Chain.ETHEREUM, w.chain)
        assertEquals("Ethereum", w.name)
        assertEquals("0xde0B295669a9FD93d5F28D9Ec85E40f4cb697BAe", w.watchKey)
    }

    @Test
    fun solanaAddressIsCheckedAsSolana() {
        compose.onNodeWithTag("chain_solana").performClick()
        compose.onNodeWithTag("wallet_address").performTextReplacement("0xde0B295669a9FD93d5F28D9Ec85E40f4cb697BAe")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("This is not a valid Solana address").assertExists()
        assertFalse(closed)
        compose.onNodeWithTag("wallet_address").performTextReplacement("9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(120_000) { app.repo.data.value.accounts.any { it.isWallet } }
        val w = app.repo.data.value.accounts.single { it.isWallet }
        assertEquals(Chain.SOLANA, w.chain)
        assertEquals("Solana", w.name)
        assertEquals("9WzDXwBbmkg8ZTbNMqUxvQRAyrZzDsGYdLVL9zYtAWWM", w.watchKey)
    }
}
