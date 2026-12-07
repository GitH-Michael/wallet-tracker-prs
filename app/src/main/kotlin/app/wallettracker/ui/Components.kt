package app.wallettracker.ui

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import app.wallettracker.ui.theme.WShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.isSpecified
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.staticCompositionLocalOf
import app.wallettracker.R
import app.wallettracker.data.AppData
import app.wallettracker.data.TxKind
import app.wallettracker.data.Txn
import app.wallettracker.domain.Money
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.LocalPrivacy

enum class Sign { NONE, PLUS, MINUS }

/** What the big and the small line of each entry row show (Settings → Entries), provided by the app's root. */
val LocalRowLayout = staticCompositionLocalOf { app.wallettracker.data.RowField.CATEGORY to app.wallettracker.data.RowField.SUBCATEGORY }

/** Hides / shows all amounts (provided by the app's root). */
val LocalPrivacyToggle = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The "hide amounts" eye: the same button in the top bar of every screen.
 * Tinted in the theme's accent; solid while amounts are hidden, so you can tell at a glance.
 */
@Composable
fun HideButton(modifier: Modifier = Modifier) {
    val hidden = LocalPrivacy.current
    val toggle = LocalPrivacyToggle.current
    val colors = if (hidden) {
        IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    } else {
        IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            contentColor = MaterialTheme.colorScheme.primary,
        )
    }
    FilledTonalIconButton(onClick = toggle, colors = colors, modifier = modifier) {
        Icon(
            if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = stringResource(R.string.privacy_toggle),
        )
    }
}

/** Formats an amount, masking it when privacy mode is on. */
fun formatMoney(cents: Long, currency: String, privacy: Boolean, sign: Sign = Sign.NONE): String {
    val base = Money.format(kotlin.math.abs(cents), currency)
    val prefix = when {
        sign == Sign.PLUS -> "+"
        sign == Sign.MINUS -> "−"
        cents < 0 -> "−"
        else -> ""
    }
    val text = prefix + base
    return if (privacy) Money.mask(text) else text
}

@Composable
fun MoneyText(
    cents: Long,
    currency: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    sign: Sign = Sign.NONE,
    fontWeight: FontWeight? = null,
) {
    Text(
        formatMoney(cents, currency, LocalPrivacy.current, sign),
        modifier = modifier,
        style = style,
        color = color,
        fontWeight = fontWeight,
        maxLines = 1,
    )
}

/** Whether amounts paid in another currency also show the main-currency equivalent, small (Settings → Currencies). */
val LocalShowMain = staticCompositionLocalOf { true }

/** "≈ € 12,30" for an amount paid in [currency], or "" when it's the main currency, the setting is off or there's no rate yet. */
@Composable
fun mainEquivalent(cents: Long, currency: String, data: app.wallettracker.data.AppData, sign: Sign = Sign.NONE): String {
    if (!LocalShowMain.current || currency.isBlank() || currency == data.mainCurrency) return ""
    val inMain = data.fx.toMainOrNull(cents, currency) ?: return ""
    return "≈ " + formatMoney(inMain, data.mainCurrency, LocalPrivacy.current, sign)
}

/**
 * An amount as paid (the purchase's currency), and below it, small, the same in the main currency — only
 * when it was paid in another currency and the setting is on (the user's design).
 */
