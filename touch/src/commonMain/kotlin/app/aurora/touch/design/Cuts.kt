package app.aurora.touch.design

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Cut
import app.aurora.silo.look.Pose
import app.aurora.silo.look.Sway

/** The outline a look cuts a child's cards to, as a shape to clip and ring with: the TV's own lines. */
data class CutShape(val cut: Cut, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(PathParser().parsePathString(cut.path(size.width, size.height, corner * density.density)).toPath())
}

/** The cut of the look in use. */
@Composable
fun rememberCut(): Shape { val l = G.spec; return remember(l.cut, l.corner) { CutShape(l.cut, l.corner.toFloat()) } }

/** A soft light round [shape], in [color]: four wide strokes, each fainter, and no blur to pay for. */
fun Modifier.glow(shape: Shape, color: Color, strength: Float = 1f): Modifier = drawBehind {
    val line = shape.createOutline(size, layoutDirection, this)
    for ((w, a) in listOf(24f to 0.05f, 16f to 0.09f, 10f to 0.16f, 5f to 0.34f)) drawOutline(line, color, alpha = a * strength, style = Stroke(w.dp.toPx(), join = StrokeJoin.Round))
}

/** How many loops a card moves for before it rests: a page left alone draws nothing. */
private const val LOOPS = 4

/** Moves a child's card the way its place moves: a bob, a swing, a breath. The big card does when its page arrives, the others under a finger. Still under reduced motion. */
@Composable
fun Modifier.sway(on: Boolean): Modifier {
    val kind = G.spec.sway
    if (!on || kind == Sway.Still || LocalStill.current) return this
    var pose by remember(kind) { mutableStateOf(Pose()) }
    LaunchedEffect(kind) {
        val from = withInfiniteAnimationFrameNanos { it }
        var t = 0f
        while (t < LOOPS) { t = withInfiniteAnimationFrameNanos { (it - from) / 1_000_000f / Sway.LOOP }; pose = kind.at(t % 1f) }
        pose = Pose()
    }
    // Read in the layer alone: a moving card is never laid out or drawn again.
    return graphicsLayer {
        val p = pose
        translationX = p.dx.dp.toPx(); translationY = p.dy.dp.toPx(); rotationZ = p.turn; scaleX = p.wide; scaleY = p.tall
        transformOrigin = TransformOrigin(0.5f, p.hang)
    }
}
