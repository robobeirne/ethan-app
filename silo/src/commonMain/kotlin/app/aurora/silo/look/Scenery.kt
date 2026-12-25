package app.aurora.silo.look

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** One stroke of a painted scene, in units of the page: dp from its top left corner. Colours are 0xAARRGGBB. */
sealed interface Mark {
    /** A colour run from one point to another, over the whole page or inside [path]. */
    class Run(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val stops: List<Pair<Float, Long>>, val path: String? = null) : Mark
    /** A soft light: full in the middle, nothing at the rim. */
    class Glow(val x: Float, val y: Float, val r: Float, val color: Long) : Mark
    class Dot(val x: Float, val y: Float, val r: Float, val color: Long) : Mark
    /** A shape in SVG path words, filled, or drawn as a line of [stroke] when that is above 0. */
    class Shape(val path: String, val color: Long, val stroke: Float = 0f) : Mark
}

/**
 * The scenes behind the looks, painted by hand in code: no picture to download, sharp on every
 * screen, and laid out for the page they are given, wide or tall. The same size gives the same
 * scene each time.
 *
 * Words come first. The page's left side, its middle and the corner where the lock sits hold nothing
 * but light. What a scene has to show stands in two clear places: the top right, beside the page's
 * name, and the lower right corner.
 */
object Scenery {
    /**
     * Which half of a scene to paint. [Ground] is what may lie under a list: light, colour and the foot of the page.
     * [Sign] is what hangs beside the page's name, the moon or the parrot: an app may show it only while that place is clear.
     */
    enum class Part {
        All, Ground, Sign,
        /** The hem alone, for a page whose picture fills its top: the garland then hangs over the picture. */
        Hem,
        /** [Ground] without what runs across it from side to side: for a page whose words scroll over the scene. Neon's road is gone; other scenes have no such line. */
        Wall;
        val ground get() = this == All || this == Ground || this == Wall
        val sign get() = this == All || this == Sign
    }

    /** How far down the top edge a scene's own hem reaches, as a share of the page's short side: a garland, an awning. Words start under it. */
    fun hem(scene: Scene): Float = when (scene) { Scene.Velvet -> 36f / 540f; Scene.Sweets -> 32f / 540f; else -> 0f }
    /** The place beside a page's name that the scene's [Part.Sign] fills, as shares of the short side: how wide and how high. */
    fun sign(scene: Scene): Pair<Float, Float>? = when (scene) {
        Scene.Horizon -> 156f / 540f to 78f / 540f; Scene.Night -> 224f / 540f to 128f / 540f; Scene.Sea -> 222f / 540f to 104f / 540f
        Scene.Space -> 160f / 540f to 108f / 540f; Scene.Jungle -> 206f / 540f to 122f / 540f; Scene.Sweets -> 216f / 540f to 122f / 540f
        else -> null
    }

    fun of(scene: Scene, w: Float, h: Float, part: Part = Part.All): List<Mark> = when (scene) {
        Scene.Plain, Scene.Aurora -> emptyList()
        Scene.Paper -> if (part.ground) paper(w, h) else emptyList()
        Scene.Velvet -> velvet(w, h, part)
        Scene.Blinds -> if (part.ground) blinds(w, h) else emptyList()
        Scene.Horizon -> horizon(w, h, part)
        Scene.Night -> night(w, h, part)
        Scene.Sea -> sea(w, h, part)
        Scene.Space -> space(w, h, part)
        Scene.Jungle -> jungle(w, h, part)
        Scene.Sweets -> sweets(w, h, part)
        // A picture hangs here ([picture]). This is its light in broad strokes, for the moment before it is there.
        Scene.Concert -> under(part, h, 0xFF08060F, 0xFF1A0B2B, 0xFF130520)
        Scene.Pitch -> under(part, h, 0xFF020C18, 0xFF0B1A26, 0xFF12240F)
        Scene.Blocks -> under(part, h, 0xFF14143A, 0xFF35396F, 0xFF12132B)
        Scene.City -> under(part, h, 0xFF17284F, 0xFF5B3F63, 0xFF15162C)
    }

    private fun under(part: Part, h: Float, top: Long, mid: Long, foot: Long) = if (!part.ground) emptyList() else listOf(Mark.Run(0f, 0f, 0f, h, listOf(0f to top, 0.68f to mid, 1f to foot)))

    /**
     * The picture a scene is, where it is a picture and no drawing: the name of its file, lying for a wide page and with "_tall" for an
     * upright one. What it shows stands at the top right, as in the drawings, and the rest of it is calm.
     */
    fun picture(scene: Scene): String? = when (scene) {
        Scene.Paper -> "daylight"; Scene.Concert -> "concert"; Scene.Pitch -> "pitch"; Scene.Blocks -> "blocks"; Scene.City -> "city"
        else -> null
    }

    /**
     * The part of a picture [pw] by [ph] that fills a page [w] by [h]: left, top, width and height in the picture's own measure.
     * It is never stretched. What must go goes from the calm side, at the left. On a page taller than the picture, a phone's, it comes
     * closer, so what it shows stands high, over the first card.
     */
    fun crop(pw: Int, ph: Int, w: Int, h: Int): IntArray {
        val near = if (h * pw > w * ph && h > w) 0.84f else 1f
        val fit = minOf(pw / w.toFloat(), ph / h.toFloat()) * near
        val cw = (w * fit).toInt().coerceIn(1, pw); val ch = (h * fit).toInt().coerceIn(1, ph)
        return intArrayOf(((pw - cw) * 0.94f).toInt(), ((ph - ch) * if (near < 1f) 0.8f else 0.22f).toInt(), cw, ch)
    }

    /** A drawing on its own, [w] by [h], whole on every side: nothing of it is cut and its light runs out before its edges. It stands with its lowest third on the edge of a picture. */
    class Piece(val w: Float, val h: Float, val marks: List<Mark>)

    /**
     * Who sits on the edge of a child's big picture: the moon behind its cloud, the fish on its way past, the rocket as it
     * leaves, the parrot on its perch, a cupcake. Drawn round the middle of the piece, with room for the light round it.
     */
    fun sitter(scene: Scene): Piece? = when (scene) {
        Scene.Night -> Piece(176f, 132f, buildList {
            val mx = 88f; val my = 62f; val mr = 32f
            add(Mark.Glow(mx, my, 62f, 0x52FFE9A8)); add(Mark.Run(mx - mr, my - mr, mx + mr, my + mr, listOf(0f to 0xFFFFF6D2, 1f to 0xFFFFD97F), circle(mx, my, mr)))
            add(Mark.Dot(mx + 13f, my - 15f, 4f, 0x33D9A63C)); add(Mark.Dot(mx + 21f, my + 1f, 2.8f, 0x33D9A63C))
            add(Mark.Shape("M${n(mx - 17)},${n(my - 3)} q5.5,5.5 11,0 M${n(mx + 3)},${n(my - 3)} q5.5,5.5 11,0", 0xFF9A6B1F, 2.1f)); add(Mark.Shape("M${n(mx - 6)},${n(my + 9)} q4.5,4.5 9,0", 0xFF9A6B1F, 1.9f))
            add(Mark.Dot(mx - 18, my + 6, 3.8f, 0x59FF9A7A)); add(Mark.Dot(mx + 15, my + 6, 3.8f, 0x59FF9A7A))
            cloud(mx - 38f, my + 32f, 0.80f, 0xFFC9C3FA, 0xFF9A93E6); cloud(mx + 40f, my + 35f, 0.56f, 0xFFB9B2F4, 0xFF8A83DC)
            spark(26f, 34f, 4.5f, 0xE6FFF3C4); spark(150f, 26f, 4f, 0xE6FFF3C4); add(Mark.Dot(40f, 18f, 1.1f, 0xB3FFFFFF)); add(Mark.Dot(138f, 52f, 1f, 0x99FFFFFF)); add(Mark.Dot(20f, 62f, 0.9f, 0x99FFFFFF))
        })
        Scene.Sea -> Piece(176f, 112f, buildList {
            fish(100f, 54f, 0.86f, 0xFFFFB05E, 0xFFF27B3C, 0xFFFFE9A6)
            listOf(Triple(46f, 60f, 3.4f), Triple(38f, 45f, 2.2f), Triple(47f, 33f, 4f), Triple(37f, 20f, 2.6f), Triple(45f, 9f, 1.8f)).forEach { (x, y, b) ->
                add(Mark.Shape(circle(x, y, b), 0xA6FFFFFF, 0.9f)); add(Mark.Dot(x - b * 0.3f, y - b * 0.35f, b * 0.26f, 0xCCFFFFFF)) }
        })
        Scene.Space -> Piece(150f, 126f, buildList {
            add(Mark.Glow(76f, 62f, 60f, 0x2E6EC6FF)); rocket(80f, 58f, 0.86f)
            spark(28f, 32f, 5f, 0xE6FFF3C4); spark(134f, 74f, 4f, 0xE6CFF7FF)
            listOf(18f to 58f, 44f to 14f, 126f to 18f, 138f to 46f, 56f to 40f).forEachIndexed { i, (x, y) -> add(Mark.Dot(x, y, 0.8f + i % 3 * 0.35f, 0xB3FFFFFF)) }
        })
        Scene.Jungle -> Piece(150f, 132f, buildList { parrot(80f, 48f, 0.98f) })
        Scene.Sweets -> Piece(150f, 118f, buildList {
            lolly(112f, 40f, 19f, 56f, 0xFFB79CFF, 0xFFFFFFFF); cupcake(66f, 80f, 0.92f)
            listOf(Triple(26f, 44f, 0xFFFFB84D), Triple(34f, 22f, 0xFF5CC9B0), Triple(94f, 16f, 0xFFFF6FA5), Triple(138f, 66f, 0xFF6BB8FF)).forEach { (x, y, c) -> add(Mark.Shape("M${n(x)},${n(y)} l3.8,-3.2", c, 2.5f)) }
        })
        else -> null
    }

