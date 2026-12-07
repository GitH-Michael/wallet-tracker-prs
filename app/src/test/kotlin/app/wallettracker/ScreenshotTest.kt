package app.wallettracker

import app.wallettracker.ui.KeypadHost
import app.wallettracker.ui.screens.ImportScreen
import app.wallettracker.domain.StatementCheck
import androidx.compose.ui.test.onNodeWithTag
import app.wallettracker.ui.MapView
import app.wallettracker.ui.WorldMap
import app.wallettracker.ui.placeCities
import app.wallettracker.ui.rememberWorld
import app.wallettracker.domain.Calc
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.wallettracker.data.Person
import app.wallettracker.data.Debt
import app.wallettracker.data.DebtDirection
import app.wallettracker.data.HomeSection
import app.wallettracker.ui.screens.DebtsScreen
import app.wallettracker.ui.screens.SplitDialog
import app.wallettracker.ui.screens.DebtEditScreen
import app.wallettracker.ui.screens.PeopleScreen
import app.wallettracker.ui.screens.HomeSettingsScreen
import app.wallettracker.data.Platform
import app.wallettracker.data.LinkKind
import app.wallettracker.ui.SubcategoryDialog
import app.wallettracker.ui.rememberNamesState
import app.wallettracker.ui.NameTranslation
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onAllNodesWithText
import app.wallettracker.ui.DoneScreen
import app.wallettracker.ui.Celebration
import app.wallettracker.ui.screens.EntrySettingsScreen
import app.wallettracker.ui.screens.GoalsScreen
import app.wallettracker.ui.screens.GoalEditScreen
import app.wallettracker.data.Goal
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.AppData
import app.wallettracker.data.Budget
import app.wallettracker.data.Frequency
import app.wallettracker.data.Rate
import app.wallettracker.data.Recurring
import app.wallettracker.data.SplitPart
import app.wallettracker.data.AppTheme
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.ui.AppNav
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.BudgetMode
import app.wallettracker.ui.DraftAccount
import app.wallettracker.ui.LockScreen
import app.wallettracker.ui.screens.BudgetScreen
import app.wallettracker.ui.screens.ChartsScreen
import app.wallettracker.ui.screens.CurrenciesScreen
import app.wallettracker.ui.screens.EditTransactionScreen
import app.wallettracker.ui.screens.MonthlySummaryScreen
import androidx.compose.ui.test.hasSetTextAction
import app.wallettracker.ui.screens.OnboardingScreen
import app.wallettracker.ui.screens.RecurringScreen
import app.wallettracker.ui.screens.SettingsNav
import app.wallettracker.data.InboxItem
import app.wallettracker.ui.TxDetailsContent
import app.wallettracker.data.InboxType
import app.wallettracker.ui.screens.SettingsScreen
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.wallettracker.domain.TxFilter
import app.wallettracker.data.statements.BankStatements
import app.wallettracker.data.statements.StatementFile
import app.wallettracker.ui.screens.ColumnsContent
import app.wallettracker.ui.screens.GuideScreen
import app.wallettracker.domain.FEES_ID
import app.wallettracker.ui.screens.FilterContent
import app.wallettracker.ui.screens.DebtPickerList
import app.wallettracker.ui.screens.CategoriesScreen
import app.wallettracker.ui.screens.TransactionsScreen
import app.wallettracker.ui.theme.WalletTheme
import app.wallettracker.ui.theme.neonStyle
import androidx.compose.ui.graphics.Color
import app.wallettracker.data.CatPart
import app.wallettracker.data.Geo
import app.wallettracker.data.Trip
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.ui.screens.MapScreen
import app.wallettracker.ui.screens.StoreCitiesScreen
import app.wallettracker.ui.screens.TripEditScreen
import app.wallettracker.ui.screens.TripScreen
import app.wallettracker.ui.screens.TripsScreen
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Renders the main screens with sample data into app/build/screenshots,
 * so the UI can be reviewed without a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "it-rIT-w400dp-h880dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var app: WalletApp
    private lateinit var vm: AppViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        // The first composition in a cold JVM spends its time in Robolectric's class instrumentation; on a
        // loaded machine that can pass Compose's 60 s idle limit. Give it more room. (GitH-Michael, PR 5.)
        androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(5, java.util.concurrent.TimeUnit.MINUTES)
        androidx.test.espresso.IdlingPolicies.setIdlingResourceTimeout(5, java.util.concurrent.TimeUnit.MINUTES)
        runBlocking { withTimeout(20_000) { app.repo.data.first { it.loaded && it.accounts.isNotEmpty() } } }
    }

    /** Invented sample data; [english] = the same in English (for the screenshots shown on GitHub). */
    private fun withSampleData(english: Boolean = false) {
        fun w(it: String, en: String) = if (english) en else it
        val base = app.repo.data.value
        val cat = { key: String -> base.categories.first { it.key == key }.id }
        val (bank, card, cash) = base.accounts.map { it.id }
        val brl = 100L
        val today = LocalDate.now()
        val t0 = today.toEpochDay()
        var id = 0L
        fun tx(daysAgo: Int, kind: TxKind, amount: Long, category: String? = null, account: Long? = null, note: String = "",
               to: Long? = null, fee: Long = 0, splits: List<SplitPart> = emptyList(), amountIn: Long? = null, place: String = "") =
            Txn(++id, kind, t0 - daysAgo, amount, category?.let(cat), account, to, amountIn, fee, note, 1_000L + id, splits).copy(place = place)

        val txns = listOf(
            tx(0, TxKind.EXPENSE, 1_975, "food", card, w("Pranzo fuori", "Lunch out"), place = "Trattoria da Mario"),
            tx(0, TxKind.EXPENSE, 8_590, "groceries", brl, w("Mercado", "Market"), place = "Café Açúcar"),
            tx(1, TxKind.EXPENSE, 6_420, "groceries", card, w("Supermercato", "Supermarket"), place = "Lidl Centro"),
            tx(1, TxKind.INCOME, 8_000, "side_work", bank, w("Lavoretto", "Side job")),
            tx(2, TxKind.TRANSFER, 10_000, account = bank, to = cash, fee = 200, note = w("Prelievo", "Cash withdrawal")),
            tx(3, TxKind.EXPENSE, 4_500, "leisure", null, w("Concerto", "Concert"), splits = listOf(SplitPart(card, 3_000), SplitPart(cash, 1_500))),
            tx(4, TxKind.EXPENSE, 1_299, "subscriptions", card, w("Musica", "Music")),
            tx(6, TxKind.EXPENSE, 2_380, "food", cash, "Pizzeria", place = "Pizzeria Da Michele"),
            tx(8, TxKind.EXPENSE, 7_990, "clothing", card, w("Scarpe", "Shoes"), place = "Zalando"),
            tx(9, TxKind.TRANSFER, 20_000, account = bank, to = brl, amountIn = 124_000, note = w("Cambio", "Currency exchange")),
            tx(11, TxKind.EXPENSE, 55_000, "rent", bank, w("Affitto", "Rent")),
            tx(12, TxKind.EXPENSE, 4_870, "bills", bank, w("Luce", "Electricity")),
            tx(14, TxKind.INCOME, 140_000, "salary", bank, w("Stipendio", "Salary")),
        ).sortedWith(compareByDescending<Txn> { it.date }.thenByDescending { it.createdAt })
        val accounts = base.accounts.mapIndexed { i, a -> a.copy(currency = "EUR", startBalance = listOf(65_000L, 12_000L, 4_000L)[i], foreignFeePct = if (i == 1) 1.0 else 0.0) } +
            Account(id = brl, name = w("Conto estero", "Travel account"), currency = "BRL", startBalance = 200_000, color = 0xFF43A047.toInt(), sort = 3, type = AccountType.BANK)
        val firstNext = today.plusMonths(1).withDayOfMonth(1).toEpochDay()
        val recurring = listOf(
            Recurring(1, TxKind.EXPENSE, 55_000, cat("rent"), bank, note = w("Affitto", "Rent"), frequency = Frequency.MONTHLY, startDate = firstNext, nextDate = firstNext),
            Recurring(2, TxKind.EXPENSE, 1_299, cat("subscriptions"), card, note = w("Musica", "Music"), frequency = Frequency.MONTHLY, startDate = t0 + 5, nextDate = t0 + 5),
        )
        val budgets = listOf(Budget(null, 90_000), Budget(cat("food"), 6_000), Budget(cat("leisure"), 5_000))
        // Paid through PayPal; and the bank's 1% fee on a card payment, linked to it.
        val platforms = listOf(Platform(1, "PayPal", 0), Platform(2, "Wise", 1))
        val withLinks = txns.map { t -> if (t.note == w("Musica", "Music")) t.copy(viaId = 1) else t } +
            Txn(++id, TxKind.EXPENSE, t0 - 1, 64, null, card, note = "", createdAt = 999L, linkedTo = txns.first { it.note == w("Supermercato", "Supermarket") }.id, link = LinkKind.FEE)
        val data = AppData(
            accounts, base.categories, withLinks.sortedWith(compareByDescending<Txn> { it.date }.thenByDescending { it.createdAt }), mainCurrency = "EUR",
            rates = mapOf("BRL" to Rate("BRL", 6.2, System.currentTimeMillis())),
            budgets = budgets, recurring = recurring, loaded = true, platforms = platforms,
            // Credits and debts: Anna is late with the share, Bruno has until next month, I owe Sofia a dinner.
            people = listOf(
                Person(1, "Anna", phone = "+39 333 000 0000"), Person(2, "Bruno"),
                Person(3, "Sofia", email = "sofia@example.org"),
            ),
            debts = listOf(
                Debt(1, 1, DebtDirection.OWED_TO_ME, 9_000, "BRL", w("Casa vacanze", "Holiday home"), dueDate = t0 - 2),
                Debt(2, 2, DebtDirection.OWED_TO_ME, 9_000, "BRL", w("Casa vacanze", "Holiday home"), dueDate = t0 + 10),
                Debt(3, 3, DebtDirection.I_OWE, 2_500, "EUR", w("Cena da Mario", "Dinner at Mario's")),
            ),
            subcategories = base.subcategories,
        )
        runBlocking { app.repo.replaceAll(data) }
        app.prefs.setOnboarded(true)
        app.prefs.setAllToursSeen(true) // the quick tours have their own screenshots
        vm = AppViewModel(app)
    }

    /** Screenshots in English for the project's page on GitHub (build/screenshots/en/, copied to docs/screenshots/). */
    private fun captureEn(name: String) {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/en/$name.png")
    }

    // A test can set its content only once: later screens are swapped in through this state.
    private val enScreen = androidx.compose.runtime.mutableStateOf<@Composable () -> Unit>({})
    private var enContentSet = false

    private fun shotEn(name: String, content: @Composable () -> Unit) {
        enScreen.value = content
        if (!enContentSet) {
            enContentSet = true
            compose.setContent {
                WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) {
                    Surface(color = MaterialTheme.colorScheme.background) { enScreen.value() }
                }
            }
        }
        captureEn(name)
    }

    @Test
    @Config(qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
    fun docs_en_main() {
        withSampleData(english = true)
        shotEn("home") { AppNav(vm) }
        compose.onNodeWithText("Entries").performClick()
        captureEn("entries")
        compose.onNodeWithText("Charts").performClick()
        captureEn("charts")
    }

    @Test
    @Config(qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
    fun docs_en_screens() {
        withSampleData(english = true)
        shotEn("new-entry") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        shotEn("credits-debts") { DebtsScreen(vm, {}, {}, {}, {}) }
        val d = app.repo.data.value
        shotEn("filters") { FilterContent(d, TxFilter(categories = setOf(d.categories.first { it.key == "food" }.id, FEES_ID), places = setOf("Lidl Centro")), {}, {}, {}) }
        app.prefs.setHomeHidden(setOf(HomeSection.MONTH))
        app.prefs.setHomeSize(HomeSection.BALANCE, 0)
        shotEn("home-editor") { HomeSettingsScreen(vm) {} }
        val csv = "Date,Description,Amount,Balance\n11/20/2026,City Supermarket,-45.90,1204.10\n11/19/2026,November salary,1800.00,1250.00\n11/18/2026,Pharmacy,-8.20,-550.00\n"
        val t = (BankStatements.read("statement.csv", csv.toByteArray()) as StatementFile.Table).table
        shotEn("import-columns") { ColumnsContent(AppViewModel.ColumnsStep(t, t.guess), "EUR", onCancel = {}) {} }
        shotEn("guide") { GuideScreen({}, {}) }
        compose.onNodeWithText("Add an expense or an income").performClick()
        captureEn("guide")
    }

    @Test
    @Config(qualifiers = "en-rUS-w400dp-h880dp-xxhdpi")
    fun docs_en_tour_and_welcome() {
        withSampleData(english = true)
        app.prefs.setAllToursSeen(false)
        shotEn("tour") { AppNav(vm) }
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Next").performClick()
        captureEn("tour")
        app.prefs.setOnboarded(false)
        vm = AppViewModel(app)
        shotEn("welcome") { OnboardingScreen(vm) }
    }

    private fun shot(name: String, theme: AppTheme = AppTheme.LIME, privacy: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            WalletTheme(theme, followPhone = false, privacy = privacy) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        capture(name)
    }

    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    /** The whole screen, sheets and dialogs included (they're windows of their own, which [capture] can't see). */
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    private fun captureScreen(name: String) {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/screenshots/$name.png")
    }

    @Test
    fun home_dark() {
        withSampleData()
        shot("01_home_dark") { AppNav(vm) }
    }

    /** "Da gestire" with items waiting: orange "?" with the count on its outer corner. */
    @Test
    fun home_inbox() = homeWithInbox(12, "16_home_inbox")

    /** "99+" must not reach the gear; spacing stays the same. */
    @Test
    fun home_inbox_many() = homeWithInbox(120, "16_home_inbox_99")

    private fun homeWithInbox(n: Int, name: String) {
        withSampleData()
        runBlocking {
            val d = app.repo.data.value
            app.repo.replaceAll(d.copy(inbox = List(n) { i ->
                InboxItem(
                    id = i + 1L, type = InboxType.IMPORT_LINE, accountId = d.accounts.first().id,
                    date = LocalDate.now().toEpochDay(), amount = -1_000, description = "Test",
                )
            }))
        }
        vm = AppViewModel(app)
        shot(name) { AppNav(vm) }
    }

    /** Read-only details of an entry (the panel's content, without the sheet window). */
    @Test
    fun entry_details() {
        withSampleData()
        val d = app.repo.data.value
        shot("17_entry_details") { TxDetailsContent(d.transactions.first(), d, onEdit = {}) }
    }

    @Test
    fun home_light() {
        withSampleData()
        shot("02_home_minimal", AppTheme.MINIMAL) { AppNav(vm) }
    }

    @Test
    fun home_ember() {
        withSampleData()
        shot("02_home_ember", AppTheme.EMBER) { AppNav(vm) }
    }

    @Test
    fun home_glass() {
        withSampleData()
        shot("02_home_glass", AppTheme.GLASS) { AppNav(vm) }
    }

    @Test
    fun home_neon() {
        withSampleData()
        shot("02_home_neon", AppTheme.NEON) { AppNav(vm) }
    }

    @Test
    fun charts_neon() {
        withSampleData()
        shot("06_charts_neon", AppTheme.NEON) { ChartsScreen(vm, {}) }
    }

    /** A big expense pushes the total below zero: the balance must turn red. */
    @Test
    fun home_negative_balance() {
        withSampleData()
        val before = app.repo.data.value.transactions.size
        val bank = app.repo.data.value.accounts.first().id
        app.repo.saveTxn(Txn(kind = TxKind.EXPENSE, date = LocalDate.now().toEpochDay(), amount = 300_000, accountId = bank, categoryId = app.repo.data.value.categories.first().id, note = "Test"))
        runBlocking { withTimeout(10_000) { app.repo.data.first { it.transactions.size > before } } }
        shot("02_home_negative", AppTheme.EMBER) { AppNav(vm) }
    }

    /** A long amount must stay fully visible and centred. */
    @Test
    fun add_long_amount() {
        withSampleData()
        shot("13_add_long_amount") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("1234567,89")
        capture("13_add_long_amount")
    }

    /** Backup section with a folder chosen: the big "Back up now" button. */
    @Test
    fun settings_backup() {
        withSampleData()
        app.prefs.setBackupUri("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FWallet%20Tracker%2FBackups")
        app.prefs.setLastBackup(System.currentTimeMillis())
        val noop = {}
        shot("15_settings") {
            SettingsScreen(vm, SettingsNav(noop, noop, noop, noop, noop, noop, noop, noop))
        }
        compose.onNodeWithText("Fai il backup ora").performScrollTo()
        capture("14_settings_backup")
    }

    /** Settings → Data → Movimenti: entry size and reminders (on, so the choices show). */
    @Test
    fun entry_settings() {
        withSampleData()
        app.prefs.setRemindersOn(true)
        shot("15b_entry_settings") { EntrySettingsScreen(vm) {} }
    }

    /** Savings goals: one by hand with a deadline, one following an account, one reached. */
    @Test
    fun goals() {
        withGoals()
        shot("18_goals") { GoalsScreen(vm, {}, {}) }
    }

    @Test
    fun goal_edit() {
        withGoals()
        shot("19_goal_edit") { GoalEditScreen(vm, 1, {}) }
    }

    @Test
    fun home_goals() {
        withGoals()
        shot("20_home_goals") { AppNav(vm) }
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("Obiettivi di risparmio"))
        capture("20_home_goals")
    }

    private fun withGoals() {
        withSampleData()
        val d = app.repo.data.value
        val brl = d.accounts.first { it.currency == "BRL" }
        val inSix = LocalDate.now().plusMonths(6).toEpochDay()
        val goals = listOf(
            Goal(1, "Cuffie nuove", 30_000, "EUR", saved = 12_000, deadline = inSix, color = 0xFF8E24AA.toInt(), sort = 0),
            Goal(2, "Viaggio in Brasile", 500_000, "BRL", accountId = brl.id, color = 0xFF43A047.toInt(), sort = 1),
            Goal(3, "Console DJ", 20_000, "EUR", saved = 20_000, color = 0xFFFB8C00.toInt(), sort = 2),
        )
        runBlocking { app.repo.replaceAll(d.copy(goals = goals)) }
        vm = AppViewModel(app)
    }

    @Test
    fun entries() {
        withSampleData()
        shot("03_entries") { TransactionsScreen(vm, {}, {}) }
    }

    @Test
    fun add_expense() {
        withSampleData()
        shot("04_add_expense") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
    }

    @Test
    fun edit_transfer_currency() {
        withSampleData()
        val t = app.repo.data.value.transactions.first { it.amountIn != null }
        shot("05_transfer_currency") { EditTransactionScreen(vm, t.id, null, {}) }
    }

    @Test
    fun charts() {
        withSampleData()
        shot("06_charts") { ChartsScreen(vm, {}) }
    }

    @Test
    fun currencies() {
        withSampleData()
        shot("07_currencies") { CurrenciesScreen(vm, {}) }
    }

    @Test
    fun recurring() {
        withSampleData()
        shot("08_recurring") { RecurringScreen(vm, {}) }
    }

    @Test
    fun budget() {
        withSampleData()
        shot("09_budget") { BudgetScreen(vm, {}) }
    }

    @Test
    fun monthly_summary() {
        withSampleData()
        shot("11_monthly_summary") { MonthlySummaryScreen(vm, {}, {}) }
    }

    @Test
    fun add_expense_suggestions() {
        withSampleData()
        shot("12_add_suggestions") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("Pizz")
        capture("12_add_suggestions")
    }

    /** "Everything is in order" after a restore (final state of the animation). */
    @Test
    fun done_restored() {
        shot("21_done_restored") { DoneScreen(Celebration(restored = true, accounts = 4, entries = 56)) {} }
    }

    /** ...and after the first-launch setup. */
    @Test
    fun done_setup() {
        shot("21_done_setup") { DoneScreen(Celebration(restored = false)) {} }
    }

    /** A frame in the middle of the animation: tick half drawn, ring and dots spreading. */
    @Test
    fun done_animation_frame() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) { DoneScreen(Celebration(restored = false)) {} }
            }
        }
        compose.mainClock.advanceTimeBy(520)
        compose.onRoot().captureRoboImage("build/screenshots/21_done_mid.png")
    }

    /** The store field: stores used before are suggested from the 3rd character typed (the user's rule). */
    @Test
    fun place_suggestions() {
        withSampleData()
        shot("22_place_empty") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onNodeWithText("Negozio").performScrollTo().performTextInput("pi")
        compose.waitForIdle()
        val afterTwo = compose.onAllNodesWithText("Pizzeria Da Michele").fetchSemanticsNodes().size
        compose.onNodeWithText("pi").performTextInput("z")
        compose.waitForIdle()
        capture("22_place_suggestions")
        val afterThree = compose.onAllNodesWithText("Pizzeria Da Michele").fetchSemanticsNodes().size
        org.junit.Assert.assertEquals("nothing after 2 letters", 0, afterTwo)
        org.junit.Assert.assertEquals("suggested from the 3rd letter", 1, afterThree)
    }

    /** New entry opened from a purchase's details to add its fee: linked card, 1% / 1.5% / 2%, "through" chips. */
    @Test
    fun add_fee_linked() {
        withSampleData()
        val parent = app.repo.data.value.transactions.first { it.note == "Scarpe" }.id
        shot("23_add_fee") { EditTransactionScreen(vm, 0, null, {}, linkTo = parent, linkKind = LinkKind.FEE) }
    }

    /** Details of a purchase with its linked fee, and the buttons to add a fee or a refund. */
    @Test
    fun details_with_fee() {
        withSampleData()
        val d = app.repo.data.value
        val parent = d.transactions.first { it.note == "Supermercato" }
        shot("24_details_with_fee") { TxDetailsContent(parent, d, onEdit = {}) }
    }

    /** A name typed in English while the app is in Italian: language recognised, Italian translation shown (editable). */
    @Test
    fun subcategory_translation() {
        withSampleData()
        shot("25_subcategory_translation") {
            val st = rememberNamesState("Drinks in clubs", emptyMap())
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.padding(20.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.material3.Text("Nuova sottocategoria", style = MaterialTheme.typography.headlineSmall)
                androidx.compose.material3.OutlinedTextField(
                    value = "Drinks in clubs", onValueChange = {}, label = { androidx.compose.material3.Text("Nome") },
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                )
                NameTranslation("Drinks in clubs", st)
            }
        }
    }
    /** Credits and debts: the list, the form, the address book, and an entry that repays a debt. */
    @Test
    fun debts_list() {
        withSampleData()
        shot("26_debts") { DebtsScreen(vm, {}, {}, {}, {}) }
    }

    @Test
    fun debt_edit() {
        withSampleData()
        shot("27_debt_edit") { DebtEditScreen(vm, 1, {}) }
    }

    @Test
    fun people() {
        withSampleData()
        shot("28_people") { PeopleScreen(vm, {}) }
    }

    @Test
    fun repay_debt() {
        withSampleData()
        shot("29_repay_debt") { EditTransactionScreen(vm, 0, null, {}, repayDebt = 2) }
        compose.onNodeWithText("Salva").performScrollTo()
        capture("29_repay_debt")
    }

    /** Home with the panels in a custom order (debts first) and one hidden, plus the settings page. */
    @Test
    fun home_custom_order() {
        withSampleData()
        app.prefs.setHomeOrder(listOf(HomeSection.DEBTS) + HomeSection.entries.filter { it != HomeSection.DEBTS })
        app.prefs.setHomeHidden(setOf(HomeSection.MONTH))
        shot("30_home_custom") { AppNav(vm) }
    }

    @Test
    fun home_settings() {
        withSampleData()
        app.prefs.setHomeHidden(setOf(HomeSection.MONTH))
        app.prefs.setHomeSize(HomeSection.BALANCE, 0)
        shot("31_home_settings") { HomeSettingsScreen(vm) {} }
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction())[0].performScrollToNode(androidx.compose.ui.test.hasText("In arrivo"))
        capture("31_home_settings_2")
    }

    /** Home with panels resized: small balance, large accounts, small recent entries. */
    @Test
    fun home_sizes() {
        withSampleData()
        app.prefs.setHomeSize(HomeSection.BALANCE, 0)
        app.prefs.setHomeSize(HomeSection.MONTH, 2)
        app.prefs.setHomeSize(HomeSection.ACCOUNTS, 0)
        shot("40_home_sizes") { AppNav(vm) }
    }

    /** The filters: type chips, then one menu per thing (here two categories and a place chosen). */
    @Test
    fun filters() {
        withSampleData()
        val d = app.repo.data.value
        val f = TxFilter(
            categories = setOf(d.categories.first { it.key == "food" }.id, FEES_ID),
            places = setOf("Lidl Centro"),
        )
        shot("36_filters") { FilterContent(d, f, {}, {}, {}) }
    }

    /** Settings search: "promemoria" finds the reminders inside Dati › Movimenti. */
    @Test
    fun settings_search() {
        withSampleData()
        val nav = SettingsNav({}, {}, {}, {}, {}, {}, {}, {})
        shot("37_settings_search") { SettingsScreen(vm, nav) }
        compose.onNodeWithText("Cerca nelle impostazioni").performTextInput("promemoria")
        capture("37_settings_search")
        compose.onNodeWithText("promemoria").performTextReplacement("commissione")
        capture("37_settings_search_2")
    }

    /** A fee opened from its purchase: amount and note only; category, account and day are locked. */
    @Test
    fun fee_details() {
        withSampleData()
        val d = app.repo.data.value
        val fee = d.transactions.first { it.link == LinkKind.FEE }
        shot("38_fee_details") { TxDetailsContent(fee, d, onEdit = {}) }
    }

    /** Settings → Categorie: the locked "Commissioni" at the end of the expense ones. */
    @Test
    fun categories_locked_fees() {
        withSampleData()
        shot("39_categories") { CategoriesScreen(vm, {}) { _, _ -> } }
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction())[0].performScrollToNode(androidx.compose.ui.test.hasText("Commissioni"))
        capture("39_categories")
    }

    /** Import from any bank: a CSV the app has never seen, with its columns guessed and a live preview. */
    @Test
    fun import_columns() {
        withSampleData()
        val csv = "Data;Descrizione;Importo;Saldo\n20/11/2026;Supermercato Centrale;-45,90;1.204,10\n19/11/2026;Stipendio novembre;1.800,00;1.250,00\n18/11/2026;Farmacia;-8,20;-550,00\n"
        val t = (BankStatements.read("estratto.csv", csv.toByteArray()) as StatementFile.Table).table
        shot("41_import_columns") { ColumnsContent(AppViewModel.ColumnsStep(t, t.guess), "EUR", onCancel = {}) {} }
    }

    /** The quick tour, shown by itself the first time the Home opens: the welcome, then the spotlight on real controls. */
    @Test
    fun quick_tour() {
        withSampleData()
        app.prefs.tourDone = false
        shot("42_tour_1") { AppNav(vm) }
        compose.onNodeWithText("Avanti").performClick()
        capture("42_tour_2")
        compose.onNodeWithText("Avanti").performClick()
        capture("42_tour_3")
        compose.onNodeWithText("Avanti").performClick()
        compose.onNodeWithText("Avanti").performClick()
        capture("42_tour_5")
    }

    /** The tours of the Movimenti and Grafici tabs, each shown the first time the tab opens. */
    @Test
    fun tab_tours() {
        withSampleData()
        app.prefs.setAllToursSeen(false)
        app.prefs.tourDone = true // Home already seen
        shot("44_tour_entries_1") { AppNav(vm) }
        compose.onNodeWithText("Movimenti").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Avanti").performClick()
        capture("44_tour_entries_2")
        compose.onNodeWithText("Avanti").performClick()
        compose.onNodeWithText("Avanti").performClick()
        capture("44_tour_entries_4")
        repeat(3) { compose.onNodeWithText("Avanti").performClick() }
        compose.onNodeWithText("Fine").performClick()
        compose.onNodeWithText("Grafici").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        repeat(3) { compose.onNodeWithText("Avanti").performClick() }
        capture("45_tour_charts_4")
        compose.onNodeWithText("Avanti").performClick()
        capture("45_tour_charts_5")
    }

    /** The Settings tour: the page scrolls by itself to each part. */
    @Test
    fun settings_tour() {
        withSampleData()
        app.prefs.setAllToursSeen(false)
        listOf("home", "entries", "charts").forEach { app.prefs.setTourSeen(it) }
        shot("46_tour_settings_1") { AppNav(vm) }
        compose.onNodeWithContentDescription("Impostazioni").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        capture("46_tour_settings_1")
        compose.onNodeWithText("Avanti").performClick()
        capture("46_tour_settings_2")
        repeat(3) { compose.onNodeWithText("Avanti").performClick() }
        capture("46_tour_settings_5")
        repeat(2) { compose.onNodeWithText("Avanti").performClick() }
        capture("46_tour_settings_7")
    }

    /** Settings → Guida: the topics, one opened, and a search. */
    @Test
    fun guide() {
        shot("43_guide") { GuideScreen({}, {}) }
        compose.onNodeWithText("Aggiungere una spesa o un'entrata").performClick()
        capture("43_guide_topic")
        compose.onNodeWithText("Cosa vuoi fare?").performTextInput("voglio dividere il conto con gli amici")
        capture("43_guide_search")
    }

    /** "Chi ti sta restituendo i soldi?": just name, amount, phone or e-mail. */
    @Test
    fun debt_picker() {
        withSampleData()
        shot("35_debt_picker") { DebtPickerList(app.repo.data.value, TxKind.INCOME) {} }
    }

    /** New income entry: the big "Collega" and "Salda" buttons. */
    @Test
    fun link_buttons() {
        withSampleData()
        shot("34_link_buttons") { EditTransactionScreen(vm, 0, TxKind.INCOME, {}) }
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Salda un credito o un debito").performScrollTo()
        captureScreen("34_link_buttons")
    }

    /** Split a purchase with custom shares: two people picked, equal shares proposed. */
    @Test
    fun split_shares() {
        withSampleData()
        val t = app.repo.data.value.transactions.first { it.note == "Scarpe" }
        shot("32_split") { SplitDialog(vm, t) {} }
        compose.onNodeWithText("Anna").performClick()
        compose.onNodeWithText("Bruno").performClick()
        capture("32_split")
    }

    /**
     * New expense with the card that has a 1% foreign-payment fee (remembered on): "Commissione o rimborso?"
     * starts on the fee, 1% of the amount. Then the refund choice with its fields.
     */
    @Test
    fun fee_or_refund_inline() {
        withSampleData()
        val card = app.repo.data.value.accounts[1].id
        app.prefs.setAbroad(card, true)
        shot("33_fee_inline") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onNodeWithText("Carta").performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("36,50")
        // The card's foreign fee is in use: the "Opzioni aggiuntive" button says so, and its menu has it chosen.
        compose.onNodeWithText("Commissione", substring = true).assertExists()
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Commissione pagata").performScrollTo()
        // 1% of 36,50 (the card's own %): "0,37 € · 1%" on the row.
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("· 1%", substring = true).fetchSemanticsNodes().isNotEmpty())
        captureScreen("33_fee_inline")
        compose.onNodeWithText("Rimborso ricevuto").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Arriva su").performScrollTo()
        captureScreen("33_refund_inline")
    }

    @Test
    fun lock() {
        shot("10_lock") { LockScreen(4, false, { false }, {}) }
    }

    /** Walks through the whole first-launch setup, filling it like a user would, capturing each step. */
    @Test
    fun setup_steps() {
        vm = AppViewModel(app)
        val s = vm.setup
        compose.setContent {
            WalletTheme(AppTheme.LIME, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) { OnboardingScreen(vm) }
            }
        }
        fun next() = compose.onNodeWithText("Avanti").performClick()

        capture("20_setup_01_welcome")
        compose.onNodeWithText("Iniziamo").performClick()
        capture("20_setup_02_theme")
        next()
        capture("20_setup_02b_language")
        next()
        compose.runOnIdle {
            s.hasOtherCurrencies = true
            s.addOtherCurrency("BRL")
            s.rateTexts["BRL"] = "6,20"
        }
        capture("20_setup_03_currency")
        next()
        compose.runOnIdle {
            s.accounts += DraftAccount(s.newTempId(), "Conto estero", "BRL", AccountType.BANK, 0xFF43A047.toInt())
            s.accounts[1].type = AccountType.CREDIT_CARD
        }
        capture("20_setup_04_accounts")
        next()
        compose.runOnIdle {
            s.accounts[0].balance = "1240"
            s.accounts[1].balance = "-85,50"
            s.accounts[2].balance = "60"
            s.accounts[3].balance = "3000"
        }
        capture("20_setup_05_balances")
        next()
        compose.runOnIdle { s.usesPlatforms = true; s.platforms += "PayPal"; s.platforms += "Wise" }
        capture("20_setup_05b_platforms")
        next()
        capture("20_setup_06_categories")
        next()
        compose.runOnIdle {
            val data = app.repo.data.value
            s.hasRecurring = true
            val nextFirst = LocalDate.now().plusMonths(1).withDayOfMonth(1).toEpochDay()
            s.recurring += Recurring(0, TxKind.EXPENSE, 55_000, data.categories.first { it.key == "rent" }.id, s.accounts[0].id, note = "Affitto", startDate = nextFirst)
            s.recurring += Recurring(0, TxKind.INCOME, 140_000, data.categories.first { it.key == "salary" }.id, s.accounts[0].id, note = "Stipendio", startDate = nextFirst + 26)
        }
        capture("20_setup_07_recurring")
        next()
        compose.runOnIdle {
            s.budgetMode = BudgetMode.TOTAL
            s.budgetTotal = "800"
        }
        capture("20_setup_08_budget")
        next()
        compose.runOnIdle { s.wantLock = true }
        capture("20_setup_09_security")
        compose.runOnIdle { s.pin = "1234" }
        next()
        compose.runOnIdle { s.wantBackup = false }
        capture("20_setup_10_backup")
        next()
        capture("20_setup_11_ready")
    }

    // ---------------------------------------------------------------- 2.1: trips, places, bills divided, map, settling

    /** Sample data plus trips, cities (one not in the world list), an online purchase and a club bill divided into categories. */
    private fun withTrips() {
        withSampleData()
        Geo.loadCities(app)
        Geo.world(app)
        val d = app.repo.data.value
        val t0 = LocalDate.now().toEpochDay()
        val cat = { key: String -> d.categories.first { it.key == key }.id }
        val sub = { name: String -> d.subcategories.first { it.name == name }.id }
        val card = d.accounts[1].id
        val trips = listOf(
            Trip(1, "Weekend a Lisbona", t0 - 2, t0 + 1, "Lisboa", "PT", "EUR", budget = 40_000, limits = mapOf(cat("food") to 8_000L, cat("leisure") to 6_000L)),
            Trip(2, "Barcellona", t0 + 20, t0 + 24, "Barcelona", "ES", "EUR", budget = 60_000),
            Trip(3, "Porto", t0 - 60, t0 - 57, "Porto", "PT", "EUR"),
        )
        val txns = d.transactions.map { t ->
            when (t.place) {
                "Trattoria da Mario" -> t.copy(city = "Lisboa", country = "PT", tripId = 1)
                "Lidl Centro" -> t.copy(city = "Lisboa", country = "PT", tripId = 1)
                "Pizzeria Da Michele" -> t.copy(city = "Porto", country = "PT")
                "Zalando" -> t.copy(online = true)
                else -> t
            }
        } + listOf(
            Txn(500, TxKind.EXPENSE, t0 - 1, 10_000, cat("leisure"), card, note = "Serata al club", createdAt = 5_000, place = "Club Lux", city = "Lisboa", country = "PT", tripId = 1,
                subcategoryId = sub("Club / Eventi"),
                parts = listOf(
                    CatPart(cat("leisure"), sub("Club / Eventi"), 5_000),
                    CatPart(cat("food"), sub("Bar"), 3_000),
                    CatPart(cat("food"), sub("Fast Food"), 2_000),
                )),
            Txn(501, TxKind.EXPENSE, t0 - 58, 3_400, cat("food"), card, note = "Cena", createdAt = 5_001, place = "Tasca", city = "Porto", country = "PT", tripId = 3),
            Txn(502, TxKind.EXPENSE, t0 - 20, 1_500, cat("groceries"), card, createdAt = 5_002, place = "Mercearia", city = "Vila Inventata", country = "PT"),
        )
        runBlocking { app.repo.replaceAll(d.copy(trips = trips, transactions = txns.sortedWith(compareByDescending<Txn> { it.date }.thenByDescending { it.createdAt }))) }
        vm = AppViewModel(app)
    }

    /** Several screens in one test: the content is set once, then swapped. */
    private fun swap(name: String, theme: AppTheme = AppTheme.LIME, content: @Composable () -> Unit) {
        enScreen.value = content
        if (!enContentSet) {
            enContentSet = true
            compose.setContent {
                WalletTheme(theme, followPhone = false, privacy = false) { Surface(color = MaterialTheme.colorScheme.background) { enScreen.value() } }
            }
        }
        capture(name)
    }

    /** The map loads its shapes and cities off the main thread: give them a moment before the picture. */
    private fun settleMap() {
        repeat(3) {
            Thread.sleep(400)
            compose.mainClock.advanceTimeBy(500)
            compose.waitForIdle()
        }
    }

    @Test
    fun trips_screens() {
        withTrips()
        swap("30_trips") { TripsScreen(vm, {}, {}, {}) }
        swap("31_trip_summary") { TripScreen(vm, 1, {}, {}, {}, {}) }
        swap("32_trip_entries") { TripScreen(vm, 1, {}, {}, {}, {}, startTab = 1) }
        swap("33_trip_edit") { TripEditScreen(vm, 1, {}, {}) }
        // No Viaggi tab any more (6 Dec 2026): the trips are in Grafici, under the map.
        swap("34_trips_in_charts") { AppNav(vm) }
        compose.onNodeWithText("Grafici").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("Tutti i viaggi"))
        capture("34_trips_in_charts")
        compose.onNodeWithText("Tutti i viaggi").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Weekend a Lisbona").assertExists() // the list of all trips
    }

    @Test
    fun place_fields() {
        withTrips()
        shot("35_add_where") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onNodeWithText("Dove").performScrollTo()
        capture("35_add_where")
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Comprato online").performScrollTo()
        captureScreen("35_add_online")
        compose.onNodeWithText("Fatto").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Città").performTextInput("lis")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onAllNodesWithText("Lisboa")[0].performScrollTo()
        capture("36_city_suggestions")
    }

    @Test
    fun bill_divided() {
        withTrips()
        swap("37_bill_divided") { EditTransactionScreen(vm, 500, null, {}) }
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Aggiungi una parte").performScrollTo()
        captureScreen("37_bill_divided")
        compose.onNodeWithText("Fatto").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        val d = app.repo.data.value
        swap("38_bill_details") { TxDetailsContent(d.txnById.getValue(500), d, onEdit = {}) }
    }

    @Test
    fun spending_map() {
        withTrips()
        vm.chartPeriod.value = Period(PeriodType.ALL)
        shot("39_charts_map") { ChartsScreen(vm, {}) }
        settleMap()
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("Dove hai speso"))
        settleMap()
        capture("39_charts_map")
    }

    @Test
    fun spending_map_full() {
        withTrips()
        vm.chartPeriod.value = Period(PeriodType.ALL)
        shot("40_map") { MapScreen(vm, false, {}, {}) }
        settleMap()
        capture("40_map")
    }

    @Test
    fun spending_map_pin() {
        withTrips()
        vm.chartPeriod.value = Period(PeriodType.ALL)
        shot("41_map_pin", AppTheme.NEON) { MapScreen(vm, true, {}, {}) }
        settleMap()
        capture("41_map_pin")
    }

    /** 2.2: the political map up close — country colours, states and regions, city names, pins (and a group). */
    @Test
    fun map_detail() {
        withTrips()
        Geo.states(app)
        val d = app.repo.data.value
        val placed = placeCities(d, Calc.spendingByCity(d, d.transactions))
        val views = listOf(
            "43_map_world" to MapView(cover = true),
            "44_map_iberia" to MapView(cover = true).apply { focus(40.2, -6.5, 5f) },
            "45_map_italy" to MapView(cover = true).apply { focus(43.2, 11.8, 9f) },
            "46_map_lisbon" to MapView(cover = true).apply { focus(38.9, -9.1, 40f) },
        )
        for ((name, view) in views) {
            swap(name) {
                val layers = rememberWorld()
                WorldMap(layers, placed.spots, view, Modifier.fillMaxSize(), panWithOneFinger = true)
            }
            settleMap()
            capture(name)
        }
    }

    /**
     * The entry form in groups (6 Dec 2026), on a tall screen so each picture shows the whole page: a new expense,
     * the same with "Altre opzioni" open, a new income, a new transfer, and a saved expense of a trip.
     */
    @Test
    @Config(qualifiers = "it-rIT-w400dp-h1900dp-xxhdpi")
    fun entry_form() {
        withTrips()
        val d = app.repo.data.value
        val saved = d.transactions.first { it.place == "Trattoria da Mario" }.id
        swap("50_entry_new") { androidx.compose.runtime.key("new") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) } }
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        captureScreen("51_entry_options")
        compose.onNodeWithText("Fatto").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        swap("52_entry_income") { androidx.compose.runtime.key("income") { EditTransactionScreen(vm, 0, TxKind.INCOME, {}) } }
        swap("53_entry_transfer") { androidx.compose.runtime.key("transfer") { EditTransactionScreen(vm, 0, TxKind.TRANSFER, {}) } }
        swap("54_entry_saved") { androidx.compose.runtime.key("saved") { EditTransactionScreen(vm, saved, null, {}) } }
    }

    /**
     * "Opzioni aggiuntive" rebuilt as one slim list (6 Dec 2026), and each of its small panels: the trips (room for
     * many, "Nuovo viaggio"), the platforms, the fee, the refund, and the purchases to link to (as in Movimenti).
     */
    @Test
    @Config(qualifiers = "it-rIT-w400dp-h1000dp-xxhdpi")
    fun options_menu_panels() {
        withTrips()
        shot("57_menu") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction())[0].performTextInput("36,50")
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        captureScreen("57_menu")
        compose.onNodeWithText("Viaggio").performClick()
        captureScreen("58_trip_list")
        compose.onNodeWithText("Nessun viaggio").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Pagato tramite").performClick()
        captureScreen("59_via_list")
        compose.onNodeWithText("PayPal").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Commissione pagata").performClick()
        captureScreen("60_fee")
        compose.onNodeWithText("OK").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Rimborso ricevuto").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Tutto").performClick()
        captureScreen("61_refund")
        compose.onNodeWithText("OK").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        // The fee and the refund are both kept (each its own row, saved together with the payment).
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("· 1%", substring = true).fetchSemanticsNodes().isNotEmpty())
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("36,50", substring = true).fetchSemanticsNodes().size >= 2)
        captureScreen("57_menu_filled")
        compose.onNodeWithText("Collega a un altro movimento").performScrollTo().performClick()
        captureScreen("62_link_list")
    }

    /**
     * Online purchases (7 Dec 2026): ticking "Comprato online" leaves the country out ("Ovunque") unless one is
     * picked, and it's saved that way; a country picked by hand (an online shop that sells in one country) is kept.
     */
    @Test
    fun online_without_country() {
        withSampleData()
        val d = app.repo.data.value
        // A subscription bought online, saved with no country.
        val sub = Txn(id = 900, kind = TxKind.EXPENSE, date = LocalDate.now().toEpochDay(), amount = 10_000, categoryId = d.categories.first { it.kind.name == "EXPENSE" }.id,
            accountId = d.accounts.first().id, place = "Streaming", online = true, country = "", createdAt = 9_000)
        runBlocking { app.repo.replaceAll(d.copy(transactions = listOf(sub) + d.transactions)) }
        vm = AppViewModel(app)
        // New entry: ticking "Comprato online" turns the country box into "Ovunque".
        swap("63_online_anywhere") { androidx.compose.runtime.key("new") { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) } }
        compose.onNodeWithText("Opzioni aggiuntive").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Comprato online").performScrollTo().performClick()
        compose.onNodeWithText("Fatto").performScrollTo().performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Ovunque").performScrollTo().assertExists()
        capture("63_online_anywhere")
        // The saved one opens as "Ovunque" too (not the last country used, which re-saving would have added).
        swap("64_online_saved") { androidx.compose.runtime.key("saved") { EditTransactionScreen(vm, 900, null, {}) } }
        compose.onNodeWithText("Ovunque").performScrollTo().assertExists()
    }

    /** The entry form in each of the 5 themes: the tiles, and the "Opzioni aggiuntive" button standing out. */
    @Test
    @Config(qualifiers = "it-rIT-w400dp-h1100dp-xxhdpi")
    fun entry_form_themes() {
        withTrips()
        val theme = androidx.compose.runtime.mutableStateOf(AppTheme.LIME)
        compose.setContent {
            WalletTheme(theme.value, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) }
            }
        }
        for (t in AppTheme.entries) {
            theme.value = t
            capture("55_entry_" + t.name.lowercase())
        }
    }

    /** The map in each of the 5 themes: the theme's greys, pins in its colour (the biggest one chosen). */
    @Test
    fun map_themes() {
        withTrips()
        Geo.states(app)
        val d = app.repo.data.value
        val placed = placeCities(d, Calc.spendingByCity(d, d.transactions))
        val chosen = placed.spots.maxByOrNull { it.spend.amount }?.spend?.key
        val theme = androidx.compose.runtime.mutableStateOf(AppTheme.LIME)
        val view = MapView(cover = true).apply { focus(39.9, -8.4, 7f) }
        compose.setContent {
            WalletTheme(theme.value, followPhone = false, privacy = false) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    WorldMap(rememberWorld(), placed.spots, view, Modifier.fillMaxSize(), selected = chosen, panWithOneFinger = true)
                }
            }
        }
        for (t in AppTheme.entries) {
            theme.value = t
            settleMap()
            capture("48_map_" + t.name.lowercase())
        }
    }

    /** The app's own number pad: big digits, one separator, no sums; ✓ closes it with a slide (2.2.0 made it vanish). */
    @Test
    fun number_pad() {
        withSampleData()
        shot("47_keypad") { KeypadHost { EditTransactionScreen(vm, 0, TxKind.EXPENSE, {}) } }
        listOf("+", "−", "00").forEach { compose.onNodeWithTag("key_$it").assertDoesNotExist() }
        for (k in listOf("1", "2", ",", ",", "5", "0", "7")) compose.onNodeWithTag("key_$k").performClick()
        capture("47_keypad")
        // One separator, two decimals at most.
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("12,50", substring = true).fetchSemanticsNodes().isNotEmpty())
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("key_✓").performClick()
        compose.mainClock.advanceTimeBy(80)
        compose.onNodeWithTag("key_1").assertExists() // still sliding down
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag("key_1").assertDoesNotExist()
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("12,50", substring = true).fetchSemanticsNodes().isNotEmpty()) // the field keeps it
        compose.mainClock.autoAdvance = true
    }

    /** 2.2: checking an account against a bank statement (two lines typed by hand, two forgotten). */
    @Test
    fun statement_check() {
        withSampleData()
        val d = app.repo.data.value
        val acc = d.accounts.first()
        val today = LocalDate.now().toEpochDay()
        val fmt = { day: Long -> LocalDate.ofEpochDay(day).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE) }
        val mine = d.transactions.filter { it.accountId == acc.id && it.kind == TxKind.EXPENSE && it.date < today }.take(2)
        val lines = mine.mapIndexed { i, t -> "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>${fmt(t.date)}<TRNAMT>-${java.math.BigDecimal.valueOf(t.amount, 2)}<FITID>M$i<NAME>${t.note.uppercase().ifBlank { "SHOP" }}" } +
            listOf("<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>${fmt(today - 2)}<TRNAMT>-18.40<FITID>X1<NAME>FARMACIA CENTRALE", "<STMTTRN><TRNTYPE>DEBIT<DTPOSTED>${fmt(today - 1)}<TRNAMT>-6.90<FITID>X2<NAME>PANETTERIA")
        val closing = StatementCheck.balanceAt(d, acc.id, today - 1) - 1_840 - 690
        val ofx = "OFXHEADER:100\nDATA:OFXSGML\n<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>EUR\n<BANKACCTFROM><BANKID>0<ACCTID>1</BANKACCTFROM>\n<BANKTRANLIST>\n" +
            lines.joinToString("\n") + "\n</BANKTRANLIST><LEDGERBAL><BALAMT>${java.math.BigDecimal.valueOf(closing, 2)}<DTASOF>${fmt(today - 1)}</LEDGERBAL>\n</STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>\n"
        val f = java.io.File(app.cacheDir, "check.ofx").apply { writeText(ofx) }
        vm.checkingStatement = true
        runBlocking { vm.loadStatement(android.net.Uri.fromFile(f)) }
        vm.importSession.value?.plan?.accountId?.let { if (it != acc.id) vm.setImportAccount(acc.id) }
        shot("48_statement_check") { ImportScreen(vm, {}, {}, check = true) }
    }

    @Test
    fun store_cities() {
        withTrips()
        shot("42_store_cities") { StoreCitiesScreen(vm) {} }
    }
}
