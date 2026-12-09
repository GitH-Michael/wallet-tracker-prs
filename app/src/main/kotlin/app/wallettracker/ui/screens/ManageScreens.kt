@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import app.wallettracker.ui.theme.WShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import app.wallettracker.data.Subcategory
import app.wallettracker.ui.CategoryFields
import app.wallettracker.ui.SubBadge
import app.wallettracker.ui.SubcategoryDialog
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.alpha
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
import app.wallettracker.data.Account
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.Defaults
import app.wallettracker.domain.Calc
import app.wallettracker.domain.Money
import app.wallettracker.data.AccountType
import app.wallettracker.data.Currencies
import app.wallettracker.ui.AccountTypePicker
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.CurrencyButton
import app.wallettracker.ui.CurrencyPickerSheet
import app.wallettracker.ui.RateField
import app.wallettracker.ui.SignedAmountField
import app.wallettracker.ui.accountTypeIcon
import app.wallettracker.ui.parseRate
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.defaultName
import app.wallettracker.ui.displayName

// ---------------------------------------------------------------- accounts

@Composable
fun AccountsScreen(vm: AppViewModel, onBack: () -> Unit, onEdit: (Long) -> Unit) {
    val data by vm.data.collectAsState()
    val balances = remember(data) { Calc.balances(data) }
    val sorted = remember(data) { data.accounts.sortedBy { it.archived } }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.accounts)) },
                actions = { app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEdit(0) }, shape = WShape.card) {
                Icon(Icons.Rounded.Add, stringResource(R.string.add_account))
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp)) {
            items(sorted, key = { it.id }) { a ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(WShape.field)
                        .clickable { onEdit(a.id) }
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                        .alpha(if (a.archived) 0.5f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(accountTypeIcon(a.type), Color(a.color))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (a.archived) "${a.currency} · ${stringResource(R.string.archived)}" else a.currency,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MoneyText(balances[a.id] ?: 0L, a.currency, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun AccountEditScreen(vm: AppViewModel, accountId: Long, onClose: () -> Unit) {
    val data by vm.data.collectAsState()
    val existing = remember { data.accountById[accountId] }
    val balance = remember(data) { existing?.let { Calc.balances(data)[it.id] } }

    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var currency by rememberSaveable { mutableStateOf(existing?.currency ?: data.mainCurrency) }
    var startText by rememberSaveable { mutableStateOf(Money.toInput(existing?.startBalance ?: 0L)) }
    var color by rememberSaveable { mutableIntStateOf(existing?.color ?: Defaults.palette[data.accounts.size % Defaults.palette.size].toInt()) }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: AccountType.BANK) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var rateText by rememberSaveable { mutableStateOf("") }
    var feeText by rememberSaveable { mutableStateOf(existing?.foreignFeePct?.takeIf { it > 0 }?.let { app.wallettracker.ui.percentText(it) } ?: "") }
    val feePct = feeText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..20.0 }
    var correcting by remember { mutableStateOf(false) }
    var coins by remember { mutableStateOf(data.holdingsOf[accountId].orEmpty()) }
    val isCrypto = type == AccountType.CRYPTO

    val start = Money.parseSigned(startText)
    val currencyOk = Money.isValidCurrency(currency)
    // A currency without an exchange rate needs one, so the total balance stays correct.
    val rateCurrency = if (isCrypto) "EUR" else currency
    val needsRate = rateCurrency != data.mainCurrency && rateCurrency !in data.rates
    val rateOk = !needsRate || parseRate(rateText) != null
    val ok = name.isNotBlank() && isCrypto && rateOk || name.isNotBlank() && currencyOk && start != null && rateOk && (feeText.isBlank() || feePct != null)

    fun save() {
        if (!ok) {
            showErrors = true
            return
        }
        if (needsRate) parseRate(rateText)?.let { vm.setRate(rateCurrency, it) }
        if (isCrypto) {
            vm.saveCryptoAccount(
                Account(
                    id = existing?.id ?: 0, name = name.trim(), currency = "EUR", startBalance = 0L, color = color,
                    sort = existing?.sort ?: data.accounts.size, archived = archived, type = type,
                ),
                coins,
            )
            onClose()
            return
        }
        vm.saveAccount(
            Account(
                id = existing?.id ?: 0, name = name.trim(), currency = currency.uppercase(), startBalance = start ?: 0L,
                color = color, sort = existing?.sort ?: data.accounts.size, archived = archived, type = type,
                balanceDate = existing?.balanceDate ?: 0, foreignFeePct = if (feeText.isBlank()) 0.0 else feePct ?: 0.0,
            )
        )
        onClose()
    }

    EditScaffold(
        title = stringResource(if (existing == null) R.string.new_account else R.string.edit_account),
        onBack = onClose,
        onSave = ::save,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val types = when {
                existing == null -> AccountType.entries
                existing.isCrypto -> listOf(AccountType.CRYPTO)
                else -> AccountType.entries - AccountType.CRYPTO
            }
            AccountTypePicker(type, Color(color), types) { type = it }
            Spacer(Modifier.width(12.dp))
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.name)) },
                isError = showErrors && name.isBlank(), singleLine = true, modifier = Modifier.weight(1f), shape = WShape.field,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (isCrypto) CryptoCoinsSection(vm, coins, onPriced = { priced -> existing?.let { vm.saveDownloadedPrices(it.id, priced) } }) { coins = it }
        if (!isCrypto) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(stringResource(R.string.currency))
                Text(Currencies.name(currency), style = MaterialTheme.typography.bodyMedium)
            }
            CurrencyButton(currency) { pickCurrency = true }
        }
        if (needsRate) {
            RateField(data.mainCurrency, rateCurrency, rateText, isError = showErrors && parseRate(rateText) == null) { rateText = it }
        }
        if (!isCrypto) {
            Label(stringResource(R.string.starting_balance))
            SignedAmountField(startText, { startText = it }, Money.symbol(currency.takeIf { currencyOk } ?: "EUR"), Modifier.fillMaxWidth())
            Text(stringResource(R.string.starting_balance_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (existing != null && balance != null) {
                // Preview of the balance with the starting amount typed above (before saving).
                val preview = balance + ((start ?: existing.startBalance) - existing.startBalance)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.current_balance), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MoneyText(preview, existing.currency, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = { correcting = true }, shape = WShape.button, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.correct_balance))
                }
            }
            // The bank's fee on payments in another currency (only matters if this card has one).
            Label(stringResource(R.string.foreign_fee))
            app.wallettracker.ui.MoneyField(
                value = feeText, onValueChange = { v -> if (v.length <= 5 && v.all { it.isDigit() || it == ',' || it == '.' }) feeText = v },
                placeholder = { Text(stringResource(R.string.foreign_fee_none)) }, suffix = { Text("%") }, singleLine = true,
                isError = showErrors && feeText.isNotBlank() && feePct == null,
                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(), shape = WShape.field,
            )
            Text(stringResource(R.string.foreign_fee_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Label(stringResource(R.string.color))
        ColorPicker(color) { color = it }
        if (existing != null) {
            SwitchRow(stringResource(R.string.archive_account), stringResource(R.string.archive_account_hint), archived) { archived = it }
            DeleteButton { confirmDelete = true }
        }
    }

    // "What's really on the account now?" -> the starting balance is adjusted so the current balance matches.
    if (correcting && existing != null && balance != null) {
        var realText by remember { mutableStateOf(Money.toInput(balance)) }
        AlertDialog(
            onDismissRequest = { correcting = false },
            title = { Text(stringResource(R.string.correct_balance)) },
            text = { app.wallettracker.ui.InlineKeypad {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.correct_balance_text))
                    SignedAmountField(realText, { realText = it }, Money.symbol(existing.currency), Modifier.fillMaxWidth())
                }
            } },
            confirmButton = {
                TextButton(onClick = {
                    Money.parseSigned(realText)?.let { real ->
                        startText = Money.toInput(existing.startBalance + (real - balance))
                    }
                    correcting = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { correcting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (pickCurrency) {
        CurrencyPickerSheet(selected = setOf(currency), onPick = {
            currency = it
            pickCurrency = false
        }, onDismiss = { pickCurrency = false })
    }

    if (confirmDelete && existing != null) {
        val canDelete = vm.canDeleteAccount(existing.id)
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_account_title)) },
            text = { Text(stringResource(if (canDelete) R.string.delete_account_text else R.string.cannot_delete_account)) },
            confirmButton = {
                if (canDelete) {
                    TextButton(onClick = {
                        vm.deleteAccount(existing.id)
                        confirmDelete = false
                        onClose()
                    }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                } else {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.ok)) }
                }
            },
            dismissButton = if (canDelete) ({ TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }) else null,
        )
    }
}

