package app.wallettracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.ui.theme.WShape

/*
 * The pieces of the entry form (the user's wish, 6 Dec 2026: "consistency between the design of each part").
 * Only three kinds of things: boxed fields (typed or picked, as before), boxed tiles for choosing one of a few
 * (same box, same corners, same border as the fields), and buttons.
 */

/**
 * Tiles in an even grid, [columns] per row, all the same size: the type of entry, the accounts, the date, the
 * platforms… The chosen one is filled with the theme's colour.
 */
@Composable
fun <T> ChoiceTiles(
    items: List<T>,
    columns: Int,
    isSelected: (T) -> Boolean,
    onClick: (T) -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = true,
    /** How wide each tile of a row is compared with the others (default: all the same). */
    weights: List<Float>? = null,
    content: @Composable RowScope.(T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEachIndexed { i, item ->
                    val sel = isSelected(item)
                    Surface(
                        onClick = { onClick(item) },
                        shape = WShape.field,
                        color = if (sel) scheme.primaryContainer else scheme.surface,
                        border = BorderStroke(1.dp, if (sel) scheme.primary else scheme.outline),
                        modifier = Modifier.weight(weights?.getOrNull(i) ?: 1f).heightIn(min = 48.dp).semantics { selected = sel },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides if (sel) scheme.onPrimaryContainer else scheme.onSurface) { content(item) }
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The text of a tile: one line, cut with "…" when too long. */
@Composable
fun RowScope.TileText(text: String, weighted: Boolean = false) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = if (weighted) Modifier.weight(1f, fill = false) else Modifier,
    )
}

/** A slim row with a small switch (the whole row toggles it), e.g. "Comprato online". */
@Composable
fun SwitchRow(title: String, icon: ImageVector?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(WShape.field)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
        }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(0.8f))
    }
}

/**
 * One option of the "Opzioni aggiuntive" menu: one slim row with its icon, its name, what's chosen on the right
 * and an arrow (or [trailing], e.g. a switch); a thin line under it. The user's wish (6 Dec 2026), after big
 * tiles and groups made that menu a mess: one short list, every option the same small row.
 */
@Composable
fun OptionRow(
    icon: ImageVector, title: String, value: String?, onClick: (() -> Unit)?,
    modifier: Modifier = Modifier, valueStrong: Boolean = false, trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(WShape.small).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).then(modifier)
                .heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = scheme.primary)
            Spacer(Modifier.width(16.dp))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (value != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    value, Modifier.widthIn(max = 150.dp), style = MaterialTheme.typography.bodyMedium,
                    color = if (valueStrong) scheme.primary else scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                trailing != null -> trailing()
                onClick != null -> Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = scheme.onSurfaceVariant)
            }
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 42.dp), color = scheme.outlineVariant.copy(alpha = 0.6f))
    }
}

/** An option that's on or off: the same slim row, with a small switch (the whole row toggles it). */
@Composable
fun OptionSwitchRow(icon: ImageVector, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    OptionRow(
        icon, title, null, onClick = null,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        trailing = { Switch(checked = checked, onCheckedChange = null, modifier = Modifier.scale(0.8f)) },
    )
}

/** A choice in a small list (a trip, a platform…): icon, name, a line under it, a tick on the chosen one. */
@Composable
fun ListChoiceRow(icon: ImageVector, title: String, selected: Boolean, subtitle: String? = null, accent: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(WShape.small)
            .background(if (selected) scheme.primaryContainer.copy(alpha = 0.5f) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = scheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (accent) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Icon(androidx.compose.material.icons.Icons.Rounded.Check, null, tint = scheme.primary)
    }
}

/** How many things are in use in the menu: a small round number. */
@Composable
private fun CountBadge(count: Int) {
    if (count <= 0) return
    Spacer(Modifier.width(8.dp))
    Box(Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
        Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
    }
}

/**
 * "Opzioni aggiuntive": opens the menu with the things used less often. The user picked it out of eight versions
 * (6 Dec 2026): a line across the page with the button sitting on it, like "show more", so it reads as a tool that
 * opens something rather than one more field. Under it, small, what's in use in the menu ([summary]); [count] how many.
 */
@Composable
fun MoreOptionsButton(title: String, summary: String?, count: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.HorizontalDivider(Modifier.weight(1f), color = scheme.outlineVariant)
            Surface(onClick = onClick, shape = WShape.pill, color = scheme.surfaceContainerHigh, contentColor = scheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp)) {
                Row(Modifier.heightIn(min = 40.dp).padding(start = 14.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp), tint = scheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.labelLarge)
                    CountBadge(count)
                    Icon(Icons.Rounded.KeyboardArrowUp, null, Modifier.padding(start = 4.dp).size(20.dp))
                }
            }
            androidx.compose.material3.HorizontalDivider(Modifier.weight(1f), color = scheme.outlineVariant)
        }
        if (summary != null) Text(
            summary, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}
