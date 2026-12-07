@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import androidx.compose.animation.togetherWith
import app.wallettracker.ui.theme.BudgetColors
import app.wallettracker.ui.theme.WShape
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Badge
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.Currencies
import app.wallettracker.data.HomeSection
import app.wallettracker.data.TxKind
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.Dates
import app.wallettracker.ui.DonutChart
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.LabeledTotal
import app.wallettracker.ui.LabeledValue
import app.wallettracker.ui.LocalShowMain
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.PaidAmount
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.SectionTitle
import app.wallettracker.ui.Sign
import app.wallettracker.ui.Slice
import app.wallettracker.ui.TxRow
import app.wallettracker.ui.tourTarget
import app.wallettracker.ui.categoryLabel
import app.wallettracker.ui.displayName
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onAdd: () -> Unit,
    onOpenTx: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onAccount: (Long) -> Unit,
    onSettings: () -> Unit,
    onCurrencies: () -> Unit = {},
    onBudget: () -> Unit = {},
    onRecurring: () -> Unit = {},
    onSummary: () -> Unit = {},
    onManageAccounts: () -> Unit = {},
    onInbox: () -> Unit = {},
    onGoals: () -> Unit = {},
    onDebts: () -> Unit = {},
) {
    val homeOrder by vm.homeOrder.collectAsState()
    val homeHidden by vm.homeHidden.collectAsState()
    val homeSizes by vm.homeSizes.collectAsState()
    val data by vm.data.collectAsState()
    val privacy by vm.privacy.collectAsState()
    val model = remember(data) { HomeModel(data) }
    val actions = HomeActions(onOpenTx, onSeeAll, onAccount, onCurrencies, onBudget, onRecurring, onSummary, onManageAccounts, onGoals, onDebts)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
                actions = {
                    // Tinted round buttons in the theme's accent, so they don't look grey and dull.
                    // The eye turns solid while amounts are hidden, so you can tell at a glance.
                    val tinted = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                    // Three equal slots (eye, ?, gear): the spacing never changes, whatever the count shows.
                    // Each slot leaves room on the right for the widest count ("99+").
                    val slot = Modifier.width(61.dp).height(48.dp)
                    // Order: ? · eye · gear (the "?" first, not between the other two).
                    // "Da gestire": a "?" that is grey and dimmed when there's nothing to check, orange (with the count) when there is.
                    // When it's grey, tapping only says there's nothing to handle.
                    val waiting = data.inboxOpen.size
                    val orange = Color(0xFFFF8C00)
                    val ctx = LocalContext.current
                    val nothing = stringResource(R.string.inbox_nothing_toast)
                    Box(slot.tourTarget("btn_inbox")) {
                        FilledTonalIconButton(
                            onClick = { if (waiting > 0) onInbox() else android.widget.Toast.makeText(ctx, nothing, android.widget.Toast.LENGTH_SHORT).show() },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (waiting > 0) orange.copy(alpha = 0.22f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                contentColor = if (waiting > 0) orange else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier.align(Alignment.CenterStart),
                        ) {
                            Icon(Icons.Rounded.QuestionMark, contentDescription = stringResource(R.string.inbox_title))
                        }
                        // The count starts on the circle's upper-right edge (attached, not over the "?") and grows to the right,
                        // inside this slot, so even "99+" never reaches the gear.
                        if (waiting > 0) {
                            Badge(
                                containerColor = orange, contentColor = Color.Black,
                                modifier = Modifier.align(Alignment.TopStart).offset(x = 31.dp, y = 3.dp),
                            ) { Text(if (waiting > 99) "99+" else waiting.toString(), fontWeight = FontWeight.Bold) }
                        }
                    }
                    Box(slot.tourTarget("btn_hide")) { HideButton(Modifier.align(Alignment.CenterStart)) }
                    Box(slot.padding(end = 4.dp).tourTarget("btn_settings")) {
                        FilledTonalIconButton(onClick = onSettings, colors = tinted, modifier = Modifier.align(Alignment.CenterStart)) {
                            Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, shape = WShape.card, modifier = Modifier.tourTarget("fab_add")) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_entry))
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Panels in the user's order and size, without the hidden ones (Settings → Home).
            homeOrder.filter { it !in homeHidden && model.hasContent(it) }.forEachIndexed { i, section ->
                item(key = section.name) {
                    HomePanel(section, homeSizes[section] ?: 1, model, privacy, actions, Modifier.animateItem().then(if (i == 0) Modifier.tourTarget("panel_first") else Modifier))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- the panels (shared by Home and its editor)

/** What Home needs from the data, worked out once per change. */
class HomeModel(val data: AppData) {
    val balances: Map<Long, Long> = Calc.balances(data)
    val totals: Map<String, Long> = Calc.totals(data, balances)
    val totalMain: Long = Calc.totalInMain(data, balances)
    private val monthTxns = Period(PeriodType.MONTH).let { p -> data.transactions.filter { p.contains(it.date) } }
    val thisMonth: Calc.InOut = Calc.inOut(data, monthTxns)
    /** This month as paid, per currency: income, spending and net. */
    val monthIncome: Map<String, Long> = app.wallettracker.ui.perCurrency(monthTxns, { data.currencyOf(it) }) { Calc.income(it) }.filterValues { it != 0L }
    val monthSpent: Map<String, Long> = app.wallettracker.ui.perCurrency(monthTxns, { data.currencyOf(it) }) { Calc.spending(it) }.filterValues { it != 0L }
    val monthNet: Map<String, Long> = (monthIncome.keys + monthSpent.keys).associateWith { (monthIncome[it] ?: 0L) - (monthSpent[it] ?: 0L) }.filterValues { it != 0L }
    val monthTop: List<Pair<Long, Long>> = Calc.spendingByCategory(data, Period(PeriodType.MONTH)).take(3)
    val budgets: List<Calc.BudgetUse> = Calc.budgetUse(data)

    /** Recurring entries due soon: more of them, further ahead, for a bigger panel. */
    fun upcoming(size: Int): List<app.wallettracker.data.Recurring> {
        val days = if (size == 2) 31L else 14L
        val limit = LocalDate.now().plusDays(days).toEpochDay()
        return data.recurring.filter { it.active && it.nextDate <= limit }.sortedBy { it.nextDate }.take(listOf(1, 3, 6)[size])
    }

    /** Panels with nothing to show stay off Home (the editor shows them with a hint). */
    fun hasContent(s: HomeSection): Boolean = when (s) {
        HomeSection.BUDGET -> budgets.isNotEmpty()
        HomeSection.GOALS -> data.goals.isNotEmpty()
        HomeSection.UPCOMING -> upcoming(2).isNotEmpty()
        else -> true
    }
}

/** Where the panels lead when tapped (nothing in the editor). */
class HomeActions(
    val onOpenTx: (Long) -> Unit = {}, val onSeeAll: () -> Unit = {}, val onAccount: (Long) -> Unit = {},
    val onCurrencies: () -> Unit = {}, val onBudget: () -> Unit = {}, val onRecurring: () -> Unit = {}, val onSummary: () -> Unit = {},
    val onManageAccounts: () -> Unit = {}, val onGoals: () -> Unit = {}, val onDebts: () -> Unit = {},
)

/**
 * One Home panel at its size: 0 small (just the essentials), 1 normal, 2 large (more rows, more detail).
 * [editing]: in the editor, an empty panel shows a hint instead of disappearing.
 */
@Composable
fun HomePanel(section: HomeSection, size: Int, model: HomeModel, privacy: Boolean, actions: HomeActions, modifier: Modifier = Modifier, editing: Boolean = false) {
    val data = model.data
    val currency = data.mainCurrency
    Box(modifier) {
        when (section) {
            HomeSection.BALANCE -> SectionCard {
                val multi = model.totals.keys.any { it != currency }
                Text(stringResource(R.string.total_balance), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Green when positive, red when negative, in every theme (not the theme's accent).
                    val balanceColor = if (model.totalMain >= 0) LocalExtraColors.current.income else LocalExtraColors.current.expense
                    if (multi) Text("≈ ", style = MaterialTheme.typography.headlineMedium, color = balanceColor)
                    // A new total rolls in (up when it grew, down when it shrank).
                    androidx.compose.animation.AnimatedContent(
                        targetState = model.totalMain,
                        transitionSpec = {
                            val up = targetState > initialState
                            (androidx.compose.animation.slideInVertically(tween(320)) { h -> if (up) h / 2 else -h / 2 } + androidx.compose.animation.fadeIn(tween(320))) togetherWith
                                (androidx.compose.animation.slideOutVertically(tween(260)) { h -> if (up) -h / 2 else h / 2 } + androidx.compose.animation.fadeOut(tween(200)))
                        },
                        label = "total",
                    ) { total ->
                        MoneyText(
                            total, currency,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = listOf(28.sp, 38.sp, 48.sp)[size]),
                            color = balanceColor, fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (multi && size > 0) {
                    Spacer(Modifier.height(8.dp))
                    // How the total is made up: each currency's own amount and its value in the main currency.
                    model.totals.entries.sortedByDescending { it.key == currency }.forEach { (cur, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Currencies.flag(cur), fontSize = 16.sp)
                            Spacer(Modifier.width(8.dp))
                            MoneyText(v, cur, Modifier.weight(1f), style = if (size == 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                            val inMain = data.fx.toMainOrNull(v, cur)
                            if (cur != currency && LocalShowMain.current && inMain != null) {
                                Text(
                                    "≈ " + formatMoney(inMain, currency, LocalPrivacy.current),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (data.missingRates.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.clip(WShape.small).clickable(onClick = actions.onCurrencies).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.missing_rates, data.missingRates.joinToString(", ")), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            HomeSection.MONTH -> {
                val extra = LocalExtraColors.current
                val m = model.thisMonth
                SectionCard(onClick = actions.onSummary) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle(stringResource(R.string.this_month), Modifier.weight(1f))
                        if (size == 0) {
                            MoneyText(m.net, currency, color = if (m.net >= 0) extra.income else extra.expense, sign = if (m.net > 0) Sign.PLUS else Sign.NONE, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text(stringResource(R.string.see_summary), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (size > 0) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth()) {
                            // As paid: one currency big (the main one small below); mixed: the main total, each currency below.
                            LabeledTotal(stringResource(R.string.income), model.monthIncome, data, extra.income, Modifier.weight(1f))
                            LabeledTotal(stringResource(R.string.spent), model.monthSpent, data, extra.expense, Modifier.weight(1f))
                            LabeledTotal(stringResource(R.string.net), model.monthNet, data, if (m.net >= 0) extra.income else extra.expense, Modifier.weight(1f), sign = if (m.net > 0) Sign.PLUS else Sign.NONE)
                        }
                    }
                    // Large: where most of the money went this month.
                    if (size == 2 && model.monthTop.isNotEmpty()) {
                        val ctx = LocalContext.current
                        Spacer(Modifier.height(14.dp))
                        Text(stringResource(R.string.month_top), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        model.monthTop.forEach { (id, v) ->
                            val c = data.categoryById[id]
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(CategoryIcons.get(c?.icon), Color(c?.color ?: 0xFF9E9E9E.toInt()), size = 26.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(categoryLabel(ctx, data, id), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                MoneyText(v, currency, color = extra.expense, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            HomeSection.BUDGET -> if (model.budgets.isNotEmpty()) BudgetCard(data, model.budgets, actions.onBudget, size)
                else if (editing) EmptyPanel(R.string.budget, R.string.home_empty_budget)
            HomeSection.GOALS -> if (data.goals.isNotEmpty()) GoalsHomeCard(data, model.balances, actions.onGoals, max = listOf(1, 4, 99)[size])
                else if (editing) EmptyPanel(R.string.goals, R.string.home_empty_goals)
            HomeSection.DEBTS -> DebtsHomeCard(data, actions.onDebts, maxRows = listOf(0, 4, 99)[size])
            HomeSection.ACCOUNTS -> AccountsCard(data, model.balances, privacy, actions.onAccount, actions.onManageAccounts, size)
            HomeSection.UPCOMING -> {
                val list = model.upcoming(size)
                if (list.isNotEmpty()) UpcomingCard(data, list, actions.onRecurring)
                else if (editing) EmptyPanel(R.string.upcoming, R.string.home_empty_upcoming)
            }
            HomeSection.RECENT -> Column {
                val recent = data.transactions.take(listOf(3, 6, 12)[size])
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(stringResource(R.string.recent_entries), Modifier.weight(1f).padding(start = 4.dp))
                    if (data.transactions.isNotEmpty()) TextButton(onClick = actions.onSeeAll) { Text(stringResource(R.string.see_all)) }
                }
                if (data.loaded && recent.isEmpty()) EmptyState(Icons.Rounded.Receipt, stringResource(R.string.empty_home))
                // Recent entries: a clear line between them.
                recent.forEachIndexed { i, t ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 8.dp).padding(bottom = 10.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    TxRow(t, data, onClick = { actions.onOpenTx(t.id) })
                }
            }
        }
    }
}

/** In the editor: a panel that has nothing to show yet, with when it will appear. */
@Composable
private fun EmptyPanel(title: Int, hint: Int) {
    SectionCard {
        SectionTitle(stringResource(title))
        Spacer(Modifier.height(6.dp))
        Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun AccountsCard(data: AppData, balances: Map<Long, Long>, privacy: Boolean, onAccount: (Long) -> Unit, onManage: () -> Unit, size: Int = 1) {
    val accounts = data.activeAccounts
    SectionCard(Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.accounts), Modifier.weight(1f))
            // Opens the accounts list: names, starting balances, "correct balance".
            Text(
                stringResource(R.string.edit_link), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onManage).padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(if (size == 0) 6.dp else 16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Small: just the list. Normal/large: the donut too (bigger when large).
            if (size > 0) {
                val donut = if (size == 2) 140.dp else 104.dp
                // Slices use values in the main currency so accounts in different currencies compare fairly.
                val slices = accounts.mapNotNull { a ->
                    val b = data.fx.toMain(balances[a.id] ?: 0L, a.currency)
                    if (b > 0) Slice(b.toFloat(), Color(a.color)) else null
                }
                Box(Modifier.size(donut), contentAlignment = Alignment.Center) {
                    if (privacy) {
                        DonutChart(emptyList(), Modifier.size(donut), thickness = 16.dp) {
                            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.outline)
                        }
                    } else {
                        DonutChart(slices, Modifier.size(donut), thickness = if (size == 2) 20.dp else 16.dp)
                    }
                }
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                accounts.forEach { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(WShape.small)
                            .clickable { onAccount(a.id) }
                            .padding(horizontal = 8.dp, vertical = if (size == 0) 5.dp else 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ColorDot(Color(a.color))
                        Spacer(Modifier.width(10.dp))
                        Text(a.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            MoneyText(balances[a.id] ?: 0L, a.currency, fontWeight = FontWeight.Medium)
                            val inMain = data.fx.toMainOrNull(balances[a.id] ?: 0L, a.currency)
                            if (a.currency != data.mainCurrency && size > 0 && LocalShowMain.current && inMain != null) {
                                Text(
                                    "≈ " + formatMoney(inMain, data.mainCurrency, LocalPrivacy.current),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Monthly budget: the overall one first, then the categories closest to their limit (all of them when large). */
@Composable
private fun BudgetCard(data: AppData, budgets: List<Calc.BudgetUse>, onClick: () -> Unit, size: Int = 1) {
    val ctx = LocalContext.current
    val shown = when (size) {
        0 -> budgets.take(1)
        1 -> budgets.take(1) + budgets.drop(1).filter { it.budget.categoryId != null }.sortedByDescending { it.ratio }.take(3)
        else -> budgets.take(1) + budgets.drop(1).sortedByDescending { it.ratio }
    }
    SectionCard(onClick = onClick) {
        SectionTitle(stringResource(R.string.budget_this_month))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            shown.distinct().forEach { u ->
                val cat = u.budget.categoryId?.let { data.categoryById[it] }
                val label = cat?.displayName(ctx) ?: stringResource(R.string.budget_total)
                val progress by animateFloatAsState(u.ratio.coerceIn(0f, 1f), tween(800), label = "budget")
                // Same green / orange / red in every theme.
                val color = BudgetColors.of(u.ratio)
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (cat != null) {
                            IconBadge(CategoryIcons.get(cat.icon), Color(cat.color), size = 24.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${formatMoney(u.spent, data.mainCurrency, LocalPrivacy.current)} / ${formatMoney(u.budget.amount, data.mainCurrency, LocalPrivacy.current)}",
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (u.left >= 0) stringResource(R.string.budget_left, formatMoney(u.left, data.mainCurrency, LocalPrivacy.current))
                        else stringResource(R.string.budget_over, formatMoney(-u.left, data.mainCurrency, LocalPrivacy.current)),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (u.left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else BudgetColors.over,
                    )
                }
            }
        }
    }
}

/** Recurring entries due soon. */
@Composable
private fun UpcomingCard(data: AppData, list: List<app.wallettracker.data.Recurring>, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val extra = LocalExtraColors.current
    SectionCard(onClick = onClick) {
        SectionTitle(stringResource(R.string.upcoming))
        Spacer(Modifier.height(8.dp))
        list.forEach { r ->
            val cat = r.categoryId?.let { data.categoryById[it] }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (r.kind == TxKind.TRANSFER) IconBadge(Icons.Rounded.SwapHoriz, extra.transfer, size = 32.dp)
                else IconBadge(CategoryIcons.get(cat?.icon), Color(cat?.color ?: 0xFF9E9E9E.toInt()), size = 32.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.note.ifBlank { cat?.displayName(ctx) ?: stringResource(R.string.kind_transfer) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Dates.dayHeader(ctx, r.nextDate), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                PaidAmount(
                    r.amount, data.accountById[r.accountId]?.currency ?: data.mainCurrency, data,
                    color = if (r.kind == TxKind.INCOME) extra.income else if (r.kind == TxKind.EXPENSE) extra.expense else MaterialTheme.colorScheme.onSurface,
                    sign = if (r.kind == TxKind.INCOME) Sign.PLUS else if (r.kind == TxKind.EXPENSE) Sign.MINUS else Sign.NONE,
                    style = MaterialTheme.typography.bodyLarge, fontWeight = null,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- the editor (Settings → Home)

fun homeSectionName(s: HomeSection): Int = when (s) {
    HomeSection.BALANCE -> R.string.total_balance
    HomeSection.MONTH -> R.string.this_month
    HomeSection.BUDGET -> R.string.budget
    HomeSection.GOALS -> R.string.goals
    HomeSection.DEBTS -> R.string.debts_title
    HomeSection.ACCOUNTS -> R.string.accounts
    HomeSection.UPCOMING -> R.string.upcoming
    HomeSection.RECENT -> R.string.recent_entries
}

/**
 * "Pannelli della Home": the Home itself, as it will look, edited in place. Hold a panel (or grab ≡) and drag it
 * to move it; − / + or dragging the bar under it changes its size; the eye hides it (it stays here, dimmed,
 * so it can come back). Every change is saved at once and Home follows.
 */
@Composable
fun HomeSettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val savedOrder by vm.homeOrder.collectAsState()
    val hidden by vm.homeHidden.collectAsState()
    val sizes by vm.homeSizes.collectAsState()
    val data by vm.data.collectAsState()
    val privacy by vm.privacy.collectAsState()
    val model = remember(data) { HomeModel(data) }
    val order = remember { savedOrder.toMutableStateList() }
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val dnd = rememberDragDropState(listState) { from, to ->
        order.add(to, order.removeAt(from))
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    // "Ripristina" (or a change made elsewhere) while not dragging: follow the saved order.
    LaunchedEffect(savedOrder) { if (dnd.draggingIndex == null && savedOrder != order.toList()) { order.clear(); order.addAll(savedOrder) } }
    val save = { vm.setHomeOrder(order.toList()) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.home_layout)) },
                actions = {
                    HideButton()
                    TextButton(onClick = { vm.resetHome() }, modifier = Modifier.padding(end = 4.dp)) { Text(stringResource(R.string.home_reset_short)) }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Text(
                stringResource(R.string.home_editor_hint),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(WShape.card).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)).padding(12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(order, key = { _, s -> s.name }) { i, s ->
                    val dragging = dnd.draggingIndex == i
                    val settling = dnd.previousIndexOfDraggedItem == i
                    val lift by animateFloatAsState(if (dragging) 1f else 0f, tween(150), label = "lift")
                    val isHidden = s in hidden
                    val size = sizes[s] ?: 1
                    Column(
                        when {
                            dragging -> Modifier.zIndex(1f).graphicsLayer { translationY = dnd.draggingItemOffset; scaleX = 1f + 0.02f * lift; scaleY = 1f + 0.02f * lift; shadowElevation = 24f * lift }
                            settling -> Modifier.zIndex(1f).graphicsLayer { translationY = dnd.previousItemOffset.value }
                            else -> Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                        },
                    ) {
                        // Toolbar: grab handle, name, size, show/hide.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(44.dp).pointerInput(s) {
                                    detectDragGestures(
                                        onDragStart = { dnd.onDragStart(s.name) },
                                        onDrag = { change, amount -> change.consume(); dnd.onDrag(amount.y) },
                                        onDragEnd = { dnd.onDragInterrupted(); save() },
                                        onDragCancel = { dnd.onDragInterrupted(); save() },
                                    )
                                },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.DragIndicator, stringResource(R.string.home_move), tint = MaterialTheme.colorScheme.primary) }
                            Text(
                                stringResource(homeSectionName(s)), Modifier.weight(1f).alpha(if (isHidden) 0.5f else 1f),
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            SizeStepper(size) { vm.setHomeSize(s, it) }
                            IconButton(onClick = { vm.setHomeHidden(if (isHidden) hidden - s else hidden + s) }) {
                                Icon(
                                    if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    stringResource(if (isHidden) R.string.home_show else R.string.home_hide),
                                    tint = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        // The panel itself, exactly as on Home (taps do nothing here; hold to drag).
                        Box(Modifier.alpha(if (isHidden) 0.35f else 1f)) {
                            HomePanel(s, size, model, privacy, HomeActions(), editing = true)
                            Box(
                                Modifier.matchParentSize()
                                    .border(BorderStroke(if (dragging) 2.dp else 1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (dragging) 0.9f else 0.35f)), WShape.card)
                                    .pointerInput(s) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { dnd.onDragStart(s.name); haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                                            onDrag = { change, amount -> change.consume(); dnd.onDrag(amount.y) },
                                            onDragEnd = { dnd.onDragInterrupted(); save() },
                                            onDragCancel = { dnd.onDragInterrupted(); save() },
                                        )
                                    },
                            )
                            if (isHidden) {
                                Text(
                                    stringResource(R.string.home_hidden_label),
                                    Modifier.align(Alignment.Center).clip(WShape.pill).background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 14.dp, vertical = 6.dp),
                                    color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        // Drag this bar down to make the panel bigger, up to make it smaller.
                        ResizeGrip(size) { vm.setHomeSize(s, it) }
                    }
                }
            }
        }
    }
}

/** − ●●○ +: the panel's size (small, normal, large). */
@Composable
private fun SizeStepper(size: Int, onChange: (Int) -> Unit) {
    Surface(shape = WShape.pill, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(size - 1) }, enabled = size > 0, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Remove, stringResource(R.string.home_smaller), Modifier.size(18.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(3) { k ->
                    Box(Modifier.size(width = 7.dp, height = 7.dp + 3.dp * k).clip(RoundedCornerShape(2.dp)).background(if (k <= size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                }
            }
            IconButton(onClick = { onChange(size + 1) }, enabled = size < 2, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Add, stringResource(R.string.home_bigger), Modifier.size(18.dp))
            }
        }
    }
}

/** A handle under the panel: drag down = bigger, drag up = smaller (snaps one step at a time, with a tick). */
@Composable
private fun ResizeGrip(size: Int, onChange: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val step = with(LocalDensity.current) { 44.dp.toPx() }
    val latest by androidx.compose.runtime.rememberUpdatedState(size)
    Box(
        Modifier.fillMaxWidth().height(26.dp).pointerInput(Unit) {
            var acc = 0f
            var current = latest
            detectVerticalDragGestures(
                onDragStart = { acc = 0f; current = latest },
                onVerticalDrag = { change, dy ->
                    change.consume()
                    acc += dy
                    if (acc > step && current < 2) { acc = 0f; current += 1; onChange(current); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    if (acc < -step && current > 0) { acc = 0f; current -= 1; onChange(current); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                },
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 44.dp, height = 5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)))
    }
}

// ---------------------------------------------------------------- drag to reorder (in a lazy list)

@Composable
private fun rememberDragDropState(listState: LazyListState, onMove: (Int, Int) -> Unit): DragDropState {
    val scope = rememberCoroutineScope()
    val state = remember(listState) { DragDropState(listState, scope, onMove) }
    // Near the top/bottom edge while dragging: the list scrolls by itself.
    LaunchedEffect(state) {
        while (true) {
            val diff = state.scrollChannel.receive()
            listState.scrollBy(diff)
        }
    }
    return state
}

/** The panel being dragged follows the finger; passing over another one swaps them (the others glide aside). */
private class DragDropState(private val state: LazyListState, private val scope: CoroutineScope, private val onMove: (Int, Int) -> Unit) {
    var draggingIndex by mutableStateOf<Int?>(null)
        private set
    val scrollChannel = Channel<Float>(Channel.CONFLATED)
    private var delta by mutableFloatStateOf(0f)
    private var initialOffset by mutableIntStateOf(0)
    private val draggingInfo: LazyListItemInfo? get() = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == draggingIndex }
    val draggingItemOffset: Float get() = draggingInfo?.let { initialOffset + delta - it.offset } ?: 0f
    var previousIndexOfDraggedItem by mutableStateOf<Int?>(null)
        private set
    val previousItemOffset = Animatable(0f)

    fun onDragStart(key: Any) {
        state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let {
            draggingIndex = it.index
            initialOffset = it.offset
            delta = 0f
        }
    }

    fun onDragInterrupted() {
        if (draggingIndex != null) {
            previousIndexOfDraggedItem = draggingIndex
            val start = draggingItemOffset
            scope.launch {
                previousItemOffset.snapTo(start)
                previousItemOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 1f))
                previousIndexOfDraggedItem = null
            }
        }
        delta = 0f
        draggingIndex = null
        initialOffset = 0
    }

    fun onDrag(dy: Float) {
        delta += dy
        val cur = draggingInfo ?: return
        val start = cur.offset + draggingItemOffset
        val end = start + cur.size
        val middle = start + (end - start) / 2f
        val target = state.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            middle.toInt() in item.offset..(item.offset + item.size) && item.index != cur.index
        }
        if (target != null) {
            if (cur.index == state.firstVisibleItemIndex || target.index == state.firstVisibleItemIndex) {
                state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
            onMove(cur.index, target.index)
            draggingIndex = target.index
        } else {
            val over = when {
                delta > 0 -> (end - state.layoutInfo.viewportEndOffset).coerceAtLeast(0f)
                delta < 0 -> (start - state.layoutInfo.viewportStartOffset).coerceAtMost(0f)
                else -> 0f
            }
            if (over != 0f) scrollChannel.trySend(over)
        }
    }
}
