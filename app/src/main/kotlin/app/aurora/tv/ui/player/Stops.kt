package app.aurora.tv.ui.player

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.aurora.silo.Chapter
import app.aurora.silo.Trickplay
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** The places the strip under the picture offers: a file's own chapters, else even steps through it. */
internal class Stops(val list: List<Chapter>, val even: Boolean) {
    val any get() = list.size > 1

    companion object {
        /** Under this, the time bar gets you anywhere in a few presses. */
        const val SHORT = 10 * 60.0
        private const val MOST = 25
        private val STEPS = listOf(60.0, 120.0, 300.0, 600.0)

        fun of(chapters: List<Chapter>, duration: Double): Stops {
            if (chapters.size > 1) return Stops(chapters, false)
            if (duration < SHORT) return Stops(emptyList(), true)
            val step = STEPS.firstOrNull { duration / it <= MOST } ?: STEPS.last()
            val n = ceil(duration / step).toInt()
            return Stops(List(n) { i -> Chapter(i, "", i * step, minOf((i + 1) * step, duration)) }, true)
        }
    }
}

/**
 * Single pictures out of the trickplay sheets, for a row of them. A sheet holds a hundred tiles and
 * takes over 20 MB in memory, so one sheet is open at a time and only the tile cut from it is kept.
 */
internal class TilePictures(private val context: Context, private val trick: Trickplay, private val url: (String) -> String?) {
    private val one = Mutex()
    private var open: Pair<Int, Bitmap>? = null
    private val cut = HashMap<Long, ImageBitmap>()

    suspend fun at(seconds: Double): ImageBitmap? = one.withLock {
        val ms = (seconds * 1000).toLong()
        cut[ms]?.let { return it }
        val (sheet, column, row) = trick.locate(ms) ?: return null
        val whole = open?.takeIf { it.first == sheet.index }?.second ?: run {
            open = null
            val r = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url(sheet.url) ?: return null)
                .memoryCachePolicy(coil3.request.CachePolicy.DISABLED).size(coil3.size.Size.ORIGINAL).allowHardware(false).build())
            ((r as? SuccessResult)?.image?.toBitmap() ?: return null).also { open = sheet.index to it }
        }
        val x = column * trick.width
        val y = row * trick.height
        if (x + trick.width > whole.width || y + trick.height > whole.height) return null
        withContext(Dispatchers.Default) { Bitmap.createBitmap(whole, x, y, trick.width, trick.height).asImageBitmap() }.also { cut[ms] = it }
    }
}