    /**
     * The last sun over the road, [w] by [h], for the foot of Neon's big picture: the sun stands behind the horizon at
     * [line] of the height and [at] of the width, with the picture over its top. All of it fades out at the sides.
     */
    fun sunrise(w: Float, h: Float, line: Float, r: Float, at: Float): List<Mark> = buildList {
        val cx = w * at; val base = h * line; val cy = base - r * 0.30f
        add(Mark.Glow(cx, base, r * 2.6f, 0x66FF5CA8)); add(Mark.Glow(cx - r * 2.2f, base, r * 2.2f, 0x2E3FE0FF))
        fun half(y: Float): Float { val d = (y - cy) / r; return if (d * d >= 1f) 0f else r * kotlin.math.sqrt(1f - d * d) }
        var y0 = cy - r; val bands = 7
        repeat(bands) { b ->
            val hgt = (base - (cy - r)) / bands; val y1 = y0 + hgt - (0.2f + b * 0.55f)
            val p = StringBuilder()
            for (q in 0..8) { val y = y0 + (y1 - y0) * q / 8; p.append(if (q == 0) "M" else " L").append("${n(cx - half(y))},${n(y)}") }
            for (q in 8 downTo 0) { val y = y0 + (y1 - y0) * q / 8; p.append(" L${n(cx + half(y))},${n(y)}") }
            add(Mark.Run(0f, cy - r, 0f, base, listOf(0f to 0xFFFFD98A, 0.45f to 0xFFFF7F8E, 1f to 0xFFFF3D9A), p.append(" Z").toString()))
            y0 += hgt
        }
        val road = StringBuilder()
        for (q in -7..7) road.append("M${n(cx + q * w * 0.055f)},${n(base)} L${n(cx + q * w * 0.17f)},${n(h)} ")
        for (t in listOf(0.22f, 0.58f)) road.append("M0,${n(base + (h - base) * t)} L${n(w)},${n(base + (h - base) * t)} ")
        add(Mark.Shape(road.toString(), 0x3D3FE0FF, 1f))
        add(Mark.Run(0f, 0f, w, 0f, listOf(0f to 0x00FF8AC4, 0.4f to 0x80FF8AC4, (at + 0.01f).coerceIn(0.45f, 0.95f) to 0xFFFFB3D8, 1f to 0x4DFF8AC4), "M0,${n(base - 0.8f)} L${n(w)},${n(base - 0.8f)} L${n(w)},${n(base + 0.8f)} L0,${n(base + 0.8f)} Z"))
    }

