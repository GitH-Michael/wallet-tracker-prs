package app.wallettracker.data

import android.content.Context
import java.io.DataInputStream
import java.text.Normalizer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

/** A city of the built-in world list, as offered while typing. */
data class CityHit(val name: String, val country: String, val region: String, val lat: Double, val lon: Double, val population: Int)

/**
 * One country on the map: its colour group (1–7, so neighbours differ), where and from which zoom its name
 * shows, and its outline as rings of projected points (x0, y0, x1, y1…): [low] for the whole world, [rings]
 * in detail.
 */
class CountryShape(
    val country: String, val color: Int, val labelX: Float, val labelY: Float, val minLabel: Float,
    val low: List<FloatArray>, val rings: List<FloatArray>,
)

/** A state, region or province: name, its region (Italy, France, Spain), label point and zoom, box, outline. */
class StateShape(
    val country: String, val name: String, val region: String, val labelX: Float, val labelY: Float, val minLabel: Float,
    val minX: Float, val minY: Float, val maxX: Float, val maxY: Float, val rings: List<FloatArray>,
)

/** The cities for the map's names, biggest first ([order]); positions projected like the map. */
class MapCities internal constructor(
    val order: IntArray, val x: FloatArray, val y: FloatArray, private val pop: IntArray, private val nameOf: (Int) -> String,
) {
    /** People, in thousands. */
    fun pop(i: Int): Int = pop[i]
    fun name(i: Int): String = nameOf(i)
}

/**
 * Places, all offline (nothing is ever looked up on the internet):
 * - the world's cities and towns with 1,000+ people (GeoNames, CC BY 4.0) for suggestions and map positions;
 * - the countries' outlines (Natural Earth, public domain) for the map.
 * Both come from app/src/main/assets/geo (built by tools/geo/BuildGeoAssets.java) and load once, in the background.
 */
object Geo {
    /** Words that mean "bought online" when typed as the city. */
    private val onlineWords = setOf("online", "on line", "website", "web", "internet", "sito", "sito web", "app", "e-commerce", "ecommerce")

    fun isOnlineWord(s: String): Boolean = norm(s) in onlineWords

    /** Lower case, no accents, single spaces: "São Paulo" → "sao paulo", "Saint-Étienne" → "saint etienne". */
    fun norm(s: String): String {
        val d = Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
        val b = StringBuilder(d.length)
        var space = false
        for (ch in d) {
            val c = ch.lowercaseChar()
            when {
                Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> Unit
                c.isLetterOrDigit() -> {
                    if (space && b.isNotEmpty()) b.append(' ')
                    space = false
                    when (c) {
                        'ß' -> b.append("ss"); 'ł' -> b.append('l'); 'ø' -> b.append('o'); 'æ' -> b.append("ae")
                        'œ' -> b.append("oe"); 'đ' -> b.append('d'); 'ı' -> b.append('i'); 'þ' -> b.append("th")
                        else -> b.append(c)
                    }
                }
                else -> space = true // spaces, hyphens, apostrophes, dots…
            }
        }
        return b.toString()
    }

