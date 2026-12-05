@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import app.wallettracker.ui.theme.WShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.togetherWith
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import app.wallettracker.ui.cardBorder
import androidx.compose.ui.draw.clip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.TxKind
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.domain.TxFilter
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.Dates
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.Sign
import app.wallettracker.ui.TxRow
import app.wallettracker.ui.tourTarget
import app.wallettracker.ui.displayName
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.kindLabel
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy
import java.time.LocalDate

@Composable
fun TransactionsScreen(vm: AppViewModel, onAdd: () -> Unit, onOpenTx: (Long) -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val filter by vm.filter.collectAsState()
    var showFilters by remember { mutableStateOf(false) }

    val filtered = remember(data, filter) {
        val catName = { id: Long? -> id?.let { app.wallettracker.ui.categoryLabel(ctx, data, it) } ?: "" }
        // People an entry concerns: whose credit/debt it repays, or the purchase it was split from.
        val peopleByOrigin = data.debts.filter { it.originTxnId != null }.groupBy({ it.originTxnId!! }, { it.personId })
        val debtPerson = data.debts.associate { it.id to it.personId }
        val peopleOf = { t: app.wallettracker.data.Txn -> (peopleByOrigin[t.id].orEmpty() + listOfNotNull(t.debtId?.let { debtPerson[it] })).toSet() }
        val accName = { id: Long? -> id?.let { data.accountById[it]?.name } ?: "" }
        val subName = { id: Long? -> id?.let { data.subcategoryById[it]?.allNames()?.joinToString(" ") } ?: "" } // search in every language
        // The date as the user might type it: "oggi", "domenica", "15 nov 2026", "novembre", "15/11/2026", "15/11".
        val locale = ctx.resources.configuration.locales[0]
        val monthName = java.time.format.DateTimeFormatter.ofPattern("MMMM", locale)
        val dates = HashMap<Long, String>()
        val dateText = { d: Long ->
            dates.getOrPut(d) {
                val ld = LocalDate.ofEpochDay(d)
                "${Dates.dayHeader(ctx, d)} ${Dates.short(d)} ${ld.format(monthName)} " +
                    "${ld.dayOfMonth}/${ld.monthValue}/${ld.year} %02d/%02d/%d".format(ld.dayOfMonth, ld.monthValue, ld.year)
            }
        }
        data.transactions.filter {
            filter.matches(it, catName, accName, subName, dateText, { id -> id?.let { data.platformById[it]?.name } ?: "" }, { id -> data.linkedTo.containsKey(id) }, peopleOf)
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.date } }
    val currency = remember(data) { data.mainCurrency }
    val snackbar = remember { SnackbarHostState() }
    // Selection (to delete): long-press an entry, or the "select" button. Always confirmed before deleting.
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }
    val stopSelecting = { selecting = false; selected.clear() }
    androidx.activity.compose.BackHandler(enabled = selecting, onBack = stopSelecting)
    val radius = app.wallettracker.ui.theme.LocalWalletStyle.current.radius
    val entryScale by vm.entryScale.collectAsState()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                // The two top bars (normal / selecting) slide and fade into each other.
                androidx.compose.animation.AnimatedContent(
                    targetState = selecting,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) +
                            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { -it / 3 }) togetherWith
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))
                    },
                    label = "topbar",
                ) { isSelecting ->
                if (isSelecting) {
                    TopAppBar(
                        navigationIcon = { IconButton(onClick = stopSelecting) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                        title = { Text(stringResource(R.string.selected_count, selected.size), fontWeight = FontWeight.SemiBold) },
                        actions = {
                            val all = filtered.isNotEmpty() && selected.size == filtered.size
                            TextButton(onClick = {
                                selected.clear()
                                if (!all) selected.addAll(filtered.map { it.id })
                            }) { Text(stringResource(if (all) R.string.select_none_entries else R.string.select_all_entries), fontWeight = FontWeight.SemiBold) }
                            IconButton(onClick = { confirmDelete = true }, enabled = selected.isNotEmpty()) {
                                Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = if (selected.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                } else {
                    TopAppBar(
                        title = { Text(stringResource(R.string.entries), fontWeight = FontWeight.SemiBold) },
                        actions = {
                            // Trash can: starts choosing which entries to delete.
                            IconButton(onClick = { selecting = true }, enabled = filtered.isNotEmpty(), modifier = Modifier.tourTarget("entries_select")) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.select_entries))
                            }
                            HideButton()
                            // A labelled button, so it's obvious it's for filtering (with how many filters are on).
                            FilledTonalButton(
                                onClick = { showFilters = true },
                                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                                modifier = Modifier.padding(start = 4.dp, end = 8.dp).tourTarget("entries_filters"),
                            ) {
                                Icon(Icons.Rounded.FilterList, null, Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.filters) + if (filter.count > 0) " (${filter.count})" else "", fontWeight = FontWeight.SemiBold)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    )
                }
                }
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { q -> vm.filter.value = filter.copy(query = q) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).tourTarget("entries_search"),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (filter.query.isNotEmpty()) {
                            IconButton(onClick = { vm.filter.value = filter.copy(query = "") }) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = WShape.pill,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, shape = WShape.card, modifier = Modifier.tourTarget("entries_add")) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_entry))
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = pad.calculateTopPadding(), bottom = 104.dp),
        ) {
            if (filter.count > 0) {
                item(key = "chips") { ActiveFilterChips(data, filter) { vm.filter.value = it } }
            }
            if (filter.isActive && filtered.isNotEmpty()) {
                item(key = "summary") {
                    val io = Calc.inOut(data, filtered)
                    val extra = LocalExtraColors.current
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            stringResource(R.string.entries_count, filtered.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        if (io.income > 0) MoneyText(io.income, currency, color = extra.income, sign = Sign.PLUS, style = MaterialTheme.typography.labelLarge)
                        if (io.spending > 0) MoneyText(io.spending, currency, color = extra.expense, sign = Sign.MINUS, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (data.loaded && filtered.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        if (filter.isActive) Icons.Rounded.SearchOff else Icons.Rounded.Add,
                        stringResource(if (filter.isActive) R.string.empty_filtered else R.string.empty_entries),
                    )
                }
            }
            grouped.entries.forEachIndexed { gi, (day, list) ->
                item(key = "day-$day") {
                    val net = list.sumOf { Calc.incomeMain(data, it) - Calc.spendingMain(data, it) }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 4.dp)
                            .then(if (gi == 0) Modifier.tourTarget("entries_day") else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            Dates.dayHeader(ctx, day),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (net != 0L) {
                            // The day as paid: "−R$ 120,00  ≈ −€ 20,00"; mixed currencies: the main total, then each one.
                            val byCur = app.wallettracker.ui.perCurrency(list, { data.currencyOf(it) }) { Calc.income(it) - Calc.spending(it) }
                            val (big, small) = app.wallettracker.ui.inlineTotal(byCur, data, if (net > 0) Sign.PLUS else Sign.NONE)
                            if (small.isNotEmpty()) Text(
                                small, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(end = 8.dp).weight(1f, fill = false),
                            )
                            Text(big, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                // Plain, roomy rows (like Home's recent entries) with a clear line between entries.
                itemsIndexed(list, key = { _, t -> t.id }) { i, t ->
                    val shape = RoundedCornerShape(radius)
                    val isSel = t.id in selected
                    val tile by androidx.compose.animation.animateColorAsState(
                        if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        androidx.compose.animation.core.tween(200), label = "tile",
                    )
                    Column(
                        Modifier
                            .animateItem(
                                fadeInSpec = androidx.compose.animation.core.tween(250),
                                placementSpec = androidx.compose.animation.core.spring(stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow),
                                fadeOutSpec = androidx.compose.animation.core.tween(200),
                            )
                            .padding(horizontal = 4.dp)
                            .then(if (gi == 0 && i == 0) Modifier.tourTarget("entries_row") else Modifier),
                    ) {
                        // A bit roomier than before, a bit less than Home's recent entries.
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 3.dp * entryScale), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.clip(shape).background(tile), verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = selecting,
                                enter = androidx.compose.animation.expandHorizontally() + androidx.compose.animation.fadeIn(),
                                exit = androidx.compose.animation.shrinkHorizontally() + androidx.compose.animation.fadeOut(),
                            ) {
                                Checkbox(checked = isSel, onCheckedChange = { if (it) selected.add(t.id) else selected.remove(t.id) })
                            }
                            TxRow(
                                t, data,
                                onClick = {
                                    if (selecting) { if (isSel) selected.remove(t.id) else selected.add(t.id) } else onOpenTx(t.id)
                                },
                                onLongClick = { selecting = true; if (!isSel) selected.add(t.id) },
                                modifier = Modifier.weight(1f),
                                verticalPadding = 17.dp,
                                scale = entryScale,
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_entries_title, selected.size)) },
            text = {
                val fees = selected.any { id -> data.linkedTo[id].orEmpty().any { it.link == app.wallettracker.data.LinkKind.FEE && it.id !in selected } }
                Text(stringResource(R.string.delete_entries_text) + if (fees) "\n\n" + stringResource(R.string.delete_with_fees) else "")
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteTxns(selected.toSet())
                    confirmDelete = false
                    stopSelecting()
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (showFilters) {
        FilterSheet(data, filter, onChange = { vm.filter.value = it }, onDismiss = { showFilters = false })
    }
}

@Composable
private fun ActiveFilterChips(data: AppData, filter: TxFilter, onChange: (TxFilter) -> Unit) {
    val ctx = LocalContext.current
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filter.kinds.forEach { k ->
            RemovableChip(kindLabel(ctx, k)) { onChange(filter.copy(kinds = filter.kinds - k)) }
        }
        filter.accounts.forEach { id ->
            RemovableChip(data.accountById[id]?.name ?: "?") { onChange(filter.copy(accounts = filter.accounts - id)) }
        }
        filter.categories.forEach { id ->
            RemovableChip(app.wallettracker.ui.categoryLabel(ctx, data, id)) { onChange(filter.copy(categories = filter.categories - id)) }
        }
        filter.subcategories.forEach { id ->
            val s = data.subcategoryById[id]
            val text = listOfNotNull(s?.categoryId?.let { data.categoryById[it]?.displayName(ctx) }, s?.label(ctx)).joinToString(" › ").ifEmpty { "?" }
            RemovableChip(text) { onChange(filter.copy(subcategories = filter.subcategories - id)) }
        }
        if (filter.from != null || filter.to != null) {
            val text = listOfNotNull(filter.from?.let { Dates.short(it) }, filter.to?.let { Dates.short(it) }).joinToString(" – ")
            RemovableChip(text) { onChange(filter.copy(from = null, to = null)) }
        }
        filter.places.forEach { p -> RemovableChip(p) { onChange(filter.copy(places = filter.places - p)) } }
        val onlineLabel = stringResource(R.string.place_online)
        filter.cities.forEach { k ->
            val label = if (k == "online") onlineLabel else data.transactions.firstOrNull { it.city.isNotBlank() && app.wallettracker.data.WalletDb.pinKey(it.city, it.country) == k }
                ?.let { app.wallettracker.data.Geo.flag(it.country) + " " + it.city.trim() } ?: k.substringBefore('|')
            RemovableChip(label) { onChange(filter.copy(cities = filter.cities - k)) }
        }
        filter.trips.forEach { id -> RemovableChip("✈ " + (data.tripById[id]?.name ?: "?")) { onChange(filter.copy(trips = filter.trips - id)) } }
        if (filter.hideTrips) RemovableChip(stringResource(R.string.filter_hide_trips)) { onChange(filter.copy(hideTrips = false)) }
        filter.platforms.forEach { id ->
            RemovableChip(stringResource(R.string.via) + ": " + (data.platformById[id]?.name ?: "?")) { onChange(filter.copy(platforms = filter.platforms - id)) }
        }
        filter.people.forEach { id -> RemovableChip(data.personById[id]?.name ?: "?") { onChange(filter.copy(people = filter.people - id)) } }
        filter.links.forEach { l -> RemovableChip(stringResource(linkFilterLabel(l))) { onChange(filter.copy(links = filter.links - l)) } }
    }
}

private fun linkFilterLabel(l: app.wallettracker.domain.LinkFilter): Int = when (l) {
    app.wallettracker.domain.LinkFilter.REFUNDS -> R.string.filter_refunds
    app.wallettracker.domain.LinkFilter.WITH_LINKED -> R.string.filter_with_linked
    app.wallettracker.domain.LinkFilter.DEBTS -> R.string.filter_debts
}

/** "Tutti", or the chosen names ("Cibo, Trasporti +2"). */
@Composable
private fun summaryOf(chosen: List<String>): String = when {
    chosen.isEmpty() -> stringResource(R.string.filter_all)
    chosen.size <= 2 -> chosen.joinToString(", ")
    else -> chosen.take(2).joinToString(", ") + " +${chosen.size - 2}"
}

@Composable
private fun RemovableChip(text: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(text) },
        trailingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp)) },
    )
}

