package app.aurora.touch.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Finds what a picture is of, without asking anyone: the middle of the part that differs most from
 * the rest. The big pictures use it to move the subject clear of the words that stand on them.
 */
object Subject {
    const val W = 32
    const val H = 18

    private val kept = app.aurora.silo.SharedMap<String, app.aurora.touch.Seen>(256)
    fun known(url: String): app.aurora.touch.Seen? = kept[url]
    fun keep(url: String, seen: app.aurora.touch.Seen) { kept[url] = seen }

    /** How much there is to see at each of [W] by [H] places of a picture, from its ARGB samples. Null for a picture with nothing in it. */
    private fun weigh(px: IntArray): FloatArray? {
        if (px.size != W * H) return null
        val r = FloatArray(px.size) { ((px[it] shr 16) and 0xFF) / 255f }
        val g = FloatArray(px.size) { ((px[it] shr 8) and 0xFF) / 255f }
        val b = FloatArray(px.size) { (px[it] and 0xFF) / 255f }
        fun far(i: Int, j: Int) = abs(r[i] - r[j]) + abs(g[i] - g[j]) + abs(b[i] - b[j])
        val weight = FloatArray(px.size)
        for (y in 0 until H) for (x in 0 until W) {
            val i = y * W + x
            // A figure differs from what stands beside it, not only from its next neighbour: sky and sea change slowly from top to foot, so rows are compared with themselves.
            var side = 0f; var n = 0
            for (d in intArrayOf(-9, -6, -4, 4, 6, 9)) if (x + d in 0 until W) { side += far(i, y * W + x + d); n++ }
            var near = 0f; var m = 0
            if (x > 0) { near += far(i, i - 1); m++ }; if (x < W - 1) { near += far(i, i + 1); m++ }
            if (y > 0) { near += far(i, i - W); m++ }; if (y < H - 1) { near += far(i, i + W); m++ }
            // Skin draws the eye before anything else.
            val skin = r[i] > 0.35f && r[i] > g[i] * 1.12f && g[i] > b[i] * 1.02f && r[i] - b[i] in 0.08f..0.55f
            // What touches the edges is mostly the place, not the person.
            val cx = 1f - 0.55f * abs(x / (W - 1f) * 2 - 1); val cy = 1f - 0.45f * abs(y / (H - 1f) * 2 - 0.9f)
            weight[i] = (side / n.coerceAtLeast(1) + near / m * 0.6f) * cx * cy.coerceAtLeast(0.2f) * if (skin) 1.35f else 1f
        }
        return weight.takeIf { it.max() >= 0.08f }
    }

    /** Only the strongest part counts: a mean over the whole picture always answers "the middle". */
    private const val PART = 7

    /**
     * Where the things of a picture stand: the strongest seventh of its places, each with its share of all of them, the
     * rest nothing. Lettering looks for a place among them where it lies on none.
     */
    fun map(px: IntArray): FloatArray? {
        val weight = weigh(px) ?: return null
        val cut = weight.sortedDescending()[px.size / PART]
        val sum = weight.sumOf { if (it < cut) 0.0 else it.toDouble() }.toFloat()
        return FloatArray(weight.size) { if (weight[it] < cut) 0f else weight[it] / sum }
    }

    /** How much of a picture's things ([map]) lies in [box], in shares of the picture: 0 for none, 1 for all. */
    fun under(map: FloatArray, box: Rect): Float {
        var sum = 0f
        for (y in 0 until H) for (x in 0 until W) {
            val v = map[y * W + x]; if (v == 0f) continue
            val wide = (minOf(box.right, (x + 1f) / W) - maxOf(box.left, x.toFloat() / W)) * W
            val high = (minOf(box.bottom, (y + 1f) / H) - maxOf(box.top, y.toFloat() / H)) * H
            if (wide > 0f && high > 0f) sum += v * minOf(1f, wide) * minOf(1f, high)
        }
        return sum
    }

    /** Where a film's lettering goes on a card: at which side, how wide it may run, and how the picture under it moves to let it stand clear. */
    data class Letters(val end: Boolean = false, val wide: Float = 0.58f, val zoom: Float = 1f, val shift: Float = 0f)

    /** The first of [ways] in which the lettering, [high] of the card tall over [foot], lies on next to nothing; if none does, the one with least under it. */
    fun letters(map: FloatArray?, high: Float = 0.30f, foot: Float = 0.90f): Letters {
        if (map == null) return Letters()
        fun load(l: Letters): Float {
            // From places on the card to places on the picture, which is [zoom] times the card and moved by [shift] of it.
            fun back(x: Float) = (x - l.shift - 0.5f) / l.zoom + 0.5f
            val left = if (l.end) 0.96f - l.wide else 0.04f
            return under(map, Rect(back(left - 0.015f), (foot - high - 0.5f) / l.zoom + 0.5f, back(left + l.wide + 0.015f), (foot + 0.04f - 0.5f) / l.zoom + 0.5f))
        }
        var best = Letters(); var least = load(best)
        for (l in WAYS) { val u = load(l); if (u < CLEAR) return l; if (u < least - 0.02f) { best = l; least = u } }
        return best
    }

