package app.wallettracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.ui.theme.WShape

/** Where the controls the quick tour points at are on screen (filled in by [tourTarget]). */
class TourTargets { val rects = mutableStateMapOf<String, Rect>() }

val LocalTourTargets = staticCompositionLocalOf<TourTargets?> { null }

/** Marks a control the quick tour can point at. */
fun Modifier.tourTarget(id: String): Modifier = composed {
    val targets = LocalTourTargets.current
    if (targets == null) this else onGloballyPositioned { targets.rects[id] = it.boundsInWindow() }
}

/** One stop of the tour: which control (null = none, the card in the middle), a title and an explanation. */
data class TourStep(val target: String?, val title: Int, val text: Int)

/** The quick tour of the Home: what every control there does. */
val homeTour = listOf(
    TourStep(null, R.string.tour_welcome_title, R.string.tour_welcome_text),
    TourStep("panel_first", R.string.tour_panels_title, R.string.tour_panels_text),
    TourStep("fab_add", R.string.tour_add_title, R.string.tour_add_text),
    TourStep("btn_hide", R.string.tour_hide_title, R.string.tour_hide_text),
    TourStep("btn_inbox", R.string.tour_inbox_title, R.string.tour_inbox_text),
    TourStep("btn_settings", R.string.tour_settings_title, R.string.tour_settings_text),
    TourStep("nav_bar", R.string.tour_tabs_title, R.string.tour_tabs_text),
    TourStep(null, R.string.tour_end_title, R.string.tour_end_text),
)

/**
 * The tour on top of the screen: everything dimmed except the control being explained (outlined), and a card
 * with the explanation next to it. Avanti / Indietro / Salta; Back skips too. Touches don't reach the app.
 */
@Composable
fun TourOverlay(steps: List<TourStep>, targets: TourTargets, onFinish: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    var origin by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val inflate = with(density) { 8.dp.toPx() }
    val hole: Rect? = step.target?.let { targets.rects[it] }?.translate(-origin)?.inflate(inflate)
        ?.takeIf { it.width > 0 && it.height > 0 }
    val cx = size.width / 2f
    val cy = size.height / 2f
    val left by animateFloatAsState(hole?.left ?: cx, tween(380), label = "l")
    val top by animateFloatAsState(hole?.top ?: cy, tween(380), label = "t")
    val right by animateFloatAsState(hole?.right ?: cx, tween(380), label = "r")
    val bottom by animateFloatAsState(hole?.bottom ?: cy, tween(380), label = "b")
    val shown by animateFloatAsState(if (hole != null) 1f else 0f, tween(300), label = "hole")
    val ring = MaterialTheme.colorScheme.primary
    BackHandler(onBack = onFinish)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow(); size = it.size }
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            drawRect(Color.Black.copy(alpha = 0.74f))
            if (shown > 0f && right > left) {
                val r = CornerRadius(18.dp.toPx())
                drawRoundRect(Color.Black.copy(alpha = shown), Offset(left, top), Size(right - left, bottom - top), r, blendMode = BlendMode.DstOut)
                drawRoundRect(ring.copy(alpha = shown), Offset(left, top), Size(right - left, bottom - top), r, style = Stroke(2.5.dp.toPx()))
            }
        }
        // The card goes below the control when it's in the top half of the screen, above it otherwise.
        val below = hole != null && hole.center.y < size.height / 2f
        val cardModifier = when {
            hole == null -> Modifier.align(Alignment.Center)
            below -> Modifier.align(Alignment.TopCenter).padding(top = with(density) { hole.bottom.toDp() } + 14.dp)
            else -> Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (size.height - hole.top).toDp() } + 14.dp)
        }
        Card(
            shape = WShape.card,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = cardModifier.padding(horizontal = 20.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(18.dp)) {
                Text("${index + 1} / ${steps.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(step.title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                Text(stringResource(step.text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (index < steps.lastIndex) TextButton(onClick = onFinish) { Text(stringResource(R.string.tour_skip)) }
                    Spacer(Modifier.weight(1f))
                    if (index > 0) {
                        OutlinedButton(onClick = { index-- }, shape = WShape.button) { Text(stringResource(R.string.tour_back)) }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(onClick = { if (index < steps.lastIndex) index++ else onFinish() }, shape = WShape.button) {
                        Text(stringResource(if (index < steps.lastIndex) R.string.tour_next else R.string.tour_done))
                    }
                }
            }
        }
    }
}