@Composable
private fun FilterSheet(data: AppData, filter: TxFilter, onChange: (TxFilter) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickDate by remember { mutableStateOf<String?>(null) } // "from" or "to"

    // Short and tidy (the user's choice): the type as 3 chips, everything else as one menu each,
    // where several things can be ticked at once.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        FilterContent(data, filter, onChange, onDismiss) { pickDate = it }
    }

    pickDate?.let { which ->
        val initial = (if (which == "from") filter.from else filter.to) ?: LocalDate.now().toEpochDay()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDate = null },
            confirmButton = {
                TextButton(onClick = {
                    val day = state.selectedDateMillis?.let { it / 86_400_000L }
                    onChange(if (which == "from") filter.copy(from = day) else filter.copy(to = day))
                    pickDate = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = null }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

/** The filters themselves (inside the sheet). */
@Composable
internal fun FilterContent(data: AppData, filter: TxFilter, onChange: (TxFilter) -> Unit, onDone: () -> Unit, onPickDate: (String) -> Unit) {
    val ctx = LocalContext.current
    run {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.filters), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (filter.count > 0) TextButton(onClick = { onChange(TxFilter(query = filter.query)) }) { Text(stringResource(R.string.reset)) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TxKind.entries.forEach { k ->
                    FilterChip(
                        selected = k in filter.kinds,
                        onClick = { onChange(filter.copy(kinds = filter.kinds.toggle(k))) },
                        label = { Text(kindLabel(ctx, k), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // ---- period: one menu (quick choices, or two dates)
            val today = LocalDate.now()
            val quick = listOf(
                R.string.this_month to Period(PeriodType.MONTH, today),
                R.string.last_month to Period(PeriodType.MONTH, today.minusMonths(1)),
                R.string.this_year to Period(PeriodType.YEAR, today),
            ).map { (label, p) -> Triple(label, p.start!!.toEpochDay(), p.end!!.toEpochDay()) }
            val quickChosen = quick.firstOrNull { filter.from == it.second && filter.to == it.third }
            val periodText = when {
                quickChosen != null -> stringResource(quickChosen.first)
                filter.from != null || filter.to != null -> listOf(filter.from?.let { Dates.short(it) } ?: "…", filter.to?.let { Dates.short(it) } ?: "…").joinToString(" – ")
                else -> stringResource(R.string.period_always)
            }
            DropdownField(stringResource(R.string.period), periodText, filter.from != null || filter.to != null, Icons.Rounded.CalendarMonth) { close ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.period_always)) },
                    leadingIcon = { androidx.compose.material3.RadioButton(filter.from == null && filter.to == null, null) },
                    onClick = { onChange(filter.copy(from = null, to = null)); close() },
                )
                quick.forEach { (label, from, to) ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = { androidx.compose.material3.RadioButton(quickChosen?.first == label, null) },
                        onClick = { onChange(filter.copy(from = from, to = to)); close() },
                    )
                }
                HorizontalDivider()
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.from_date, filter.from?.let { Dates.short(it) } ?: "…")) },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                    onClick = { close(); onPickDate("from") },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.to_date, filter.to?.let { Dates.short(it) } ?: "…")) },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                    onClick = { close(); onPickDate("to") },
                )
            }

            // ---- accounts
            DropdownField(
                stringResource(R.string.accounts), summaryOf(data.accounts.filter { it.id in filter.accounts }.map { it.name }),
                filter.accounts.isNotEmpty(), Icons.Rounded.AccountBalanceWallet,
            ) {
                data.accounts.filter { !it.archived || it.id in filter.accounts }.forEach { a ->
                    CheckItem(a.name, a.id in filter.accounts, leading = { ColorDot(Color(a.color)) }) {
                        onChange(filter.copy(accounts = filter.accounts.toggle(a.id)))
                    }
                }
            }

            // ---- categories and sub-categories (a tree; tick a whole category or just some sub-categories)
            CategoryDropdown(data, filter, onChange)

            // ---- the newer things: place, platform, people, links
            val places = remember(data) {
                data.transactions.map { it.place.trim() }.filter { it.isNotEmpty() }
                    .groupBy { it.lowercase() }.values.sortedByDescending { it.size }.map { it.first() }
            }
            // ---- cities (and "online"), most used first
            val onlineLabel = stringResource(R.string.place_online)
            val cities = remember(data) { Calc.spendingByCity(data, data.transactions).map { it.key to (if (it.key == "online") onlineLabel else app.wallettracker.data.Geo.flag(it.country) + " " + it.city) } }
            if (cities.isNotEmpty() || filter.cities.isNotEmpty()) {
                DropdownField(
                    stringResource(R.string.place_city), summaryOf(cities.filter { it.first in filter.cities }.map { it.second }),
                    filter.cities.isNotEmpty(), Icons.Rounded.LocationCity,
                ) {
                    cities.forEach { (key, label) -> CheckItem(label, key in filter.cities) { onChange(filter.copy(cities = filter.cities.toggle(key))) } }
                }
            }
            // ---- trips: only some trips, or hide them all
            if (data.trips.isNotEmpty()) {
                val tripText = when {
                    filter.hideTrips -> stringResource(R.string.filter_hide_trips)
                    else -> summaryOf(data.trips.filter { it.id in filter.trips }.map { it.name })
                }
                DropdownField(stringResource(R.string.trips_title), tripText, filter.trips.isNotEmpty() || filter.hideTrips, Icons.Rounded.Luggage) {
                    CheckItem(stringResource(R.string.filter_hide_trips), filter.hideTrips) { onChange(filter.copy(hideTrips = !filter.hideTrips, trips = emptySet())) }
                    HorizontalDivider()
                    data.trips.forEach { t ->
                        CheckItem(t.name, t.id in filter.trips) { onChange(filter.copy(trips = filter.trips.toggle(t.id), hideTrips = false)) }
                    }
                }
            }
            if (places.isNotEmpty() || filter.places.isNotEmpty()) {
                DropdownField(stringResource(R.string.place_store), summaryOf(filter.places.toList()), filter.places.isNotEmpty(), Icons.Rounded.Storefront) {
                    (filter.places.filter { p -> places.none { it.equals(p, true) } } + places).forEach { p ->
                        val on = filter.places.any { it.equals(p, ignoreCase = true) }
                        CheckItem(p, on) {
                            onChange(filter.copy(places = if (on) filter.places.filterNot { it.equals(p, true) }.toSet() else filter.places + p))
                        }
                    }
                }
            }
            if (data.platforms.isNotEmpty()) {
                DropdownField(
                    stringResource(R.string.via), summaryOf(data.platforms.filter { it.id in filter.platforms }.map { it.name }),
                    filter.platforms.isNotEmpty(), Icons.Rounded.SyncAlt,
                ) {
                    data.platforms.forEach { p ->
                        CheckItem(p.name, p.id in filter.platforms) { onChange(filter.copy(platforms = filter.platforms.toggle(p.id))) }
                    }
                }
            }
            if (data.people.isNotEmpty()) {
                DropdownField(
                    stringResource(R.string.people_title), summaryOf(data.people.filter { it.id in filter.people }.map { it.name }),
                    filter.people.isNotEmpty(), Icons.Rounded.Group,
                ) {
                    data.people.sortedBy { it.name.lowercase() }.forEach { p ->
                        CheckItem(p.name, p.id in filter.people) { onChange(filter.copy(people = filter.people.toggle(p.id))) }
                    }
                }
            }
            DropdownField(
                stringResource(R.string.filter_links), summaryOf(filter.links.map { stringResource(linkFilterLabel(it)) }),
                filter.links.isNotEmpty(), Icons.Rounded.Link,
            ) {
                app.wallettracker.domain.LinkFilter.entries.forEach { l ->
                    CheckItem(stringResource(linkFilterLabel(l)), l in filter.links) { onChange(filter.copy(links = filter.links.toggle(l))) }
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(onClick = onDone, Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) { Text(stringResource(R.string.done)) }
        }
    }
}

