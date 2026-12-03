package app.wallettracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.wallettracker.data.AppData
import app.wallettracker.data.CountryShape
import app.wallettracker.data.Geo
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One city on the map, with what was spent there. */
data class MapSpot(val spend: Calc.CitySpend, val lat: Double, val lon: Double) {
    val x: Float get() = lon.toFloat()
    val y: Float get() = Geo.mapY(lat)
}

/** Cities that have a spot on the map, the ones it can't place yet, and what was bought online. */
class PlacedCities(val spots: List<MapSpot>, val unplaced: List<Calc.CitySpend>, val online: Calc.CitySpend?)

/** Puts each city on the map: the user's own pins first (they win), then the bundled world list. */
fun placeCities(data: AppData, spends: List<Calc.CitySpend>): PlacedCities {
    val pins = data.cityPins.associateBy { WalletDb.pinKey(it.city, it.country) }
    val spots = ArrayList<MapSpot>()
    val unplaced = ArrayList<Calc.CitySpend>()
    var online: Calc.CitySpend? = null
    for (s in spends) {
        if (s.key == "online") { online = s; continue }
        val pin = pins[s.key]
        if (pin != null) { spots += MapSpot(s, pin.lat, pin.lon); continue }
        val hit = Geo.locate(s.city, s.country)
        if (hit != null) spots += MapSpot(s, hit.lat, hit.lon) else unplaced += s
    }
    return PlacedCities(spots, unplaced, online)
}

/** [placeCities] in the background (the city list may still be loading); null until ready. */
@Composable
fun rememberPlacedCities(data: AppData, spends: List<Calc.CitySpend>): PlacedCities? {
    val ctx = LocalContext.current.applicationContext
    val placed by produceState<PlacedCities?>(null, data, spends) {
        value = withContext(Dispatchers.Default) {
            runCatching { Geo.loadCities(ctx) }
            placeCities(data, spends)
        }
    }
    return placed
}

/** The countries' outlines (bundled, offline), loaded once in the background. */
@Composable
fun rememberWorld(): List<CountryShape> {
    val ctx = LocalContext.current.applicationContext
    val shapes by produceState(emptyList<CountryShape>()) {
        value = withContext(Dispatchers.IO) { runCatching { Geo.world(ctx) }.getOrDefault(emptyList()) }
    }
    return shapes
}

// The part of the world shown: from the far north to the tip of South America (no Antarctica).
private const val MIN_X = -180f
private const val MAX_X = 180f
private val MIN_Y = Geo.mapY(80.0)
private val MAX_Y = Geo.mapY(-58.0)
private const val WORLD_W = MAX_X - MIN_X
private val WORLD_H = MAX_Y - MIN_Y

/** Width / height of the whole map, for a box that shows all of it. */
val WORLD_ASPECT: Float get() = WORLD_W / WORLD_H

/**
 * Where the map is looking: zoom (1 = whole world) and the point in the middle.
 * [cover]: at zoom 1 the map fills the whole box (full screen: slide sideways) instead of fitting inside it.
 */
@Stable
class MapView(private val cover: Boolean = false) {
    var zoom by mutableFloatStateOf(1f)
        private set
    var cx by mutableFloatStateOf((MIN_X + MAX_X) / 2)
        private set
    var cy by mutableFloatStateOf((MIN_Y + MAX_Y) / 2)
        private set

    val zoomed: Boolean get() = zoom > 1.01f

    fun reset() { zoom = 1f; cx = (MIN_X + MAX_X) / 2; cy = (MIN_Y + MAX_Y) / 2 }

    internal fun base(size: Size) = if (cover) max(size.width / WORLD_W, size.height / WORLD_H) else min(size.width / WORLD_W, size.height / WORLD_H)

    /** The middle point, kept so the map never slides out of view. */
    internal fun clamped(size: Size): Offset {
        val k = base(size) * zoom
        val hw = size.width / (2 * k)
        val hh = size.height / (2 * k)
        val x = if (WORLD_W / 2 > hw) cx.coerceIn(MIN_X + hw, MAX_X - hw) else (MIN_X + MAX_X) / 2
        val y = if (WORLD_H / 2 > hh) cy.coerceIn(MIN_Y + hh, MAX_Y - hh) else (MIN_Y + MAX_Y) / 2
        return Offset(x, y)
    }

    internal fun toScreen(size: Size, x: Float, y: Float): Offset {
        val c = clamped(size)
        val k = base(size) * zoom
        return Offset(size.width / 2 + (x - c.x) * k, size.height / 2 + (y - c.y) * k)
    }

    internal fun toWorld(size: Size, p: Offset): Offset {
        val c = clamped(size)
        val k = base(size) * zoom
        return Offset(c.x + (p.x - size.width / 2) / k, c.y + (p.y - size.height / 2) / k)
    }

    /** Zooms by [factor] around [centroid] and moves by [pan] (screen pixels). */
    internal fun transform(size: Size, centroid: Offset, factor: Float, pan: Offset) {
        val before = toWorld(size, centroid - pan) // the point under the fingers stays under them
        zoom = (zoom * factor).coerceIn(1f, 64f)
        val k = base(size) * zoom
        cx = before.x - (centroid.x - size.width / 2) / k
        cy = before.y - (centroid.y - size.height / 2) / k
        val c = clamped(size)
        cx = c.x; cy = c.y
    }

