package app.aurora.tv

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.aurora.silo.FileShelf
import app.aurora.silo.OkHttpTransport
import app.aurora.silo.Trickplay
import app.aurora.silo.titles.Barcode
import app.aurora.silo.titles.BarcodeMaker
import app.aurora.silo.titles.Concern
import app.aurora.silo.titles.SheetPixels
import app.aurora.silo.titles.TitleData
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * What this Fire TV keeps and asks about a title beyond what Silo says: film barcodes made here, content warnings
 * from Does the Dog Die with the viewer's own key, and skip marks from TheIntroDB. With each, its settings.
 * Nothing is asked of either site until the viewer turns it on.
 */
class DataBook(private val app: Context, http: OkHttpClient, private val profile: () -> String?, private val demo: () -> Boolean) {
    private val prefs = app.getSharedPreferences("title-data", Context.MODE_PRIVATE)
    /** Read by what draws a setting, so a change shows at once. */
    private var tick by mutableIntStateOf(0)

    @androidx.annotation.VisibleForTesting var data = TitleData(
        OkHttpTransport(http.newBuilder().callTimeout(12, TimeUnit.SECONDS).build()),
        { name -> FileShelf(java.io.File(app.filesDir, name)) },
        // TheIntroDB asks an app to say who it is, with its version.
        "${Brand.NAME}/${BuildConfig.VERSION_NAME} (Fire TV)", System::currentTimeMillis)

    /** In the demo library nobody is asked: what shows there is invented. A test of the real thing sets [asks]. */
    val invented: Boolean get() = !asks && demo()
    @androidx.annotation.VisibleForTesting var asks = false

    private fun mine(name: String) = "${profile() ?: "none"}.$name"

    /** The film's colours as a strip on the pause card and the title page. */
    var barcode: Boolean
        get() { tick; return prefs.getBoolean(mine("barcode"), true) }
        set(v) { prefs.edit().putBoolean(mine("barcode"), v).apply(); tick++ }

    /** Skip marks from TheIntroDB where Silo has none. Off until the viewer asks for it: it tells the site what plays. */
    var crowdMarks: Boolean
        get() { tick; return prefs.getBoolean(mine("crowd"), false) }
        set(v) { prefs.edit().putBoolean(mine("crowd"), v).apply(); tick++ }

    /** The viewer's own Does the Dog Die key, one for this television. Empty: no question goes to the site. */
    var dogKey: String
        get() { tick; return prefs.getString("dog_key", "").orEmpty() }
        set(v) { prefs.edit().putString("dog_key", v.trim()).apply(); tick++ }

    /** What this profile wants to be warned about. */
    var concerns: Set<Concern>
        get() { tick; return Concern.chosen(prefs.getString(mine("concerns"), null)) }
        set(v) { prefs.edit().putString(mine("concerns"), Concern.save(v)).apply(); tick++ }

    /** The key page is open over Settings. */
    var keyPage by mutableStateOf(false)
    /** What the last test of the key said, for the line under it. */
    var keySaid by mutableStateOf("")

    /** The largest sheet read so far, in bytes of memory, picture and numbers together: the cost test reads it. */
    @androidx.annotation.VisibleForTesting @Volatile var heaviest = 0L

    /**
     * One sheet of seek thumbnails, read about [by] times smaller than its file, through the loader that shows the
     * seek pictures: signed for the server, and kept on disk for them. The whole sheet is never unpacked.
     */
    suspend fun sheet(address: Any, wide: Int, high: Int, by: Int): SheetPixels? {
        val w = (wide / by).coerceAtLeast(1); val h = (high / by).coerceAtLeast(1)
        val r = SingletonImageLoader.get(app).execute(ImageRequest.Builder(app).data(address).memoryCachePolicy(CachePolicy.DISABLED).size(w, h).allowHardware(false).build())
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

    /** How long a film plays before its barcode is made: the start of a film is the busiest minute a Fire TV Stick has. */
    @androidx.annotation.VisibleForTesting var barcodeWaitMs = 30_000L
    /** The rest between two sheets of seek pictures, so the film's own stream is never short of the line. */
    @androidx.annotation.VisibleForTesting var betweenSheetsMs = 1_500L

    /**
     * Makes the barcode of the title [id] from its seek pictures [t] and keeps it, unless this Fire TV has it already.
     * One small sheet at a time, off the main thread. [address] gives the place of a sheet; [say] takes a line for the playback log.
     */
    suspend fun makeBarcode(id: String, t: Trickplay, address: (String) -> String?, say: (String) -> Unit = {}): Barcode? = try {
        data.barcodes.ensure(id) {
            delay(barcodeWaitMs)
            val from = System.currentTimeMillis()
            BarcodeMaker.make(t) { sheet, by ->
                delay(betweenSheetsMs)
                address(sheet.url)?.let { sheet(it, t.width * t.columns, t.height * t.rows, by) }
            }.also { say(if (it != null) "barcode: ${it.size} bands from ${t.sheets.size} sheets, ${System.currentTimeMillis() - from} ms" else "barcode: the seek pictures could not be read") }
        }
    } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (e: Exception) { say("barcode: not made, ${e.javaClass.simpleName}"); null }
}
