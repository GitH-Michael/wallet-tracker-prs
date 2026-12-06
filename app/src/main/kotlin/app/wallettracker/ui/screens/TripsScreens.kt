@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.Trip
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.CityCountryRow
import app.wallettracker.ui.Dates
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.PlaceValue
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.SectionTitle
import app.wallettracker.ui.TxRow
import app.wallettracker.ui.categoryLabel
import app.wallettracker.ui.displayName
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.placeLabel
import app.wallettracker.ui.theme.BudgetColors
import app.wallettracker.ui.theme.LocalPrivacy
import app.wallettracker.ui.theme.WShape
import app.wallettracker.ui.tourTarget
import java.time.LocalDate
import kotlinx.coroutines.launch

/** "12 – 14 dic 2026 · 3 giorni". */
@Composable
private fun tripDates(t: Trip): String =
    "${Dates.short(t.startDate)} – ${Dates.short(t.endDate)} · " + androidx.compose.ui.res.pluralStringResource(R.plurals.trip_days, t.days.toInt(), t.days.toInt())

/** Spent / limit bar, in the same green / orange / red as budgets. */
@Composable
private fun LimitBar(spent: Long, limit: Long) {
    val ratio = if (limit > 0) spent.toFloat() / limit else 0f
    val progress by animateFloatAsState(ratio.coerceIn(0f, 1f), tween(700), label = "trip")
    LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = BudgetColors.of(ratio),
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

// ---------------------------------------------------------------- choosing the trip of an entry

/**
 * The trip of an entry: a short list of slim rows (the user's wish, 6 Dec 2026: no big cards, room for many trips):
 * "＋ Nuovo viaggio" ([onNew]), "Nessun viaggio", then the trips, the one covering the entry's day first. Each says
 * where, when, and whether it's going on / coming / past. A search box when there are many.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TripPickerSheet(data: AppData, selected: Long?, day: Long, onDismiss: () -> Unit, onNew: (() -> Unit)? = null, onPick: (Long?) -> Unit) {
    val state = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = LocalDate.now().toEpochDay()
    var query by remember { mutableStateOf("") }
    val ordered = remember(data.trips, day, query) {
        val q = app.wallettracker.data.Geo.norm(query)
        data.trips
            .filter { q.isEmpty() || app.wallettracker.data.Geo.norm(it.name + " " + it.city).contains(q) }
            .sortedWith(compareByDescending<Trip> { it.covers(day) }.thenByDescending { it.covers(today) }.thenBy { if (it.endDate >= today) it.startDate else Long.MAX_VALUE }.thenByDescending { it.endDate })
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp)) {
            item {
                Text(stringResource(R.string.trip_row), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                if (data.trips.size > 6) OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    placeholder = { Text(stringResource(R.string.search_hint)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                )
                if (onNew != null) app.wallettracker.ui.ListChoiceRow(Icons.Rounded.Add, stringResource(R.string.trip_new), false, accent = true, onClick = onNew)
                app.wallettracker.ui.ListChoiceRow(Icons.Rounded.Close, stringResource(R.string.trip_none), selected == null) { onPick(null) }
                if (ordered.isNotEmpty()) androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
            items(ordered, key = { it.id }) { t ->
                val status = when {
                    t.covers(today) -> stringResource(R.string.trips_now)
                    t.startDate > today -> androidx.compose.ui.res.pluralStringResource(R.plurals.trip_in_days, (t.startDate - today).toInt(), (t.startDate - today).toInt())
                    else -> stringResource(R.string.trip_status_past)
                }
                val sub = listOf(placeLabel(t.city, t.country, false), tripDates(t), status).filter { it.isNotBlank() }.joinToString(" · ")
                app.wallettracker.ui.ListChoiceRow(Icons.Rounded.Luggage, t.name, t.id == selected, sub) { onPick(t.id) }
            }
        }
    }
}

@Composable
private fun TripTag(text: String, strong: Boolean) {
    val c = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = c, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.12f)).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}
// ---------------------------------------------------------------- all trips (opened from Grafici; a tab until 6 Dec 2026)

@Composable
fun TripsScreen(vm: AppViewModel, onBack: () -> Unit, onNew: () -> Unit, onOpen: (Long) -> Unit) {
    val data by vm.data.collectAsState()
    val today = LocalDate.now().toEpochDay()
    val now = data.trips.filter { it.covers(today) }
    val next = data.trips.filter { it.startDate > today }.sortedBy { it.startDate }
    val past = data.trips.filter { it.endDate < today }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.trips_title), fontWeight = FontWeight.SemiBold) },
                actions = { HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNew, shape = WShape.card, modifier = Modifier.tourTarget("trips_add")) { Icon(Icons.Rounded.Add, stringResource(R.string.trip_new)) }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (data.loaded && data.trips.isEmpty()) {
                item {
                    Column(Modifier.tourTarget("trips_list"), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyState(Icons.Rounded.Luggage, stringResource(R.string.trips_empty))
                        Button(onClick = onNew, shape = WShape.button) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.trip_new)) }
                    }
                }
            }
            var first = true
            listOf(R.string.trips_now to now, R.string.trips_next to next, R.string.trips_past to past).forEach { (title, list) ->
                if (list.isEmpty()) return@forEach
                item(key = "h$title") { Text(stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
                items(list, key = { it.id }) { t ->
                    val mod = (if (first) Modifier.tourTarget("trips_list") else Modifier).animateItem()
                    first = false
                    TripCard(data, t, mod) { onOpen(t.id) }
                }
            }
        }
    }
}

/**
 * Viaggi in Grafici (the user's choice, 6 Dec 2026, when the tab went away): the trips of the chosen period, each
 * with what was spent (and its limit); "Tutti i viaggi" opens the list, "Nuovo viaggio" makes one.
 */
@Composable
fun TripsChartCard(data: AppData, period: app.wallettracker.domain.Period, onAll: () -> Unit, onOpen: (Long) -> Unit, onNew: () -> Unit, modifier: Modifier = Modifier) {
    val from = period.start?.toEpochDay() ?: Long.MIN_VALUE
    val until = period.end?.toEpochDay() ?: Long.MAX_VALUE
    val shown = remember(data, period) { data.trips.filter { it.startDate <= until && it.endDate >= from }.sortedByDescending { it.startDate } }
    val privacy = LocalPrivacy.current
    SectionCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { app.wallettracker.ui.SectionTitle(stringResource(R.string.trips_title)) }
            if (data.trips.isNotEmpty()) TextButton(onClick = onAll) {
                Text(stringResource(R.string.trips_see_all))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
            }
        }
        if (shown.isEmpty()) Text(
            stringResource(if (data.trips.isEmpty()) R.string.trips_empty else R.string.trips_none_in_period),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp),
        )
        shown.take(4).forEach { t ->
            val use = remember(data, t) { Calc.tripUse(data, t) }
            Column(Modifier.fillMaxWidth().clip(WShape.small).clickable { onOpen(t.id) }.padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Luggage, MaterialTheme.colorScheme.primary, size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(placeLabel(t.city, t.country, false), tripDates(t)).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    app.wallettracker.ui.PaidAmount(use.spent, t.currency, data)
                }
                if (t.budget > 0) {
                    Spacer(Modifier.height(8.dp))
                    LimitBar(use.spent, t.budget)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.trip_of_limit, formatMoney(use.spent, t.currency, privacy), formatMoney(t.budget, t.currency, privacy)),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        TextButton(onClick = onNew) {
            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.trip_new))
        }
    }
}