    /** "🇧🇷" for "BR". */
    fun flag(country: String): String =
        if (country.length != 2 || !country.all { it in 'A'..'Z' }) "" else
            String(Character.toChars(0x1F1E6 + (country[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (country[1] - 'A')))

    /** The country's name in the app's language ("Brasile"), from the phone itself. */
    fun countryName(country: String, locale: Locale = Locale.getDefault()): String =
        if (country.isBlank()) "" else Locale("", country).getDisplayCountry(locale).ifBlank { country }

    /** Every country, by name in the app's language. */
    fun countries(locale: Locale = Locale.getDefault()): List<String> =
        Locale.getISOCountries().toList().sortedBy { norm(countryName(it, locale)) }

    // ------------------------------------------------------------------ cities

    private class Index(
        val names: String, val nameStart: IntArray,
        /** One line per city: "\n" + name key [+ "\t" + plain-letters key] [+ "|" + other name key]… */
        val keys: String, val keyStart: IntArray,
        val country: ShortArray, val countries: Array<String>,
        val region: ShortArray, val regions: Array<String>,
        val lat: ShortArray, val lon: ShortArray, val pop: IntArray,
        val byCountry: Map<String, IntArray>,
    ) {
        val size: Int get() = pop.size
        fun name(i: Int) = names.substring(nameStart[i], nameStart[i + 1] - 1)
        fun keyEnd(i: Int) = if (i + 1 < size) keyStart[i + 1] else keys.length
        fun hit(i: Int, regionNames: Map<String, String>) = CityHit(
            name(i), countries[country[i].toInt()], regionNames[regions[region[i].toInt()]].orEmpty(),
            lat[i] / 100.0, lon[i] / 100.0, pop[i],
        )
    }

    @Volatile private var index: Index? = null
    @Volatile private var regionNames: Map<String, String> = emptyMap()
    private val lock = Any()

    val citiesReady: Boolean get() = index != null

    /** Loads the city list (about half a second, once). Call it from a background thread. */
    fun loadCities(ctx: Context) {
        if (index != null) return
        synchronized(lock) {
            if (index != null) return
            val regionMap = HashMap<String, String>()
            ctx.assets.open("geo/admin1.tsv").bufferedReader().useLines { lines ->
                lines.forEach { l -> val t = l.indexOf('\t'); if (t > 0) regionMap[l.substring(0, t)] = l.substring(t + 1) }
            }
            val names = StringBuilder(2_400_000)
            val keys = StringBuilder(2_800_000)
            val nameStart = IntArrayBuilder(); val keyStart = IntArrayBuilder()
            val cc = ShortArrayBuilder(); val reg = ShortArrayBuilder(); val lat = ShortArrayBuilder(); val lon = ShortArrayBuilder()
            val pop = IntArrayBuilder()
            val countryIds = LinkedHashMap<String, Int>(); val regionIds = LinkedHashMap<String, Int>()
            val perCountry = HashMap<String, IntArrayBuilder>()
            ctx.assets.open("geo/cities.tsv").bufferedReader().useLines { lines ->
                lines.forEach { l ->
                    val f = l.split('\t')
                    if (f.size < 7) return@forEach
                    val i = pop.size
                    nameStart.add(names.length); names.append(f[0]).append('\n')
                    keyStart.add(keys.length)
                    val k = norm(f[0])
                    keys.append('\n').append(k)
                    if (f[1].isNotEmpty()) norm(f[1]).let { if (it != k) keys.append('\t').append(it) }
                    if (f.size > 7 && f[7].isNotEmpty()) f[7].split('|').forEach { keys.append('|').append(norm(it)) }
                    cc.add(countryIds.getOrPut(f[2]) { countryIds.size }.toShort())
                    reg.add(regionIds.getOrPut(f[2] + "." + f[3]) { regionIds.size }.toShort())
                    lat.add(f[4].toInt().toShort()); lon.add(f[5].toInt().toShort())
                    pop.add(f[6].toIntOrNull() ?: 0)
                    perCountry.getOrPut(f[2]) { IntArrayBuilder() }.add(i)
                }
            }
            nameStart.add(names.length)
            regionNames = regionMap
            index = Index(
                names.toString(), nameStart.toArray(), keys.toString(), keyStart.toArray(),
                cc.toArray(), countryIds.keys.toTypedArray(), reg.toArray(), regionIds.keys.toTypedArray(),
                lat.toArray(), lon.toArray(), pop.toArray(), perCountry.mapValues { it.value.toArray() },
            )
        }
    }

    /**
     * Cities whose name (or another name: "Milano" for Milan) starts with what was typed, or has a word that
     * does. Big cities come first; the chosen [country] gives its towns a head start, but not so much that
     * a village there hides a city of a million people elsewhere (Montréal while the box says Italy).
     * Empty until the list is loaded.
     */
    fun search(typed: String, country: String?, limit: Int = 6): List<CityHit> {
        val ix = index ?: return emptyList()
        val q = norm(typed)
        if (q.isEmpty()) return emptyList()
        val best = HashMap<Int, Int>() // city -> score (3 = name starts with it, 2 = another name/word does)
        fun consider(i: Int) {
            val s = ix.keyStart[i] + 1
            val e = ix.keyEnd(i)
            val score = when {
                ix.keys.startsWith(q, s) -> 3
                found(ix.keys, "\t$q", s, e) || found(ix.keys, "|$q", s, e) || found(ix.keys, " $q", s, e) -> 2
                else -> return
            }
            if (score > (best[i] ?: 0)) best[i] = score
        }
        country?.let { ix.byCountry[it] }?.forEach { consider(it) }
        if (q.length >= 2) {
            // The whole world, every time (the list is ordered by country, so no early stop).
            for (p in listOf("\n$q", "\t$q", "|$q")) {
                var at = ix.keys.indexOf(p)
                while (at >= 0) {
                    consider(lineOf(ix.keyStart, at))
                    at = ix.keys.indexOf(p, at + 1)
                }
            }
        }
        val countryId = country?.let { ix.countries.indexOf(it) } ?: -1
        // Size counts in tens: 1,000 people = 0, 10,000 = 1, 1 million = 3. The chosen country adds 1.5.
        fun weight(i: Int): Double = kotlin.math.log10(ix.pop[i] + 1.0) + if (ix.country[i].toInt() == countryId) 1.5 else 0.0
        val seen = HashSet<String>()
        return best.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { weight(it.key) })
            .map { ix.hit(it.key, regionNames) }
            .filter { seen.add(norm(it.name) + "|" + it.country + "|" + it.region) }
            .take(limit)
    }

    /** Where [city] is: the biggest place of that name in [country] (any country if blank), or null. */
    fun locate(city: String, country: String): CityHit? {
        val ix = index ?: return null
        val q = norm(city)
        if (q.isEmpty()) return null
        fun matches(i: Int): Boolean {
            val s = ix.keyStart[i] + 1
            val e = ix.keyEnd(i)
            if (ix.keys.startsWith(q, s) && (s + q.length == e || ix.keys[s + q.length] == '\t' || ix.keys[s + q.length] == '|')) return true
            for (sep in charArrayOf('\t', '|')) {
                val p = "$sep$q"
                var at = foundAt(ix.keys, p, s, e, s)
                while (at >= 0) {
                    val end = at + p.length
                    if (end == e || ix.keys[end] == '\t' || ix.keys[end] == '|') return true
                    at = foundAt(ix.keys, p, s, e, at + 1)
                }
            }
            return false
        }
        val pool: Sequence<Int> = if (country.isNotBlank()) ix.byCountry[country]?.asSequence() ?: emptySequence() else (0 until ix.size).asSequence()
        return pool.filter { matches(it) }.maxByOrNull { ix.pop[it] }?.let { ix.hit(it, regionNames) }
    }

    /** Is [p] somewhere in text[s, e)? Only looks inside that line. */
    private fun found(text: String, p: String, s: Int, e: Int): Boolean = foundAt(text, p, s, e, 0) >= 0

    private fun foundAt(text: String, p: String, s: Int, e: Int, from: Int): Int {
        val first = p[0]
        var i = maxOf(s, from)
        val last = e - p.length
        while (i <= last) {
            if (text[i] == first && text.regionMatches(i, p, 0, p.length)) return i
            i++
        }
        return -1
    }

    private fun lineOf(starts: IntArray, pos: Int): Int {
        var lo = 0
        var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (starts[mid] <= pos) lo = mid else hi = mid - 1
        }
        return lo
    }

