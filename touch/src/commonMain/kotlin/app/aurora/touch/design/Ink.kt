package app.aurora.touch.design

import kotlin.math.roundToInt
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Where the ink of letters really lies. A font's own box says where the next letter begins: a slanted figure reaches past it at
 * the top, and most letters begin a little inside it. What has to stand on an edge, or beside a picture, is set by its ink.
 */
internal object Ink {
    private val kept = HashMap<Any, Rect>()
    private const val BIG = 96

    /** The ink of [text] in [style], from the text's own top left corner, in shares of the letters' size. The size in [style] counts for nothing. */
    fun of(text: String, style: TextStyle, measurer: TextMeasurer): Rect = kept.getOrPut(listOf(text, style.fontFamily, style.fontWeight, style.fontStyle, style.letterSpacing, style.fontFeatureSettings)) { read(text, style, measurer) }

    private fun read(text: String, style: TextStyle, measurer: TextMeasurer): Rect {
        val d = Density(1f)
        val set = measurer.measure(text, style.copy(fontSize = BIG.sp, lineHeight = 1.em, color = Color.Black, shadow = null), overflow = TextOverflow.Visible, softWrap = false, density = d)
        val pad = BIG / 2
        val w = set.size.width + 2 * pad; val h = set.size.height + 2 * pad
        val sheet = ImageBitmap(w, h)
        CanvasDrawScope().draw(d, LayoutDirection.Ltr, Canvas(sheet), Size(w.toFloat(), h.toFloat())) { drawText(set, topLeft = Offset(pad.toFloat(), pad.toFloat())) }
        val px = sheet.toPixelMap()
        var l = w; var t = h; var r = -1; var b = -1
        for (y in 0 until h) for (x in 0 until w) if (px[x, y].alpha > 0.35f) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y }
        // Nothing to see: the box itself.
        if (r < 0) return Rect(0f, 0f, set.size.width / BIG.toFloat(), set.size.height / BIG.toFloat())
        fun at(v: Int) = (v - pad) / BIG.toFloat()
        return Rect(at(l), at(t), at(r + 1), at(b + 1))
    }
}

/** Moves large letters by the air a font leaves before the first of them, so that what is seen stands on the margin with the small print under it. */
@Composable
internal fun Modifier.onEdge(text: String, style: TextStyle): Modifier {
    val measurer = rememberTextMeasurer()
    val first = text.take(1).ifBlank { return this }
    val air = remember(first, style) { Ink.of(first, style, measurer).left }
    return layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { p.place(-(air * style.fontSize.toPx()).roundToInt(), 0) } }
}

/** How much of the left side of a film's lettering is empty, in shares of its width, by where it came from. */
internal object Bearings {
    private val kept = app.aurora.silo.SharedMap<String, Float>(64)
    fun known(url: String): Float? = kept[url]
    fun keep(url: String, px: IntArray, w: Int): Float {
        val first = (0 until w).firstOrNull { x -> (0 until px.size / w).any { y -> (px[y * w + x] ushr 24) > 90 } } ?: 0
        return (first / w.toFloat()).also { kept[url] = it }
    }
}

/**
 * Where the figure of a Top 10 stands beside its poster: [ink] is its ink in shares of its size, [size] that size, [room] what is
 * free beside the poster and [high] the poster's height. A tenth of the figure goes under the poster and all the rest is seen; one
 * that would be wider is drawn narrower. Answers how much narrower, and where the text's own corner then lies.
 */
internal fun besidePoster(ink: Rect, size: Float, room: Float, high: Float): Pair<Float, Offset> {
    val wide = ink.width * size
    val narrow = (room / (0.9f * wide)).coerceAtMost(1f)
    val end = room + 0.1f * wide * narrow
    return narrow to Offset(end - ink.right * size * narrow, high - ink.bottom * size)
}
