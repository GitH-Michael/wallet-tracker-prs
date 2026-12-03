@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.wallettracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import kotlin.math.roundToInt

/** Where the controls the tours point at are on screen, and how to scroll each one into view. */
class TourTargets {
    val rects = mutableStateMapOf<String, Rect>()
    val requesters = HashMap<String, BringIntoViewRequester>()
    val sizes = HashMap<String, IntSize>()
}

val LocalTourTargets = staticCompositionLocalOf<TourTargets?> { null }

/** Marks a control a tour can point at (forgotten when it leaves the screen, e.g. scrolled out of a list). */
fun Modifier.tourTarget(id: String): Modifier = composed {
    val targets = LocalTourTargets.current
    if (targets == null) this else {
        val requester = remember { BringIntoViewRequester() }
        androidx.compose.runtime.DisposableEffect(id) {
            targets.requesters[id] = requester
            onDispose { targets.rects.remove(id); targets.requesters.remove(id); targets.sizes.remove(id) }
        }
        bringIntoViewRequester(requester).onGloballyPositioned {
            targets.rects[id] = it.boundsInWindow()
            targets.sizes[id] = it.size
        }
    }
}

/**
 * One stop of a tour: which control (null = none: a welcome or closing card in the middle), an icon, a title
 * and an explanation. A control that isn't on screen (an empty list, a panel further down) gets the card in the middle.
 */
data class TourStep(val target: String?, val title: Int, val text: Int, val icon: ImageVector = Icons.Rounded.TouchApp)

/** The tours, one per tab (and Settings), by route: shown once the first time it opens; replayable from the Guide. */
object Tours {
    const val HOME = "home"
    const val ENTRIES = "entries"
    const val CHARTS = "charts"
    const val TRIPS = "trips"
    const val SETTINGS = "settings"
    val all: Map<String, List<TourStep>> by lazy { mapOf(HOME to homeTour, ENTRIES to entriesTour, CHARTS to chartsTour, TRIPS to tripsTour, SETTINGS to settingsTour) }
}

/** The quick tour of the Home: what every control there does. */
val homeTour = listOf(
    TourStep(null, R.string.tour_welcome_title, R.string.tour_welcome_text, Icons.Rounded.WavingHand),
    TourStep("panel_first", R.string.tour_panels_title, R.string.tour_panels_text, Icons.Rounded.Dashboard),
    TourStep("fab_add", R.string.tour_add_title, R.string.tour_add_text, Icons.Rounded.AddCircle),
    TourStep("btn_hide", R.string.tour_hide_title, R.string.tour_hide_text, Icons.Rounded.VisibilityOff),
    TourStep("btn_inbox", R.string.tour_inbox_title, R.string.tour_inbox_text, Icons.Rounded.QuestionMark),
    TourStep("btn_settings", R.string.tour_settings_title, R.string.tour_settings_text, Icons.Rounded.Settings),
    TourStep("nav_bar", R.string.tour_tabs_title, R.string.tour_tabs_text, Icons.Rounded.Tab),
    TourStep(null, R.string.tour_end_title, R.string.tour_end_text, Icons.Rounded.Celebration),
)

/** The tour of the Entries tab. */
val entriesTour = listOf(
    TourStep(null, R.string.tour_entries_intro_title, R.string.tour_entries_intro_text, Icons.AutoMirrored.Rounded.ReceiptLong),
    TourStep("entries_search", R.string.tour_entries_search_title, R.string.tour_entries_search_text, Icons.Rounded.Search),
    TourStep("entries_filters", R.string.tour_entries_filters_title, R.string.tour_entries_filters_text, Icons.Rounded.FilterList),
    TourStep("entries_day", R.string.tour_entries_day_title, R.string.tour_entries_day_text, Icons.Rounded.CalendarToday),
    TourStep("entries_row", R.string.tour_entries_row_title, R.string.tour_entries_row_text, Icons.Rounded.TouchApp),
    TourStep("entries_select", R.string.tour_entries_select_title, R.string.tour_entries_select_text, Icons.Rounded.Delete),
    TourStep("entries_add", R.string.tour_entries_add_title, R.string.tour_entries_add_text, Icons.Rounded.AddCircle),
)

