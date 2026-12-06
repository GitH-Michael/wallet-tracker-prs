@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.label
import app.wallettracker.ui.allNames
import app.wallettracker.ui.theme.WShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import app.wallettracker.ui.subColor
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.TxKind
import app.wallettracker.domain.Calc
import app.wallettracker.domain.FEES_ID
import app.wallettracker.domain.PeriodType
import app.wallettracker.domain.TxFilter
import app.wallettracker.domain.UNCATEGORIZED_ID
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.BarChart
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.Dates
import app.wallettracker.ui.DonutChart
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.LabeledValue
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.tourTarget
import app.wallettracker.ui.SectionTitle
import app.wallettracker.ui.Sign
import app.wallettracker.ui.Slice
import app.wallettracker.ui.categoryLabel
import app.wallettracker.ui.theme.LocalExtraColors
import java.time.LocalDate

@Composable
fun ChartsScreen(
    vm: AppViewModel, onOpenFiltered: () -> Unit, onSummary: () -> Unit = {}, onOpenMap: (pin: Boolean) -> Unit = {}, onStoreCities: () -> Unit = {},
    onTrips: () -> Unit = {}, onOpenTrip: (Long) -> Unit = {}, onNewTrip: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val period by vm.chartPeriod.collectAsState()
    val currency = remember(data) { data.mainCurrency }
    val byCategory = remember(data, period) { Calc.spendingByCategory(data, period) }
    var openCategory by remember { mutableStateOf<Long?>(null) }
    val total = byCategory.sumOf { it.second }
    val series = remember(data, period) { Calc.spendingSeries(data, period) }
    val inPeriod = remember(data, period) { data.transactions.filter { period.contains(it.date) } }
    val inOut = remember(data, period) { Calc.inOut(data, inPeriod) }
    // As paid, per currency (the user's design: the purchase currency first, the main one small below).
    val asPaid = remember(data, period) { Calc.spendingByCategoryAsPaid(data, inPeriod) }
    val incomeCur = remember(data, period) { app.wallettracker.ui.perCurrency(inPeriod, { data.currencyOf(it) }) { Calc.income(it) }.filterValues { it != 0L } }
    val spentCur = remember(data, period) { app.wallettracker.ui.perCurrency(inPeriod, { data.currencyOf(it) }) { Calc.spending(it) }.filterValues { it != 0L } }
    val netCur = remember(incomeCur, spentCur) { (incomeCur.keys + spentCur.keys).associateWith { (incomeCur[it] ?: 0L) - (spentCur[it] ?: 0L) }.filterValues { it != 0L } }
    val extra = LocalExtraColors.current

    fun colorOf(id: Long): Color = when (id) {
        FEES_ID -> extra.transfer
        UNCATEGORIZED_ID -> Color(0xFF9E9E9E)
        else -> Color(data.categoryById[id]?.color ?: 0xFF9E9E9E.toInt())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.charts), fontWeight = FontWeight.SemiBold) },
                actions = {
                    androidx.compose.material3.TextButton(onClick = onSummary, modifier = Modifier.tourTarget("charts_summary")) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.monthly_summary_short))
                    }
                    app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val types = listOf(
                    PeriodType.WEEK to R.string.period_week,
                    PeriodType.MONTH to R.string.period_month,
                    PeriodType.YEAR to R.string.period_year,
                    PeriodType.ALL to R.string.period_all,
                )
                Column(Modifier.tourTarget("charts_period")) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    types.forEachIndexed { i, (t, label) ->
                        SegmentedButton(
                            selected = period.type == t,
                            onClick = { vm.chartPeriod.value = period.copy(type = t, anchor = LocalDate.now()) },
                            shape = SegmentedButtonDefaults.itemShape(i, types.size, WShape.segment),
                        ) { Text(stringResource(label), maxLines = 1) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val arrows = period.type != PeriodType.ALL
                    IconButton(onClick = { vm.chartPeriod.value = period.shift(-1) }, enabled = arrows) {
                        if (arrows) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous))
                    }
                    Text(
                        Dates.periodLabel(ctx, period),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    val canNext = arrows && !period.isCurrentOrFuture()
                    IconButton(onClick = { vm.chartPeriod.value = period.shift(1) }, enabled = canNext) {
                        if (arrows) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next))
                    }
                }
                }
            }

            item {
                SectionCard(Modifier.tourTarget("charts_totals")) {
                    Row(Modifier.fillMaxWidth()) {
                        app.wallettracker.ui.LabeledTotal(stringResource(R.string.income), incomeCur, data, extra.income, Modifier.weight(1f))
                        app.wallettracker.ui.LabeledTotal(stringResource(R.string.spent), spentCur, data, extra.expense, Modifier.weight(1f))
                        app.wallettracker.ui.LabeledTotal(
                            stringResource(R.string.net), netCur, data,
                            if (inOut.net >= 0) extra.income else extra.expense, Modifier.weight(1f),
                            sign = if (inOut.net > 0) Sign.PLUS else Sign.NONE,
                        )
                    }
                }
            }

            item {
                SectionCard {
                    SectionTitle(stringResource(R.string.spending_by_category))
                    if (byCategory.isEmpty()) {
                        EmptyState(Icons.Rounded.PieChart, stringResource(R.string.no_spending))
                    } else {
                        Spacer(Modifier.height(20.dp))
                        // Re-key so the donut animates again when the period changes.
                        key(period) {
                            DonutChart(
                                byCategory.map { (id, v) -> Slice(v.toFloat(), colorOf(id)) },
                                Modifier.size(200.dp).align(Alignment.CenterHorizontally).tourTarget("charts_donut"),
                                thickness = 26.dp,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(stringResource(R.string.spent), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    MoneyText(total, currency, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        byCategory.forEach { (id, v) ->
                            val icon = when (id) {
                                FEES_ID -> Icons.Rounded.Toll
                                else -> CategoryIcons.get(data.categoryById[id]?.icon)
                            }
                            val openList = {
                                val from = period.start?.toEpochDay()
                                val to = period.end?.toEpochDay()
                                vm.filter.value = when (id) {
                                    FEES_ID -> TxFilter(categories = setOf(FEES_ID), from = from, to = to)
                                    UNCATEGORIZED_ID -> TxFilter(kinds = setOf(TxKind.EXPENSE), from = from, to = to)
                                    else -> TxFilter(categories = setOf(id), from = from, to = to)
                                }
                                onOpenFiltered()
                            }
                            // Tapping a category with sub-categories shows how it splits; otherwise it opens its entries.
                            val hasSubs = id > 0 && data.subsOf(id).isNotEmpty()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(WShape.field)
                                    .clickable { if (hasSubs) openCategory = if (openCategory == id) null else id else openList() }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconBadge(icon, colorOf(id), size = 36.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(categoryLabel(ctx, data, id), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${(v * 100 / total.coerceAtLeast(1))}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(12.dp))
                                app.wallettracker.ui.MixedTotal(asPaid[id] ?: mapOf(currency to v), data, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (hasSubs) {
                                    Icon(
                                        if (openCategory == id) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            AnimatedVisibility(hasSubs && openCategory == id) {
                                val parts = remember(data, period, id) { Calc.spendingBySubcategory(data, period, id) }
                                Column(Modifier.padding(start = 52.dp, end = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    parts.forEach { (subId, sv) ->
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    subId?.let { data.subcategoryById[it] }?.label(ctx) ?: stringResource(R.string.no_subcategory),
                                                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                )
                                                MoneyText(sv, currency, style = MaterialTheme.typography.bodyMedium)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            LinearProgressIndicator(
                                                progress = { sv.toFloat() / v.coerceAtLeast(1) },
                                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                                color = subId?.let { data.subcategoryById[it] }?.let { subColor(it, data) } ?: colorOf(id),
                                                strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
                                            )
                                        }
                                    }
                                    TextButton(onClick = openList) { Text(stringResource(R.string.see_entries)) }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard {
                    SectionTitle(stringResource(R.string.spending_over_time))
                    Spacer(Modifier.height(16.dp))
                    val (size, buckets) = series
                    val today = LocalDate.now()
                    val labels = buckets.map { b ->
                        when (size) {
                            Calc.BucketSize.DAY ->
                                if (period.type == PeriodType.WEEK) Dates.narrowDay(b.start) else b.start.dayOfMonth.toString()
                            Calc.BucketSize.MONTH ->
                                if (period.type == PeriodType.YEAR) Dates.narrowMonth(b.start) else Dates.shortMonth(b.start)
                            Calc.BucketSize.YEAR -> b.start.year.toString()
                        }
                    }
                    val highlight = buckets.indexOfFirst { !today.isBefore(it.start) && !today.isAfter(it.end) }.takeIf { it >= 0 }
                    key(period) {
                        BarChart(buckets.map { it.value }, labels, Modifier.fillMaxWidth().height(180.dp).tourTarget("charts_bars"), highlight)
                    }
                    if (buckets.isNotEmpty()) {
                        val avg = buckets.sumOf { it.value } / buckets.size
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(
                                    when (size) {
                                        Calc.BucketSize.DAY -> R.string.avg_per_day
                                        Calc.BucketSize.MONTH -> R.string.avg_per_month
                                        Calc.BucketSize.YEAR -> R.string.avg_per_year
                                    }
                                ),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            MoneyText(avg, currency, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Where the money was spent: the world map with the cities of the period.
            item { SpendingMapCard(vm, data, period, onOpenMap, onOpenFiltered, onStoreCities) }

            // The trips of the period (Viaggi was a tab until 6 Dec 2026; the user put it here).
            item { TripsChartCard(data, period, onAll = onTrips, onOpen = onOpenTrip, onNew = onNewTrip) }
        }
    }
}
