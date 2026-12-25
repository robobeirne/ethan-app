package app.aurora.tv.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import app.aurora.silo.look.Mark
import app.aurora.silo.look.Scene
import app.aurora.silo.look.Scenery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The painted scene of a look, drawn once into a picture and then only copied: a page over it costs
 * the same as one over a plain colour. One picture is kept, the last one drawn.
 */
object SceneArt {
    private data class Key(val scene: Scene, val w: Int, val h: Int)
    @Volatile private var kept: Pair<Key, ImageBitmap>? = null

    fun ready(scene: Scene, size: IntSize): ImageBitmap? = kept?.takeIf { it.first == Key(scene, size.width, size.height) }?.second

    suspend fun paint(scene: Scene, size: IntSize, density: Float): ImageBitmap = ready(scene, size) ?: withContext(Dispatchers.Default) {
        val art = ImageBitmap(size.width, size.height)
        val full = Size(size.width.toFloat(), size.height.toFloat())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(art), full) { marks(Scenery.of(scene, full.width / density, full.height / density)) }
        art.also { kept = Key(scene, size.width, size.height) to it }
    }

    /**
     * A look seen through a doorway of [wide] by [tall] dp: the right-hand strip of its whole 960 x 540
     * page, from top to foot, where a scene keeps what it has to show.
     */
    suspend fun door(scene: Scene, wide: Float, tall: Float, density: Float): ImageBitmap = withContext(Dispatchers.Default) {
        val d = density * tall / 540f
        val art = ImageBitmap((wide * density).toInt().coerceAtLeast(1), (tall * density).toInt().coerceAtLeast(1))
        val canvas = Canvas(art).apply { translate(art.width - 960f * d, 0f) }
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, canvas, Size(960f * d, 540f * d)) { marks(Scenery.of(scene, 960f, 540f)) }
        art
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
internal fun SceneGround(scene: Scene, modifier: Modifier) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(scene) { mutableStateOf<ImageBitmap?>(null) }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    LaunchedEffect(scene, size) { if (size != IntSize.Zero) art = SceneArt.paint(scene, size, density) }
    val ground = G.ground
    Box(modifier.onSizeChanged { size = it; SceneArt.ready(scene, it)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        val a = art
        if (a == null || a.width < this.size.width) drawRect(ground)
        if (a != null) drawImage(a)
    })
}
