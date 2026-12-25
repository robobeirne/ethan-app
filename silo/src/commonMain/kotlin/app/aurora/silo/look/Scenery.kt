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
 * scene each time. What stands behind words stays quiet: the lively parts keep to the top right
 * and the foot.
 */
object Scenery {
    fun of(scene: Scene, w: Float, h: Float): List<Mark> = when (scene) {
        Scene.Plain, Scene.Aurora -> emptyList()
        Scene.Paper -> paper(w, h)
        Scene.Velvet -> velvet(w, h)
        Scene.Blinds -> blinds(w, h)
        Scene.Horizon -> horizon(w, h)
        Scene.Night -> night(w, h)
        Scene.Sea -> sea(w, h)
        Scene.Space -> space(w, h)
        Scene.Jungle -> jungle(w, h)
        Scene.Sweets -> sweets(w, h)
    }

    private fun down(h: Float, vararg s: Pair<Float, Long>, path: String? = null) = Mark.Run(0f, 0f, 0f, h, s.toList(), path)
    private fun alpha(c: Long, a: Float): Long = (c and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toLong() shl 24)
    private fun n(v: Float): String { val r = kotlin.math.round(v * 10) / 10; return r.toString() }
    private fun mix(a: Long, b: Long, t: Float): Long {
        fun ch(s: Int): Long { val x = (a shr s) and 0xFF; val y = (b shr s) and 0xFF; return (x + (y - x) * t).toLong().coerceIn(0, 255) shl s }
        return 0xFF000000 or ch(16) or ch(8) or ch(0)
    }

    // ------------------------------------------------ grown-ups

    /** Morning on paper: light through a tall window, falling across the page from the right. */
    private fun paper(w: Float, h: Float) = buildList {
        add(down(h, 0f to 0xFFFBF6EC, 0.55f to 0xFFF5F0E6, 1f to 0xFFEDE4D4))
        add(Mark.Glow(w * 0.92f, -h * 0.1f, max(w, h) * 0.55f, 0x66FFDFA6))
        // Four panes, leaning, with the bars of the window between them.
        val pane = w * 0.085f; val lean = h * 0.55f
        repeat(4) { i ->
            val x = w * 0.60f + i * pane * 1.22f
            val a = 0.42f - i * 0.06f
            listOf(0f to 0.46f, 0.50f to 0.98f).forEach { (t0, t1) ->
                fun px(t: Float) = x - lean * t
                add(Mark.Run(x, 0f, x - lean, h, listOf(0f to alpha(0xFFFFFF, a), 1f to alpha(0xFFFFFF, 0f)), "M${n(px(t0))},${n(h * t0)} L${n(px(t0) + pane)},${n(h * t0)} L${n(px(t1) + pane)},${n(h * t1)} L${n(px(t1))},${n(h * t1)} Z"))
            }
        }
        val r = Random(5)
        repeat(140) { add(Mark.Dot(r.nextFloat() * w, r.nextFloat() * h, 0.4f + r.nextFloat() * 0.6f, alpha(0x8A7350, 0.10f + r.nextFloat() * 0.10f))) }
    }

