@file:OptIn(ExperimentalLayoutApi::class)

package app.wallettracker.ui.screens

import androidx.compose.material.icons.rounded.Done
import app.wallettracker.ui.theme.WShape
import app.wallettracker.ui.cardBorder
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.BackupFrequency
import app.wallettracker.data.Category
import app.wallettracker.data.CategoryKind
import app.wallettracker.data.Currencies
import app.wallettracker.data.Defaults
import app.wallettracker.ui.ThemePicker
import app.wallettracker.ui.rememberLanguageSetter
import app.wallettracker.ui.SignedAmountField
import app.wallettracker.ui.themeDescRes
import app.wallettracker.ui.themeNameRes
import app.wallettracker.data.TxKind
import app.wallettracker.domain.Money
import app.wallettracker.ui.AccountTypePicker
import app.wallettracker.ui.AppLanguage
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.Biometrics
import app.wallettracker.ui.BudgetMode
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.CurrencyDropdown
import app.wallettracker.ui.CurrencyPickerSheet
import app.wallettracker.ui.DraftAccount
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.PinSetup
import app.wallettracker.ui.RateField
import app.wallettracker.ui.RecurringEditor
import app.wallettracker.ui.SetupState
import app.wallettracker.ui.displayName
import app.wallettracker.ui.folderLabel
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.parseRate
import app.wallettracker.ui.recurringSubtitle
import app.wallettracker.ui.rememberBackupActions
import app.wallettracker.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

private enum class Step { WELCOME, THEME, LANGUAGE, CURRENCY, ACCOUNTS, BALANCES, PLATFORMS, CATEGORIES, RECURRING, BUDGET, SECURITY, BACKUP, READY }

/**
 * First-launch setup. Each optional feature is a question with a "No" answer,
 * so the user only sets up what they want. Nothing is saved until the last step.
 */
