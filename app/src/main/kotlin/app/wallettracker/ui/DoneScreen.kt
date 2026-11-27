package app.wallettracker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wallettracker.R
import app.wallettracker.ui.theme.LocalExtraColors
import app.wallettracker.ui.theme.WShape
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What just finished: the first-launch setup, or a backup restore (with what came back). */
data class Celebration(val restored: Boolean, val accounts: Int = 0, val entries: Int = 0)

/**
 * "Everything is in order" screen, shown over the app after the first-launch setup and after a
 * backup restore. A green circle pops in with a little bounce, the tick draws itself, a ring and a
 * burst of dots spread out (with a short vibration), then the text and the button rise in.
 */
@Composable
fun DoneScreen(c: Celebration, onClose: () -> Unit) {
    val extra = LocalExtraColors.current
    val green = extra.income
    // Dark tick on a light green (dark themes), white on a deeper green (light theme): always readable.
    val tickColor = if (green.luminance() > 0.45f) Color(0xFF0B1F10) else Color.White
    val haptics = LocalHapticFeedback.current
    val burstColors = listOf(green, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, extra.transfer)

    val circle = remember { Animatable(0f) }
    val tick = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val text = remember { Animatable(0f) }
    val button = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { circle.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
            launch { delay(140); ring.animateTo(1f, tween(800, easing = LinearOutSlowInEasing)) }
            launch {
                delay(260)
                tick.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            }
            launch { delay(420); burst.animateTo(1f, tween(750, easing = LinearOutSlowInEasing)) }
            launch { delay(560); text.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { delay(780); button.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
        }
    }
    BackHandler(onBack = onClose)

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) { /* takes every touch: nothing underneath can be tapped */ awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // ---- The tick
            Canvas(Modifier.size(240.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val r = size.minDimension * 0.29f
                // Ring spreading out and fading.
                if (ring.value in 0.001f..0.999f) {
                    drawCircle(green.copy(alpha = 0.45f * (1f - ring.value)), radius = r * (1f + 0.65f * ring.value), center = center, style = Stroke(width = 6.dp.toPx() * (1f - ring.value) + 1f))
                }
                // Burst of dots.
                if (burst.value in 0.001f..0.999f) {
                    val n = 12
                    for (i in 0 until n) {
                        val a = (i * 2 * PI / n + PI / n).toFloat()
                        val dist = r * (1.15f + 0.7f * burst.value)
                        val p = Offset(center.x + cos(a) * dist, center.y + sin(a) * dist)
                        drawCircle(burstColors[i % burstColors.size].copy(alpha = 1f - burst.value), radius = 5.dp.toPx() * (1f - 0.6f * burst.value), center = p)
                    }
                }
                // Soft halo + the circle (bouncing in).
                val s = circle.value
                drawCircle(green.copy(alpha = 0.16f), radius = r * 1.18f * s, center = center)
                drawCircle(green, radius = r * s, center = center)
                // The tick drawing itself.
                if (tick.value > 0f) {
                    val path = Path().apply {
                        moveTo(center.x - r * 0.45f, center.y + r * 0.02f)
                        lineTo(center.x - r * 0.12f, center.y + r * 0.34f)
                        lineTo(center.x + r * 0.48f, center.y - r * 0.30f)
                    }
                    val pm = PathMeasure().apply { setPath(path, false) }
                    val part = Path()
                    pm.getSegment(0f, pm.length * tick.value, part, true)
                    drawPath(part, tickColor, style = Stroke(width = r * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }

            // ---- The words
            Column(
                Modifier.graphicsLayer { alpha = text.value; translationY = (1f - text.value) * 28.dp.toPx() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(if (c.restored) R.string.done_restored_title else R.string.done_setup_title),
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    if (c.restored) {
                        stringResource(
                            R.string.done_restored_text,
                            pluralStringResource(R.plurals.done_accounts, c.accounts, c.accounts),
                            pluralStringResource(R.plurals.done_entries, c.entries, c.entries),
                        )
                    } else stringResource(R.string.done_setup_text),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(40.dp))
            Button(
                onClick = onClose,
                enabled = button.value > 0.5f,
                modifier = Modifier.fillMaxWidth().height(56.dp)
                    .graphicsLayer { alpha = button.value; translationY = (1f - button.value) * 20.dp.toPx() },
                shape = WShape.button,
            ) {
                Text(stringResource(if (c.restored) R.string.done_continue else R.string.done_start), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
