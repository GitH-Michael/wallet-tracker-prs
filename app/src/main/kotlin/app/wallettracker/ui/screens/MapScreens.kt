@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import app.wallettracker.ui.CityCountryRow
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.PlaceValue
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.CityPin
import app.wallettracker.data.Geo
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Period
import app.wallettracker.domain.TxFilter
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.Dates
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.MapSpot
import app.wallettracker.ui.MapView
import app.wallettracker.ui.MixedTotal
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.SectionTitle
import app.wallettracker.ui.WORLD_ASPECT
import app.wallettracker.ui.WorldMap
import app.wallettracker.ui.rememberPlacedCities
import app.wallettracker.ui.rememberWorld
import app.wallettracker.ui.theme.WShape
import app.wallettracker.ui.tourTarget

/** Opens the entries of one city (or "online") in the period. */
private fun openCity(vm: AppViewModel, period: Period, key: String, onOpenFiltered: () -> Unit) {
    vm.filter.value = TxFilter(cities = setOf(key), from = period.start?.toEpochDay(), to = period.end?.toEpochDay())
    onOpenFiltered()
}

/** One city (or online) in a list: flag, name, how many entries, amount. */
@Composable
private fun CityRow(s: Calc.CitySpend, data: AppData, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(WShape.field).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val flag = Geo.flag(s.country)
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            when {
                s.key == "online" -> Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary)
                flag.isNotEmpty() -> Text(flag, fontSize = 22.sp)
                else -> Icon(Icons.Rounded.LocationOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (s.key == "online") stringResource(R.string.place_online) else s.city, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(Geo.countryName(s.country), pluralStringResource(R.plurals.map_entries, s.entries, s.entries)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        // As paid: one currency big with the main one small below; mixed: the main-currency total and each currency.
        MixedTotal(s.byCurrency.ifEmpty { mapOf(data.mainCurrency to s.amount) }, data, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

// ---------------------------------------------------------------- the card in Charts

@Composable
fun SpendingMapCard(vm: AppViewModel, data: AppData, period: Period, onOpenMap: (pin: Boolean) -> Unit, onOpenFiltered: () -> Unit, onStoreCities: () -> Unit = {}) {
    val spends = remember(data, period) { Calc.spendingByCity(data, data.transactions.filter { period.contains(it.date) }) }
    val placed = rememberPlacedCities(data, spends)
    val shapes = rememberWorld()
    val view = remember { MapView() }
    var selected by remember { mutableStateOf<String?>(null) }
    val currency = data.mainCurrency
    SectionCard(Modifier.tourTarget("charts_map")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.map_title), Modifier.weight(1f))
            TextButton(onClick = { onOpenMap(false) }) {
                Icon(Icons.Rounded.OpenInFull, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.map_open))
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(WORLD_ASPECT).clip(WShape.field)) {
            WorldMap(shapes, placed?.spots.orEmpty(), view, Modifier.fillMaxSize(), selected = selected, onSpot = { selected = it?.spend?.key })
            if (view.zoomed) {
                FilledTonalIconButton(onClick = { view.reset() }, Modifier.align(Alignment.TopEnd).padding(4.dp).size(36.dp)) {
                    Icon(Icons.Rounded.ZoomOutMap, stringResource(R.string.map_whole), Modifier.size(18.dp))
                }
            }
        }
        if (spends.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.map_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Spacer(Modifier.height(8.dp))
        // The tapped dot first, then the top cities.
        val chosen = placed?.spots?.firstOrNull { it.spend.key == selected }?.spend
        val top = spends.filter { it.key != "online" && it.key != chosen?.key }.take(if (chosen != null) 4 else 5)
        (listOfNotNull(chosen) + top).forEach { s -> CityRow(s, data) { openCity(vm, period, s.key, onOpenFiltered) } }
        placed?.online?.let { s -> CityRow(s, data) { openCity(vm, period, s.key, onOpenFiltered) } }
        val unplaced = placed?.unplaced.orEmpty()
        if (unplaced.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EditLocationAlt, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(pluralStringResource(R.plurals.map_unplaced, unplaced.size, unplaced.size), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { onOpenMap(true) }) { Text(stringResource(R.string.map_place)) }
            }
        }
        // Older entries have the store but no city: give each store its city once.
        val noCity = remember(data) { storesWithoutCity(data).size }
        if (noCity > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Storefront, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(pluralStringResource(R.plurals.store_cities_count, noCity, noCity), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onStoreCities) { Text(stringResource(R.string.store_cities_add)) }
            }
        }
    }
}

// ---------------------------------------------------------------- stores without a city

/** A store used in entries that have no city yet. */
private class StoreNoCity(val name: String, val entries: Int, val last: Long)

/** Stores of entries with no city (and not online), most used first. */
private fun storesWithoutCity(data: AppData): List<StoreNoCity> =
    data.transactions.asSequence()
        .filter { it.kind != app.wallettracker.data.TxKind.TRANSFER && it.place.isNotBlank() && it.city.isBlank() && !it.online }
        .groupBy { it.place.trim().lowercase() }
        .map { (_, l) -> StoreNoCity(l.maxBy { it.date }.place.trim(), l.size, l.maxOf { it.date }) }
        .sortedWith(compareByDescending<StoreNoCity> { it.entries }.thenByDescending { it.last })

/**
 * Entries from before cities existed have only the store. Here each store gets its city once,
 * and all its entries without a city take it (so they show on the map).
 */