    /** The curtain before the film: heavy folds under a warm light, with a gold hem. */
    private fun velvet(w: Float, h: Float) = buildList {
        add(down(h, 0f to 0xFF3A0E19, 1f to 0xFF16070B))
        var x = 0f; var i = 0
        val r = Random(9)
        // A fold is three strips: the lit edge, the cloth, the deep shadow it throws.
        while (x < w) {
            val fold = 26f + r.nextFloat() * 20f
            val lit = 0.5f + 0.5f * cos((x / w - 0.62f) * PI.toFloat() * 1.3f)
            val hi = mix(0xFF4A111F, 0xFF8E2238, lit); val lo = mix(0xFF1B070C, 0xFF3A0C17, lit)
            add(Mark.Run(x, 0f, x + fold, 0f, listOf(0f to lo, 0.28f to mix(lo, hi, 0.55f), 0.46f to hi, 0.66f to mix(lo, hi, 0.4f), 1f to lo), "M${n(x)},0 L${n(x + fold + 0.5f)},0 L${n(x + fold + 0.5f)},${n(h)} L${n(x)},${n(h)} Z"))
            x += fold; i++
        }
        // The light stays up by the rail: the page's words and pictures stand in the dark.
        add(down(h, 0f to 0x0016070B, 0.16f to 0x4016070B, 0.45f to 0xBF16070B, 1f to 0xF016070B))
        add(Mark.Run(0f, 0f, w, 0f, listOf(0f to 0x8016070B, 0.08f to 0xB316070B, 0.35f to 0x9916070B, 0.75f to 0x0016070B)))
        add(Mark.Glow(w * 0.78f, -h * 0.12f, max(w, h) * 0.42f, 0x40FFB45C))
        // The pelmet: a scalloped edge with a gold cord.
        val n = max(5, (w / 96f).toInt()); val s = w / n
        val edge = StringBuilder("M0,0"); val cord = StringBuilder("M0,6")
        edge.append(" L0,6"); repeat(n) { k -> val seg = " Q${n((k + 0.5f) * s)},24 ${n((k + 1) * s)},6"; edge.append(seg); cord.append(seg) }
        edge.append(" L${n(w)},0 Z")
        add(down(18f, 0f to 0xFF2A0910, 1f to 0xFF5E1525, path = edge.toString()))
        add(Mark.Shape(cord.toString(), 0xB3E9B949, 1.4f))
        repeat(n + 1) { k -> add(Mark.Dot(k * s, 7f, 2.6f, 0xFFE9B949)) }
    }

    /** A street lamp through a venetian blind. */
    private fun blinds(w: Float, h: Float) = buildList {
        add(down(h, 0f to 0xFF0A0A0A, 1f to 0xFF000000))
        val x0 = w * 0.50f; val slat = 15f; var y = -8f; var k = 0
        while (y < h * 0.52f) {
            val fall = 1f - y.coerceAtLeast(0f) / (h * 0.52f)
            val rise = w * 0.09f
            add(Mark.Run(x0, 0f, w, 0f, listOf(0f to 0x00FFFFFF, 0.35f to alpha(0xFFFFFF, 0.10f * fall), 0.8f to alpha(0xFFFFFF, 0.24f * fall), 1f to alpha(0xFFFFFF, 0.14f * fall)),
                "M${n(x0)},${n(y + rise)} L${n(w)},${n(y)} L${n(w)},${n(y + slat * 0.56f)} L${n(x0)},${n(y + rise + slat * 0.56f)} Z"))
            y += slat; k++
        }
        // The cord of the blind, and the frame's shadow.
        add(Mark.Shape("M${n(w * 0.83f)},0 L${n(w * 0.83f)},${n(h * 0.56f)}", 0xE6000000, 5f))
        add(Mark.Glow(w * 1.02f, h * 0.02f, max(w, h) * 0.34f, 0x2EFFFFFF))
    }

