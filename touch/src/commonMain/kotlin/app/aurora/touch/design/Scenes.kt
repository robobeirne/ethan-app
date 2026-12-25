package app.aurora.touch.design

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.aurora.silo.look.Scene
import app.aurora.silo.look.Scenery
import kotlinx.coroutines.Dispatchers
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlinx.coroutines.withContext

/** The pictures of the looks, cut once to the page and then only copied: a page over one costs the same as one over a plain colour. The last few are kept, so turning the phone and back reads nothing. */
object SceneArt {
    private data class Key(val scene: Scene, val w: Int, val h: Int)
    private var kept: List<Pair<Key, ImageBitmap>> = emptyList()

    fun ready(scene: Scene, size: IntSize): ImageBitmap? = kept.firstOrNull { it.first == Key(scene, size.width, size.height) }?.second

    /** The picture of [scene] for a page of [size]: the upright one for a page that stands. Null where it has none, or its file cannot be read. */
    suspend fun page(scene: Scene, size: IntSize): ImageBitmap? = ready(scene, size) ?: withContext(Dispatchers.Default) { cut(scene, size) }?.also { kept = (listOf(Key(scene, size.width, size.height) to it) + kept).take(4) }

    /** The same for a small card, which is not kept. */
    suspend fun card(scene: Scene, size: IntSize): ImageBitmap? = withContext(Dispatchers.Default) { cut(scene, size) }

    private suspend fun cut(scene: Scene, size: IntSize): ImageBitmap? {
        val name = Scenery.picture(scene) ?: return null
        val whole = try { app.aurora.touch.res.Res.readBytes("files/looks/$name${if (size.height > size.width) "_tall" else ""}.webp").decodeToImageBitmap() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { return null }
        val (x, y, w, h) = Scenery.crop(whole.width, whole.height, size.width, size.height).toList()
        // Kept no larger than it was made: a page draws it as large as it stands.
        val fit = minOf(1f, w / size.width.toFloat())
        val out = ImageBitmap((size.width * fit).toInt().coerceAtLeast(1), (size.height * fit).toInt().coerceAtLeast(1))
        Canvas(out).drawImageRect(whole, IntOffset(x, y), IntSize(w, h), IntOffset.Zero, IntSize(out.width, out.height), androidx.compose.ui.graphics.Paint().apply { filterQuality = androidx.compose.ui.graphics.FilterQuality.High })
        return out
    }
}

/**
 * A look's ground that is a picture. It fills the window, under the clock and under the bar. At the top of a child's Home it is what the
 * page shows ([LocalStage]). Anywhere else it is as clear as [clear] says: whole on the pages before the app opens, less behind words,
 * and least under rows of cards, where it steps back into the page's own colour, so words and posters come first.
 */
@Composable
internal fun PictureGround(look: Palette, modifier: Modifier, clear: Float) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(look.scene) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(look.scene, size) { if (size.width > 0 && size.height > 0) art = SceneArt.page(look.scene, size) }
    val stage = LocalStage.current
    Box(modifier.onSizeChanged { size = it; SceneArt.ready(look.scene, it)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        drawRect(look.ground)
        val a = art ?: return@drawBehind
        val open = stage?.clear?.invoke()?.coerceIn(0f, 1f) ?: clear
        drawImage(a, dstSize = IntSize(this.size.width.toInt() + 1, this.size.height.toInt() + 1), filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium)
        if (look.spec.light) { if (look.scene != Scene.Paper) drawRect(look.ground, alpha = 0.84f * (1f - open)); return@drawBehind }
        drawRect(Brush.verticalGradient(0f to look.ground.copy(alpha = 0.42f), 0.12f to Color.Transparent, 0.40f to Color.Transparent, 0.80f to look.ground.copy(alpha = 0.66f), 1f to look.ground.copy(alpha = 0.90f)))
        drawRect(look.ground, alpha = 0.66f * (1f - open))
    })
}

/** How clear the picture behind a child's Home stands: 1 with the page at its top, 0 among its rows. */
class Stage(val clear: () -> Float)
internal val LocalStage = androidx.compose.runtime.staticCompositionLocalOf<Stage?> { null }

/** Whether the look's ground is a picture, which a child's Home leaves open at its top. */
val pictured: Boolean @Composable get() = Scenery.picture(G.scene) != null

/** The last of the day through a window: what a look for bright rooms leaves on a film's own page once its lights are down. */
@Composable
internal fun EveningLight(look: Palette, modifier: Modifier) = androidx.compose.foundation.Canvas(modifier) {
    drawRect(look.ground)
    val w = size.width; val h = size.height
    // One lamp, low at the right: wide, soft and without an edge, so it never runs behind the words as a stripe.
    val r = maxOf(w, h) * 0.72f; val at = Offset(w * 1.04f, h * 0.46f)
    drawCircle(Brush.radialGradient(0f to look.halo.copy(alpha = 0.26f), 0.35f to look.halo.copy(alpha = 0.13f), 0.7f to look.halo.copy(alpha = 0.035f), 1f to look.halo.copy(alpha = 0f), center = at, radius = r), r, at)
}

/** A look's picture in small, filling a card [wide] dp wide and [ratio] times as wide as high. */
@Composable
fun LookPicture(p: Palette, wide: Float, ratio: Float, modifier: Modifier) {
    val density = LocalDensity.current.density
    val art by produceState<ImageBitmap?>(null, p.id, wide, ratio) { value = SceneArt.card(p.scene, IntSize((wide * density).toInt().coerceAtLeast(1), (wide / ratio * density).toInt().coerceAtLeast(1))) }
    Box(modifier.drawBehind {
        drawRect(p.ground)
        art?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
    })
}

/**
 * The shadow of a venetian blind in the far top corner of a picture: the Noir look's own light. Five wide slats, soft on both
 * sides, no darker than a sixth, which thin out towards the middle and leave [subject] alone.
 */
@Composable
internal fun BoxScope.BlindShadow(subject: (Size) -> Offset?) = androidx.compose.foundation.Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }) {
    val reach = minOf(size.width, size.height) * 0.86f; val slat = reach * 0.15f
    // One gradient square across the slats, over and over: each comes and goes without an edge.
    val lean = 0.14f; val along = kotlin.math.sqrt(1f + lean * lean); val from = Offset(size.width, 0f)
    val to = from + Offset(lean / along * slat, slat / along)
    val shade = Color.Black
    drawRect(Brush.linearGradient(0f to shade.copy(alpha = 0f), 0.22f to shade.copy(alpha = 0.10f), 0.40f to shade.copy(alpha = 0.17f), 0.52f to shade.copy(alpha = 0.17f), 0.70f to shade.copy(alpha = 0.10f), 0.92f to shade.copy(alpha = 0f), 1f to shade.copy(alpha = 0f), start = from, end = to, tileMode = androidx.compose.ui.graphics.TileMode.Repeated))
    val keep = androidx.compose.ui.graphics.BlendMode.DstIn
    drawRect(Brush.radialGradient(0f to shade, 0.45f to shade.copy(alpha = 0.85f), 1f to Color.Transparent, center = Offset(size.width * 1.02f, -size.height * 0.02f), radius = reach), blendMode = keep)
    subject(size)?.let { s -> val r = reach * 0.42f; drawCircle(Brush.radialGradient(0f to shade, 0.55f to shade.copy(alpha = 0.9f), 1f to Color.Transparent, center = s, radius = r), r, s, blendMode = androidx.compose.ui.graphics.BlendMode.DstOut) }
}
