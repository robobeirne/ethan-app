package app.aurora.touch.design

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

/** Whether this device blurs what is behind a bar. Where it does not, the bar is a plain panel. */
expect val canFrost: Boolean

/** The page as it was last drawn, kept for a frosted bar over it. */
class Frost internal constructor(internal val page: GraphicsLayer) {
    internal var at by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberFrost(): Frost? {
    if (!canFrost) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { Frost(layer) }
}

/** What the frosted bar looks through to. */
fun Modifier.behindFrost(f: Frost?): Modifier = if (f == null) this else this
    .onGloballyPositioned { f.at = it.positionInRoot() }
    .drawWithContent {
        f.page.record { this@drawWithContent.drawContent() }
        drawLayer(f.page)
    }

/** How a bar ends: with a thin line all round it where it floats, with a line at its side where it is the rail, and where it hangs from the top with no line at all, for it melts away downwards. */
private enum class Rule { Round, Foot, Side }

/** How far a bar that hangs from the top runs on below its words before it is gone. */
val MELTS = 20.dp

/** A bar's own ground: the page behind it, blurred, under a thin veil of the look's colour. Frosted glass where the device can, a panel elsewhere. */
@Composable
fun BoxScope.Frosted(f: Frost?, shape: Shape, rail: Boolean = false, shift: () -> Offset = { Offset.Zero }) {
    val rule = if (rail) Rule.Side else if (shape == RectangleShape) Rule.Foot else Rule.Round
    // The rail is a pane of glass and no slab: more of the page shines through, and it has one soft edge.
    val veil = if (rail) G.veil.copy(alpha = G.veil.alpha * 0.72f) else if (rule == Rule.Foot) lerp(G.ground, G.surfaceHi, if (G.light) 0f else 0.16f).copy(alpha = if (G.light) 0.72f else 0.56f) else G.veil
    val edge = Modifier.ruled(rule, G.line.copy(alpha = if (rule == Rule.Round) 0.10f else 0.12f), shape)
    val gone = if (rule == Rule.Foot) Modifier.sinks() else Modifier
    if (f == null) { Box(Modifier.matchParentSize().then(gone).clip(shape).background(G.panel).then(edge)); return }
    var here by remember { mutableStateOf(Offset.Zero) }
    // Under a page's name the blur is wide, so that nothing of a heading or a card keeps its shape beside the words.
    val soft = if (rule == Rule.Foot) 56.dp else 22.dp
    Box(Modifier.matchParentSize().then(gone).clip(shape).background(G.ground)) {
        Box(Modifier.matchParentSize().onGloballyPositioned { here = it.positionInRoot() }
            .graphicsLayer { renderEffect = BlurEffect(soft.toPx(), soft.toPx(), TileMode.Clamp); clip = true }
            .drawBehind { val by = shift(); translate(f.at.x - here.x + by.x, f.at.y - here.y + by.y) { drawLayer(f.page) } })
        Box(Modifier.matchParentSize().background(veil).then(edge))
    }
}

/** Whole down to its words, then gone within [MELTS] and a little more. */
private fun Modifier.sinks(): Modifier = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val end = size.height; val from = (end - MELTS.toPx() * 1.6f).coerceAtLeast(0f)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 0.35f to Color.Black.copy(alpha = 0.86f), 0.7f to Color.Black.copy(alpha = 0.36f), 1f to Color.Transparent, startY = from, endY = end), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
}

private fun Modifier.ruled(rule: Rule, line: Color, shape: Shape): Modifier = when (rule) {
    Rule.Round -> border(1.dp, line, shape)
    Rule.Foot -> this
    Rule.Side -> drawBehind { val t = 1.dp.toPx(); drawRect(line, Offset(size.width - t, 0f), Size(t, size.height)) }
}
