package app.wallettracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.Account
import app.wallettracker.data.AccountType
import app.wallettracker.data.Chain
import app.wallettracker.data.Defaults
import app.wallettracker.domain.WalletAddress
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.theme.WShape

/** Adds a crypto wallet to watch by its public address, on one of [WalletAddress.chains]. Nothing secret is ever asked. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddWalletScreen(vm: AppViewModel, onClose: () -> Unit) {
    val data by vm.data.collectAsState()
    var chain by rememberSaveable { mutableStateOf(Chain.BITCOIN) }
    val chainName = chainLabel(chain)
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var showErrors by remember { mutableStateOf(false) }
    val valid = WalletAddress.isValid(chain, address)

    fun save() {
        if (!valid) {
            showErrors = true
            return
        }
        vm.addWallet(
            Account(
                name = name.trim().ifEmpty { chainName }, currency = "EUR", type = AccountType.CRYPTO_WALLET,
                color = Defaults.palette[data.accounts.size % Defaults.palette.size].toInt(), sort = data.accounts.size,
                chain = chain, watchKey = address.trim(),
            )
        )
        onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.add_wallet)) },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.wallet_chain), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in WalletAddress.chains) {
                    FilterChip(selected = c == chain, onClick = { chain = c }, label = { Text(chainLabel(c)) }, modifier = Modifier.testTag("chain_${c.name.lowercase()}"))
                }
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.name)) },
                singleLine = true, textStyle = TextStyle(fontSize = 16.sp), shape = WShape.field,
                modifier = Modifier.fillMaxWidth().testTag("wallet_name"),
            )
            OutlinedTextField(
                value = address, onValueChange = { address = it.trim() }, label = { Text(stringResource(R.string.wallet_address)) },
                singleLine = true, textStyle = TextStyle(fontSize = 16.sp), shape = WShape.field,
                isError = showErrors && !valid,
                supportingText = if (showErrors && !valid) ({ Text(if (chain == Chain.BITCOIN && address.length > 62) stringResource(R.string.wallet_key_invalid) else stringResource(R.string.wallet_address_invalid, chainName)) }) else null,
                modifier = Modifier.fillMaxWidth().testTag("wallet_address"),
            )
            Text(stringResource(R.string.wallet_privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = ::save, Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

@Composable
private fun chainLabel(chain: Chain): String = stringResource(
    when (chain) {
        Chain.BITCOIN -> R.string.chain_bitcoin
        Chain.ETHEREUM -> R.string.chain_ethereum
        Chain.SOLANA -> R.string.chain_solana
    }
)