@Composable
fun StoreCitiesScreen(vm: AppViewModel, onBack: () -> Unit) {
    val data by vm.data.collectAsState()
    val stores = remember(data) { storesWithoutCity(data) }
    var editing by remember { mutableStateOf<String?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.store_cities_title)) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(stringResource(R.string.store_cities_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            }
            if (data.loaded && stores.isEmpty()) item { EmptyState(Icons.Rounded.Storefront, stringResource(R.string.store_cities_done)) }
            items(stores, key = { it.name.lowercase() }) { s ->
                Row(
                    Modifier.fillMaxWidth().clip(WShape.field).clickable { editing = s.name }.padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Storefront, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            pluralStringResource(R.plurals.map_entries, s.entries, s.entries) + " · " + Dates.short(s.last),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Rounded.EditLocationAlt, stringResource(R.string.store_cities_add), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    editing?.let { store ->
        var place by remember(store) { mutableStateOf(PlaceValue("", vm.lastCountry(), false)) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(store, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.store_cities_ask), style = MaterialTheme.typography.bodyMedium)
                    CityCountryRow(data, place, onPlace = { place = it }, onCountryChosen = { vm.setLastCountry(it) })
                    app.wallettracker.ui.OnlineSwitch(place.online) { place = place.copy(online = it) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.setStoreCity(store, place.city, place.country, place.online); editing = null },
                    enabled = place.online || place.city.isNotBlank(),
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- full screen

@Composable
fun MapScreen(vm: AppViewModel, startPinning: Boolean, onBack: () -> Unit, onOpenFiltered: () -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val period by vm.chartPeriod.collectAsState()
    val spends = remember(data, period) { Calc.spendingByCity(data, data.transactions.filter { period.contains(it.date) }) }
    val placed = rememberPlacedCities(data, spends)
    val shapes = rememberWorld()
    val view = remember { MapView(cover = true) }
    var selected by remember { mutableStateOf<String?>(null) }
    // Placing cities on the map: those not in the world list, one after the other (or one chosen to correct).
    var pinning by rememberSaveable { mutableStateOf(startPinning) }
    var fix by remember { mutableStateOf<Calc.CitySpend?>(null) }
    var skipped by remember { mutableStateOf(setOf<String>()) }
    var marker by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var saving by remember { mutableStateOf<String?>(null) } // key just saved, until the data comes back
    val target = if (!pinning) null else fix ?: placed?.unplaced?.firstOrNull { it.key !in skipped && it.key != saving }
    LaunchedEffect(pinning, placed, target) { if (pinning && placed != null && target == null) { pinning = false; marker = null } }
    LaunchedEffect(placed) { saving = null }
    val currency = data.mainCurrency

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = {
                    Column {
                        Text(stringResource(R.string.map_title), maxLines = 1)
                        Text(Dates.periodLabel(ctx, period), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = { HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            WorldMap(
                shapes, placed?.spots.orEmpty(), view, Modifier.fillMaxSize(),
                selected = if (target == null) selected else null, marker = marker, panWithOneFinger = true,
                onSpot = { selected = it?.spend?.key },
                onMapTap = if (target != null) { lat, lon -> marker = lat to lon } else null,
            )
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallFloatingActionButton(onClick = { view.zoomBy(2f) }) { Icon(Icons.Rounded.Add, stringResource(R.string.map_zoom_in)) }
                SmallFloatingActionButton(onClick = { view.zoomBy(0.5f) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.map_zoom_out)) }
                if (view.zoomed) SmallFloatingActionButton(onClick = { view.reset() }) { Icon(Icons.Rounded.ZoomOutMap, stringResource(R.string.map_whole)) }
            }
            val spot: MapSpot? = placed?.spots?.firstOrNull { it.spend.key == selected }
            val unplaced = placed?.unplaced.orEmpty()
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                shape = WShape.card, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp,
            ) {
                Column(Modifier.padding(16.dp)) {
                    when {
                        target != null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.map_where_is, (Geo.flag(target.country).let { if (it.isEmpty()) "" else "$it " }) + target.city),
                                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                )
                                IconButton(onClick = { pinning = false; fix = null; marker = null }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                            }
                            Text(stringResource(R.string.map_where_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { if (fix != null) { fix = null; pinning = false } else skipped = skipped + target.key; marker = null },
                                    modifier = Modifier.weight(1f), shape = WShape.button,
                                ) { Text(stringResource(if (fix != null) R.string.cancel else R.string.map_skip)) }
                                Button(
                                    onClick = {
                                        val (lat, lon) = marker ?: return@Button
                                        vm.saveCityPin(CityPin(target.city, target.country, lat, lon))
                                        saving = target.key
                                        marker = null
                                        if (fix != null) { fix = null; pinning = false; selected = target.key }
                                    },
                                    enabled = marker != null, modifier = Modifier.weight(1f), shape = WShape.button,
                                ) { Text(stringResource(R.string.map_save_here)) }
                            }
                        }
                        spot != null -> {
                            CityRow(spot.spend, data) { openCity(vm, period, spot.spend.key, onOpenFiltered) }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = { fix = spot.spend; pinning = true; marker = null }, modifier = Modifier.weight(1f), shape = WShape.button) {
                                    Text(stringResource(R.string.map_fix), maxLines = 1)
                                }
                                Button(onClick = { openCity(vm, period, spot.spend.key, onOpenFiltered) }, modifier = Modifier.weight(1f), shape = WShape.button) {
                                    Text(stringResource(R.string.see_entries), maxLines = 1)
                                }
                            }
                        }
                        unplaced.isNotEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(pluralStringResource(R.plurals.map_unplaced, unplaced.size, unplaced.size), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { skipped = emptySet(); pinning = true }) { Text(stringResource(R.string.map_place)) }
                        }
                        placed != null && placed.spots.isEmpty() -> Text(stringResource(R.string.map_empty), style = MaterialTheme.typography.bodyMedium)
                        else -> Text(stringResource(R.string.map_tap_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
