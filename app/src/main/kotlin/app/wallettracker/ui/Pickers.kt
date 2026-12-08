@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui

import app.wallettracker.ui.theme.WShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CurrencyBitcoin
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.AccountType
import app.wallettracker.data.Currencies
import app.wallettracker.domain.Money

fun accountTypeIcon(type: AccountType): ImageVector = when (type) {
    AccountType.BANK -> Icons.Rounded.AccountBalance
    AccountType.CARD -> Icons.Rounded.CreditCard
    AccountType.CREDIT_CARD -> Icons.Rounded.CreditScore
    AccountType.CASH -> Icons.Rounded.Payments
    AccountType.SAVINGS -> Icons.Rounded.Savings
    AccountType.OTHER -> Icons.Rounded.AccountBalanceWallet
    AccountType.CRYPTO -> Icons.Rounded.CurrencyBitcoin
}

/** Round icon showing the account type in the account's colour; tap to choose another type. */
@Composable
fun AccountTypePicker(
    type: AccountType,
    color: Color,
    types: List<AccountType> = AccountType.entries - AccountType.CRYPTO,
    onChange: (AccountType) -> Unit,
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.clip(RoundedCornerShape(50)).clickable { open = true }) {
            IconBadge(accountTypeIcon(type), color, size = 44.dp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            types.forEach { t ->
                DropdownMenuItem(
                    text = { Text(accountTypeLabel(ctx, t)) },
                    leadingIcon = { Icon(accountTypeIcon(t), null) },
                    trailingIcon = { if (t == type) Icon(Icons.Rounded.Check, null) },
                    onClick = {
                        onChange(t)
                        open = false
                    },
                )
            }
        }
    }
}

/** Chip-like button showing flag + code; opens the full currency list. */
@Composable
fun CurrencyButton(code: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = WShape.field,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Currencies.flag(code), fontSize = 18.sp)
            Spacer(Modifier.width(8.dp))
            Text(code, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Rounded.ArrowDropDown, null)
        }
    }
}

/** Small dropdown to choose among a few currencies (e.g. the ones set up in the first-launch setup). */
@Composable
fun CurrencyDropdown(code: String, options: List<String>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        CurrencyButton(code) { if (options.size > 1) open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { c ->
                DropdownMenuItem(
                    text = { Text("${Currencies.flag(c)}  $c · ${Currencies.name(c)}") },
                    onClick = {
                        onChange(c)
                        open = false
                    },
                )
            }
        }
    }
}

/** Bottom sheet with every supported currency, searchable by name or code. */
@Composable
fun CurrencyPickerSheet(
    selected: Set<String>,
    exclude: Set<String> = emptySet(),
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val list = remember(query) {
        Currencies.all.filter { it.code !in exclude }.filter { info ->
            query.isBlank() || info.code.contains(query, true) || Currencies.name(info.code).contains(query, true)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.choose_currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text(stringResource(R.string.search_currency)) },
                modifier = Modifier.fillMaxWidth(), shape = WShape.pill,
            )
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().height(480.dp)) {
            items(list, key = { it.code }) { info ->
                val isSel = info.code in selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(info.code) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(Currencies.flag(info.code), fontSize = 24.sp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(Currencies.name(info.code), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${info.code} · ${Money.symbol(info.code)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (isSel) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                }
                if (info.code == "AUD" && query.isBlank()) HorizontalDivider(Modifier.padding(horizontal = 20.dp))
            }
        }
    }
}

/** "1 € = [field] R$" — how many units of [currency] one unit of the main currency buys. */
@Composable
fun RateField(main: String, currency: String, text: String, isError: Boolean, onChange: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${Currencies.flag(currency)}  1 ${Money.symbol(main)} =", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(10.dp))
        app.wallettracker.ui.MoneyField(
            value = text,
            onValueChange = { v -> if (v.matches(Regex("^\\d{0,7}([.,]\\d{0,6})?$"))) onChange(v) },
            singleLine = true,
            isError = isError,
            suffix = { Text(Money.symbol(currency)) },
            decimals = 6,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
            shape = WShape.field,
        )
    }
}

/** Parses a rate typed by the user ("6,05" -> 6.05); null if not a positive number. */
fun parseRate(text: String): Double? = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }

/** Shows a rate for editing ("6.05" -> "6,05" in Italian). */
fun rateToInput(v: Double): String {
    val sep = java.text.DecimalFormatSymbols.getInstance().decimalSeparator
    return java.math.BigDecimal(v).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', sep)
}