    /** The last sun over a grid that runs to the horizon. */
    private fun horizon(w: Float, h: Float) = buildList {
        val sky = h * 0.60f
        add(down(h, 0f to 0xFF12082B, 0.38f to 0xFF2A0F4F, 0.60f to 0xFF4A1560, 0.602f to 0xFF150A2E, 1f to 0xFF0B051B))
        val r = Random(21)
        repeat(70) { add(Mark.Dot(r.nextFloat() * w, r.nextFloat() * sky * 0.7f, 0.5f + r.nextFloat(), alpha(0xFFFFFF, 0.2f + r.nextFloat() * 0.5f))) }
        val cx = w * 0.80f; val cr = min(w, h) * 0.25f; val cy = sky - cr * 0.42f
        add(Mark.Glow(cx, cy, cr * 2.1f, 0x59FF5CA8))
        // The sun, cut by bands which widen as they near the ground.
        val bands = 9; var top = cy - cr
        repeat(bands) { b ->
            val hgt = cr * 1.42f / bands; val gap = 0.6f + b * 0.85f
            val y0 = top; val y1 = min(top + hgt - gap, sky)
            if (y1 > y0) {
                fun half(y: Float): Float { val d = (y - cy) / cr; return if (d * d >= 1f) 0f else cr * kotlin.math.sqrt(1f - d * d) }
                val p = StringBuilder(); val steps = 6
                for (s in 0..steps) { val y = y0 + (y1 - y0) * s / steps; p.append(if (s == 0) "M" else " L").append("${n(cx - half(y))},${n(y)}") }
                for (s in steps downTo 0) { val y = y0 + (y1 - y0) * s / steps; p.append(" L${n(cx + half(y))},${n(y)}") }
                add(Mark.Run(0f, cy - cr, 0f, sky, listOf(0f to 0xFFFFD36B, 0.45f to 0xFFFF7A7F, 1f to 0xFFFF3D9A), p.append(" Z").toString()))
            }
            top += hgt
        }
        // The grid.
        add(Mark.Run(0f, sky, 0f, sky + 3f, listOf(0f to 0xCCFF8AC4, 1f to 0x00FF8AC4), "M0,${n(sky - 1)} L${n(w)},${n(sky - 1)} L${n(w)},${n(sky + 3)} L0,${n(sky + 3)} Z"))
        val lines = StringBuilder()
        for (k in -16..16) lines.append("M${n(cx + k * w * 0.028f)},${n(sky)} L${n(cx + k * w * 0.21f)},${n(h)} ")
        var step = 4f; var y = sky + 4f
        while (y < h) { lines.append("M0,${n(y)} L${n(w)},${n(y)} "); step *= 1.42f; y += step }
        add(Mark.Shape(lines.toString(), 0x733FE0FF, 1f))
        // The whole evening sits behind words and pictures: dusk over it, deepest on the left.
        add(Mark.Run(0f, 0f, w, 0f, listOf(0f to 0xE60F0722, 0.42f to 0xA60F0722, 1f to 0x590F0722)))
    }

    // ------------------------------------------------ children

    private fun night(w: Float, h: Float) = buildList {
        add(down(h, 0f to 0xFF2A1B7A, 0.5f to 0xFF1B2470, 1f to 0xFF0C2A55))
        add(Mark.Glow(w * 0.86f, h * 0.17f, h * 0.40f, 0x40FF6BD6)); add(Mark.Glow(w * 0.11f, h * 0.9f, h * 0.36f, 0x3340E0D0)); add(Mark.Glow(w * 0.55f, h, h * 0.28f, 0x26FFD23F))
        val r = Random(4)
        repeat(46) { add(Mark.Dot(r.nextFloat() * w, r.nextFloat() * h * 0.7f, 0.8f + r.nextFloat() * 1.3f, alpha(0xFFFFFF, 0.25f + r.nextFloat() * 0.5f))) }
        // A moon with a nightcap's worth of cloud under it.
        val s = min(w, h) / 540f; val mx = w - 118f * s; val my = 52f * s
        add(Mark.Glow(mx, my, 96f * s, 0x59FFE9A8)); add(Mark.Dot(mx, my, 34f * s, 0xFFFFE9A8)); add(Mark.Dot(mx - 11f * s, my - 8f * s, 5f * s, 0x40D9A63C)); add(Mark.Dot(mx + 10f * s, my + 9f * s, 7f * s, 0x40D9A63C)); add(Mark.Dot(mx + 13f * s, my - 14f * s, 3.4f * s, 0x40D9A63C))
        cloud(mx - 46f * s, my + 26f * s, s, 0xFFB9B2F5); cloud(mx + 34f * s, my + 34f * s, s * 0.7f, 0xFF8F87E0)
        cloud(w * 0.42f, h * 0.05f, s * 0.6f, 0x59B9B2F5)
    }