@Composable
fun PaidAmount(
    cents: Long,
    currency: String,
    data: app.wallettracker.data.AppData,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = Color.Unspecified,
    sign: Sign = Sign.NONE,
    fontWeight: FontWeight? = FontWeight.SemiBold,
    align: Alignment.Horizontal = Alignment.End,
) {
    Column(modifier, horizontalAlignment = align) {
        MoneyText(cents, currency, style = style, color = color, sign = sign, fontWeight = fontWeight)
        val small = mainEquivalent(cents, currency, data, sign)
        if (small.isNotEmpty()) Text(small, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * A total of amounts paid in different currencies ([byCurrency]: currency → amount as paid).
 * - One currency: that amount big, and the main-currency equivalent small below (if the setting is on).
 * - Several: the total in the main currency big, and each currency as paid on its own small line below
 *   (the user's choice, 5 Dec 2026).
 */
@Composable
fun MixedTotal(
    byCurrency: Map<String, Long>,
    data: app.wallettracker.data.AppData,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = Color.Unspecified,
    sign: Sign = Sign.NONE,
    fontWeight: FontWeight? = FontWeight.SemiBold,
    align: Alignment.Horizontal = Alignment.End,
) {
    val parts = byCurrency.filterValues { it != 0L }
    when {
        parts.isEmpty() -> PaidAmount(0, data.mainCurrency, data, modifier, style, color, sign, fontWeight, align)
        parts.size == 1 -> parts.entries.first().let { (cur, v) -> PaidAmount(v, cur, data, modifier, style, color, sign, fontWeight, align) }
        else -> Column(modifier, horizontalAlignment = align) {
            MoneyText(parts.entries.sumOf { (cur, v) -> data.fx.toMain(v, cur) }, data.mainCurrency, style = style, color = color, sign = sign, fontWeight = fontWeight)
            parts.entries.sortedByDescending { (cur, v) -> kotlin.math.abs(data.fx.toMain(v, cur)) }.forEach { (cur, v) ->
                Text(formatMoney(v, cur, LocalPrivacy.current, sign), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** Round coloured badge with an icon, used for categories and accounts. */
@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 40.dp, filled: Boolean = false) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) color else color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) Color.White else color,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/** Icon of a sub-category: its own, or its category's (same style as categories). */
fun subIcon(s: app.wallettracker.data.Subcategory, categoryIcon: String?): ImageVector =
    CategoryIcons.get(s.icon.ifBlank { categoryIcon ?: "category" })

/** Round badge for a sub-category, drawn exactly like a category's (tinted icon on a soft circle). */
@Composable
fun SubBadge(s: app.wallettracker.data.Subcategory, categoryIcon: String?, color: Color, size: Dp = 36.dp) =
    IconBadge(subIcon(s, categoryIcon), color, size)

/** Colour shown for a sub-category: its own, or its category's. */
fun subColor(s: app.wallettracker.data.Subcategory, data: AppData): Color =
    Color(s.color ?: data.categoryById[s.categoryId]?.color ?: 0xFF9E9E9E.toInt())

@Composable
fun ColorDot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** The active theme's card outline (Night glass, Techno neon, Clean minimal), or none. */
@Composable
fun cardBorder(): androidx.compose.foundation.BorderStroke? =
    app.wallettracker.ui.theme.LocalWalletStyle.current.cardBorder?.let { androidx.compose.foundation.BorderStroke(1.dp, it) }

/** Card used to group content on every screen; corners and outline follow the theme. */
@Composable
fun SectionCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val shape = WShape.card
    val border = cardBorder()
    if (onClick != null) {
        // Pressed: the card sinks a little (a soft, quick feedback), then springs back.
        val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.975f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 900f), label = "press")
        Card(onClick = onClick, modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }, shape = shape, colors = colors, border = border, interactionSource = src) {
            Column(Modifier.padding(20.dp), content = content)
        }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = shape, colors = colors, border = border) {
            Column(Modifier.padding(20.dp), content = content)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Donut chart that sweeps in when it first appears. */
data class Slice(val value: Float, val color: Color)

@Composable
fun DonutChart(
    slices: List<Slice>,
    modifier: Modifier = Modifier,
    thickness: Dp = 22.dp,
    center: @Composable () -> Unit = {},
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val strokePx = thickness.toPx()
            val diameter = size.minDimension - strokePx
            val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val arcSize = Size(diameter, diameter)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(strokePx))
            val total = slices.sumOf { it.value.toDouble() }.toFloat()
            if (total <= 0f) return@Canvas
            val gap = if (slices.size > 1) 2.5f else 0f
            var start = -90f
            val sweepTotal = 360f * progress.value
            for (s in slices) {
                val sweep = (s.value / total) * 360f
                val visible = (minOf(start + sweep, -90f + sweepTotal) - start).coerceAtLeast(0f)
                if (visible > gap) {
                    drawArc(
                        s.color, start + gap / 2, visible - gap, false, topLeft, arcSize,
                        style = Stroke(strokePx, cap = StrokeCap.Butt),
                    )
                }
                start += sweep
            }
        }
        center()
    }
}

/** Simple bar chart. Bars grow in when shown; the highlighted bar uses the accent colour. */
@Composable
fun BarChart(
    values: List<Long>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    highlight: Int? = null,
) {
    val progress = remember(values) { Animatable(0f) }
    LaunchedEffect(values) { progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val measurer = rememberTextMeasurer()
    val barColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val highlightColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val labelHeight = 18.dp.toPx()
        val chartHeight = size.height - labelHeight
        val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1L
        val slot = size.width / values.size
        val barWidth = (slot * 0.62f).coerceAtMost(28.dp.toPx())
        drawLine(gridColor, Offset(0f, chartHeight), Offset(size.width, chartHeight), strokeWidth = 1.dp.toPx())
        // Show at most ~8 labels so they never overlap.
        val labelEvery = ((values.size + 7) / 8).coerceAtLeast(1)
        values.forEachIndexed { i, v ->
            val h = (v.toFloat() / max) * (chartHeight - 4.dp.toPx()) * progress.value
            val x = i * slot + (slot - barWidth) / 2
            if (v > 0) {
                drawRoundRect(
                    color = if (i == highlight) highlightColor else barColor,
                    topLeft = Offset(x, chartHeight - h),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 3, barWidth / 3),
                )
            }
            if (i % labelEvery == 0 && i < labels.size) {
                val layout = measurer.measure(labels[i], labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(i * slot + (slot - layout.size.width) / 2, chartHeight + 4.dp.toPx()),
                )
            }
        }
    }
}

