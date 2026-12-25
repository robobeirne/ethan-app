package app.aurora.touch.design

import androidx.compose.ui.graphics.lerp
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

/** A pillow for a card in the hand: soft corners that start far in and swell, without the long bows of the television's, which took the picture's own corners away. */
internal fun pillow(size: Size): Path = Path().apply {
    val w = size.width; val h = size.height; val c = size.minDimension * 0.34f; val t = c * 0.10f
    moveTo(c, 0f); lineTo(w - c, 0f); cubicTo(w - t, 0f, w, t, w, c); lineTo(w, h - c); cubicTo(w, h - t, w - t, h, w - c, h)
    lineTo(c, h); cubicTo(t, h, 0f, h - t, 0f, h - c); lineTo(0f, c); cubicTo(0f, t, t, 0f, c, 0f); close()
}

/** The outline a look cuts a child's cards to, as a shape to clip and ring with: the TV's own lines, but for Bedtime's [pillow]. */
data class CutShape(val cut: Cut, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(if (cut == Cut.Pillow) pillow(size) else PathParser().parsePathString(cut.path(size.width, size.height, corner * density.density)).toPath())
}

/**
 * The icing on a sweet, as wide as the sweet and no wider: a smooth band along its top edge that runs over it in drops, some short
 * and some long, none of them flat. [deep] is how far the longest one reaches. The sides and the foot stay bare: icing all the way
 * round was a box about every picture on the page. The corners are the picture's own, which it lies on.
 */
data class IcingShape(val deep: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val d = with(density) { deep.toPx() }.coerceAtMost(size.height / 3)
        val n = maxOf(2, (size.width / (d * 0.95f)).roundToInt())
        val w = size.width / n
        val p = Path()
        p.moveTo(0f, 0f); p.lineTo(size.width, 0f)
        for (i in n - 1 downTo 0) {
            val low = d * RUN[i % RUN.size]; val high = d * 0.38f
            val r = w * (i + 1); val l = w * i; val m = (l + r) / 2; val b = w * 0.30f
            // Between two drops the edge turns in a small round arch, under each it is a full curve.
            p.lineTo(r, high)
            p.cubicTo(r - w * 0.14f, high, m + b, high + (low - high) * 0.20f, m + b, high + (low - high) * 0.55f)
            p.cubicTo(m + b, low + (low - high) * 0.10f, m - b, low + (low - high) * 0.10f, m - b, high + (low - high) * 0.55f)
            p.cubicTo(m - b, high + (low - high) * 0.20f, l + w * 0.14f, high, l, high)
        }
        p.close()
        return Outline.Generic(p)
    }

    /** How long the drops are, one after the other. */
    private companion object { val RUN = floatArrayOf(0.72f, 1f, 0.62f, 0.86f, 0.70f, 0.94f, 0.60f) }
}

/** The cut of the look in use, for a picture. A sweet's own edge is its icing ([Iced]); the picture in it has plain round corners. */
@Composable
fun rememberCut(): Shape { val l = G.spec; return remember(l.cut, l.corner) { if (l.cut == Cut.Scallop) RoundedCornerShape((l.corner * 0.7f).dp) else CutShape(l.cut, l.corner.toFloat()) } }

/** Whether a child's cards lie on a plate of icing. */
val iced: Boolean @Composable get() = G.spec.cut == Cut.Scallop

/**
 * Cream icing run over the top edge of a picture in the Sweet Shop, with a soft shade under it and a light along its foot. It goes
 * into the picture's own box, over the picture, so it is as wide as that and leaves with it. Nothing is drawn in any other look.
 */
@Composable
fun BoxScope.Iced(deep: Dp) {
    if (!iced) return
    val shape = remember(deep) { IcingShape(deep) }
    val cream = Color(0xFFFFFBF4); val pink = lerp(cream, G.accent, 0.16f)
    Box(Modifier.matchParentSize().dropShadow(shape, Shadow(radius = 6.dp, color = Color(0xFF4A1230).copy(alpha = 0.34f), offset = DpOffset(0.dp, 2.dp)))
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to cream, 0.55f to cream, 1f to pink, startY = 0f, endY = with(androidx.compose.ui.platform.LocalDensity.current) { deep.toPx() }), shape))
}

/** A soft light round [shape], in [color]: one blur, strongest at the edge and gone after 32 dp, with no line anywhere. */
fun Modifier.glow(shape: Shape, color: Color, strength: Float = 1f): Modifier =
    dropShadow(shape, Shadow(radius = 32.dp, color = color.copy(alpha = 0.42f * strength)))

/** A thin line of light just inside [shape]: it holds the edge of a picture whose foot is as dark as the page. */
fun Modifier.rim(shape: Shape, color: Color, wide: Dp = 1.dp): Modifier = drawWithContent {
    drawContent()
    val line = shape.createOutline(size, layoutDirection, this)
    // Half of the stroke lies outside the shape, where the clip takes it away.
    drawOutline(line, color, style = Stroke(wide.toPx() * 2, join = StrokeJoin.Round))
}

/** A porthole's ring with ripples of light along it: short bright runs and long soft ones, fainter toward the foot. */
internal fun Modifier.rippled(shape: Shape): Modifier = drawWithContent {
    drawContent()
    val line = shape.createOutline(size, layoutDirection, this)
    val pale = Color(0xFFD6F6FF)
    // Round the ring from three o'clock: the foot comes first, the lit top after half way.
    val run = listOf(0f to 0.40f, 0.07f to 0.22f, 0.16f to 0.42f, 0.25f to 0.24f, 0.36f to 0.44f, 0.45f to 0.26f, 0.53f to 0.62f, 0.59f to 0.34f, 0.66f to 0.92f, 0.71f to 0.45f, 0.77f to 1f, 0.83f to 0.42f, 0.88f to 0.80f, 0.94f to 0.32f, 1f to 0.40f)
    drawOutline(line, androidx.compose.ui.graphics.Brush.sweepGradient(*run.map { (at, a) -> at to pale.copy(alpha = a) }.toTypedArray()), style = Stroke(2.dp.toPx() * 2, join = StrokeJoin.Round))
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
