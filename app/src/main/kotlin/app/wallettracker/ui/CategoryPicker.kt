@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.wallettracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import app.wallettracker.data.Defaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category as CategoryIcon
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.data.Category
import app.wallettracker.data.Subcategory
import app.wallettracker.ui.theme.WShape
import java.text.Normalizer
import kotlinx.coroutines.launch

/** Lower-case and without accents, so "attivita" finds "Attività". */
private fun String.searchable(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/**
 * Category, then sub-category: two fields that each open a menu with a search bar.
 * Picking a category that has sub-categories opens the sub-category menu straight away.
 * The search also finds sub-categories directly ("ub" → Trasporti › Uber) and picks both in one tap.
 * The sub-category field only appears when the chosen category has sub-categories.
 *
 * With [onCreateCategory] / [onCreateSubcategory], new ones can be made right inside the menu
 * (so an entry being typed is never lost). They return the new id, which is then selected.
 */
@Composable
fun CategoryFields(
    categories: List<Category>,
    subcategories: List<Subcategory>,
    categoryId: Long?,
    subcategoryId: Long?,
    showErrors: Boolean,
    onCreateCategory: (suspend (String, Map<String, String>) -> Long)? = null,
    onCreateSubcategory: (suspend (categoryId: Long, name: String, icon: String, color: Int?, names: Map<String, String>) -> Long)? = null,
    /** For "most used" order (how often each category / sub-category is used). */
    data: app.wallettracker.data.AppData? = null,
    onChange: (categoryId: Long?, subcategoryId: Long?) -> Unit,
) {
    val sort = LocalCategorySort.current.first
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf<Long?>(null) } // null = closed, -1 = categories, id = that category's subs
    val category = categories.find { it.id == categoryId }
    val subs = remember(subcategories, categoryId, sort) { ordered(subcategories.filter { it.categoryId == categoryId }, data, sort, ctx) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PickerField(
            label = stringResource(R.string.category),
            value = category?.displayName(ctx),
            placeholder = stringResource(R.string.choose_category),
            leading = category?.let { { IconBadge(CategoryIcons.get(it.icon), Color(it.color), size = 32.dp) } },
            isError = showErrors && category == null,
        ) { menu = -1L }
        if (category != null && subs.isNotEmpty()) {
            val chosen = subs.find { it.id == subcategoryId }
            PickerField(
                label = stringResource(R.string.subcategory),
                value = chosen?.label(ctx),
                placeholder = stringResource(R.string.choose_subcategory),
                leading = chosen?.let { s -> { SubBadge(s, category.icon, Color(s.color ?: category.color), size = 32.dp) } },
                isError = showErrors && subs.none { it.id == subcategoryId },
            ) { menu = category.id }
        } else if (category != null && onCreateSubcategory != null) {
            // A category with no sub-categories yet: offer to add one on the fly.
            TextButton(onClick = { menu = category.id }) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_subcategory_here))
            }
        }
    }

    menu?.let { m ->
        CategoryMenu(
            categories = categories,
            subcategories = subcategories,
            startIn = if (m == -1L) null else m,
            onCreateCategory = onCreateCategory,
            onCreateSubcategory = onCreateSubcategory,
            data = data,
            onPick = { c, s ->
                onChange(c, s)
                menu = null
            },
            onDismiss = { menu = null },
        )
    }
}

/**
 * Category and sub-category in ONE field ("Cibo › Drinks"): the entry form (the user's choice, 6 Dec 2026) and
 * the parts of a bill divided into categories. Same menu as [CategoryFields]: picking a category that has
 * sub-categories goes on to them; with [onCreateCategory] / [onCreateSubcategory] new ones can be made in it.
 */
@Composable
fun CompactCategoryField(
    categories: List<Category>,
    subcategories: List<Subcategory>,
    categoryId: Long?,
    subcategoryId: Long?,
    isError: Boolean,
    data: app.wallettracker.data.AppData?,
    modifier: Modifier = Modifier,
    onCreateCategory: (suspend (String, Map<String, String>) -> Long)? = null,
    onCreateSubcategory: (suspend (categoryId: Long, name: String, icon: String, color: Int?, names: Map<String, String>) -> Long)? = null,
    onChange: (categoryId: Long?, subcategoryId: Long?) -> Unit,
) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val category = categories.find { it.id == categoryId }
    val sub = subcategories.find { it.id == subcategoryId && it.categoryId == categoryId }
    val needsSub = category != null && sub == null && subcategories.any { it.categoryId == category.id }
    Box(modifier) {
        PickerField(
            label = stringResource(R.string.category),
            value = category?.let { c -> c.displayName(ctx) + (sub?.let { " › " + it.label(ctx) } ?: "") },
            placeholder = stringResource(R.string.choose_category),
            leading = category?.let { { IconBadge(CategoryIcons.get(it.icon), Color(it.color), size = 28.dp) } },
            isError = isError && (category == null || needsSub),
            icon = Icons.Rounded.CategoryIcon,
        ) { open = true }
    }
    if (open) {
        CategoryMenu(
            categories = categories, subcategories = subcategories, startIn = null,
            onCreateCategory = onCreateCategory, onCreateSubcategory = onCreateSubcategory, data = data,
            onPick = { c, s -> onChange(c, s); open = false },
            onDismiss = { open = false },
        )
    }
}