/** Income (green) and spending (red) side by side for each month; the highlighted month is fully coloured. */
@Composable
fun IncomeExpenseBars(
    income: List<Long>,
    spending: List<Long>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    highlight: Int? = null,
) {
    val progress = remember(income, spending) { Animatable(0f) }
    LaunchedEffect(income, spending) { progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val measurer = rememberTextMeasurer()
    val extra = LocalExtraColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(modifier) {
        if (income.isEmpty()) return@Canvas
        val labelHeight = 18.dp.toPx()
        val chartHeight = size.height - labelHeight
        val max = (income + spending).maxOrNull()?.takeIf { it > 0 } ?: 1L
        val slot = size.width / income.size
        val barWidth = (slot * 0.3f).coerceAtMost(18.dp.toPx())
        val gap = 3.dp.toPx()
        drawLine(gridColor, Offset(0f, chartHeight), Offset(size.width, chartHeight), strokeWidth = 1.dp.toPx())
        income.indices.forEach { i ->
            val alpha = if (highlight == null || i == highlight) 1f else 0.45f
            val center = i * slot + slot / 2
            listOf(income[i] to extra.income, spending[i] to extra.expense).forEachIndexed { k, (v, c) ->
                val h = (v.toFloat() / max) * (chartHeight - 4.dp.toPx()) * progress.value
                val x = if (k == 0) center - gap / 2 - barWidth else center + gap / 2
                if (v > 0) {
                    drawRoundRect(c.copy(alpha = alpha), Offset(x, chartHeight - h), Size(barWidth, h), CornerRadius(barWidth / 3, barWidth / 3))
                }
            }
            if (i < labels.size) {
                val layout = measurer.measure(labels[i], labelStyle)
                drawText(layout, topLeft = Offset(center - layout.size.width / 2, chartHeight + 4.dp.toPx()))
            }
        }
    }
}

/**
 * One entry in a list, kept simple: two short lines on each side.
 * Left: what it was (the description, or the sub-category / category) and, below, just the category level.
 * Right: the amount and, below, the account (or the value in the main currency for foreign money).
 * [onLongClick] starts selecting.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TxRow(
    t: Txn, data: AppData, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null,
    verticalPadding: Dp = 14.dp,
    /** Size of the whole row (Settings → entry size); 1 = normal. */
    scale: Float = 1f,
) {
    fun androidx.compose.ui.text.TextStyle.s() = if (scale == 1f) this else copy(
        fontSize = fontSize * scale,
        lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight,
    )
    val ctx = LocalContext.current
    val extra = LocalExtraColors.current
    val category = t.categoryId?.let { data.categoryById[it] }
    val sub = t.subcategoryId?.let { data.subcategoryById[it] }
    val note = t.note.trim()
    val via = t.viaId?.let { data.platformById[it]?.name }
    val accounts = when {
        t.kind == TxKind.TRANSFER -> "${data.accountById[t.accountId]?.name ?: "?"} → ${data.accountById[t.toAccountId]?.name ?: "?"}"
        t.isSplit -> t.splits.joinToString(" + ") { data.accountById[it.accountId]?.name ?: "?" }
        else -> data.accountById[t.accountId]?.name ?: ""
    } + (via?.let { " · $it" } ?: "")
    val (titleField, subtitleField) = LocalRowLayout.current
    val title: String
    val subtitle: String
    if (t.kind == TxKind.TRANSFER) {
        title = note.ifEmpty { stringResource(R.string.kind_transfer) }
        subtitle = accounts
    } else {
        // A fee/refund linked to another entry says which one it belongs to.
        val parent = t.linkedTo?.let { data.txnById[it] }
        val linkLine = parent?.let { p -> stringResource(R.string.linked_for, p.note.trim().ifEmpty { p.categoryId?.let { data.categoryById[it]?.displayName(ctx) } ?: "" }) } ?: ""
        // A fee linked to a purchase always shows as the locked "Commissioni" category.
        val isFee = t.link == app.wallettracker.data.LinkKind.FEE
        // A bill divided into categories: "Cibo +2".
        val categoryText = (if (isFee) stringResource(R.string.fees) else category?.displayName(ctx) ?: stringResource(R.string.uncategorized)) +
            (if (t.hasParts) " +${t.parts.size - 1}" else "")
        val feeSub = stringResource(R.string.fee_sub)
        // The store, else the city, else "Online".
        val where = t.place.trim().ifEmpty { t.city.trim() }.ifEmpty { if (t.online) stringResource(R.string.place_online) else "" }
        fun value(f: app.wallettracker.data.RowField): String = when (f) {
            app.wallettracker.data.RowField.CATEGORY -> categoryText
            app.wallettracker.data.RowField.SUBCATEGORY -> if (isFee) feeSub else sub?.label(ctx).orEmpty()
            app.wallettracker.data.RowField.NOTE -> note
            app.wallettracker.data.RowField.PLACE -> where
            app.wallettracker.data.RowField.NONE -> ""
        }
        // The chosen field; if this entry has nothing there, the next useful thing (never the same text twice).
        title = value(titleField).ifEmpty { listOf(categoryText, note, where).first { it.isNotEmpty() } }
        subtitle = if (subtitleField == app.wallettracker.data.RowField.NONE) "" else
            listOf(value(subtitleField), linkLine, note, where).firstOrNull { it.isNotEmpty() && it != title }.orEmpty()
    }
    val currency = data.currencyOf(t)
    val (sign, color) = when (t.kind) {
        TxKind.EXPENSE -> Sign.MINUS to extra.expense
        TxKind.INCOME -> Sign.PLUS to extra.income
        TxKind.TRANSFER -> Sign.NONE to MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(WShape.field)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = verticalPadding * scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = 46.dp * scale
        when {
            t.kind == TxKind.TRANSFER -> IconBadge(Icons.Rounded.SwapHoriz, extra.transfer, size = icon)
            t.link == app.wallettracker.data.LinkKind.FEE -> IconBadge(Icons.Rounded.Percent, extra.expense, size = icon)
            sub != null -> SubBadge(sub, category?.icon, subColor(sub, data), size = icon)
            else -> IconBadge(CategoryIcons.get(category?.icon), Color(category?.color ?: 0xFF9E9E9E.toInt()), size = icon)
        }
        Spacer(Modifier.width(16.dp * scale))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp * scale)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium.s(), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // Part of a trip: a small suitcase (the user's choice: trip entries show everywhere, marked).
                if (t.tripId != null) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Luggage, stringResource(R.string.trip_mark), Modifier.size(16.dp * scale), tint = MaterialTheme.colorScheme.primary)
                }
            }
            if (subtitle.isNotEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium.s(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp * scale)) {
            MoneyText(t.amount, currency, color = color, sign = sign, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium.s())
            val under = when {
                t.kind == TxKind.TRANSFER && t.fee > 0 -> stringResource(R.string.fee_short, formatMoney(t.fee, currency, LocalPrivacy.current))
                t.kind == TxKind.TRANSFER -> ""
                else -> mainEquivalent(t.amount, currency, data).ifEmpty { accounts }
            }
            if (under.isNotEmpty()) {
                Text(
                    under, style = MaterialTheme.typography.labelMedium.s(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (t.kind == TxKind.TRANSFER) extra.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Amount that can be negative (e.g. a credit card balance), typed on the number keyboard.
 * Number keyboards have no minus key, so a round +/− button sets the sign.
 * [text] keeps the "-" prefix convention used by Money.parseSigned.
 */
@Composable
fun SignedAmountField(
    text: String,
    onChange: (String) -> Unit,
    symbol: String,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val negative = text.startsWith("-")
    val abs = text.removePrefix("-")
    val extra = LocalExtraColors.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background((if (negative) extra.expense else extra.income).copy(alpha = 0.18f))
                .clickable { onChange(if (negative) abs else "-$abs") },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (negative) "−" else "+",
                color = if (negative) extra.expense else extra.income,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(8.dp))
        app.wallettracker.ui.MoneyField(
            value = abs,
            onValueChange = { v -> if (Money.isValidInput(v)) onChange((if (negative) "-" else "") + v) },
            label = label?.let { { Text(it) } },
            placeholder = { Text("0") },
            suffix = { Text(symbol) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
            shape = app.wallettracker.ui.theme.WShape.field,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End),
        )
    }
}

@Composable
fun LabeledValue(label: String, cents: Long, currency: String, color: Color, modifier: Modifier = Modifier, sign: Sign = Sign.NONE) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        // titleMedium keeps the normal font in every theme, so three amounts always fit side by side.
        MoneyText(cents, currency, color = color, sign = sign, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp), fontWeight = FontWeight.SemiBold)
    }
}

