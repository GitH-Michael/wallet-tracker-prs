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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.R
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import java.text.DecimalFormatSymbols
import java.util.Locale

/*
 * The app's own number pad for amounts (the user's choice, 5 Dec 2026): the phone's keyboard offers both
 * "," and "." and an app can't change that, so amount fields don't open it. Instead this pad slides up:
 * big digits, ONE decimal separator (the app language's: "," in Italian/Portuguese/Spanish, "." in English),
 * delete (hold: clear) and ✓. The fields stay real text fields (cursor, paste, hardware keys); whatever
 * arrives is turned into the one separator.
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
            val shown = shownTarget(state)
            Box(Modifier.weight(1f).then(if (open) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) { content() }
            AnimatedVisibility(
                open,
                enter = slideInVertically(tween(220)) { it } + expandVertically(tween(220), expandFrom = Alignment.Top),
                exit = slideOutVertically(tween(200)) { it } + shrinkVertically(tween(200), shrinkTowards = Alignment.Top),
            ) {
                if (shown != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), tonalElevation = 3.dp, shadowElevation = 8.dp) {
                    KeypadPanel(state, shown, Modifier.navigationBarsPadding())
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
            val shown = shownTarget(state)
            AnimatedVisibility(state.target != null, enter = fadeIn(tween(150)) + expandVertically(tween(200)), exit = fadeOut(tween(160)) + shrinkVertically(tween(200))) {
                if (shown != null) KeypadPanel(state, shown, Modifier.padding(top = 12.dp), compact = true)
            }
        }
    }
}

/**
 * The field the pad shows: the open one, or the last one while the pad slides away. (2.2.0 drew nothing once
 * closed, so ✓ and the phone's Back made the pad vanish at once instead of sliding down.)
 */
@Composable
private fun shownTarget(state: KeypadState): KeypadTarget? {
    val last = remember { arrayOfNulls<KeypadTarget>(1) }
    state.target?.let { last[0] = it }
    return state.target ?: last[0]
}

/** What's being typed. */
private class Typing(var expr: String) {
    /** Opened on an amount already there: the first digit replaces it (like selected text). */
    var fresh = expr.isNotEmpty()
}

@Composable
private fun KeypadPanel(state: KeypadState, target: KeypadTarget, modifier: Modifier = Modifier, compact: Boolean = false) {
    val focus = LocalFocusManager.current
    val view = LocalView.current
    val sep = decimalSeparator()
    // False while the pad slides away: keys do nothing then.
    val active = state.target?.key == target.key
    val typing = remember(target.key) { Typing(target.text()) }
    // The field changed from outside (a chip, "1%"…): start again from it. Only real changes of the field count
    // (it updates after its own screen), so what's being typed is never reset half-way.
    LaunchedEffect(target.key) {
        androidx.compose.runtime.snapshotFlow { target.text() }.collect { v ->
            if (v != typing.expr) { typing.expr = v; typing.fresh = v.isNotEmpty() }
        }
    }
    BackHandler(enabled = active) { focus.clearFocus(); state.close() }

    fun push(newExpr: String) {
        typing.expr = newExpr
        target.onText(newExpr)
    }
    fun press(k: String) {
        if (!active) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val replacing = typing.fresh && (k.first().isDigit() || k == sep.toString())
        typing.fresh = false
        val e = if (replacing) "" else typing.expr
        when (k) {
            "⌫" -> push(e.dropLast(1))
            "C" -> push("")
            "✓" -> { focus.clearFocus(); state.close() }
            sep.toString() -> if (target.decimals > 0 && !e.contains(sep)) push(e + (if (e.isEmpty()) "0" else "") + sep)
            else -> { // a digit
                val intPart = e.substringBefore(sep)
                val room = if (e.contains(sep)) target.decimals - e.substringAfter(sep).length else 9 - intPart.length
                if (room <= 0) return
                // No "007": a leading zero is replaced.
                if (!e.contains(sep) && intPart == "0") push(e.dropLast(1) + k) else push(e + k)
            }
        }
    }

    // Like the GrapheneOS keyboard (the user's wish, 7 Dec 2026): the NUMBERS are the biggest keys, with big
    // figures and small gaps; delete and ✓ share a narrow column on the right, each about one digit key in size.
    //   1 2 3 ⌫
    //   4 5 6 ⌫
    //   7 8 9 ✓
    //   0 0 , ✓
    val h = if (compact) 54.dp else 64.dp
    val gap = 6.dp
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (compact) 0.dp else 8.dp)) {
        val d = (maxWidth - gap * 3) / 3.5f // a digit key; the right column is half of one
        val side = d / 2
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) { row.forEach { k -> Key(k, Modifier.width(d).height(h)) { press(k) } } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Key("0", Modifier.width(d * 2 + gap).height(h)) { press("0") }
                    Key(sep.toString(), Modifier.width(d).height(h)) { press(sep.toString()) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Key("⌫", Modifier.width(side).height(h * 2 + gap), onLongClick = { press("C") }) { press("⌫") }
                Key("✓", Modifier.width(side).height(h * 2 + gap)) { press("✓") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(k: String, modifier: Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (k) {
        "✓" -> scheme.primary to scheme.onPrimary
        "⌫" -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    val shape: Shape = WShape.field
    Box(
        modifier.scale(if (pressed) 0.94f else 1f).clip(shape).background(bg)
            .combinedClickable(interactionSource = src, indication = androidx.compose.material3.ripple(), onClick = onClick, onLongClick = onLongClick)
            .testTag("key_$k"),
        contentAlignment = Alignment.Center,
    ) {
        when (k) {
            "⌫" -> Icon(Icons.AutoMirrored.Rounded.Backspace, stringResource(R.string.keypad_delete), Modifier.size(24.dp), tint = fg)
            "✓" -> Icon(Icons.Rounded.Check, stringResource(R.string.keypad_done), Modifier.size(26.dp), tint = fg)
            else -> Text(k, color = fg, fontSize = 40.sp, fontWeight = FontWeight.Normal)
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
