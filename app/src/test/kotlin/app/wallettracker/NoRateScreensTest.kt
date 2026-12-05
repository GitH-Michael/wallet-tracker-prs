package app.wallettracker

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.wallettracker.data.Account
import app.wallettracker.data.AppData
import app.wallettracker.data.AppTheme
import app.wallettracker.data.Debt
import app.wallettracker.data.HomeSection
import app.wallettracker.data.DebtDirection
import app.wallettracker.data.Person
import app.wallettracker.data.Rate
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Calc
import app.wallettracker.ui.TxDetailsContent
import app.wallettracker.ui.TxRow
import app.wallettracker.ui.screens.AccountsCard
import app.wallettracker.ui.screens.DebtsHomeCard
import app.wallettracker.ui.screens.HomeActions
import app.wallettracker.ui.screens.HomeModel
import app.wallettracker.ui.screens.HomePanel
import app.wallettracker.ui.theme.WalletTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Where the user sees it, an amount in a currency with no rate has no "≈" value, and gets one once the rate arrives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
class NoRateScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val eur = Account(id = 1, name = "Bank", currency = "EUR", startBalance = 100_000, color = 0)
    private val brl = Account(id = 2, name = "Conta", currency = "BRL", startBalance = 62_000, color = 0)
    private val brlRate = mapOf("BRL" to Rate("BRL", 6.2))
    private val today = LocalDate.now().toEpochDay()
    private val brlEntry = Txn(id = 1, kind = TxKind.EXPENSE, date = today, amount = 6_200, accountId = 2) // 62 R$ = 10 € at 6.2
    private val anna = Person(id = 1, name = "Anna")
    private val debts = listOf(
        Debt(id = 1, personId = 1, direction = DebtDirection.OWED_TO_ME, amount = 700, currency = "EUR"),
        Debt(id = 2, personId = 1, direction = DebtDirection.OWED_TO_ME, amount = 6_200, currency = "BRL"),
    )

    private fun data(rates: Map<String, Rate>) = AppData(
        accounts = listOf(eur, brl), categories = emptyList(), transactions = listOf(brlEntry), mainCurrency = "EUR", rates = rates,
        people = listOf(anna), debts = debts, loaded = true,
    )

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) { content() } }

    private fun noApprox() = compose.onAllNodes(hasText("≈", substring = true)).assertCountEquals(0)

    @Test
    fun entryRowWithoutRate() {
        show { TxRow(brlEntry, data(emptyMap()), onClick = {}) }
        noApprox()
    }

    @Test
    fun entryRowWithRate() {
        show { TxRow(brlEntry, data(brlRate), onClick = {}) }
        compose.onNodeWithText("≈ €10.00").assertExists()
    }

    @Test
    fun entryDetailsWithoutRate() {
        show { TxDetailsContent(brlEntry, data(emptyMap()), onEdit = {}) }
        noApprox()
    }

    @Test
    fun entryDetailsWithRate() {
        show { TxDetailsContent(brlEntry, data(brlRate), onEdit = {}) }
        compose.onNodeWithText("≈ €10.00").assertExists()
    }

    @Test
    fun homeAccountsCardWithoutRate() {
        val d = data(emptyMap())
        show { AccountsCard(d, Calc.balances(d), privacy = false, onAccount = {}, onManage = {}) }
        noApprox()
    }

    @Test
    fun homeAccountsCardWithRate() {
        val d = data(brlRate)
        show { AccountsCard(d, Calc.balances(d), privacy = false, onAccount = {}, onManage = {}) }
        compose.onNodeWithText("≈ €90.00").assertExists() // 620 R$ - 62 R$ = 558 R$ = 90 €
    }

    @Test
    fun debtsTotalLeavesNoRateDebtOutUntilRateArrives() {
        show { DebtsHomeCard(data(emptyMap()), onOpen = {}) }
        // Owed to me: only the 7 € (the total and the EUR debt's row); the 62 R$ are not counted 1:1 (69 €).
        compose.onAllNodesWithText("€7.00", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithText("€69.00", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun debtsTotalCountsDebtOnceRateArrives() {
        show { DebtsHomeCard(data(brlRate), onOpen = {}) }
        compose.onNodeWithText("€17.00", useUnmergedTree = true).assertExists() // 7 € + 62 R$ / 6.2
    }

    @Test
    fun homeBalanceWithoutRate() {
        show { HomePanel(HomeSection.BALANCE, size = 1, HomeModel(data(emptyMap())), privacy = false, actions = HomeActions()) }
        compose.onAllNodes(hasText("≈ €", substring = true)).assertCountEquals(0) // no converted line for the 558 R$
        compose.onAllNodesWithText("€1,000.00", useUnmergedTree = true).assertCountEquals(2) // the total and the EUR line: 558 R$ not added 1:1
        compose.onAllNodesWithText("€1,558.00", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Not counted in the total: no exchange rate yet for BRL").assertExists()
    }

    @Test
    fun homeBalanceWithRate() {
        show { HomePanel(HomeSection.BALANCE, size = 1, HomeModel(data(brlRate)), privacy = false, actions = HomeActions()) }
        compose.onNodeWithText("≈ €90.00").assertExists() // 558 R$ / 6.2
        compose.onNodeWithText("€1,090.00", useUnmergedTree = true).assertExists()
        compose.onAllNodes(hasText("Not counted in the total", substring = true)).assertCountEquals(0)
    }
}
