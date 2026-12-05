@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.domain.Money
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.ColorDot
import app.wallettracker.ui.Dates
import app.wallettracker.ui.MoneyField
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.Sign
import app.wallettracker.ui.TxRow
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.WShape

/**
 * "Does the app match the bank?" (the user's request, 5 Dec 2026): for one account and one statement, the
 * bank's balance next to the app's, the bank lines missing in the app (added in one go, through the usual
 * review), and the app's entries the bank doesn't show.
 */
@Composable
fun StatementCheckContent(vm: AppViewModel, data: AppData, s: AppViewModel.ImportSession, modifier: Modifier, onOpenTx: (Long) -> Unit) {
    val extra = LocalExtraColors.current
    val account = data.accountById[s.plan.accountId]
    val currency = account?.currency ?: data.mainCurrency
    // The bank's balance, when the file doesn't have it: typed by the user (optional).
    var bankText by rememberSaveable(s.plan.accountId) { mutableStateOf("") }
    val typed = if (s.plan.closingBalance == null) Money.parseSigned(bankText)?.takeIf { bankText.isNotBlank() } else null
    val check = remember(data, s, typed) { vm.statementCheck(typed) } ?: return
    var showAllMissing by remember { mutableStateOf(false) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Which account, which days.
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccountBalance, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.import_file_kind, s.statement.format), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            Dates.short(check.from) + " – " + Dates.short(check.to) + " · " + pluralStringResource(R.plurals.check_lines, check.lines, check.lines),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.check_account), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.activeAccounts.forEach { a ->
                        FilterChip(selected = a.id == s.plan.accountId, onClick = { vm.setImportAccount(a.id) }, label = { Text(a.name) }, leadingIcon = { ColorDot(Color(a.color)) })
                    }
                }
            }
        }

        // The answer: does it match?
        item {
            SectionCard(Modifier.animateContentSize()) {
                val diff = check.difference
                val (icon, tint, title) = when {
                    check.allGood -> Triple(Icons.Rounded.CheckCircle, extra.income, stringResource(R.string.check_all_good))
                    diff == null && check.missing.isEmpty() -> Triple(Icons.Rounded.HelpOutline, MaterialTheme.colorScheme.primary, stringResource(R.string.check_nothing_missing))
                    else -> Triple(Icons.Rounded.ErrorOutline, extra.expense, stringResource(R.string.check_not_matching))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.check_found, check.found, check.lines), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(10.dp))
                BalanceLine(stringResource(R.string.check_bank_at, Dates.short(check.to)), check.bank, currency)
                BalanceLine(stringResource(R.string.check_app_at, Dates.short(check.to)), check.appAtEnd, currency)
                if (diff != null) BalanceLine(stringResource(R.string.check_difference), diff, currency, if (diff == 0L) extra.income else extra.expense, bold = true)
                if (s.plan.closingBalance == null) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.check_bank_missing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    MoneyField(
                        bankText, { v -> if (Money.isValidSignedInput(v)) bankText = v },
                        label = { Text(stringResource(R.string.check_bank_type, Dates.short(check.to))) },
                        suffix = { Text(Money.symbol(currency)) }, modifier = Modifier.fillMaxWidth(),
                    )
                }
                val after = check.afterAdding
                if (check.missing.isNotEmpty() && after != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (after == 0L) stringResource(R.string.check_explained, check.missing.size)
                        else stringResource(R.string.check_still_off, app.wallettracker.ui.formatMoney(after, currency, app.wallettracker.ui.theme.LocalPrivacy.current)),
                        style = MaterialTheme.typography.bodyMedium, color = if (after == 0L) extra.income else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        // What the bank shows and the app doesn't.
        if (check.missing.isNotEmpty()) {
            item {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.check_missing_title, check.missing.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.check_missing_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        MoneyText(check.missingEffect, currency, fontWeight = FontWeight.SemiBold, color = if (check.missingEffect < 0) extra.expense else extra.income,
                            sign = if (check.missingEffect > 0) Sign.PLUS else Sign.NONE)
                    }
                    Spacer(Modifier.height(8.dp))
                    val shown = if (showAllMissing) check.missing else check.missing.take(6)
                    shown.forEach { l ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Dates.short(l.line.date), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(64.dp))
                            Text(l.note.ifBlank { l.line.description }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.width(8.dp))
                            MoneyText(l.line.amount, currency, color = if (l.line.amount < 0) extra.expense else extra.income, sign = if (l.line.amount > 0) Sign.PLUS else Sign.NONE)
                        }
                    }
                    if (check.missing.size > shown.size) {
                        androidx.compose.material3.TextButton(onClick = { showAllMissing = true }) { Text(stringResource(R.string.check_show_all, check.missing.size)) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { vm.addMissingFromCheck() }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = WShape.button) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                        Text(pluralStringResource(R.plurals.check_add_missing, check.missing.size, check.missing.size), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // What the app has and the bank doesn't.
        if (check.onlyInApp.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Text(stringResource(R.string.check_only_app_title, check.onlyInApp.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.check_only_app_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(check.onlyInApp, key = { it.id }) { t ->
                TxRow(t, data, onClick = { onOpenTx(t.id) })
            }
        }
        if (check.allGood) item {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.SearchOff, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.check_all_good_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BalanceLine(label: String, cents: Long?, currency: String, color: Color = Color.Unspecified, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = if (bold) FontWeight.SemiBold else null)
        if (cents == null) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else MoneyText(cents, currency, color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, sign = if (bold && cents > 0) Sign.PLUS else Sign.NONE)
    }
}
