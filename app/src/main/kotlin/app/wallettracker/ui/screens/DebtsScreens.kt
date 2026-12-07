@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.Debt
import app.wallettracker.data.DebtDirection
import app.wallettracker.data.Person
import app.wallettracker.data.Txn
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CurrencyButton
import app.wallettracker.ui.CurrencyPickerSheet
import app.wallettracker.ui.Dates
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.LabeledTotal
import app.wallettracker.ui.LabeledValue
import app.wallettracker.ui.LocalShowMain
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.PaidAmount
import app.wallettracker.ui.perCurrency
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.SectionTitle
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------------------------------------------------------------- shared bits

/** A round badge with the person's initial. */
@Composable
private fun PersonBadge(name: String, owesMe: Boolean?, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val extra = LocalExtraColors.current
    val c = when (owesMe) { true -> extra.income; false -> extra.expense; null -> MaterialTheme.colorScheme.primary }
    Box(Modifier.size(size).clip(CircleShape).background(c.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(), color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

/** "entro il 30 nov 2026" / "scaduto il 20 nov 2026" (red). */
@Composable
private fun DueLine(d: Debt) {
    val due = d.dueDate ?: return
    val late = due < LocalDate.now().toEpochDay()
    Text(
        stringResource(if (late) R.string.debt_overdue_since else R.string.debt_due_by, Dates.short(due)),
        style = MaterialTheme.typography.labelMedium,
        color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (late) FontWeight.SemiBold else FontWeight.Normal,
    )
}

/** One credit/debt: person, what for, what's left (and the due date). */
@Composable
private fun DebtRow(data: AppData, d: Debt, modifier: Modifier = Modifier) {
    val extra = LocalExtraColors.current
    val owesMe = d.direction == DebtDirection.OWED_TO_ME
    val name = data.personById[d.personId]?.name ?: "?"
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PersonBadge(name, owesMe)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (d.note.isNotBlank()) Text(d.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            PaidAmount(data.debtRemaining(d), d.currency, data, color = if (owesMe) extra.income else extra.expense, style = MaterialTheme.typography.bodyLarge)
            DueLine(d)
        }
    }
}

private fun overdueFirst(data: AppData) = compareBy<Debt> { it.dueDate ?: Long.MAX_VALUE }.thenByDescending { it.createdAt }

// ---------------------------------------------------------------- Home panel

/** Home: who owes the user money and whom the user owes; tap to open the full list. */
@Composable
fun DebtsHomeCard(data: AppData, onOpen: () -> Unit, maxRows: Int = 4) {
    val extra = LocalExtraColors.current
    val open = data.openDebts.sortedWith(overdueFirst(data))
    // As lent / borrowed, per currency (the total in the main currency only when they're mixed).
    val owed = perCurrency(open.filter { it.direction == DebtDirection.OWED_TO_ME }, { it.currency }) { data.debtRemaining(it) }
    val owe = perCurrency(open.filter { it.direction == DebtDirection.I_OWE }, { it.currency }) { data.debtRemaining(it) }
    SectionCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.debts_title), Modifier.weight(1f))
            Text(stringResource(R.string.see_all), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (open.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.debts_empty_home), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            LabeledTotal(stringResource(R.string.debts_owed_to_me), owed, data, extra.income, Modifier.weight(1f))
            LabeledTotal(stringResource(R.string.debts_i_owe), owe, data, extra.expense, Modifier.weight(1f))
        }
        open.take(maxRows).forEach { d ->
            Spacer(Modifier.height(12.dp))
            DebtRow(data, d)
        }
    }
}

// ---------------------------------------------------------------- full list

