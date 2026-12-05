@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.Currencies
import app.wallettracker.data.Defaults
import app.wallettracker.data.Goal
import app.wallettracker.domain.Calc
import app.wallettracker.domain.GoalProgress
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CurrencyButton
import app.wallettracker.ui.CurrencyPickerSheet
import app.wallettracker.ui.Dates
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy
import app.wallettracker.ui.theme.WShape

// ---------------------------------------------------------------- list

/** Settings → Data → Savings goals (also opened from the Home card). */
@Composable
fun GoalsScreen(vm: AppViewModel, onBack: () -> Unit, onEdit: (Long) -> Unit) {
    val data by vm.data.collectAsState()
    val balances = remember(data) { Calc.balances(data) }
    var moving by remember { mutableStateOf<Pair<Goal, Boolean>?>(null) } // goal, true = add / false = take
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.goals)) },
                actions = { HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEdit(0) }, shape = WShape.card) { Icon(Icons.Rounded.Add, stringResource(R.string.goal_new)) }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (data.loaded && data.goals.isEmpty()) {
                item { EmptyState(Icons.Rounded.Savings, stringResource(R.string.goals_empty)) }
            }
            items(data.goals, key = { it.id }) { g ->
                GoalCard(
                    g, Calc.goalProgress(data, g, balances), data,
                    onClick = { onEdit(g.id) },
                    onAdd = { moving = g to true },
                    onTake = { moving = g to false },
                )
            }
        }
    }
    moving?.let { (g, add) ->
        MoneyDialog(
            title = stringResource(if (add) R.string.goal_add_title else R.string.goal_take_title, g.name),
            currency = g.currency,
            onDismiss = { moving = null },
        ) { cents ->
            vm.addToGoal(g.id, if (add) cents else -cents)
            moving = null
        }
    }
}

/** One goal: name, progress bar, saved / target, and what it takes to get there on time. */
@Composable
fun GoalCard(g: Goal, p: GoalProgress, data: AppData, onClick: () -> Unit, onAdd: () -> Unit, onTake: () -> Unit) {
    val extra = LocalExtraColors.current
    val privacy = LocalPrivacy.current
    val color = Color(g.color)
    val account = g.accountId?.let { data.accountById[it] }
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Savings, color, size = 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(g.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        account != null -> stringResource(R.string.goal_from_account, account.name)
                        g.deadline != null -> stringResource(R.string.goal_by_date, Dates.short(g.deadline))
                        else -> stringResource(R.string.goal_by_hand)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("${(p.fraction * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
        }
        Spacer(Modifier.height(14.dp))
        LinearProgressIndicator(
            progress = { p.fraction },
            modifier = Modifier.fillMaxWidth().height(12.dp),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoneyText(p.saved, g.currency, fontWeight = FontWeight.SemiBold)
            Text(" / ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            MoneyText(g.target, g.currency, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // What's next: reached, how much per month, or late.
        val status = when {
            p.left == 0L -> stringResource(R.string.goal_reached) to extra.income
            p.late -> stringResource(R.string.goal_late, formatMoney(p.left, g.currency, privacy)) to extra.expense
            p.perMonth != null && p.monthsLeft != null ->
                androidx.compose.ui.res.pluralStringResource(R.plurals.goal_per_month, p.monthsLeft.toInt(), formatMoney(p.perMonth, g.currency, privacy), p.monthsLeft.toInt()) to
                    MaterialTheme.colorScheme.onSurfaceVariant
            else -> stringResource(R.string.goal_left, formatMoney(p.left, g.currency, privacy)) to MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(status.first, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = status.second, fontWeight = FontWeight.Medium)
        // Put money aside / take it back (only when counted by hand: an account's balance moves by itself).
        if (account == null) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onTake, enabled = p.saved > 0, modifier = Modifier.weight(1f), shape = WShape.button) {
                    Icon(Icons.Rounded.Remove, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.goal_take))
                }
                FilledTonalButton(onClick = onAdd, modifier = Modifier.weight(1f), shape = WShape.button) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.goal_add))
                }
            }
        }
    }
}