@Composable
private fun TripCard(data: AppData, t: Trip, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val use = remember(data, t) { Calc.tripUse(data, t) }
    val privacy = LocalPrivacy.current
    SectionCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Luggage, MaterialTheme.colorScheme.primary, size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(placeLabel(t.city, t.country, false), tripDates(t)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            app.wallettracker.ui.PaidAmount(use.spent, t.currency, data)
        }
        if (t.budget > 0) {
            Spacer(Modifier.height(10.dp))
            LimitBar(use.spent, t.budget)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.trip_of_limit, formatMoney(use.spent, t.currency, privacy), formatMoney(t.budget, t.currency, privacy)),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- one trip: summary + its own entries

@Composable
fun TripScreen(vm: AppViewModel, id: Long, onBack: () -> Unit, onEdit: () -> Unit, onAdd: () -> Unit, onOpenTx: (Long) -> Unit, startTab: Int = 0) {
    val data by vm.data.collectAsState()
    val trip = data.tripById[id]
    if (trip == null) { if (data.loaded) androidx.compose.runtime.LaunchedEffect(Unit) { onBack() }; return }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    val use = remember(data, trip) { Calc.tripUse(data, trip) }
    val entries = remember(data, id) { data.transactions.filter { it.tripId == id } }
    val ctx = LocalContext.current
    val privacy = LocalPrivacy.current
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(trip.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, stringResource(R.string.trip_edit)) }
                    HideButton(Modifier.padding(end = 8.dp))
                },
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = onAdd, shape = WShape.card) { Icon(Icons.Rounded.Add, stringResource(R.string.add_entry)) } },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard {
                    Text(listOf(placeLabel(trip.city, trip.country, false), tripDates(trip)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.trip_spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    app.wallettracker.ui.PaidAmount(use.spent, trip.currency, data, style = MaterialTheme.typography.headlineMedium, align = Alignment.Start)
                    if (trip.budget > 0) {
                        Spacer(Modifier.height(8.dp))
                        LimitBar(use.spent, trip.budget)
                        Spacer(Modifier.height(4.dp))
                        val left = trip.budget - use.spent
                        Text(
                            if (left >= 0) stringResource(R.string.budget_left, formatMoney(left, trip.currency, privacy)) else stringResource(R.string.budget_over, formatMoney(-left, trip.currency, privacy)),
                            style = MaterialTheme.typography.labelMedium, color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else BudgetColors.over,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.trip_per_day), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatMoney(use.perDay, trip.currency, privacy), fontWeight = FontWeight.Medium)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.trip_days_done), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${use.daysDone} / ${trip.days}", fontWeight = FontWeight.Medium)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.entries), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${use.entries}", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            item {
                val options = listOf(R.string.trip_tab_summary, R.string.trip_tab_entries)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, label ->
                        SegmentedButton(selected = tab == i, onClick = { tab = i }, shape = SegmentedButtonDefaults.itemShape(i, options.size, WShape.segment)) { Text(stringResource(label)) }
                    }
                }
            }
            if (tab == 0) {
                // Each category: spent, and its limit if one was set (categories with a limit first).
                val spentBy = use.byCategory.toMap()
                val ids = (trip.limits.keys.filter { data.categoryById.containsKey(it) } + use.byCategory.map { it.first }).distinct()
                    .sortedWith(compareByDescending<Long> { trip.limits.containsKey(it) }.thenByDescending { spentBy[it] ?: 0L })
                if (ids.isEmpty()) item { EmptyState(Icons.Rounded.Luggage, stringResource(R.string.trip_nothing_yet)) }
                else item {
                    SectionCard {
                        SectionTitle(stringResource(R.string.trip_by_category))
                        ids.forEach { cid ->
                            val spent = spentBy[cid] ?: 0L
                            val limit = trip.limits[cid] ?: 0L
                            val cat = data.categoryById[cid]
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (cat != null) { IconBadge(CategoryIcons.get(cat.icon), Color(cat.color), size = 28.dp); Spacer(Modifier.width(10.dp)) }
                                Text(categoryLabel(ctx, data, cid), Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (limit > 0) "${formatMoney(spent, trip.currency, privacy)} / ${formatMoney(limit, trip.currency, privacy)}" else formatMoney(spent, trip.currency, privacy),
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (limit > 0) { Spacer(Modifier.height(6.dp)); LimitBar(spent, limit) }
                        }
                    }
                }
            } else {
                if (entries.isEmpty()) item { EmptyState(Icons.Rounded.Luggage, stringResource(R.string.trip_no_entries)) }
                entries.groupBy { it.date }.forEach { (day, list) ->
                    item(key = "d$day") {
                        Text(Dates.dayHeader(ctx, day), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
                    }
                    items(list, key = { it.id }) { t -> TxRow(t, data, onClick = { onOpenTx(t.id) }) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- add / edit a trip

@Composable
fun TripEditScreen(vm: AppViewModel, id: Long, onClose: () -> Unit, onSaved: (Long) -> Unit) {
    val data by vm.data.collectAsState()
    val existing = remember(data.loaded) { data.tripById[id] }
    val scope = rememberCoroutineScope()
    val today = LocalDate.now().toEpochDay()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var start by rememberSaveable { mutableStateOf(existing?.startDate ?: today) }
    var end by rememberSaveable { mutableStateOf(existing?.endDate ?: (today + 2)) }
    var place by remember { mutableStateOf(PlaceValue(existing?.city ?: "", existing?.country?.ifBlank { null } ?: vm.lastCountry())) }
    val currencies = remember(data) { (listOf(data.mainCurrency) + data.accounts.filter { !it.archived }.map { it.currency }).distinct() }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: data.mainCurrency) }
    var budgetText by rememberSaveable { mutableStateOf(existing?.budget?.takeIf { it > 0 }?.let { Money.toInput(it) } ?: "") }
    val limits = remember { mutableStateMapOf<Long, String>().apply { existing?.limits?.forEach { (k, v) -> put(k, Money.toInput(v)) } } }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var pickDates by remember { mutableStateOf(false) }
    var addLimit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }
    var assign by remember { mutableStateOf<Pair<Long, List<Long>>?>(null) } // new trip id + entries of those days
    val ctx = LocalContext.current

    fun save() {
        if (name.isBlank()) { showErrors = true; return }
        val t = Trip(
            id = existing?.id ?: 0, name = name.trim(), startDate = minOf(start, end), endDate = maxOf(start, end),
            city = place.city, country = if (place.city.isBlank()) "" else place.country, currency = currency,
            budget = Money.parse(budgetText) ?: 0L,
            limits = limits.mapNotNull { (k, v) -> Money.parse(v)?.takeIf { it > 0 }?.let { k to it } }.toMap(),
            note = note, createdAt = existing?.createdAt ?: 0L,
        )
        scope.launch {
            val newId = vm.saveTrip(t)
            // Entries of those days that are in no trip yet: offer to put them in this one.
            val loose = data.transactions.filter { it.tripId == null && it.date in t.startDate..t.endDate }.map { it.id }
            if (loose.isNotEmpty()) assign = newId to loose else onSaved(newId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                title = { Text(stringResource(if (existing != null) R.string.trip_edit else R.string.trip_new)) },
                actions = { if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.name)) },
                placeholder = { Text(stringResource(R.string.trip_name_hint)) }, singleLine = true, isError = showErrors && name.isBlank(),
                modifier = Modifier.fillMaxWidth(), shape = WShape.field, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Text(stringResource(R.string.trip_dates), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AssistChip(
                onClick = { pickDates = true },
                label = { Text("${Dates.short(minOf(start, end))} – ${Dates.short(maxOf(start, end))}") },
                leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)) },
            )
            Text(stringResource(R.string.trip_where), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            CityCountryRow(data, place, onPlace = { place = it.copy(online = false) })
            if (currencies.size > 1) {
                Text(stringResource(R.string.trip_currency), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    currencies.forEach { c -> FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) }) }
                }
            }
            app.wallettracker.ui.MoneyField(
                value = budgetText, onValueChange = { if (Money.isValidInput(it)) budgetText = it },
                label = { Text(stringResource(R.string.trip_budget)) }, suffix = { Text(Money.symbol(currency)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = WShape.field,
            )
            // Limits per category (optional): only the ones set are shown.
            Text(stringResource(R.string.trip_limits), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            limits.keys.toList().forEach { cid ->
                val cat = data.categoryById[cid] ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(CategoryIcons.get(cat.icon), Color(cat.color), size = 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(cat.displayName(ctx), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    app.wallettracker.ui.MoneyField(
                        value = limits[cid] ?: "", onValueChange = { if (Money.isValidInput(it)) limits[cid] = it },
                        suffix = { Text(Money.symbol(currency)) }, placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                        modifier = Modifier.width(130.dp), shape = WShape.field,
                    )
                    IconButton(onClick = { limits.remove(cid) }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete)) }
                }
            }
            Box {
                TextButton(onClick = { addLimit = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.trip_add_limit)) }
                DropdownMenu(expanded = addLimit, onDismissRequest = { addLimit = false }) {
                    data.categories.filter { it.kind == CategoryKind.EXPENSE && !it.archived && it.id !in limits }.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(c.displayName(ctx)) },
                            leadingIcon = { IconBadge(CategoryIcons.get(c.icon), Color(c.color), size = 24.dp) },
                            onClick = { limits[c.id] = ""; addLimit = false },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.note)) },
                modifier = Modifier.fillMaxWidth(), shape = WShape.field,
            )
            if (showErrors && name.isBlank()) Text(stringResource(R.string.trip_err_name), color = MaterialTheme.colorScheme.error)
            Button(onClick = ::save, modifier = Modifier.fillMaxWidth().height(56.dp), shape = WShape.button) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
        }
    }

    if (pickDates) {
        val st = rememberDateRangePickerState(initialSelectedStartDateMillis = start * 86_400_000L, initialSelectedEndDateMillis = end * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDates = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedStartDateMillis?.let { start = it / 86_400_000L }
                    end = st.selectedEndDateMillis?.let { it / 86_400_000L } ?: start
                    pickDates = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDates = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DateRangePicker(st, Modifier.weight(1f)) }
    }
    assign?.let { (tripId, ids) ->
        AlertDialog(
            onDismissRequest = { assign = null; onSaved(tripId) },
            title = { Text(stringResource(R.string.trip_assign_title)) },
            text = { Text(androidx.compose.ui.res.pluralStringResource(R.plurals.trip_assign_text, ids.size, ids.size)) },
            confirmButton = { TextButton(onClick = { vm.setTrip(ids, tripId); assign = null; onSaved(tripId) }) { Text(stringResource(R.string.trip_assign_yes)) } },
            dismissButton = { TextButton(onClick = { assign = null; onSaved(tripId) }) { Text(stringResource(R.string.trip_assign_no)) } },
        )
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.trip_delete_title)) },
            text = { Text(stringResource(R.string.trip_delete_text)) },
            confirmButton = { TextButton(onClick = { vm.deleteTrip(existing.id); confirmDelete = false; onClose() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
