package app.aurora.tv.ui.theme

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import app.aurora.silo.look.Scene
import app.aurora.silo.look.Scenery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The pictures of the looks, cut once to the page and then only copied: a page over one costs the same as one over a plain colour. The last one is kept. */
object SceneArt {
    private data class Key(val scene: Scene, val w: Int, val h: Int)
    @Volatile private var kept: Pair<Key, ImageBitmap>? = null

    /** The app's own files, set as the app starts. */
    @Volatile var files: AssetManager? = null

    fun ready(scene: Scene, size: IntSize): ImageBitmap? = kept?.takeIf { it.first == Key(scene, size.width, size.height) }?.second

    /** The picture of [scene], cut to fill a page of [size]. Null where it has none, or its file cannot be read. */
    suspend fun page(scene: Scene, size: IntSize): ImageBitmap? = ready(scene, size) ?: withContext(Dispatchers.Default) {
        cut(scene, size.width, size.height, "")?.also { kept = Key(scene, size.width, size.height) to it }
    }

    /** A look seen through a doorway of [w] by [h] px: the upright picture, from top to foot. */
    suspend fun door(scene: Scene, w: Int, h: Int): ImageBitmap? = withContext(Dispatchers.Default) { cut(scene, w, h, "_tall") }

    private val faces = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

    /** A drawn face that has been read before. */
    fun face(id: String): ImageBitmap? = faces[id]

    /** The drawn face [id], kept once it is read: there are twelve, and they stand on many pages. */
    suspend fun readFace(id: String): ImageBitmap? = faces[id] ?: withContext(Dispatchers.IO) {
        runCatching { files?.open("$id.webp")?.use { BitmapFactory.decodeStream(it) } }.getOrNull()?.asImageBitmap()?.also { faces[id] = it }
    }

    private fun cut(scene: Scene, w: Int, h: Int, kind: String): ImageBitmap? {
        val name = Scenery.picture(scene) ?: return null
        val whole = runCatching { files?.open("$name$kind.webp")?.use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return null
        val (x, y, cw, ch) = Scenery.crop(whole.width, whole.height, w, h).toList()
        val out = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(whole, Rect(x, y, x + cw, y + ch), Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        whole.recycle()
        return out.asImageBitmap()
    }
}

/**
 * The ground of a look that is a picture: its colour at once, the picture as soon as it is read. How clear it stands is the page's
 * to say ([Room.clear]): under rows of cards it steps back into the page's own colour, so words and posters come first.
 */
@Composable
internal fun SceneGround(look: Palette, modifier: Modifier, clear: Float = Room.clear()) {
    val scene = look.scene
    var size by remember { mutableStateOf(IntSize.Zero) }
    var art by remember(scene) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(scene, size) { if (size != IntSize.Zero) art = SceneArt.page(scene, size) }
    val back = animateFloatAsState(1f - clear, tween(Motion.ms(500)), label = "picture")
    val ground = look.ground
    Box(modifier.onSizeChanged { size = it; SceneArt.ready(scene, it)?.let { a -> art = a } }.graphicsLayer().drawBehind {
        drawRect(ground)
        val a = art ?: return@drawBehind
        drawImage(a, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()), filterQuality = FilterQuality.Medium)
        // On paper the wall is the page's own colour already.
        if (look.spec.light) { if (scene != Scene.Paper) drawRect(ground, alpha = 0.88f * back.value); return@drawBehind }
        // The menu's side and the foot, where the second row shows its heads.
        drawRect(Brush.horizontalGradient(0f to ground.copy(alpha = 0.72f), 0.34f to Color.Transparent))
        drawRect(Brush.verticalGradient(0.30f to Color.Transparent, 0.78f to ground.copy(alpha = 0.62f), 1f to ground.copy(alpha = 0.86f)))
        drawRect(ground, alpha = 0.84f * back.value)
    })
}
