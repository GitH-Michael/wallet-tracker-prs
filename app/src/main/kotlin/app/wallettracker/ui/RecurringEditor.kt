@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui

import app.wallettracker.ui.theme.WShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.wallettracker.R
import app.wallettracker.data.Account
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.Frequency
import app.wallettracker.data.Recurring
import app.wallettracker.data.Subcategory
import app.wallettracker.data.TxKind
import app.wallettracker.domain.Money
import java.time.LocalDate

/**
 * Full-screen editor for a recurring bill or income. Used by Settings and by
 * the first-launch setup (where accounts and categories may still be drafts).
 */
@Composable
fun RecurringEditor(
    initial: Recurring?,
    accounts: List<Account>,
    categories: List<Category>,
    onSave: (Recurring) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    subcategories: List<Subcategory> = emptyList(),
) {
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(initial?.kind ?: TxKind.EXPENSE) }
    var name by remember { mutableStateOf(initial?.note ?: "") }
    var amountText by remember { mutableStateOf(initial?.let { Money.toInput(it.amount) } ?: "") }
    var categoryId by remember { mutableStateOf(initial?.categoryId) }
    var subcategoryId by remember { mutableStateOf(initial?.subcategoryId) }
    var accountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id) }
    var toAccountId by remember { mutableStateOf(initial?.toAccountId) }
    var feeText by remember { mutableStateOf(initial?.let { Money.toInput(it.fee) } ?: "") }
    var frequency by remember { mutableStateOf(initial?.frequency ?: Frequency.MONTHLY) }
    var start by remember { mutableLongStateOf(initial?.nextDate ?: LocalDate.now().toEpochDay()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var pickDate by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }

    val catKind = if (kind == TxKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
    val cats = categories.filter { it.kind == catKind && (!it.archived || it.id == categoryId) }
    val currency = accounts.find { it.id == accountId }?.currency ?: "EUR"
    val amount = Money.parse(amountText)
    val subsHere = subcategories.filter { it.categoryId == categoryId }
    val problem: Int? = when {
        amount == null || amount <= 0 -> R.string.err_amount
        kind != TxKind.TRANSFER && categoryId == null -> R.string.err_category
        kind != TxKind.TRANSFER && subsHere.isNotEmpty() && subsHere.none { it.id == subcategoryId } -> R.string.subcategory_required
        accountId == null -> R.string.err_account
        kind == TxKind.TRANSFER && (toAccountId == null || toAccountId == accountId) -> R.string.err_transfer_same
        else -> null
    }

    fun save() {
        if (problem != null || amount == null) {
            showErrors = true
            return
        }
        // Changing the date restarts the schedule from that date.
        val startChanged = initial == null || start != initial.nextDate || frequency != initial.frequency
        onSave(
            Recurring(
                id = initial?.id ?: 0, kind = kind, amount = amount,
                categoryId = if (kind == TxKind.TRANSFER) null else categoryId,
                accountId = accountId, toAccountId = if (kind == TxKind.TRANSFER) toAccountId else null,
                fee = if (kind == TxKind.TRANSFER) Money.parse(feeText) ?: 0L else 0L,
                note = name.trim(), frequency = frequency,
                startDate = if (startChanged) start else initial!!.startDate,
                nextDate = start, active = active,
                subcategoryId = if (kind == TxKind.TRANSFER) null else subcategoryId?.takeIf { s -> subsHere.any { it.id == s } },
            )
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) { app.wallettracker.ui.KeypadHost {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                    title = { Text(stringResource(if (initial == null) R.string.new_recurring else R.string.edit_recurring)) },
                    actions = {
                        if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                    },
                )
            },
        ) { pad ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TxKind.entries.forEachIndexed { i, k ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = {
                                kind = k
                                if (categories.find { it.id == categoryId }?.kind != (if (k == TxKind.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE)) {
                                    categoryId = null
                                    subcategoryId = null
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, TxKind.entries.size, WShape.segment),
                            icon = {},
                            modifier = Modifier.height(56.dp),
                        ) { Text(kindLabel(ctx, k), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge) }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.recurring_name)) },
                    placeholder = { Text(stringResource(R.string.recurring_name_hint)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                app.wallettracker.ui.MoneyField(
                    value = amountText, onValueChange = { if (Money.isValidInput(it)) amountText = it },
                    label = { Text(stringResource(R.string.amount)) }, suffix = { Text(Money.symbol(currency)) },
                    isError = showErrors && (amount == null || amount <= 0),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                )
                if (kind != TxKind.TRANSFER) {
                    CategoryFields(cats, subcategories, categoryId, subcategoryId, showErrors) { c, s ->
                        categoryId = c
                        subcategoryId = s
                    }
                }
                Label(stringResource(if (kind == TxKind.TRANSFER) R.string.from_account else if (kind == TxKind.INCOME) R.string.to_account else R.string.paid_with))
                AccountChoice(accounts, accountId) { accountId = it }
                if (kind == TxKind.TRANSFER) {
                    Label(stringResource(R.string.to_account))
                    AccountChoice(accounts, toAccountId) { toAccountId = it }
                    app.wallettracker.ui.MoneyField(
                        value = feeText, onValueChange = { if (Money.isValidInput(it)) feeText = it },
                        label = { Text(stringResource(R.string.fee)) }, suffix = { Text(Money.symbol(currency)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                    )
                }
                Label(stringResource(R.string.repeats))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Frequency.entries.forEachIndexed { i, f ->
                        SegmentedButton(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            shape = SegmentedButtonDefaults.itemShape(i, Frequency.entries.size, WShape.segment),
                        ) { Text(frequencyLabel(ctx, f), maxLines = 1) }
                    }
                }
                Label(stringResource(R.string.next_date))
                AssistChip(
                    onClick = { pickDate = true },
                    label = { Text(Dates.short(start)) },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp)) },
                )
                Text(stringResource(R.string.recurring_auto_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (initial != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.recurring_active), Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
                if (showErrors && problem != null) {
                    Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(4.dp))
                Button(onClick = ::save, Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    } }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = start * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { start = it / 86_400_000L }
                    pickDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AccountChoice(accounts: List<Account>, selected: Long?, onSelect: (Long) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        accounts.forEach { a ->
            FilterChip(
                selected = selected == a.id,
                onClick = { onSelect(a.id) },
                label = { Text(a.name) },
                leadingIcon = { ColorDot(Color(a.color)) },
            )
        }
    }
}

/** One line describing a recurring item: "Monthly · next 1 Dec 2026". */
@Composable
fun recurringSubtitle(r: Recurring): String {
    val ctx = LocalContext.current
    return "${frequencyLabel(ctx, r.frequency)} · ${stringResource(R.string.next_on, Dates.short(r.nextDate))}"
}
