package app.aurora.phone

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.Window
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import app.aurora.silo.Item
import app.aurora.touch.Art
import app.aurora.touch.FilmPicture
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * From the page to the film and back. The page's picture grows until it is the film's, stands there
 * as the curtain until the first frame is in, and on the way out the film shrinks back to the place
 * it came from. The player's window lies over the page's, so it carries a still of the page to grow from.
 */
class FilmStage(page: Bitmap?, val wide: Int, val high: Int, val from: Rect?) {
    /** The still of the page. It may come a few frames after the film has begun to grow: nobody waits for it. */
    var page: Bitmap? by androidx.compose.runtime.mutableStateOf(page)

    /** The page and the player are the same shape, so a place on the one is a place on the other. */
    fun fits(w: Int, h: Int) = from != null && w == wide && h == high

    /**
     * Where the film goes in a player of [w] by [h] when the device has been turned since: the page will be set anew there, so its
     * still is of no use, but its picture stands in the same part of it. As much of the width and of the height, about the same
     * middle, in the film's own shape. Null for a page that was never seen, and for a window that was only resized.
     */
    fun turned(w: Int, h: Int): Rect? {
        val r = from?.takeIf { w == high && h == wide && w != h } ?: return null
        val x = r.center.x / wide * w; val y = r.center.y / high * h
        val across = minOf(r.width / wide * w, r.height / high * h * 16f / 9f).coerceAtLeast(w * 0.2f)
        val tall = across * 9f / 16f
        val left = (x - across / 2f).coerceIn(0f, w - across); val top = (y - tall / 2f).coerceIn(0f, maxOf(0f, h - tall))
        return Rect(left, top, left + across, top + tall)
    }

    companion object {
        private var next: FilmStage? = null
        fun take(): FilmStage? = next.also { next = null }

        /** Runs [go] at once with the address of the picture the film grows from. The still of [a]'s window, asked for in the same moment, joins when it is there. */
        fun set(a: Activity, item: Item, go: (String?) -> Unit) {
            val v = a.window.decorView
            val spot = FilmPicture.of(item)
            val at = spot?.at ?: app.aurora.touch.design.Lift.take()?.rect()
            val url = spot?.url
            // What of the picture is scrolled out of sight does not count: the film grows out of what is seen.
            val seen = at?.intersect(Rect(0f, 0f, v.width.toFloat(), v.height.toFloat()))?.takeIf { it.width > 8f && it.height > 8f }
            val stage = FilmStage(null, v.width, v.height, seen)
            next = stage
            still(a.window, v.width, v.height) { b -> stage.page = b }
            go(url)
        }

        private const val LONGEST = 1600
        private const val WAIT_MS = 160L

        private fun still(w: Window, wide: Int, high: Int, done: (Bitmap?) -> Unit) = copy(wide, high, done) { b, l, h -> PixelCopy.request(w, b, l, h) }
        /** The frame of the film on screen now. */
        fun frame(s: SurfaceView, done: (Bitmap?) -> Unit) = copy(s.width, s.height, done) { b, l, h -> PixelCopy.request(s, b, l, h) }

        /** The film's light alone: its frame in a few hundred dots, each already the middle of its neighbours. */
        fun light(s: SurfaceView, done: (Bitmap?) -> Unit) = copy(s.width, s.height, { b -> done(b?.let { Bitmap.createScaledBitmap(it, maxOf(2, it.width / 6), maxOf(2, it.height / 6), true) }) }, 96) { b, l, h -> PixelCopy.request(s, b, l, h) }

        private fun copy(wide: Int, high: Int, done: (Bitmap?) -> Unit, longest: Int = LONGEST, ask: (Bitmap, PixelCopy.OnPixelCopyFinishedListener, Handler) -> Unit) {
            val hand = Handler(Looper.getMainLooper())
            var told = false
            fun tell(b: Bitmap?) { if (!told) { told = true; done(b) } }
            if (wide <= 0 || high <= 0) return tell(null)
            val k = minOf(1f, longest / maxOf(wide, high).toFloat())
            try {
                val b = Bitmap.createBitmap((wide * k).roundToInt(), (high * k).roundToInt(), Bitmap.Config.ARGB_8888)
                ask(b, { r -> tell(b.takeIf { r == PixelCopy.SUCCESS }) }, hand)
                hand.postDelayed({ tell(null) }, WAIT_MS)
            } catch (_: Exception) { tell(null) } catch (_: OutOfMemoryError) { tell(null) }
        }
    }
}

/** Puts a layer at a place on the screen, whatever its parent offers. */
private fun Modifier.at(r: () -> Rect): Modifier = layout { m, c ->
    val b = r()
    val p = m.measure(Constraints.fixed(b.width.roundToInt().coerceAtLeast(1), b.height.roundToInt().coerceAtLeast(1)))
    layout(c.maxWidth, c.maxHeight) { p.place(b.left.roundToInt(), b.top.roundToInt()) }
}

/**
 * [open] runs from 0, the page, to 1, the film's place. [film] is that place. [frame] is the film's
 * last picture, on the way out; until the first one the artwork stands there. [veil] fades the lot
 * once the film shows through. [toward]: where a film goes that has no page to lie on again, for the device has been turned: it
 * shrinks to there on black and is gone by then.
 */
@Composable
internal fun FilmCurtain(stage: FilmStage?, grows: Boolean, art: String?, frame: Bitmap?, film: Rect, open: () -> Float, veil: () -> Float, toward: Rect? = null) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil() }) {
        val page = stage?.page
        // A still that comes while the film is already on its way waits until the black covers all: a page that jumped in behind it would be a flash.
        var joined by androidx.compose.runtime.remember(stage) { androidx.compose.runtime.mutableStateOf(page != null) }
        androidx.compose.runtime.LaunchedEffect(page) { if (page != null && !joined) { androidx.compose.runtime.snapshotFlow { open() }.first { it < 0.05f || it > 0.8f }; joined = true } }
        if (grows && joined && page != null) Image(page.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (grows) (open() * 1.25f).coerceIn(0f, 1f) else 1f }.background(Color.Black))
        val from = stage?.from
        Box(
            Modifier.at { val back = if (grows) from else toward; if (back != null) lerp(back, film, open().coerceIn(0f, 1.02f)) else film }.clipToBounds()
                // It leaves the page out of the page's own picture: the still hands over to it in the first steps.
                .graphicsLayer { val o = open().coerceIn(0f, 1f); if (grows) alpha = if (!joined) 1f else (o * 6f).coerceIn(0f, 1f) else if (toward != null) alpha = (o * 2.4f).coerceIn(0f, 1f) else { alpha = o; val s = 1.06f - 0.06f * o; scaleX = s; scaleY = s } },
        ) {
            if (frame != null) Image(frame.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else if (art != null) Art(art, "", Modifier.fillMaxSize(), placeholder = Color.Black, onSeen = { s -> s.mood?.let(app.aurora.touch.design.Aura::take) })
        }
    }
}
