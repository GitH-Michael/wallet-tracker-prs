package app.wallettracker.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wallettracker.data.AppData
import app.wallettracker.data.CountryShape
import app.wallettracker.data.Geo
import app.wallettracker.data.StateShape
import app.wallettracker.data.WalletDb
import app.wallettracker.domain.Calc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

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

// ---------------------------------------------------------------- what's under the pins

/** A country ready to draw: colour group, detailed outline, its box, where its name goes. */
class CountryLayer(val cc: String, val color: Int, val path: Path, val box: Rect, val labelX: Float, val labelY: Float, val minLabel: Float)

/** A state / province ready to draw. [inRegion]: a province of Italy, France or Spain (its region is named instead, until zoomed in). */
class StateLayer(val name: String, val path: Path, val box: Rect, val labelX: Float, val labelY: Float, val minLabel: Float, val inRegion: Boolean)

/** A region of Italy, France or Spain: its name, in the middle of its provinces. */
class RegionLabel(val name: String, val x: Float, val y: Float)

/** The political map, built once in the background: the whole world by colour group (low detail), then the detail. */
class MapLayers(val lowByColor: List<Path>, val countries: List<CountryLayer>, val states: List<StateLayer>, val regions: List<RegionLabel>)

private fun ringsPath(rings: List<FloatArray>): Path = Path().apply {
    fillType = PathFillType.EvenOdd // lakes are holes
    for (r in rings) {
        if (r.size < 6) continue
        moveTo(r[0], r[1])
        var i = 2
        while (i < r.size) { lineTo(r[i], r[i + 1]); i += 2 }
        close()
    }
}

private fun boxOf(rings: List<FloatArray>): Rect {
    var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
    for (r in rings) { var i = 0; while (i < r.size) { x0 = min(x0, r[i]); x1 = max(x1, r[i]); y0 = min(y0, r[i + 1]); y1 = max(y1, r[i + 1]); i += 2 } }
    return if (x0 > x1) Rect.Zero else Rect(x0, y0, x1, y1)
}

internal fun buildLayers(world: List<CountryShape>, states: List<StateShape>): MapLayers {
    val low = List(8) { Path().apply { fillType = PathFillType.EvenOdd } }
    for (c in world) {
        val p = low[c.color.coerceIn(0, 7)]
        for (r in c.low) {
            if (r.size < 6) continue
            p.moveTo(r[0], r[1]); var i = 2
            while (i < r.size) { p.lineTo(r[i], r[i + 1]); i += 2 }
            p.close()
        }
    }
    val countries = world.filter { it.rings.isNotEmpty() }.map { CountryLayer(it.country, it.color.coerceIn(0, 7), ringsPath(it.rings), boxOf(it.rings), it.labelX, it.labelY, it.minLabel) }
    val stateLayers = states.filter { it.rings.isNotEmpty() }.map {
        StateLayer(it.name, ringsPath(it.rings), Rect(it.minX, it.minY, it.maxX, it.maxY), it.labelX, it.labelY, it.minLabel, it.region.isNotEmpty())
    }
    val regions = states.filter { it.region.isNotEmpty() }.groupBy { it.country + "|" + it.region }.map { (k, l) ->
        RegionLabel(k.substringAfter('|'), l.map { it.labelX }.average().toFloat(), l.map { it.labelY }.average().toFloat())
    }
    return MapLayers(low, countries, stateLayers, regions)
}

/** The political map (bundled, offline), loaded once in the background; null until ready. */
@Composable
fun rememberWorld(): MapLayers? {
    val ctx = LocalContext.current.applicationContext
    val layers by produceState<MapLayers?>(cachedLayers) {
        if (value == null) value = withContext(Dispatchers.Default) {
            runCatching {
                buildLayers(Geo.world(ctx), runCatching { Geo.states(ctx) }.getOrDefault(emptyList())).also { cachedLayers = it }
            }.getOrNull()
        }
    }
    return layers
}

/** Built once per app run (opening the map again is instant). */
@Volatile private var cachedLayers: MapLayers? = null

// ---------------------------------------------------------------- where the map looks