@Composable
fun OnboardingScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val s = vm.setup
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Phones older than Android 13 can't switch the app language, so that step is skipped there.
    val steps = remember { Step.entries.filter { it != Step.LANGUAGE || AppLanguage.supported } }
    // The step survives the activity restart that a language change causes.
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[stepIndex]
    var showErrors by remember { mutableStateOf(false) }

    LaunchedEffect(data.loaded) { s.init(data, ctx) }

    val backup = rememberBackupActions(
        vm, confirmImport = false,
        onMessage = { msg -> scope.launch { snackbar.showSnackbar(msg) } },
        onImported = { vm.markOnboarded() },
    )

    fun valid(): Boolean = when (step) {
        Step.CURRENCY -> s.hasOtherCurrencies == false || (s.hasOtherCurrencies == true && s.otherCurrencies.isNotEmpty() && s.ratesValid())
        Step.ACCOUNTS -> s.accounts.isNotEmpty() && s.accounts.all { it.name.isNotBlank() }
        Step.CATEGORIES -> s.activeCategories(data).any { it.kind == CategoryKind.EXPENSE }
        Step.RECURRING -> s.hasRecurring != null
        Step.BUDGET -> when (s.budgetMode) {
            null -> false
            BudgetMode.NONE -> true
            else -> s.budgets().isNotEmpty()
        }
        Step.PLATFORMS -> s.usesPlatforms == false || (s.usesPlatforms == true && s.platforms.isNotEmpty())
        Step.SECURITY -> s.wantLock == false || (s.wantLock == true && s.pin != null)
        Step.BACKUP -> s.wantBackup == false || (s.wantBackup == true && s.backupUri != null)
        else -> true
    }

    fun next() {
        if (!valid()) {
            showErrors = true
            return
        }
        showErrors = false
        if (stepIndex < steps.lastIndex) stepIndex++
    }

    fun back() {
        showErrors = false
        if (stepIndex > 0) stepIndex--
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (step != Step.WELCOME) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    LinearProgressIndicator(
                        progress = { stepIndex.toFloat() / steps.lastIndex },
                        modifier = Modifier.weight(1f).padding(end = 20.dp).clip(RoundedCornerShape(4.dp)),
                    )
                }
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn())
                        .togetherWith(slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "setup",
            ) { st ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (st) {
                        Step.WELCOME -> WelcomeStep()
                        Step.THEME -> ThemeStep(vm)
                        Step.LANGUAGE -> LanguageStep()
                        Step.CURRENCY -> CurrencyStep(s, showErrors)
                        Step.ACCOUNTS -> AccountsStep(s, showErrors)
                        Step.BALANCES -> BalancesStep(s)
                        Step.PLATFORMS -> PlatformsStep(s, showErrors)
                        Step.CATEGORIES -> CategoriesStep(s, data, showErrors)
                        Step.RECURRING -> RecurringStep(s, data, showErrors)
                        Step.BUDGET -> BudgetStep(s, data, showErrors)
                        Step.SECURITY -> SecurityStep(s, showErrors)
                        Step.BACKUP -> BackupStep(s, showErrors)
                        Step.READY -> ReadyStep(s)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (step) {
                    Step.WELCOME -> {
                        BigButton(stringResource(R.string.onb_start), ::next)
                        TextButton(onClick = backup.import, Modifier.fillMaxWidth()) { Text(stringResource(R.string.onb_restore)) }
                    }
                    Step.READY -> BigButton(stringResource(R.string.onb_finish)) { vm.finishSetup() }
                    else -> BigButton(stringResource(R.string.next_step), ::next)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

// ---------------------------------------------------------------- building blocks

@Composable
private fun BigButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, Modifier.fillMaxWidth().height(56.dp), shape = WShape.button) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

/** A big selectable card used for the yes/no and multiple-choice questions. */
@Composable
private fun ChoiceCard(selected: Boolean, title: String, subtitle: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = WShape.button,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun YesNo(value: Boolean?, yes: String, no: String, onChange: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChoiceCard(value == true, yes, onClick = { onChange(true) }, modifier = Modifier.fillMaxWidth())
        ChoiceCard(value == false, no, onClick = { onChange(false) }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun InfoCard(icon: ImageVector, text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(), shape = WShape.card) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---------------------------------------------------------------- steps

@Composable
private fun WelcomeStep() {
    Spacer(Modifier.height(24.dp))
    IconBadge(Icons.Rounded.AccountBalanceWallet, MaterialTheme.colorScheme.primary, size = 88.dp, filled = true)
    Spacer(Modifier.height(4.dp))
    StepTitle(stringResource(R.string.onb_welcome_title), stringResource(R.string.onb_welcome_text))
    // What the app promises: free and open source, no data collected, everything stays on the phone.
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(), shape = WShape.card) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.onb_privacy_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            listOf(
                Icons.Rounded.Code to R.string.onb_privacy_foss,
                Icons.Rounded.Shield to R.string.onb_privacy_no_tracking,
                Icons.Rounded.PhoneAndroid to R.string.onb_privacy_local,
                Icons.Rounded.CloudOff to R.string.onb_offline,
            ).forEach { (icon, text) ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Language and light/dark look, applied immediately so the user sees the result. */
@Composable
private fun LanguageStep() {
    val ctx = LocalContext.current
    var language by remember { mutableStateOf(AppLanguage.current(ctx)) }
    val setLanguage = rememberLanguageSetter()
    StepTitle(stringResource(R.string.onb_language_title), stringResource(R.string.onb_language_text))
    listOf("" to stringResource(R.string.language_system), "it" to "Italiano", "en" to "English").forEach { (tag, label) ->
        ChoiceCard(language == tag, label, modifier = Modifier.fillMaxWidth()) {
            language = tag
            setLanguage(tag)
        }
    }
    Text(stringResource(R.string.language_auto_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Pick one of the five themes; the whole setup restyles instantly as a live preview. */
@Composable
private fun ThemeStep(vm: AppViewModel) {
    val theme by vm.theme.collectAsState()
    val followPhone by vm.followPhone.collectAsState()
    StepTitle(stringResource(R.string.onb_theme_title), stringResource(R.string.onb_theme_text))
    ThemePicker(theme, vm::setTheme)
    Text(
        stringResource(themeNameRes(theme)) + " · " + stringResource(themeDescRes(theme)),
        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
    )
    ToggleRow(stringResource(R.string.follow_phone), stringResource(R.string.follow_phone_hint), followPhone) { vm.setFollowPhone(it) }
}

@Composable
private fun CurrencyStep(s: SetupState, showErrors: Boolean) {
    var pickMain by remember { mutableStateOf(false) }
    var pickOther by remember { mutableStateOf(false) }
    StepTitle(stringResource(R.string.onb_currency_title), stringResource(R.string.onb_currency_text))
    Surface(
        onClick = { pickMain = true }, shape = WShape.card, color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Currencies.flag(s.mainCurrency), fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(Currencies.name(s.mainCurrency), style = MaterialTheme.typography.titleMedium)
                Text("${s.mainCurrency} · ${Money.symbol(s.mainCurrency)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.change), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.onb_other_currencies_q), style = MaterialTheme.typography.titleMedium)
    YesNo(s.hasOtherCurrencies, stringResource(R.string.onb_other_yes), stringResource(R.string.onb_other_no)) { s.hasOtherCurrencies = it }
    AnimatedVisibility(s.hasOtherCurrencies == true) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Hint(stringResource(R.string.onb_rates_hint))
            s.otherCurrencies.toList().forEach { cur ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Currencies.name(cur), Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        IconButton(onClick = { s.removeOtherCurrency(cur) }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                    }
                    RateField(s.mainCurrency, cur, s.rateTexts[cur] ?: "", isError = showErrors && s.rate(cur) == null) { s.rateTexts[cur] = it }
                }
            }
            OutlinedButton(onClick = { pickOther = true }, shape = WShape.field) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_currency))
            }
        }
    }
    if (showErrors) {
        ErrorText(
            stringResource(
                when {
                    s.hasOtherCurrencies == null -> R.string.onb_answer_question
                    s.otherCurrencies.isEmpty() -> R.string.onb_add_a_currency
                    else -> R.string.onb_rate_missing
                }
            )
        )
    }
    if (pickMain) {
        CurrencyPickerSheet(selected = setOf(s.mainCurrency), onPick = {
            s.changeMainCurrency(it)
            pickMain = false
        }, onDismiss = { pickMain = false })
    }
    if (pickOther) {
        CurrencyPickerSheet(selected = s.otherCurrencies.toSet(), exclude = setOf(s.mainCurrency), onPick = {
            s.addOtherCurrency(it)
            pickOther = false
        }, onDismiss = { pickOther = false })
    }
}

@Composable
private fun AccountsStep(s: SetupState, showErrors: Boolean) {
    StepTitle(stringResource(R.string.onb_accounts_title), stringResource(R.string.onb_accounts_text))
    val currencies = s.currencies
    s.accounts.toList().forEach { d ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(), shape = WShape.card) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountTypePicker(d.type, Color(d.color)) { d.type = it }
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(
                        value = d.name, onValueChange = { d.name = it }, label = { Text(stringResource(R.string.name)) },
                        isError = showErrors && d.name.isBlank(), singleLine = true, modifier = Modifier.weight(1f),
                        shape = WShape.field, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    IconButton(onClick = { s.accounts.remove(d) }, enabled = s.accounts.size > 1) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.remove))
                    }
                }
                if (currencies.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.currency), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        CurrencyDropdown(d.currency, currencies) { d.currency = it }
                    }
                }
            }
        }
    }
    OutlinedButton(
        onClick = {
            val color = Defaults.palette[(s.accounts.size + 3) % Defaults.palette.size].toInt()
            s.accounts += DraftAccount(s.newTempId(), "", s.mainCurrency, app.wallettracker.data.AccountType.BANK, color)
        },
        shape = WShape.field,
    ) {
        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.add_account))
    }
    Hint(stringResource(R.string.onb_accounts_type_hint))
    if (showErrors) ErrorText(stringResource(R.string.onb_accounts_error))
}