/**
 * A field that opens a menu below it: label on top, what's chosen under it. Highlighted while something
 * is chosen. The menu stays open while ticking several things; tapping outside closes it.
 */
@Composable
private fun DropdownField(
    label: String, value: String, active: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector,
    menu: @Composable androidx.compose.foundation.layout.ColumnScope.(close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var width by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box {
        androidx.compose.material3.Surface(
            onClick = { open = true },
            shape = WShape.field,
            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().onGloballyPositioned { width = it.size.width },
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(20.dp), tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        value, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                Icon(if (open) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown, null)
            }
        }
        androidx.compose.material3.DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            modifier = Modifier.width(with(density) { width.toDp() }).heightIn(max = 440.dp),
        ) { menu { open = false } }
    }
}

/** One tickable line in a menu (stays open, so several can be ticked). */
@Composable
private fun CheckItem(text: String, checked: Boolean, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
                Text(text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        },
        leadingIcon = { Checkbox(checked = checked, onCheckedChange = null) },
        onClick = onClick,
    )
}

/**
 * Categories and sub-categories in one menu: tick a whole category, or open it (arrow) and tick only some of
 * its sub-categories. "Commissioni" (locked, the app's own) is at the end of the expense ones.
 */
@Composable
private fun CategoryDropdown(data: AppData, filter: TxFilter, onChange: (TxFilter) -> Unit) {
    val ctx = LocalContext.current
    val (mode, _) = app.wallettracker.ui.LocalCategorySort.current
    var expanded by remember { mutableStateOf(setOf<Long>()) }
    val chosen = filter.categories.map { app.wallettracker.ui.categoryLabel(ctx, data, it) } +
        filter.subcategories.mapNotNull { data.subcategoryById[it]?.label(ctx) }
    DropdownField(stringResource(R.string.categories_and_subs), summaryOf(chosen), chosen.isNotEmpty(), Icons.Rounded.Category) {
        listOf(CategoryKind.EXPENSE to R.string.expense_categories, CategoryKind.INCOME to R.string.income_categories).forEach { (kind, title) ->
            Text(
                stringResource(title), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
            )
            val cats = app.wallettracker.ui.sortedCategories(data.categories.filter { it.kind == kind && (!it.archived || it.id in filter.categories) }, data, mode, ctx)
            cats.forEach { c ->
                val subs = app.wallettracker.ui.sortedSubs(data.subsOf(c.id), data, mode, ctx)
                val state = when {
                    c.id in filter.categories -> androidx.compose.ui.state.ToggleableState.On
                    subs.any { it.id in filter.subcategories } -> androidx.compose.ui.state.ToggleableState.Indeterminate
                    else -> androidx.compose.ui.state.ToggleableState.Off
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(CategoryIcons.get(c.icon), null, Modifier.size(18.dp), tint = Color(c.color))
                            Spacer(Modifier.width(10.dp))
                            Text(c.displayName(ctx), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    },
                    leadingIcon = { androidx.compose.material3.TriStateCheckbox(state, onClick = null) },
                    trailingIcon = if (subs.isEmpty()) null else ({
                        IconButton(onClick = { expanded = if (c.id in expanded) expanded - c.id else expanded + c.id }) {
                            Icon(if (c.id in expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, stringResource(R.string.show_subcategories))
                        }
                    }),
                    onClick = { onChange(toggleCategory(filter, c.id, subs.map { it.id }.toSet())) },
                )
                if (c.id in expanded) subs.forEach { s ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(s.label(ctx), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        leadingIcon = { Checkbox(c.id in filter.categories || s.id in filter.subcategories, onCheckedChange = null) },
                        onClick = { onChange(toggleSub(filter, c.id, s.id, subs.map { it.id }.toSet())) },
                        modifier = Modifier.padding(start = 28.dp),
                    )
                }
            }
            if (kind == CategoryKind.EXPENSE) {
                val id = app.wallettracker.domain.FEES_ID
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Percent, null, Modifier.size(18.dp), tint = LocalExtraColors.current.expense)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.fees))
                        }
                    },
                    leadingIcon = { Checkbox(id in filter.categories, onCheckedChange = null) },
                    trailingIcon = { Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = { onChange(filter.copy(categories = filter.categories.toggle(id))) },
                )
            }
        }
    }
}

/** Tick/untick a whole category (its single sub-categories are then not needed). */
private fun toggleCategory(f: TxFilter, catId: Long, subIds: Set<Long>): TxFilter =
    if (catId in f.categories) f.copy(categories = f.categories - catId)
    else f.copy(categories = f.categories + catId, subcategories = f.subcategories - subIds)

/** Tick/untick one sub-category; all of them ticked = the whole category. */
private fun toggleSub(f: TxFilter, catId: Long, subId: Long, subIds: Set<Long>): TxFilter = when {
    catId in f.categories -> f.copy(categories = f.categories - catId, subcategories = f.subcategories + (subIds - subId))
    subId in f.subcategories -> f.copy(subcategories = f.subcategories - subId)
    else -> {
        val now = f.subcategories + subId
        if (subIds.all { it in now }) f.copy(categories = f.categories + catId, subcategories = now - subIds) else f.copy(subcategories = now)
    }
}

private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v
