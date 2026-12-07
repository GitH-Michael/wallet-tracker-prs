package app.wallettracker.ui.screens

import app.wallettracker.AppClock
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.Holding
import app.wallettracker.data.WalletResult
import app.wallettracker.data.WalletStatus
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.HideButton
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.theme.LocalPrivacy
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A crypto wallet's own screen (ticket #15): its total in EUR (the biggest thing on screen), when it was last
 * updated with the Refresh button, a red banner when the last refresh failed, then what it holds, highest value
 * first (a coin with no price shows its amount and "–"), and CoinGecko's credit when its prices are shown.
 * The pencil in the top bar opens the account edit form (name, colour, archive). An archived wallet isn't
 * refreshed, so it shows "Archived" where the button would be.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(vm: AppViewModel, accountId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val data by vm.data.collectAsState()
    val results by vm.walletResults.collectAsState()
    val account = data.accountById[accountId]
    val holdings = remember(data.holdings, accountId) {
        data.holdings.filter { it.accountId == accountId }
            .sortedWith(compareByDescending<Holding> { it.valueCents ?: -1L }.thenBy { it.symbol })
    }
    val result = results[accountId]
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    val torMsg = stringResource(R.string.rates_tor_failed)
    val busyMsg = stringResource(R.string.wallet_server_busy)
    val updatedAt = holdings.maxOfOrNull { it.refreshedAt }?.takeIf { it > 0 }
        ?: result?.takeIf { it.status == WalletStatus.OK }?.at

    // Deleted from the edit form: nothing left to show.
    LaunchedEffect(account == null && data.loaded) { if (account == null && data.loaded) onBack() }

    fun refresh() {
        val before = result?.status
        busy = true
        scope.launch {
            val status = vm.refreshWallet(accountId)
            busy = false
            // The banner shows a new failure; the same failure again would change nothing on screen, so say it.
            if (status != WalletStatus.OK && status == before) {
                snackbar.showSnackbar(if (status == WalletStatus.TOR_DOWN) torMsg else busyMsg)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(account?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("wallet_edit")) {
                        Icon(Icons.Rounded.Edit, stringResource(R.string.edit_account))
                    }
                    HideButton(Modifier.padding(end = 8.dp))
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).testTag("wallet_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        ) {
            item(key = "header") {
                Header(
                    total = if (holdings.isEmpty()) null else data.walletValue(accountId),
                    updatedAt = updatedAt, archived = account?.archived == true, busy = busy,
                    failed = result?.takeIf { it.status != WalletStatus.OK }, onRefresh = ::refresh,
                )
            }
            if (holdings.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.wallet_empty),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp).testTag("wallet_empty"),
                    )
                }
            }
            items(holdings, key = { it.symbol + "|" + (it.contract ?: "") }) { h ->
                HoldingRow(h)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            if (holdings.any { it.priceEur != null && it.priceSource?.needsCredit == true }) {
                item(key = "credit") {
                    Text(
                        stringResource(R.string.wallet_price_credit), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp).testTag("wallet_credit"),
                    )
                }
            }
        }
    }
}

/** The total, the "updated …" line with Refresh (or "Archived"), and the banner of a failed refresh. */
@Composable
private fun Header(total: Long?, updatedAt: Long?, archived: Boolean, busy: Boolean, failed: WalletResult?, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp)) {
        val big = MaterialTheme.typography.displaySmall
        if (total != null) {
            MoneyText(total, "EUR", modifier = Modifier.testTag("wallet_total"), style = big, fontWeight = FontWeight.Bold)
        } else {
            Text("–", style = big, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("wallet_total"))
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                updatedLine(updatedAt),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag("wallet_updated"),
            )
            if (archived) {
                Text(
                    stringResource(R.string.archived), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(WShape.field).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 6.dp).testTag("wallet_archived"),
                )
            } else {
                FilledTonalButton(onClick = onRefresh, enabled = !busy, modifier = Modifier.testTag("wallet_refresh")) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wallet_refresh))
                }
            }
        }
        if (failed != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(WShape.field).background(MaterialTheme.colorScheme.errorContainer)
                    .padding(12.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                    .testTag("wallet_error"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(if (failed.status == WalletStatus.TOR_DOWN) R.string.rates_tor_failed else R.string.wallet_server_busy),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** "Updated just now", "Updated 12 minutes ago", "Updated 27 Nov"; kept current while the screen is open. */
@Composable
private fun updatedLine(at: Long?): String {
    if (at == null) return stringResource(R.string.wallet_not_updated)
    val now by produceState(AppClock.millis(), at) {
        while (true) {
            value = AppClock.millis()
            delay(30_000)
        }
    }
    if (now - at < DateUtils.MINUTE_IN_MILLIS) return stringResource(R.string.wallet_updated_now)
    val ago = DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    return stringResource(R.string.wallet_updated, ago)
}

/** One coin: symbol and amount on the left, its EUR value (or "–" without a price) on the right. */
@Composable
private fun HoldingRow(h: Holding) {
    val hidden = LocalPrivacy.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 10.dp).testTag("holding_" + h.symbol),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(h.symbol, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val amount = Money.coin(h.amount)
            Text(
                if (hidden) Money.mask(amount) else amount,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(16.dp))
        val value = h.valueCents
        if (value != null) {
            MoneyText(value, "EUR", fontWeight = FontWeight.SemiBold)
        } else {
            val noPrice = stringResource(R.string.wallet_no_price)
            Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { contentDescription = noPrice })
        }
    }
}
