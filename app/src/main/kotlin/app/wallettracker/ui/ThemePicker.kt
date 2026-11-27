package app.wallettracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.data.AppTheme
import app.wallettracker.ui.theme.styleOf
import app.wallettracker.ui.theme.themeOrder

fun themeNameRes(t: AppTheme): Int = when (t) {
    AppTheme.LIME -> R.string.theme_name_lime
    AppTheme.EMBER -> R.string.theme_name_ember
    AppTheme.GLASS -> R.string.theme_name_glass
    AppTheme.NEON -> R.string.theme_name_neon
    AppTheme.MINIMAL -> R.string.theme_name_minimal
}

fun themeDescRes(t: AppTheme): Int = when (t) {
    AppTheme.LIME -> R.string.theme_desc_lime
    AppTheme.EMBER -> R.string.theme_desc_ember
    AppTheme.GLASS -> R.string.theme_desc_glass
    AppTheme.NEON -> R.string.theme_desc_neon
    AppTheme.MINIMAL -> R.string.theme_desc_minimal
}

/**
 * Live mini previews of the five themes; tap to choose.
 * [row] = one compact sideways-scrolling row (Settings): three cards plus a peek of the fourth,
 * so it's clear there are more. Otherwise a 3 + 2 grid showing all of them (first-launch setup).
 */
@Composable
fun ThemePicker(
    selected: AppTheme,
    onSelect: (AppTheme) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    row: Boolean = false,
) {
    if (row) {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val gap = 10.dp
            val start = contentPadding.calculateStartPadding(LayoutDirection.Ltr)
            val cardWidth = (maxWidth - start - gap * 3 - 28.dp) / 3
            // Start with the chosen theme in view.
            val state = rememberLazyListState(initialFirstVisibleItemIndex = (themeOrder.indexOf(selected) - 2).coerceAtLeast(0))
            LazyRow(state = state, contentPadding = contentPadding, horizontalArrangement = Arrangement.spacedBy(gap)) {
                items(themeOrder) { t -> ThemePreviewCard(t, t == selected, Modifier.width(cardWidth)) { onSelect(t) } }
            }
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth().padding(contentPadding)) {
        val gap = 8.dp
        val cardWidth = (maxWidth - gap * 2) / 3
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            themeOrder.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    row.forEach { t -> ThemePreviewCard(t, t == selected, Modifier.width(cardWidth)) { onSelect(t) } }
                }
            }
        }
    }
}

/** A tiny home screen drawn in the theme's own colours and corners. */
@Composable
fun ThemePreviewCard(theme: AppTheme, selected: Boolean, modifier: Modifier = Modifier.width(124.dp), onClick: () -> Unit) {
    val s = styleOf(theme)
    val p = s.preview
    val r = (s.radius.value * 0.55f).dp
    val frame = RoundedCornerShape(r + 6.dp)
    val inner = RoundedCornerShape(r)
    val border = s.cardBorder
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(116f / 196f)
                .clip(frame)
                .background(p.background)
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, frame),
        ) {
            Column(Modifier.fillMaxSize().padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Balance card
                Column(
                    Modifier.fillMaxWidth().clip(inner).background(p.card)
                        .then(if (border != null) Modifier.border(1.dp, border, inner) else Modifier)
                        .padding(7.dp),
                ) {
                    Text(stringResource(R.string.total_balance), fontSize = 8.sp, color = p.muted, maxLines = 1)
                    // The balance is green (positive) in every theme, as in the real home screen.
                    Text("€ 1.752", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = s.extra.income, fontFamily = s.numberFont, maxLines = 1)
                }
                // Donut + bars
                Row(
                    Modifier.fillMaxWidth().clip(inner).background(p.card)
                        .then(if (border != null) Modifier.border(1.dp, border, inner) else Modifier)
                        .padding(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(Modifier.size(26.dp)) {
                        val stroke = 6.dp.toPx()
                        val d = size.minDimension - stroke
                        val tl = Offset(stroke / 2, stroke / 2)
                        drawArc(p.accent, -90f, 220f, false, tl, Size(d, d), style = Stroke(stroke))
                        drawArc(p.accent2, 130f, 140f, false, tl, Size(d, d), style = Stroke(stroke))
                    }
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Bar(1f, p.muted.copy(alpha = 0.5f))
                        Bar(0.65f, p.muted.copy(alpha = 0.5f))
                    }
                }
                // Entries
                repeat(2) { i ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 2.dp)) {
                        Box(Modifier.size(12.dp).clip(if (s.radius.value < 8f) RoundedCornerShape(2.dp) else CircleShape).background(if (i == 0) p.accent2 else p.accent))
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.weight(1f)) { Bar(1f, p.muted.copy(alpha = 0.35f)) }
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.width(18.dp)) { Bar(1f, if (i == 0) s.extra.expense else s.extra.income) }
                    }
                }
                Spacer(Modifier.weight(1f))
                // Bottom bar
                Row(
                    Modifier.fillMaxWidth().clip(inner).background(p.card).padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(20.dp, 9.dp).clip(RoundedCornerShape(r / 2 + 2.dp)).background(p.accent))
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(p.muted.copy(alpha = 0.6f)))
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(p.muted.copy(alpha = 0.6f)))
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(themeNameRes(theme)), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(
            stringResource(themeDescRes(theme)), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth(fraction).height(5.dp).clip(RoundedCornerShape(3.dp)).background(color))
}
