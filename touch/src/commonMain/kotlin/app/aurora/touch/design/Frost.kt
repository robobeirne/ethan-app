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

/** Which edges of a bar carry its thin line: all round a bar that floats, the foot of one that hangs from the top, the side of the rail. */
private enum class Rule { Round, Foot, Side }

/** A bar's own ground: the page behind it, blurred, under a thin veil of the look's colour. Frosted glass where the device can, a panel elsewhere. */
@Composable
fun BoxScope.Frosted(f: Frost?, shape: Shape, rail: Boolean = false, shift: () -> Offset = { Offset.Zero }) {
    // The rail is a pane of glass and no slab: more of the page shines through, and it has one soft edge.
    val veil = if (rail) G.veil.copy(alpha = G.veil.alpha * 0.72f) else G.veil
    val rule = if (rail) Rule.Side else if (shape == RectangleShape) Rule.Foot else Rule.Round
    val edge = Modifier.ruled(rule, G.line.copy(alpha = if (rule == Rule.Round) 0.10f else 0.12f), shape)
    if (f == null) { Box(Modifier.matchParentSize().clip(shape).background(G.panel).then(edge)); return }
    var here by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.matchParentSize().clip(shape).background(G.ground)) {
        Box(Modifier.matchParentSize().onGloballyPositioned { here = it.positionInRoot() }
            .graphicsLayer { renderEffect = BlurEffect(22.dp.toPx(), 22.dp.toPx(), TileMode.Clamp); clip = true }
            .drawBehind { val by = shift(); translate(f.at.x - here.x + by.x, f.at.y - here.y + by.y) { drawLayer(f.page) } })
        Box(Modifier.matchParentSize().background(veil).then(edge))
    }
}

private fun Modifier.ruled(rule: Rule, line: Color, shape: Shape): Modifier = when (rule) {
    Rule.Round -> border(1.dp, line, shape)
    Rule.Foot -> drawBehind { val t = 1.dp.toPx(); drawRect(line, Offset(0f, size.height - t), Size(size.width, t)) }
    Rule.Side -> drawBehind { val t = 1.dp.toPx(); drawRect(line, Offset(size.width - t, 0f), Size(t, size.height)) }
}