/**
 * [MixedTotal] on one line, for tight spots (day headers): the big text and the small one.
 * One currency: ("−R$ 120,00", "≈ −€ 20,00"). Several: ("−€ 35,00", "R$ 50,00 · € 20,00").
 */
@Composable
fun inlineTotal(byCurrency: Map<String, Long>, data: app.wallettracker.data.AppData, sign: Sign = Sign.NONE): Pair<String, String> {
    val privacy = LocalPrivacy.current
    val parts = byCurrency.filterValues { it != 0L }
    return when {
        parts.isEmpty() -> formatMoney(0, data.mainCurrency, privacy) to ""
        parts.size == 1 -> parts.entries.first().let { (cur, v) -> formatMoney(v, cur, privacy, sign) to mainEquivalent(v, cur, data, sign) }
        else -> formatMoney(parts.entries.sumOf { (cur, v) -> data.fx.toMain(v, cur) }, data.mainCurrency, privacy, sign) to
            parts.entries.joinToString(" · ") { (cur, v) -> formatMoney(v, cur, privacy) }
    }
}

/** A label over a total of several currencies (see [MixedTotal]). */
@Composable
fun LabeledTotal(label: String, byCurrency: Map<String, Long>, data: app.wallettracker.data.AppData, color: Color, modifier: Modifier = Modifier, sign: Sign = Sign.NONE) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        MixedTotal(byCurrency, data, style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp), color = color, sign = sign, align = Alignment.Start)
    }
}