    private fun MutableList<Mark>.cloud(x: Float, y: Float, s: Float, c: Long) {
        add(Mark.Shape("M${n(x - 34 * s)},${n(y + 10 * s)} q${n(-10 * s)},${n(-16 * s)} ${n(10 * s)},${n(-16 * s)} q${n(6 * s)},${n(-18 * s)} ${n(24 * s)},${n(-9 * s)} q${n(20 * s)},${n(-10 * s)} ${n(24 * s)},${n(9 * s)} q${n(20 * s)},${n(1 * s)} ${n(10 * s)},${n(16 * s)} Z", c))
    }

    private fun sea(w: Float, h: Float) = buildList {
        val s = min(w, h) / 540f
        add(down(h, 0f to 0xFF1787C2, 0.30f to 0xFF0C5C93, 0.72f to 0xFF07395F, 1f to 0xFF052B49))
        // Light from the surface.
        repeat(6) { i ->
            val x = w * (0.08f + i * 0.17f); val ww = (26f + (i * 37 % 40)) * s
            add(down(h * 0.75f, 0f to alpha(0xFFFFFF, 0.17f), 1f to 0x00FFFFFF, path = "M${n(x)},0 L${n(x + ww)},0 L${n(x + ww * 2.1f - 70 * s)},${n(h * 0.75f)} L${n(x - 90 * s)},${n(h * 0.75f)} Z"))
        }
        val r = Random(14)
        repeat(26) { val b = (2f + r.nextFloat() * 7f) * s; val x = r.nextFloat() * w; val y = r.nextFloat() * h; add(Mark.Dot(x, y, b, 0x24FFFFFF)); add(Mark.Dot(x - b * 0.3f, y - b * 0.35f, b * 0.24f, 0xA6FFFFFF)) }
        // The floor, its weed and its coral.
        add(Mark.Shape("M0,${n(h)} L0,${n(h - 26 * s)} Q${n(w * 0.2f)},${n(h - 54 * s)} ${n(w * 0.45f)},${n(h - 24 * s)} T${n(w)},${n(h - 34 * s)} L${n(w)},${n(h)} Z", 0xFF0F4A72))
        fun weed(x: Float, t: Float, c: Long) { add(Mark.Shape("M${n(x)},${n(h)} q${n(-14 * s)},${n(-t * 0.3f)} 0,${n(-t * 0.5f)} t0,${n(-t * 0.5f)}", c, 7f * s)) }
        weed(w - 40 * s, 120 * s, 0xFF1E9C82); weed(w - 62 * s, 82 * s, 0xFF2BBF9A); weed(w - 20 * s, 70 * s, 0xFF17806B); weed(26 * s, 84 * s, 0xFF1E9C82)
        listOf(-22f, 0f, 20f).forEachIndexed { i, dx -> add(Mark.Shape("M${n(w - 120 * s)},${n(h)} q${n(dx * 0.3f * s)},${n(-26 * s)} ${n(dx * s)},${n(-(44f + i * 9) * s)}", 0xFFFF7F6B, 9f * s)) }
        fish(w - 128 * s, 46 * s, 1.0f * s, 0xFFFF9B54, 0xFFFFE066); fish(w - 230 * s, 72 * s, 0.55f * s, 0xFFFF8FB8, 0xFFFFD3E4); fish(w - 262 * s, 40 * s, 0.42f * s, 0xFF7CF0D0, 0xFFD6FFF3)
    }

