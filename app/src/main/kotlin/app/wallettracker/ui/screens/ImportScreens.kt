@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.InboxItem
import app.wallettracker.data.InboxType
import app.wallettracker.data.Repository
import app.wallettracker.data.TxKind
import app.wallettracker.data.statements.StatementLine
import app.wallettracker.data.statements.ColumnMapping
import app.wallettracker.data.statements.StatementDates
import app.wallettracker.data.statements.TableImport
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Decision
import app.wallettracker.domain.ImportLine
import app.wallettracker.domain.ImportPlanner
import app.wallettracker.domain.Suggestion
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CategoryFields
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.Dates
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.Sign
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.displayName
import app.wallettracker.ui.kindLabel
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.launch
import kotlin.math.abs

// ======================================================================== import

/**
 * Bank statement import: choose a file, check which account it is, review every line (the user's
 * choice: full control), then import. Undecided lines go to "Da gestire".
 */
@Composable
fun ImportScreen(vm: AppViewModel, onBack: () -> Unit, onOpenInbox: () -> Unit, check: Boolean = false, onOpenTx: (Long) -> Unit = {}) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val session by vm.importSession.collectAsState()
    val columnsStep by vm.importColumns.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Repository.ImportResult?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    var onlyAttention by remember { mutableStateOf(false) }
    val notRecognised = stringResource(R.string.import_not_recognised)
    // Opened to check an account against a statement: the next file is read for that.
    LaunchedEffect(check) { if (check && vm.importSession.value == null) vm.checkingStatement = true }
    val checking = session?.check ?: check
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            loading = true
            scope.launch {
                val err = vm.loadStatement(uri)
                loading = false
                if (err != null) snackbar.showSnackbar(notRecognised)
            }
        }
    }
    val close = { vm.clearImport(); onBack() }
    BackHandler(onBack = { if (columnsStep != null) vm.cancelColumns() else close() })
    val noLines = stringResource(R.string.col_preview_none)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(if (checking) R.string.check_title else R.string.import_title)) },
                actions = { app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (columnsStep != null) return@Scaffold
            val s = session ?: return@Scaffold
            if (s.check) return@Scaffold
            val included = s.lines.filter { it.include }
            val ready = included.count { !ImportPlanner.needsAttention(it, data) }
            val later = included.size - ready
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    if (later > 0) {
                        Text(stringResource(R.string.import_later, later), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                    }
                    Button(
                        onClick = {
                            saving = true
                            scope.launch {
                                result = vm.applyImport()
                                saving = false
                            }
                        },
                        enabled = !saving && included.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(56.dp), shape = WShape.button,
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        else Text(stringResource(R.string.import_button, ready), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) { pad ->
        // First time a file with this layout is seen (or "Colonne" from the review): which column is what.
        columnsStep?.let { step ->
            ColumnsContent(step, data.mainCurrency, Modifier.padding(pad), onCancel = { vm.cancelColumns() }) { m ->
                if (!vm.confirmColumns(m)) scope.launch { snackbar.showSnackbar(noLines) }
            }
            return@Scaffold
        }
        val s = session
        if (s == null) {
            Column(
                Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(Modifier.height(24.dp))
                Icon(if (checking) Icons.Rounded.Balance else Icons.Rounded.UploadFile, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(if (checking) R.string.check_intro else R.string.import_intro), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Text(stringResource(R.string.import_supported), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Button(
                    onClick = { vm.allowExternalActivity(); picker.launch(arrayOf("*/*")) },
                    enabled = !loading, modifier = Modifier.fillMaxWidth().height(56.dp), shape = WShape.button,
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    else Text(stringResource(R.string.import_choose_file), style = MaterialTheme.typography.titleMedium)
                }
                Text(stringResource(R.string.import_private), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            return@Scaffold
        }

        if (s.check) {
            StatementCheckContent(vm, data, s, Modifier.padding(pad), onOpenTx)
            return@Scaffold
        }
        val account = data.accountById[s.plan.accountId]
        val attentionCount = s.lines.count { it.include && ImportPlanner.needsAttention(it, data) }
        val shown = if (onlyAttention) s.lines.filter { ImportPlanner.needsAttention(it, data) } else s.lines
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountBalance, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.import_file_kind, s.statement.format), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (s.table != null) TextButton(onClick = { vm.editColumns() }) { Text(stringResource(R.string.import_change_columns)) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.import_into_account), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.activeAccounts.forEach { a ->
                            FilterChip(
                                selected = a.id == s.plan.accountId, onClick = { vm.setImportAccount(a.id) },
                                label = { Text(a.name) }, leadingIcon = { ColorDot(Color(a.color)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val p = s.plan
                    Text(
                        listOfNotNull(
                            stringResource(R.string.import_count_lines, s.lines.size),
                            p.alreadyImported.takeIf { it > 0 }?.let { stringResource(R.string.import_count_already, it) },
                            p.alreadyRecorded.takeIf { it > 0 }?.let { stringResource(R.string.import_count_recorded, it) },
                            p.pendingAtBank.takeIf { it > 0 }?.let { stringResource(R.string.import_count_pending, it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (account != null && s.lines.any { it.history }) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.import_history_note, Dates.short(account.balanceDate), account.name),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !onlyAttention, onClick = { onlyAttention = false }, label = { Text(stringResource(R.string.import_filter_all, s.lines.size)) })
                    FilterChip(
                        selected = onlyAttention, onClick = { onlyAttention = true },
                        label = { Text(stringResource(R.string.import_filter_check, attentionCount)) },
                        leadingIcon = { Icon(Icons.Rounded.Warning, null, Modifier.size(16.dp)) },
                    )
                }
            }
            items(shown, key = { it.ref }) { l ->
                ImportLineCard(
                    l, data, account?.currency ?: "EUR",
                    onToggle = { on -> vm.updateImportLine(l.ref) { it.copy(include = on) } },
                    onDecide = { d -> vm.updateImportLine(l.ref) { it.copy(decision = d) } },
                    onEdit = { editing = l.ref },
                )
            }
        }

        editing?.let { ref ->
            val l = s.lines.firstOrNull { it.ref == ref } ?: return@let
            LineEditorSheet(
                vm = vm, data = data, accountId = s.plan.accountId, amount = l.line.amount, currency = l.line.currency.ifEmpty { account?.currency ?: data.mainCurrency }, date = l.line.date,
                kind = l.kind, categoryId = l.categoryId, subcategoryId = l.subcategoryId, counterAccountId = l.counterAccountId, note = l.note,
                confirm = stringResource(R.string.ok), onDismiss = { editing = null },
            ) { kind, cat, sub, counter, note ->
                val others = vm.decideImportLine(ref, kind, cat, sub, counter, note)
                editing = null
                if (others > 0) scope.launch { snackbar.showSnackbar(ctx.getString(R.string.import_applied_similar, others)) }
            }
        }
    }

    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null; onBack() },
            title = { Text(stringResource(R.string.import_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.import_done_imported, r.imported))
                    if (r.toInbox > 0) Text(stringResource(R.string.import_done_inbox, r.toInbox))
                    if (r.historyLines > 0) Text(stringResource(R.string.import_done_history, r.historyLines))
                    if (r.balanceMismatch) Text(stringResource(R.string.import_done_mismatch), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                if (r.toInbox > 0 || r.balanceMismatch) TextButton(onClick = { result = null; onOpenInbox() }) { Text(stringResource(R.string.open_inbox)) }
                else TextButton(onClick = { result = null; onBack() }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = if (r.toInbox > 0 || r.balanceMismatch) ({ TextButton(onClick = { result = null; onBack() }) { Text(stringResource(R.string.later)) } }) else null,
        )
    }
}

@Composable
private fun ImportLineCard(
    l: ImportLine, data: AppData, currency: String,
    onToggle: (Boolean) -> Unit, onDecide: (Decision) -> Unit, onEdit: () -> Unit,
) {
    val ctx = LocalContext.current
    val extra = LocalExtraColors.current
    val attention = l.include && ImportPlanner.needsAttention(l, data)
    Card(
        onClick = onEdit, shape = WShape.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = if (attention) BorderStroke(1.5.dp, Color(0xFFFF8C00)) else app.wallettracker.ui.cardBorder(),
    ) {
        Column(Modifier.padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = l.include, onCheckedChange = onToggle)
                Column(Modifier.weight(1f)) {
                    Text(Dates.short(l.line.date), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(l.note, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                MoneyText(
                    abs(l.line.amount), currency, fontWeight = FontWeight.SemiBold,
                    sign = if (l.line.amount < 0) Sign.MINUS else Sign.PLUS,
                    color = when {
                        l.kind == TxKind.TRANSFER -> MaterialTheme.colorScheme.onSurface
                        l.line.amount < 0 -> extra.expense
                        else -> extra.income
                    },
                )
            }
            Row(Modifier.padding(start = 12.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                val (text, warn) = proposalText(l, data, ctx)
                if (warn) Icon(Icons.Rounded.Warning, null, Modifier.size(16.dp), tint = Color(0xFFFF8C00))
                else if (l.kind == TxKind.TRANSFER) Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(16.dp), tint = extra.transfer)
                Spacer(Modifier.width(6.dp))
                Text(
                    text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    color = if (warn) Color(0xFFFF8C00) else MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                suggestionLabel(l.suggestion)?.let {
                    Text(stringResource(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (l.duplicateOf != null && l.include) {
                val t = data.transactions.firstOrNull { it.id == l.duplicateOf }
                Column(Modifier.padding(start = 12.dp, top = 8.dp)) {
                    Text(
                        stringResource(R.string.import_maybe_duplicate, listOfNotNull(t?.note?.ifBlank { null }, t?.let { Dates.short(it.date) }).joinToString(" · ")),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = l.decision == Decision.SKIP, onClick = { onDecide(Decision.SKIP) }, label = { Text(stringResource(R.string.import_same_entry)) })
                        FilterChip(selected = l.decision == Decision.IMPORT, onClick = { onDecide(Decision.IMPORT) }, label = { Text(stringResource(R.string.import_anyway)) })
                    }
                }
            }
        }
    }
}

/** "Spesa › Trasporti › 🚕 Uber", "Trasferimento interno → Carta", or what's missing (warn = true). */
private fun proposalText(l: ImportLine, data: AppData, ctx: android.content.Context): Pair<String, Boolean> {
    if (l.kind == TxKind.TRANSFER) {
        val other = l.counterAccountId?.let { data.accountById[it]?.name } ?: return ctx.getString(R.string.import_need_account) to true
        val arrow = if (l.line.amount < 0) "→" else "←"
        return "${kindLabel(ctx, TxKind.TRANSFER)} $arrow $other" to false
    }
    val cat = l.categoryId?.let { data.categoryById[it] } ?: return ctx.getString(R.string.import_need_category) to true
    val subs = data.subsOf(cat.id)
    val sub = l.subcategoryId?.let { data.subcategoryById[it] }
    if (subs.isNotEmpty() && sub == null) return "${cat.displayName(ctx)} › ${ctx.getString(R.string.import_need_sub)}" to true
    return (cat.displayName(ctx) + (sub?.let { " › ${it.label(ctx)}" } ?: "")) to false
}

private fun suggestionLabel(s: Suggestion): Int? = when (s) {
    Suggestion.RULE -> R.string.sugg_rule
    Suggestion.HISTORY -> R.string.sugg_history
    Suggestion.KEYWORD -> R.string.sugg_keyword
    Suggestion.TRANSFER, Suggestion.NONE -> null
}

/** Change what a bank line is: expense/income or internal transfer, category + sub-category, or the other account. */
@Composable
private fun LineEditorSheet(
    vm: AppViewModel, data: AppData, accountId: Long?, amount: Long, currency: String, date: Long,
    kind: TxKind, categoryId: Long?, subcategoryId: Long?, counterAccountId: Long?, note: String,
    confirm: String, onDismiss: () -> Unit,
    onDone: (TxKind, Long?, Long?, Long?, String) -> Unit,
) {
    val ctx = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val plain = if (amount < 0) TxKind.EXPENSE else TxKind.INCOME
    var k by remember { mutableStateOf(kind) }
    var cat by remember { mutableStateOf(categoryId) }
    var sub by remember { mutableStateOf(subcategoryId) }
    var counter by remember { mutableStateOf(counterAccountId) }
    var text by remember { mutableStateOf(note) }
    val catKind = if (plain == TxKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val categories = data.categories.filter { it.kind == catKind && !it.archived }
    val subsHere = data.subsOf(cat)
    val valid = if (k == TxKind.TRANSFER) counter != null else cat != null && (subsHere.isEmpty() || subsHere.any { it.id == sub })

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Dates.short(date), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                MoneyText(abs(amount), currency, fontWeight = FontWeight.Bold, sign = if (amount < 0) Sign.MINUS else Sign.PLUS)
            }
            val kinds = listOf(plain, TxKind.TRANSFER)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { i, option ->
                    SegmentedButton(
                        selected = k == option, onClick = { k = option },
                        shape = SegmentedButtonDefaults.itemShape(i, kinds.size, WShape.segment),
                        icon = {}, modifier = Modifier.height(52.dp),
                    ) { Text(kindLabel(ctx, option), maxLines = 2, textAlign = TextAlign.Center) }
                }
            }
            if (k == TxKind.TRANSFER) {
                Text(
                    stringResource(if (amount < 0) R.string.to_account else R.string.from_account),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.activeAccounts.filter { it.id != accountId }.forEach { a ->
                        FilterChip(selected = counter == a.id, onClick = { counter = a.id }, label = { Text(a.name) }, leadingIcon = { ColorDot(Color(a.color)) })
                    }
                }
            } else {
                CategoryFields(
                    categories = categories, subcategories = data.subcategories, categoryId = cat, subcategoryId = sub, showErrors = false,
                    onCreateCategory = { name, names -> vm.quickAddCategory(name, catKind, names) },
                    onCreateSubcategory = { c, name, emoji, color, names -> vm.quickAddSubcategory(c, name, emoji, color, names) },
                    data = data,
                ) { c, s -> cat = c; sub = s }
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text(stringResource(R.string.note)) },
                modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Button(
                onClick = { onDone(k, cat.takeIf { k != TxKind.TRANSFER }, sub.takeIf { k != TxKind.TRANSFER }, counter.takeIf { k == TxKind.TRANSFER }, text.trim()) },
                enabled = valid, modifier = Modifier.fillMaxWidth().height(52.dp), shape = WShape.button,
            ) { Text(confirm) }
        }
    }
}

// ======================================================================== "Da gestire"

/** Everything waiting for the user's decision: bank lines not imported yet, balances different from the bank's. */
@Composable
fun InboxScreen(vm: AppViewModel, onBack: () -> Unit) {
    val data by vm.data.collectAsState()
    val scope = rememberCoroutineScope()
    var handling by remember { mutableStateOf<InboxItem?>(null) }
    val items = data.inboxOpen

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.inbox_title)) },
                actions = { app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
    ) { pad ->
        if (items.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(pad).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.Inbox, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.inbox_empty), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.id }) { item ->
                when (item.type) {
                    InboxType.BALANCE -> BalanceCard(item, data, onAlign = { vm.alignBalance(item) }, onIgnore = { vm.dismissInbox(item) })
                    InboxType.IMPORT_LINE -> InboxLineCard(item, data, onHandle = { handling = item }, onDiscard = { vm.dismissInbox(item) })
                }
            }
        }
    }

    handling?.let { item ->
        val accountId = item.accountId ?: return@let
        val currency = data.accountById[accountId]?.currency ?: "EUR"
        LineEditorSheet(
            vm = vm, data = data, accountId = accountId, amount = item.amount, currency = currency, date = item.date,
            kind = item.kind, categoryId = item.categoryId, subcategoryId = item.subcategoryId, counterAccountId = item.counterAccountId,
            note = item.description, confirm = stringResource(R.string.import_one), onDismiss = { handling = null },
        ) { kind, cat, sub, counter, note ->
            val line = ImportLine(
                ref = item.importRef ?: "inbox-${item.id}", line = StatementLine(item.date, item.amount, currency, item.description),
                kind = kind, categoryId = cat, subcategoryId = sub, counterAccountId = counter, fee = item.fee, note = note,
                suggestion = Suggestion.NONE, duplicateOf = null, history = false,
            )
            scope.launch { vm.resolveInboxLine(item, ImportPlanner.toTxn(line, accountId, data.platforms)) }
            handling = null
        }
    }
}

@Composable
private fun InboxLineCard(item: InboxItem, data: AppData, onHandle: () -> Unit, onDiscard: () -> Unit) {
    val ctx = LocalContext.current
    val currency = item.accountId?.let { data.accountById[it]?.currency } ?: "EUR"
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(Dates.short(item.date), item.accountId?.let { data.accountById[it]?.name }).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(item.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            MoneyText(abs(item.amount), currency, fontWeight = FontWeight.SemiBold, sign = if (item.amount < 0) Sign.MINUS else Sign.PLUS)
        }
        Spacer(Modifier.height(6.dp))
        val reason = when {
            item.duplicateOf != null -> data.transactions.firstOrNull { it.id == item.duplicateOf }?.let { t ->
                ctx.getString(R.string.import_maybe_duplicate, listOf(t.note.ifBlank { "—" }, Dates.short(t.date)).joinToString(" · "))
            } ?: ctx.getString(R.string.import_need_category)
            item.kind == TxKind.TRANSFER -> ctx.getString(R.string.import_need_account)
            else -> ctx.getString(R.string.import_need_category)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, null, Modifier.size(16.dp), tint = Color(0xFFFF8C00))
            Spacer(Modifier.width(6.dp))
            Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onHandle, shape = WShape.button) { Text(stringResource(R.string.inbox_handle)) }
            OutlinedButton(onClick = onDiscard, shape = WShape.button) {
                Text(stringResource(if (item.duplicateOf != null) R.string.import_same_entry else R.string.inbox_discard))
            }
        }
    }
}

@Composable
private fun BalanceCard(item: InboxItem, data: AppData, onAlign: () -> Unit, onIgnore: () -> Unit) {
    val acc = item.accountId?.let { data.accountById[it] } ?: return
    val current = Calc.balances(data)[acc.id] ?: 0L
    SectionCard {
        Text(stringResource(R.string.inbox_balance_title, acc.name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Row {
            Text(stringResource(R.string.inbox_balance_app) + " ", style = MaterialTheme.typography.bodyMedium)
            MoneyText(current, acc.currency, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Row {
            Text(stringResource(R.string.inbox_balance_bank) + " ", style = MaterialTheme.typography.bodyMedium)
            MoneyText(item.expected, acc.currency, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.inbox_balance_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAlign, shape = WShape.button) { Text(stringResource(R.string.inbox_align)) }
            OutlinedButton(onClick = onIgnore, shape = WShape.button) { Text(stringResource(R.string.inbox_ignore)) }
        }
    }
}
