package app.aurora.tv.ui.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Cut
import app.aurora.silo.look.Pose
import app.aurora.silo.look.Sway

/** The outline a look cuts a child's cards to, as a shape to clip and ring with. */
data class CutShape(val cut: Cut, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(PathParser().parsePathString(if (cut == Cut.Pillow) pillow(size.width, size.height) else cut.path(size.width, size.height, corner * density.density)).toPath())
}

/**
 * A plump pillow with square shoulders: sides which swell by a hair, and corners no rounder than a sixth of the short side.
 * A poster keeps its lettering low and wide, and there the card is as wide as it ever is.
 */
internal fun pillow(w: Float, h: Float): String {
    val short = minOf(w, h); val e = short * 0.02f; val r = short * 0.16f; val k = r * 0.38f
    return "M${e + r},$e Q${w / 2},${-e} ${w - e - r},$e C${w - e - k},$e ${w - e},${e + k} ${w - e},${e + r} Q${w + e},${h / 2} ${w - e},${h - e - r} C${w - e},${h - e - k} ${w - e - k},${h - e} ${w - e - r},${h - e} " +
        "Q${w / 2},${h + e} ${e + r},${h - e} C${e + k},${h - e} $e,${h - e - k} $e,${h - e - r} Q${-e},${h / 2} $e,${e + r} C$e,${e + k} ${e + k},$e ${e + r},$e Z"
}

/** A soft light round [shape], in [color], that falls to nothing with no edge anywhere: see [CutLight]. */
fun Modifier.glow(shape: Shape, color: Color): Modifier = drawWithCache {
    val reach = CutLight.REACH.toPx()
    val sheet = CutLight.sheet(shape, size, this, layoutDirection)
    val at = IntOffset(-reach.toInt(), -reach.toInt()); val whole = IntSize((size.width + 2 * reach).toInt(), (size.height + 2 * reach).toInt())
    onDrawBehind { drawImage(sheet, IntOffset.Zero, IntSize(sheet.width, sheet.height), at, whole, colorFilter = ColorFilter.tint(color), filterQuality = FilterQuality.Low) }
}

/** The light of a cut card, blurred once from the card's own outline, at half size since it has no detail. The last few are kept: a page shows two or three kinds of card. */
private object CutLight {
    val REACH = 24.dp
    private val made = object : LinkedHashMap<String, ImageBitmap>(4, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>) = size > 4 }

    fun sheet(shape: Shape, size: Size, density: Density, dir: LayoutDirection): ImageBitmap = made.getOrPut("$shape ${size.width.toInt()} ${size.height.toInt()} ${density.density}") {
        val reach = with(density) { REACH.toPx() }
        val b = Bitmap.createBitmap(((size.width + 2 * reach) / 2).toInt().coerceAtLeast(1), ((size.height + 2 * reach) / 2).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); c.scale(0.5f, 0.5f); c.translate(reach, reach)
        val line = Path().apply { addOutline(shape.createOutline(size, dir, density)) }.asAndroidPath()
        // A wide faint light and a close bright one: together they fall off as a lamp's does.
        for ((blur, a) in listOf(0.50f to 150, 0.20f to 160)) c.drawPath(line, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE; alpha = a; maskFilter = BlurMaskFilter(reach * blur, BlurMaskFilter.Blur.NORMAL) })
        b.asImageBitmap()
    }
}

/** The cut of the look in use. */
@Composable
fun rememberCut(): Shape { val l = Look.now.spec; return remember(l.cut, l.corner) { CutShape(l.cut, l.corner.toFloat()) } }

/** How many loops a card moves for before it rests: a page left alone draws nothing. The last of them dies away. */
private const val LOOPS = 4

/** Moves the card in focus the way its place moves: a bob, a swing, a breath. Still under reduced motion. */
@Composable
fun Modifier.sway(on: Boolean): Modifier {
    val kind = Look.now.spec.sway
    if (!on || kind == Sway.Still || Motion.reduced) return this
    var pose by remember(kind) { mutableStateOf(Pose()) }
    LaunchedEffect(kind) {
        val from = withInfiniteAnimationFrameNanos { it }
        var t = 0f
        while (t < LOOPS) { t = withInfiniteAnimationFrameNanos { (it - from) / 1_000_000f / Sway.LOOP }; pose = kind.fading(t, LOOPS) }
        pose = Pose()
    }
    // Read in the layer alone: a moving card is never laid out or drawn again.
    return graphicsLayer {
        val p = pose
        translationX = p.dx.dp.toPx(); translationY = p.dy.dp.toPx(); rotationZ = p.turn; scaleX = p.wide; scaleY = p.tall
        transformOrigin = TransformOrigin(0.5f, p.hang)
    }
}