    private fun down(h: Float, vararg s: Pair<Float, Long>, path: String? = null) = Mark.Run(0f, 0f, 0f, h, s.toList(), path)
    internal fun alpha(c: Long, a: Float): Long = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toLong() shl 24)
    internal fun n(v: Float): String { val r = kotlin.math.round(v * 10) / 10; return r.toString() }
    internal fun mix(a: Long, b: Long, t: Float): Long {
        fun ch(s: Int): Long { val x = (a shr s) and 0xFF; val y = (b shr s) and 0xFF; return (x + (y - x) * t).toLong().coerceIn(0, 255) shl s }
        return 0xFF000000 or ch(16) or ch(8) or ch(0)
    }
    internal fun circle(x: Float, y: Float, r: Float) = "M${n(x - r)},${n(y)} a${n(r)},${n(r)} 0 1,0 ${n(2 * r)},0 a${n(r)},${n(r)} 0 1,0 ${n(-2 * r)},0 Z"

    /** A beam of light from ([x],0) to the foot, leaning by [lean], soft on both sides: its strength runs out towards each edge. */
    internal fun beam(x: Float, wide: Float, lean: Float, h: Float, a: Float, c: Long = 0xFFFFFF): Mark {
        // The colour runs square across the beam, so its edges fade evenly all the way down.
        val len = kotlin.math.sqrt(lean * lean + h * h); val nx = h / len; val ny = -lean / len; val across = wide * nx
        return Mark.Run(x, 0f, x + nx * across, ny * across, listOf(0f to alpha(c, 0f), 0.3f to alpha(c, a * 0.55f), 0.5f to alpha(c, a), 0.7f to alpha(c, a * 0.55f), 1f to alpha(c, 0f)),
            "M${n(x)},0 L${n(x + wide)},0 L${n(x + wide + lean)},${n(h)} L${n(x + lean)},${n(h)} Z")
    }

    // ------------------------------------------------ grown-ups

    /** Morning on paper: light through a tall window, and the shadow of the branch outside it. */
    private fun paper(w: Float, h: Float) = buildList {
        val s = min(w, h) / 540f
        add(down(h, 0f to 0xFFFCF8EF, 0.55f to 0xFFF6F1E7, 1f to 0xFFF0E8DA))
        add(Mark.Glow(w * 1.02f, -h * 0.12f, max(w, h) * 0.62f, 0x7AFFDDA0))
        repeat(4) { i -> add(beam(w * 0.66f + i * w * 0.095f, w * 0.082f, -h * 0.52f, h, 0.62f - i * 0.05f)) }
        // The shadow keeps to the top right and is as light as pencil.
        val ink = 0x8A6A3C
        fun twig(x: Float, y: Float, len: Float, turn: Float, a: Float) {
            val co = cos(turn); val si = sin(turn)
            fun p(u: Float, v: Float) = "${n(x + (u * co - v * si) * len)},${n(y + (u * si + v * co) * len)}"
            add(Mark.Shape("M${p(0f, 0f)} Q${p(0.5f, 0.10f)} ${p(1f, 0.02f)}", alpha(ink.toLong(), a), 1.6f * s))
            for (k in 0..5) { val u = 0.18f + k * 0.15f; val side = if (k % 2 == 0) 1f else -1f; val b = 0.05f * (1f - (u - 0.5f) * (u - 0.5f) * 3f)
                add(Mark.Shape("M${p(u, b)} Q${p(u + 0.06f, b + side * 0.17f)} ${p(u + 0.22f, b + side * 0.20f)} Q${p(u + 0.17f, b + side * 0.03f)} ${p(u, b)} Z", alpha(ink.toLong(), a))) }
        }
        twig(w + 14 * s, -16 * s, 250 * s, 2.62f, 0.10f); twig(w + 10 * s, 58 * s, 190 * s, 2.85f, 0.075f); twig(w - 150 * s, -24 * s, 130 * s, 2.2f, 0.06f)
        // Dusk along the foot, so a row of cards has something to stand on.
        add(down(h, 0.82f to 0x00D9C8A6, 1f to 0x3DD9C8A6))
    }

    /** The curtain before the film: heavy folds under a warm lamp, and a draped valance with a gold fringe. */
    private fun velvet(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f
        if (part.ground) {
            add(down(h, 0f to 0xFF2A0A12, 1f to 0xFF16070B))
            val r = Random(9); var x = -12f * s
            // A fold turns from the light into its own shadow like a column: narrow highlight, broad cloth, a deep crease.
            while (x < w) {
                val fold = (34f + r.nextFloat() * 30f) * s; val depth = 0.75f + r.nextFloat() * 0.25f
                val lit = (1f - kotlin.math.abs((x + fold / 2) / w - 0.80f) * 1.15f).coerceIn(0f, 1f).let { it * it }
                val hi = mix(0xFF4B1321, 0xFFB23248, lit * depth); val cloth = mix(0xFF300C16, 0xFF701B2C, lit); val crease = mix(0xFF120408, 0xFF24070E, lit)
                add(Mark.Run(x, 0f, x + fold, 0f, listOf(0f to crease, 0.10f to mix(crease, cloth, 0.6f), 0.26f to mix(cloth, hi, 0.7f), 0.34f to hi, 0.44f to mix(cloth, hi, 0.6f), 0.66f to cloth, 0.86f to mix(crease, cloth, 0.45f), 1f to crease),
                    "M${n(x)},0 L${n(x + fold + 0.6f)},0 L${n(x + fold + 0.6f)},${n(h)} L${n(x)},${n(h)} Z"))
                x += fold
            }
            // The lamp lights the top right. The rest of the cloth hangs in the dark, where the words are.
            add(down(h, 0f to 0x0016070B, 0.12f to 0x3316070B, 0.40f to 0xB816070B, 0.72f to 0xE616070B, 1f to 0xF216070B))
            add(Mark.Run(0f, 0f, w, 0f, listOf(0f to 0xD916070B, 0.45f to 0xB816070B, 0.72f to 0x4016070B, 0.88f to 0x0016070B, 1f to 0x2616070B)))
            add(Mark.Glow(w * 0.86f, -h * 0.06f, max(w, h) * 0.34f, 0x38FFB45C))
        }
        if (part == Part.Sign) return@buildList
        // The valance: swags that hang from gold rosettes, each a stack of curved pleats, over a fringe.
        val k = max(3, (w / (188f * s)).toInt()); val b = w / k; val drop = 17f * s; val top = 7f * s
        fun swag(i: Int, y0: Float, d: Float) = "M${n(i * b)},${n(y0)} Q${n((i + 0.5f) * b)},${n(y0 + 2 * d)} ${n((i + 1) * b)},${n(y0)}"
        repeat(k) { i ->
            add(down(top + drop, 0f to 0xFF3C0E19, 0.6f to 0xFF7A1D30, 1f to 0xFF4A1320, path = swag(i, top, drop) + " L${n((i + 1) * b)},0 L${n(i * b)},0 Z"))
            for (q in 1..4) { val f = q / 5f; add(Mark.Shape(swag(i, top * (1f - f * 0.3f) - (1 - f) * 2 * s, drop * f), if (q % 2 == 0) 0x40E77B86 else 0x66200509, 1.5f * s)) }
            val fringe = StringBuilder()
            for (q in 1..21) { val t = q / 22f; val fx = (i + t) * b; val fy = top + 4 * drop * t * (1 - t) ; fringe.append("M${n(fx)},${n(fy)} L${n(fx)},${n(fy + 4.2f * s)} ") }
            add(Mark.Shape(fringe.toString(), 0xCCB98328, 1.3f * s)); add(Mark.Shape(swag(i, top, drop), 0xFFE9B949, 1.6f * s))
        }
        repeat(k + 1) { i -> add(Mark.Dot(i * b, top, 5f * s, 0xFF9A6A1C)); add(Mark.Dot(i * b, top, 3.6f * s, 0xFFE9B949)); add(Mark.Dot(i * b - 1f * s, top - 1.2f * s, 1.3f * s, 0xFFFFF0C4)) }
    }

    /** A street lamp through a venetian blind: bars of white light that fan out from the lamp and die away on the wall. */
    private fun blinds(w: Float, h: Float) = buildList {
        add(down(h, 0f to 0xFF0B0B0B, 1f to 0xFF000000))
        // The lamp stands outside, high on the right. Each gap throws a bar which widens and dims as it goes.
        val lx = w * 1.95f; val ly = -h * 0.30f; val near = w * 1.0f; val far = w * 0.52f; val bars = 9
        repeat(bars) { i ->
            val t = i / (bars - 1f); val a = 0.20f * (1f - t * 0.8f)
            val y0 = h * (-0.10f + i * 0.050f); val y1 = y0 + h * 0.027f
            fun at(y: Float, x: Float) = y + (y - ly) / (near - lx) * (x - near)
            // Three bars of one light, each a little narrower: a soft edge without a blur.
            for ((grow, share) in listOf(0.40f to 0.25f, 0.14f to 0.35f, -0.12f to 0.40f)) {
                val g = (y1 - y0) * grow; val ya = y0 - g; val yb = y1 + g
                add(Mark.Run(far, 0f, near, 0f, listOf(0f to 0x00FFFFFF, 0.42f to alpha(0xFFFFFF, a * share * 0.34f), 0.85f to alpha(0xFFFFFF, a * share), 1f to alpha(0xFFFFFF, a * share * 0.92f)),
                    "M${n(near)},${n(ya)} L${n(far)},${n(at(ya, far))} L${n(far)},${n(at(yb, far))} L${n(near)},${n(yb)} Z"))
            }
        }
        add(Mark.Glow(w * 1.04f, -h * 0.02f, max(w, h) * 0.30f, 0x24FFFFFF))
    }

    /** A sign of the last sun, in tubes of light, over a road that runs into the dark. */
    private fun horizon(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f; val floor = h * 0.905f
        if (part == Part.Wall) add(down(h, 0f to 0xFF140A2E, 0.5f to 0xFF150A30, 1f to 0xFF1C0C3C))
        else if (part.ground) add(down(h, 0f to 0xFF140A2E, 0.5f to 0xFF150A30, 0.905f to 0xFF1C0C3C, 0.907f to 0xFF140829, 1f to 0xFF0D061F))
        if (part.ground) { add(Mark.Glow(w * 0.90f, floor, h * 0.62f, 0x2EFF5CA8)); add(Mark.Glow(w * 0.70f, floor, h * 0.5f, 0x1F3FE0FF)) }
        if (part.sign) {
            // The sign hangs whole in the clear corner by the page's name.
            val cx = w - 100f * s; val cy = 44f * s; val cr = 27f * s
            add(Mark.Glow(cx, cy, cr * 2.6f, 0x3DFF5CA8))
            fun half(y: Float): Float { val d = (y - cy) / cr; return if (d * d >= 1f) 0f else cr * kotlin.math.sqrt(1f - d * d) }
            val base = cy + cr * 0.62f; var y0 = cy - cr; val bands = 6
            repeat(bands) { b ->
                val hgt = (base - (cy - cr)) / bands; val y1 = y0 + hgt - (0.3f + b * 0.72f) * s
                val p = StringBuilder(); val steps = 6
                for (q in 0..steps) { val y = y0 + (y1 - y0) * q / steps; p.append(if (q == 0) "M" else " L").append("${n(cx - half(y))},${n(y)}") }
                for (q in steps downTo 0) { val y = y0 + (y1 - y0) * q / steps; p.append(" L${n(cx + half(y))},${n(y)}") }
                add(Mark.Run(0f, cy - cr, 0f, base, listOf(0f to 0xFFFFD98A, 0.45f to 0xFFFF7F8E, 1f to 0xFFFF3D9A), p.append(" Z").toString()))
                y0 += hgt
            }
            // Two tubes under it: glow, colour, then the white-hot gas.
            fun tube(d: String, c: Long) { add(Mark.Shape(d, alpha(c, 0.10f), 11f * s)); add(Mark.Shape(d, alpha(c, 0.20f), 6f * s)); add(Mark.Shape(d, 0xFF000000 or c, 2.6f * s)); add(Mark.Shape(d, 0xE6FFFFFF, 0.9f * s)) }
            tube("M${n(cx - 46 * s)},${n(base + 4 * s)} L${n(cx + 46 * s)},${n(base + 4 * s)}", 0x3FE0FF)
            tube("M${n(cx - 30 * s)},${n(base + 11 * s)} L${n(cx + 30 * s)},${n(base + 11 * s)}", 0xFF5CA8)
        }
        if (part.ground && part != Part.Wall) {
            // The floor: a few lines, brightest far off on the right, gone before they reach the menu.
            val vx = w * 0.78f; val lines = StringBuilder()
            for (q in -9..9) lines.append("M${n(vx + q * w * 0.05f)},${n(floor)} L${n(vx + q * w * 0.16f)},${n(h)} ")
            for (t in listOf(0.10f, 0.28f, 0.58f)) lines.append("M${n(w * 0.12f)},${n(floor + (h - floor) * t)} L${n(w)},${n(floor + (h - floor) * t)} ")
            add(Mark.Shape(lines.toString(), 0x473FE0FF, 1f))
            add(Mark.Run(w * 0.10f, 0f, w, 0f, listOf(0f to 0x00FF8AC4, 0.45f to 0x73FF8AC4, 0.8f to 0xE6FF8AC4, 1f to 0xB3FF8AC4), "M${n(w * 0.10f)},${n(floor - 0.8f)} L${n(w)},${n(floor - 0.8f)} L${n(w)},${n(floor + 0.8f)} L${n(w * 0.10f)},${n(floor + 0.8f)} Z"))
            // Under a list of an app that scrolls, the road keeps to the far side, clear of the names of rows.
            add(Mark.Run(0f, 0f, w, 0f, if (part == Part.All) listOf(0f to 0xFF150A2E, 0.10f to 0xFF150A2E, 0.42f to 0x80120828, 0.7f to 0x00120828) else listOf(0f to 0xFF150A2E, 0.44f to 0xFF150A2E, 0.66f to 0x80120828, 0.86f to 0x00120828), "M0,${n(floor + 1)} L${n(w)},${n(floor + 1)} L${n(w)},${n(h)} L0,${n(h)} Z"))
        }
    }

    // ------------------------------------------------ children

    /** Stars that keep out of the way: only in the clear band beside the page's name, thinning out towards the words. */
    private fun MutableList<Mark>.starband(w: Float, h: Float, count: Int, seed: Int, s: Float, foot: Float) {
        val r = Random(seed)
        repeat(count) {
            val t = kotlin.math.sqrt(r.nextFloat()); val x = w * (0.50f + 0.49f * t); val y = r.nextFloat() * r.nextFloat() * foot + 5 * s
            add(Mark.Dot(x, y, (0.6f + r.nextFloat() * 1.1f) * s, alpha(0xFFFFFF, 0.25f + r.nextFloat() * 0.6f)))
        }
    }

    private fun night(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f
        if (part.ground) {
            add(down(h, 0f to 0xFF2A1B7A, 0.5f to 0xFF1B2470, 1f to 0xFF0E2C5A))
            add(Mark.Glow(w * 0.88f, h * 0.10f, h * 0.44f, 0x3DFF6BD6)); add(Mark.Glow(w * 0.62f, h * 1.02f, h * 0.5f, 0x2640E0D0))
        }
        if (part.sign) {
            starband(w, h, 34, 4, s, 104 * s)
            listOf(0.61f to 30f, 0.735f to 60f, 0.965f to 22f).forEach { (x, y) -> spark(w * x, y * s, 5f * s, 0xE6FFF3C4) }
        }
        if (part.ground) {
            // Hills asleep, one behind the other, with one window still lit.
            hill(w, h, 0.40f, 66 * s, 30 * s, 0xFF1D2F74); hill(w, h, 0.62f, 40 * s, 52 * s, 0xFF17265F)
            val hx = w - 66 * s; val hy = h - 50 * s
            add(Mark.Glow(hx, hy + 4 * s, 46 * s, 0x33FFD23F))
            add(Mark.Shape("M${n(hx - 15 * s)},${n(hy + 22 * s)} L${n(hx - 15 * s)},${n(hy)} L${n(hx - 20 * s)},${n(hy)} L${n(hx)},${n(hy - 17 * s)} L${n(hx + 20 * s)},${n(hy)} L${n(hx + 15 * s)},${n(hy)} L${n(hx + 15 * s)},${n(hy + 22 * s)} Z M${n(hx + 7 * s)},${n(hy - 9 * s)} l0,${n(-8 * s)} l${n(5 * s)},0 l0,${n(12 * s)} Z", 0xFF0F1B49))
            add(Mark.Shape("M${n(hx - 5 * s)},${n(hy + 3 * s)} l${n(10 * s)},0 l0,${n(10 * s)} l${n(-10 * s)},0 Z", 0xFFFFDF7A)); add(Mark.Shape("M${n(hx)},${n(hy + 3 * s)} l0,${n(10 * s)} M${n(hx - 5 * s)},${n(hy + 8 * s)} l${n(10 * s)},0", 0xFF0F1B49, 1.2f * s))
            hill(w, h, 0.86f, 24 * s, 28 * s, 0xFF111F52)
        }
        if (part.sign) {
            // The moon, asleep behind its cloud.
            val mx = w - 112f * s; val my = 56f * s; val mr = 35f * s
            add(Mark.Glow(mx, my, 104f * s, 0x59FFE9A8)); add(Mark.Run(mx - mr, my - mr, mx + mr, my + mr, listOf(0f to 0xFFFFF6D2, 1f to 0xFFFFD97F), circle(mx, my, mr)))
            add(Mark.Dot(mx + 14f * s, my - 17f * s, 4.4f * s, 0x33D9A63C)); add(Mark.Dot(mx + 22f * s, my + 2f * s, 3f * s, 0x33D9A63C))
            add(Mark.Shape("M${n(mx - 19 * s)},${n(my - 3 * s)} q${n(6 * s)},${n(6 * s)} ${n(12 * s)},0 M${n(mx + 3 * s)},${n(my - 3 * s)} q${n(6 * s)},${n(6 * s)} ${n(12 * s)},0", 0xFF9A6B1F, 2.2f * s))
            add(Mark.Shape("M${n(mx - 7 * s)},${n(my + 10 * s)} q${n(5 * s)},${n(5 * s)} ${n(10 * s)},0", 0xFF9A6B1F, 2f * s))
            add(Mark.Dot(mx - 20 * s, my + 7 * s, 4.2f * s, 0x59FF9A7A)); add(Mark.Dot(mx + 17 * s, my + 7 * s, 4.2f * s, 0x59FF9A7A))
            cloud(mx - 46f * s, my + 32f * s, 0.95f * s, 0xFFC9C3FA, 0xFF9A93E6); cloud(mx + 40f * s, my + 36f * s, 0.62f * s, 0xFFA9A2EE, 0xFF7F78D8)
            cloud(w * 0.66f, 30 * s, 0.42f * s, 0x66C9C3FA, 0x409A93E6)
        }
    }

    internal fun MutableList<Mark>.spark(x: Float, y: Float, t: Float, c: Long) =
        add(Mark.Shape("M${n(x)},${n(y - t)} Q${n(x)},${n(y)} ${n(x + t)},${n(y)} Q${n(x)},${n(y)} ${n(x)},${n(y + t)} Q${n(x)},${n(y)} ${n(x - t)},${n(y)} Q${n(x)},${n(y)} ${n(x)},${n(y - t)} Z", c))

    /** A long low hill along the foot, highest near the right edge and gone by [from] of the way across. */
    internal fun MutableList<Mark>.hill(w: Float, h: Float, from: Float, high: Float, dip: Float, c: Long) =
        add(Mark.Shape("M${n(w * from)},${n(h)} C${n(w * (from + (1 - from) * 0.35f))},${n(h)} ${n(w * (from + (1 - from) * 0.45f))},${n(h - high)} ${n(w * (from + (1 - from) * 0.72f))},${n(h - high)} C${n(w * (from + (1 - from) * 0.88f))},${n(h - high)} ${n(w * (from + (1 - from) * 0.94f))},${n(h - dip)} ${n(w)},${n(h - dip)} L${n(w)},${n(h)} Z", c))

    /** A cloud of five puffs on a flat foot, lit from above. */
    internal fun MutableList<Mark>.cloud(x: Float, y: Float, s: Float, top: Long, foot: Long) {
        val d = StringBuilder("M${n(x - 40 * s)},${n(y + 14 * s)} ")
        d.append("a${n(12 * s)},${n(12 * s)} 0 0,1 ${n(2 * s)},${n(-23 * s)} a${n(15 * s)},${n(15 * s)} 0 0,1 ${n(24 * s)},${n(-12 * s)} a${n(19 * s)},${n(19 * s)} 0 0,1 ${n(33 * s)},${n(6 * s)} a${n(13 * s)},${n(13 * s)} 0 0,1 ${n(17 * s)},${n(14 * s)} a${n(8 * s)},${n(8 * s)} 0 0,1 ${n(-2 * s)},${n(15 * s)} Z")
        add(Mark.Run(0f, y - 26 * s, 0f, y + 16 * s, listOf(0f to top, 0.45f to top, 1f to foot), d.toString()))
    }

    private fun sea(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f
        if (part.ground) {
            add(down(h, 0f to 0xFF1A86BD, 0.24f to 0xFF0E6297, 0.62f to 0xFF08406A, 1f to 0xFF052B49))
            // Light from the surface: soft beams, all from one sun, gone by half way down.
            repeat(5) { i -> val x = w * (0.40f + i * 0.13f); add(beam(x, (70f + (i * 53 % 60)) * s, -120f * s - i * 10 * s, h, 0.20f - 0.015f * i, 0xCFF3FF)) }
            add(down(h, 0f to 0x00000000, 0.05f to 0x0008406A, 0.30f to 0x9908406A, 0.55f to 0xFF08406A, 0.75f to 0xFF073658, 1f to 0xFF052B49))
            // Rocks far off, then the sand, then the reef: three depths, all in the lower right.
            hill(w, h, 0.42f, 74 * s, 46 * s, 0xFF0A3F66); hill(w, h, 0.30f, 26 * s, 34 * s, 0xFF0F4F78)
            fun weed(x: Float, t: Float, c: Long, wide: Float) {
                // A ribbon that thins to its tip.
                val a = 9 * s
                add(Mark.Shape("M${n(x - wide)},${n(h)} C${n(x - wide - a)},${n(h - t * 0.35f)} ${n(x + a)},${n(h - t * 0.6f)} ${n(x)},${n(h - t)} C${n(x + a * 1.9f)},${n(h - t * 0.55f)} ${n(x + wide - a)},${n(h - t * 0.35f)} ${n(x + wide)},${n(h)} Z", c))
            }
            weed(w - 84 * s, 74 * s, 0xFF11705F, 6 * s); weed(w - 20 * s, 112 * s, 0xFF15806B, 7 * s); weed(w - 40 * s, 86 * s, 0xFF1E9C82, 6 * s); weed(w - 66 * s, 50 * s, 0xFF1E9C82, 5 * s)
            coral(w - 128 * s, h + 2 * s, 46 * s, 0xFFD9604F); coral(w - 158 * s, h + 4 * s, 28 * s, 0xFFB04C72)
        }
        if (part.sign) {
            // Bubbles rise from the fish, never across the words.
            val r = Random(14)
            repeat(9) { i -> val b = (1.6f + r.nextFloat() * 3.4f) * s; val x = w - 196 * s - r.nextFloat() * 22 * s; val y = 12 * s + i * 7.5f * s
                add(Mark.Shape(circle(x, y, b), 0x8CFFFFFF, 0.9f * s)); add(Mark.Dot(x - b * 0.3f, y - b * 0.35f, b * 0.26f, 0xCCFFFFFF)) }
            fish(w - 116 * s, 62 * s, 0.98f * s, 0xFFFFB05E, 0xFFF27B3C, 0xFFFFE9A6); fish(w - 262 * s, 74 * s, 0.44f * s, 0xFFFF9CC1, 0xFFE9669A, 0xFFFFD3E4); fish(w - 306 * s, 50 * s, 0.34f * s, 0xFF9CF6DE, 0xFF4CCBAA, 0xFFD6FFF3)
        }
    }

    /** A branching coral, [t] tall, from its root. */
    internal fun MutableList<Mark>.coral(x: Float, y: Float, t: Float, c: Long) {
        fun b(x0: Float, y0: Float, x1: Float, y1: Float, wide: Float) = add(Mark.Shape("M${n(x + x0 * t)},${n(y - y0 * t)} Q${n(x + x0 * t)},${n(y - (y0 + (y1 - y0) * 0.6f) * t)} ${n(x + x1 * t)},${n(y - y1 * t)}", c, wide * t))
        b(0f, 0f, 0.05f, 1.0f, 0.17f); b(0f, 0.15f, -0.48f, 0.80f, 0.15f); b(0.02f, 0.28f, 0.46f, 0.88f, 0.14f); b(-0.24f, 0.40f, -0.22f, 0.94f, 0.12f); b(0.26f, 0.45f, 0.72f, 0.60f, 0.12f)
    }

    internal fun MutableList<Mark>.fish(x: Float, y: Float, s: Float, lit: Long, body: Long, fin: Long) {
        // Tail, back fin and belly fin first, then the body over their roots.
        add(Mark.Shape("M${n(x + 34 * s)},${n(y)} C${n(x + 48 * s)},${n(y - 8 * s)} ${n(x + 56 * s)},${n(y - 26 * s)} ${n(x + 72 * s)},${n(y - 24 * s)} C${n(x + 64 * s)},${n(y - 8 * s)} ${n(x + 64 * s)},${n(y + 8 * s)} ${n(x + 72 * s)},${n(y + 24 * s)} C${n(x + 56 * s)},${n(y + 26 * s)} ${n(x + 48 * s)},${n(y + 8 * s)} ${n(x + 34 * s)},${n(y)} Z", fin))
        add(Mark.Shape("M${n(x - 12 * s)},${n(y - 20 * s)} C${n(x)},${n(y - 42 * s)} ${n(x + 20 * s)},${n(y - 38 * s)} ${n(x + 28 * s)},${n(y - 12 * s)} Z", fin))
        add(Mark.Shape("M${n(x - 4 * s)},${n(y + 20 * s)} C${n(x + 4 * s)},${n(y + 36 * s)} ${n(x + 18 * s)},${n(y + 32 * s)} ${n(x + 20 * s)},${n(y + 14 * s)} Z", fin))
        add(Mark.Run(0f, y - 26 * s, 0f, y + 26 * s, listOf(0f to lit, 0.45f to lit, 1f to body), "M${n(x - 46 * s)},${n(y + 2 * s)} C${n(x - 38 * s)},${n(y - 26 * s)} ${n(x + 12 * s)},${n(y - 36 * s)} ${n(x + 44 * s)},${n(y)} C${n(x + 12 * s)},${n(y + 36 * s)} ${n(x - 38 * s)},${n(y + 28 * s)} ${n(x - 46 * s)},${n(y + 2 * s)} Z"))
        add(Mark.Shape("M${n(x - 8 * s)},${n(y - 24.5f * s)} C${n(x + 3 * s)},${n(y - 10 * s)} ${n(x + 3 * s)},${n(y + 12 * s)} ${n(x - 8 * s)},${n(y + 24.5f * s)} C${n(x - 1 * s)},${n(y + 25.5f * s)} ${n(x + 3 * s)},${n(y + 24.5f * s)} ${n(x + 7 * s)},${n(y + 23 * s)} C${n(x + 15 * s)},${n(y + 10 * s)} ${n(x + 15 * s)},${n(y - 10 * s)} ${n(x + 7 * s)},${n(y - 23 * s)} C${n(x + 3 * s)},${n(y - 24.5f * s)} ${n(x - 1 * s)},${n(y - 25.5f * s)} ${n(x - 8 * s)},${n(y - 24.5f * s)} Z", fin))
        add(Mark.Shape("M${n(x + 13 * s)},${n(y - 2 * s)} q${n(12 * s)},${n(3 * s)} ${n(10 * s)},${n(11 * s)} q${n(-9 * s)},0 ${n(-10 * s)},${n(-11 * s)} Z", fin))
        add(Mark.Dot(x - 25 * s, y - 5 * s, 6.6f * s, 0xFFFFFFFF)); add(Mark.Dot(x - 26.5f * s, y - 5 * s, 3.9f * s, 0xFF0B2A40)); add(Mark.Dot(x - 28f * s, y - 6.8f * s, 1.4f * s, 0xFFFFFFFF))
        add(Mark.Shape("M${n(x - 40 * s)},${n(y + 8 * s)} q${n(5 * s)},${n(6 * s)} ${n(12 * s)},${n(3 * s)}", 0xFF0B2A40, 2.2f * s))
        add(Mark.Dot(x - 18 * s, y + 7 * s, 3.6f * s, 0x4DFF5D73))
    }

    private fun space(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f
        if (part.ground) {
            add(down(h, 0f to 0xFF0B1326, 0.5f to 0xFF070B14, 1f to 0xFF060A12))
            // Two clouds of gas give the dark its colour. The stars keep to the clear band.
            add(Mark.Glow(w * 0.80f, h * 0.02f, h * 0.60f, 0x3D1FA5A0)); add(Mark.Glow(w * 0.98f, h * 0.16f, h * 0.42f, 0x33FF6A4D)); add(Mark.Glow(w * 0.56f, -h * 0.04f, h * 0.34f, 0x2B4E6BFF))
        }
        if (part.sign) {
            starband(w, h, 78, 33, s, 108 * s)
            spark(w * 0.60f, 34 * s, 6f * s, 0xE6FFF3C4); spark(w * 0.965f, 92 * s, 5f * s, 0xE6CFF7FF); spark(w * 0.70f, 84 * s, 4f * s, 0xCCFFFFFF)
            // The planet, with its ring passing behind it and then in front.
            val px = w - 252 * s; val py = 58 * s; val pr = 27 * s; val tilt = -20f
            fun ring(rx: Float, ry: Float, front: Boolean): String {
                val a = tilt * PI.toFloat() / 180f; val dx = rx * cos(a); val dy = rx * sin(a)
                // Half of an ellipse, from its left end to its right: over the top behind, under the foot in front.
                return "M${n(px - dx)},${n(py - dy)} A${n(rx)},${n(ry)} ${n(tilt)} 0,${if (front) 0 else 1} ${n(px + dx)},${n(py + dy)}"
            }
            fun rings(front: Boolean) { add(Mark.Shape(ring(52 * s, 13 * s, front), if (front) 0xFFFFE3B0 else 0xFFA9855E, 5f * s)); add(Mark.Shape(ring(45 * s, 10.4f * s, front), if (front) 0xFFE9A86C else 0xFF7F5C46, 2f * s)) }
            add(Mark.Glow(px, py, 62 * s, 0x33FF9A6B)); rings(front = false)
            add(Mark.Run(px - pr * 0.8f, py - pr, px + pr * 0.8f, py + pr, listOf(0f to 0xFFFFD08A, 0.45f to 0xFFFF9361, 1f to 0xFF9C3A55), circle(px, py, pr)))
            // Its bands of cloud, bent round it.
            listOf(-10f to 22f, 3f to 24f).forEach { (dy, half) -> add(Mark.Shape("M${n(px - half * s)},${n(py + (dy + 4) * s)} Q${n(px)},${n(py + (dy + 8) * s)} ${n(px + half * s)},${n(py + (dy - 8) * s)}", 0x40FFE9C9, 3.4f * s)) }
            rings(front = true)
            add(Mark.Run(px + 58 * s, py + 24 * s, px + 74 * s, py + 40 * s, listOf(0f to 0xFFE6ECFF, 1f to 0xFF7E8FC4), circle(px + 66 * s, py + 32 * s, 7 * s)))
        }
        if (part.ground) {
            // The edge of a new world along the foot: dark ground under a thin line of air.
            val wr = max(w, h) * 1.25f; val wx = w * 0.88f; val wy = h - 40 * s + wr
            add(Mark.Glow(wx, wy - wr + 8 * s, w * 0.40f, 0x3338D6C8))
            add(Mark.Run(wx, wy - wr, wx, wy - wr + 60 * s, listOf(0f to 0xFF123A4A, 1f to 0xFF071019), circle(wx, wy, wr)))
            fun air(wide: Float, c: Long) { val a = 0.40f; add(Mark.Shape("M${n(wx - wr * sin(a))},${n(wy - wr * cos(a))} A${n(wr)},${n(wr)} 0 0,1 ${n(wx + wr * sin(a))},${n(wy - wr * cos(a))}", c, wide * s)) }
            air(9f, 0x1F6CF0E4); air(4f, 0x476CF0E4); air(1.4f, 0xD9C9FFF8)
            listOf(Triple(150f, 26f, 15f), Triple(78f, 20f, 9f), Triple(206f, 33f, 8f)).forEach { (dx, dy, rr) -> add(Mark.Shape("M${n(w - (dx + rr) * s)},${n(h - 40 * s + dy * s)} a${n(rr * s)},${n(rr * 0.32f * s)} 0 1,0 ${n(2 * rr * s)},0 a${n(rr * s)},${n(rr * 0.32f * s)} 0 1,0 ${n(-2 * rr * s)},0 Z", 0x59050B12)) }
        }
        if (part.sign) rocket(w - 96 * s, 58 * s, 0.94f * s)
    }

    /** A rocket on its way up and to the right. */
    internal fun MutableList<Mark>.rocket(cx: Float, cy: Float, s: Float) {
        val a = PI.toFloat() * 0.27f; val co = cos(a) * s; val si = sin(a) * s
        // Points are written for a rocket that stands upright, then leaned.
        fun p(x: Float, y: Float) = "${n(cx + x * co - y * si)},${n(cy + x * si + y * co)}"
        fun across(path: String, vararg st: Pair<Float, Long>) = add(Mark.Run(cx - 16 * co, cy - 16 * si, cx + 16 * co, cy + 16 * si, st.toList(), path))
        add(Mark.Glow(cx - 48 * si, cy + 48 * co, 34 * s, 0x59FF9A3D))
        add(Mark.Shape("M${p(-7f, 27f)} C${p(-13f, 42f)} ${p(-4f, 48f)} ${p(0f, 66f)} C${p(4f, 48f)} ${p(13f, 42f)} ${p(7f, 27f)} Z", 0xFFFF9A3D))
        add(Mark.Shape("M${p(-4f, 27f)} C${p(-7f, 37f)} ${p(-2f, 41f)} ${p(0f, 52f)} C${p(2f, 41f)} ${p(7f, 37f)} ${p(4f, 27f)} Z", 0xFFFFF0A8))
        across("M${p(-12f, 6f)} C${p(-24f, 12f)} ${p(-27f, 24f)} ${p(-22f, 36f)} C${p(-18f, 28f)} ${p(-14f, 25f)} ${p(-9f, 24f)} Z M${p(12f, 6f)} C${p(24f, 12f)} ${p(27f, 24f)} ${p(22f, 36f)} C${p(18f, 28f)} ${p(14f, 25f)} ${p(9f, 24f)} Z", 0f to 0xFFFF7A86, 1f to 0xFFD93A56)
        across("M${p(0f, -42f)} C${p(14f, -28f)} ${p(18f, -4f)} ${p(10f, 26f)} L${p(-10f, 26f)} C${p(-18f, -4f)} ${p(-14f, -28f)} ${p(0f, -42f)} Z", 0f to 0xFFFFFFFF, 0.5f to 0xFFF1F3FF, 1f to 0xFFB6BFE4)
        across("M${p(0f, -42f)} C${p(8f, -34f)} ${p(12f, -26f)} ${p(13.4f, -17f)} Q${p(0f, -22f)} ${p(-13.4f, -17f)} C${p(-12f, -26f)} ${p(-8f, -34f)} ${p(0f, -42f)} Z", 0f to 0xFFFF7A86, 1f to 0xFFD93A56)
        add(Mark.Shape("M${p(-10.5f, 23f)} L${p(10.5f, 23f)}", 0xFFFF5D73, 3.4f * s))
        val wx = cx + 4f * si; val wy = cy - 4f * co
        add(Mark.Dot(wx, wy, 8f * s, 0xFF8792C4)); add(Mark.Dot(wx, wy, 6f * s, 0xFF17436B)); add(Mark.Dot(wx - 1.6f * s, wy - 1.8f * s, 2.4f * s, 0xFF9BE8FF))
    }

    private fun jungle(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f
        if (part.ground) {
            add(down(h, 0f to 0xFF1F7A52, 0.30f to 0xFF115039, 0.7f to 0xFF0A3626, 1f to 0xFF07281B))
            add(Mark.Glow(w * 0.74f, -h * 0.06f, h * 0.60f, 0x75FFE27A))
            repeat(3) { i -> add(beam(w * (0.66f + i * 0.10f), 60 * s, -190 * s, h, 0.16f - i * 0.03f, 0xFFF0B0)) }
            // Three walls of forest, each paler and further off than the next, with the mist between them.
            canopy(w, h * 0.30f, h, 13, 30 * s, 0x5C1B6B4A); trunks(w, h, listOf(0.36f, 0.58f, 0.72f, 0.93f), 9 * s, 0x47104B35)
            add(down(h, 0.22f to 0x00A9E6B8, 0.42f to 0x1AA9E6B8, 0.60f to 0x00A9E6B8))
            canopy(w, h * 0.50f, h, 9, 40 * s, 0x73104B35); trunks(w, h, listOf(0.28f, 0.66f, 0.84f), 15 * s, 0x660B3A29)
            add(down(h, 0.48f to 0x007FD6A0, 0.68f to 0x147FD6A0, 0.84f to 0x007FD6A0))
            canopy(w, h * 0.76f, h, 7, 34 * s, 0xA6082C1E)
            // The leaves close by: a fan in each right-hand corner, the far ones dark, the near ones bright.
            leaf(w + 4 * s, h + 10 * s, 176 * s, -2.62f, 0xFF145C3C, 0xFF19694A); leaf(w + 6 * s, h + 6 * s, 160 * s, -1.86f, 0xFF145C3C, 0xFF19694A); leaf(w + 8 * s, h + 12 * s, 168 * s, -2.24f, 0xFF1F8F58, 0xFF27A366)
            leaf(w - 96 * s, h + 16 * s, 88 * s, -2.05f, 0xFF176F45, 0xFF1E8052); leaf(w - 80 * s, h + 18 * s, 92 * s, -1.45f, 0xFF1F8F58, 0xFF27A366)
        }
        if (part.sign) {
            leaf(w + 8 * s, -10 * s, 122 * s, 2.86f, 0xFF17714A, 0xFF1C8055); leaf(w + 6 * s, -14 * s, 116 * s, 2.02f, 0xFF17714A, 0xFF1C8055); leaf(w + 8 * s, -16 * s, 118 * s, 2.44f, 0xFF27A063, 0xFF34B673)
            // The branch grows in from the edge and carries the parrot.
            val by = 82 * s
            add(down(h, 0f to 0xFF9A6236, 0.15f to 0xFF9A6236, 0.18f to 0xFF6B4122, 1f to 0xFF6B4122, path = "M${n(w)},${n(by - 9 * s)} C${n(w - 70 * s)},${n(by - 4 * s)} ${n(w - 130 * s)},${n(by - 3 * s)} ${n(w - 262 * s)},${n(by + 9 * s)} C${n(w - 150 * s)},${n(by + 7 * s)} ${n(w - 70 * s)},${n(by + 8 * s)} ${n(w)},${n(by + 9 * s)} Z"))
            add(Mark.Shape("M${n(w - 20 * s)},${n(by)} C${n(w - 70 * s)},${n(by + 1 * s)} ${n(w - 110 * s)},${n(by + 2 * s)} ${n(w - 150 * s)},${n(by + 4 * s)}", 0x4D3A200E, 1.3f * s))
            leaf(w - 236 * s, by + 5 * s, 34 * s, 2.5f, 0xFF27A063, 0xFF34B673); leaf(w - 214 * s, by + 3 * s, 30 * s, -2.2f, 0xFF1F8F58, 0xFF27A366); leaf(w - 96 * s, by - 3 * s, 34 * s, -2.0f, 0xFF27A063, 0xFF34B673)
            parrot(w - 158 * s, by - 33 * s, 0.98f * s)
        }
    }

    /** Tree tops as a row of soft domes, from [top] down. */
    internal fun MutableList<Mark>.canopy(w: Float, top: Float, h: Float, domes: Int, rise: Float, c: Long) {
        val b = w / domes; val r = Random(domes); val p = StringBuilder("M0,${n(h)} L0,${n(top)}")
        repeat(domes) { i -> val up = rise * (0.5f + r.nextFloat() * 0.8f); p.append(" Q${n((i + 0.5f) * b)},${n(top - up * 2)} ${n((i + 1) * b)},${n(top + (r.nextFloat() - 0.5f) * rise * 0.3f)}") }
        add(Mark.Shape(p.append(" L${n(w)},${n(h)} Z").toString(), c))
    }

    internal fun MutableList<Mark>.trunks(w: Float, h: Float, at: List<Float>, wide: Float, c: Long) = at.forEach { x ->
        add(Mark.Shape("M${n(w * x - wide * 0.4f)},0 C${n(w * x - wide * 0.3f)},${n(h * 0.5f)} ${n(w * x - wide * 0.6f)},${n(h * 0.8f)} ${n(w * x - wide * 1.1f)},${n(h)} L${n(w * x + wide * 1.1f)},${n(h)} C${n(w * x + wide * 0.5f)},${n(h * 0.8f)} ${n(w * x + wide * 0.4f)},${n(h * 0.5f)} ${n(w * x + wide * 0.4f)},0 Z", c))
    }

    /** One leaf from its stalk at ([x],[y]), [len] long, pointing [turn] radians round: one half in [c], the lit half in [lit], and veins that stop inside its edge. */
    internal fun MutableList<Mark>.leaf(x: Float, y: Float, len: Float, turn: Float, c: Long, lit: Long) {
        val co = cos(turn); val si = sin(turn)
        fun p(u: Float, v: Float) = "${n(x + (u * co - v * si) * len)},${n(y + (u * si + v * co) * len)}"
        val up = if (co > 0) -1f else 1f
        add(Mark.Shape("M${p(0f, 0f)} C${p(0.22f, -0.30f)} ${p(0.70f, -0.24f)} ${p(1f, 0f)} C${p(0.70f, 0.24f)} ${p(0.22f, 0.30f)} ${p(0f, 0f)} Z", c))
        add(Mark.Shape("M${p(0f, 0f)} C${p(0.22f, 0.30f * up)} ${p(0.70f, 0.24f * up)} ${p(1f, 0f)} Q${p(0.5f, 0.025f * up)} ${p(0f, 0f)} Z", lit))
        val veins = StringBuilder("M${p(0.03f, 0f)} Q${p(0.5f, 0.025f * up)} ${p(0.95f, 0f)}")
        // The edge stands about 0.19 out at the widest. Each vein ends well inside it.
        for ((u, v) in listOf(0.22f to 0.10f, 0.38f to 0.125f, 0.54f to 0.11f, 0.70f to 0.07f)) for (d in listOf(-1f, 1f)) veins.append(" M${p(u, 0f)} Q${p(u + 0.05f, d * v * 0.35f)} ${p(u + 0.13f, d * v)}")
        add(Mark.Shape(veins.toString(), 0x3DE6FFD0, len * 0.011f))
    }

    internal fun MutableList<Mark>.parrot(x: Float, y: Float, s: Float) {
        // Tail behind the branch, then the body, the wing in three colours, the face.
        add(Mark.Shape("M${n(x + 2 * s)},${n(y + 24 * s)} C${n(x + 4 * s)},${n(y + 44 * s)} ${n(x + 12 * s)},${n(y + 58 * s)} ${n(x + 24 * s)},${n(y + 70 * s)} C${n(x + 26 * s)},${n(y + 52 * s)} ${n(x + 22 * s)},${n(y + 36 * s)} ${n(x + 16 * s)},${n(y + 22 * s)} Z", 0xFF2E86DE))
        add(Mark.Shape("M${n(x - 1 * s)},${n(y + 24 * s)} C${n(x - 1 * s)},${n(y + 42 * s)} ${n(x + 5 * s)},${n(y + 54 * s)} ${n(x + 13 * s)},${n(y + 63 * s)} C${n(x + 16 * s)},${n(y + 48 * s)} ${n(x + 13 * s)},${n(y + 34 * s)} ${n(x + 9 * s)},${n(y + 22 * s)} Z", 0xFFE8483F))
        add(Mark.Run(x - 22 * s, 0f, x + 22 * s, 0f, listOf(0f to 0xFFFF6A55, 1f to 0xFFD93A3A), "M${n(x - 17 * s)},${n(y - 16 * s)} C${n(x - 24 * s)},${n(y + 8 * s)} ${n(x - 16 * s)},${n(y + 32 * s)} ${n(x + 2 * s)},${n(y + 34 * s)} C${n(x + 20 * s)},${n(y + 34 * s)} ${n(x + 25 * s)},${n(y + 10 * s)} ${n(x + 17 * s)},${n(y - 16 * s)} C${n(x + 13 * s)},${n(y - 38 * s)} ${n(x - 12 * s)},${n(y - 38 * s)} ${n(x - 17 * s)},${n(y - 16 * s)} Z"))
        fun wing(top: Float, foot: Float, wide: Float, c: Long) = add(Mark.Shape("M${n(x + 4 * s)},${n(y + top * s)} C${n(x + (4 + wide) * s)},${n(y + (top + 2) * s)} ${n(x + 27 * s)},${n(y + (foot - 14) * s)} ${n(x + 17 * s)},${n(y + foot * s)} C${n(x + 5 * s)},${n(y + (foot - 6) * s)} ${n(x - 1 * s)},${n(y + (top + 14) * s)} ${n(x + 4 * s)},${n(y + top * s)} Z", c))
        wing(-7f, 38f, 18f, 0xFFFFC93C); wing(4f, 40f, 15f, 0xFF35B36B); wing(14f, 42f, 11f, 0xFF2E86DE)
        add(Mark.Shape("M${n(x - 18 * s)},${n(y - 20 * s)} C${n(x - 16 * s)},${n(y - 31 * s)} ${n(x - 2 * s)},${n(y - 32 * s)} ${n(x + 1 * s)},${n(y - 21 * s)} C${n(x + 2 * s)},${n(y - 10 * s)} ${n(x - 12 * s)},${n(y - 6 * s)} ${n(x - 18 * s)},${n(y - 12 * s)} Z", 0xFFFFF7EA))
        add(Mark.Dot(x - 7 * s, y - 20 * s, 4.2f * s, 0xFF14201A)); add(Mark.Dot(x - 8.4f * s, y - 21.6f * s, 1.4f * s, 0xFFFFFFFF))
        add(Mark.Shape("M${n(x - 15 * s)},${n(y - 24 * s)} C${n(x - 32 * s)},${n(y - 25 * s)} ${n(x - 34 * s)},${n(y - 10 * s)} ${n(x - 26 * s)},${n(y)} C${n(x - 25 * s)},${n(y - 8 * s)} ${n(x - 20 * s)},${n(y - 11 * s)} ${n(x - 15 * s)},${n(y - 11 * s)} Z", 0xFF33322E))
        add(Mark.Shape("M${n(x - 18 * s)},${n(y - 20 * s)} Q${n(x - 27 * s)},${n(y - 19 * s)} ${n(x - 28 * s)},${n(y - 11 * s)}", 0x59FFFFFF, 1.6f * s))
        add(Mark.Shape("M${n(x - 5 * s)},${n(y + 33 * s)} l0,${n(5 * s)} M${n(x - 1 * s)},${n(y + 34 * s)} l0,${n(5 * s)} M${n(x + 6 * s)},${n(y + 34 * s)} l0,${n(5 * s)}", 0xFF33322E, 2.6f * s))
    }

    private fun sweets(w: Float, h: Float, part: Part) = buildList {
        val s = min(w, h) / 540f
        if (part.ground) {
            add(down(h, 0f to 0xFFFFE4ED, 0.55f to 0xFFFFEEF1, 1f to 0xFFFFF4E2))
            add(Mark.Glow(w * 0.80f, -h * 0.05f, h * 0.7f, 0x8CFFFFFF))
            // The counter, low and pale, with the sweets on its right.
            add(Mark.Shape("M${n(w * 0.34f)},${n(h)} C${n(w * 0.55f)},${n(h - 4 * s)} ${n(w * 0.62f)},${n(h - 34 * s)} ${n(w * 0.80f)},${n(h - 34 * s)} L${n(w)},${n(h - 34 * s)} L${n(w)},${n(h)} Z", 0xFFFFD9E4))
            // Behind a hand's cards the tall ones would stand cut in half between two of them.
            if (part != Part.Wall) { lolly(w - 30 * s, h - 118 * s, 25 * s, 100 * s, 0xFFB79CFF, 0xFFFFFFFF); lolly(w - 84 * s, h - 92 * s, 34 * s, 76 * s, 0xFFFF86B3, 0xFFFFFFFF) }
            // On a wide page the last card of a row stands here, and would cut the cake in two.
            if (w < h) cupcake(w - 152 * s, h - 24 * s, 0.86f * s)
            cupcake(w - 34 * s, h - 20 * s, 0.62f * s, 0xFFA7E6D6, 0xFF7ED9C3)
        }
        // Sprinkles lie on the counter. None behind words, so they are ground.
        val r = Random(8); val hue = SPRINKLES
        if (part.ground) repeat(20) {
            val x = w * (0.66f + 0.32f * r.nextFloat()); val y = h - 4 * s - r.nextFloat() * 22 * s
            val a = r.nextFloat() * PI.toFloat(); val t = 5.4f * s
            add(Mark.Shape("M${n(x)},${n(y)} L${n(x + cos(a) * t)},${n(y + sin(a) * t)}", hue[it % hue.size], 2.6f * s))
        }
        if (part.sign) {
            // The shop's sign: a doughnut on two ribbons, fast asleep in its icing, and two wrapped sweets beside it.
            candy(w - 196 * s, 58 * s, 9 * s, -0.35f, 0xFF7ED9C3); candy(w - 172 * s, 94 * s, 7 * s, 0.5f, 0xFFB79CFF)
            spark(w - 218 * s, 88 * s, 4.5f * s, 0xFFFFC65C); spark(w - 40 * s, 46 * s, 5f * s, 0xFFFFC65C); spark(w - 52 * s, 108 * s, 3.6f * s, 0xFFFF9CC2)
            doughnut(w - 108 * s, 76 * s, 37 * s)
        }
        if (part == Part.Sign) return@buildList
        // The awning ends well above the interface. Each stripe is lit at the top and shaded at its hem.
        val k = max(10, (w / (40f * s)).toInt()); val b = w / k; val drop = 9f * s; val hem = b * 0.26f
        fun stripe(i: Int, y: Float) = "M${n(i * b)},0 L${n((i + 1) * b)},0 L${n((i + 1) * b)},${n(y)} A${n(b / 2)},${n(hem)} 0 0,1 ${n(i * b)},${n(y)} Z"
        repeat(k) { i -> add(down(drop + hem + 6 * s, 0f to 0x33A0355F, 1f to 0x0FA0355F, path = stripe(i, drop + 3.5f * s))) }
        repeat(k) { i -> val pink = i % 2 == 0; add(down(drop + hem, 0f to if (pink) 0xFFFF7FAE else 0xFFFFFFFF, 0.55f to if (pink) 0xFFF0588F else 0xFFFFFFFF, 1f to if (pink) 0xFFDB3F79 else 0xFFF3DCE5, path = stripe(i, drop))) }
    }

    private val SPRINKLES = listOf(0xFFFF6FA5, 0xFFFFB84D, 0xFF5CC9B0, 0xFFA58BFF, 0xFF6BB8FF)

    internal fun MutableList<Mark>.doughnut(x: Float, y: Float, r: Float) {
        for (d in listOf(-1f, 1f)) add(Mark.Shape("M${n(x + d * r * 0.72f)},0 L${n(x + d * r * 0.40f)},${n(y - r * 0.82f)}", 0xFFF0588F, r * 0.07f))
        add(Mark.Glow(x, y + r * 0.12f, r * 1.5f, 0x40C2477A))
        add(Mark.Run(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, listOf(0f to 0xFFFFDDA3, 0.55f to 0xFFEFB56A, 1f to 0xFFC9823A), circle(x, y, r)))
        // The icing has run a little: nine soft drops round its edge.
        val p = StringBuilder(); val steps = 72
        for (i in 0 until steps) { val a = i * 2 * PI.toFloat() / steps; val rr = r * (0.85f + 0.045f * sin(9 * a + 0.6f)); p.append(if (i == 0) "M" else " L").append("${n(x + rr * cos(a))},${n(y + rr * sin(a))}") }
        add(Mark.Run(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, listOf(0f to 0xFFFFB6D2, 0.5f to 0xFFFF86B3, 1f to 0xFFEE5F95), p.append(" Z").toString()))
        add(Mark.Shape("M${n(x - r * 0.64f)},${n(y - r * 0.30f)} Q${n(x - r * 0.48f)},${n(y - r * 0.64f)} ${n(x - r * 0.12f)},${n(y - r * 0.70f)}", 0x99FFFFFF, r * 0.08f))
        val hy = y - r * 0.14f
        add(Mark.Dot(x, hy, r * 0.27f, 0xFFC9823A)); add(Mark.Dot(x, hy + r * 0.035f, r * 0.225f, 0xFFFFEEF1))
        listOf(Triple(0.28f, -0.62f, 0.5f), Triple(0.55f, -0.40f, 2.2f), Triple(0.10f, -0.52f, 1.6f), Triple(-0.42f, -0.36f, 0.2f), Triple(0.68f, -0.06f, 1.1f), Triple(-0.70f, 0f, 1.9f), Triple(0.42f, 0.66f, 2.6f), Triple(-0.44f, 0.64f, 0.7f)).forEachIndexed { i, (dx, dy, a) ->
            add(Mark.Shape("M${n(x + (dx - cos(a) * 0.055f) * r)},${n(y + (dy - sin(a) * 0.055f) * r)} L${n(x + (dx + cos(a) * 0.055f) * r)},${n(y + (dy + sin(a) * 0.055f) * r)}", listOf(0xFFFFFFFF, 0xFFFFD166, 0xFF7ED9C3, 0xFFB79CFF)[i % 4], r * 0.075f))
        }
        // Its face, under the hole.
        fun lid(ex: Float) = "M${n(x + (ex - 0.10f) * r)},${n(y + r * 0.24f)} q${n(r * 0.10f)},${n(r * 0.12f)} ${n(r * 0.20f)},0 "
        add(Mark.Shape(lid(-0.36f) + lid(0.36f) + "M${n(x - r * 0.09f)},${n(y + r * 0.42f)} q${n(r * 0.09f)},${n(r * 0.11f)} ${n(r * 0.18f)},0", 0xFF7A1F4A, r * 0.06f))
        for (d in listOf(-1f, 1f)) add(Mark.Dot(x + d * r * 0.54f, y + r * 0.40f, r * 0.09f, 0x80FF3E78))
    }

    /** A sweet in its paper, twisted at both ends. */
    internal fun MutableList<Mark>.candy(x: Float, y: Float, r: Float, turn: Float, c: Long) {
        val co = cos(turn); val si = sin(turn)
        fun p(u: Float, v: Float) = "${n(x + (u * co - v * si) * r)},${n(y + (u * si + v * co) * r)}"
        for (d in listOf(-1f, 1f)) add(Mark.Shape("M${p(d * 0.8f, 0f)} L${p(d * 2.0f, -0.75f)} Q${p(d * 1.75f, 0f)} ${p(d * 2.0f, 0.75f)} Z", mix(c, 0xFFFFFFFF, 0.35f)))
        add(Mark.Run(x - r, y - r, x + r, y + r, listOf(0f to mix(c, 0xFFFFFFFF, 0.4f), 1f to c), circle(x, y, r)))
        add(Mark.Shape("M${p(-0.35f, -0.86f)} Q${p(0.15f, 0f)} ${p(-0.35f, 0.86f)} M${p(0.30f, -0.88f)} Q${p(0.80f, 0f)} ${p(0.30f, 0.88f)}", 0xB3FFFFFF, r * 0.2f))
    }

    internal fun MutableList<Mark>.cupcake(x: Float, y: Float, s: Float, lit: Long = 0xFFFFB3CF, shade: Long = 0xFFF789B3) {
        // The case with its pleats, then three rolls of icing, a cherry and a few sprinkles.
        add(Mark.Run(x - 24 * s, 0f, x + 24 * s, 0f, listOf(0f to 0xFFF6C27A, 0.4f to 0xFFFFDFA6, 1f to 0xFFD9964B), "M${n(x - 25 * s)},${n(y - 24 * s)} L${n(x + 25 * s)},${n(y - 24 * s)} L${n(x + 18 * s)},${n(y + 10 * s)} Q${n(x)},${n(y + 14 * s)} ${n(x - 18 * s)},${n(y + 10 * s)} Z"))
        val pleats = StringBuilder(); for (i in -3..3) pleats.append("M${n(x + i * 7 * s)},${n(y - 22 * s)} L${n(x + i * 5 * s)},${n(y + 11 * s)} "); add(Mark.Shape(pleats.toString(), 0x40A5642A, 1.4f * s))
        fun roll(cy: Float, half: Float, t: Float) = add(Mark.Run(x - half * s, y + (cy - t) * s, x + half * 0.5f * s, y + (cy + t) * s, listOf(0f to mix(lit, 0xFFFFFFFF, 0.45f), 0.5f to lit, 1f to shade),
            "M${n(x - half * s)},${n(y + (cy + t * 0.6f) * s)} C${n(x - (half + 6) * s)},${n(y + (cy - t) * s)} ${n(x - half * 0.5f * s)},${n(y + (cy - t * 1.3f) * s)} ${n(x)},${n(y + (cy - t * 1.3f) * s)} C${n(x + half * 0.5f * s)},${n(y + (cy - t * 1.3f) * s)} ${n(x + (half + 6) * s)},${n(y + (cy - t) * s)} ${n(x + half * s)},${n(y + (cy + t * 0.6f) * s)} Q${n(x)},${n(y + (cy + t * 1.5f) * s)} ${n(x - half * s)},${n(y + (cy + t * 0.6f) * s)} Z"))
        roll(-30f, 28f, 10f); roll(-43f, 20f, 9f); roll(-54f, 11f, 8f)
        add(Mark.Shape("M${n(x + 1 * s)},${n(y - 72 * s)} q${n(3 * s)},${n(-9 * s)} ${n(10 * s)},${n(-11 * s)}", 0xFF7A4A2A, 1.8f * s))
        add(Mark.Run(x - 7 * s, y - 76 * s, x + 7 * s, y - 62 * s, listOf(0f to 0xFFFF6B7D, 1f to 0xFFC21F3F), circle(x, y - 68 * s, 7.4f * s))); add(Mark.Dot(x - 2.4f * s, y - 71 * s, 1.7f * s, 0xCCFFFFFF))
        listOf(Triple(-16f, -32f, 0xFF6BB8FF), Triple(-4f, -27f, 0xFFFFFFFF), Triple(12f, -33f, 0xFFFFD166), Triple(-7f, -45f, 0xFFFFD166), Triple(8f, -44f, 0xFF7ED9C3)).forEach { (dx, dy, c) -> add(Mark.Shape("M${n(x + dx * s)},${n(y + dy * s)} l${n(3.6f * s)},${n(2f * s)}", c, 2.2f * s)) }
    }

    internal fun MutableList<Mark>.lolly(x: Float, y: Float, r: Float, stick: Float, c: Long, swirl: Long) {
        add(Mark.Run(x - r * 0.08f, 0f, x + r * 0.08f, 0f, listOf(0f to 0xFFFFFFFF, 1f to 0xFFF0C9D8), "M${n(x - r * 0.08f)},${n(y)} L${n(x + r * 0.08f)},${n(y)} L${n(x + r * 0.08f)},${n(y + stick + r)} L${n(x - r * 0.08f)},${n(y + stick + r)} Z"))
        add(Mark.Run(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, listOf(0f to mix(c, 0xFFFFFFFF, 0.25f), 0.5f to c, 1f to mix(c, 0xFF7A1F4A, 0.22f)), circle(x, y, r)))
        val p = StringBuilder(); val turns = 2.4f; val steps = 44
        for (i in 0..steps) { val t = i / steps.toFloat(); val a = t * turns * 2 * PI.toFloat(); val rr = r * 0.90f * t; p.append(if (i == 0) "M" else " L").append("${n(x + rr * cos(a))},${n(y + rr * sin(a))}") }
        add(Mark.Shape(p.toString(), alpha(swirl, 0.80f), r * 0.12f))
        add(Mark.Shape("M${n(x - r * 0.62f)},${n(y - r * 0.48f)} Q${n(x - r * 0.36f)},${n(y - r * 0.78f)} ${n(x - r * 0.04f)},${n(y - r * 0.80f)}", 0xB3FFFFFF, r * 0.09f))
    }
}
