@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import app.wallettracker.ui.theme.WShape
import app.wallettracker.ui.cardBorder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.Budget
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.Currencies
import app.wallettracker.data.Recurring
import app.wallettracker.data.TxKind
import app.wallettracker.data.keepsRatesOnMainChange
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.Biometrics
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.CurrencyPickerSheet
import app.wallettracker.ui.Dates
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.PinSetup
import app.wallettracker.ui.RateField
import app.wallettracker.ui.RecurringEditor
import app.wallettracker.ui.displayName
import app.wallettracker.ui.parseRate
import app.wallettracker.ui.rateToInput
import app.wallettracker.ui.recurringSubtitle
import app.wallettracker.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import app.wallettracker.data.RatesFrequency
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import java.time.LocalDate

@Composable
private fun SubScaffold(title: String, onBack: () -> Unit, fab: @Composable () -> Unit = {}, snackbar: SnackbarHostState? = null, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(title) },
                actions = { app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        floatingActionButton = fab,
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        content = content,
    )
}

// ---------------------------------------------------------------- currencies

@Composable
fun CurrenciesScreen(vm: AppViewModel, onBack: () -> Unit) {
    val data by vm.data.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.rates_saved)
    val texts = remember(data.rates, data.mainCurrency) {
        mutableStateMapOf<String, String>().apply { data.rates.values.forEach { put(it.currency, rateToInput(it.perMain)) } }
    }
    val added = remember { mutableStateListOf<String>() }
    val used = remember(data) { data.accounts.map { it.currency }.toSet() }
    val list = (data.rates.keys + data.missingRates + added).distinct().filter { it != data.mainCurrency }
    var pickMain by remember { mutableStateOf(false) }
    var pickAdd by remember { mutableStateOf(false) }
    var confirmMain by remember { mutableStateOf<String?>(null) }
    var fetching by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    SubScaffold(stringResource(R.string.currencies), onBack, snackbar = snackbar) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.main_currency), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(
                onClick = { pickMain = true }, shape = WShape.card,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Currencies.flag(data.mainCurrency), fontSize = 28.sp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Currencies.name(data.mainCurrency), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(data.mainCurrency, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(stringResource(R.string.main_currency_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Amounts are shown as paid; this adds the main-currency equivalent, small, below them.
            val showMain by vm.showMainEquivalent.collectAsState()
            Card(
                onClick = { vm.setShowMainEquivalent(!showMain) }, shape = WShape.card,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(),
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.show_main_equivalent, Money.symbol(data.mainCurrency)), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.show_main_equivalent_hint, Money.symbol(data.mainCurrency)),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    androidx.compose.material3.Switch(checked = showMain, onCheckedChange = { vm.setShowMainEquivalent(it) })
                }
            }

            Text(stringResource(R.string.other_currencies), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.rates_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // The app's only internet use: official ECB rates, on request.
            OutlinedButton(
                onClick = {
                    fetching = true
                    scope.launch {
                        val res = vm.updateRatesOnline(list)
                        fetching = false
                        val msg = if (res == null) {
                            ctx.getString(if (vm.ratesTorFailed) R.string.rates_tor_failed else R.string.rates_online_failed)
                        } else buildString {
                            append(ctx.getString(R.string.rates_online_done, Dates.short(LocalDate.parse(res.day).toEpochDay())))
                            if (res.fromUn.isNotEmpty() && res.unDay != null) {
                                append(" · ").append(ctx.getString(R.string.rates_online_un, res.fromUn.joinToString(), Dates.short(LocalDate.parse(res.unDay).toEpochDay())))
                            }
                            if (res.missing.isNotEmpty()) append(" · ").append(ctx.getString(R.string.rates_online_missing, res.missing.joinToString()))
                        }
                        val prices = vm.updateCryptoPrices()
                        snackbar.showSnackbar(cryptoPricesMessage(ctx, prices)?.let { "$msg · $it" } ?: msg)
                    }
                },
                enabled = !fetching && list.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = WShape.button,
            ) {
                if (fetching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Rounded.CloudDownload, null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.rates_online))
            }
            Text(stringResource(R.string.rates_online_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Private download: through Tor (Orbot), so nobody can see the phone fetched rates.
            val viaTor by vm.ratesViaTor.collectAsState()
            ToggleRow(stringResource(R.string.rates_tor), stringResource(R.string.rates_tor_hint), viaTor) { vm.setRatesViaTor(it) }
            // How often to update by itself (checked when the app is opened).
            val ratesAuto by vm.ratesAuto.collectAsState()
            val lastOnline by vm.lastRatesOnline.collectAsState()
            Text(stringResource(R.string.rates_auto), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val freqs = listOf(
                RatesFrequency.NEVER to R.string.rates_never, RatesFrequency.DAILY to R.string.daily,
                RatesFrequency.WEEKLY to R.string.weekly, RatesFrequency.MONTHLY to R.string.rates_monthly,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                freqs.forEachIndexed { i, (f, label) ->
                    SegmentedButton(
                        selected = ratesAuto == f,
                        onClick = { vm.setRatesAuto(f) },
                        shape = SegmentedButtonDefaults.itemShape(i, freqs.size, WShape.segment),
                        icon = {},
                    ) { Text(stringResource(label), maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                }
            }
            Text(
                stringResource(R.string.rates_auto_hint) +
                    (if (lastOnline > 0) "\n" + stringResource(R.string.rates_last_update, Dates.short(lastOnline / 86_400_000L)) else ""),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            list.forEach { cur ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Currencies.name(cur), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        if (cur !in used) {
                            IconButton(onClick = {
                                added.remove(cur)
                                texts.remove(cur)
                                vm.deleteRate(cur)
                            }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                        }
                    }
                    RateField(data.mainCurrency, cur, texts[cur] ?: "", isError = parseRate(texts[cur] ?: "") == null) { texts[cur] = it }
                    data.rates[cur]?.updatedAt?.takeIf { it > 0 }?.let {
                        Text(
                            stringResource(R.string.rate_updated, Dates.short(it / 86_400_000L)),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            OutlinedButton(onClick = { pickAdd = true }, shape = WShape.field) {
                Icon(Icons.Rounded.Add, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_currency))
            }
            Button(
                onClick = {
                    list.forEach { cur -> parseRate(texts[cur] ?: "")?.let { r -> if (data.rates[cur]?.perMain != r) vm.setRate(cur, r) } }
                    scope.launch { snackbar.showSnackbar(savedMsg) }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = WShape.button,
            ) { Text(stringResource(R.string.save)) }
        }
    }

    if (pickMain) {
        CurrencyPickerSheet(selected = setOf(data.mainCurrency), onPick = { code ->
            pickMain = false
            if (code != data.mainCurrency) confirmMain = code
        }, onDismiss = { pickMain = false })
    }
    if (pickAdd) {
        CurrencyPickerSheet(selected = list.toSet(), exclude = setOf(data.mainCurrency), onPick = { code ->
            pickAdd = false
            if (code !in list) added += code
        }, onDismiss = { pickAdd = false })
    }
    confirmMain?.let { code ->
        AlertDialog(
            onDismissRequest = { confirmMain = null },
            title = { Text(stringResource(R.string.change_main_title, code)) },
            text = { Text(stringResource(changeMainTextRes(data, code))) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setMainCurrency(code)
                    added.clear()
                    confirmMain = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { confirmMain = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** The change-main-currency dialog's text: rates are recalculated, or cleared when [newMain] has no usable rate. */
fun changeMainTextRes(data: AppData, newMain: String): Int =
    if (data.keepsRatesOnMainChange(newMain)) R.string.change_main_text else R.string.change_main_text_no_rate

// ---------------------------------------------------------------- recurring

@Composable
fun RecurringScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    var editing by remember { mutableStateOf<Recurring?>(null) }
    var creating by remember { mutableStateOf(false) }
    val extra = LocalExtraColors.current

    SubScaffold(
        stringResource(R.string.recurring), onBack,
        fab = {
            FloatingActionButton(onClick = { creating = true }, shape = WShape.card) {
                Icon(Icons.Rounded.Add, stringResource(R.string.new_recurring))
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp)) {
            item {
                Text(
                    stringResource(R.string.recurring_auto_hint),
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (data.recurring.isEmpty()) {
                item { EmptyState(Icons.Rounded.Repeat, stringResource(R.string.no_recurring)) }
            }
            items(data.recurring, key = { it.id }) { r ->
                val cat = r.categoryId?.let { data.categoryById[it] }
                val currency = data.accountById[r.accountId]?.currency ?: data.mainCurrency
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(WShape.field)
                        .clickable { editing = r }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .alpha(if (r.active) 1f else 0.5f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.kind == TxKind.TRANSFER) IconBadge(Icons.Rounded.SwapHoriz, extra.transfer)
                    else IconBadge(CategoryIcons.get(cat?.icon), Color(cat?.color ?: 0xFF9E9E9E.toInt()))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            r.note.ifBlank { cat?.displayName(ctx) ?: stringResource(R.string.kind_transfer) },
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(recurringSubtitle(r), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MoneyText(
                        r.amount, currency, fontWeight = FontWeight.SemiBold,
                        color = when (r.kind) {
                            TxKind.EXPENSE -> extra.expense
                            TxKind.INCOME -> extra.income
                            TxKind.TRANSFER -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }

    if (creating || editing != null) {
        val r = editing
        RecurringEditor(
            initial = r,
            accounts = data.accounts.filter { !it.isCrypto && (!it.archived || it.id == r?.accountId || it.id == r?.toAccountId) },
            categories = data.categories,
            onSave = {
                vm.saveRecurring(it)
                creating = false
                editing = null
            },
            onDelete = r?.let { { vm.deleteRecurring(it.id); editing = null } },
            onDismiss = {
                creating = false
                editing = null
            },
            subcategories = data.subcategories,
        )
    }
}

// ---------------------------------------------------------------- budget

@Composable
fun BudgetScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.budget_saved)
    val monthExpenses = remember(data) {
        val p = app.wallettracker.domain.Period(app.wallettracker.domain.PeriodType.MONTH)
        data.transactions.filter { p.contains(it.date) && it.kind == TxKind.EXPENSE }
    }
    val spentByCat = remember(monthExpenses) { monthExpenses.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { Calc.spendingMain(data, it) } } }
    val spentBySub = remember(monthExpenses) {
        monthExpenses.filter { it.subcategoryId != null }.groupBy { it.subcategoryId!! }.mapValues { (_, l) -> l.sumOf { Calc.spendingMain(data, it) } }
    }
    val totalSpent = remember(data) { Calc.inOut(data, data.transactions.filter { app.wallettracker.domain.Period(app.wallettracker.domain.PeriodType.MONTH).contains(it.date) }).spending }
    var total by remember(data.budgets) { mutableStateOf(data.budgets.find { it.categoryId == null }?.let { Money.toInput(it.amount) } ?: "") }
    val perCat = remember(data.budgets) {
        mutableStateMapOf<Long, String>().apply {
            data.budgets.filter { it.categoryId != null && it.subcategoryId == null }.forEach { put(it.categoryId!!, Money.toInput(it.amount)) }
        }
    }
    // Budgets can be per category, per sub-category, or both (the user's choice).
    val perSub = remember(data.budgets) {
        mutableStateMapOf<Long, String>().apply { data.budgets.filter { it.subcategoryId != null }.forEach { put(it.subcategoryId!!, Money.toInput(it.amount)) } }
    }
    val expanded = remember(data.budgets) {
        mutableStateMapOf<Long, Boolean>().apply { data.budgets.mapNotNull { b -> b.subcategoryId?.let { b.categoryId } }.forEach { put(it, true) } }
    }
    val cats = data.categories.filter { it.kind == CategoryKind.EXPENSE && !it.archived }
    val sym = Money.symbol(data.mainCurrency)

    SubScaffold(stringResource(R.string.budget), onBack, snackbar = snackbar) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.budget_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BudgetRow(stringResource(R.string.budget_total), total, sym, totalSpent, data.mainCurrency) { total = it }
            Text(stringResource(R.string.budget_per_category), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            cats.forEach { c ->
                BudgetRow(c.displayName(ctx), perCat[c.id] ?: "", sym, spentByCat[c.id] ?: 0L, data.mainCurrency, CategoryIcons.get(c.icon), Color(c.color)) { perCat[c.id] = it }
                val subs = data.subsOf(c.id)
                if (subs.isNotEmpty()) {
                    val open = expanded[c.id] == true
                    TextButton(onClick = { expanded[c.id] = !open }, modifier = Modifier.padding(start = 40.dp)) {
                        Text(stringResource(R.string.budget_subcategories, subs.size))
                        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                    }
                    if (open) {
                        Column(Modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            subs.forEach { s ->
                                BudgetRow(s.label(), perSub[s.id] ?: "", sym, spentBySub[s.id] ?: 0L, data.mainCurrency, app.wallettracker.ui.subIcon(s, c.icon), Color(s.color ?: c.color)) { perSub[s.id] = it }
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val list = listOfNotNull(Money.parse(total)?.takeIf { it > 0 }?.let { Budget(null, it) }) +
                        perCat.mapNotNull { (id, t) -> Money.parse(t)?.takeIf { it > 0 }?.let { Budget(id, it) } } +
                        perSub.mapNotNull { (id, t) ->
                            val s = data.subcategoryById[id] ?: return@mapNotNull null
                            Money.parse(t)?.takeIf { it > 0 }?.let { Budget(s.categoryId, it, s.id) }
                        }
                    vm.setBudgets(list)
                    scope.launch { snackbar.showSnackbar(savedMsg) }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = WShape.button,
            ) { Text(stringResource(R.string.save)) }
        }
    }
}

@Composable
private fun BudgetRow(
    label: String, text: String, symbol: String, spent: Long, currency: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null, color: Color = MaterialTheme.colorScheme.primary,
    onChange: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            IconBadge(icon, color, size = 36.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(stringResource(R.string.spent_this_month) + " ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(spent, currency, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        app.wallettracker.ui.MoneyField(
            value = text, onValueChange = { if (Money.isValidInput(it)) onChange(it) },
            placeholder = { Text("—") }, suffix = { Text(symbol) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true, modifier = Modifier.width(140.dp), shape = WShape.field,
        )
    }
}

// ---------------------------------------------------------------- privacy & security

@Composable
fun SecurityScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val lockEnabled by vm.lockEnabled.collectAsState()
    val biometric by vm.biometric.collectAsState()
    val startHidden by vm.privacyOnStart.collectAsState()
    val hideInRecents by vm.hideInRecents.collectAsState()
    val bioAvailable = remember { Biometrics.available(ctx) }
    var settingPin by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }

    SubScaffold(stringResource(R.string.privacy_security), onBack) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToggleRow(stringResource(R.string.app_lock), stringResource(R.string.app_lock_hint), lockEnabled) { on ->
                if (on) settingPin = true else confirmOff = true
            }
            if (lockEnabled) {
                TextButton(onClick = { settingPin = true }) { Text(stringResource(R.string.change_pin)) }
                if (bioAvailable) {
                    ToggleRow(stringResource(R.string.use_fingerprint), stringResource(R.string.fingerprint_hint), biometric) { vm.setBiometric(it) }
                }
            }
            ToggleRow(stringResource(R.string.start_hidden), stringResource(R.string.start_hidden_hint), startHidden) { vm.setPrivacyOnStart(it) }
            ToggleRow(stringResource(R.string.hide_recents), stringResource(R.string.hide_recents_hint), hideInRecents) { vm.setHideInRecents(it) }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.outline)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.pin_forgot_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (settingPin) {
        Dialog(onDismissRequest = { settingPin = false }) {
            Card(shape = WShape.pill) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.app_lock), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(16.dp))
                    PinSetup(onDone = { pin ->
                        vm.setPin(pin)
                        settingPin = false
                    })
                }
            }
        }
    }
    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text(stringResource(R.string.lock_off_title)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setPin(null)
                    confirmOff = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(WShape.field).clickable { onChange(!checked) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
