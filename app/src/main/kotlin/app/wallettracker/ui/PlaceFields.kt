@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.wallettracker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.Geo
import app.wallettracker.domain.Suggest
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where something was bought: a city ("" if [online]) and its country. */
data class PlaceValue(val city: String = "", val country: String = "", val online: Boolean = false)

/** A city offered while typing: one of the user's own, or from the world list. */
private data class CityOption(val city: String, val country: String, val region: String, val mine: Boolean)

/** The user's own cities matching [typed] (all of them, most used first, when nothing is typed). */
private fun ownCities(data: AppData, typed: String, country: String): List<CityOption> {
    val q = Geo.norm(typed)
    class Acc(val city: String, val country: String) { var score = 0.0 }
    val m = LinkedHashMap<String, Acc>()
    data.transactions.asSequence().filter { it.city.isNotBlank() }.take(4000).forEachIndexed { i, t ->
        val k = Geo.norm(t.city)
        val match = when {
            q.isEmpty() -> 1.0
            k.startsWith(q) -> 3.0
            k.split(' ').any { it.startsWith(q) } -> 2.0
            else -> return@forEachIndexed
        }
        val a = m.getOrPut(k + "|" + t.country) { Acc(t.city.trim(), t.country) }
        a.score += match * (if (t.country == country) 2 else 1) / (1.0 + i / 100.0)
    }
    return m.values.filter { Geo.norm(it.city) != q || q.isEmpty() }.sortedByDescending { it.score }
        .map { CityOption(it.city, it.country, "", true) }
}

/** The city (or online) last used with this store, to fill in by itself. */
fun storeHome(data: AppData, store: String): PlaceValue? {
    val s = store.trim()
    if (s.isEmpty()) return null
    val t = data.transactions.firstOrNull { it.place.trim().equals(s, ignoreCase = true) && (it.online || it.city.isNotBlank()) } ?: return null
    return PlaceValue(t.city.trim(), t.country, t.online)
}

/**
 * The place block of an entry (the user's design): the city, typed by hand with quick suggestions (the
 * user's own cities first, then the world's), and next to it a small box with the country, remembered
 * for next time. "Online" (or "sito", "website"…) means bought online. Below: the store; picking a store
 * used before fills in its city.
 */
@Composable
fun PlaceBlock(
    data: AppData,
    place: PlaceValue,
    store: String,
    categoryId: Long?,
    subcategoryId: Long?,
    onPlace: (PlaceValue) -> Unit,
    onStore: (String) -> Unit,
    onCountryChosen: (String) -> Unit = {},
    showStore: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CityCountryRow(data, place, onPlace, onCountryChosen)
        if (showStore) StoreField(data, store, categoryId, subcategoryId, onStore) { picked ->
            // A store used before brings its city, unless a city is already there.
            if (place.city.isBlank() && !place.online) storeHome(data, picked)?.let { onPlace(it) }
        }
    }
}

@Composable
fun CityCountryRow(data: AppData, place: PlaceValue, onPlace: (PlaceValue) -> Unit, onCountryChosen: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(Geo.citiesReady) }
    LaunchedEffect(Unit) {
        if (!ready) { withContext(Dispatchers.Default) { runCatching { Geo.loadCities(ctx.applicationContext) } }; ready = Geo.citiesReady }
    }
    val onlineLabel = stringResource(R.string.place_online)
    var text by remember { mutableStateOf(if (place.online) onlineLabel else place.city) }
    // Follows changes made from outside (e.g. a store filling in its city).
    LaunchedEffect(place) {
        val shown = if (place.online) onlineLabel else place.city
        if (Geo.norm(shown) != Geo.norm(text) && !(place.online && Geo.isOnlineWord(text))) text = shown
    }
    var focused by remember { mutableStateOf(false) }
    var pickCountry by remember { mutableStateOf(false) }
    val options = remember(data, text, place.country, ready) {
        val q = Geo.norm(text)
        val own = ownCities(data, text, place.country)
        val world = if (q.isEmpty()) emptyList() else Geo.search(text, place.country.ifBlank { null }, 8).map { CityOption(it.name, it.country, it.region, false) }
        val seen = HashSet<String>()
        (own.take(if (q.isEmpty()) 4 else 3) + world)
            .filter { seen.add(Geo.norm(it.city) + "|" + it.country) }
            .filter { q.isEmpty() || Geo.norm(it.city) != q || it.country != place.country }
            .take(5)
    }
    val q = Geo.norm(text)
    val offerOnline = !place.online && (q.isEmpty() || listOf("online", "website", "sito", "internet").any { it.startsWith(q) })

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v
                    val online = Geo.isOnlineWord(v)
                    onPlace(PlaceValue(if (online) "" else v.trim(), place.country, online))
                },
                label = { Text(stringResource(R.string.place_city)) },
                placeholder = { Text(stringResource(R.string.place_city_hint)) },
                leadingIcon = { Icon(if (place.online) Icons.Rounded.Language else Icons.Rounded.LocationCity, null) },
                trailingIcon = {
                    if (text.isNotEmpty()) IconButton(onClick = { text = ""; onPlace(PlaceValue("", place.country, false)) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.clear))
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                shape = WShape.field,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            CountryBox(place.country, enabled = !place.online) { pickCountry = true }
        }
        AnimatedVisibility(focused && (options.isNotEmpty() || offerOnline)) {
            Surface(shape = WShape.field, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    if (offerOnline) SuggestionRow(Icons.Rounded.Language, "", onlineLabel, stringResource(R.string.place_online_hint)) {
                        text = onlineLabel
                        onPlace(PlaceValue("", place.country, true))
                    }
                    options.forEach { o ->
                        val sub = listOf(o.region, Geo.countryName(o.country)).filter { it.isNotBlank() && it != o.city }.joinToString(", ")
                        SuggestionRow(if (o.mine) Icons.Rounded.History else null, Geo.flag(o.country), o.city, sub) {
                            text = o.city
                            onPlace(PlaceValue(o.city, o.country, false))
                            if (o.country.isNotBlank()) onCountryChosen(o.country)
                        }
                    }
                }
            }
        }
    }
    if (pickCountry) {
        CountryPickerSheet(data, place.country, onDismiss = { pickCountry = false }) { cc ->
            pickCountry = false
            onPlace(place.copy(country = cc, online = false))
            onCountryChosen(cc)
        }
    }
}