@Composable
fun DebtsScreen(vm: AppViewModel, onBack: () -> Unit, onEdit: (Long) -> Unit, onPeople: () -> Unit, onRepay: (Long) -> Unit) {
    val data by vm.data.collectAsState()
    var dir by rememberSaveable { mutableStateOf(DebtDirection.OWED_TO_ME) }
    var settling by remember { mutableStateOf<Debt?>(null) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val open = data.openDebts.filter { it.direction == dir }.sortedWith(overdueFirst(data))
    val done = data.debts.filter { it.direction == dir && it !in data.openDebts }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.debts_title)) },
                actions = {
                    IconButton(onClick = onPeople) { Icon(Icons.Rounded.Contacts, stringResource(R.string.people_title)) }
                    HideButton(Modifier.padding(end = 8.dp))
                },
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = { onEdit(0) }, shape = WShape.card) { Icon(Icons.Rounded.Add, stringResource(R.string.debt_new)) } },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val options = listOf(DebtDirection.OWED_TO_ME to R.string.debts_owed_to_me, DebtDirection.I_OWE to R.string.debts_i_owe)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { i, (d, label) ->
                        val n = data.openDebts.count { it.direction == d }
                        SegmentedButton(selected = dir == d, onClick = { dir = d }, shape = SegmentedButtonDefaults.itemShape(i, options.size, WShape.segment)) {
                            Text(stringResource(label) + if (n > 0) " ($n)" else "")
                        }
                    }
                }
            }
            if (data.loaded && open.isEmpty()) {
                item { EmptyState(Icons.Rounded.Handshake, stringResource(if (dir == DebtDirection.OWED_TO_ME) R.string.debts_none_owed else R.string.debts_none_owe)) }
            }
            items(open, key = { it.id }) { d ->
                SectionCard(Modifier.animateItem(), onClick = { onEdit(d.id) }) {
                    DebtRow(data, d)
                    val paid = data.debtPaid(d)
                    val origin = d.originTxnId?.let { data.txnById[it] }
                    if (paid > 0 || origin != null) Spacer(Modifier.height(8.dp))
                    if (paid > 0) {
                        Text(
                            stringResource(R.string.debt_paid_of, formatMoney(paid, d.currency, LocalPrivacy.current), formatMoney(d.amount, d.currency, LocalPrivacy.current)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (origin != null) {
                        Text(
                            stringResource(R.string.debt_from_entry, origin.note.ifBlank { Dates.short(origin.date) }, Dates.short(origin.date)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { settling = d }, modifier = Modifier.weight(1f), shape = WShape.button) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.debt_mark_settled), maxLines = 1)
                        }
                        FilledTonalButton(onClick = { onRepay(d.id) }, modifier = Modifier.weight(1f), shape = WShape.button) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.debt_log_repayment), maxLines = 1)
                        }
                    }
                }
            }
            if (done.isNotEmpty()) {
                item {
                    TextButton(onClick = { showDone = !showDone }) {
                        Text(stringResource(if (showDone) R.string.debts_hide_settled else R.string.debts_show_settled, done.size))
                    }
                }
                if (showDone) items(done, key = { "done${it.id}" }) { d ->
                    SectionCard(onClick = { onEdit(d.id) }) {
                        Box(Modifier.alpha(0.6f)) { DebtRow(data, d.copy(dueDate = null)) }
                        // Closed by hand with nothing recorded (e.g. before "Saldato" made the entry): one tap fixes it.
                        if (d.closed && data.debtPaid(d) == 0L) {
                            TextButton(onClick = { settling = d }, modifier = Modifier.padding(top = 4.dp)) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (d.direction == DebtDirection.OWED_TO_ME) R.string.settle_record_income else R.string.settle_record_expense))
                            }
                        }
                    }
                }
            }
        }
    }
    settling?.let { d ->
        SettleDialog(
            data, d, onDismiss = { settling = null },
            onIncome = { acc, cents, day -> vm.settleCredit(d, acc, cents, day); settling = null },
            onExpense = { settling = null; if (d.closed) vm.saveDebt(d.copy(closed = false)); onRepay(d.id) },
            onCloseOnly = { vm.saveDebt(d.copy(closed = true)); settling = null },
        )
    }
}

/**
 * "Saldato": the person paid back (or the user did). For money coming back, the entry is recorded right
 * here on the chosen account (the user's request: it must not just disappear). Money the user gave back
 * opens the usual entry screen, ready, to choose its category. "Close without money" stays for debts
 * that were forgiven.
 */
