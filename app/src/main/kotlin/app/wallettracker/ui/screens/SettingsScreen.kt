@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.theme.WShape
import app.wallettracker.ui.cardBorder
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material.icons.rounded.CalendarMonth
import app.wallettracker.ui.rememberExcelExport
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.BackupFrequency
import androidx.compose.foundation.layout.PaddingValues
import app.wallettracker.ui.ThemePicker
import app.wallettracker.ui.AppLanguage
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.Dates
import app.wallettracker.ui.folderLabel
import app.wallettracker.ui.rememberBackupActions
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import app.wallettracker.data.AutoBackup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Slider
import app.wallettracker.ui.TxRow
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import app.wallettracker.ui.rememberLanguageSetter
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.themeNameRes
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.draw.rotate
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.TouchApp
import app.wallettracker.ui.tourTarget
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The project's public page: the source code, issues and releases. */
const val SOURCE_URL = "https://github.com/Mirage-44/wallet-tracker"

/** "17 nov 2026, 21:30": with a single backup file, the time matters too. */
private fun backupTime(millis: Long): String {
    val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return Dates.short(t.toLocalDate().toEpochDay()) + ", " + t.format(DateTimeFormatter.ofPattern("HH:mm"))
}

data class SettingsNav(
    val back: () -> Unit,
    val accounts: () -> Unit,
    val categories: () -> Unit,
    val currencies: () -> Unit,
    val recurring: () -> Unit,
    val budget: () -> Unit,
    val security: () -> Unit,
    val summary: () -> Unit,
    val importStatement: () -> Unit = {},
    val checkStatement: () -> Unit = {},
    val inbox: () -> Unit = {},
    val entrySettings: () -> Unit = {},
    val goals: () -> Unit = {},
    val debts: () -> Unit = {},
    val people: () -> Unit = {},
    val homeLayout: () -> Unit = {},
    val guide: () -> Unit = {},
    val tour: () -> Unit = {},
)

