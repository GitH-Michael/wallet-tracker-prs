package app.wallettracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.wallettracker.data.AppTheme

/** Colours that Material doesn't have a slot for. */
data class ExtraColors(val income: Color, val expense: Color, val transfer: Color, val isDark: Boolean)

/** A small palette used to draw theme previews (the picker shows every theme, not just the active one). */
data class PreviewColors(val background: Color, val card: Color, val accent: Color, val accent2: Color, val text: Color, val muted: Color)

/** Everything that makes a theme: colours, corner sizes, card borders, number font. */
data class WalletStyle(
    val id: AppTheme,
    val dark: Boolean,
    val colors: ColorScheme,
    val extra: ExtraColors,
    val radius: Dp,
    val cardBorder: Color?,
    val numberFont: FontFamily?,
    val preview: PreviewColors,
) {
    private fun r(scale: Float) = RoundedCornerShape((radius.value * scale).dp)
    val card: Shape get() = r(1f)
    val button: Shape get() = r(0.9f)
    val field: Shape get() = r(0.78f)
    val small: Shape get() = r(0.66f)
    val pill: Shape get() = if (radius < 8.dp) r(1f) else RoundedCornerShape(28.dp)

    /** Base shape for segmented buttons: pill ends, or square-ish for sharp themes. */
    val segment: CornerBasedShape get() = if (radius < 8.dp) RoundedCornerShape(radius) else RoundedCornerShape(50)

    /** Material's own shapes (dialogs, sheets, menus, chips) scaled to the theme. */
    val materialShapes: Shapes
        get() = if (radius < 8.dp) {
            Shapes(
                extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(3.dp), medium = RoundedCornerShape(radius),
                large = RoundedCornerShape(radius), extraLarge = RoundedCornerShape(radius + 2.dp),
            )
        } else Shapes()
}

val LocalWalletStyle = staticCompositionLocalOf { styleOf(AppTheme.LIME) }

/** Privacy mode: when true every amount is masked. */
val LocalPrivacy = staticCompositionLocalOf { false }

val LocalExtraColors = staticCompositionLocalOf { styleOf(AppTheme.LIME).extra }

/** Theme-aware shapes, used instead of fixed corner sizes everywhere. */
object WShape {
    val card: Shape @Composable @ReadOnlyComposable get() = LocalWalletStyle.current.card
    val button: Shape @Composable @ReadOnlyComposable get() = LocalWalletStyle.current.button
    val field: Shape @Composable @ReadOnlyComposable get() = LocalWalletStyle.current.field
    val small: Shape @Composable @ReadOnlyComposable get() = LocalWalletStyle.current.small
    val pill: Shape @Composable @ReadOnlyComposable get() = LocalWalletStyle.current.pill
    val segment: CornerBasedShape @Composable @ReadOnlyComposable get() = LocalWalletStyle.current.segment
}

// ---------------------------------------------------------------- the five themes

private val darkExtra = ExtraColors(income = Color(0xFF7EE787), expense = Color(0xFFFF7B72), transfer = Color(0xFF9DB1C9), isDark = true)

/** Lime dark: black and lime. The default. */
private val lime = WalletStyle(
    id = AppTheme.LIME,
    dark = true,
    colors = darkColorScheme(
        primary = Color(0xFFA6F52E), onPrimary = Color(0xFF142400),
        primaryContainer = Color(0xFF2C4A06), onPrimaryContainer = Color(0xFFCDFF8C),
        secondary = Color(0xFFBFCBAD), onSecondary = Color(0xFF2A331F),
        secondaryContainer = Color(0xFF3B4A2A), onSecondaryContainer = Color(0xFFDCE7C8),
        tertiary = Color(0xFF7FD8E6), onTertiary = Color(0xFF00363D),
        background = Color(0xFF0F110D), onBackground = Color(0xFFE3E7DB),
        surface = Color(0xFF0F110D), onSurface = Color(0xFFE3E7DB),
        surfaceVariant = Color(0xFF2A2F25), onSurfaceVariant = Color(0xFFB9C0AF),
        surfaceContainerLowest = Color(0xFF0A0C08), surfaceContainerLow = Color(0xFF161913),
        surfaceContainer = Color(0xFF1B1E18), surfaceContainerHigh = Color(0xFF242820),
        surfaceContainerHighest = Color(0xFF2F332A),
        outline = Color(0xFF6F7766), outlineVariant = Color(0xFF3C4235),
        error = Color(0xFFFF7B72), onError = Color(0xFF3B0907),
    ),
    extra = darkExtra,
    radius = 20.dp,
    cardBorder = null,
    numberFont = null,
    preview = PreviewColors(Color(0xFF0F110D), Color(0xFF1B1E18), Color(0xFFA6F52E), Color(0xFF3D8BFD), Color(0xFFE3E7DB), Color(0xFF6F7766)),
)

/**
 * Ember dark: black and orange. Panels are neutral black/grey (no brown tint, the user's request);
 * orange is used only as the accent.
 */
