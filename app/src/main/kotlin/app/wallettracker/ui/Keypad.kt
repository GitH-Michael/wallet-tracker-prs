@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.wallettracker.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.domain.Money
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.util.Locale

/*
 * The app's own number pad for amounts (the user's choice, 5 Dec 2026): the phone's keyboard offers both
 * "," and "." and an app can't change that, so amount fields don't open it. Instead this pad slides up:
 * digits, ONE decimal separator (the app language's: "," in Italian/Portuguese/Spanish, "." in English),
 * delete, + and − for quick sums, and ✓. The fields stay real text fields (cursor, paste, hardware keys);
 * whatever arrives is turned into the one separator.
 */

/** The decimal separator of the app's language. */
fun decimalSeparator(locale: Locale = Locale.getDefault()): Char = DecimalFormatSymbols.getInstance(locale).decimalSeparator

/** "12.5" or "12,5" → the app language's separator, so an amount never shows both. */
fun oneSeparator(text: String): String { val s = decimalSeparator(); return text.replace('.', s).replace(',', s) }

/** The field the pad is typing into. */
class KeypadTarget(
    val key: Any,
    val text: () -> String,
    val onText: (String) -> Unit,
    /** How many decimals the field takes (2 for money). */
    val decimals: Int = 2,
)

@Stable
class KeypadState(val inline: Boolean) {
    var target by mutableStateOf<KeypadTarget?>(null)
        private set
    fun open(t: KeypadTarget) { target = t }
    fun closeIf(key: Any) { if (target?.key == key) target = null }
    fun close() { target = null }
}

/** The pad of this window (the app's root, or a dialog's own). */
val LocalKeypad = staticCompositionLocalOf<KeypadState?> { null }

/**
 * The app's root: screens above, the pad docked below when an amount field is in use (the screens get
 * shorter, like with the phone's keyboard).
 */
@Composable
fun KeypadHost(content: @Composable () -> Unit) {
    val state = remember { KeypadState(inline = false) }
    CompositionLocalProvider(LocalKeypad provides state) {
        Column(Modifier.fillMaxSize()) {
            val open = state.target != null
            Box(Modifier.weight(1f).then(if (open) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) { content() }
            AnimatedVisibility(
                open,
                enter = slideInVertically(tween(220)) { it } + expandVertically(tween(220), expandFrom = Alignment.Top),
                exit = slideOutVertically(tween(170)) { it } + shrinkVertically(tween(170), shrinkTowards = Alignment.Top),
            ) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), tonalElevation = 3.dp, shadowElevation = 8.dp) {
                    KeypadPanel(state, Modifier.navigationBarsPadding())
                }
            }
        }
    }
}

/** Inside a dialog: the pad opens under the dialog's own fields. */
@Composable
fun InlineKeypad(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val state = remember { KeypadState(inline = true) }
    CompositionLocalProvider(LocalKeypad provides state) {
        Column {
            content()
            AnimatedVisibility(state.target != null, enter = fadeIn(tween(150)) + expandVertically(tween(200)), exit = fadeOut(tween(100)) + shrinkVertically(tween(160))) {
                KeypadPanel(state, Modifier.padding(top = 12.dp), compact = true)
            }
        }
    }
}

/** What's being typed: the expression ("12,50+3") and the last amount sent to the field. */
private class Typing(var expr: String, var sent: String) {
    /** Opened on an amount already there: the first digit replaces it (like selected text). */
    var fresh = expr.isNotEmpty()
}