    private fun MutableList<Mark>.fish(x: Float, y: Float, s: Float, body: Long, fin: Long) {
        add(Mark.Shape("M${n(x + 40 * s)},${n(y)} L${n(x + 66 * s)},${n(y - 20 * s)} Q${n(x + 58 * s)},${n(y)} ${n(x + 66 * s)},${n(y + 20 * s)} Z", fin))
        add(Mark.Shape("M${n(x - 6 * s)},${n(y - 22 * s)} Q${n(x + 12 * s)},${n(y - 42 * s)} ${n(x + 26 * s)},${n(y - 16 * s)} Z", fin))
        add(Mark.Shape("M${n(x - 46 * s)},${n(y)} Q${n(x - 6 * s)},${n(y - 42 * s)} ${n(x + 46 * s)},${n(y)} Q${n(x - 6 * s)},${n(y + 42 * s)} ${n(x - 46 * s)},${n(y)} Z", body))
        add(Mark.Shape("M${n(x - 2 * s)},${n(y - 21 * s)} q${n(14 * s)},${n(21 * s)} 0,${n(42 * s)}", fin, 6f * s))
        add(Mark.Dot(x - 24 * s, y - 6 * s, 6.4f * s, 0xFFFFFFFF)); add(Mark.Dot(x - 25.5f * s, y - 6 * s, 3.4f * s, 0xFF0B2A40))
        add(Mark.Shape("M${n(x - 36 * s)},${n(y + 7 * s)} q${n(6 * s)},${n(6 * s)} ${n(12 * s)},${n(3 * s)}", 0xFF0B2A40, 2f * s))
    }

    private fun space(w: Float, h: Float) = buildList {
        val s = min(w, h) / 540f
        add(down(h, 0f to 0xFF1D1352, 0.5f to 0xFF0F0D38, 1f to 0xFF0A0924))
        add(Mark.Glow(w * 0.7f, h * 0.02f, h * 0.55f, 0x40A64DFF)); add(Mark.Glow(w * 0.12f, h * 0.8f, h * 0.5f, 0x332F7BFF))
        val r = Random(33)
        repeat(120) { add(Mark.Dot(r.nextFloat() * w, r.nextFloat() * h, (0.5f + r.nextFloat() * 1.3f) * s, alpha(0xFFFFFF, 0.25f + r.nextFloat() * 0.65f))) }
        repeat(7) { val x = r.nextFloat() * w; val y = r.nextFloat() * h * 0.6f; val t = (4f + r.nextFloat() * 4f) * s
            add(Mark.Shape("M${n(x)},${n(y - t)} Q${n(x)},${n(y)} ${n(x + t)},${n(y)} Q${n(x)},${n(y)} ${n(x)},${n(y + t)} Q${n(x)},${n(y)} ${n(x - t)},${n(y)} Q${n(x)},${n(y)} ${n(x)},${n(y - t)} Z", 0xE6FFF3C4)) }
        // A ringed planet, its small moon, and the ground of another.
        val px = w - 250 * s; val py = 50 * s
        add(Mark.Run(px - 30 * s, py - 30 * s, px + 30 * s, py + 30 * s, listOf(0f to 0xFFFFB067, 1f to 0xFFE0567A), circle(px, py, 28 * s)))
        add(Mark.Shape("M${n(px - 52 * s)},${n(py + 15 * s)} Q${n(px - 6 * s)},${n(py + 24 * s)} ${n(px + 52 * s)},${n(py - 15 * s)}", 0xFFFFE1A8, 5f * s))
        add(Mark.Dot(px + 74 * s, py + 28 * s, 7 * s, 0xFFB9C7FF))
        val gx = w + 10 * s; val gy = h + 60 * s
        add(Mark.Run(gx - 150 * s, gy - 150 * s, gx, gy, listOf(0f to 0xFF5D4BD6, 1f to 0xFF2A1F80), circle(gx, gy, 160 * s)))
        add(Mark.Dot(gx - 86 * s, gy - 96 * s, 16 * s, 0x590C0B2B)); add(Mark.Dot(gx - 40 * s, gy - 122 * s, 9 * s, 0x590C0B2B)); add(Mark.Dot(gx - 118 * s, gy - 62 * s, 7 * s, 0x590C0B2B))
        rocket(w - 108 * s, 48 * s, s)
    }