    // ------------------------------------------------------------------ world map

    @Volatile private var world: List<CountryShape>? = null
    @Volatile private var states: List<StateShape>? = null
    @Volatile private var cities: MapCities? = null

    /** Map y of a latitude (Mercator, in degree-like units, north up = smaller y). */
    fun mapY(lat: Double): Float {
        val l = lat.coerceIn(-85.0, 85.0) * PI / 180
        return (-ln(tan(PI / 4 + l / 2)) * 180 / PI).toFloat()
    }

    /** Latitude of a map y (inverse of [mapY]). */
    fun latOf(y: Float): Double = (2 * kotlin.math.atan(kotlin.math.exp(-y * PI / 180)) - PI / 2) * 180 / PI

    /** Rings as stored: count, first point, then small steps (or -128 and a whole point). */
    private fun DataInputStream.rings(): List<FloatArray> = List(readShort().toInt()) {
        val n = readInt()
        val pts = FloatArray(n * 2)
        var x = readShort().toInt()
        var y = readShort().toInt()
        pts[0] = x / 100f; pts[1] = mapY(y / 100.0)
        for (k in 1 until n) {
            val dx = readByte().toInt()
            if (dx == -128) { x = readShort().toInt(); y = readShort().toInt() } else { x += dx; y += readByte().toInt() }
            pts[2 * k] = x / 100f; pts[2 * k + 1] = mapY(y / 100.0)
        }
        pts
    }

