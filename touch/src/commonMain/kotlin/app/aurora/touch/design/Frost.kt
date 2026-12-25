package app.aurora.touch.design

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

/** A bar's own ground: the page behind it, blurred, under a thin veil of the look's colour. Frosted glass where the device can, a panel elsewhere. */
@Composable
fun BoxScope.Frosted(f: Frost?, shape: Shape, rail: Boolean = false) {
    // The rail is a pane of glass and no slab: more of the page shines through, and it has one soft edge.
    val veil = if (rail) G.veil.copy(alpha = G.veil.alpha * 0.72f) else G.veil
    if (f == null) { Box(Modifier.matchParentSize().clip(shape).background(G.panel).border(1.dp, G.line.copy(alpha = 0.08f), shape)); return }
    var here by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.matchParentSize().clip(shape).background(G.ground)) {
        Box(Modifier.matchParentSize().onGloballyPositioned { here = it.positionInRoot() }
            .graphicsLayer { renderEffect = BlurEffect(22.dp.toPx(), 22.dp.toPx(), TileMode.Clamp); clip = true }
            .drawBehind { translate(f.at.x - here.x, f.at.y - here.y) { drawLayer(f.page) } })
        val line = G.line.copy(alpha = 0.07f)
        if (rail) Box(Modifier.matchParentSize().background(veil).drawBehind { drawRect(line, Offset(size.width - 1.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height)) })
        else Box(Modifier.matchParentSize().background(veil).border(1.dp, G.line.copy(alpha = 0.10f), shape))
    }
}