// The part of the world shown: from the far north to the tip of South America (no Antarctica).
private const val MIN_X = -180f
private const val MAX_X = 180f
private val MIN_Y = Geo.mapY(80.0)
private val MAX_Y = Geo.mapY(-58.0)
private const val WORLD_W = MAX_X - MIN_X
private val WORLD_H = MAX_Y - MIN_Y
private const val MAX_ZOOM = 128f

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
        zoom = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val k = base(size) * zoom
        cx = before.x - (centroid.x - size.width / 2) / k
        cy = before.y - (centroid.y - size.height / 2) / k
        val c = clamped(size)
        cx = c.x; cy = c.y
    }

    /** Smoothly zooms by [factor] keeping [at] (screen point) where it is: double tap, a tapped group of pins. */
    internal suspend fun animateZoom(size: Size, at: Offset, factor: Float) {
        var done = 1f
        animate(1f, factor, animationSpec = tween(320)) { v, _ ->
            transform(size, at, v / done, Offset.Zero)
            done = v
        }
    }

    /** Zoom buttons: in or out around the middle. */
    fun zoomBy(factor: Float) { zoom = (zoom * factor).coerceIn(1f, MAX_ZOOM) }

    /** Looks at a place (e.g. a city chosen from the list). */
    fun focus(lat: Double, lon: Double, z: Float = 8f) { zoom = z; cx = lon.toFloat(); cy = Geo.mapY(lat) }
}

// ---------------------------------------------------------------- the map

/** Pins close together on screen become one round group with how many they are (tap: zoom in). */
private class PinGroup(val spots: MutableList<MapSpot>, var at: Offset)

/** What the last frame drew, for taps. */
private class Drawn { var groups: List<PinGroup> = emptyList() }

/**
 * The pin's shape, tip at (0, 0): a round head on a drop that narrows, in a soft S curve, to a fine point
 * (the user's wish, 5 Dec 2026: "curvy, stylish, futuristic", not just a dot).
 */
private fun pinPath(r: Float, h: Float): Path = Path().apply {
    val cy = -h + r
    moveTo(0f, 0f)
    cubicTo(0f, -h * 0.34f, -r, cy + r * 1.1f, -r, cy)
    arcTo(Rect(-r, cy - r, r, cy + r), 180f, 180f, false)
    cubicTo(r, cy + r * 1.1f, 0f, -h * 0.34f, 0f, 0f)
    close()
}

/**
 * The political world map, in the theme's greys (as in 2.1.0): countries, borders, states and regions,
 * city names appearing as you zoom in, and a pin in the theme's colour for each city where money was spent
 * (bigger where more was spent, with a glow so it stands out, as the 2.1.0 dots did). Works offline.
 * Two fingers zoom; one finger moves the map only when [panWithOneFinger] (full screen) or once zoomed in,
 * so on a scrolling page the page still scrolls. Double tap zooms in. A tap picks a pin (a group of pins
 * zooms in on them), or (with [onMapTap]) a point.
 */