/** The tour of the Charts tab. */
val chartsTour = listOf(
    TourStep(null, R.string.tour_charts_intro_title, R.string.tour_charts_intro_text, Icons.Rounded.PieChart),
    TourStep("charts_period", R.string.tour_charts_period_title, R.string.tour_charts_period_text, Icons.Rounded.DateRange),
    TourStep("charts_totals", R.string.tour_charts_totals_title, R.string.tour_charts_totals_text, Icons.Rounded.Functions),
    TourStep("charts_donut", R.string.tour_charts_donut_title, R.string.tour_charts_donut_text, Icons.Rounded.DonutLarge),
    TourStep("charts_bars", R.string.tour_charts_bars_title, R.string.tour_charts_bars_text, Icons.Rounded.BarChart),
    TourStep("charts_summary", R.string.tour_charts_summary_title, R.string.tour_charts_summary_text, Icons.Rounded.CalendarMonth),
    TourStep("charts_map", R.string.tour_charts_map_title, R.string.tour_charts_map_text, Icons.Rounded.Public),
)

/** The tour of the Trips tab. */
val tripsTour = listOf(
    TourStep(null, R.string.tour_trips_intro_title, R.string.tour_trips_intro_text, Icons.Rounded.Luggage),
    TourStep("trips_list", R.string.tour_trips_list_title, R.string.tour_trips_list_text, Icons.Rounded.TouchApp),
    TourStep("trips_add", R.string.tour_trips_add_title, R.string.tour_trips_add_text, Icons.Rounded.AddCircle),
)

/** The tour of Settings: where everything is (the page scrolls to each part by itself). */
val settingsTour = listOf(
    TourStep(null, R.string.tour_set_intro_title, R.string.tour_set_intro_text, Icons.Rounded.Settings),
    TourStep("settings_search", R.string.tour_set_search_title, R.string.tour_set_search_text, Icons.Rounded.Search),
    TourStep("settings_theme", R.string.tour_set_theme_title, R.string.tour_set_theme_text, Icons.Rounded.Palette),
    TourStep("settings_guide", R.string.tour_set_guide_title, R.string.tour_set_guide_text, Icons.AutoMirrored.Rounded.MenuBook),
    TourStep("settings_data", R.string.tour_set_data_title, R.string.tour_set_data_text, Icons.Rounded.Storage),
    TourStep("settings_home", R.string.tour_set_home_title, R.string.tour_set_home_text, Icons.Rounded.Dashboard),
    TourStep("settings_backup", R.string.tour_set_backup_title, R.string.tour_set_backup_text, Icons.Rounded.Save),
    TourStep("settings_import", R.string.tour_set_import_title, R.string.tour_set_import_text, Icons.Rounded.UploadFile),
    TourStep("settings_privacy", R.string.tour_set_privacy_title, R.string.tour_set_privacy_text, Icons.Rounded.Lock),
    TourStep("settings_about", R.string.tour_set_about_title, R.string.tour_set_about_text, Icons.Rounded.Info),
)

/**
 * A tour on top of the screen: everything dimmed except the control being explained, outlined with a soft pulse;
 * a card next to it with an icon, the explanation, a small tip pointing at the control, progress dots and the
 * buttons. The card glides from one control to the next; off-screen controls are scrolled into view first.
 * Back or "Salta" ends the tour. Touches don't reach the app.
 */
