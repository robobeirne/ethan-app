package app.aurora.silo.lounge

/**
 * One place on the passport's map. [rings] are its outlines on the map's grid, each as x, y, x, y and so on.
 * A place too small for the map's scale has one corner alone and is drawn as a dot.
 */
class Country(val code: String, val name: String, val continent: Int, /** One of the 195: a member of the United Nations or one of its two observer states. */ val counted: Boolean, val rings: List<IntArray>) {
    val dot: Boolean get() = rings.size == 1 && rings[0].size == 2

    /** Left, top, right and bottom of its largest piece of land: where the map points when it names the place. */
    val box: IntArray by lazy {
        val r = rings.first()
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var rt = Int.MIN_VALUE; var b = Int.MIN_VALUE
        for (i in r.indices step 2) { l = minOf(l, r[i]); rt = maxOf(rt, r[i]); t = minOf(t, r[i + 1]); b = maxOf(b, r[i + 1]) }
        intArrayOf(l, t, rt, b)
    }
    val centreX: Float get() = (box[0] + box[2]) / 2f
    val centreY: Float get() = (box[1] + box[3]) / 2f

    /** True when the point lies on its land. */
    fun holds(x: Float, y: Float): Boolean = !dot && rings.any { inside(it, x, y) }

    private fun inside(r: IntArray, x: Float, y: Float): Boolean {
        var hit = false
        val n = r.size / 2
        var j = n - 1
        for (i in 0 until n) {
            val xi = r[i * 2]; val yi = r[i * 2 + 1]; val xj = r[j * 2]; val yj = r[j * 2 + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi).toFloat() + xi) hit = !hit
            j = i
        }
        return hit
    }
}

/**
 * The world as the Cinema passport draws it: every country's outline from Natural Earth's 1:110m map, in the Equal
 * Earth projection on a grid [WIDTH] by [HEIGHT], and the names a server may write a country under.
 */
/**
 * How a view of the grid lies in a frame of [width] by [height]: as large as fits, in the middle.
 * A point of the grid stands at `x * scale + dx`, `y * scale + dy`.
 */
class MapFit(left: Float, top: Float, right: Float, foot: Float, width: Float, height: Float) {
    val scale: Float = minOf(width / (right - left).coerceAtLeast(1f), height / (foot - top).coerceAtLeast(1f))
    val dx: Float = (width - (right - left) * scale) / 2f - left * scale
    val dy: Float = (height - (foot - top) * scale) / 2f - top * scale
    /** The point of the grid under a point of the frame. */
    fun gridX(x: Float): Float = (x - dx) / scale
    fun gridY(y: Float): Float = (y - dy) / scale
}

object World {
    const val WIDTH = WorldShapes.WIDTH
    const val HEIGHT = WorldShapes.HEIGHT
    /** The countries a passport can hold: the 193 members of the United Nations and its two observer states. */
    const val COUNTED = WorldShapes.COUNTED
    val CONTINENTS = listOf("Africa", "Asia", "Europe", "North America", "Oceania", "South America")

    private const val DIGITS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /** Every place, A to Z by code. Read from the table once. */
    val countries: List<Country> by lazy {
        WorldShapes.parts.joinToString("").lineSequence().filter { it.isNotBlank() }.map { line ->
            val p = line.split('|')
            Country(p[0], p[1], p[2].toInt(), p[3] == "1", p[4].split(' ').map(::ring))
        }.toList()
    }

    private val byCode: Map<String, Country> by lazy { countries.associateBy { it.code } }
    private val byName: Map<String, Country> by lazy {
        HashMap<String, Country>().apply {
            countries.forEach { put(plain(it.name), it) }
            ALIASES.forEach { (name, code) -> byCode[code]?.let { put(plain(name), it) } }
        }
    }

    /** One outline: the first corner, then the step to each next one. Numbers are written five bits to a sign, the sixth bit saying more follow. */
    private fun ring(text: String): IntArray {
        val out = IntArray(text.count { DIGITS.indexOf(it) < 32 })
        var n = 0; var shift = 0; var at = 0; var x = 0; var y = 0
        for (ch in text) {
            val v = DIGITS.indexOf(ch)
            n = n or ((v and 31) shl shift); shift += 5
            if (v < 32) {
                val step = (n ushr 1) xor -(n and 1)
                if (at % 2 == 0) { x += step; out[at] = x } else { y += step; out[at] = y }
                at++; n = 0; shift = 0
            }
        }
        return out
    }

    private fun plain(name: String): String = buildString { name.lowercase().forEach { if (it.isLetter()) append(it) } }.removePrefix("the")

    fun byCode(code: String): Country? = byCode[code.uppercase()]

