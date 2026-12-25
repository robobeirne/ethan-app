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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Cut
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look

/** How far past its [Bleed] height a picture runs: a clear step under the buttons at the top of a page, under the words among the rows. */
private fun foot(height: Dp): Dp = 10.dp + 18.dp * ((height - 234.dp) / 113.dp).coerceIn(0f, 1f)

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
        at = with(density) { y.toDp() } + 16.dp
    }
}

/**
 * The big picture of a look that frames it. On paper it is a print: it runs off the top and the right, and its other edges are
 * clean, with a rounded corner and a soft shadow on the page. In the Sweet Shop its foot ends in icing, a row of round drops.
 * In a cinema it is the wide frame, with black above and under it. [whole]: a title page, where no menu stands beside it.
 */
@Composable
fun Bleed(height: () -> Dp, modifier: Modifier = Modifier, whole: Boolean = false, picture: @Composable BoxScope.() -> Unit) {
    val scope = Look.now.spec.scope; val drops = Look.now.spec.cut == Cut.Scallop
    val round = if (whole || scope || drops) 0.dp else 24.dp
    Box(
        modifier.then(if (scope) Modifier.fillMaxSize().background(G.ground) else Modifier).padding(start = if (whole || scope) 0.dp else FRAME_X).fillMaxWidth().layout { m, c ->
            val foot = height().let { if (whole) it else it + foot(it) }
            val bar = if (!scope) 0.dp else if (whole) BAR else BAR + 48.dp * ((foot - 244.dp) / 130.dp).coerceIn(0f, 1f)
            val h = (foot - bar).roundToPx().coerceAtLeast(1)
            val p = m.measure(c.copy(minHeight = h, maxHeight = h)); layout(p.width, if (scope) c.maxHeight else h) { p.place(0, bar.roundToPx()) }
        }.then(if (scope || drops) Modifier else Modifier.drawBehind {
            // The print lies on the page.
            val r = CornerRadius(round.toPx())
            for (i in 1..6) drawRoundRect(SHADE.copy(alpha = 0.035f), Offset(0f, size.height * 0.5f + i * 2.dp.toPx()), Size(size.width + r.x, size.height * 0.5f), r)
        }).clip(RoundedCornerShape(bottomStart = round)),
    ) {
        Box(Modifier.fillMaxSize(), content = picture)
        val paper = G.ground
        if (drops) Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(DROP)) {
            // What is left between the drops is the shop's own wall.
            val n = (size.width / 34.dp.toPx()).toInt().coerceAtLeast(1); val b = size.width / n; val q = size.height
            val p = Path().apply { moveTo(0f, q); lineTo(0f, 0f); for (i in 0 until n) cubicTo(i * b + b * 0.02f, q * 1.32f, (i + 1) * b - b * 0.02f, q * 1.32f, (i + 1) * b, 0f); lineTo(size.width, q); close() }
            drawPath(p, paper)
        }
    }
}
private val SHADE = Color(0xFF3A2A14)
/** The black above the wide frame. At the top of a main page it is deeper, and holds the page's name and its tabs. */
private val BAR = 28.dp
private val DROP = 10.dp