@Composable
fun WorldMap(
    layers: MapLayers?,
    spots: List<MapSpot>,
    view: MapView,
    modifier: Modifier = Modifier,
    selected: String? = null,
    marker: Pair<Double, Double>? = null,
    panWithOneFinger: Boolean = false,
    onSpot: (MapSpot?) -> Unit = {},
    onMapTap: ((lat: Double, lon: Double) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    // The map in the theme's greys, as in 2.1.0: sea, land, borders.
    val sea = scheme.surfaceContainer
    val land = scheme.surfaceContainerHighest
    val border = lerp(scheme.outlineVariant, scheme.outline, 0.45f)
    val stateBorder = lerp(scheme.outlineVariant, scheme.outline, 0.15f).copy(alpha = 0.8f)
    val pins = PinColors(accent = scheme.primary, onAccent = scheme.onPrimary, ring = scheme.surface, pick = scheme.onSurface)
    val textColor = scheme.onSurface
    // A thin outline in the land's colour behind names, so they read over borders.
    val halo = land.copy(alpha = 0.85f)
    val markColor = scheme.tertiary
    val bubbleBg = scheme.inverseSurface
    val bubbleFg = scheme.inverseOnSurface
    val measurer = rememberTextMeasurer(cacheSize = 512)
    val drawn = remember { Drawn() }
    val scope = rememberCoroutineScope()
    val bySize = remember(spots) { spots.sortedByDescending { it.spend.amount } }
    val most = remember(spots) { spots.maxOfOrNull { it.spend.amount }?.coerceAtLeast(1L) ?: 1L }
    val currentOnSpot by rememberUpdatedState(onSpot)
    val currentOnMapTap by rememberUpdatedState(onMapTap)
    val oneFinger by rememberUpdatedState(panWithOneFinger)
    val cities = remember(layers) { Geo.mapCities() }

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
                detectTapGestures(
                    onDoubleTap = { p ->
                        val size = Size(size.width.toFloat(), size.height.toFloat())
                        scope.launch { view.animateZoom(size, p, 2.5f) }
                    },
                ) { p ->
                    val size = Size(size.width.toFloat(), size.height.toFloat())
                    val tap = currentOnMapTap
                    if (tap != null) {
                        val w = view.toWorld(size, p)
                        tap(Geo.latOf(w.y), w.x.toDouble().coerceIn(-180.0, 180.0))
                        return@detectTapGestures
                    }
                    val headUp = 20.dp.toPx()
                    val g = drawn.groups.minByOrNull { hypot(it.at.x - p.x, it.at.y - headUp - p.y) }
                        ?.takeIf { hypot(it.at.x - p.x, it.at.y - headUp - p.y) <= 30.dp.toPx() || hypot(it.at.x - p.x, it.at.y - p.y) <= 22.dp.toPx() }
                    when {
                        g == null -> currentOnSpot(null)
                        g.spots.size == 1 -> currentOnSpot(g.spots[0])
                        else -> scope.launch { view.animateZoom(size, g.at, 3f) } // a group: zoom in on it
                    }
                }
            },
    ) {
        drawRect(sea)
        val c = view.clamped(size)
        val k = view.base(size) * view.zoom
        // How far in, in the usual map-app steps (0 = the whole world 256 dp wide).
        val web = (ln(WORLD_W * k / density / 256f) / ln(2f))
        val vis = Rect(c.x - size.width / (2 * k), c.y - size.height / (2 * k), c.x + size.width / (2 * k), c.y + size.height / (2 * k))
        val L = layers
        if (L != null) {
            val detail = web >= 2.4f
            withTransform({
                translate(size.width / 2 - c.x * k, size.height / 2 - c.y * k)
                scale(k, k, pivot = Offset.Zero)
            }) {
                if (!detail) {
                    L.lowByColor.forEach { drawPath(it, land) }
                    L.lowByColor.forEach { drawPath(it, border, style = Stroke(width = 0.8f * density / k)) }
                } else {
                    val shown = L.countries.filter { it.box.overlaps(vis) }
                    shown.forEach { drawPath(it.path, land) }
                    if (web >= 3.4f) L.states.forEach { if (it.box.overlaps(vis)) drawPath(it.path, stateBorder, style = Stroke(width = 0.7f * density / k)) }
                    shown.forEach { drawPath(it.path, border, style = Stroke(width = 1.1f * density / k)) }
                }
            }
            drawLabels(L, cities, web, vis, view, measurer, textColor, halo, pinAreas(bySize, most, selected, view))
        }
        drawPins(bySize, most, selected, view, drawn, pins, measurer, bubbleBg, bubbleFg)
        marker?.let { (lat, lon) ->
            val p = view.toScreen(size, lon.toFloat(), Geo.mapY(lat))
            drawCircle(scheme.surface, 9f * density, p)
            drawCircle(markColor, 7f * density, p)
            drawLine(markColor, p.copy(x = p.x - 16 * density), p.copy(x = p.x + 16 * density), 2f * density)
            drawLine(markColor, p.copy(y = p.y - 16 * density), p.copy(y = p.y + 16 * density), 2f * density)
        }
    }
}

/** Fewest people (thousands) a city needs for its name at this zoom. */
private fun minPeople(web: Float): Int = when {
    web < 2.2f -> 12_000
    web < 3.0f -> 5_000
    web < 3.8f -> 2_000
    web < 4.6f -> 800
    web < 5.4f -> 300
    web < 6.2f -> 120
    web < 7.0f -> 45
    web < 7.8f -> 15
    web < 8.6f -> 6
    else -> 2
}

