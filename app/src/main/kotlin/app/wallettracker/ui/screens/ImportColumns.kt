@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.statements.ColumnMapping
import app.wallettracker.data.statements.StatementDates
import app.wallettracker.data.statements.StatementTable
import app.wallettracker.data.statements.TableImport
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.Dates
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.Sign
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.WShape
import kotlin.math.abs

/**
 * "Colonne del file": for a table from any bank, which column is the date, the description and the amount.
 * The app's guess is already filled in; a live preview shows the first lines as they'll be read.
 * Confirmed once per layout: the next file like this one goes straight to the review.
 */
@Composable
fun ColumnsContent(step: AppViewModel.ColumnsStep, currency: String, modifier: Modifier = Modifier, onCancel: () -> Unit, onConfirm: (ColumnMapping) -> Unit) {
    val t = step.table
    var m by remember(step) { mutableStateOf(step.columns) }
    var two by remember(step) { mutableStateOf(step.columns.amount == null && (step.columns.credit != null || step.columns.debit != null)) }
    val effective = if (two) m.copy(amount = null) else m.copy(credit = null, debit = null)
    val preview = remember(effective) {
        if (!effective.complete) emptyList() else runCatching { TableImport.apply(t, effective).lines.take(6) }.getOrDefault(emptyList())
    }
    val extra = LocalExtraColors.current
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.import_columns_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.import_columns_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        ColumnPicker(t, stringResource(R.string.date), m.date.takeIf { it >= 0 }, optional = false) { c ->
            val values = t.dataRows.map { it.getOrNull(c ?: -1) }
            m = m.copy(date = c ?: -1, dateFormat = StatementDates.detect(values) ?: m.dateFormat)
        }
        if (m.date >= 0) DateFormatPicker(t.dataRows.firstNotNullOfOrNull { it.getOrNull(m.date)?.takeIf { v -> TableImport.text(v).isNotEmpty() } }, m.dateFormat) { m = m.copy(dateFormat = it) }
        ColumnPicker(t, stringResource(R.string.col_description), m.description.firstOrNull(), optional = false) { c ->
            m = m.copy(description = listOfNotNull(c) + m.description.drop(1).filter { it != c })
        }
        ColumnPicker(t, stringResource(R.string.col_description2), m.description.getOrNull(1), optional = true) { c ->
            m = m.copy(description = listOfNotNull(m.description.firstOrNull(), c?.takeIf { it != m.description.firstOrNull() }))
        }

        val options = listOf(false to R.string.amounts_one, true to R.string.amounts_two)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, label) ->
                SegmentedButton(selected = two == v, onClick = { two = v }, shape = SegmentedButtonDefaults.itemShape(i, options.size, WShape.segment)) {
                    Text(stringResource(label), maxLines = 2, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (!two) {
            ColumnPicker(t, stringResource(R.string.col_amount), m.amount, optional = false) { m = m.copy(amount = it) }
        } else {
            ColumnPicker(t, stringResource(R.string.col_in), m.credit, optional = true) { m = m.copy(credit = it) }
            ColumnPicker(t, stringResource(R.string.col_out), m.debit, optional = true) { m = m.copy(debit = it) }
        }
        ColumnPicker(t, stringResource(R.string.col_currency), m.currency, optional = true) { m = m.copy(currency = it) }
        ColumnPicker(t, stringResource(R.string.col_balance), m.balance, optional = true) { m = m.copy(balance = it) }

        Row(Modifier.fillMaxWidth().clickable { m = m.copy(invert = !m.invert) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.col_invert), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.col_invert_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = m.invert, onCheckedChange = { m = m.copy(invert = it) })
        }

        // Preview: the first lines exactly as they'll be read.
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = WShape.card, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.col_preview), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                if (preview.isEmpty()) {
                    Text(stringResource(R.string.col_preview_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                preview.forEachIndexed { i, l ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Dates.short(l.date), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(l.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.width(8.dp))
                        MoneyText(
                            abs(l.amount), l.currency.ifEmpty { currency }, fontWeight = FontWeight.SemiBold,
                            sign = if (l.amount < 0) Sign.MINUS else Sign.PLUS, color = if (l.amount < 0) extra.expense else extra.income,
                        )
                    }
                }
            }
        }

        Button(onClick = { onConfirm(effective) }, enabled = preview.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(56.dp), shape = WShape.button) {
            Text(stringResource(R.string.col_continue), style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
    }
}

/** A field that opens the list of the file's columns (name + an example value); optional ones offer "Nessuna". */
@Composable
private fun ColumnPicker(t: StatementTable, label: String, selected: Int?, optional: Boolean, onPick: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    fun title(i: Int) = t.name(i).ifEmpty { null }
    val colName = @Composable { i: Int -> title(i) ?: stringResource(R.string.col_n, i + 1) }
    Box {
        Surface(
            onClick = { open = true }, shape = WShape.field,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, if (selected == null && !optional) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().onGloballyPositioned { width = it.size.width },
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (selected == null) stringResource(R.string.col_none) else colName(selected),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected != null) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (selected != null) Text(t.sample(selected), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.width(with(density) { width.toDp() }).heightIn(max = 420.dp)) {
            if (optional) DropdownMenuItem(text = { Text(stringResource(R.string.col_none)) }, onClick = { open = false; onPick(null) })
            (0 until t.columns).forEach { i ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(colName(i), fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.sample(i).ifEmpty { "—" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    onClick = { open = false; onPick(i) },
                )
            }
        }
    }
}

/** How the file writes dates, with the first date shown as the app reads it ("20/11/2026 → 20 nov 2026"). */
@Composable
private fun DateFormatPicker(sample: Any?, format: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val labels = mapOf(
        "dmy" to R.string.datefmt_dmy, "mdy" to R.string.datefmt_mdy, "ymd" to R.string.datefmt_ymd,
        "text" to R.string.datefmt_text, "compact" to R.string.datefmt_compact,
    )
    fun shown(f: String): String {
        val read = StatementDates.parse(sample, f)?.let { Dates.short(it) } ?: "—"
        return "${TableImport.text(sample)} → $read"
    }
    Box {
        Surface(onClick = { open = true }, shape = WShape.field, color = MaterialTheme.colorScheme.surfaceContainerHigh, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.col_date_format), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(labels[format] ?: R.string.datefmt_dmy), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    if (sample != null) Text(shown(format), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            StatementDates.formats.forEach { f ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(stringResource(labels.getValue(f)), fontWeight = if (f == format) FontWeight.SemiBold else FontWeight.Normal)
                            if (sample != null) Text(shown(f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { open = false; onPick(f) },
                )
            }
        }
    }
}
