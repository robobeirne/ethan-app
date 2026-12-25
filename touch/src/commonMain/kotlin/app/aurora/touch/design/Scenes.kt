package app.aurora.touch.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Mark
import app.aurora.silo.look.Scene
import app.aurora.silo.look.Scenery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The painted scene of a look, drawn once into a picture and then only copied: a page over it costs
 * the same as one over a plain colour. The last two are kept, so turning the phone and back paints nothing.
 */
object SceneArt {
    private data class Key(val scene: Scene, val w: Int, val h: Int)
    private var kept: List<Pair<Key, ImageBitmap>> = emptyList()

    fun ready(scene: Scene, size: IntSize): ImageBitmap? = kept.firstOrNull { it.first == Key(scene, size.width, size.height) }?.second

    suspend fun paint(scene: Scene, size: IntSize, density: Float): ImageBitmap = ready(scene, size)
        ?: withContext(Dispatchers.Default) { draw(scene, size, density) }.also { kept = (listOf(Key(scene, size.width, size.height) to it) + kept).take(2) }

    /** A whole page of [w] x [h] dp in small, [wide] dp wide: the picture on a card of the chooser. */
    suspend fun small(scene: Scene, wide: Float, density: Float, w: Float = 640f, h: Float = 420f): ImageBitmap = withContext(Dispatchers.Default) {
        val d = density * wide / w
        draw(scene, IntSize((w * d).toInt().coerceAtLeast(1), (h * d).toInt().coerceAtLeast(1)), d)
    }

    private fun draw(scene: Scene, size: IntSize, density: Float): ImageBitmap {
        val art = ImageBitmap(size.width, size.height)
        val full = Size(size.width.toFloat(), size.height.toFloat())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(art), full) { marks(Scenery.of(scene, full.width / density, full.height / density)) }
        return art
    }
}

/** Draws [marks], whose numbers are in dp. */
fun DrawScope.marks(marks: List<Mark>) = scale(density, density, Offset.Zero) {
    val page = Size(size.width / density, size.height / density)
    for (m in marks) when (m) {
        is Mark.Run -> {
            val brush = Brush.linearGradient(*m.stops.map { it.first to Color(it.second) }.toTypedArray(), start = Offset(m.x0, m.y0), end = Offset(m.x1, m.y1))
            val p = m.path
            if (p == null) drawRect(brush, size = page) else drawPath(PathParser().parsePathString(p).toPath(), brush)
        }
        is Mark.Glow -> drawCircle(Brush.radialGradient(listOf(Color(m.color), Color(m.color).copy(alpha = 0f)), Offset(m.x, m.y), m.r), m.r, Offset(m.x, m.y))
        is Mark.Dot -> drawCircle(Color(m.color), m.r, Offset(m.x, m.y))
        is Mark.Shape -> PathParser().parsePathString(m.path).toPath().let { p ->
            if (m.stroke > 0f) drawPath(p, Color(m.color), style = Stroke(m.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(p, Color(m.color))
        }
    }
}

/** The ground of a look that paints a scene: its colour at once, the scene as soon as it is drawn. */
@Composable
internal fun SceneGround(look: Palette, modifier: Modifier, low: Dp = 0.dp) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(look.scene) { mutableStateOf<ImageBitmap?>(null) }
    val density = LocalDensity.current.density
    // [low] hangs the scene that much lower, so what flies at its top clears the page's own buttons.
    val drop = with(LocalDensity.current) { low.roundToPx() }
    LaunchedEffect(look.scene, size) { if (size.width > 0 && size.height > 0) art = SceneArt.paint(look.scene, size, density) }
    Box(modifier.onSizeChanged { full -> val it = IntSize(full.width, (full.height - drop).coerceAtLeast(1)); size = it; SceneArt.ready(look.scene, it)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        val a = art
        if (a == null || a.width < this.size.width || a.height + drop < this.size.height) drawRect(look.ground)
        if (a != null) {
            // The strip above is the scene's own top line, drawn long.
            if (drop > 0) drawImage(a, IntOffset.Zero, IntSize(a.width, 1), IntOffset.Zero, IntSize(a.width, drop))
            drawImage(a, topLeft = Offset(0f, drop.toFloat()))
        }
    })
}

/** The sweet shop's awning hangs far down on a tablet: a page's own head starts under it. */
@Composable
internal fun awning(): Dp = if (G.scene != Scene.Sweets) 0.dp else with(LocalDensity.current) {
    val w = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    if (minOf(w.width, w.height).toDp() >= 600.dp) 32.dp else 0.dp
}

/** A look's scene in small, filling a card [wide] dp wide and [ratio] times as wide as high. */
@Composable
fun LookPicture(p: Palette, wide: Float, ratio: Float, modifier: Modifier) {
    val density = LocalDensity.current.density
    val art by produceState<ImageBitmap?>(null, p.id) { if (p.scene != Scene.Plain && p.scene != Scene.Aurora) value = SceneArt.small(p.scene, wide, density, 400f, 400f / ratio) }
    Box(modifier.drawBehind {
        drawRect(p.ground)
        art?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
    }) { if (p.scene == Scene.Aurora) Sky(Modifier.fillMaxSize(), look = p, strength = 1.3f) }
}

/** The shadow of a venetian blind across the bright side of a picture: the Noir look's own light. */
@Composable
fun BlindShadow(modifier: Modifier = Modifier) = androidx.compose.foundation.Canvas(modifier.fillMaxSize()) {
    val slat = 18.dp.toPx(); val thick = slat * 0.42f; val from = size.width * 0.18f; val rise = size.width * 0.12f
    val ink = Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color(0x4D000000), 1f to Color(0x73000000), startX = from, endX = size.width)
    val p = Path()
    var y = -rise
    while (y < size.height * 0.62f) { p.moveTo(from, y + rise); p.lineTo(size.width, y); p.lineTo(size.width, y + thick); p.lineTo(from, y + rise + thick); p.close(); y += slat }
    clipRect { drawPath(p, ink) }
}
