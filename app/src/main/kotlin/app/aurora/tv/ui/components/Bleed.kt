package app.aurora.tv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look

/** How far past its [Bleed] height a picture runs: a clear step under the buttons at the top of a page, under the words among the rows. */
private fun foot(height: Dp): Dp = 12.dp + 24.dp * ((height - 234.dp) / 113.dp).coerceIn(0f, 1f)

/**
 * A title page's own frame: how far down its picture reaches, a step under the buttons. The page says where they end.
 */
internal object TitleFoot {
    var at by mutableStateOf(376.dp)
        private set
    private var page: LayoutCoordinates? = null
    fun of(c: LayoutCoordinates) { page = c }
    /** [c] stands right under the buttons. Measured on the page itself, so a scroll or a page in flight changes nothing. */
    fun under(c: LayoutCoordinates, density: Density) {
        val y = page?.takeIf { it.isAttached && c.isAttached }?.localPositionOf(c, Offset.Zero)?.y ?: return
        at = with(density) { y.toDp() } + AIR
    }
    /** The air between the buttons and the foot of the picture they stand on, over the white border of a print. */
    val AIR = 32.dp
    /** The picture of a title page on a screen [w] by [h], in the look in use: what a card's picture lands on. */
    fun frame(w: Float, h: Float, density: Density): Rect = if (Look.now.print) with(density) { Rect(PRINT_X.toPx(), PRINT_TOP.toPx(), w - G.safeX.toPx(), (at - UNDER).toPx()) } else if (!Look.now.framed) Rect(0f, 0f, w, h)
        else with(density) { Rect(0f, 0f, w, at.toPx().coerceAtMost(h)) }
}

/** Where a print hangs: from this line to the page's right margin, clear of the longest story and of the buttons beside it. */
private val PRINT_X = 540.dp
private val PRINT_TOP = 40.dp
/** Under the tabs along the top of a page. */
private val PRINT_LOW = 96.dp
/** Among the rows the page has less room for it. */
private val PRINT_ROWS = 28.dp
/** On a title page the buttons run the whole width: the print ends over them. */
private val UNDER = 104.dp

/**
 * The big picture on bright paper: a print on the wall, in its own full colours, with a soft shadow under it. No shade lies on it and
 * no word stands on it. [frame] is how far down the picture of a main page reaches, null on a title page. [under]: words stand over it.
 */
@Composable
internal fun Print(url: String?, frame: (() -> Dp)?, under: Boolean) {
    val low by androidx.compose.animation.core.animateDpAsState(if (under) PRINT_LOW else PRINT_TOP, androidx.compose.animation.core.tween(app.aurora.tv.ui.theme.Motion.ms(200)), label = "print")
    val round = RoundedCornerShape(G.rPanel)
    // The wall is lit with the film's own light, as every other look's page is.
    Box(Modifier.fillMaxSize().padding(start = PRINT_X, end = G.safeX).layout { m, c ->
        val f = frame?.invoke()
        // 1 at the top of the page, 0 among its rows.
        val risen = if (f == null) 1f else ((f - 258.dp) / 89.dp).coerceIn(0f, 1f)
        val top = if (f == null) PRINT_TOP else PRINT_ROWS + (low - PRINT_ROWS) * risen
        val foot = if (f == null) TitleFoot.at - UNDER else 252.dp + 104.dp * risen
        val h = (foot - top).roundToPx().coerceAtLeast(1); val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, h))
        layout(c.maxWidth, c.maxHeight) { p.place(0, top.roundToPx()) }
    }) {
        Box(Modifier.fillMaxSize().drawBehind {
            val r = CornerRadius(G.rPanel.toPx())
            // It lies under the print and falls down the wall: nothing of it shows over the upper half.
            for (i in 1..14) { val s = i * 1.8f.dp.toPx(); drawRoundRect(SHADE.copy(alpha = 0.016f), Offset(s * 0.12f, size.height * 0.4f), Size(size.width - s * 0.24f, size.height * 0.6f + s), CornerRadius(r.x + s)) }
        }.clip(round).background(G.surfaceHi)) {
            androidx.compose.animation.Crossfade(url, Modifier.fillMaxSize(), androidx.compose.animation.core.tween(G.slow), label = "print") { u ->
                Art(u, Modifier.fillMaxSize(), placeholder = Color.Transparent, onColor = { app.aurora.tv.ui.theme.Aura.take(it) })
            }
        }
    }
}

/** The big picture of the Sweet Shop: its foot ends in icing, a row of round drops. [whole]: a title page, where no menu stands beside it. */
@Composable
fun Bleed(height: () -> Dp, whole: Boolean = false, picture: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier.padding(start = if (whole) 0.dp else FRAME_X).fillMaxWidth().layout { m, c ->
            val h = height().let { if (whole) it else it + foot(it) }.roundToPx().coerceAtLeast(1)
            val p = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(p.width, h) { p.place(0, 0) }
        }.clipToBounds(),
    ) {
        Box(Modifier.fillMaxSize(), content = picture)
        Drops(Modifier.align(Alignment.BottomCenter))
    }
}

/** The foot of a big picture in the Sweet Shop: a row of round drops. What is left between them is the shop's own wall. */
@Composable
internal fun Drops(modifier: Modifier) {
    val paper = G.ground
    Canvas(modifier.fillMaxWidth().height(DROP)) {
        val n = (size.width / 34.dp.toPx()).toInt().coerceAtLeast(1); val b = size.width / n; val q = size.height
        val p = Path().apply { moveTo(0f, q); lineTo(0f, 0f); for (i in 0 until n) cubicTo(i * b + b * 0.02f, q * 1.32f, (i + 1) * b - b * 0.02f, q * 1.32f, (i + 1) * b, 0f); lineTo(size.width, q); close() }
        drawPath(p, paper)
    }
}
private val SHADE = Color(0xFF3A2A14)
private val DROP = 10.dp
