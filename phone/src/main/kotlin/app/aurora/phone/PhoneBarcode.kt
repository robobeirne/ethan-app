package app.aurora.phone

import android.content.Context
import android.graphics.Bitmap
import app.aurora.silo.Trickplay
import app.aurora.silo.titles.Barcode
import app.aurora.silo.titles.BarcodeMaker
import app.aurora.silo.titles.SheetPixels
import app.aurora.silo.titles.TitleData
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A film's barcode, made on this device from its seek pictures: one sheet at a time, each read about eight times
 * smaller than its file, off the main thread. A whole sheet is never unpacked.
 */
internal object PhoneBarcode {
    /** How long a film plays before its barcode is made: the start of a film is busy enough. */
    @androidx.annotation.VisibleForTesting var waitMs = 30_000L
    /** The rest between two sheets, so the film's own stream is never short of the line. */
    @androidx.annotation.VisibleForTesting var betweenMs = 1_500L
    /** The largest sheet read so far, in bytes of memory, picture and numbers together: the cost test reads it. */
    @androidx.annotation.VisibleForTesting @Volatile var heaviest = 0L

    /** One sheet through the loader that shows the seek pictures: signed for the server, and kept on disk for them. */
    suspend fun sheet(context: Context, address: Any, wide: Int, high: Int, by: Int): SheetPixels? {
        val w = (wide / by).coerceAtLeast(1); val h = (high / by).coerceAtLeast(1)
        val r = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(address).memoryCachePolicy(CachePolicy.DISABLED).size(w, h).allowHardware(false).build())
        var bmp = (r as? SuccessResult)?.image?.toBitmap() ?: return null
        return withContext(Dispatchers.Default) {
            // A loader that gave more than it was asked for: made small before its pixels are counted.
            if (bmp.width > w * 2 && bmp.height > h * 2) bmp = Bitmap.createScaledBitmap(bmp, w, h, false).also { small -> if (small !== bmp) bmp.recycle() }
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            heaviest = maxOf(heaviest, bmp.allocationByteCount.toLong() + px.size * 4L)
            SheetPixels(bmp.width, bmp.height, px)
        }
    }

    /**
     * Makes the barcode of the title [id] from [t], whose sheets carry whole addresses, and keeps it, unless this device
     * has it already. [still] says whether the film is still the one playing: a viewer who has moved on pays for no sheets.
     */
    suspend fun make(context: Context, data: TitleData, id: String, t: Trickplay, still: () -> Boolean = { true }): Barcode? = try {
        data.barcodes.ensure(id) {
            delay(waitMs)
            if (!still()) return@ensure null
            BarcodeMaker.make(t) { sheet, by -> delay(betweenMs); sheet(context, sheet.url, t.width * t.columns, t.height * t.rows, by) }
                .also { println("player: barcode: " + if (it != null) "${it.size} bands from ${t.sheets.size} sheets" else "the seek pictures could not be read") }
        }
    } catch (c: CancellationException) { throw c } catch (e: Exception) { println("player: barcode: not made, ${e.javaClass.simpleName}"); null }
}
