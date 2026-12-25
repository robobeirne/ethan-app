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

    private val kept = app.aurora.silo.SharedMap<String, app.aurora.touch.Seen>(64)
    fun known(url: String): app.aurora.touch.Seen? = kept[url]
    fun keep(url: String, seen: app.aurora.touch.Seen) { kept[url] = seen }

    /** The subject's middle in shares of the picture, from [px], [W] by [H] ARGB samples. Null for a picture with nothing in it. */
    fun find(px: IntArray): Offset? {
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
        val top = weight.max()
        if (top < 0.08f) return null
        // Only the strongest part counts: a mean over the whole picture always answers "the middle".
        val cut = weight.sortedDescending()[px.size / 7]
        var sx = 0f; var sy = 0f; var all = 0f
        for (y in 0 until H) for (x in 0 until W) { val w = weight[y * W + x].let { if (it < cut) 0f else sqrt(it) }; sx += w * (x + 0.5f); sy += w * (y + 0.5f); all += w }
        return if (all <= 0f) null else Offset(sx / all / W, sy / all / H)
    }

    /**
     * Where a picture of [aspect] stands behind a box of [box], so that its subject [at] lies inside [free], the part of
     * the box no word covers (in shares of it). It moves no further than it has to. [left] and [foot] say how far the
     * picture may leave the box bare at its left side and its foot, where the page's ground takes over anyway.
     */
    fun place(box: Size, aspect: Float, at: Offset?, free: Rect, left: Float = 0f, foot: Float = 0f): Rect {
        val w = maxOf(box.width, box.height * aspect); val h = w / aspect
        var x = (box.width - w) / 2f; var y = 0f
        if (at != null) {
            val cx = x + at.x * w; val cy = y + at.y * h
            x += cx.coerceIn(free.left * box.width, free.right * box.width) - cx
            y += cy.coerceIn(free.top * box.height, free.bottom * box.height) - cy
        }
        return Rect(Offset(x.coerceIn(box.width - w, left * box.width), y.coerceIn(box.height * (1f - foot) - h, 0f)), Size(w, h))
    }
}
