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
import androidx.compose.ui.graphics.asImageBitmap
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
import app.aurora.silo.look.Rooms
import app.aurora.silo.look.Scene
import app.aurora.silo.look.Scenery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The painted scene of a look, drawn once into a picture and then only copied: a page over it costs
 * the same as one over a plain colour. One picture is kept, the last one drawn.
 */
object SceneArt {
    private data class Key(val scene: Scene, val late: Boolean, val w: Int, val h: Int)
    @Volatile private var kept: Pair<Key, ImageBitmap>? = null

    fun ready(scene: Scene, late: Boolean, size: IntSize): ImageBitmap? = kept?.takeIf { it.first == Key(scene, late, size.width, size.height) }?.second

    /** The app's own files, set as the app starts. */
    @Volatile var files: android.content.res.AssetManager? = null

    /** A scene that is a picture, cut to fill [w] by [h] px. [upright] takes the tall one. Null where the scene is a drawing, or its file cannot be read. */
    private fun picture(scene: Scene, w: Int, h: Int, upright: Boolean = false): ImageBitmap? {
        val name = Scenery.picture(scene) ?: return null
        val whole = runCatching { files?.open("$name${if (upright) "_tall" else ""}.webp")?.use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull() ?: return null
        val (x, y, cw, ch) = Scenery.crop(whole.width, whole.height, w, h).toList()
        val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).drawBitmap(whole, android.graphics.Rect(x, y, x + cw, y + ch), android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG))
        whole.recycle()
        return out.asImageBitmap()
    }

    suspend fun paint(scene: Scene, late: Boolean, size: IntSize): ImageBitmap = ready(scene, late, size) ?: withContext(Dispatchers.Default) {
        picture(scene, size.width, size.height)?.let { kept = Key(scene, late, size.width, size.height) to it; return@withContext it }
        val art = ImageBitmap(size.width, size.height)
        // The page is painted for 960 dp of width, whatever the screen: a larger set shows the same picture, larger.
        val fit = size.width / Rooms.W
        CanvasDrawScope().draw(Density(fit), LayoutDirection.Ltr, Canvas(art), Size(size.width.toFloat(), Rooms.H * fit)) { marks(Rooms.ground(scene, late)) }
        art.also { kept = Key(scene, late, size.width, size.height) to it }
    }

    /** The layers of the look in use, the newest used last. Eight are the most any one look shows. */
    private val layers = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>) = size > 8 }

    fun layer(key: String): ImageBitmap? = synchronized(layers) { layers[key] }

    /** One [Rooms.Sheet] as a picture, sharp at [density]. Where [fade] says so it comes up out of nothing between two heights of the page. */
    suspend fun paint(key: String, density: Float, fade: Pair<Float, Float>? = null, side: Pair<Float, Float>? = null, make: () -> Rooms.Sheet): ImageBitmap = layer(key) ?: withContext(Dispatchers.Default) {
        val sheet = make()
        val art = ImageBitmap((sheet.wide * density).toInt(), (sheet.high * density).toInt())
        val canvas = Canvas(art); canvas.save(); canvas.translate(-sheet.left * density, -sheet.top * density)
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, canvas, Size(Rooms.W * density, Rooms.H * density)) {
            marks(sheet.marks)
            // From the left it comes up out of nothing too, between two places across the page.
            if (side != null) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.3f to Color.Black.copy(alpha = 0.16f), 0.7f to Color.Black.copy(alpha = 0.76f), 1f to Color.Black, startX = side.first * density, endX = side.second * density), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            if (fade != null) drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.18f), 0.7f to Color.Black.copy(alpha = 0.72f), 1f to Color.Black.copy(alpha = 0.96f), startY = fade.first * density, endY = fade.second * density), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }
        canvas.restore()
        art.also { synchronized(layers) { layers[key] = it } }
    }

    /**
     * A look seen through a doorway of [wide] by [tall] dp: the right-hand strip of its whole 960 x 540
     * page, from top to foot, where a scene keeps what it has to show.
     */
    suspend fun door(scene: Scene, wide: Float, tall: Float, density: Float): ImageBitmap = withContext(Dispatchers.Default) {
        picture(scene, (wide * density).toInt().coerceAtLeast(1), (tall * density).toInt().coerceAtLeast(1), upright = true)?.let { return@withContext it }
        val d = density * tall / 540f
        val art = ImageBitmap((wide * density).toInt().coerceAtLeast(1), (tall * density).toInt().coerceAtLeast(1))
        // A child's place keeps its friends at the ceiling and on the floor. Each end is drawn larger, and the middle, where nothing stands, is left out.
        if (scene in Places) {
            val near = density * 0.78f * tall / 304f
            val marks = Scenery.of(scene, 960f, 540f)
            val page = Size(960f * near, 540f * near); val high = art.height.toFloat()
            fun end(floor: Boolean) {
                val canvas = Canvas(art)
                canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, art.width.toFloat(), high), androidx.compose.ui.graphics.Paint())
                canvas.save(); canvas.translate(art.width - page.width + if (floor || scene != Scene.Space) 0f else -8f * near, if (floor) high - page.height else 0f)
                CanvasDrawScope().draw(Density(near), LayoutDirection.Ltr, canvas, page) { marks(marks) }
                canvas.restore()
                if (floor) CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, canvas, Size(art.width.toFloat(), high)) {
                    drawRect(Brush.verticalGradient(0.42f to Color.Transparent, 0.62f to Color.Black, startY = 0f, endY = high), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }
                canvas.restore()
            }
            end(false); end(true)
            return@withContext art
        }
        val canvas = Canvas(art).apply { translate(art.width - 960f * d, 0f) }
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, canvas, Size(960f * d, 540f * d)) { marks(Scenery.of(scene, 960f, 540f)) }
        art
    }
}