@Composable
private fun SettleDialog(
    data: AppData, d: Debt, onDismiss: () -> Unit,
    onIncome: (accountId: Long, cents: Long, day: Long) -> Unit,
    onExpense: () -> Unit,
    onCloseOnly: () -> Unit,
) {
    val name = data.personById[d.personId]?.name.orEmpty()
    val owesMe = d.direction == DebtDirection.OWED_TO_ME
    val remaining = data.debtRemaining(d).takeIf { it > 0 } ?: d.amount
    // The account the money most likely went to: the shared purchase's, else the latest one in the debt's currency.
    val origin = d.originTxnId?.let { data.txnById[it] }
    val defaultAcc = (origin?.accountId ?: origin?.splits?.maxByOrNull { it.amount }?.accountId)?.takeIf { id -> data.activeAccounts.any { it.id == id } }
        ?: data.transactions.firstOrNull { t -> t.accountId != null && data.accountById[t.accountId]?.let { !it.archived && it.currency == d.currency } == true }?.accountId
        ?: data.activeAccounts.firstOrNull { it.currency == d.currency }?.id
        ?: data.activeAccounts.firstOrNull()?.id
    var accountId by remember { mutableStateOf(defaultAcc) }
    val accCurrency = accountId?.let { data.accountById[it]?.currency } ?: d.currency
    // What's left, in the account's currency; empty (the user types it) when there's no rate to convert with.
    fun inAccount(cur: String): String = data.fx.convertOrNull(remaining, d.currency, cur)?.let { Money.toInput(it) } ?: ""
    var amountText by remember { mutableStateOf(inAccount(accCurrency)) }
    var day by remember { mutableStateOf(java.time.LocalDate.now().toEpochDay()) }
    var pickDay by remember { mutableStateOf(false) }
    val cents = Money.parse(amountText) ?: 0L

    if (!owesMe) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.settle_title_owe, name)) },
            text = { Text(stringResource(R.string.settle_text_owe)) },
            confirmButton = { TextButton(onClick = onExpense) { Text(stringResource(R.string.settle_record_expense)) } },
            dismissButton = { TextButton(onClick = onCloseOnly) { Text(stringResource(R.string.settle_close_only)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settle_title_owed, name)) },
        text = { app.wallettracker.ui.InlineKeypad {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.settle_text_owed), style = MaterialTheme.typography.bodyMedium)
                app.wallettracker.ui.MoneyField(
                    value = amountText, onValueChange = { if (Money.isValidInput(it)) amountText = it },
                    label = { Text(stringResource(R.string.amount)) }, suffix = { Text(Money.symbol(accCurrency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                )
                Text(stringResource(R.string.to_account), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.activeAccounts.forEach { a ->
                        FilterChip(
                            selected = accountId == a.id,
                            onClick = {
                                if (a.currency != accCurrency) amountText = inAccount(a.currency)
                                accountId = a.id
                            },
                            label = { Text(a.name) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val today = java.time.LocalDate.now().toEpochDay()
                    FilterChip(selected = day == today, onClick = { day = today }, label = { Text(stringResource(R.string.today)) })
                    FilterChip(selected = day != today, onClick = { pickDay = true }, label = { Text(Dates.short(day)) }, leadingIcon = { Icon(Icons.Rounded.Event, null, Modifier.size(18.dp)) })
                }
                TextButton(onClick = onCloseOnly) { Text(stringResource(R.string.settle_close_only)) }
            }
        } },
        confirmButton = {
            Button(onClick = { accountId?.let { if (cents > 0) onIncome(it, cents, day) } }, enabled = accountId != null && cents > 0, shape = WShape.button) {
                Text(stringResource(R.string.settle_record_income))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickDay) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDay = false },
            confirmButton = { TextButton(onClick = { st.selectedDateMillis?.let { day = it / 86_400_000L }; pickDay = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { pickDay = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(st) }
    }
}

// ---------------------------------------------------------------- add / edit

@Composable
private fun MoneyInput(text: String, onChange: (String) -> Unit, symbol: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    app.wallettracker.ui.MoneyField(
        value = text, onValueChange = { v -> if (Money.isValidInput(v)) onChange(v) },
        placeholder = { Text("0") }, suffix = { Text(symbol) }, isError = isError, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = WShape.field,
        modifier = modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
    )
}

/** People as chips (one or several selectable) plus "+ new person". */
@Composable
private fun PeopleChips(vm: AppViewModel, people: List<Person>, selected: Set<Long>, onToggle: (Long) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        people.forEach { p ->
            FilterChip(
                selected = p.id in selected, onClick = { onToggle(p.id) }, label = { Text(p.name) },
                leadingIcon = if (p.id in selected) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null,
            )
        }
        androidx.compose.material3.AssistChip(onClick = { adding = true }, label = { Text(stringResource(R.string.person_new)) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) })
    }
    if (adding) PersonDialog(vm, null, onDismiss = { adding = false }) { id -> adding = false; onToggle(id) }
}

@Composable
fun DebtEditScreen(vm: AppViewModel, debtId: Long, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val existing = remember { data.debts.firstOrNull { it.id == debtId } }
    var dir by rememberSaveable { mutableStateOf(existing?.direction ?: DebtDirection.OWED_TO_ME) }
    var personId by rememberSaveable { mutableStateOf(existing?.personId) }
    var amountText by rememberSaveable { mutableStateOf(existing?.amount?.let { Money.toInput(it) } ?: "") }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: data.mainCurrency) }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var due by rememberSaveable { mutableStateOf(existing?.dueDate) }
    var closed by rememberSaveable { mutableStateOf(existing?.closed ?: false) }
    var showErrors by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val amount = Money.parse(amountText)
    val ok = personId != null && amount != null && amount > 0
    // Asked the first time a due date is set, so the reminder can show up.
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun save() {
        if (!ok) { showErrors = true; return }
        vm.saveDebt(
            Debt(
                id = existing?.id ?: 0, personId = personId!!, direction = dir, amount = amount!!, currency = currency, note = note.trim(),
                dueDate = due, originTxnId = existing?.originTxnId, createdAt = existing?.createdAt ?: 0, closed = closed,
            )
        )
        if (due != null && android.os.Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) { vm.allowExternalActivity(); askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(if (existing == null) R.string.debt_new else R.string.debt_edit)) },
                actions = { IconButton(onClick = ::save) { Icon(Icons.Rounded.Check, stringResource(R.string.save)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val options = listOf(DebtDirection.OWED_TO_ME to R.string.debt_owes_me, DebtDirection.I_OWE to R.string.debt_i_owe)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { i, (d, label) ->
                    SegmentedButton(selected = dir == d, onClick = { dir = d }, shape = SegmentedButtonDefaults.itemShape(i, options.size, WShape.segment)) { Text(stringResource(label)) }
                }
            }
            Label(stringResource(R.string.debt_who))
            PeopleChips(vm, data.people, setOfNotNull(personId)) { personId = it }
            if (showErrors && personId == null) Text(stringResource(R.string.debt_pick_person), color = MaterialTheme.colorScheme.error)
            Label(stringResource(R.string.amount))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyInput(amountText, { amountText = it }, Money.symbol(currency), Modifier.weight(1f), isError = showErrors && (amount == null || amount <= 0))
                Spacer(Modifier.width(10.dp))
                CurrencyButton(currency) { pickCurrency = true }
            }
            OutlinedTextField(
                value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.debt_what_for)) },
                placeholder = { Text(stringResource(R.string.debt_what_for_hint)) }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Label(stringResource(R.string.debt_due))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickDate = true }, shape = WShape.button, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Event, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text(due?.let { Dates.short(it) } ?: stringResource(R.string.goal_no_deadline))
                }
                if (due != null) IconButton(onClick = { due = null }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) }
            }
            if (due != null) Text(stringResource(R.string.debt_due_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (existing != null) {
                val paid = data.debtPaid(existing)
                if (paid > 0) Text(stringResource(R.string.debt_paid_of, formatMoney(paid, existing.currency, LocalPrivacy.current), formatMoney(existing.amount, existing.currency, LocalPrivacy.current)))
                Row(Modifier.fillMaxWidth().clip(WShape.field).clickable { closed = !closed }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.debt_settled_by_hand), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.debt_settled_by_hand_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = closed, onCheckedChange = { closed = it })
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(onClick = ::save, Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) { Text(stringResource(R.string.save)) }
            if (existing != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    if (pickCurrency) CurrencyPickerSheet(selected = setOf(currency), onPick = { currency = it; pickCurrency = false }, onDismiss = { pickCurrency = false })
    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (due ?: LocalDate.now().plusDays(14).toEpochDay()) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { due = it / 86_400_000L }; pickDate = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.debt_delete_title)) },
            text = { Text(stringResource(R.string.debt_delete_text)) },
            confirmButton = { TextButton(onClick = { vm.deleteDebt(existing.id); confirmDelete = false; onClose() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ---------------------------------------------------------------- address book

/** The app's own "rubrica": people, their contacts, what they owe / are owed. */
@Composable
fun PeopleScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    var editing by remember { mutableStateOf<Person?>(null) }
    var adding by remember { mutableStateOf(false) }
    val extra = LocalExtraColors.current
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.people_title)) },
                actions = { HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = { adding = true }, shape = WShape.card) { Icon(Icons.Rounded.Add, stringResource(R.string.person_new)) } },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (data.loaded && data.people.isEmpty()) item { EmptyState(Icons.Rounded.Contacts, stringResource(R.string.people_empty)) }
            items(data.people, key = { it.id }) { p ->
                val mine = data.openDebts.filter { it.personId == p.id }
                // In the debts' own currency ("R$ 50 · ≈ € 8"); mixed currencies: the main-currency total and each one as lent.
                val privacy = LocalPrivacy.current
                val showMain = LocalShowMain.current
                fun total(dir: DebtDirection): String {
                    val by = perCurrency(mine.filter { it.direction == dir }, { it.currency }) { data.debtRemaining(it) }.filterValues { it > 0 }
                    return when {
                        by.isEmpty() -> ""
                        by.size == 1 -> by.entries.first().let { (cur, v) ->
                            formatMoney(v, cur, privacy) + (data.fx.toMainOrNull(v, cur)?.takeIf { showMain && cur != data.mainCurrency }
                                ?.let { " · ≈ " + formatMoney(it, data.mainCurrency, privacy) } ?: "")
                        }
                        else -> formatMoney(by.entries.sumOf { (cur, v) -> data.fx.toMain(v, cur) }, data.mainCurrency, privacy) +
                            " (" + by.entries.joinToString(" + ") { (cur, v) -> formatMoney(v, cur, privacy) } + ")"
                    }
                }
                val owesMe = total(DebtDirection.OWED_TO_ME)
                val iOwe = total(DebtDirection.I_OWE)
                SectionCard(onClick = { editing = p }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PersonBadge(p.name, null, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            val contact = listOf(p.phone, p.email).filter { it.isNotBlank() }.joinToString(" · ")
                            if (contact.isNotEmpty()) Text(contact, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (owesMe.isNotEmpty()) Text(stringResource(R.string.person_owes_you, owesMe), color = extra.income, style = MaterialTheme.typography.bodyMedium)
                            if (iOwe.isNotEmpty()) Text(stringResource(R.string.person_you_owe, iOwe), color = extra.expense, style = MaterialTheme.typography.bodyMedium)
                        }
                        // Contact them with the phone's own apps (only what was filled in).
                        if (p.phone.isNotBlank()) {
                            IconButton(onClick = { runCatching { vm.allowExternalActivity(); ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${p.phone}"))) } }) { Icon(Icons.Rounded.Call, stringResource(R.string.person_call)) }
                            IconButton(onClick = { runCatching { vm.allowExternalActivity(); ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${p.phone}"))) } }) { Icon(Icons.Rounded.Sms, stringResource(R.string.person_message)) }
                        }
                        if (p.email.isNotBlank()) {
                            IconButton(onClick = { runCatching { vm.allowExternalActivity(); ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${p.email}"))) } }) { Icon(Icons.Rounded.Email, stringResource(R.string.person_email)) }
                        }
                    }
                }
            }
        }
    }
    if (adding) PersonDialog(vm, null, onDismiss = { adding = false }) { adding = false }
    editing?.let { p -> PersonDialog(vm, p, onDismiss = { editing = null }) { editing = null } }
}

/** Add or edit a person: name, phone, e-mail, note; or pick one from the phone's contacts. */
@Composable
fun PersonDialog(vm: AppViewModel, initial: Person?, onDismiss: () -> Unit, onSaved: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    // The phone's contact picker: only the contact chosen is shared with the app (no contacts permission).
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { if (name.isBlank()) name = it }
                    c.getString(1)?.let { phone = it }
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.person_new else R.string.person_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    vm.allowExternalActivity()
                    runCatching { pick.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
                }, shape = WShape.button, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Contacts, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.person_from_contacts))
                }
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(phone, { phone = it }, label = { Text(stringResource(R.string.person_phone)) }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(email, { email = it }, label = { Text(stringResource(R.string.person_email_field)) }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note)) }, singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.person_private_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (initial != null) TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                scope.launch { onSaved(vm.savePerson(Person(initial?.id ?: 0, name.trim(), phone.trim(), email.trim(), note.trim(), initial?.createdAt ?: 0))) }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.person_delete_title, initial.name)) },
            text = { Text(stringResource(R.string.person_delete_text)) },
            confirmButton = { TextButton(onClick = { vm.deletePerson(initial.id); confirmDelete = false; onDismiss() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- split a purchase

/**
 * Split a purchase among people. Everyone starts with an equal share (counting yours if you pay your
 * part too); any share can be changed by hand. "Your share" is what's left; shares can't add up to more
 * than the purchase.
 */
@Composable
fun SplitDialog(vm: AppViewModel, t: Txn, onDismiss: () -> Unit) {
    val data by vm.data.collectAsState()
    val chosen = remember { mutableStateListOf<Long>() }
    val texts = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    val edited = remember { mutableStateListOf<Long>() }
    var includeMe by remember { mutableStateOf(true) }
    val cur = data.currencyOf(t)
    val privacy = LocalPrivacy.current

    /** Equal shares for everyone not changed by hand, from what's left after the hand-made ones. */
    fun redistribute() {
        val fixed = edited.filter { it in chosen }.sumOf { Money.parse(texts[it] ?: "") ?: 0L }
        val free = chosen.filter { it !in edited }
        val parts = free.size + if (includeMe) 1 else 0
        if (parts == 0) return
        val each = ((t.amount - fixed).coerceAtLeast(0) + parts / 2) / parts
        free.forEach { texts[it] = Money.toInput(each) }
    }

    val shares = chosen.associateWith { Money.parse(texts[it] ?: "") ?: 0L }
    val othersTotal = shares.values.sum()
    val mine = t.amount - othersTotal
    val tooMuch = othersTotal > t.amount
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.split_title)) },
        text = { app.wallettracker.ui.InlineKeypad {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.split_total, formatMoney(t.amount, cur, privacy)),
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                )
                Text(stringResource(R.string.split_with), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PeopleChips(vm, data.people, chosen.toSet()) { id ->
                    if (id in chosen) { chosen.remove(id); edited.remove(id); texts.remove(id) } else chosen.add(id)
                    redistribute()
                }
                Row(Modifier.fillMaxWidth().clip(WShape.field).clickable { includeMe = !includeMe; redistribute() }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeMe, onCheckedChange = { includeMe = it; redistribute() })
                    Text(stringResource(R.string.split_include_me))
                }
                // Each person's share, editable.
                chosen.forEach { id ->
                    val name = data.personById[id]?.name ?: "?"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PersonBadge(name, true, 32.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MoneyInput(
                            texts[id] ?: "",
                            { v -> texts[id] = v; if (id !in edited) edited.add(id); redistribute() },
                            Money.symbol(cur), Modifier.width(140.dp), isError = tooMuch,
                        )
                    }
                }
                if (chosen.isNotEmpty()) {
                    Text(
                        if (tooMuch) stringResource(R.string.split_too_much)
                        else stringResource(R.string.split_mine, formatMoney(mine.coerceAtLeast(0), cur, privacy), formatMoney(othersTotal, cur, privacy)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (tooMuch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty() && !tooMuch && shares.values.all { it > 0 }, onClick = { vm.splitExpense(t.id, shares, null); onDismiss() }) {
                Text(stringResource(R.string.split_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}