    /** The countries (bundled, offline), projected (x = longitude, y = [mapY]). Loads once. */
    fun world(ctx: Context): List<CountryShape> {
        world?.let { return it }
        synchronized(lock) {
            world?.let { return it }
            val list = ArrayList<CountryShape>()
            DataInputStream(ctx.assets.open("geo/world.bin").buffered(1 shl 16)).use { inp ->
                val magic = ByteArray(4).also { inp.readFully(it) }
                require(String(magic) == "WMAP") { "bad map file" }
                require(inp.readShort().toInt() == 2) { "old map file" }
                repeat(inp.readShort().toInt()) {
                    val cc = "${inp.readByte().toInt().toChar()}${inp.readByte().toInt().toChar()}"
                    val color = inp.readByte().toInt()
                    val lx = inp.readShort() / 100f
                    val ly = mapY(inp.readShort() / 100.0)
                    val minLabel = inp.readByte() / 10f
                    val low = inp.rings()
                    val high = inp.rings()
                    list.add(CountryShape(cc, color, lx, ly, minLabel, low, high))
                }
            }
            world = list
            return list
        }
    }

    /** States, regions and provinces of every country (bundled, offline). Loads once. */
    fun states(ctx: Context): List<StateShape> {
        states?.let { return it }
        synchronized(lock) {
            states?.let { return it }
            val list = ArrayList<StateShape>()
            DataInputStream(ctx.assets.open("geo/states.bin").buffered(1 shl 16)).use { inp ->
                val magic = ByteArray(4).also { inp.readFully(it) }
                require(String(magic) == "SMAP") { "bad map file" }
                inp.readShort()
                repeat(inp.readShort().toInt()) {
                    val cc = "${inp.readByte().toInt().toChar()}${inp.readByte().toInt().toChar()}"
                    val name = inp.readUTF()
                    val region = inp.readUTF()
                    val lx = inp.readShort() / 100f
                    val ly = mapY(inp.readShort() / 100.0)
                    val minLabel = inp.readByte() / 10f
                    val x0 = inp.readShort() / 100f; val y0 = inp.readShort() / 100.0
                    val x1 = inp.readShort() / 100f; val y1 = inp.readShort() / 100.0
                    list.add(StateShape(cc, name, region, lx, ly, minLabel, x0, mapY(y1), x1, mapY(y0), inp.rings()))
                }
            }
            states = list
            return list
        }
    }

    /** The bundled cities for the map's names (after [loadCities]), biggest first; null before. */
    fun mapCities(): MapCities? {
        cities?.let { return it }
        val ix = index ?: return null
        synchronized(lock) {
            cities?.let { return it }
            // Sorted by people without boxing: people in the high bits, the city in the low ones.
            val keys = LongArray(ix.size) { (ix.pop[it].toLong() shl 32) or it.toLong() }
            keys.sort()
            val order = IntArray(ix.size) { (keys[ix.size - 1 - it] and 0xffffffffL).toInt() }
            val x = FloatArray(ix.size) { ix.lon[it] / 100f }
            val y = FloatArray(ix.size) { mapY(ix.lat[it] / 100.0) }
            return MapCities(order, x, y, ix.pop) { ix.name(it) }.also { cities = it }
        }
    }
    // ------------------------------------------------------------------ small growable arrays

    private class IntArrayBuilder {
        private var a = IntArray(1024)
        var size = 0
            private set
        fun add(v: Int) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
        fun toArray() = a.copyOf(size)
    }

    private class ShortArrayBuilder {
        private var a = ShortArray(1024); private var size = 0
        fun add(v: Short) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = v }
        fun toArray() = a.copyOf(size)
    }
}