private val Places = setOf(Scene.Night, Scene.Sea, Scene.Space, Scene.Jungle, Scene.Sweets)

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
    val late = remember { Room.late() }
    var art by remember(scene) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(scene, size) { if (size != IntSize.Zero) art = SceneArt.paint(scene, late, size) }
    val ground = G.ground
    if (Scenery.picture(scene) != null) { Picture(art, ground, modifier.onSizeChanged { size = it; SceneArt.ready(scene, late, it)?.let { a -> art = a } }); return }
    Box(modifier.onSizeChanged { size = it; SceneArt.ready(scene, late, it)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        val a = art
        if (a == null || a.width < this.size.width) drawRect(ground)
        if (a != null) drawImage(a)
    })
    if (scene == Scene.Velvet) Box(modifier) { Room.Hung() }
    if (scene == Scene.Horizon) Box(modifier) { Room.Sunset() }
    if (scene == Scene.Sea) Box(modifier) { Room.Shoal() }
    // What hangs beside the page's name stands on the ground, under everything else.
    if (Room.friends(scene)) Box(modifier) { Room.Foot(scene); Room.Sign(scene, late) }
}

/**
 * A place that is a picture. It fills the page at the top of a child's Home, where it is what the page shows. Under rows of cards,
 * a list or a form it steps back into the page's own colour, so words and posters come first.
 */
@Composable
private fun Picture(art: ImageBitmap?, ground: Color, modifier: Modifier) {
    val back = androidx.compose.animation.core.animateFloatAsState(if (Room.large) 0f else 1f, androidx.compose.animation.core.tween(Motion.ms(500)), label = "picture")
    val light = Look.now.spec.light
    Box(modifier.graphicsLayer().drawBehind {
        drawRect(ground)
        if (art == null) return@drawBehind
        drawImage(art, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        // On paper the wall is the page's own colour already.
        if (light) return@drawBehind
        // The menu's side and the foot, where the second row shows its heads.
        drawRect(Brush.horizontalGradient(0f to ground.copy(alpha = 0.72f), 0.34f to Color.Transparent))
        drawRect(Brush.verticalGradient(0.30f to Color.Transparent, 0.78f to ground.copy(alpha = 0.62f), 1f to ground.copy(alpha = 0.86f)))
        drawRect(ground, alpha = 0.64f * back.value)
    })
}