/** A result as the field shows it: money like "12,50" / "12", other numbers without trailing zeros. */
internal fun asInput(v: BigDecimal, decimals: Int): String =
    if (decimals == 2) Money.toInput(v.setScale(2, java.math.RoundingMode.HALF_UP).movePointRight(2).toLong())
    else v.setScale(decimals, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().let { if (it == "0") "" else it.replace('.', decimalSeparator()) }

/** Adds up "12,5+3−1" (either separator); null if it isn't a sum. */
internal fun evalSum(expr: String): BigDecimal? {
    if (expr.isEmpty()) return null
    var total = BigDecimal.ZERO
    var sign = 1
    val num = StringBuilder()
    fun flush(): Boolean {
        if (num.isEmpty()) return true
        val v = num.toString().replace(',', '.').let { if (it == ".") "0" else it }
        total = total.add(runCatching { BigDecimal(v) }.getOrNull()?.multiply(BigDecimal(sign)) ?: return false)
        num.clear()
        return true
    }
    for (c in expr) {
        when (c) {
            '+', '−', '-' -> { if (!flush()) return null; sign = if (c == '+') 1 else -1 }
            else -> num.append(c)
        }
    }
    return if (flush()) total else null
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadPanel(state: KeypadState, modifier: Modifier = Modifier, compact: Boolean = false) {
    val target = state.target ?: return
    val focus = LocalFocusManager.current
    val view = LocalView.current
    val sep = decimalSeparator()
    val typing = remember(target.key) { Typing(target.text(), target.text()) }
    var shown by remember(target.key) { mutableStateOf(typing.expr) }
    // The field changed from outside (a chip, "1%"…): start again from it.
    // The field changed from outside (a chip, "1%"…): start again from it. Only real changes of the field count
    // (it updates after its own screen), so a sum being typed is never reset half-way.
    LaunchedEffect(target.key) {
        androidx.compose.runtime.snapshotFlow { target.text() }.collect { v ->
            if (v != typing.sent) { typing.expr = v; typing.sent = v; typing.fresh = v.isNotEmpty(); shown = v }
        }
    }
    BackHandler { focus.clearFocus(); state.close() }

    fun push(newExpr: String) {
        typing.expr = newExpr
        shown = newExpr
        val sum = evalSum(newExpr)
        val isSum = newExpr.any { it == '+' || it == '−' }
        val out = when {
            newExpr.isEmpty() -> ""
            !isSum -> newExpr
            sum == null || sum.signum() < 0 -> return // not a valid amount yet: the field keeps the last one
            else -> asInput(sum, target.decimals)
        }
        typing.sent = out
        target.onText(out)
    }
    fun lastNumber(e: String) = e.takeLastWhile { it != '+' && it != '−' }
    fun press(k: String) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val replacing = typing.fresh && (k.first().isDigit() || k == sep.toString())
        typing.fresh = false
        val e = if (replacing) "" else typing.expr
        val cur = lastNumber(e)
        when (k) {
            "⌫" -> push(e.dropLast(1))
            "C" -> push("")
            "+", "−" -> when {
                e.isEmpty() -> Unit
                e.last() == '+' || e.last() == '−' -> push(e.dropLast(1) + k)
                else -> push(e + k)
            }
            "✓" -> {
                // A sum becomes its result; then the pad closes.
                if (e.any { it == '+' || it == '−' }) evalSum(e)?.takeIf { it.signum() >= 0 }?.let {
                    val r = asInput(it, target.decimals)
                    typing.expr = r; typing.sent = r; shown = r; target.onText(r)
                }
                focus.clearFocus()
                state.close()
            }
            sep.toString() -> if (!cur.contains(sep)) push(e + (if (cur.isEmpty()) "0" else "") + sep)
            else -> { // digits, "00"
                val dec = cur.substringAfter(sep, "")
                val intPart = cur.substringBefore(sep)
                val room = if (cur.contains(sep)) target.decimals - dec.length else 9 - intPart.length
                val add = k.take(room.coerceAtLeast(0))
                if (add.isEmpty()) return
                // No "007": a leading zero is replaced.
                if (!cur.contains(sep) && intPart == "0") push(e.dropLast(1) + add.trimStart('0').ifEmpty { "0" }) else push(e + add)
            }
        }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = if (compact) 0.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The sum being typed, and its result.
        val isSum = shown.any { it == '+' || it == '−' }
        AnimatedVisibility(isSum) {
            val r = evalSum(shown)
            Text(
                shown.replace("+", " + ").replace("−", " − ") + (r?.let { "  =  " + Money.toInput(it.setScale(2, java.math.RoundingMode.HALF_UP).movePointRight(2).toLong()).ifEmpty { "0" } } ?: ""),
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            )
        }
        val h = if (compact) 48.dp else 56.dp
        val rows = listOf(
            listOf("1", "2", "3", "⌫"),
            listOf("4", "5", "6", "+"),
            listOf("7", "8", "9", "−"),
            listOf(sep.toString(), "0", "00", "✓"),
        )
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k -> Key(k, h, onClick = { press(k) }, onLongClick = if (k == "⌫") ({ press("C") }) else null) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.Key(k: String, height: androidx.compose.ui.unit.Dp, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (k) {
        "✓" -> scheme.primary to scheme.onPrimary
        "+", "−", "⌫" -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    val shape: Shape = WShape.field
    Box(
        Modifier.weight(1f).height(height).scale(if (pressed) 0.94f else 1f).clip(shape).background(bg)
            .combinedClickable(interactionSource = src, indication = androidx.compose.material3.ripple(), onClick = onClick, onLongClick = onLongClick)
            .testTag("key_$k"),
        contentAlignment = Alignment.Center,
    ) {
        when (k) {
            "⌫" -> Icon(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.keypad_delete), tint = fg)
            "✓" -> Icon(Icons.Rounded.Check, stringResource(R.string.keypad_done), tint = fg)
            else -> Text(k, color = fg, fontSize = if (k.length > 1) 20.sp else 24.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * Hooks a text field to the pad: no phone keyboard, the pad opens while the field is focused, and the
 * field scrolls into view above it.
 */
@Composable
private fun keypadModifier(key: Any, text: String, onText: (String) -> Unit, decimals: Int): Modifier {
    val pad = LocalKeypad.current ?: return Modifier
    val kb = LocalSoftwareKeyboardController.current
    val bring = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val latest = rememberUpdated(text, onText)
    LaunchedEffect(focused, pad.target) {
        if (focused && pad.target?.key == key) { delay(260); runCatching { bring.bringIntoView() } }
    }
    return Modifier.bringIntoViewRequester(bring).onFocusChanged { f ->
        focused = f.isFocused
        if (f.isFocused) {
            kb?.hide()
            pad.open(KeypadTarget(key, { latest.text }, { latest.onText(it) }, decimals))
        } else pad.closeIf(key)
    }
}

/** The field's current text (as state, updated after the field is drawn) and what to call on a change. */
private class Latest(text: String, var onText: (String) -> Unit) { var text by mutableStateOf(text) }

@Composable
private fun rememberUpdated(text: String, onText: (String) -> Unit): Latest {
    val l = remember { Latest(text, onText) }
    l.onText = onText
    androidx.compose.runtime.SideEffect { l.text = text }
    return l
}

/** No phone keyboard for what's inside (the pad types instead). */
@Composable
fun NoPhoneKeyboard(content: @Composable () -> Unit) {
    if (LocalKeypad.current == null) content()
    else InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) { content() }
}

/**
 * An amount field typed with the app's own pad: the same look and parameters as OutlinedTextField.
 * What's typed or pasted gets the app language's one separator.
 */
@Composable
fun MoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    @Suppress("UNUSED_PARAMETER") keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    shape: Shape = WShape.field,
    textStyle: TextStyle = LocalTextStyle.current,
    decimals: Int = 2,
) {
    val key = remember { Any() }
    val change: (String) -> Unit = { v -> onValueChange(oneSeparator(v)) }
    NoPhoneKeyboard {
        OutlinedTextField(
            value = value, onValueChange = change,
            modifier = modifier.then(keypadModifier(key, value, change, decimals)),
            label = label, placeholder = placeholder, prefix = prefix,
            // A little space between the amount and its currency ("90 BRL", not "90BRL").
            suffix = suffix?.let { s -> { Box(Modifier.padding(start = 6.dp)) { s() } } },
            leadingIcon = leadingIcon, trailingIcon = trailingIcon, supportingText = supportingText,
            isError = isError, enabled = enabled, singleLine = singleLine, shape = shape, textStyle = textStyle,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
        )
    }
}

/** A bare amount field (the big one at the top of a new entry), typed with the pad. */
@Composable
fun MoneyBasicField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = LocalTextStyle.current,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    cursorBrush: Brush,
) {
    val key = remember { Any() }
    val change: (String) -> Unit = { v -> onValueChange(oneSeparator(v)) }
    NoPhoneKeyboard {
        BasicTextField(
            value = value, onValueChange = change,
            modifier = modifier.then(keypadModifier(key, value, change, 2)),
            textStyle = textStyle, visualTransformation = visualTransformation, singleLine = true, cursorBrush = cursorBrush,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
        )
    }
}