@Composable
fun SettingsScreen(vm: AppViewModel, nav: SettingsNav) {
    val ctx = LocalContext.current
    val theme by vm.theme.collectAsState()
    val followPhone by vm.followPhone.collectAsState()
    val backupUri by vm.backupUri.collectAsState()
    val backupFrequency by vm.backupFrequency.collectAsState()
    val lastBackup by vm.lastBackup.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backup = rememberBackupActions(vm, confirmImport = true, onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } })
    val exportExcel = rememberExcelExport(vm) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
    var language by remember { mutableStateOf(AppLanguage.current(ctx)) }
    var showLanguage by remember { mutableStateOf(false) }
    var showPlatforms by remember { mutableStateOf(false) }
    val setLanguage = rememberLanguageSetter()
    // tag, name, explanation
    val languageLabels = listOf(
        Triple("", stringResource(R.string.language_system), stringResource(R.string.language_auto_hint)),
        Triple("it", "Italiano", null),
        Triple("en", "English", null),
    )
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?" }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            vm.setBackupUri(uri.toString())
        }
    }
    val backupDone = stringResource(R.string.backup_exported)
    val backupFailed = stringResource(R.string.backup_export_failed)

    val appData by vm.data.collectAsState()

    // ----- search: every setting (also those inside the sub-pages), found by its name or by related words
    var query by rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState()
    val groupY = remember { mutableMapOf<String, Int>() }
    var flash by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(flash) { if (flash != null) { delay(1600); flash = null } }
    val goToGroup: (String) -> Unit = { key ->
        query = ""
        scope.launch {
            delay(60) // let the page come back first
            scroll.animateScrollTo(groupY[key] ?: 0)
            flash = key
        }
    }
    val sData = stringResource(R.string.data)
    val sBackup = stringResource(R.string.backup)
    val sPrivacy = stringResource(R.string.privacy_security)
    val sEntries = stringResource(R.string.entries)
    val sCurrencies = stringResource(R.string.currencies)
    val sAccounts = stringResource(R.string.accounts)
    val sCategories = stringResource(R.string.categories)
    val searchIndex = listOf(
        SettingHit(stringResource(R.string.theme), stringResource(R.string.theme), "colori aspetto scuro chiaro neon colors appearance dark light", Icons.Rounded.Palette) { goToGroup("theme") },
        SettingHit(stringResource(R.string.follow_phone), stringResource(R.string.theme), "automatico telefono sistema automatic phone system dark light", Icons.Rounded.Palette) { goToGroup("theme") },
        SettingHit(stringResource(R.string.guide_title), stringResource(R.string.guide_group), "guida tutorial aiuto istruzioni come si fa spiegazione help guide how to instructions manual", Icons.AutoMirrored.Rounded.MenuBook, nav.guide),
        SettingHit(stringResource(R.string.guide_tour_title), stringResource(R.string.guide_group), "tour presentazione introduzione home pulsanti tasti tutorial intro buttons", Icons.Rounded.TouchApp, nav.tour),
        SettingHit(sAccounts, sData, "conto carta contanti saldo banca account card cash balance bank", Icons.Rounded.AccountBalanceWallet, nav.accounts),
        SettingHit(stringResource(R.string.foreign_fee_title), "$sData › $sAccounts", "commissione estero valuta percentuale carta fee abroad foreign currency percent card", Icons.Rounded.Percent, nav.accounts),
        SettingHit(sCategories, sData, "categoria sottocategoria icone colori category subcategory icons colors", Icons.Rounded.Category, nav.categories),
        SettingHit(stringResource(R.string.category_order), "$sData › $sCategories", "ordine ordina più usate alfabetico sort order most used alphabetical", Icons.Rounded.Category, nav.categories),
        SettingHit(stringResource(R.string.category_translations), "$sData › $sCategories", "traduzione traduci lingua nomi inglese italiano translation translate language names english italian", Icons.Rounded.Translate, nav.categories),
        SettingHit(stringResource(R.string.entries_look), "$sData › $sEntries", "righe riga titolo sottotitolo nota luogo layout rows line title subtitle note place", Icons.Rounded.Receipt, nav.entrySettings),
        SettingHit(stringResource(R.string.entry_scale), "$sData › $sEntries", "dimensione grandezza zoom testo size bigger smaller text", Icons.Rounded.Receipt, nav.entrySettings),
        SettingHit(stringResource(R.string.reminders_title), "$sData › $sEntries", "promemoria notifiche bollette ricorrenti avviso reminders notifications bills recurring", Icons.Rounded.Receipt, nav.entrySettings),
        SettingHit(stringResource(R.string.debt_alerts_title), "$sData › $sEntries", "promemoria scadenza scaduti notifiche avviso crediti debiti reminders overdue due notifications credits debts", Icons.Rounded.Handshake, nav.entrySettings),
        SettingHit(stringResource(R.string.recurring), sData, "ricorrenti abbonamenti bollette affitto stipendio recurring subscriptions bills rent salary", Icons.Rounded.Repeat, nav.recurring),
        SettingHit(stringResource(R.string.budget), sData, "budget limite spesa mensile limit monthly spending", Icons.Rounded.TrackChanges, nav.budget),
        SettingHit(stringResource(R.string.goals), sData, "obiettivi risparmio salvadanaio goals savings", Icons.Rounded.Savings, nav.goals),
        SettingHit(stringResource(R.string.debts_title), sData, "crediti debiti prestiti mi deve devo rimborso credits debts loans owes refund", Icons.Rounded.Handshake, nav.debts),
        SettingHit(stringResource(R.string.people_title), sData, "persone rubrica contatti amici people contacts friends address book", Icons.Rounded.Contacts, nav.people),
        SettingHit(sCurrencies, sData, "valute cambio tassi euro real dollaro currencies exchange rates", Icons.Rounded.CurrencyExchange, nav.currencies),
        SettingHit(stringResource(R.string.main_currency), "$sData › $sCurrencies", "valuta principale main currency", Icons.Rounded.CurrencyExchange, nav.currencies),
        SettingHit(stringResource(R.string.show_main_equivalent, app.wallettracker.domain.Money.symbol(appData.mainCurrency)), "$sData › $sCurrencies", "equivalente valuta pagato piccolo sotto euro real converti equivalent converted small below", Icons.Rounded.CurrencyExchange, nav.currencies),
        SettingHit(stringResource(R.string.rates_auto), "$sData › $sCurrencies", "aggiorna tassi internet bce automatic update rates ecb", Icons.Rounded.CurrencyExchange, nav.currencies),
        SettingHit(stringResource(R.string.rates_tor), "$sData › $sCurrencies", "tor orbot privacy anonimo anonymous", Icons.Rounded.CurrencyExchange, nav.currencies),
        SettingHit(stringResource(R.string.via_manage), sData, "paypal wise satispay tramite piattaforme platforms through", Icons.Rounded.SyncAlt) { showPlatforms = true },
        SettingHit(stringResource(R.string.home_layout), stringResource(R.string.tab_home), "home pannelli ordine grandezza nascondi panels order size hide layout", Icons.Rounded.Dashboard, nav.homeLayout),
        SettingHit(stringResource(R.string.backup_export), sBackup, "salva copia file export save copy", Icons.Rounded.FileUpload, backup.export),
        SettingHit(stringResource(R.string.backup_import), sBackup, "ripristina carica file restore load import", Icons.Rounded.FileDownload, backup.import),
        SettingHit(stringResource(R.string.auto_backup), sBackup, "automatico cartella giornaliero settimanale automatic folder daily weekly", Icons.Rounded.Save) { goToGroup("backup") },
        SettingHit(stringResource(R.string.import_title), stringResource(R.string.import_group), "estratto conto banca file excel statement bank", Icons.Rounded.UploadFile, nav.importStatement),
        SettingHit(stringResource(R.string.check_title), stringResource(R.string.import_group), "controlla saldo banca manca mancanti dimenticato spese estratto conto verifica reconcile check balance missing forgotten", Icons.Rounded.Balance, nav.checkStatement),
        SettingHit(stringResource(R.string.inbox_title), stringResource(R.string.import_group), "da gestire controllare doppioni inbox check duplicates", Icons.Rounded.Inbox, nav.inbox),
        SettingHit(stringResource(R.string.export_excel), stringResource(R.string.export_group), "excel foglio esporta spreadsheet export", Icons.Rounded.TableView) { exportExcel(null) },
        SettingHit(stringResource(R.string.monthly_summary), stringResource(R.string.export_group), "riepilogo mese resoconto summary month report", Icons.Rounded.CalendarMonth, nav.summary),
        SettingHit(stringResource(R.string.app_lock), sPrivacy, "pin codice blocco password sicurezza lock code security", Icons.Rounded.Lock, nav.security),
        SettingHit(stringResource(R.string.change_pin), sPrivacy, "pin codice cambia change code", Icons.Rounded.Lock, nav.security),
        SettingHit(stringResource(R.string.use_fingerprint), sPrivacy, "impronta biometria viso fingerprint biometric face", Icons.Rounded.Lock, nav.security),
        SettingHit(stringResource(R.string.start_hidden), sPrivacy, "nascondi importi occhio apertura hide amounts eye start", Icons.Rounded.Lock, nav.security),
        SettingHit(stringResource(R.string.hide_recents), sPrivacy, "app recenti quadrato anteprima schermata recent apps square preview screenshot", Icons.Rounded.Lock, nav.security),
        SettingHit(stringResource(R.string.language), stringResource(R.string.language), "lingua italiano inglese language italian english", Icons.Rounded.Translate) { showLanguage = true },
        SettingHit(stringResource(R.string.about), stringResource(R.string.about), "versione informazioni offline version info", Icons.Rounded.Info) { goToGroup("about") },

        SettingHit(stringResource(R.string.source_code), stringResource(R.string.about), "codice sorgente github licenza gpl open source libero source code license free software", Icons.Rounded.Code) { goToGroup("about") },
    )
    val hits = remember(query, searchIndex.size) { SettingHit.search(searchIndex, query) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = nav.back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.settings)) },
                actions = { HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        // Same look as always; order: theme first, then what's used most, rarely-changed things last.
        Column(Modifier.fillMaxSize().padding(pad)) {
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).tourTarget("settings_search"),
            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) }
            },
            singleLine = true,
            shape = WShape.pill,
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedBorderColor = Color.Transparent,
            ),
        )
        if (query.isNotBlank()) {
            SearchResults(hits, query)
        } else
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Group(stringResource(R.string.theme), Modifier.onGloballyPositioned { groupY["theme"] = it.positionInParent().y.toInt() }.tourTarget("settings_theme"), flash == "theme") {
                ThemePicker(theme, vm::setTheme, Modifier.padding(top = 16.dp, bottom = 6.dp), contentPadding = PaddingValues(horizontal = 12.dp), row = true)
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.theme_swipe_hint), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                    ToggleRow(stringResource(R.string.follow_phone), stringResource(R.string.follow_phone_hint), followPhone) { vm.setFollowPhone(it) }
                }
            }

            // Help: the full guide (how to do anything, step by step) and the quick tour of the Home.
            Group(stringResource(R.string.guide_group), Modifier.tourTarget("settings_guide")) {
                NavRow(Icons.AutoMirrored.Rounded.MenuBook, stringResource(R.string.guide_title), stringResource(R.string.guide_hint), nav.guide)
                NavRow(Icons.Rounded.TouchApp, stringResource(R.string.guide_tour_title), stringResource(R.string.guide_tour_hint), nav.tour)
            }

            Group(stringResource(R.string.data), Modifier.tourTarget("settings_data")) {
                NavRow(Icons.Rounded.AccountBalanceWallet, stringResource(R.string.accounts), stringResource(R.string.accounts_hint), nav.accounts)
                NavRow(Icons.Rounded.Category, stringResource(R.string.categories), stringResource(R.string.categories_hint), nav.categories)
                // Entry settings (size in the Entries tab, reminders) open in their own page.
                NavRow(Icons.Rounded.Receipt, stringResource(R.string.entries), stringResource(R.string.settings_entries_hint), nav.entrySettings)
                NavRow(Icons.Rounded.Repeat, stringResource(R.string.recurring), stringResource(R.string.recurring_hint), nav.recurring)
                NavRow(Icons.Rounded.TrackChanges, stringResource(R.string.budget), stringResource(R.string.budget_settings_hint), nav.budget)
                NavRow(Icons.Rounded.Savings, stringResource(R.string.goals), stringResource(R.string.goals_hint), nav.goals)
                NavRow(Icons.Rounded.Handshake, stringResource(R.string.debts_title), stringResource(R.string.debts_hint), nav.debts)
                NavRow(Icons.Rounded.Contacts, stringResource(R.string.people_title), stringResource(R.string.people_hint), nav.people)
                NavRow(Icons.Rounded.CurrencyExchange, stringResource(R.string.currencies), stringResource(R.string.currencies_hint), nav.currencies)
                NavRow(Icons.Rounded.SyncAlt, stringResource(R.string.via_manage), stringResource(R.string.via_manage_hint)) { showPlatforms = true }
            }

            // Which panels Home shows, and in what order.
            Group(stringResource(R.string.tab_home), Modifier.tourTarget("settings_home")) {
                NavRow(Icons.Rounded.Dashboard, stringResource(R.string.home_layout), stringResource(R.string.home_layout_hint), nav.homeLayout)
            }

            Group(stringResource(R.string.backup), Modifier.onGloballyPositioned { groupY["backup"] = it.positionInParent().y.toInt() }.tourTarget("settings_backup"), flash == "backup") {
                NavRow(Icons.Rounded.FileUpload, stringResource(R.string.backup_export), stringResource(R.string.backup_export_hint), backup.export)
                NavRow(Icons.Rounded.FileDownload, stringResource(R.string.backup_import), stringResource(R.string.backup_import_hint), backup.import)
                Column(Modifier.padding(horizontal = 16.dp)) {
                    ToggleRow(
                        stringResource(R.string.auto_backup),
                        backupUri?.let { stringResource(R.string.auto_backup_folder, folderLabel(it)) } ?: stringResource(R.string.auto_backup_hint),
                        backupUri != null,
                    ) { on -> if (on) { vm.allowExternalActivity(); folderLauncher.launch(null) } else vm.setBackupUri(null) }
                    if (backupUri != null) {
                        val freq = listOf(BackupFrequency.DAILY to R.string.daily, BackupFrequency.WEEKLY to R.string.weekly)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            freq.forEachIndexed { i, (f, label) ->
                                SegmentedButton(
                                    selected = backupFrequency == f,
                                    onClick = { vm.setBackupFrequency(f) },
                                    shape = SegmentedButtonDefaults.itemShape(i, freq.size, WShape.segment),
                                ) { Text(stringResource(label)) }
                            }
                        }
                        Text(
                            if (lastBackup > 0) stringResource(R.string.last_backup, backupTime(lastBackup)) else stringResource(R.string.no_backup_yet),
                            Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                        )
                        Text(
                            stringResource(R.string.backup_single_hint, AutoBackup.FILE_NAME),
                            Modifier.padding(top = 2.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // The main action of this section: big, filled, full width.
                        // null = idle; otherwise 0..1 through the real steps (write, check, replace).
                        var progress by remember { mutableStateOf<Float?>(null) }
                        val shown by animateFloatAsState(progress ?: 0f, tween(300), label = "backup")
                        Button(
                            onClick = {
                                progress = 0f
                                scope.launch {
                                    val ok = vm.backupNow { p -> scope.launch { progress = maxOf(progress ?: 0f, p) } }
                                    if (ok) progress = 1f
                                    delay(500) // let the bar visibly reach the end
                                    progress = null
                                    snackbar.showSnackbar(if (ok) backupDone else backupFailed)
                                }
                            },
                            enabled = progress == null,
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(56.dp),
                            shape = WShape.button,
                        ) {
                            Icon(Icons.Rounded.Save, null)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (progress != null) stringResource(R.string.backup_running, (shown * 100).toInt()) else stringResource(R.string.backup_now),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            )
                        }
                        AnimatedVisibility(progress != null) {
                            LinearProgressIndicator(
                                progress = { shown },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(8.dp),
                                strokeCap = StrokeCap.Round,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                        }
                        TextButton(
                            onClick = { vm.allowExternalActivity(); folderLauncher.launch(null) },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        ) { Text(stringResource(R.string.change_folder)) }
                    }
                }
            }

            Group(stringResource(R.string.import_group), Modifier.tourTarget("settings_import")) {
                NavRow(Icons.Rounded.UploadFile, stringResource(R.string.import_title), stringResource(R.string.import_hint), nav.importStatement)
                NavRow(Icons.Rounded.Balance, stringResource(R.string.check_title), stringResource(R.string.check_hint), nav.checkStatement)
                NavRow(Icons.Rounded.Inbox, stringResource(R.string.inbox_title), stringResource(R.string.inbox_hint, appData.inboxOpen.size), nav.inbox)
            }

            Group(stringResource(R.string.export_group)) {
                NavRow(Icons.Rounded.TableView, stringResource(R.string.export_excel), stringResource(R.string.export_excel_hint)) { exportExcel(null) }
                NavRow(Icons.Rounded.CalendarMonth, stringResource(R.string.monthly_summary), stringResource(R.string.monthly_summary_hint), nav.summary)
            }

            Group(stringResource(R.string.privacy_security), Modifier.tourTarget("settings_privacy")) {
                NavRow(Icons.Rounded.Lock, stringResource(R.string.privacy_security), stringResource(R.string.privacy_security_hint), nav.security)
            }

            // Rarely changed, so it sits near the bottom; a tap opens the choices.
            Group(stringResource(R.string.language)) {
                if (AppLanguage.supported) {
                    NavRow(Icons.Rounded.Translate, stringResource(R.string.language), languageLabels.first { it.first == language }.second) { showLanguage = true }
                } else {
                    Text(stringResource(R.string.language_follows_phone), Modifier.padding(16.dp))
                }
            }

            Group(stringResource(R.string.about), Modifier.onGloballyPositioned { groupY["about"] = it.positionInParent().y.toInt() }.tourTarget("settings_about"), flash == "about") {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.version, version)) },
                    leadingContent = { Icon(Icons.Rounded.Info, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.offline_title)) },
                    supportingContent = { Text(stringResource(R.string.offline_text)) },
                    leadingContent = { Icon(Icons.Rounded.CloudOff, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                // Free software: the code is public. Opens the project page in the phone's browser (the app itself never goes online for this).
                ListItem(
                    headlineContent = { Text(stringResource(R.string.source_code)) },
                    supportingContent = { Text(stringResource(R.string.source_code_hint, SOURCE_URL.removePrefix("https://"))) },
                    leadingContent = { Icon(Icons.Rounded.Code, null) },
                    trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(SOURCE_URL))) } },
                )
                // The cities and the world map are inside the app (no internet); their makers are credited as their licences ask.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.about_geo_title)) },
                    supportingContent = { Text(stringResource(R.string.about_geo_text)) },
                    leadingContent = { Icon(Icons.Rounded.Public, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        }
    }

    if (showPlatforms) PlatformsDialog(vm, appData.platforms) { showPlatforms = false }

    if (showLanguage) {
        AlertDialog(
            onDismissRequest = { showLanguage = false },
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    languageLabels.forEach { (tag, label, hint) ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                showLanguage = false
                                if (tag != language) {
                                    language = tag
                                    setLanguage(tag)
                                }
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = language == tag, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                                if (hint != null) {
                                    Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguage = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * Reminders for recurring entries: on/off (asks Android for permission to show notifications the
 * first time), on the day or the day before, and at what time.
 */
@Composable
private fun RemindersSettings(vm: AppViewModel, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    val on by vm.remindersOn.collectAsState()
    val daysBefore by vm.reminderDaysBefore.collectAsState()
    val time by vm.reminderTime.collectAsState()
    var pickTime by remember { mutableStateOf(false) }
    val denied = stringResource(R.string.reminders_denied)
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.setRemindersOn(true) else onMessage(denied)
    }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 12.dp)) {
        ToggleRow(stringResource(R.string.reminders_title), stringResource(R.string.reminders_hint), on) { want ->
            when {
                !want -> vm.setRemindersOn(false)
                android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED -> { vm.allowExternalActivity(); askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                else -> vm.setRemindersOn(true)
            }
        }
        // Credits/debts past their due date (uses the same daily check and time).
        val debtAlerts by vm.debtAlerts.collectAsState()
        ToggleRow(stringResource(R.string.debt_alerts_title), stringResource(R.string.debt_alerts_hint), debtAlerts) { vm.setDebtAlerts(it) }
        AnimatedVisibility(on) {
            Column(Modifier.padding(top = 8.dp)) {
                val whenOptions = listOf(0 to R.string.reminder_same_day, 1 to R.string.reminder_day_before)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    whenOptions.forEachIndexed { i, (d, label) ->
                        SegmentedButton(
                            selected = daysBefore == d,
                            onClick = { vm.setReminderDaysBefore(d) },
                            shape = SegmentedButtonDefaults.itemShape(i, whenOptions.size, WShape.segment),
                        ) { Text(stringResource(label), maxLines = 1) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.reminder_time), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    androidx.compose.material3.FilledTonalButton(onClick = { pickTime = true }, shape = WShape.button) {
                        Text("%02d:%02d".format(time / 60, time % 60), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    if (pickTime) {
        val state = androidx.compose.material3.rememberTimePickerState(time / 60, time % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text(stringResource(R.string.reminder_time)) },
            text = { androidx.compose.material3.TimePicker(state) },
            confirmButton = {
                TextButton(onClick = { vm.setReminderTime(state.hour * 60 + state.minute); pickTime = false }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Settings → Data → Movimenti: how big entries are in the Entries tab, and reminders for recurring ones. */
@Composable
fun EntrySettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val appData by vm.data.collectAsState()
    val entryScale by vm.entryScale.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.entries)) },
                actions = { HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // How entries look: a live preview of a real entry, what each line shows, and the size.
            Group(stringResource(R.string.entries_look)) {
                val rowTitle by vm.rowTitle.collectAsState()
                val rowSubtitle by vm.rowSubtitle.collectAsState()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(stringResource(R.string.entries_look_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // Preview: the newest entry, exactly as the Entries tab will show it.
                    val sample = appData.transactions.firstOrNull { it.kind != app.wallettracker.data.TxKind.TRANSFER } ?: appData.transactions.firstOrNull()
                    if (sample != null) {
                        androidx.compose.runtime.CompositionLocalProvider(app.wallettracker.ui.LocalRowLayout provides (rowTitle to rowSubtitle)) {
                            androidx.compose.material3.Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = WShape.card,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            ) { TxRow(sample, appData, onClick = {}, verticalPadding = 17.dp, scale = entryScale) }
                        }
                    }
                    val f = app.wallettracker.data.RowField.entries
                    FieldChoice(stringResource(R.string.row_title), f.filter { it != app.wallettracker.data.RowField.NONE }, rowTitle, vm::setRowTitle)
                    Spacer(Modifier.height(10.dp))
                    FieldChoice(stringResource(R.string.row_subtitle), f, rowSubtitle, vm::setRowSubtitle)
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.entry_scale), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.entry_scale_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${(entryScale * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = entryScale,
                        onValueChange = { vm.setEntryScale((it * 20).roundToInt() / 20f) },
                        valueRange = 0.8f..1.4f, steps = 11,
                    )
                }
            }
            Group(stringResource(R.string.reminders_group)) {
                RemindersSettings(vm) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
            }
        }
    }
}

/** One line of the entry row: which field it shows (chips, one selected). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FieldChoice(label: String, options: List<app.wallettracker.data.RowField>, selected: app.wallettracker.data.RowField, onPick: (app.wallettracker.data.RowField) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { f ->
            androidx.compose.material3.FilterChip(
                selected = f == selected,
                onClick = { onPick(f) },
                label = { Text(stringResource(rowFieldLabel(f))) },
                leadingIcon = if (f == selected) ({ Icon(androidx.compose.material.icons.Icons.Rounded.Done, null, Modifier.size(18.dp)) }) else null,
            )
        }
    }
}

private fun rowFieldLabel(f: app.wallettracker.data.RowField): Int = when (f) {
    app.wallettracker.data.RowField.CATEGORY -> R.string.category
    app.wallettracker.data.RowField.SUBCATEGORY -> R.string.subcategory
    app.wallettracker.data.RowField.NOTE -> R.string.note_label
    app.wallettracker.data.RowField.PLACE -> R.string.place
    app.wallettracker.data.RowField.NONE -> R.string.row_nothing
}

@Composable
private fun Group(title: String, modifier: Modifier = Modifier, highlight: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // Briefly outlined when a search result brings you here.
    val glow by animateFloatAsState(if (highlight) 1f else 0f, tween(350), label = "glow")
    Column(modifier) {
        Text(
            title,
            Modifier.padding(start = 8.dp, top = 8.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Card(
            shape = WShape.card,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = if (glow > 0f) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = glow)) else cardBorder(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

/** One setting the search can find: its name, where it is, extra words (Italian and English), and where it leads. */
private class SettingHit(val title: String, val where: String, val words: String, val icon: ImageVector, val go: () -> Unit) {
    companion object {
        private fun plain(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

        /** Every typed word must appear in the name, the place or the extra words (accents don't matter). Name matches first. */
        fun search(all: List<SettingHit>, query: String): List<SettingHit> {
            val words = plain(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return emptyList()
            return all.filter { h -> val text = plain("${h.title} ${h.where} ${h.words}"); words.all { text.contains(it) } }
                .sortedByDescending { h -> words.count { plain(h.title).contains(it) } }
        }
    }
}

@Composable
private fun SearchResults(hits: List<SettingHit>, query: String) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        if (hits.isEmpty()) {
            Text(
                stringResource(R.string.settings_search_none, query.trim()),
                Modifier.padding(horizontal = 8.dp, vertical = 24.dp),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Card(
            shape = WShape.card,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            hits.forEachIndexed { i, h ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                NavRow(h.icon, h.title, h.where, h.go)
            }
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