/** Asks for an amount (to put aside or take back). */
@Composable
private fun MoneyDialog(title: String, currency: String, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    var text by remember { mutableStateOf("") }
    val cents = Money.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { app.wallettracker.ui.InlineKeypad { AmountInput(text, { text = it }, Money.symbol(currency)) } },
        confirmButton = { TextButton(onClick = { cents?.let(onConfirm) }, enabled = cents != null && cents > 0) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun AmountInput(text: String, onChange: (String) -> Unit, symbol: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    app.wallettracker.ui.MoneyField(
        value = text,
        onValueChange = { v -> if (Money.isValidInput(v)) onChange(v) },
        placeholder = { Text("0") },
        suffix = { Text(symbol) },
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        shape = WShape.field,
        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
    )
}

// ---------------------------------------------------------------- edit

/** Create or change a goal: name, amount, how it's counted (by hand or an account's balance), deadline, colour. */
@Composable
fun GoalEditScreen(vm: AppViewModel, goalId: Long, onClose: () -> Unit) {
    val data by vm.data.collectAsState()
    val existing = remember { data.goals.firstOrNull { it.id == goalId } }
    val accounts = data.accounts.filter { !it.archived }

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var targetText by rememberSaveable { mutableStateOf(existing?.target?.let { Money.toInput(it) } ?: "") }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: data.mainCurrency) }
    var savedText by rememberSaveable { mutableStateOf(existing?.saved?.takeIf { it > 0 }?.let { Money.toInput(it) } ?: "") }
    var accountId by rememberSaveable { mutableStateOf(existing?.accountId) }
    var byAccount by rememberSaveable { mutableStateOf(existing?.accountId != null) }
    var deadline by rememberSaveable { mutableStateOf(existing?.deadline) }
    var color by rememberSaveable { mutableIntStateOf(existing?.color ?: Defaults.palette[(data.goals.size + 3) % Defaults.palette.size].toInt()) }
    var showErrors by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val target = Money.parse(targetText)
    val account = accountId?.let { id -> accounts.firstOrNull { it.id == id } }
    val shownCurrency = if (byAccount && account != null) account.currency else currency
    val ok = name.isNotBlank() && target != null && target > 0 && (!byAccount || account != null)

    fun save() {
        if (!ok) { showErrors = true; return }
        vm.saveGoal(
            Goal(
                id = existing?.id ?: 0, name = name.trim(), target = target ?: 0, currency = shownCurrency,
                saved = if (byAccount) existing?.saved ?: 0 else Money.parse(savedText) ?: 0,
                accountId = if (byAccount) account?.id else null,
                deadline = deadline, color = color, sort = existing?.sort ?: data.goals.size, createdAt = existing?.createdAt ?: 0,
            )
        )
        onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(if (existing == null) R.string.goal_new else R.string.goal_edit)) },
                actions = { IconButton(onClick = ::save) { Icon(Icons.Rounded.Check, stringResource(R.string.save)) } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.goal_name)) },
                placeholder = { Text(stringResource(R.string.goal_name_example)) },
                isError = showErrors && name.isBlank(), singleLine = true, modifier = Modifier.fillMaxWidth(), shape = WShape.field,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Label(stringResource(R.string.goal_target))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AmountInput(targetText, { targetText = it }, Money.symbol(shownCurrency), Modifier.weight(1f), isError = showErrors && (target == null || target <= 0))
                if (!byAccount) {
                    Spacer(Modifier.width(10.dp))
                    CurrencyButton(currency) { pickCurrency = true }
                }
            }

            Label(stringResource(R.string.goal_how))
            val modes = listOf(false to R.string.goal_mode_hand, true to R.string.goal_mode_account)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                modes.forEachIndexed { i, (acc, label) ->
                    SegmentedButton(
                        selected = byAccount == acc,
                        onClick = { byAccount = acc },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size, WShape.segment),
                    ) { Text(stringResource(label), maxLines = 1) }
                }
            }
            if (!byAccount) {
                Text(stringResource(R.string.goal_mode_hand_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Label(stringResource(R.string.goal_saved_already))
                AmountInput(savedText, { savedText = it }, Money.symbol(currency))
            } else {
                Text(stringResource(R.string.goal_mode_account_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    accounts.forEach { a ->
                        FilterChip(
                            selected = accountId == a.id,
                            onClick = { accountId = a.id },
                            label = { Text(a.name) },
                            leadingIcon = if (accountId == a.id) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null,
                        )
                    }
                }
                if (showErrors && account == null) {
                    Text(stringResource(R.string.goal_pick_account), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Label(stringResource(R.string.goal_deadline))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickDate = true }, shape = WShape.button, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Event, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(deadline?.let { Dates.short(it) } ?: stringResource(R.string.goal_no_deadline))
                }
                if (deadline != null) {
                    IconButton(onClick = { deadline = null }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) }
                }
            }

            Label(stringResource(R.string.color))
            ColorPicker(color) { color = it }

            Spacer(Modifier.height(4.dp))
            Button(onClick = ::save, Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) { Text(stringResource(R.string.save)) }
            if (existing != null) {
                TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.goal_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (pickCurrency) {
        CurrencyPickerSheet(selected = setOf(currency), onPick = { currency = it; pickCurrency = false }, onDismiss = { pickCurrency = false })
    }
    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (deadline ?: java.time.LocalDate.now().plusMonths(6).toEpochDay()) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { deadline = it / 86_400_000L }
                    pickDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.goal_delete_title, existing.name)) },
            text = { Text(stringResource(R.string.goal_delete_text)) },
            confirmButton = {
                TextButton(onClick = { vm.deleteGoal(existing.id); confirmDelete = false; onClose() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ---------------------------------------------------------------- Home card

/** Home: each goal with its bar; tap to open the goals page. */
@Composable
fun GoalsHomeCard(data: AppData, balances: Map<Long, Long>, onClick: () -> Unit, max: Int = 4) {
    SectionCard(onClick = onClick) {
        Text(stringResource(R.string.goals), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        data.goals.take(max).forEach { g ->
            val p = Calc.goalProgress(data, g, balances)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1)
                MoneyText(p.saved, g.currency, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(" / ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MoneyText(g.target, g.currency, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { p.fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = Color(g.color),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}