    /**
     * The place a server means by [written]. Silo keeps ISO 3166 codes of two letters as a rule ("GB"), and a name where a file or a
     * person wrote one ("United Kingdom"). Codes of countries that are no more point at the country most of their films belong to now.
     */
    fun find(written: String): Country? {
        val w = written.trim()
        if (w.length == 2) { val c = w.uppercase(); (byCode[OLD[c] ?: c])?.let { return it } }
        return byName[plain(w)]
    }

    /** The part of the grid the map shows for one continent, and all of it for none: left, top, right and foot. */
    fun view(continent: Int?): FloatArray =
        if (continent == null || continent !in CONTINENTS.indices) floatArrayOf(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat())
        else WorldShapes.views.subList(continent * 4, continent * 4 + 4).let { floatArrayOf(it[0].toFloat(), it[1].toFloat(), it[2].toFloat(), it[3].toFloat()) }

    /** The view that shows [country] best: its continent's, or the whole map when its land reaches beyond that or lies past the map's edge. */
    fun view(country: Country): FloatArray {
        val v = view(country.continent)
        val inside = country.centreX in v[0]..v[2] && country.centreY in v[1]..v[3]
        return if (inside && country.box[2] - country.box[0] < (v[2] - v[0]) * 1.1f) v else view(null)
    }

    /** The place under a point of the map's grid. A dot, or land within [reach] of the point, answers a finger that is near enough. */
    fun at(x: Float, y: Float, reach: Float = 0f): Country? {
        countries.firstOrNull { it.holds(x, y) }?.let { return it }
        if (reach <= 0f) return null
        fun far(c: Country): Float {
            if (c.dot) { val dx = c.rings[0][0] - x; val dy = c.rings[0][1] - y; return dx * dx + dy * dy }
            var best = Float.MAX_VALUE
            for (r in c.rings) for (i in r.indices step 2) { val dx = r[i] - x; val dy = r[i + 1] - y; best = minOf(best, dx * dx + dy * dy) }
            return best
        }
        return countries.map { it to far(it) }.filter { it.second <= reach * reach }.minByOrNull { it.second }?.first
    }

    private val OLD = mapOf("UK" to "GB", "SU" to "RU", "YU" to "RS", "CS" to "RS", "XC" to "CZ", "XG" to "DE", "DD" to "DE", "ZR" to "CD", "BU" to "MM", "AN" to "CW", "TP" to "TL")

    private val ALIASES = listOf(
        "United States of America" to "US", "USA" to "US", "America" to "US", "UK" to "GB", "Great Britain" to "GB", "Britain" to "GB", "England" to "GB", "Scotland" to "GB",
        "Wales" to "GB", "Northern Ireland" to "GB", "Korea" to "KR", "Republic of Korea" to "KR", "Korea, Republic of" to "KR", "Russian Federation" to "RU", "Soviet Union" to "RU", "USSR" to "RU",
        "Czech Republic" to "CZ", "Czechoslovakia" to "CZ", "West Germany" to "DE", "East Germany" to "DE", "Federal Republic of Germany" to "DE", "Yugoslavia" to "RS",
        "Serbia and Montenegro" to "RS", "Holland" to "NL", "The Netherlands" to "NL", "Republic of Ireland" to "IE", "Eire" to "IE", "Hong Kong SAR China" to "HK", "Macao" to "MO",
        "Mainland China" to "CN", "People's Republic of China" to "CN", "Republic of China" to "TW", "Iran, Islamic Republic of" to "IR", "Viet Nam" to "VN", "Burma" to "MM",
        "Côte d'Ivoire" to "CI", "Cote d'Ivoire" to "CI", "Democratic Republic of the Congo" to "CD", "Republic of the Congo" to "CG", "Swaziland" to "SZ", "Timor-Leste" to "TL",
        "Macedonia" to "MK", "Türkiye" to "TR", "Turkiye" to "TR", "Cabo Verde" to "CV", "Vatican" to "VA", "Holy See" to "VA", "Palestinian Territory" to "PS", "State of Palestine" to "PS",
        "Syrian Arab Republic" to "SY", "Lao People's Democratic Republic" to "LA", "Brunei Darussalam" to "BN", "Bahamas" to "BS", "Gambia" to "GM", "UAE" to "AE",
        "Republic of Moldova" to "MD", "Bolivia, Plurinational State of" to "BO", "Venezuela, Bolivarian Republic of" to "VE", "Tanzania, United Republic of" to "TZ", "North Korea" to "KP",
        "Bosnia" to "BA", "Trinidad" to "TT", "Sao Tome and Principe" to "ST", "Curacao" to "CW", "Reunion" to "RE",
    )
}