    private fun circle(x: Float, y: Float, r: Float) = "M${n(x - r)},${n(y)} a${n(r)},${n(r)} 0 1,0 ${n(2 * r)},0 a${n(r)},${n(r)} 0 1,0 ${n(-2 * r)},0 Z"

    /** A rocket on its way up and to the right. */
    private fun MutableList<Mark>.rocket(cx: Float, cy: Float, s: Float) {
        val a = PI.toFloat() * 0.28f; val co = cos(a) * s; val si = sin(a) * s
        // Points are written for a rocket that stands upright, then leaned.
        fun p(x: Float, y: Float) = "${n(cx + x * co - y * si)},${n(cy + x * si + y * co)}"
        add(Mark.Shape("M${p(-7f, 26f)} Q${p(-9f, 46f)} ${p(0f, 60f)} Q${p(9f, 46f)} ${p(7f, 26f)} Z", 0xFFFFB23F))
        add(Mark.Shape("M${p(-4f, 26f)} Q${p(-4f, 38f)} ${p(0f, 47f)} Q${p(4f, 38f)} ${p(4f, 26f)} Z", 0xFFFFF0A8))
        add(Mark.Shape("M${p(-12f, 4f)} Q${p(-26f, 14f)} ${p(-22f, 30f)} L${p(-9f, 22f)} Z M${p(12f, 4f)} Q${p(26f, 14f)} ${p(22f, 30f)} L${p(9f, 22f)} Z", 0xFFFF5D73))
        add(Mark.Shape("M${p(0f, -40f)} Q${p(20f, -14f)} ${p(11f, 26f)} L${p(-11f, 26f)} Q${p(-20f, -14f)} ${p(0f, -40f)} Z", 0xFFF4F2FF))
        add(Mark.Shape("M${p(0f, -40f)} Q${p(10f, -27f)} ${p(13f, -15f)} Q${p(0f, -20f)} ${p(-13f, -15f)} Q${p(-10f, -27f)} ${p(0f, -40f)} Z", 0xFFFF5D73))
        val wx = cx + 3f * si; val wy = cy - 3f * co
        add(Mark.Dot(wx, wy, 7.5f * s, 0xFF39347F)); add(Mark.Dot(wx, wy, 5.4f * s, 0xFF7FDBFF))
    }

    private fun jungle(w: Float, h: Float) = buildList {
        val s = min(w, h) / 540f
        add(down(h, 0f to 0xFF2A8A57, 0.32f to 0xFF14593F, 1f to 0xFF08301F))
        add(Mark.Glow(w * 0.62f, -h * 0.05f, h * 0.62f, 0x80FFE27A))
        // Hills of leaves far off, then the big ones close by.
        add(Mark.Shape("M0,${n(h * 0.30f)} Q${n(w * 0.12f)},${n(h * 0.16f)} ${n(w * 0.27f)},${n(h * 0.27f)} T${n(w * 0.55f)},${n(h * 0.24f)} T${n(w * 0.8f)},${n(h * 0.26f)} T${n(w)},${n(h * 0.2f)} L${n(w)},${n(h)} L0,${n(h)} Z", 0x6B0B4630))
        add(Mark.Shape("M0,${n(h * 0.52f)} Q${n(w * 0.18f)},${n(h * 0.38f)} ${n(w * 0.38f)},${n(h * 0.5f)} T${n(w * 0.75f)},${n(h * 0.46f)} T${n(w)},${n(h * 0.5f)} L${n(w)},${n(h)} L0,${n(h)} Z", 0x8008301F))
        leaf(w + 6 * s, h + 4 * s, 170 * s, -2.35f, 0xFF1F8F58, 0xFF56C27F); leaf(w + 10 * s, h - 40 * s, 130 * s, -2.9f, 0xFF176F45, 0xFF3FA76B); leaf(w - 70 * s, h + 14 * s, 120 * s, -1.8f, 0xFF2AA867, 0xFF7ADB9E)
        leaf(-8 * s, h + 6 * s, 120 * s, -0.85f, 0xFF1F8F58, 0xFF56C27F); leaf(30 * s, h + 14 * s, 92 * s, -1.3f, 0xFF176F45, 0xFF3FA76B)
        leaf(w + 8 * s, -12 * s, 150 * s, 2.55f, 0xFF1C7F4F, 0xFF4DB878); leaf(w - 60 * s, -16 * s, 92 * s, 2.0f, 0xFF27A063, 0xFF74D69A)
        // Vines from the top.
        listOf(0.44f to 62f, 0.47f to 38f, 0.93f to 118f).forEach { (x, t) -> add(Mark.Shape("M${n(w * x)},0 q${n(10 * s)},${n(t * 0.5f * s)} 0,${n(t * s)}", 0xFF3FA76B, 3.4f * s)); add(Mark.Dot(w * x, t * s, 5 * s, 0xFF7ADB9E)) }
        parrot(w - 178 * s, 50 * s, s)
    }