/**
 * Looks like a text field; tapping it opens a menu (a list, a calendar). The entry form uses it for every
 * field that's picked rather than typed, so they all look the same.
 */
@Composable
fun PickerField(
    label: String,
    value: String?,
    placeholder: String,
    leading: (@Composable () -> Unit)?,
    isError: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    val border = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    Surface(
        onClick = onClick,
        shape = WShape.field,
        border = BorderStroke(1.dp, border),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            } else if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    value ?: placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (value != null) FontWeight.Medium else FontWeight.Normal,
                    color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Rounded.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What the "new" dialog is creating. */
private sealed interface NewItem {
    val prefill: String
    data class Cat(override val prefill: String) : NewItem
    data class Sub(val categoryId: Long, override val prefill: String) : NewItem
}

/** The menu: search bar on top, alphabetical list below. [startIn] = open directly on a category's sub-categories. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryMenu(
    categories: List<Category>,
    subcategories: List<Subcategory>,
    startIn: Long?,
    onCreateCategory: (suspend (String, Map<String, String>) -> Long)?,
    onCreateSubcategory: (suspend (Long, String, String, Int?, Map<String, String>) -> Long)?,
    data: app.wallettracker.data.AppData?,
    onPick: (Long, Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sort = LocalCategorySort.current.first
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var inCategory by remember { mutableStateOf(startIn) }
    var query by remember { mutableStateOf("") }
    var newItem by remember { mutableStateOf<NewItem?>(null) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // In the order the user chose (most used first by default); the sort button sits next to "+".
    val byName = remember(categories, sort) {
        app.wallettracker.domain.CategoryOrder.sort(categories, sort, { it.displayName(ctx) }, { it.id }, { data?.categoryUses?.get(it.id) ?: 0 })
    }
    val subsOf = remember(subcategories, sort) { subcategories.groupBy { it.categoryId }.mapValues { (_, l) -> ordered(l, data, sort, ctx) } }
    val current = categories.find { it.id == inCategory }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).imePadding().padding(horizontal = 16.dp)) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                if (current != null) {
                    IconButton(onClick = { inCategory = null; query = "" }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    IconBadge(CategoryIcons.get(current.icon), Color(current.color), size = 32.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    current?.displayName(ctx) ?: stringResource(R.string.category),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = if (current == null) 8.dp else 0.dp).weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                CategorySortButton()
                // "+" = new category here, or a new sub-category inside the open category.
                // Whatever is typed in the search is used as the starting name.
                val canAdd = if (current == null) onCreateCategory != null else onCreateSubcategory != null
                if (canAdd) {
                    FilledTonalIconButton(onClick = {
                        newItem = if (current == null) NewItem.Cat(query.trim()) else NewItem.Sub(current.id, query.trim())
                    }) {
                        Icon(Icons.Rounded.Add, stringResource(if (current == null) R.string.new_category else R.string.add_subcategory))
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(if (current == null) R.string.search_category else R.string.search_subcategory)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                singleLine = true,
                shape = WShape.field,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            val q = query.trim().searchable()
            LazyColumn(Modifier.fillMaxWidth()) {
                if (current != null) {
                    // A category's sub-categories.
                    val all = subsOf[current.id] ?: emptyList()
                    val list = all.filter { q.isEmpty() || it.allNames().any { n -> n.searchable().contains(q) } }
                    items(list, key = { "s${it.id}" }) { s ->
                        MenuRow(
                            title = s.label(ctx), subtitle = null, icon = null, color = null, more = false,
                            leading = { SubBadge(s, current.icon, Color(s.color ?: current.color)) },
                        ) { onPick(current.id, s.id) }
                    }
                    // No sub-categories at all: the category can be used on its own.
                    if (all.isEmpty()) item {
                        MenuRow(stringResource(R.string.use_without_subcategory, current.displayName(ctx)), null, null, null, more = false, check = true) {
                            onPick(current.id, null)
                        }
                    }
                    if (list.isEmpty() && all.isNotEmpty()) item { NoResults() }
                } else if (q.isEmpty()) {
                    // All categories, A to Z.
                    items(byName, key = { "c${it.id}" }) { c ->
                        val has = !subsOf[c.id].isNullOrEmpty()
                        MenuRow(c.displayName(ctx), subtitle = null, icon = c.icon, color = c.color, more = has) {
                            if (has) inCategory = c.id else onPick(c.id, null)
                        }
                    }
                } else {
                    // Search: matching categories first, then matching sub-categories (picked in one tap).
                    val cats = byName.filter { it.displayName(ctx).searchable().contains(q) }
                    val subs = byName.flatMap { c -> (subsOf[c.id] ?: emptyList()).filter { it.allNames().any { n -> n.searchable().contains(q) } }.map { c to it } }
                    items(cats, key = { "c${it.id}" }) { c ->
                        val has = !subsOf[c.id].isNullOrEmpty()
                        MenuRow(c.displayName(ctx), subtitle = null, icon = c.icon, color = c.color, more = has) {
                            if (has) { inCategory = c.id; query = "" } else onPick(c.id, null)
                        }
                    }
                    items(subs, key = { "s${it.second.id}" }) { (c, s) ->
                        MenuRow(
                            s.label(ctx), subtitle = c.displayName(ctx), icon = null, color = null, more = false,
                            leading = { SubBadge(s, c.icon, Color(s.color ?: c.color)) },
                        ) { onPick(c.id, s.id) }
                    }
                    if (cats.isEmpty() && subs.isEmpty()) item { NoResults() }
                }
            }
        }
    }

    when (val item = newItem) {
        null -> Unit
        is NewItem.Cat -> NameDialog(
            title = stringResource(R.string.new_category),
            hint = stringResource(R.string.new_category_quick_hint),
            prefill = item.prefill,
            taken = { n -> categories.any { it.displayName(ctx).searchable() == n.trim().searchable() } },
            onDismiss = { newItem = null },
        ) { name, names ->
            newItem = null
            scope.launch {
                val id = onCreateCategory?.invoke(name, names) ?: return@launch
                // Straight to its (empty) sub-categories: add one, or use the category on its own.
                query = ""
                inCategory = id
            }
        }
        is NewItem.Sub -> SubcategoryDialog(
            title = stringResource(R.string.add_subcategory),
            initial = null,
            categoryColor = categories.find { it.id == item.categoryId }?.color ?: 0xFF9E9E9E.toInt(),
            categoryIcon = categories.find { it.id == item.categoryId }?.icon,
            prefillName = item.prefill,
            taken = { n -> (subsOf[item.categoryId] ?: emptyList()).any { it.allNames().any { x -> x.searchable() == n.trim().searchable() } } },
            onDismiss = { newItem = null },
        ) { name, icon, color, names ->
            newItem = null
            scope.launch {
                val id = onCreateSubcategory?.invoke(item.categoryId, name, icon, color, names) ?: return@launch
                onPick(item.categoryId, id)
            }
        }
    }
}

@Composable
private fun NameDialog(title: String, hint: String?, prefill: String, taken: (String) -> Boolean, onDismiss: () -> Unit, onCreate: (String, Map<String, String>) -> Unit) {
    var text by remember { mutableStateOf(prefill.replaceFirstChar { it.uppercase() }) }
    val names = rememberNamesState(text, emptyMap())
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val exists = text.isNotBlank() && taken(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text, onValueChange = { text = it; names.onTyped(it) }, singleLine = true, shape = WShape.field,
                    label = { Text(stringResource(R.string.name)) },
                    isError = exists,
                    supportingText = if (exists) ({ Text(stringResource(R.string.subcategory_exists)) }) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                NameTranslation(text, names)
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank() && !exists, onClick = { onCreate(text.trim(), names.names(text)) }) { Text(stringResource(R.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Create or edit a sub-category: name, icon (same set and style as categories; default: the
 * category's) and colour (default: the category's).
 */
@Composable
fun SubcategoryDialog(
    title: String,
    initial: Subcategory?,
    categoryColor: Int,
    categoryIcon: String?,
    prefillName: String = "",
    taken: (String) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: String, color: Int?, names: Map<String, String>) -> Unit,
) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(initial?.label(ctx) ?: prefillName.replaceFirstChar { it.uppercase() }) }
    val names = rememberNamesState(name, initial?.names ?: emptyMap())
    var icon by remember { mutableStateOf(initial?.icon ?: "") }
    var color by remember { mutableStateOf(initial?.color) }
    val exists = name.isNotBlank() && taken(name)
    val shown = Color(color ?: categoryColor)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(CategoryIcons.get(icon.ifBlank { categoryIcon ?: "category" }), shown, size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it; names.onTyped(it) }, singleLine = true, shape = WShape.field,
                        label = { Text(stringResource(R.string.name)) }, isError = exists,
                        supportingText = if (exists) ({ Text(stringResource(R.string.subcategory_exists)) }) else null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.weight(1f),
                    )
                }
                NameTranslation(name, names)
                Text(stringResource(R.string.icon), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryIcons.all.forEach { (key, vector) ->
                        val sel = key == icon
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(if (sel) shown else MaterialTheme.colorScheme.surfaceContainerHighest)
                                .clickable { icon = if (sel) "" else key },
                            contentAlignment = Alignment.Center,
                        ) { Icon(vector, null, Modifier.size(22.dp), tint = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Text(stringResource(R.string.color), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilterChip(
                    selected = color == null, onClick = { color = null },
                    label = { Text(stringResource(R.string.color_as_category)) },
                    leadingIcon = { ColorDot(Color(categoryColor), 14.dp) },
                )
                app.wallettracker.ui.screens.ColorPicker(color ?: -1) { color = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !exists, onClick = { onSave(name.trim(), icon, color, names.names(name)) }) {
                Text(stringResource(if (initial == null) R.string.create else R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun MenuRow(
    title: String, subtitle: String?, icon: String?, color: Int?, more: Boolean, check: Boolean = false,
    leading: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        } else if (icon != null && color != null) {
            IconBadge(CategoryIcons.get(icon), Color(color), size = 36.dp)
            Spacer(Modifier.width(14.dp))
        } else if (check) {
            Icon(Icons.Rounded.Check, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (more) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoResults() {
    Text(
        stringResource(R.string.no_results),
        Modifier.fillMaxWidth().padding(24.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Names in both app languages for something the user types. The language it's typed in is recognised
 * automatically (the user can correct it with a tap); the other language is translated automatically
 * on the phone, until the user edits it by hand.
 */
class NamesState(private val appLang: String, typed: String, initial: Map<String, String>) {
    var lang by mutableStateOf(initial.entries.firstOrNull { it.value == typed }?.key ?: (app.wallettracker.domain.Translate.detect(typed) ?: appLang))
    private var langChosen = initial.isNotEmpty()
    val otherLang: String get() = if (lang == app.wallettracker.domain.Translate.IT) app.wallettracker.domain.Translate.EN else app.wallettracker.domain.Translate.IT
    var other by mutableStateOf(initial[otherLang] ?: app.wallettracker.domain.Translate.translate(typed, lang, otherLang))
    var otherEdited by mutableStateOf(false)

    fun onTyped(t: String) {
        if (!langChosen) lang = app.wallettracker.domain.Translate.detect(t) ?: appLang
        if (!otherEdited) other = app.wallettracker.domain.Translate.translate(t, lang, otherLang)
    }

    fun pick(l: String, typed: String) {
        langChosen = true
        lang = l
        if (!otherEdited) other = app.wallettracker.domain.Translate.translate(typed, lang, otherLang)
    }

    fun names(typed: String): Map<String, String> = mapOf(lang to typed.trim(), otherLang to other.trim().ifBlank { typed.trim() })
}

@Composable
fun rememberNamesState(typed: String, initial: Map<String, String>): NamesState {
    val lang = appLanguage(LocalContext.current)
    return remember { NamesState(lang, typed, initial) }
}

@Composable
private fun languageName(l: String) = stringResource(if (l == app.wallettracker.domain.Translate.IT) R.string.lang_it else R.string.lang_en)

/** Under a name field: which language it's written in (tap to correct) and the translation (editable). */
@Composable
fun NameTranslation(typed: String, st: NamesState) {
    if (typed.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.typed_in), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            app.wallettracker.domain.Translate.languages.forEach { l ->
                FilterChip(selected = st.lang == l, onClick = { st.pick(l, typed) }, label = { Text(languageName(l)) })
            }
        }
        OutlinedTextField(
            value = st.other,
            onValueChange = { st.other = it; st.otherEdited = true },
            label = { Text(stringResource(if (st.otherLang == app.wallettracker.domain.Translate.IT) R.string.translation_in_it else R.string.translation_in_en)) },
            supportingText = { Text(stringResource(R.string.translation_auto_hint)) },
            singleLine = true, shape = WShape.field, modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun ordered(list: List<Subcategory>, data: app.wallettracker.data.AppData?, sort: app.wallettracker.data.CategorySort, ctx: android.content.Context) =
    app.wallettracker.domain.CategoryOrder.sort(list, sort, { it.label(ctx) }, { it.id }, { data?.subcategoryUses?.get(it.id) ?: 0 })