/** Adds up amounts per currency: [items] → currency → total. */
fun <T> perCurrency(items: Iterable<T>, currency: (T) -> String, amount: (T) -> Long): Map<String, Long> {
    val m = LinkedHashMap<String, Long>()
    for (i in items) { val c = currency(i); m[c] = (m[c] ?: 0L) + amount(i) }
    return m
}

/** How categories / sub-categories are ordered, and how to change it (provided by the app's root). */
val LocalCategorySort = staticCompositionLocalOf<Pair<app.wallettracker.data.CategorySort, (app.wallettracker.data.CategorySort) -> Unit>> {
    app.wallettracker.data.CategorySort.MOST_USED to {}
}

/** A "sort" button opening the choice: most used, A→Z, Z→A, recently added, first added. */
@Composable
fun CategorySortButton() {
    val (mode, set) = LocalCategorySort.current
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Box {
        androidx.compose.material3.IconButton(onClick = { open = true }) {
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort_title))
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                app.wallettracker.data.CategorySort.MOST_USED to R.string.sort_most_used, app.wallettracker.data.CategorySort.AZ to R.string.sort_az,
                app.wallettracker.data.CategorySort.ZA to R.string.sort_za, app.wallettracker.data.CategorySort.NEWEST to R.string.sort_newest,
                app.wallettracker.data.CategorySort.OLDEST to R.string.sort_oldest,
            ).forEach { (m, label) ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(label), fontWeight = if (m == mode) FontWeight.SemiBold else FontWeight.Normal) },
                    onClick = { set(m); open = false },
                    leadingIcon = { if (m == mode) Icon(androidx.compose.material.icons.Icons.Rounded.Done, null) },
                )
            }
        }
    }
}

/** Categories in the user's order. */
fun sortedCategories(list: List<app.wallettracker.data.Category>, data: AppData, mode: app.wallettracker.data.CategorySort, ctx: android.content.Context) =
    app.wallettracker.domain.CategoryOrder.sort(list, mode, { it.displayName(ctx) }, { it.id }, { data.categoryUses[it.id] ?: 0 })

/** Sub-categories in the user's order. */
fun sortedSubs(list: List<app.wallettracker.data.Subcategory>, data: AppData, mode: app.wallettracker.data.CategorySort, ctx: android.content.Context) =
    app.wallettracker.domain.CategoryOrder.sort(list, mode, { it.label(ctx) }, { it.id }, { data.subcategoryUses[it.id] ?: 0 })