private val ember = WalletStyle(
    id = AppTheme.EMBER,
    dark = true,
    colors = darkColorScheme(
        primary = Color(0xFFFF8A1F), onPrimary = Color(0xFF1F0E00),
        primaryContainer = Color(0xFF262626), onPrimaryContainer = Color(0xFFFF8A1F),
        secondary = Color(0xFFFFB370), onSecondary = Color(0xFF1F0E00),
        secondaryContainer = Color(0xFF2A2A2A), onSecondaryContainer = Color(0xFFFF8A1F),
        tertiary = Color(0xFFFFC46B), onTertiary = Color(0xFF1F0E00),
        background = Color(0xFF000000), onBackground = Color(0xFFEDEDED),
        surface = Color(0xFF000000), onSurface = Color(0xFFEDEDED),
        surfaceVariant = Color(0xFF242424), onSurfaceVariant = Color(0xFFBDBDBD),
        surfaceContainerLowest = Color(0xFF000000), surfaceContainerLow = Color(0xFF0C0C0C),
        surfaceContainer = Color(0xFF131313), surfaceContainerHigh = Color(0xFF1C1C1C),
        surfaceContainerHighest = Color(0xFF262626),
        outline = Color(0xFF6E6E6E), outlineVariant = Color(0xFF2E2E2E),
        error = Color(0xFFFF5A5A), onError = Color(0xFF2B0000),
    ),
    extra = ExtraColors(income = Color(0xFF6EE787), expense = Color(0xFFFF5A5A), transfer = Color(0xFFA8B4C4), isDark = true),
    radius = 20.dp,
    cardBorder = null,
    numberFont = null,
    preview = PreviewColors(Color(0xFF000000), Color(0xFF131313), Color(0xFFFF8A1F), Color(0xFFFFC46B), Color(0xFFEDEDED), Color(0xFF6E6E6E)),
)

/** Night glass: deep violet, softly see-through cards with a light border. */
private val glass = WalletStyle(
    id = AppTheme.GLASS,
    dark = true,
    colors = darkColorScheme(
        primary = Color(0xFF9D8CFF), onPrimary = Color(0xFF1B0F4D),
        primaryContainer = Color(0xFF3A2C8A), onPrimaryContainer = Color(0xFFE3DEFF),
        secondary = Color(0xFF5EE7DF), onSecondary = Color(0xFF00332F),
        secondaryContainer = Color(0xFF3A2F6B), onSecondaryContainer = Color(0xFFE3DEFF),
        tertiary = Color(0xFF5EE7DF), onTertiary = Color(0xFF00332F),
        background = Color(0xFF170F33), onBackground = Color(0xFFF1EEFF),
        surface = Color(0xFF170F33), onSurface = Color(0xFFF1EEFF),
        surfaceVariant = Color(0xFF2C2445), onSurfaceVariant = Color(0xFFBDB4E6),
        surfaceContainerLowest = Color(0xFF1E1639), surfaceContainerLow = Color(0xFF251D3F),
        surfaceContainer = Color(0xFF2C2445), surfaceContainerHigh = Color(0xFF352E4E),
        surfaceContainerHighest = Color(0xFF413A58),
        outline = Color(0xFF8E86B8), outlineVariant = Color(0xFF453D63),
        error = Color(0xFFFF7A9C), onError = Color(0xFF3B0917),
    ),
    extra = ExtraColors(income = Color(0xFF6EF2C2), expense = Color(0xFFFF7A9C), transfer = Color(0xFFA9B8FF), isDark = true),
    radius = 26.dp,
    cardBorder = Color(0x2EFFFFFF),
    numberFont = null,
    preview = PreviewColors(Color(0xFF170F33), Color(0xFF2C2445), Color(0xFF9D8CFF), Color(0xFF5EE7DF), Color(0xFFF1EEFF), Color(0xFF8E86B8)),
)

/** Techno neon accents: fuchsia (main) and cyan (second). */
val NEON_ACCENT = Color(0xFFFF2E88)
val NEON_CYAN = Color(0xFF00E5FF)

/**
 * Techno neon: dark graphite (not black: only Ember dark is black, the user's rule),
 * sharp corners, fuchsia + cyan, monospace numbers.
 */