@Composable
fun TourOverlay(steps: List<TourStep>, targets: TourTargets, onFinish: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    val last = index == steps.lastIndex
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var cardHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    fun dp(v: Float) = with(density) { v.dp.toPx() }

    // Bring the control into view (a long Settings page scrolls to it), showing its top part if it's very tall.
    LaunchedEffect(index) {
        val id = step.target ?: return@LaunchedEffect
        val s = targets.sizes[id]
        val maxH = if (size.height > 0) size.height * 0.42f else Float.MAX_VALUE
        if (s != null) targets.requesters[id]?.bringIntoView(Rect(0f, 0f, s.width.toFloat(), minOf(s.height.toFloat(), maxH)))
        else targets.requesters[id]?.bringIntoView()
    }

    val raw: Rect? = step.target?.let { targets.rects[it] }?.translate(-origin)?.inflate(dp(8f))
        ?.takeIf { it.width > 0 && it.height > 0 && it.top < size.height && it.bottom > 0 }
    // A very tall control (a whole group of settings): only its top part is highlighted.
    val hole: Rect? = raw?.let { r -> if (r.height > size.height * 0.42f) r.copy(bottom = r.top + size.height * 0.42f) else r }
    val cx = size.width / 2f
    val cy = size.height / 2f
    val spec = tween<Float>(420, easing = FastOutSlowInEasing)
    val left by animateFloatAsState(hole?.left ?: cx, spec, label = "l")
    val top by animateFloatAsState(hole?.top ?: cy, spec, label = "t")
    val right by animateFloatAsState(hole?.right ?: cx, spec, label = "r")
    val bottom by animateFloatAsState(hole?.bottom ?: cy, spec, label = "b")
    val shown by animateFloatAsState(if (hole != null) 1f else 0f, tween(300), label = "hole")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p")

    // Where the card goes: below the control if it's in the top half, above otherwise; in the middle without one.
    val gap = dp(18f)
    val margin = dp(12f)
    val below = hole != null && hole.center.y < size.height / 2f
    val targetY = when {
        hole == null -> (size.height - cardHeight) / 2f
        below -> hole.bottom + gap
        else -> hole.top - gap - cardHeight
    }.let { y ->
        // (Before the first layout the sizes are 0: keep the range valid.)
        val lowest = margin + dp(24f)
        y.coerceIn(lowest, maxOf(lowest, size.height - cardHeight - margin))
    }
    val cardY by animateFloatAsState(targetY, spec, label = "cardY")

    val primary = MaterialTheme.colorScheme.primary
    val cardColor = MaterialTheme.colorScheme.surfaceContainerHigh
    BackHandler(onBack = onFinish)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow(); size = it.size }
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            drawRect(Color(0xFF05070A).copy(alpha = 0.80f))
            if (shown > 0f && right > left) {
                val r = CornerRadius(20.dp.toPx())
                val topLeft = Offset(left, top)
                val holeSize = Size(right - left, bottom - top)
                drawRoundRect(Color.Black.copy(alpha = shown), topLeft, holeSize, r, blendMode = BlendMode.DstOut)
                // A soft ring growing outward and fading, again and again: "here".
                val grow = 14.dp.toPx() * pulse
                drawRoundRect(
                    primary.copy(alpha = 0.55f * (1f - pulse) * shown), Offset(left - grow, top - grow),
                    Size(holeSize.width + grow * 2, holeSize.height + grow * 2), CornerRadius(r.x + grow, r.y + grow), style = Stroke(2.dp.toPx()),
                )
                drawRoundRect(primary.copy(alpha = shown), topLeft, holeSize, r, style = Stroke(3.dp.toPx()))
                // The card's tip, pointing at the control.
                if (cardHeight > 0) {
                    val tipX = ((left + right) / 2f).coerceIn(dp(44f), size.width - dp(44f))
                    val tipH = 10.dp.toPx()
                    val tipW = 11.dp.toPx()
                    val path = Path().apply {
                        if (below) {
                            moveTo(tipX - tipW, cardY + 1f); lineTo(tipX, cardY - tipH); lineTo(tipX + tipW, cardY + 1f)
                        } else {
                            val b = cardY + cardHeight
                            moveTo(tipX - tipW, b - 1f); lineTo(tipX, b + tipH); lineTo(tipX + tipW, b - 1f)
                        }
                        close()
                    }
                    drawPath(path, cardColor.copy(alpha = shown))
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = cardColor,
            border = BorderStroke(1.dp, primary.copy(alpha = 0.35f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .offset { IntOffset(0, cardY.roundToInt()) }
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .onSizeChanged { cardHeight = it.height }
                .animateContentSize(),
        ) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp)) {
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (fadeIn(tween(260, 80)) + slideInHorizontally(tween(320)) { if (forward) it / 6 else -it / 6 }) togetherWith fadeOut(tween(140))
                    },
                    label = "tourCard",
                ) { i ->
                    val s = steps[i.coerceIn(0, steps.lastIndex)]
                    if (s.target == null) {
                        // Welcome / closing card: big icon, centred text.
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(72.dp).background(primary.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                                Icon(s.icon, null, Modifier.size(38.dp), tint = primary)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(stringResource(s.title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            Text(stringResource(s.text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    } else {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(46.dp).background(primary.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(s.icon, null, Modifier.size(24.dp), tint = primary)
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.tour_step_of, i + 1, steps.size), style = MaterialTheme.typography.labelMedium, color = primary, fontWeight = FontWeight.SemiBold)
                                    Text(stringResource(s.title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(s.text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                ProgressDots(steps.size, index)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!last) TextButton(onClick = onFinish) { Text(stringResource(R.string.tour_skip)) }
                    Spacer(Modifier.weight(1f))
                    if (index > 0) {
                        FilledTonalIconButton(onClick = { index-- }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.tour_back)) }
                        Spacer(Modifier.width(6.dp))
                    }
                    Button(onClick = { if (!last) index++ else onFinish() }, shape = RoundedCornerShape(50)) {
                        Text(stringResource(if (!last) R.string.tour_next else R.string.tour_done), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        Icon(if (!last) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Check, null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** ● ● ━ ○ ○: where you are in the tour (the current step is a longer pill). */
@Composable
private fun ProgressDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val w by animateDpAsState(if (i == current) 18.dp else 7.dp, tween(300), label = "dot")
            Box(
                Modifier.size(width = w, height = 7.dp).background(
                    when {
                        i == current -> MaterialTheme.colorScheme.primary
                        i < current -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    },
                    CircleShape,
                ),
            )
        }
    }
}
