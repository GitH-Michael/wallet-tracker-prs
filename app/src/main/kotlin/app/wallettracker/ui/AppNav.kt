package app.wallettracker.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.wallettracker.R
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.TxKind
import app.wallettracker.domain.TxFilter
import app.wallettracker.ui.screens.AccountEditScreen
import app.wallettracker.ui.screens.AccountsScreen
import app.wallettracker.ui.screens.BudgetScreen
import app.wallettracker.ui.screens.CurrenciesScreen
import app.wallettracker.ui.screens.MonthlySummaryScreen
import app.wallettracker.ui.screens.RecurringScreen
import app.wallettracker.ui.screens.SecurityScreen
import app.wallettracker.ui.screens.SettingsNav
import app.wallettracker.ui.screens.CategoriesScreen
import app.wallettracker.ui.screens.CategoryEditScreen
import app.wallettracker.ui.screens.ChartsScreen
import app.wallettracker.ui.screens.EditTransactionScreen
import app.wallettracker.ui.screens.HomeScreen
import app.wallettracker.ui.screens.SettingsScreen
import app.wallettracker.ui.screens.TransactionsScreen

private object Routes {
    const val HOME = "home"
    const val ENTRIES = "entries"
    const val CHARTS = "charts"
    const val EDIT = "edit?id={id}&kind={kind}&linkTo={linkTo}&link={link}&debt={debt}&trip={trip}"
    const val TRIPS = "trips"
    const val TRIP = "trip/{id}"
    const val TRIP_EDIT = "trip_edit?id={id}"
    const val MAP = "map?pin={pin}"
    const val STORE_CITIES = "store_cities"

    fun trip(id: Long) = "trip/$id"
    fun tripEdit(id: Long = 0) = "trip_edit?id=$id"
    fun map(pin: Boolean) = "map?pin=$pin"
    const val DEBTS = "debts"
    const val DEBT_EDIT = "debt?id={id}"
    const val PEOPLE = "people"
    const val HOME_SETTINGS = "home_settings"

    fun debt(id: Long) = "debt?id=$id"
    const val SETTINGS = "settings"
    const val ACCOUNTS = "accounts"
    const val ACCOUNT_EDIT = "account?id={id}"
    const val CATEGORIES = "categories"
    const val CATEGORY_EDIT = "category?id={id}&kind={kind}"
    const val CURRENCIES = "currencies"
    const val RECURRING = "recurring"
    const val BUDGET = "budget"
    const val SECURITY = "security"
    const val SUMMARY = "summary"
    const val IMPORT = "import?check={check}"
    fun import(check: Boolean = false) = "import?check=$check"
    const val INBOX = "inbox"
    const val ENTRY_SETTINGS = "entry_settings"
    const val GOALS = "goals"
    const val GOAL_EDIT = "goal?id={id}"
    const val GUIDE = "guide"

    fun goal(id: Long) = "goal?id=$id"

    fun edit(id: Long = 0, kind: TxKind? = null, linkTo: Long = 0, link: app.wallettracker.data.LinkKind? = null, debt: Long = 0, trip: Long = 0) =
        "edit?id=$id&kind=${kind?.name ?: ""}&linkTo=$linkTo&link=${link?.name ?: ""}&debt=$debt&trip=$trip"
    fun account(id: Long) = "account?id=$id"
    fun category(id: Long, kind: CategoryKind) = "category?id=$id&kind=${kind.name}"
}

private data class Tab(val route: String, val label: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.tab_home, Icons.Rounded.Home),
    Tab(Routes.ENTRIES, R.string.tab_entries, Icons.Rounded.Receipt),
    Tab(Routes.CHARTS, R.string.tab_charts, Icons.Rounded.PieChart),
    // Viaggi was a tab until 6 Dec 2026: now it's in Grafici (the user's choice), its list a page of its own.
)

