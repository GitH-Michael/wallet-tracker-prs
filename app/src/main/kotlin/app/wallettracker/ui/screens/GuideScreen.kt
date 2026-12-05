@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.cardBorder
import app.wallettracker.ui.theme.WShape

/** Where a guide topic's "Apri" button leads. */
enum class GuideAction { TOUR, TOUR_ENTRIES, TOUR_CHARTS, TOUR_TRIPS, TOUR_SETTINGS, TRIPS, MAP, NEW_ENTRY, NEW_TRANSFER, ENTRIES, CHARTS, ACCOUNTS, CURRENCIES, CATEGORIES, ENTRY_SETTINGS, BUDGET, GOALS, RECURRING, DEBTS, PEOPLE, SUMMARY, IMPORT, CHECK_STATEMENT, INBOX, HOME_EDITOR, SECURITY, SETTINGS }

/** One topic of the guide: an icon, a title, the explanation (steps), and optionally where to go. */
data class GuideTopic(val id: String, val icon: ImageVector, val title: Int, val body: Int, val action: GuideAction? = null)

data class GuideSection(val title: Int, val topics: List<GuideTopic>)

/** Every topic, by section: what each part of the app does, and how to do things, step by step. */
val guideSections = listOf(
    GuideSection(R.string.guide_sec_start, listOf(
        GuideTopic("home", Icons.Rounded.Home, R.string.guide_home_title, R.string.guide_home_body, GuideAction.TOUR),
        GuideTopic("add_entry", Icons.Rounded.Add, R.string.guide_add_entry_title, R.string.guide_add_entry_body, GuideAction.NEW_ENTRY),
        GuideTopic("transfer", Icons.Rounded.SwapHoriz, R.string.guide_transfer_title, R.string.guide_transfer_body, GuideAction.NEW_TRANSFER),
        GuideTopic("edit_delete", Icons.Rounded.Edit, R.string.guide_edit_delete_title, R.string.guide_edit_delete_body, GuideAction.ENTRIES),
        GuideTopic("search_filter", Icons.Rounded.FilterList, R.string.guide_search_filter_title, R.string.guide_search_filter_body, GuideAction.ENTRIES),
        GuideTopic("place", Icons.Rounded.Place, R.string.guide_place_title, R.string.guide_place_body, GuideAction.NEW_ENTRY),
        GuideTopic("split_bill", Icons.Rounded.PieChart, R.string.guide_split_bill_title, R.string.guide_split_bill_body, GuideAction.NEW_ENTRY),
    )),
    GuideSection(R.string.guide_sec_money, listOf(
        GuideTopic("accounts", Icons.Rounded.AccountBalanceWallet, R.string.guide_accounts_title, R.string.guide_accounts_body, GuideAction.ACCOUNTS),
        GuideTopic("currencies", Icons.Rounded.CurrencyExchange, R.string.guide_currencies_title, R.string.guide_currencies_body, GuideAction.CURRENCIES),
        GuideTopic("split_accounts", Icons.AutoMirrored.Rounded.CallSplit, R.string.guide_split_accounts_title, R.string.guide_split_accounts_body, GuideAction.NEW_ENTRY),
        GuideTopic("platforms", Icons.Rounded.SyncAlt, R.string.guide_platforms_title, R.string.guide_platforms_body, GuideAction.NEW_ENTRY),
        GuideTopic("fees", Icons.Rounded.Percent, R.string.guide_fees_title, R.string.guide_fees_body, GuideAction.NEW_ENTRY),
    )),
    GuideSection(R.string.guide_sec_categories, listOf(
        GuideTopic("categories", Icons.Rounded.Category, R.string.guide_categories_title, R.string.guide_categories_body, GuideAction.CATEGORIES),
        GuideTopic("row_look", Icons.AutoMirrored.Rounded.ReceiptLong, R.string.guide_row_look_title, R.string.guide_row_look_body, GuideAction.ENTRY_SETTINGS),
    )),
    GuideSection(R.string.guide_sec_plan, listOf(
        GuideTopic("budget", Icons.Rounded.TrackChanges, R.string.guide_budget_title, R.string.guide_budget_body, GuideAction.BUDGET),
        GuideTopic("goals", Icons.Rounded.Savings, R.string.guide_goals_title, R.string.guide_goals_body, GuideAction.GOALS),
        GuideTopic("recurring", Icons.Rounded.Repeat, R.string.guide_recurring_title, R.string.guide_recurring_body, GuideAction.RECURRING),
        GuideTopic("trips", Icons.Rounded.Luggage, R.string.guide_trips_title, R.string.guide_trips_body, GuideAction.TOUR_TRIPS),
        GuideTopic("debts", Icons.Rounded.Handshake, R.string.guide_debts_title, R.string.guide_debts_body, GuideAction.DEBTS),
        GuideTopic("settle", Icons.Rounded.Payments, R.string.guide_settle_title, R.string.guide_settle_body, GuideAction.DEBTS),
        GuideTopic("split_people", Icons.Rounded.Group, R.string.guide_split_people_title, R.string.guide_split_people_body, GuideAction.ENTRIES),
        GuideTopic("people", Icons.Rounded.Contacts, R.string.guide_people_title, R.string.guide_people_body, GuideAction.PEOPLE),
    )),
    GuideSection(R.string.guide_sec_analyze, listOf(
        GuideTopic("charts", Icons.Rounded.BarChart, R.string.guide_charts_title, R.string.guide_charts_body, GuideAction.TOUR_CHARTS),
        GuideTopic("map", Icons.Rounded.Public, R.string.guide_map_title, R.string.guide_map_body, GuideAction.MAP),
        GuideTopic("summary", Icons.Rounded.TableView, R.string.guide_summary_title, R.string.guide_summary_body, GuideAction.SUMMARY),
    )),
    GuideSection(R.string.guide_sec_import, listOf(
        GuideTopic("import", Icons.Rounded.UploadFile, R.string.guide_import_title, R.string.guide_import_body, GuideAction.IMPORT),
        GuideTopic("check", Icons.Rounded.Balance, R.string.guide_check_title, R.string.guide_check_body, GuideAction.CHECK_STATEMENT),
        GuideTopic("inbox", Icons.Rounded.Inbox, R.string.guide_inbox_title, R.string.guide_inbox_body, GuideAction.INBOX),
    )),
    GuideSection(R.string.guide_sec_custom, listOf(
        GuideTopic("home_editor", Icons.Rounded.Dashboard, R.string.guide_home_editor_title, R.string.guide_home_editor_body, GuideAction.HOME_EDITOR),
        GuideTopic("themes_language", Icons.Rounded.Palette, R.string.guide_themes_language_title, R.string.guide_themes_language_body, GuideAction.SETTINGS),
        GuideTopic("settings_search", Icons.Rounded.Search, R.string.guide_settings_search_title, R.string.guide_settings_search_body, GuideAction.TOUR_SETTINGS),
    )),
    GuideSection(R.string.guide_sec_safety, listOf(
        GuideTopic("lock", Icons.Rounded.Lock, R.string.guide_lock_title, R.string.guide_lock_body, GuideAction.SECURITY),
        GuideTopic("backup", Icons.Rounded.Save, R.string.guide_backup_title, R.string.guide_backup_body, GuideAction.SETTINGS),
        GuideTopic("privacy", Icons.Rounded.Shield, R.string.guide_privacy_title, R.string.guide_privacy_body, GuideAction.SETTINGS),
    )),
)

