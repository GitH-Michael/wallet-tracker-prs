@file:OptIn(ExperimentalMaterial3Api::class)

package app.wallettracker.ui.screens

import app.wallettracker.ui.theme.BudgetColors
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.TxKind
import app.wallettracker.domain.Calc
import app.wallettracker.domain.FEES_ID
import app.wallettracker.domain.Period
import app.wallettracker.domain.PeriodType
import app.wallettracker.ui.AppViewModel
import app.wallettracker.ui.CategoryIcons
import app.wallettracker.ui.Dates
import app.wallettracker.ui.EmptyState
import app.wallettracker.ui.IconBadge
import app.wallettracker.ui.IncomeExpenseBars
import app.wallettracker.ui.LabeledValue
import app.wallettracker.ui.MoneyText
import app.wallettracker.ui.SectionCard
import app.wallettracker.ui.SectionTitle
import app.wallettracker.ui.Sign
import app.wallettracker.ui.TxRow
import app.wallettracker.ui.categoryLabel
import app.wallettracker.ui.displayName
import app.wallettracker.ui.formatMoney
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** One month at a glance, compared with the month before. */
@Composable
fun MonthlySummaryScreen(vm: AppViewModel, onBack: () -> Unit, onOpenTx: (Long) -> Unit) {
    val ctx = LocalContext.current
    val data by vm.data.collectAsState()
    val extra = LocalExtraColors.current
    val privacy = LocalPrivacy.current
    var monthStart by rememberSaveable { mutableLongStateOf(YearMonth.now().atDay(1).toEpochDay()) }
    val month = YearMonth.from(LocalDate.ofEpochDay(monthStart))
    val period = Period(PeriodType.MONTH, month.atDay(1))
    val prevPeriod = period.shift(-1)
    val main = data.mainCurrency

    val inMonth = remember(data, month) { data.transactions.filter { period.contains(it.date) } }
    val io = remember(data, month) { Calc.inOut(data, inMonth) }
    // As paid, per currency (purchase currency first, the main one small below; mixed: the main total first).
    val asPaid = remember(data, month) { Calc.spendingByCategoryAsPaid(data, inMonth) }
    val incomeCur = remember(data, month) { app.wallettracker.ui.perCurrency(inMonth, { data.currencyOf(it) }) { Calc.income(it) }.filterValues { it != 0L } }
    val spentCur = remember(data, month) { app.wallettracker.ui.perCurrency(inMonth, { data.currencyOf(it) }) { Calc.spending(it) }.filterValues { it != 0L } }
    val netCur = remember(incomeCur, spentCur) { (incomeCur.keys + spentCur.keys).associateWith { (incomeCur[it] ?: 0L) - (spentCur[it] ?: 0L) }.filterValues { it != 0L } }
    val ioPrev = remember(data, month) { Calc.inOut(data, data.transactions.filter { prevPeriod.contains(it.date) }) }
    val cats = remember(data, month) { Calc.spendingByCategory(data, period) }
    val prevCats = remember(data, month) { Calc.spendingByCategory(data, prevPeriod).toMap() }
    val biggest = remember(data, month) {
        inMonth.filter { it.kind == TxKind.EXPENSE }.sortedByDescending { Calc.spendingMain(data, it) }.take(5)
    }
    val budgets = remember(data, month) { Calc.budgetUse(data, period) }
    val history = remember(data, month) { (5 downTo 0).map { month.minusMonths(it.toLong()) } }
    val historyTotals = remember(data, month) { Calc.monthlyTotals(data, history) }
    val isCurrent = month == YearMonth.now()
    val days = if (isCurrent) LocalDate.now().dayOfMonth else month.lengthOfMonth()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(stringResource(R.string.monthly_summary)) },
                actions = { app.wallettracker.ui.HideButton(Modifier.padding(end = 8.dp)) },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { monthStart = month.minusMonths(1).atDay(1).toEpochDay() }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous))
                    }
                    Text(
                        Dates.periodLabel(ctx, period), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    )
                    IconButton(onClick = { monthStart = month.plusMonths(1).atDay(1).toEpochDay() }, enabled = !isCurrent) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next))
                    }
                }
            }

            if (inMonth.isEmpty()) {
                item { EmptyState(Icons.Rounded.CalendarMonth, stringResource(R.string.no_entries_month)) }
            } else {
                item {
                    SectionCard {
                        Row(Modifier.fillMaxWidth()) {
                            app.wallettracker.ui.LabeledTotal(stringResource(R.string.income), incomeCur, data, extra.income, Modifier.weight(1f))
                            app.wallettracker.ui.LabeledTotal(stringResource(R.string.spent), spentCur, data, extra.expense, Modifier.weight(1f))
                            app.wallettracker.ui.LabeledTotal(
                                stringResource(R.string.net), netCur, data, if (io.net >= 0) extra.income else extra.expense,
                                Modifier.weight(1f), sign = if (io.net > 0) Sign.PLUS else Sign.NONE,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        val lines = buildList {
                            if (io.income > 0) {
                                val rate = (io.net * 100.0 / io.income).roundToInt()
                                val text = if (rate >= 0) ctx.getString(R.string.saved_share, rate) else ctx.getString(R.string.overspent_share, -rate)
                                add(text to (if (rate >= 0) extra.income else extra.expense))
                            }
                            if (ioPrev.spending > 0) {
                                val diff = ((io.spending - ioPrev.spending) * 100.0 / ioPrev.spending).roundToInt()
                                val text = when {
                                    diff > 0 -> ctx.getString(R.string.spent_more, diff)
                                    diff < 0 -> ctx.getString(R.string.spent_less, -diff)
                                    else -> ctx.getString(R.string.spent_same)
                                }
                                add(text to (if (diff > 0) extra.expense else extra.income))
                            }
                            add(ctx.getString(R.string.avg_day_spending, formatMoney(io.spending / days.coerceAtLeast(1), main, privacy)) to Color.Unspecified)
                            add(ctx.getString(R.string.entries_in_month, inMonth.size) to Color.Unspecified)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            lines.forEach { (text, color) ->
                                Text("• $text", style = MaterialTheme.typography.bodyMedium, color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color)
                            }
                        }
                    }
                }

                item {
                    SectionCard {
                        SectionTitle(stringResource(R.string.last_six_months))
                        Spacer(Modifier.height(16.dp))
                        key(month) {
                            IncomeExpenseBars(
                                historyTotals.map { it.income }, historyTotals.map { it.spending },
                                history.map { Dates.shortMonth(it.atDay(1)) },
                                Modifier.fillMaxWidth().height(160.dp), highlight = history.lastIndex,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Legend(extra.income, stringResource(R.string.income))
                            Legend(extra.expense, stringResource(R.string.spent))
                        }
                    }
                }

                if (cats.isNotEmpty()) {
                    item {
                        SectionCard {
                            SectionTitle(stringResource(R.string.spending_by_category))
                            Spacer(Modifier.height(8.dp))
                            cats.take(8).forEach { (id, v) ->
                                val prev = prevCats[id]
                                val change = when {
                                    prev == null || prev == 0L -> stringResource(R.string.new_this_month)
                                    else -> {
                                        val d = ((v - prev) * 100.0 / prev).roundToInt()
                                        if (d == 0) "=" else (if (d > 0) "▲ " else "▼ ") + "${abs(d)}%"
                                    }
                                }
                                val up = prev != null && v > prev
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val icon = if (id == FEES_ID) Icons.Rounded.Toll else CategoryIcons.get(data.categoryById[id]?.icon)
                                    val color = if (id == FEES_ID) extra.transfer else Color(data.categoryById[id]?.color ?: 0xFF9E9E9E.toInt())
                                    IconBadge(icon, color, size = 34.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(categoryLabel(ctx, data, id), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        change, style = MaterialTheme.typography.labelMedium,
                                        color = if (up) extra.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    app.wallettracker.ui.MixedTotal(asPaid[id] ?: mapOf(main to v), data, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                if (budgets.isNotEmpty()) {
                    item {
                        SectionCard {
                            SectionTitle(stringResource(R.string.budget))
                            Spacer(Modifier.height(12.dp))
                            budgets.forEach { u ->
                                val label = u.budget.categoryId?.let { data.categoryById[it]?.displayName(ctx) } ?: stringResource(R.string.budget_total)
                                val p by animateFloatAsState(u.ratio.coerceIn(0f, 1f), tween(800), label = "b")
                                Column(Modifier.padding(bottom = 12.dp)) {
                                    Row {
                                        Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${formatMoney(u.spent, main, privacy)} / ${formatMoney(u.budget.amount, main, privacy)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (u.ratio > 1f) BudgetColors.over else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { p },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                        color = BudgetColors.of(u.ratio),
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        gapSize = 0.dp,
                                        drawStopIndicator = {},
                                    )
                                }
                            }
                        }
                    }
                }

                if (biggest.isNotEmpty()) {
                    item {
                        SectionCard {
                            SectionTitle(stringResource(R.string.biggest_expenses))
                            Spacer(Modifier.height(4.dp))
                            biggest.forEach { t -> TxRow(t, data, onClick = { onOpenTx(t.id) }) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