/** Both are tabs of the bottom bar (no slide between them). */
private fun isTabSwitch(from: String?, to: String?): Boolean {
    val tabs = setOf(Routes.HOME, Routes.ENTRIES, Routes.CHARTS, Routes.SETTINGS)
    return from in tabs && to in tabs
}

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun AppNav(vm: AppViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = tabs.any { it.route == route }
    // Tapping an entry anywhere opens its read-only details; the pencil there opens the editor.
    var detailsId by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var splitId by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    val appData by vm.data.collectAsState()
    detailsId?.let { id ->
        val t = appData.transactions.firstOrNull { it.id == id }
        if (t == null) detailsId = null
        else TxDetailsSheet(
            t, appData, onEdit = { detailsId = null; nav.navigate(Routes.edit(id)) }, onDismiss = { detailsId = null },
            onAddLinked = { k -> detailsId = null; nav.navigate(Routes.edit(linkTo = id, link = k)) },
            onOpen = { other -> detailsId = other },
            onSplit = if (t.kind == TxKind.EXPENSE && t.linkedTo == null) ({ splitId = id; detailsId = null }) else null,
        )
    }
    splitId?.let { id ->
        appData.transactions.firstOrNull { it.id == id }?.let { t ->
            app.wallettracker.ui.screens.SplitDialog(vm, t) { splitId = null }
        } ?: run { splitId = null }
    }

    // Quick tours, one per tab (Home, Entries, Charts): each shown once, the first time the tab opens with the app
    // unlocked (after the setup or an update); replayable from Settings → Guida.
    val tourTargets = androidx.compose.runtime.remember { TourTargets() }
    val tourOn by vm.tourOn.collectAsState()
    val celebration by vm.celebration.collectAsState()
    val locked by vm.locked.collectAsState()
    androidx.compose.runtime.LaunchedEffect(route, appData.loaded, celebration, locked, tourOn) {
        val r = route ?: return@LaunchedEffect
        if (r in Tours.all && appData.loaded && celebration == null && !locked && !vm.tourSeen(r) && tourOn == null) {
            kotlinx.coroutines.delay(700)
            vm.startTour(r)
        }
    }
    val offerCoins by vm.offerCoinsFor.collectAsState()
    offerCoins?.let { id ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.offerCoinsFor.value = null },
            text = { Text(stringResource(R.string.crypto_offer_coins, appData.accountById[id]?.name.orEmpty())) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { vm.offerCoinsFor.value = null; nav.navigate(Routes.account(id)) }) {
                    Text(stringResource(R.string.crypto_open_coins))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { vm.offerCoinsFor.value = null }) { Text(stringResource(R.string.crypto_not_now)) }
            },
        )
    }
    val openGuide: (app.wallettracker.ui.screens.GuideAction) -> Unit = { a ->
        when (a) {
            app.wallettracker.ui.screens.GuideAction.TOUR -> { nav.popBackStack(Routes.HOME, inclusive = false); vm.startTour(Tours.HOME) }
            app.wallettracker.ui.screens.GuideAction.TOUR_ENTRIES -> { nav.openTab(Routes.ENTRIES); vm.startTour(Tours.ENTRIES) }
            app.wallettracker.ui.screens.GuideAction.TOUR_CHARTS -> { nav.openTab(Routes.CHARTS); vm.startTour(Tours.CHARTS) }
            app.wallettracker.ui.screens.GuideAction.TOUR_TRIPS -> { nav.navigate(Routes.TRIPS); vm.startTour(Tours.TRIPS) }
            app.wallettracker.ui.screens.GuideAction.TRIPS -> nav.navigate(Routes.TRIPS)
            app.wallettracker.ui.screens.GuideAction.MAP -> nav.navigate(Routes.map(false))
            app.wallettracker.ui.screens.GuideAction.TOUR_SETTINGS -> {
                if (!nav.popBackStack(Routes.SETTINGS, inclusive = false)) nav.navigate(Routes.SETTINGS)
                vm.startTour(Tours.SETTINGS)
            }
            app.wallettracker.ui.screens.GuideAction.NEW_ENTRY -> nav.navigate(Routes.edit())
            app.wallettracker.ui.screens.GuideAction.NEW_TRANSFER -> nav.navigate(Routes.edit(kind = TxKind.TRANSFER))
            app.wallettracker.ui.screens.GuideAction.ENTRIES -> nav.openTab(Routes.ENTRIES)
            app.wallettracker.ui.screens.GuideAction.CHARTS -> nav.openTab(Routes.CHARTS)
            app.wallettracker.ui.screens.GuideAction.ACCOUNTS -> nav.navigate(Routes.ACCOUNTS)
            app.wallettracker.ui.screens.GuideAction.CURRENCIES -> nav.navigate(Routes.CURRENCIES)
            app.wallettracker.ui.screens.GuideAction.CATEGORIES -> nav.navigate(Routes.CATEGORIES)
            app.wallettracker.ui.screens.GuideAction.ENTRY_SETTINGS -> nav.navigate(Routes.ENTRY_SETTINGS)
            app.wallettracker.ui.screens.GuideAction.BUDGET -> nav.navigate(Routes.BUDGET)
            app.wallettracker.ui.screens.GuideAction.GOALS -> nav.navigate(Routes.GOALS)
            app.wallettracker.ui.screens.GuideAction.RECURRING -> nav.navigate(Routes.RECURRING)
            app.wallettracker.ui.screens.GuideAction.DEBTS -> nav.navigate(Routes.DEBTS)
            app.wallettracker.ui.screens.GuideAction.PEOPLE -> nav.navigate(Routes.PEOPLE)
            app.wallettracker.ui.screens.GuideAction.SUMMARY -> nav.navigate(Routes.SUMMARY)
            app.wallettracker.ui.screens.GuideAction.IMPORT -> nav.navigate(Routes.import())
            app.wallettracker.ui.screens.GuideAction.CHECK_STATEMENT -> nav.navigate(Routes.import(check = true))
            app.wallettracker.ui.screens.GuideAction.INBOX -> nav.navigate(Routes.INBOX)
            app.wallettracker.ui.screens.GuideAction.HOME_EDITOR -> nav.navigate(Routes.HOME_SETTINGS)
            app.wallettracker.ui.screens.GuideAction.SECURITY -> nav.navigate(Routes.SECURITY)
            app.wallettracker.ui.screens.GuideAction.SETTINGS -> if (!nav.popBackStack(Routes.SETTINGS, inclusive = false)) nav.navigate(Routes.SETTINGS)
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalTourTargets provides tourTargets) {
    androidx.compose.foundation.layout.Box {
    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar(Modifier.tourTarget("nav_bar")) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { nav.openTab(tab.route) },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(bottom = if (showBar) pad.calculateBottomPadding() else 0.dp),
            // Between tabs: a soft fade. Into a page: it slides in from the right; back: it slides away.
            enterTransition = {
                if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeIn(tween(220, delayMillis = 40)) + scaleIn(tween(260), initialScale = 0.98f)
                else slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(240))
            },
            exitTransition = {
                if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeOut(tween(120))
                else slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 8 } + fadeOut(tween(220))
            },
            popEnterTransition = {
                if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeIn(tween(220, delayMillis = 40))
                else slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 8 } + fadeIn(tween(240))
            },
            popExitTransition = {
                if (isTabSwitch(initialState.destination.route, targetState.destination.route)) fadeOut(tween(120))
                else slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(200))
            },
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    vm,
                    onAdd = { nav.navigate(Routes.edit()) },
                    onOpenTx = { detailsId = it },
                    onSeeAll = {
                        vm.filter.value = TxFilter()
                        nav.openTab(Routes.ENTRIES)
                    },
                    onAccount = { id ->
                        vm.filter.value = TxFilter(accounts = setOf(id))
                        nav.openTab(Routes.ENTRIES)
                    },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onCurrencies = { nav.navigate(Routes.CURRENCIES) },
                    onBudget = { nav.navigate(Routes.BUDGET) },
                    onRecurring = { nav.navigate(Routes.RECURRING) },
                    onSummary = { nav.navigate(Routes.SUMMARY) },
                    onManageAccounts = { nav.navigate(Routes.ACCOUNTS) },
                    onInbox = { nav.navigate(Routes.INBOX) },
                    onGoals = { nav.navigate(Routes.GOALS) },
                    onDebts = { nav.navigate(Routes.DEBTS) },
                )
            }
            composable(Routes.DEBTS) {
                app.wallettracker.ui.screens.DebtsScreen(
                    vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.debt(it)) },
                    onPeople = { nav.navigate(Routes.PEOPLE) }, onRepay = { nav.navigate(Routes.edit(debt = it)) },
                )
            }
            composable(Routes.DEBT_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { e ->
                app.wallettracker.ui.screens.DebtEditScreen(vm, e.arguments?.getLong("id") ?: 0L, onClose = { nav.popBackStack() })
            }
            composable(Routes.PEOPLE) { app.wallettracker.ui.screens.PeopleScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.HOME_SETTINGS) { app.wallettracker.ui.screens.HomeSettingsScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.ENTRY_SETTINGS) { app.wallettracker.ui.screens.EntrySettingsScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.GOALS) {
                app.wallettracker.ui.screens.GoalsScreen(vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.goal(it)) })
            }
            composable(Routes.GOAL_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { e ->
                app.wallettracker.ui.screens.GoalEditScreen(vm, e.arguments?.getLong("id") ?: 0L, onClose = { nav.popBackStack() })
            }
            composable(Routes.IMPORT, arguments = listOf(navArgument("check") { type = NavType.BoolType; defaultValue = false })) { e ->
                app.wallettracker.ui.screens.ImportScreen(vm, onBack = { nav.popBackStack() }, onOpenInbox = {
                    nav.popBackStack()
                    nav.navigate(Routes.INBOX)
                }, check = e.arguments?.getBoolean("check") ?: false, onOpenTx = { detailsId = it })
            }
            composable(Routes.INBOX) { app.wallettracker.ui.screens.InboxScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.ENTRIES) {
                TransactionsScreen(vm, onAdd = { nav.navigate(Routes.edit()) }, onOpenTx = { detailsId = it })
            }
            composable(Routes.CHARTS) {
                ChartsScreen(vm, onOpenFiltered = { nav.openTab(Routes.ENTRIES) }, onSummary = { nav.navigate(Routes.SUMMARY) }, onOpenMap = { nav.navigate(Routes.map(it)) }, onStoreCities = { nav.navigate(Routes.STORE_CITIES) },
                    onTrips = { nav.navigate(Routes.TRIPS) }, onOpenTrip = { nav.navigate(Routes.trip(it)) }, onNewTrip = { nav.navigate(Routes.tripEdit()) })
            }
            composable(Routes.STORE_CITIES) {
                app.wallettracker.ui.screens.StoreCitiesScreen(vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.MAP, arguments = listOf(navArgument("pin") { type = NavType.BoolType; defaultValue = false })) { e ->
                app.wallettracker.ui.screens.MapScreen(vm, e.arguments?.getBoolean("pin") ?: false, onBack = { nav.popBackStack() }, onOpenFiltered = { nav.openTab(Routes.ENTRIES) })
            }
            composable(Routes.TRIPS) {
                app.wallettracker.ui.screens.TripsScreen(vm, onBack = { nav.popBackStack() }, onNew = { nav.navigate(Routes.tripEdit()) }, onOpen = { nav.navigate(Routes.trip(it)) })
            }
            composable(Routes.TRIP, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { e ->
                val id = e.arguments?.getLong("id") ?: 0L
                app.wallettracker.ui.screens.TripScreen(
                    vm, id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.tripEdit(id)) },
                    onAdd = { nav.navigate(Routes.edit(trip = id)) }, onOpenTx = { detailsId = it },
                )
            }
            composable(Routes.TRIP_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { e ->
                val id = e.arguments?.getLong("id") ?: 0L
                app.wallettracker.ui.screens.TripEditScreen(
                    vm, id, onClose = { nav.popBackStack() },
                    // A new trip opens its page; an edited one goes back to it.
                    onSaved = { saved -> nav.popBackStack(); if (id == 0L) nav.navigate(Routes.trip(saved)) },
                )
            }
            composable(
                Routes.EDIT,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("kind") { type = NavType.StringType; defaultValue = "" },
                    navArgument("linkTo") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("link") { type = NavType.StringType; defaultValue = "" },
                    navArgument("debt") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("trip") { type = NavType.LongType; defaultValue = 0L },
                ),
                enterTransition = { slideInVertically(tween(260)) { it / 4 } + fadeIn(tween(260)) },
                popExitTransition = { slideOutVertically(tween(200)) { it / 4 } + fadeOut(tween(200)) },
            ) { e ->
                val id = e.arguments?.getLong("id") ?: 0L
                val kind = e.arguments?.getString("kind")?.takeIf { it.isNotEmpty() }?.let { TxKind.valueOf(it) }
                val linkTo = e.arguments?.getLong("linkTo")?.takeIf { it > 0 }
                val link = e.arguments?.getString("link")?.takeIf { it.isNotEmpty() }?.let { app.wallettracker.data.LinkKind.valueOf(it) }
                val debt = e.arguments?.getLong("debt")?.takeIf { it > 0 }
                val trip = e.arguments?.getLong("trip")?.takeIf { it > 0 }
                EditTransactionScreen(vm, id, kind, onClose = { nav.popBackStack() }, linkTo = linkTo, linkKind = link, repayDebt = debt, presetTrip = trip)
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    vm,
                    SettingsNav(
                        back = { nav.popBackStack() },
                        accounts = { nav.navigate(Routes.ACCOUNTS) },
                        categories = { nav.navigate(Routes.CATEGORIES) },
                        currencies = { nav.navigate(Routes.CURRENCIES) },
                        recurring = { nav.navigate(Routes.RECURRING) },
                        budget = { nav.navigate(Routes.BUDGET) },
                        security = { nav.navigate(Routes.SECURITY) },
                        summary = { nav.navigate(Routes.SUMMARY) },
                        importStatement = { nav.navigate(Routes.import()) },
                        checkStatement = { nav.navigate(Routes.import(check = true)) },
                        inbox = { nav.navigate(Routes.INBOX) },
                        entrySettings = { nav.navigate(Routes.ENTRY_SETTINGS) },
                        goals = { nav.navigate(Routes.GOALS) },
                        debts = { nav.navigate(Routes.DEBTS) },
                        people = { nav.navigate(Routes.PEOPLE) },
                        homeLayout = { nav.navigate(Routes.HOME_SETTINGS) },
                        guide = { nav.navigate(Routes.GUIDE) },
                        tour = { openGuide(app.wallettracker.ui.screens.GuideAction.TOUR) },
                    ),
                )
            }
            composable(Routes.SUMMARY) {
                MonthlySummaryScreen(vm, onBack = { nav.popBackStack() }, onOpenTx = { detailsId = it })
            }
            composable(Routes.CURRENCIES) { CurrenciesScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.RECURRING) { RecurringScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.BUDGET) { BudgetScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.SECURITY) { SecurityScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.ACCOUNTS) {
                AccountsScreen(vm, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.account(it)) })
            }
            composable(Routes.ACCOUNT_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType; defaultValue = 0L })) { e ->
                AccountEditScreen(vm, e.arguments?.getLong("id") ?: 0L, onClose = { nav.popBackStack() })
            }
            composable(Routes.CATEGORIES) {
                CategoriesScreen(vm, onBack = { nav.popBackStack() }, onEdit = { id, kind -> nav.navigate(Routes.category(id, kind)) })
            }
            composable(
                Routes.CATEGORY_EDIT,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("kind") { type = NavType.StringType; defaultValue = CategoryKind.EXPENSE.name },
                ),
            ) { e ->
                CategoryEditScreen(
                    vm,
                    e.arguments?.getLong("id") ?: 0L,
                    CategoryKind.valueOf(e.arguments?.getString("kind") ?: CategoryKind.EXPENSE.name),
                    onClose = { nav.popBackStack() },
                )
            }
            composable(Routes.GUIDE) { app.wallettracker.ui.screens.GuideScreen(onBack = { nav.popBackStack() }, onAction = openGuide) }
        }
    }
    tourOn?.takeIf { it == route }?.let { id ->
        androidx.compose.runtime.key(id) { TourOverlay(Tours.all.getValue(id), tourTargets) { vm.finishTour() } }
    }
    }
    }
}