/** Topics whose title or text contain every typed word (accents and case don't matter); title matches first. */
fun searchGuide(query: String, text: (Int) -> String): List<GuideTopic> {
    fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    // Little words that don't help ("come faccio a…", "how do I…").
    val skip = setOf(
        "come", "faccio", "posso", "fare", "per", "un", "una", "uno", "il", "lo", "la", "i", "gli", "le", "di", "del", "della", "a", "e", "o",
        "voglio", "vorrei", "devo", "dove", "cosa", "quando", "mio", "mia", "miei", "mie", "si", "che", "con", "in", "nel", "nella",
        "how", "do", "can", "to", "the", "an", "my", "i", "want", "where", "what", "when", "is", "of", "in", "on", "with",
    )
    val words = plain(query).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() && it !in skip }
    if (words.isEmpty()) return emptyList()
    // A word also matches by its start ("dividere" → "divid…", "spese" → "spes…"), so verb forms and plurals match.
    fun matches(hay: String, w: String) = hay.contains(w) || (w.length >= 5 && hay.contains(w.take(maxOf(4, w.length - 3))))
    val need = (words.size + 1) / 2 // at least half of the words
    return guideSections.flatMap { it.topics }.mapNotNull { t ->
        val title = plain(text(t.title))
        val all = title + " " + plain(text(t.body))
        val hits = words.count { matches(all, it) }
        if (hits < need) null else t to (words.count { matches(title, it) } * 3 + hits)
    }.sortedByDescending { it.second }.map { it.first }
}