    /** One leaf from its stalk at ([x],[y]), [len] long, pointing [turn] radians round, with its ribs. */
    private fun MutableList<Mark>.leaf(x: Float, y: Float, len: Float, turn: Float, c: Long, rib: Long) {
        val co = cos(turn); val si = sin(turn)
        fun p(u: Float, v: Float) = "${n(x + (u * co - v * si) * len)},${n(y + (u * si + v * co) * len)}"
        add(Mark.Shape("M${p(0f, 0f)} Q${p(0.34f, -0.36f)} ${p(1f, 0f)} Q${p(0.34f, 0.36f)} ${p(0f, 0f)} Z", c))
        val ribs = StringBuilder("M${p(0f, 0f)} L${p(0.94f, 0f)}")
        listOf(0.2f, 0.36f, 0.52f, 0.68f).forEach { u -> ribs.append(" M${p(u, 0f)} L${p(u + 0.12f, -0.12f)} M${p(u, 0f)} L${p(u + 0.12f, 0.12f)}") }
        add(Mark.Shape(ribs.toString(), alpha(rib, 0.7f), len * 0.016f))
    }

    private fun MutableList<Mark>.parrot(x: Float, y: Float, s: Float) {
        add(Mark.Shape("M${n(x - 60 * s)},${n(y + 31 * s)} Q${n(x)},${n(y + 24 * s)} ${n(x + 70 * s)},${n(y + 34 * s)}", 0xFF7A4B27, 6f * s))
        add(Mark.Shape("M${n(x + 4 * s)},${n(y + 20 * s)} L${n(x - 6 * s)},${n(y + 62 * s)} L${n(x + 16 * s)},${n(y + 58 * s)} Z", 0xFF2E86DE))
        add(Mark.Shape("M${n(x - 18 * s)},${n(y - 14 * s)} Q${n(x - 24 * s)},${n(y + 24 * s)} ${n(x + 4 * s)},${n(y + 32 * s)} Q${n(x + 26 * s)},${n(y + 24 * s)} ${n(x + 18 * s)},${n(y - 16 * s)} Q${n(x + 14 * s)},${n(y - 36 * s)} ${n(x - 2 * s)},${n(y - 35 * s)} Q${n(x - 18 * s)},${n(y - 34 * s)} ${n(x - 18 * s)},${n(y - 14 * s)} Z", 0xFFFF5A47))
        add(Mark.Shape("M${n(x + 2 * s)},${n(y - 4 * s)} Q${n(x + 26 * s)},${n(y)} ${n(x + 16 * s)},${n(y + 34 * s)} Q${n(x - 2 * s)},${n(y + 20 * s)} ${n(x + 2 * s)},${n(y - 4 * s)} Z", 0xFFFFC93C))
        add(Mark.Shape("M${n(x + 6 * s)},${n(y + 10 * s)} Q${n(x + 22 * s)},${n(y + 14 * s)} ${n(x + 15 * s)},${n(y + 36 * s)} Q${n(x + 3 * s)},${n(y + 26 * s)} ${n(x + 6 * s)},${n(y + 10 * s)} Z", 0xFF2E86DE))
        add(Mark.Dot(x - 7 * s, y - 19 * s, 7.4f * s, 0xFFFFFFFF)); add(Mark.Dot(x - 8 * s, y - 19 * s, 3.6f * s, 0xFF14201A))
        add(Mark.Shape("M${n(x - 15 * s)},${n(y - 21 * s)} Q${n(x - 34 * s)},${n(y - 20 * s)} ${n(x - 26 * s)},${n(y - 2 * s)} Q${n(x - 22 * s)},${n(y - 10 * s)} ${n(x - 13 * s)},${n(y - 10 * s)} Z", 0xFF2B2B2B))
    }