@Composable
private fun SuggestionRow(icon: androidx.compose.ui.graphics.vector.ImageVector?, flag: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            flag.isNotEmpty() -> Text(flag, fontSize = 20.sp, modifier = Modifier.width(30.dp))
            icon != null -> Box(Modifier.width(30.dp)) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary) }
            else -> Spacer(Modifier.width(30.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (flag.isNotEmpty() && icon != null) Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The small box next to the city: the country's flag and code. */
@Composable
private fun CountryBox(country: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = WShape.field,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.padding(top = 8.dp).width(84.dp).height(56.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.place_country), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(
                if (!enabled) "—" else if (country.isBlank()) "＋" else "${Geo.flag(country)} $country",
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1,
            )
        }
    }
}

/** Every country with a search; the user's own countries first. */
@Composable
fun CountryPickerSheet(data: AppData, current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val all = remember { Geo.countries() }
    val mine = remember(data) {
        data.transactions.asSequence().map { it.country }.filter { it.length == 2 }.take(3000).groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(5)
    }
    val q = Geo.norm(query)
    val list = if (q.isEmpty()) (listOfNotNull(current.takeIf { it.length == 2 }) + mine + all).distinct()
        else all.filter { cc -> Geo.norm(Geo.countryName(cc)).split(' ').any { it.startsWith(q) } || Geo.norm(Geo.countryName(cc)).startsWith(q) || cc.equals(query.trim(), true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxHeight(0.85f).imePadding().padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.place_country_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                placeholder = { Text(stringResource(R.string.search_hint)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            )
            Spacer(Modifier.height(6.dp))
            LazyColumn {
                items(list, key = { it }) { cc ->
                    Row(
                        Modifier.fillMaxWidth().clip(WShape.small).clickable { onPick(cc) }.padding(horizontal = 6.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(Geo.flag(cc), fontSize = 22.sp, modifier = Modifier.width(38.dp))
                        Text(Geo.countryName(cc), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                            fontWeight = if (cc == current) FontWeight.Bold else FontWeight.Normal)
                        Text(cc, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (q.isEmpty() && cc == (listOfNotNull(current.takeIf { it.length == 2 }) + mine).distinct().lastOrNull()) HorizontalDivider()
                }
            }
        }
    }
}

/** The store, typed by hand: suggestions from stores used before appear right away (one tap fills it). */
@Composable
fun StoreField(data: AppData, store: String, categoryId: Long?, subcategoryId: Long?, onChange: (String) -> Unit, onPicked: (String) -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    val hits = remember(data, store, categoryId, subcategoryId) { Suggest.places(data, store, categoryId, subcategoryId, limit = 5, minChars = 1) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = store,
            onValueChange = { v ->
                onChange(v)
                // Typed in full, exactly as before: same as picking it.
                if (data.transactions.any { it.place.isNotBlank() && it.place.trim().equals(v.trim(), ignoreCase = true) }) onPicked(v.trim())
            },
            label = { Text(stringResource(R.string.place_store)) },
            placeholder = { Text(stringResource(R.string.place_store_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Storefront, null) },
            trailingIcon = { if (store.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            shape = WShape.field,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
        AnimatedVisibility(focused && hits.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                hits.forEach { p ->
                    SuggestionChip(
                        onClick = { onChange(p); onPicked(p) },
                        label = { Text(p, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Rounded.Storefront, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) },
                    )
                }
            }
        }
    }
}

/** "🇧🇷 Rio de Janeiro", "🌐 Online" or "". */
@Composable
fun placeLabel(city: String, country: String, online: Boolean): String = when {
    online -> "🌐 " + stringResource(R.string.place_online)
    city.isNotBlank() -> (Geo.flag(country).let { if (it.isEmpty()) "" else "$it " }) + city.trim()
    else -> ""
}