/**
 * Settings → Guida: the long tutorial. A search ("Cosa vuoi fare?") finds the right topic; topics open in place
 * with the steps, and "Apri" goes straight to that part of the app. The quick tour of the Home can be replayed.
 */
@Composable
fun GuideScreen(onBack: () -> Unit, onAction: (GuideAction) -> Unit) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf(setOf<String>()) }
    val found = remember(query) { if (query.isBlank()) emptyList() else searchGuide(query) { ctx.getString(it) } }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.guide_title)) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, shape = WShape.pill,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.guide_search_label)) },
                    placeholder = { Text(stringResource(R.string.guide_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) } },
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            }
            if (query.isNotBlank()) {
                if (found.isEmpty()) {
                    item(key = "none") {
                        Text(stringResource(R.string.guide_none), Modifier.padding(8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(found, key = { "f-" + it.id }) { t -> TopicCard(t, expanded = true, onToggle = {}, onAction = onAction) }
            } else {
                item(key = "tour") {
                    Card(
                        shape = WShape.card, border = cardBorder(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(Icons.Rounded.TouchApp, MaterialTheme.colorScheme.primary, size = 44.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.guide_tour_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(stringResource(R.string.guide_tour_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            // One tour per tab, and one for Settings.
                            listOf(
                                listOf(GuideAction.TOUR to R.string.tab_home, GuideAction.TOUR_ENTRIES to R.string.tab_entries),
                                listOf(GuideAction.TOUR_CHARTS to R.string.tab_charts, GuideAction.TOUR_TRIPS to R.string.tab_trips),
                                listOf(GuideAction.TOUR_SETTINGS to R.string.settings),
                            ).forEach { pair ->
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { (a, label) ->
                                        Button(onClick = { onAction(a) }, shape = WShape.button, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                                            Text(stringResource(label), maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                guideSections.forEach { s ->
                    item(key = "s-" + s.title) {
                        Text(
                            stringResource(s.title), Modifier.padding(start = 8.dp, top = 10.dp),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    items(s.topics, key = { it.id }) { t ->
                        TopicCard(t, expanded = t.id in open, onToggle = { open = if (t.id in open) open - t.id else open + t.id }, onAction = onAction)
                    }
                }
            }
        }
    }
}

/** A topic: tap the title to open/close it; open, it shows the steps and the "Apri" button. */
@Composable
private fun TopicCard(t: GuideTopic, expanded: Boolean, onToggle: () -> Unit, onAction: (GuideAction) -> Unit) {
    Card(
        shape = WShape.card, border = cardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(t.icon, MaterialTheme.colorScheme.primary, size = 38.dp)
            Spacer(Modifier.width(14.dp))
            Text(stringResource(t.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GuideText(stringResource(t.body))
                t.action?.let { a ->
                    FilledTonalButton(onClick = { onAction(a) }, shape = WShape.button, modifier = Modifier.padding(top = 6.dp)) {
                        Text(stringResource(if (a.name.startsWith("TOUR")) R.string.guide_tour_start else R.string.guide_open))
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** The explanation: numbered steps and "•" points get their own indented line; other lines are plain text. */
@Composable
private fun GuideText(body: String) {
    body.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
        val step = Regex("^(\\d+)\\.\\s+(.*)$").find(line)
        val bullet = line.startsWith("•")
        when {
            step != null -> Row {
                Text(step.groupValues[1] + ".", Modifier.width(24.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(step.groupValues[2], style = MaterialTheme.typography.bodyMedium)
            }
            bullet -> Row {
                Text("•", Modifier.width(24.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(line.removePrefix("•").trim(), style = MaterialTheme.typography.bodyMedium)
            }
            else -> Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