fun neonStyle(accent: Color = NEON_ACCENT): WalletStyle = WalletStyle(
    id = AppTheme.NEON,
    dark = true,
    colors = darkColorScheme(
        primary = accent, onPrimary = Color(0xFF14000A),
        primaryContainer = Color(0xFF2A2A2A), onPrimaryContainer = accent,
        secondary = NEON_CYAN, onSecondary = Color(0xFF00262B),
        secondaryContainer = Color(0xFF2E2E2E), onSecondaryContainer = accent,
        tertiary = NEON_CYAN, onTertiary = Color(0xFF00262B),
        background = Color(0xFF151515), onBackground = Color(0xFFEDEDED),
        surface = Color(0xFF151515), onSurface = Color(0xFFEDEDED),
        surfaceVariant = Color(0xFF262626), onSurfaceVariant = Color(0xFFA3A3A3),
        surfaceContainerLowest = Color(0xFF0F0F0F), surfaceContainerLow = Color(0xFF1A1A1A),
        surfaceContainer = Color(0xFF1F1F1F), surfaceContainerHigh = Color(0xFF282828),
        surfaceContainerHighest = Color(0xFF323232),
        outline = Color(0xFF6A6A6A), outlineVariant = Color(0xFF363636),
        error = Color(0xFFFF5A5A), onError = Color(0xFF2B0000),
    ),
    extra = ExtraColors(income = Color(0xFF2EE66B), expense = Color(0xFFFF5A5A), transfer = Color(0xFF8A8A8A), isDark = true),
    radius = 4.dp,
    cardBorder = Color(0xFF363636),
    numberFont = null, // same font as the other themes (the user didn't want it to change)
    preview = PreviewColors(Color(0xFF151515), Color(0xFF1F1F1F), accent, NEON_CYAN, Color(0xFFEDEDED), Color(0xFF6A6A6A)),
)

/**
 * Budget bars use the same three colours in every theme (user's rule):
 * green while far from the limit, orange when close (over 80%), red when over.
 */
object BudgetColors {
    val ok = Color(0xFF3CCB6A)
    val near = Color(0xFFFF8C00)
    val over = Color(0xFFFF5A5A)

    fun of(ratio: Float): Color = when {
        ratio > 1f -> over
        ratio > 0.8f -> near
        else -> ok
    }
}

private val neon = neonStyle()

/** Clean minimal: light background, white cards, black type. */
private val minimal = WalletStyle(
    id = AppTheme.MINIMAL,
    dark = false,
    colors = lightColorScheme(
        primary = Color(0xFF111111), onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE6E6E1), onPrimaryContainer = Color(0xFF111111),
        secondary = Color(0xFF55554F), onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE6E6E1), onSecondaryContainer = Color(0xFF111111),
        tertiary = Color(0xFF1A7F37), onTertiary = Color(0xFFFFFFFF),
        background = Color(0xFFF7F7F4), onBackground = Color(0xFF111111),
        surface = Color(0xFFF7F7F4), onSurface = Color(0xFF111111),
        surfaceVariant = Color(0xFFE8E8E3), onSurfaceVariant = Color(0xFF66665F),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF0F0EC),
        surfaceContainerHighest = Color(0xFFE8E8E3),
        outline = Color(0xFF8A8A83), outlineVariant = Color(0xFFE2E2DC),
        error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    ),
    extra = ExtraColors(income = Color(0xFF1A7F37), expense = Color(0xFFCF222E), transfer = Color(0xFF57606A), isDark = false),
    radius = 16.dp,
    cardBorder = Color(0xFFE4E4DE),
    numberFont = null,
    preview = PreviewColors(Color(0xFFF7F7F4), Color(0xFFFFFFFF), Color(0xFF111111), Color(0xFF1A7F37), Color(0xFF111111), Color(0xFFC9C9C3)),
)

fun styleOf(theme: AppTheme): WalletStyle = when (theme) {
    AppTheme.LIME -> lime
    AppTheme.EMBER -> ember
    AppTheme.GLASS -> glass
    AppTheme.NEON -> neon
    AppTheme.MINIMAL -> minimal
}

/** Order in the picker. */
val themeOrder = listOf(AppTheme.LIME, AppTheme.EMBER, AppTheme.GLASS, AppTheme.NEON, AppTheme.MINIMAL)

/** The theme actually shown: with "follow the phone" on, a light phone switches to Clean minimal. */
fun effectiveTheme(theme: AppTheme, followPhone: Boolean, systemDark: Boolean): AppTheme =
    if (followPhone && !systemDark) AppTheme.MINIMAL else theme

private fun typographyFor(style: WalletStyle): Typography {
    val base = Typography()
    val font = style.numberFont ?: return base
    // Big numbers and titles use the theme's font (monospace for Techno neon); body text stays readable.
    return base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = font),
        displayMedium = base.displayMedium.copy(fontFamily = font),
        displaySmall = base.displaySmall.copy(fontFamily = font),
        headlineLarge = base.headlineLarge.copy(fontFamily = font),
        headlineMedium = base.headlineMedium.copy(fontFamily = font),
        headlineSmall = base.headlineSmall.copy(fontFamily = font),
        titleLarge = base.titleLarge.copy(fontFamily = font),
    )
}

@Composable
fun WalletTheme(theme: AppTheme, followPhone: Boolean, privacy: Boolean, content: @Composable () -> Unit) {
    WalletTheme(styleOf(effectiveTheme(theme, followPhone, isSystemInDarkTheme())), privacy, content)
}

/** Applies a given style directly (also used to preview colour alternatives). */
@Composable
fun WalletTheme(style: WalletStyle, privacy: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalWalletStyle provides style,
        LocalExtraColors provides style.extra,
        LocalPrivacy provides privacy,
    ) {
        MaterialTheme(colorScheme = style.colors, typography = typographyFor(style), shapes = style.materialShapes, content = content)
    }
}