    /** Zoom buttons: in or out around the middle. */
    fun zoomBy(factor: Float) { zoom = (zoom * factor).coerceIn(1f, 64f) }

    /** Looks at a place (e.g. a city chosen from the list). */
    fun focus(lat: Double, lon: Double, z: Float = 8f) { zoom = z; cx = lon.toFloat(); cy = Geo.mapY(lat) }
}

/**
 * The world map with a dot for each city, bigger where more was spent. Works offline.
 * Two fingers zoom; one finger moves the map only when [panWithOneFinger] (full screen) or once zoomed in,
 * so on a scrolling page the page still scrolls. A tap picks the nearest dot, or (with [onMapTap]) a point.
 */
@Composable
fun WorldMap(
    shapes: List<CountryShape>,
    spots: List<MapSpot>,
    view: MapView,
    modifier: Modifier = Modifier,
    selected: String? = null,
    marker: Pair<Double, Double>? = null,
    panWithOneFinger: Boolean = false,
    onSpot: (MapSpot?) -> Unit = {},
    onMapTap: ((lat: Double, lon: Double) -> Unit)? = null,
) {
    val land = remember(shapes) {
        Path().apply {
            for (s in shapes) for (r in s.rings) {
                if (r.size < 6) continue
                moveTo(r[0], r[1])
                var i = 2
                while (i < r.size) { lineTo(r[i], r[i + 1]); i += 2 }
                close()
            }
        }
    }
    val sea = MaterialTheme.colorScheme.surfaceContainer
    val landColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val border = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.surface
    val pick = MaterialTheme.colorScheme.onSurface
    val markColor = MaterialTheme.colorScheme.tertiary
    val bySize = remember(spots) { spots.sortedByDescending { it.spend.amount } } // small dots drawn last, on top
    val most = remember(spots) { spots.maxOfOrNull { it.spend.amount }?.coerceAtLeast(1L) ?: 1L }
    val currentSpots by rememberUpdatedState(bySize)
    val currentOnSpot by rememberUpdatedState(onSpot)
    val currentOnMapTap by rememberUpdatedState(onMapTap)
    val oneFinger by rememberUpdatedState(panWithOneFinger)

    fun radius(amount: Long, density: Float): Float {
        val f = sqrt(amount.toFloat() / most)
        return (4f + 9f * f) * density
    }

    Canvas(
        modifier
            .clipToBounds()
            .pointerInput(view) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var moved = 0f
                    var panning = false
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        val size = Size(this.size.width.toFloat(), this.size.height.toFloat())
                        if (fingers >= 2) {
                            panning = true
                            view.transform(size, event.calculateCentroid(useCurrent = true), event.calculateZoom(), event.calculatePan())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (fingers == 1 && (oneFinger || view.zoomed)) {
                            val pan = event.calculatePan()
                            if (!panning) { moved += abs(pan.x) + abs(pan.y); if (moved > slop) panning = true }
                            if (panning) {
                                view.transform(size, event.calculateCentroid(useCurrent = true), 1f, pan)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(view) {
                detectTapGestures { p ->
                    val size = Size(size.width.toFloat(), size.height.toFloat())
                    val tap = currentOnMapTap
                    if (tap != null) {
                        val w = view.toWorld(size, p)
                        tap(Geo.latOf(w.y), w.x.toDouble().coerceIn(-180.0, 180.0))
                        return@detectTapGestures
                    }
                    val near = currentSpots.minByOrNull { s -> view.toScreen(size, s.x, s.y).let { hypot(it.x - p.x, it.y - p.y) } }
                    val hit = near?.takeIf { s ->
                        val q = view.toScreen(size, s.x, s.y)
                        hypot(q.x - p.x, q.y - p.y) <= radius(s.spend.amount, density) + 14.dp.toPx()
                    }
                    currentOnSpot(hit)
                }
            },
    ) {
        drawRect(sea)
        val c = view.clamped(size)
        val k = view.base(size) * view.zoom
        withTransform({
            translate(size.width / 2 - c.x * k, size.height / 2 - c.y * k)
            scale(k, k, pivot = Offset.Zero)
        }) {
            drawPath(land, landColor)
            drawPath(land, border, style = Stroke(width = 0.8f / k))
        }
        for (s in bySize) {
            val p = view.toScreen(size, s.x, s.y)
            if (p.x < -40 || p.y < -40 || p.x > size.width + 40 || p.y > size.height + 40) continue
            val r = radius(s.spend.amount, density)
            drawCircle(dot.copy(alpha = 0.28f), r * 1.6f, p)
            drawCircle(ring, r + 1.5f * density, p)
            drawCircle(dot, r, p)
            if (s.spend.key == selected) drawCircle(pick, r + 4f * density, p, style = Stroke(2f * density))
        }
        marker?.let { (lat, lon) ->
            val p = view.toScreen(size, lon.toFloat(), Geo.mapY(lat))
            drawCircle(ring, 9f * density, p)
            drawCircle(markColor, 7f * density, p)
            drawLine(markColor, p.copy(x = p.x - 16 * density), p.copy(x = p.x + 16 * density), 2f * density)
            drawLine(markColor, p.copy(y = p.y - 16 * density), p.copy(y = p.y + 16 * density), 2f * density)
        }
    }
}
