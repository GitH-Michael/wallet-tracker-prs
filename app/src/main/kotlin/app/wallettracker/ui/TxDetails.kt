package app.wallettracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Group
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Percent
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy
import app.wallettracker.ui.theme.WShape

/**
 * Tapping an entry shows everything about it, read-only (safer: nothing changes by accident).
 * The pencil button opens the editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TxDetailsSheet(
    t: Txn, data: AppData, onEdit: () -> Unit, onDismiss: () -> Unit,
    onAddLinked: (app.wallettracker.data.LinkKind) -> Unit = {}, onOpen: (Long) -> Unit = {}, onSplit: (() -> Unit)? = null,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        TxDetailsContent(t, data, onEdit, onAddLinked, onOpen, onSplit)
    }
}

/**
 * The panel itself: a big summary on top (what, how much, which kind), then one row per detail,
 * each with an icon, a small label and the value right under it in larger text, all aligned left.
 */
@Composable
fun TxDetailsContent(
    t: Txn, data: AppData, onEdit: () -> Unit,
    onAddLinked: (app.wallettracker.data.LinkKind) -> Unit = {}, onOpen: (Long) -> Unit = {}, onSplit: (() -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val extra = LocalExtraColors.current
    val privacy = LocalPrivacy.current
    val showMain = LocalShowMain.current
    // A fee linked to a purchase belongs to the locked "Commissioni" category, whatever was stored.
    val isFee = t.link == app.wallettracker.data.LinkKind.FEE
    val category = if (isFee) null else t.categoryId?.let { data.categoryById[it] }
    val sub = if (isFee) null else t.subcategoryId?.let { data.subcategoryById[it] }
    val currency = data.currencyOf(t)
    val (sign, color) = when (t.kind) {
        TxKind.EXPENSE -> Sign.MINUS to extra.expense
        TxKind.INCOME -> Sign.PLUS to extra.income
        TxKind.TRANSFER -> Sign.NONE to MaterialTheme.colorScheme.onSurface
    }
    val what = if (isFee) stringResource(R.string.fees) else sub?.label(ctx) ?: category?.displayName(ctx) ?: stringResource(R.string.uncategorized)
    val title = t.note.trim().ifEmpty { if (t.kind == TxKind.TRANSFER) stringResource(R.string.kind_transfer) else what }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
    ) {
        // ---- Summary (with the same "hide amounts" eye as every screen, top right)
        Box(Modifier.fillMaxWidth()) {
        HideButton(Modifier.align(Alignment.TopEnd))
        Column(Modifier.fillMaxWidth().padding(horizontal = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                t.kind == TxKind.TRANSFER -> IconBadge(Icons.Rounded.SwapHoriz, extra.transfer, size = 64.dp)
                isFee -> IconBadge(Icons.Rounded.Percent, extra.expense, size = 64.dp)
                sub != null -> SubBadge(sub, category?.icon, subColor(sub, data), size = 64.dp)
                else -> IconBadge(CategoryIcons.get(category?.icon), Color(category?.color ?: 0xFF9E9E9E.toInt()), size = 64.dp)
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            MoneyText(t.amount, currency, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = color, sign = sign)
            Spacer(Modifier.height(8.dp))
            Text(
                kindLabel(ctx, t.kind),
                Modifier.clip(WShape.pill).background(color.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold,
            )
        }
        }
        Spacer(Modifier.height(20.dp))

        // ---- Details: label above value, left-aligned, one per row
        val rows = buildList<Triple<ImageVector, String, String>> {
            if (isFee) {
                add(Triple(Icons.Rounded.Category, ctx.getString(R.string.category), ctx.getString(R.string.fees) + " › " + ctx.getString(R.string.fee_sub)))
            } else if (t.hasParts) {
                // A bill divided into categories: one line per part.
                add(Triple(Icons.Rounded.PieChart, ctx.getString(R.string.parts_title), t.parts.joinToString("\n") { p ->
                    val c = data.categoryById[p.categoryId]?.displayName(ctx) ?: ctx.getString(R.string.uncategorized)
                    val s = p.subcategoryId?.let { data.subcategoryById[it] }?.label(ctx)
                    (if (s != null) "$c › $s" else c) + ": " + formatMoney(p.amount, currency, privacy, Sign.NONE)
                }))
            } else if (t.kind != TxKind.TRANSFER) {
                add(Triple(Icons.Rounded.Category, ctx.getString(R.string.category), (category?.displayName(ctx) ?: ctx.getString(R.string.uncategorized)) + (sub?.let { " › ${it.label(ctx)}" } ?: "")))
            }
            // Where: the city (or online), then the store.
            placeLabel(t.city, t.country, t.online).takeIf { it.isNotBlank() }?.let { add(Triple(Icons.Rounded.Place, ctx.getString(R.string.place_where), it)) }
            if (t.place.isNotBlank()) add(Triple(Icons.Rounded.Storefront, ctx.getString(R.string.place_store), t.place.trim()))
            t.tripId?.let { data.tripById[it] }?.let { add(Triple(Icons.Rounded.Luggage, ctx.getString(R.string.trip_label), it.name)) }
            add(Triple(Icons.Rounded.CalendarMonth, ctx.getString(R.string.date), Dates.dayHeader(ctx, t.date).let { day -> if (day.any { it.isDigit() }) day else "$day · ${Dates.short(t.date)}" }))
            when {
                t.kind == TxKind.TRANSFER -> {
                    add(Triple(Icons.Rounded.AccountBalanceWallet, ctx.getString(R.string.from_account), data.accountById[t.accountId]?.name ?: "?"))
                    add(Triple(Icons.Rounded.AccountBalanceWallet, ctx.getString(R.string.to_account), data.accountById[t.toAccountId]?.name ?: "?"))
                    t.amountIn?.let { inAmt ->
                        val toCur = t.toAccountId?.let { data.accountById[it]?.currency } ?: currency
                        add(Triple(Icons.Rounded.CurrencyExchange, ctx.getString(R.string.received_amount), formatMoney(inAmt, toCur, privacy, Sign.NONE)))
                    }
                    if (t.fee > 0) add(Triple(Icons.Rounded.Info, ctx.getString(R.string.fee), formatMoney(t.fee, currency, privacy, Sign.NONE)))
                }
                t.isSplit -> add(
                    Triple(
                        Icons.Rounded.AccountBalanceWallet, ctx.getString(R.string.paid_with),
                        t.splits.joinToString("\n") { p ->
                            val a = data.accountById[p.accountId]
                            "${a?.name ?: "?"}: ${formatMoney(p.amount, a?.currency ?: currency, privacy, Sign.NONE)}"
                        },
                    )
                )
                else -> add(Triple(Icons.Rounded.AccountBalanceWallet, ctx.getString(if (t.kind == TxKind.INCOME) R.string.to_account else R.string.paid_with), data.accountById[t.accountId]?.name ?: "?"))
            }
            t.viaId?.let { data.platformById[it] }?.let { add(Triple(Icons.Rounded.SyncAlt, ctx.getString(R.string.via), it.name)) }
            val inMain = data.fx.toMainOrNull(t.amount, currency)
            if (showMain && currency != data.mainCurrency && t.kind != TxKind.TRANSFER && inMain != null) {
                add(Triple(Icons.Rounded.CurrencyExchange, ctx.getString(R.string.in_main_currency, data.mainCurrency), "≈ " + formatMoney(inMain, data.mainCurrency, privacy, Sign.NONE)))
            }
            if (t.note.isNotBlank()) add(Triple(Icons.AutoMirrored.Rounded.Notes, ctx.getString(R.string.note_label), t.note.trim()))
            if (t.recurringId != null) add(Triple(Icons.Rounded.Info, ctx.getString(R.string.origin), ctx.getString(R.string.origin_recurring)))
            if (t.importRef != null) add(Triple(Icons.Rounded.Info, ctx.getString(R.string.origin), ctx.getString(R.string.origin_imported)))
        }
        Column(Modifier.fillMaxWidth().clip(WShape.card).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 6.dp)) {
            rows.forEachIndexed { i, (icon, label, value) ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 60.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                DetailRow(icon, label, value)
            }
        }

        // Linked: what this entry belongs to, or its fees and refunds (tap one to open it).
        val parent = t.linkedTo?.let { data.txnById[it] }
        val children = data.linkedTo[t.id].orEmpty()
        if (parent != null || children.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.linked_entries), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            Column(Modifier.fillMaxWidth().clip(WShape.card).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(vertical = 4.dp)) {
                parent?.let { p ->
                    LinkedRow(stringResource(if (t.link == app.wallettracker.data.LinkKind.FEE) R.string.link_fee_of else R.string.link_refund_of), p, data) { onOpen(p.id) }
                }
                children.forEach { c ->
                    LinkedRow(stringResource(if (c.link == app.wallettracker.data.LinkKind.FEE) R.string.link_kind_fee_short else R.string.link_kind_refund_short), c, data) { onOpen(c.id) }
                }
            }
        }
        // A purchase can get its fee (e.g. the bank's 1% abroad) or a refund, already linked.
        if (t.kind == TxKind.EXPENSE && t.linkedTo == null) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { onAddLinked(app.wallettracker.data.LinkKind.FEE) }, modifier = Modifier.weight(1f), shape = WShape.button) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.link_kind_fee_short), maxLines = 1)
                }
                androidx.compose.material3.OutlinedButton(onClick = { onAddLinked(app.wallettracker.data.LinkKind.REFUND) }, modifier = Modifier.weight(1f), shape = WShape.button) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.link_kind_refund_short), maxLines = 1)
                }
            }
            // Paid for others too: each of them owes a share (goes to "Crediti e debiti").
            if (onSplit != null) {
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.OutlinedButton(onClick = onSplit, modifier = Modifier.fillMaxWidth(), shape = WShape.button) {
                    Icon(Icons.Rounded.Group, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.split_title))
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().height(56.dp), shape = WShape.button) {
            Icon(Icons.Rounded.Edit, null)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.edit_entry), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** One linked entry: what it is to this one, its description and amount; tap to open it. */
@Composable
private fun LinkedRow(label: String, t: Txn, data: AppData, onClick: () -> Unit) {
    val ctx = LocalContext.current
    // A fee with no description says how much of the purchase it is ("1% del pagamento").
    val parent = t.linkedTo?.let { data.txnById[it] }
    val what = t.note.trim().ifEmpty {
        if (t.link == app.wallettracker.data.LinkKind.FEE && parent != null && parent.amount > 0) stringResource(R.string.fee_percent, percentText(t.amount * 100.0 / parent.amount))
        else t.categoryId?.let { data.categoryById[it]?.displayName(ctx) } ?: stringResource(R.string.fees)
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Link, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(what, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        MoneyText(t.amount, data.currencyOf(t), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
    }
}

/** "1", "1,5" (in the app's language): a percentage with at most one decimal. */
fun percentText(p: Double): String {
    val r = Math.round(p * 10) / 10.0
    return if (r == Math.floor(r)) r.toLong().toString() else String.format(java.util.Locale.getDefault(), "%.1f", r)
}