// ---------------------------------------------------------------- categories

@Composable
fun CategoriesScreen(vm: AppViewModel, onBack: () -> Unit, onEdit: (Long, CategoryKind) -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    var kind by rememberSaveable { mutableStateOf(CategoryKind.EXPENSE) }
    val sort = app.wallettracker.ui.LocalCategorySort.current.first
    // In the order the user chose (most used, A→Z…); archived ones at the bottom.
    val list = remember(data, kind, sort) { app.wallettracker.ui.sortedCategories(data.categories.filter { it.kind == kind }, data, sort, ctx).sortedBy { it.archived } }
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.categories)) },
                actions = { app.wallettracker.ui.CategorySortButton(); app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { onEdit(0, kind) }, shape = WShape.card) {
                Icon(Icons.Rounded.Add, stringResource(R.string.add_category))
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp)) {
            item {
                val options = listOf(CategoryKind.EXPENSE to R.string.kind_expense, CategoryKind.INCOME to R.string.kind_income)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(8.dp)) {
                    options.forEachIndexed { i, (k, label) ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = { kind = k },
                            shape = SegmentedButtonDefaults.itemShape(i, options.size, WShape.segment),
                        ) { Text(stringResource(label)) }
                    }
                }
            }
            // One tap to switch every archived category back on (expenses and income).
            val archivedCount = data.categories.count { it.archived }
            if (archivedCount > 0) {
                item {
                    OutlinedButton(
                        onClick = { vm.unarchiveAllCategories() },
                        shape = WShape.button,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    ) { Text(stringResource(R.string.unarchive_all, archivedCount)) }
                }
            }
            items(list, key = { it.id }) { c ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(WShape.field)
                        .clickable { onEdit(c.id, c.kind) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .alpha(if (c.archived) 0.5f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(CategoryIcons.get(c.icon), Color(c.color))
                    Spacer(Modifier.width(14.dp))
                    Text(c.displayName(ctx), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (c.archived) {
                        Text(stringResource(R.string.archived), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // The app's own "Commissioni": used only by fees linked to a payment; it can't be changed.
            if (kind == CategoryKind.EXPENSE) {
                item(key = "fees") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconBadge(androidx.compose.material.icons.Icons.Rounded.Percent, app.wallettracker.ui.theme.LocalExtraColors.current.expense)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.fees), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.fees_locked_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(androidx.compose.material.icons.Icons.Rounded.Lock, stringResource(R.string.locked), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryEditScreen(vm: AppViewModel, categoryId: Long, kind: CategoryKind, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val existing = remember { data.categoryById[categoryId] }
    val defaultName = remember { existing?.defaultName(ctx) }

    var name by rememberSaveable { mutableStateOf(existing?.displayName(ctx) ?: "") }
    val names = app.wallettracker.ui.rememberNamesState(name, existing?.names ?: emptyMap())
    // A built-in category keeping its own name is translated by the app; any other name gets both languages.
    val custom = defaultName == null || name.trim() != defaultName
    var icon by rememberSaveable { mutableStateOf(existing?.icon ?: "category") }
    var color by rememberSaveable { mutableIntStateOf(existing?.color ?: Defaults.palette[data.categories.size % Defaults.palette.size].toInt()) }
    var archived by rememberSaveable { mutableStateOf(existing?.archived ?: false) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun save() {
        if (name.isBlank()) {
            showErrors = true
            return
        }
        // Keeping the built-in name (unchanged) keeps it translated when the language changes.
        val storedName = if (defaultName != null && name.trim() == defaultName) "" else name.trim()
        vm.saveCategory(
            Category(
                id = existing?.id ?: 0, kind = existing?.kind ?: kind, key = existing?.key, name = storedName,
                names = if (storedName.isEmpty()) emptyMap() else names.names(name),
                icon = icon, color = color, sort = existing?.sort ?: data.categories.size, archived = archived,
            )
        )
        onClose()
    }

    EditScaffold(
        title = stringResource(if (existing == null) R.string.new_category else R.string.edit_category),
        onBack = onClose,
        onSave = ::save,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(CategoryIcons.get(icon), Color(color), size = 56.dp, filled = true)
            Spacer(Modifier.width(16.dp))
            OutlinedTextField(
                value = name, onValueChange = { name = it; names.onTyped(it) }, label = { Text(stringResource(R.string.name)) },
                isError = showErrors && name.isBlank(), singleLine = true, modifier = Modifier.weight(1f), shape = WShape.field,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        }
        if (custom) app.wallettracker.ui.NameTranslation(name, names)
        Label(stringResource(R.string.subcategories))
        if (existing != null) SubcategoriesEditor(vm, existing)
        else Text(stringResource(R.string.subcategories_after_save), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Label(stringResource(R.string.icon))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryIcons.all.forEach { (key, vector) ->
                val selected = key == icon
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color(color) else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { icon = key },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(vector, null, tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Label(stringResource(R.string.color))
        ColorPicker(color) { color = it }
        if (existing != null) {
            SwitchRow(stringResource(R.string.archive_category), stringResource(R.string.archive_category_hint), archived) { archived = it }
            DeleteButton { confirmDelete = true }
        }
    }

    if (confirmDelete && existing != null) {
        val canDelete = vm.canDeleteCategory(existing.id)
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_category_title)) },
            text = { Text(stringResource(if (canDelete) R.string.delete_category_text else R.string.cannot_delete_category)) },
            confirmButton = {
                if (canDelete) {
                    TextButton(onClick = {
                        vm.deleteCategory(existing.id)
                        confirmDelete = false
                        onClose()
                    }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                } else {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.ok)) }
                }
            },
            dismissButton = if (canDelete) ({ TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }) else null,
        )
    }
}

/**
 * Sub-categories of one category: add, rename (tap), delete.
 * Deleting one that entries use warns first and lets the user choose where those entries go.
 */
@Composable
private fun SubcategoriesEditor(vm: AppViewModel, category: Category) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val subs = app.wallettracker.ui.sortedSubs(data.subsOf(category.id), data, app.wallettracker.ui.LocalCategorySort.current.first, ctx)
    var editing by remember { mutableStateOf<Subcategory?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Subcategory?>(null) }
    val exists = { n: String, except: Long -> subs.any { it.id != except && it.name.equals(n.trim(), ignoreCase = true) } }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (subs.isEmpty()) {
            Text(stringResource(R.string.no_subcategories), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        subs.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(WShape.small).clickable { editing = s }.padding(start = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SubBadge(s, category.icon, Color(s.color ?: category.color))
                Spacer(Modifier.width(12.dp))
                Text(s.label(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { deleting = s }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        OutlinedButton(onClick = { adding = true }, shape = WShape.button, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_subcategory))
        }
    }

    if (adding || editing != null) {
        val s = editing
        SubcategoryDialog(
            title = stringResource(if (s == null) R.string.add_subcategory else R.string.edit_subcategory),
            initial = s,
            categoryColor = category.color,
            categoryIcon = category.icon,
            taken = { n -> exists(n, s?.id ?: -1) },
            onDismiss = { adding = false; editing = null },
        ) { name, icon, color, names ->
            vm.saveSubcategory(
                s?.copy(name = name, icon = icon, color = color, names = names)
                    ?: Subcategory(categoryId = category.id, name = name, sort = subs.size, icon = icon, color = color, names = names)
            )
            adding = false
            editing = null
        }
    }

    deleting?.let { s ->
        val uses = remember(s.id) { vm.subcategoryUses(s.id) }
        var moveElsewhere by remember(s.id) { mutableStateOf(false) }
        var toCat by remember(s.id) { mutableStateOf<Long?>(category.id) }
        var toSub by remember(s.id) { mutableStateOf<Long?>(null) }
        val sameKind = data.categories.filter { it.kind == category.kind && !it.archived }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_subcategory_title, s.label())) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uses == 0) {
                        Text(stringResource(R.string.delete_subcategory_unused))
                    } else {
                        Text(stringResource(R.string.delete_subcategory_used, uses))
                        Row(Modifier.fillMaxWidth().clip(WShape.small).clickable { moveElsewhere = false }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = !moveElsewhere, onClick = { moveElsewhere = false })
                            Text(stringResource(R.string.move_to_category_only, category.displayName(ctx)))
                        }
                        Row(Modifier.fillMaxWidth().clip(WShape.small).clickable { moveElsewhere = true }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = moveElsewhere, onClick = { moveElsewhere = true })
                            Text(stringResource(R.string.move_to_other))
                        }
                        if (moveElsewhere) {
                            CategoryFields(
                                categories = sameKind,
                                subcategories = data.subcategories.filter { it.id != s.id },
                                categoryId = toCat, subcategoryId = toSub, showErrors = false,
                            ) { c, sub ->
                                toCat = c
                                toSub = sub
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (uses > 0 && moveElsewhere) vm.deleteSubcategory(s.id, toCat, toSub) else vm.deleteSubcategory(s.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- shared bits

@Composable
private fun EditScaffold(title: String, onBack: () -> Unit, onSave: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(title) },
                actions = { IconButton(onClick = onSave) { Icon(Icons.Rounded.Check, stringResource(R.string.save)) } },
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
            content()
            Spacer(Modifier.height(4.dp))
            Button(onClick = onSave, Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Defaults.palette.forEach { c ->
            val value = c.toInt()
            val isSel = value == selected
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(value))
                    .then(if (isSel) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSel) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(WShape.field).clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = WShape.button,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
    ) {
        Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
    }
}