    private const val CLEAR = 0.045f
    private val WAYS = listOf(
        Letters(), Letters(wide = 0.50f), Letters(end = true), Letters(wide = 0.42f), Letters(end = true, wide = 0.48f),
        // A closer crop, moved to the side the words leave free.
        Letters(wide = 0.50f, zoom = 1.2f, shift = 0.10f), Letters(end = true, wide = 0.50f, zoom = 1.2f, shift = -0.10f),
        Letters(wide = 0.42f, zoom = 1.3f, shift = 0.15f), Letters(end = true, wide = 0.42f, zoom = 1.3f, shift = -0.15f),
    )

    /** The subject's middle in shares of the picture, from [px], [W] by [H] ARGB samples. Null for a picture with nothing in it. */
    fun find(px: IntArray): Offset? {
        val weight = weigh(px) ?: return null
        val cut = weight.sortedDescending()[px.size / PART]
        var sx = 0f; var sy = 0f; var all = 0f
        for (y in 0 until H) for (x in 0 until W) { val w = weight[y * W + x].let { if (it < cut) 0f else sqrt(it) }; sx += w * (x + 0.5f); sy += w * (y + 0.5f); all += w }
        return if (all <= 0f) null else Offset(sx / all / W, sy / all / H)
    }

    /**
     * [place] for a page whose words fill a column at its left up to [words], a share of the box: the picture slides on to the
     * right, no further than [most] of the box, until next to nothing of its [map] is left under them. What would leave the
     * box at the other side counts against it, so the picture never slides its own subject away.
     */
    fun aside(box: Size, aspect: Float, at: Offset?, map: FloatArray?, free: Rect, words: Float, top: Float, left: Float, foot: Float, most: Float = 0.36f, roof: Float = 0f): Rect {
        val r = place(box, aspect, at, free, left, foot, roof)
        if (map == null || words <= 0f) return r
        var best = r; var least = Float.MAX_VALUE
        val steps = 24; val far = most * box.width
        // Two things that stand far apart do not fit beside the words at full size. Where the picture melts at its left it need not reach across, so it may be a little smaller.
        for (z in if (left > 0f) SMALLER else WHOLE) {
            val w = r.width * z; val h = w / aspect
            if (h < box.height * (1f - foot)) break
            val y = if (z == 1f) r.top else height(box, h, at, free, foot, roof)
            val from = if (z == 1f) r.left else box.width - w
            for (i in 0..steps) {
                val x = from + (maxOf(far, from) - from) * i / steps
                val p = Rect(Offset(x, y), Size(w, h))
                val lost = under(map, Rect((box.width * 0.985f - x) / w, 0f, 1f, 1f))
                // A thin thing, as a tower, weighs little and is still seen behind a name: the first few hundredths count most.
                val under = covered(box, p, map, words, top)
                val cost = under * 1.3f + minOf(under, 0.04f) * 8f + lost * 0.6f + 0.02f * i / steps + 0.10f * (1f - z)
                if (cost < least - 0.004f) { least = cost; best = p }
            }
        }
        return best
    }

    private val WHOLE = listOf(1f)
    private val SMALLER = listOf(1f, 0.95f, 0.9f, 0.85f, 0.8f, 0.76f)

    /** How much of the things in a picture that stands at [r] in [box] lies under a column of words, 0 to 1. */
    fun covered(box: Size, r: Rect, map: FloatArray, words: Float, top: Float): Float =
        under(map, Rect((0f - r.left) / r.width, (top * box.height - r.top) / r.height, (words * box.width - r.left) / r.width, 1f))

    private fun height(box: Size, h: Float, at: Offset?, free: Rect, foot: Float, roof: Float): Float {
        val y = if (at == null) 0f else (at.y * h).let { cy -> cy.coerceIn(free.top * box.height, free.bottom * box.height) - cy }
        return y.coerceIn(minOf(box.height * (1f - foot) - h, 0f), roof * box.height)
    }

    /**
     * Where a picture of [aspect] stands behind a box of [box], so that its subject [at] lies inside [free], the part of
     * the box no word covers (in shares of it). It moves no further than it has to. [left] and [foot] say how far the
     * picture may leave the box bare at its left side and its foot, where the page's ground takes over anyway; [roof] the
     * same at its top, under a page's name and tabs.
     */
    fun place(box: Size, aspect: Float, at: Offset?, free: Rect, left: Float = 0f, foot: Float = 0f, roof: Float = 0f): Rect {
        val w = maxOf(box.width, box.height * aspect); val h = w / aspect
        var x = (box.width - w) / 2f
        if (at != null) { val cx = x + at.x * w; x += cx.coerceIn(free.left * box.width, free.right * box.width) - cx }
        return Rect(Offset(x.coerceIn(box.width - w, left * box.width), height(box, h, at, free, foot, roof)), Size(w, h))
    }
}