@Composable
private fun BalancesStep(s: SetupState) {
    StepTitle(stringResource(R.string.onb_balances_title), stringResource(R.string.onb_balances_text))
    s.accounts.forEach { d ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(Color(d.color), 14.dp)
            Spacer(Modifier.width(12.dp))
            Text(d.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Number keyboard; the +/− button sets money you owe (e.g. a credit card).
            SignedAmountField(d.balance, { d.balance = it }, Money.symbol(d.currency), Modifier.width(196.dp))
        }
    }
    if (s.currencies.size > 1) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.total_balance), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text("≈ " + formatMoney(s.totalInMain(), s.mainCurrency, false), fontWeight = FontWeight.SemiBold)
        }
    }
    Hint(stringResource(R.string.onb_balances_hint))
}

@Composable
private fun CategoriesStep(s: SetupState, data: AppData, showErrors: Boolean) {
    val ctx = LocalContext.current
    var adding by remember { mutableStateOf<CategoryKind?>(null) }
    StepTitle(stringResource(R.string.onb_categories_title), stringResource(R.string.onb_categories_text))
    // A plain checklist: ticked = the category will be used. Everything starts ticked.
    listOf(CategoryKind.EXPENSE to R.string.expense_categories, CategoryKind.INCOME to R.string.income_categories).forEach { (kind, title) ->
        val cats = data.categories.filter { it.kind == kind && !it.archived }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { s.disabledCategories.removeAll(cats.map { it.id }.toSet()) }) { Text(stringResource(R.string.select_all)) }
            TextButton(onClick = { cats.forEach { c -> if (c.id !in s.disabledCategories) s.disabledCategories += c.id } }) {
                Text(stringResource(R.string.select_none))
            }
        }
        Column {
            cats.forEach { c ->
                val on = c.id !in s.disabledCategories
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(WShape.small)
                        .clickable { if (on) s.disabledCategories += c.id else s.disabledCategories.remove(c.id) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = null)
                    Spacer(Modifier.width(4.dp))
                    IconBadge(CategoryIcons.get(c.icon), Color(c.color), size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(c.displayName(ctx), color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                }
            }
            s.newCategories.filter { it.kind == kind }.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = true, onCheckedChange = null)
                    Spacer(Modifier.width(4.dp))
                    IconBadge(CategoryIcons.get(c.icon), Color(c.color), size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(c.name, Modifier.weight(1f))
                    IconButton(onClick = { s.newCategories.remove(c) }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove)) }
                }
            }
            TextButton(onClick = { adding = kind }) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_category))
            }
        }
    }
    Hint(stringResource(R.string.onb_categories_hint))
    if (showErrors) ErrorText(stringResource(R.string.onb_categories_error))

    adding?.let { kind ->
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text(stringResource(R.string.new_category)) },
            text = {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        val color = Defaults.palette[(data.categories.size + s.newCategories.size) % Defaults.palette.size].toInt()
                        s.newCategories += Category(id = s.newTempId(), kind = kind, name = name.trim(), icon = "category", color = color)
                    }
                    adding = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { adding = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun RecurringStep(s: SetupState, data: AppData, showErrors: Boolean) {
    val ctx = LocalContext.current
    val extra = LocalExtraColors.current
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var creating by remember { mutableStateOf(false) }
    val accounts = s.draftAccounts()
    val categories = s.activeCategories(data)
    StepTitle(stringResource(R.string.onb_recurring_title), stringResource(R.string.onb_recurring_text))
    YesNo(s.hasRecurring, stringResource(R.string.onb_recurring_yes), stringResource(R.string.onb_recurring_no)) { s.hasRecurring = it }
    AnimatedVisibility(s.hasRecurring == true) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.recurring.forEachIndexed { i, r ->
                val cat = categories.find { it.id == r.categoryId }
                val currency = accounts.find { it.id == r.accountId }?.currency ?: s.mainCurrency
                Row(
                    Modifier.fillMaxWidth().clip(WShape.field).clickable { editingIndex = i }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (r.kind == TxKind.TRANSFER) IconBadge(Icons.Rounded.SwapHoriz, extra.transfer)
                    else IconBadge(CategoryIcons.get(cat?.icon), Color(cat?.color ?: 0xFF9E9E9E.toInt()))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.note.ifBlank { cat?.let { if (it.name.isNotBlank()) it.name else it.displayName(ctx) } ?: "" }, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(recurringSubtitle(r), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(formatMoney(r.amount, currency, false), fontWeight = FontWeight.SemiBold)
                }
            }
            OutlinedButton(onClick = { creating = true }, shape = WShape.field) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_recurring))
            }
            Hint(stringResource(R.string.recurring_auto_hint))
        }
    }
    if (showErrors) ErrorText(stringResource(R.string.onb_answer_question))

    if (creating || editingIndex != null) {
        val idx = editingIndex
        RecurringEditor(
            initial = idx?.let { s.recurring[it] },
            accounts = accounts,
            categories = categories,
            onSave = { r ->
                if (idx != null) s.recurring[idx] = r.copy(id = 0) else s.recurring += r.copy(id = 0)
                creating = false
                editingIndex = null
            },
            onDelete = idx?.let { { s.recurring.removeAt(it); editingIndex = null } },
            onDismiss = {
                creating = false
                editingIndex = null
            },
        )
    }
}

