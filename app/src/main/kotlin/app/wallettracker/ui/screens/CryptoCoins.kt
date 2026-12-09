package app.wallettracker.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.CryptoPrices
import app.wallettracker.data.Holding
import app.wallettracker.ui.Dates
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

fun cryptoPricesMessage(ctx: Context, r: AppViewModel.PricesResult): String? = when (r) {
    AppViewModel.PricesResult.UPDATED -> ctx.getString(R.string.crypto_prices_done)
    AppViewModel.PricesResult.TOR_DOWN -> ctx.getString(R.string.crypto_prices_tor_failed)
    AppViewModel.PricesResult.FAILED -> ctx.getString(R.string.crypto_prices_failed)
    AppViewModel.PricesResult.NOTHING_TO_UPDATE -> null
}

private fun decimalOrNull(text: String): String? =
    text.trim().replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }?.let { CryptoPrices.exact(it) }

@Composable
fun CryptoCoinsSection(vm: AppViewModel, coins: List<Holding>, onPriced: (List<Holding>) -> Unit = {}, onChange: (List<Holding>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Holding?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Text(stringResource(R.string.crypto_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(stringResource(R.string.crypto_coins), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    coins.forEach { h -> CoinRow(h) { editing = h } }
    OutlinedButton(onClick = { editing = Holding(0, "", "") }, shape = WShape.button, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Add, null)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.crypto_add_coin))
    }
    OutlinedButton(
        onClick = {
            fetching = true
            scope.launch {
                val (priced, result) = vm.priceCoins(coins)
                fetching = false
                if (result == AppViewModel.PricesResult.UPDATED) {
                    onChange(priced)
                    onPriced(priced)
                }
                message = cryptoPricesMessage(ctx, result)
            }
        },
        enabled = !fetching && coins.any { it.downloadable },
        shape = WShape.button,
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) {
        if (fetching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        else Icon(Icons.Rounded.CloudDownload, null)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.crypto_update_prices))
    }
    Text(stringResource(R.string.crypto_prices_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

    editing?.let { h ->
        CoinDialog(
            h,
            taken = coins.map { it.symbol }.toSet() - h.symbol,
            onDismiss = { editing = null },
            onRemove = { onChange(coins - h); editing = null },
            onSave = { new -> onChange(if (h.symbol.isEmpty()) coins + new else coins.map { if (it == h) new else it }); editing = null },
        )
    }
}

@Composable
private fun CoinRow(h: Holding, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${h.amount} ${h.symbol}", fontWeight = FontWeight.SemiBold)
            val day = Dates.short(Instant.ofEpochMilli(h.pricedAt).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay())
            val price = when {
                h.priceEur == null && !h.inDownloadList -> stringResource(R.string.crypto_not_in_list)
                h.priceEur == null -> stringResource(R.string.crypto_no_price)
                h.priceTyped -> stringResource(R.string.crypto_price_typed, h.priceEur)
                else -> stringResource(R.string.crypto_price_downloaded, h.priceEur, h.priceSource.orEmpty(), day)
            }
            Text(price, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        h.valueCents?.let { MoneyText(it, "EUR") }
    }
}

@Composable
private fun CoinDialog(h: Holding, taken: Set<String>, onDismiss: () -> Unit, onRemove: () -> Unit, onSave: (Holding) -> Unit) {
    var symbol by remember { mutableStateOf(h.symbol) }
    var amount by remember { mutableStateOf(h.amount) }
    var price by remember { mutableStateOf(if (h.priceTyped) h.priceEur.orEmpty() else "") }
    val sym = symbol.trim().uppercase()
    val amountOk = decimalOrNull(amount)
    val priceOk = price.isBlank() || decimalOrNull(price) != null
    val ok = sym.isNotEmpty() && sym.length <= 10 && sym !in taken && amountOk != null && priceOk
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (h.symbol.isEmpty()) R.string.crypto_add_coin else R.string.crypto_edit_coin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    symbol, { symbol = it }, label = { Text(stringResource(R.string.crypto_symbol)) }, singleLine = true,
                    isError = sym in taken, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = WShape.field,
                )
                OutlinedTextField(
                    amount, { amount = it }, label = { Text(stringResource(R.string.crypto_amount)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = WShape.field,
                )
                OutlinedTextField(
                    price, { price = it }, label = { Text(stringResource(R.string.crypto_price_eur)) }, singleLine = true,
                    supportingText = { Text(stringResource(R.string.crypto_price_eur_hint)) }, isError = !priceOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = WShape.field,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                val typed = decimalOrNull(price)
                val kept = if (sym == h.symbol && !h.priceTyped) h else Holding(h.accountId, sym, "")
                onSave(
                    if (typed != null) kept.copy(symbol = sym, amount = amountOk!!, priceEur = typed, pricedAt = 0, priceSource = null)
                    else if (kept.priceTyped || h.priceTyped) kept.copy(symbol = sym, amount = amountOk!!, priceEur = null, pricedAt = 0, priceSource = null)
                    else kept.copy(symbol = sym, amount = amountOk!!)
                )
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            Row {
                if (h.symbol.isNotEmpty()) TextButton(onClick = onRemove) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