/** Names: countries, big cities, regions and states, then smaller cities, never on top of each other. */
private fun DrawScope.drawLabels(
    L: MapLayers, cities: app.wallettracker.data.MapCities?, web: Float, vis: Rect, view: MapView,
    measurer: TextMeasurer, color: Color, halo: Color, avoid: List<Rect>,
) {
    val placed = ArrayList(avoid) // the pins come first: names go around them
    val pad = 5 * density
    fun free(r: Rect) = placed.none { it.overlaps(r) }
    fun put(text: String, style: TextStyle, at: Offset, dot: Boolean): Boolean {
        val lay: TextLayoutResult = measurer.measure(text, style)
        val w = lay.size.width.toFloat(); val h = lay.size.height.toFloat()
        val tries = if (dot) listOf(Offset(at.x + 5 * density, at.y - h / 2), Offset(at.x - 5 * density - w, at.y - h / 2), Offset(at.x - w / 2, at.y - h - 3 * density))
            else listOf(Offset(at.x - w / 2, at.y - h / 2))
        for (o in tries) {
            val r = Rect(o.x - pad, o.y - pad, o.x + w + pad, o.y + h + pad)
            if (r.left < 0 || r.top < 0 || r.right > size.width || r.bottom > size.height || !free(r)) continue
            placed += r
            if (dot) { drawCircle(halo, 3f * density, at); drawCircle(color.copy(alpha = 0.8f), 1.9f * density, at) }
            // The halo, then the name itself. Both styles are given every time: the text keeps the last one it
            // was drawn with, which made names look bold (2.2.0: drawn with the halo's thick outline).
            drawText(lay, color = halo, topLeft = o, drawStyle = Stroke(1.4f * density, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawText(lay, topLeft = o, drawStyle = Fill)
            return true
        }
        return false
    }
    val countryStyle = TextStyle(fontSize = (10f + (web - 2).coerceIn(0f, 4f) * 0.5f).sp, fontWeight = FontWeight.Medium, letterSpacing = 1.5.sp, color = color.copy(alpha = 0.6f))
    val bigCity = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = color.copy(alpha = 0.95f))
    val city = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Normal, color = color.copy(alpha = 0.85f))
    val stateStyle = TextStyle(fontSize = 10.5.sp, fontStyle = FontStyle.Italic, letterSpacing = 0.5.sp, color = color.copy(alpha = 0.6f))
    var budget = 42

    // 1. Countries.
    if (web < 8.4f) for (cl in L.countries) {
        if (cl.cc == "--" || web < cl.minLabel - 0.8f || !vis.contains(Offset(cl.labelX, cl.labelY))) continue
        put(Geo.countryName(cl.cc).uppercase(), countryStyle, view.toScreen(size, cl.labelX, cl.labelY), dot = false)
    }
    // 2. Big cities, then regions / states, then the rest of the cities.
    val need = minPeople(web)
    val bigNeed = max(need, minPeople(web - 1.6f))
    fun cityPass(from: Int, until: Int, style: TextStyle) {
        val cs = cities ?: return
        var n = 0
        for (i in cs.order) {
            val p = cs.pop(i)
            if (p < from) break
            if (p >= until) continue
            if (++n > 60_000 || budget <= 0) break
            if (!vis.contains(Offset(cs.x[i], cs.y[i]))) continue
            if (put(cs.name(i), style, view.toScreen(size, cs.x[i], cs.y[i]), dot = true)) budget--
        }
    }
    if (web < 2.6f) return // the whole world: country names only (city names come when zooming in)
    cityPass(bigNeed, Int.MAX_VALUE, bigCity)
    if (web in 4.2f..7.6f) for (r in L.regions) {
        if (vis.contains(Offset(r.x, r.y))) put(r.name, stateStyle, view.toScreen(size, r.x, r.y), dot = false)
    }
    if (web >= 3.6f) for (s in L.states) {
        val from = if (s.inRegion) 7.4f else max(3.6f, s.minLabel - 0.6f)
        if (web < from || !vis.contains(Offset(s.labelX, s.labelY))) continue
        put(s.name, stateStyle, view.toScreen(size, s.labelX, s.labelY), dot = false)
    }
    if (need < bigNeed) cityPass(need, bigNeed, city)
}

/** The pins' colours, from the theme (as the 2.1.0 dots): accent, text on it, the ring around it, the chosen one's ring. */
private class PinColors(val accent: Color, val onAccent: Color, val ring: Color, val pick: Color)

/**
 * One pin, tip at (0, 0): a glow under the head and a light where it touches the map, the drop with a ring
 * around it (lighter at the top), and a "lens" in the head.
 */
private fun DrawScope.drawPin(r: Float, h: Float, c: PinColors, chosen: Boolean) {
    val head = Offset(0f, -h + r)
    val path = pinPath(r, h)
    // The glow (like the 2.1.0 dots' halo) and the light on the ground.
    drawCircle(Brush.radialGradient(listOf(c.accent.copy(alpha = 0.38f), c.accent.copy(alpha = 0f)), head, r * 2.3f), r * 2.3f, head)
    drawOval(
        Brush.radialGradient(listOf(c.accent.copy(alpha = 0.55f), c.accent.copy(alpha = 0f)), Offset.Zero, r * 0.95f),
        topLeft = Offset(-r * 0.95f, -r * 0.34f), size = Size(r * 1.9f, r * 0.68f),
    )
    // The drop: ring first (the chosen one also gets a light outline all round), then the colour, lighter towards the top.
    val join = androidx.compose.ui.graphics.StrokeJoin.Round
    if (chosen) drawPath(path, c.pick, style = Stroke(5.2f * density, join = join))
    drawPath(path, c.ring, style = Stroke(2.2f * density, join = join))
    drawPath(path, Brush.verticalGradient(listOf(lerp(c.accent, Color.White, 0.3f), c.accent, lerp(c.accent, Color.Black, 0.12f)), startY = -h, endY = 0f))
    // A thin shine on the top left of the head.
    drawArc(
        Color.White.copy(alpha = 0.5f), 200f, 60f, false,
        topLeft = Offset(-r * 0.72f, head.y - r * 0.72f), size = Size(r * 1.44f, r * 1.44f),
        style = Stroke(1.2f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round),
    )
    // The lens.
    drawCircle(c.ring, r * 0.44f, head)
    drawCircle(c.accent, r * 0.2f, head)
}