@Composable
private fun BudgetStep(s: SetupState, data: AppData, showErrors: Boolean) {
    val ctx = LocalContext.current
    val sym = Money.symbol(s.mainCurrency)
    StepTitle(stringResource(R.string.onb_budget_title), stringResource(R.string.onb_budget_text))
    ChoiceCard(s.budgetMode == BudgetMode.NONE, stringResource(R.string.onb_budget_none), modifier = Modifier.fillMaxWidth()) { s.budgetMode = BudgetMode.NONE }
    ChoiceCard(
        s.budgetMode == BudgetMode.TOTAL, stringResource(R.string.onb_budget_total), stringResource(R.string.onb_budget_total_sub),
        Icons.Rounded.TrackChanges, Modifier.fillMaxWidth(),
    ) { s.budgetMode = BudgetMode.TOTAL }
    ChoiceCard(
        s.budgetMode == BudgetMode.PER_CATEGORY, stringResource(R.string.onb_budget_categories), stringResource(R.string.onb_budget_categories_sub),
        Icons.Rounded.TrackChanges, Modifier.fillMaxWidth(),
    ) { s.budgetMode = BudgetMode.PER_CATEGORY }
    when (s.budgetMode) {
        BudgetMode.TOTAL -> app.wallettracker.ui.MoneyField(
            value = s.budgetTotal, onValueChange = { if (Money.isValidInput(it)) s.budgetTotal = it },
            label = { Text(stringResource(R.string.budget_total)) }, suffix = { Text(sym) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true, modifier = Modifier.fillMaxWidth(), shape = WShape.field,
        )
        BudgetMode.PER_CATEGORY -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.activeCategories(data).filter { it.kind == CategoryKind.EXPENSE }.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(CategoryIcons.get(c.icon), Color(c.color), size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(if (c.name.isNotBlank()) c.name else c.displayName(ctx), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    app.wallettracker.ui.MoneyField(
                        value = s.budgetByCategory[c.id] ?: "", onValueChange = { if (Money.isValidInput(it)) s.budgetByCategory[c.id] = it },
                        placeholder = { Text("—") }, suffix = { Text(sym) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.width(140.dp), shape = WShape.field,
                    )
                }
            }
        }
        else -> Unit
    }
    Hint(stringResource(R.string.onb_later_in_settings))
    if (showErrors) ErrorText(stringResource(if (s.budgetMode == null) R.string.onb_answer_question else R.string.onb_budget_error))
}

@Composable
private fun SecurityStep(s: SetupState, showErrors: Boolean) {
    val ctx = LocalContext.current
    val bioAvailable = remember { Biometrics.available(ctx) }
    StepTitle(stringResource(R.string.onb_security_title), stringResource(R.string.onb_security_text))
    YesNo(s.wantLock, stringResource(R.string.onb_lock_yes), stringResource(R.string.onb_lock_no)) {
        s.wantLock = it
        if (!it) s.pin = null
    }
    if (s.wantLock == true) {
        if (s.pin == null) {
            PinSetup(onDone = { s.pin = it })
        } else {
            InfoCard(Icons.Rounded.Lock, stringResource(R.string.pin_set))
            TextButton(onClick = { s.pin = null }) { Text(stringResource(R.string.change_pin)) }
            if (bioAvailable) {
                ToggleRow(stringResource(R.string.use_fingerprint), stringResource(R.string.fingerprint_hint), s.biometric) { s.biometric = it }
            }
            Hint(stringResource(R.string.pin_forgot_hint))
        }
    }
    ToggleRow(stringResource(R.string.start_hidden), stringResource(R.string.start_hidden_hint), s.startHidden) { s.startHidden = it }
    if (showErrors) ErrorText(stringResource(if (s.wantLock == null) R.string.onb_answer_question else R.string.onb_pin_needed))
}

@Composable
private fun BackupStep(s: SetupState, showErrors: Boolean) {
    val ctx = LocalContext.current
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            s.backupUri = uri.toString()
        }
    }
    StepTitle(stringResource(R.string.onb_backup_title), stringResource(R.string.onb_backup_text))
    YesNo(s.wantBackup, stringResource(R.string.onb_backup_yes), stringResource(R.string.onb_backup_no)) { s.wantBackup = it }
    if (s.wantBackup == true) {
        OutlinedButton(onClick = { folderLauncher.launch(null) }, shape = WShape.field, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Folder, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(s.backupUri?.let { folderLabel(it) } ?: stringResource(R.string.choose_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val freq = listOf(BackupFrequency.DAILY to R.string.daily, BackupFrequency.WEEKLY to R.string.weekly)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            freq.forEachIndexed { i, (f, label) ->
                SegmentedButton(selected = s.backupFrequency == f, onClick = { s.backupFrequency = f }, shape = SegmentedButtonDefaults.itemShape(i, freq.size, WShape.segment)) {
                    Text(stringResource(label))
                }
            }
        }
        Hint(stringResource(R.string.onb_backup_hint))
    }
    if (showErrors) ErrorText(stringResource(if (s.wantBackup == null) R.string.onb_answer_question else R.string.onb_folder_needed))
}

@Composable
private fun ReadyStep(s: SetupState) {
    val ctx = LocalContext.current
    Spacer(Modifier.height(16.dp))
    IconBadge(Icons.Rounded.CheckCircle, MaterialTheme.colorScheme.primary, size = 80.dp)
    StepTitle(stringResource(R.string.onb_ready_title), stringResource(R.string.onb_ready_text))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), border = cardBorder(), shape = WShape.card) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            s.draftAccounts().forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorDot(Color(a.color))
                    Spacer(Modifier.width(10.dp))
                    Text(a.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatMoney(a.startBalance, a.currency, false), fontWeight = FontWeight.SemiBold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.total_balance), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val total = s.totalInMain()
                Text(
                    (if (s.currencies.size > 1) "≈ " else "") + formatMoney(total, s.mainCurrency, false),
                    fontWeight = FontWeight.Bold,
                    color = if (total >= 0) LocalExtraColors.current.income else LocalExtraColors.current.expense,
                )
            }
        }
    }
    val lines = buildList {
        add(Icons.Rounded.Repeat to if (s.hasRecurring == true && s.recurring.isNotEmpty()) ctx.getString(R.string.sum_recurring, s.recurring.size) else ctx.getString(R.string.sum_no_recurring))
        val b = s.budgets()
        add(
            Icons.Rounded.TrackChanges to when {
                b.isEmpty() -> ctx.getString(R.string.sum_no_budget)
                b.size == 1 && b[0].categoryId == null -> ctx.getString(R.string.sum_budget_total, formatMoney(b[0].amount, s.mainCurrency, false))
                else -> ctx.getString(R.string.sum_budget_categories, b.size)
            }
        )
        add(Icons.Rounded.Lock to ctx.getString(if (s.wantLock == true) R.string.sum_lock_on else R.string.sum_lock_off))
        add(Icons.Rounded.Folder to (s.backupUri?.takeIf { s.wantBackup == true }?.let { ctx.getString(R.string.sum_backup_on, folderLabel(it)) } ?: ctx.getString(R.string.sum_backup_off)))
        add(Icons.Rounded.Visibility to ctx.getString(R.string.onb_tip_privacy))
        add(Icons.Rounded.Add to ctx.getString(R.string.onb_tip_add))
    }
    lines.forEach { (icon, text) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Payment platforms: services some people pay through without keeping money in them (PayPal, Wise…).
 * A yes/no question like the other optional features; "yes" shows common ones to tick, or type another.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlatformsStep(s: SetupState, showErrors: Boolean) {
    StepTitle(stringResource(R.string.onb_platforms_title), stringResource(R.string.onb_platforms_text))
    YesNo(s.usesPlatforms, stringResource(R.string.onb_platforms_yes), stringResource(R.string.onb_platforms_no)) { s.usesPlatforms = it }
    AnimatedVisibility(s.usesPlatforms == true) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val common = listOf("PayPal", "Wise", "Satispay", "Revolut", "Apple Pay", "Google Pay", "Amazon Pay")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (common + s.platforms.filter { it !in common }).forEach { name ->
                    val on = name in s.platforms
                    FilterChip(
                        selected = on,
                        onClick = { if (on) s.platforms.remove(name) else s.platforms.add(name) },
                        label = { Text(name) },
                        leadingIcon = if (on) ({ Icon(Icons.Rounded.Done, null, Modifier.size(18.dp)) }) else null,
                    )
                }
            }
            var other by remember { mutableStateOf("") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = other, onValueChange = { other = it }, singleLine = true, shape = WShape.field, modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.onb_platforms_other)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.FilledTonalIconButton(enabled = other.isNotBlank(), onClick = {
                    if (s.platforms.none { it.equals(other.trim(), ignoreCase = true) }) s.platforms.add(other.trim())
                    other = ""
                }) { Icon(Icons.Rounded.Add, stringResource(R.string.via_add)) }
            }
            Hint(stringResource(R.string.onb_platforms_hint))
            if (showErrors && s.platforms.isEmpty()) Text(stringResource(R.string.onb_platforms_pick), color = MaterialTheme.colorScheme.error)
        }
    }
}