    private fun sweets(w: Float, h: Float) = buildList {
        val s = min(w, h) / 540f
        add(down(h, 0f to 0xFFFFE3EC, 0.6f to 0xFFFFEFF0, 1f to 0xFFFFF3DD))
        val r = Random(8); val hue = listOf(0xFFFF8FB8, 0xFFFFD166, 0xFF7ED9C3, 0xFFB79CFF, 0xFF8CCBFF)
        repeat(54) {
            val x = r.nextFloat() * w; val y = 30 * s + r.nextFloat() * h; val a = r.nextFloat() * PI.toFloat(); val t = 5f * s
            add(Mark.Shape("M${n(x)},${n(y)} L${n(x + cos(a) * t)},${n(y + sin(a) * t)}", alpha(hue[it % hue.size], 0.75f), 2.6f * s))
        }
        // Lollipops at the foot, on the right.
        lolly(w - 60 * s, h - 92 * s, 40 * s, 110 * s, 0xFFFF6FA5, 0xFFFFFFFF); lolly(w - 124 * s, h - 54 * s, 27 * s, 70 * s, 0xFF7ED9C3, 0xFFFFFFFF); lolly(30 * s, h - 48 * s, 24 * s, 60 * s, 0xFFFFB64D, 0xFFFFFFFF)
        // The awning.
        val n = max(8, (w / (52f * s)).toInt()); val b = w / n; val drop = 15f * s
        repeat(n) { k ->
            val c = if (k % 2 == 0) 0xFFF0588F else 0xFFFFFFFF
            add(Mark.Shape("M${n(k * b)},0 L${n((k + 1) * b)},0 L${n((k + 1) * b)},${n(drop)} A${n(b / 2)},${n(b / 3.2f)} 0 0,1 ${n(k * b)},${n(drop)} Z", c))
        }
        add(down(drop + b / 3f, 0f to 0x3357163E, 0.5f to 0x0057163E, path = "M0,0 L${n(w)},0 L${n(w)},${n(drop * 0.6f)} L0,${n(drop * 0.6f)} Z"))
    }

    private fun MutableList<Mark>.lolly(x: Float, y: Float, r: Float, stick: Float, c: Long, swirl: Long) {
        add(Mark.Shape("M${n(x)},${n(y)} L${n(x)},${n(y + stick)}", 0xFFFFFFFF, r * 0.16f)); add(Mark.Dot(x, y, r, c))
        val p = StringBuilder(); val turns = 2.4f; val steps = 44
        for (i in 0..steps) { val t = i / steps.toFloat(); val a = t * turns * 2 * PI.toFloat(); val rr = r * 0.88f * t; p.append(if (i == 0) "M" else " L").append("${n(x + rr * cos(a))},${n(y + rr * sin(a))}") }
        add(Mark.Shape(p.toString(), alpha(swirl, 0.85f), r * 0.13f))
        add(Mark.Shape("M${n(x - r * 0.55f)},${n(y - r * 0.5f)} Q${n(x - r * 0.3f)},${n(y - r * 0.78f)} ${n(x)},${n(y - r * 0.78f)}", 0x8CFFFFFF, r * 0.1f))
    }
}