private const val PIN_R = 8.5f
private const val PIN_H = 27f

/** How big a city's pin is: bigger where more was spent (like the 2.1.0 dots), bigger still when chosen. */
private fun pinScale(s: MapSpot, most: Long, chosen: Boolean): Float {
    val f = kotlin.math.sqrt(s.spend.amount.toFloat() / most).coerceIn(0f, 1f)
    return (0.8f + 0.4f * f) * (if (chosen) 1.3f else 1f)
}

/** Where the pins (and the chosen one's name) will be, so the map's names stay clear of them. */
private fun DrawScope.pinAreas(spots: List<MapSpot>, most: Long, selected: String?, view: MapView): List<Rect> =
    spots.mapNotNull { s ->
        val p = view.toScreen(size, s.x, s.y)
        if (p.x < -60 || p.y < -60 || p.x > size.width + 60 || p.y > size.height + 90) return@mapNotNull null
        val chosen = s.spend.key == selected
        val k = pinScale(s, most, chosen)
        val r = PIN_R * density * k
        val top = p.y - PIN_H * density * k - (if (chosen) 34 * density else 2 * density)
        Rect(p.x - r - 3 * density, top, p.x + r + 3 * density, p.y + 3 * density)
    }

/** The pins (groups when close together), bigger where more was spent; the chosen one bigger still, with its city's name over it. */
private fun DrawScope.drawPins(
    spots: List<MapSpot>, most: Long, selected: String?, view: MapView, drawn: Drawn,
    c: PinColors, measurer: TextMeasurer, bubbleBg: Color, bubbleFg: Color,
) {
    val near = 26 * density
    val groups = ArrayList<PinGroup>()
    for (s in spots) { // biggest first: they lead their group
        val p = view.toScreen(size, s.x, s.y)
        if (p.x < -60 || p.y < -60 || p.x > size.width + 60 || p.y > size.height + 90) continue
        val g = groups.firstOrNull { hypot(it.at.x - p.x, it.at.y - p.y) < near && it.spots.none { o -> o.spend.key == selected } && s.spend.key != selected }
        if (g != null) g.spots += s else groups += PinGroup(mutableListOf(s), p)
    }
    drawn.groups = groups
    val r = PIN_R * density
    val h = PIN_H * density
    // Southern ones last: on top, as on a real map.
    for (g in groups.sortedBy { it.at.y }) {
        val p = g.at
        if (g.spots.size > 1) {
            val rr = 13f * density
            drawCircle(Brush.radialGradient(listOf(c.accent.copy(alpha = 0.38f), c.accent.copy(alpha = 0f)), p, rr * 2f), rr * 2f, p)
            drawCircle(c.accent.copy(alpha = 0.55f), rr + 5f * density, p, style = Stroke(1f * density))
            drawCircle(c.ring, rr + 1.5f * density, p)
            drawCircle(Brush.verticalGradient(listOf(lerp(c.accent, Color.White, 0.3f), c.accent), startY = p.y - rr, endY = p.y + rr), rr, p)
            val lay = measurer.measure(g.spots.size.toString(), TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onAccent))
            drawText(lay, topLeft = Offset(p.x - lay.size.width / 2f, p.y - lay.size.height / 2f))
            continue
        }
        val chosen = g.spots[0].spend.key == selected
        val k = pinScale(g.spots[0], most, chosen)
        val hh = h * k
        translate(p.x, p.y) { drawPin(r * k, hh, c, chosen) }
        if (chosen) {
            val lay = measurer.measure(g.spots[0].spend.city, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = bubbleFg))
            val w = lay.size.width + 16 * density
            val bh = lay.size.height + 8 * density
            val top = Offset((p.x - w / 2).coerceIn(4 * density, size.width - w - 4 * density), p.y - hh - bh - 8 * density)
            drawRoundRect(bubbleBg, topLeft = top, size = Size(w, bh), cornerRadius = CornerRadius(bh / 2, bh / 2))
            drawText(lay, topLeft = Offset(top.x + 8 * density, top.y + 4 * density), drawStyle = Fill)
        }
    }
}
