package app.wallettracker

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wallettracker.data.AssetAmount
import app.wallettracker.data.CryptoSources
import app.wallettracker.data.PriceSource
import app.wallettracker.data.WalletSource
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Journey 5: add a crypto wallet by its Bitcoin address, see its value in the list, on its screen and in the Home balance, and open its
 * own screen from both (ticket #15).
 * The emulator has no Orbot, so the wallet and price sources are fakes (0.5 BTC at 56,152.80 EUR).
 */
@RunWith(AndroidJUnit4::class)
class AddCryptoWalletTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fakeSources() {
        CryptoSources.walletSource = { WalletSource { listOf(AssetAmount("BTC", "Bitcoin", "0.5")) } }
        CryptoSources.priceSource = PriceSource { mapOf("BTC" to "56152.8") }
    }

    @After fun cleanUp() {
        CryptoSources.walletSource = CryptoSources.defaultWalletSource
        CryptoSources.priceSource = CryptoSources.prices
        Journey(rule).cleanStorage()
    }

    @Test fun addABitcoinWalletAndSeeItsValueOnHome() {
        val j = Journey(rule)
        j.setUp(balance = "1000")
        j.openSettings()
        j.tap("Accounts")
        rule.onNodeWithContentDescription("Add crypto wallet").performClick()
        j.waitFor("Only the address is sent", substring = true)
        rule.onNodeWithTag("wallet_name").performTextInput("Cold storage")
        rule.onNodeWithTag("wallet_address").performTextInput("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4")
        j.tap("Save")
        // Back on the accounts list: the wallet with its value, 0.5 x 56,152.80.
        j.waitFor("Cold storage")
        j.waitFor("28,076.40", substring = true)
        // Tapping it opens the wallet's own screen: its total and the Refresh button.
        openWalletScreen(j)
        j.device.pressBack()
        j.goHome()
        j.waitFor("Cold storage")
        j.waitFor("28,076.40", substring = true)
        // The emulator has no EUR rate: the wallet's EUR value stays out of the Home total, and Home says so.
        j.waitFor("Not counted in the total: no exchange rate yet for EUR", substring = true)
        rule.onNodeWithTag("home_total").assertTextContains("1,000.00", substring = true)
        // The same from Home's accounts card (ticket #15).
        openWalletScreen(j)
    }

    private fun openWalletScreen(j: Journey) {
        j.tap("Cold storage")
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("wallet_screen").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("wallet_total").assertTextContains("28,076.40", substring = true)
        j.waitFor("Refresh")
    }
}
