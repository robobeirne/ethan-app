package app.aurora.tv

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.input.key.Key
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.silo.Trickplay
import app.aurora.silo.TrickplaySheet
import app.aurora.silo.titles.Barcode
import app.aurora.silo.titles.BarcodeMaker
import app.aurora.silo.titles.TitleData
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 0.58: the film's colours as a strip, on its title page and on the pause card, made once from its seek pictures. */
class FilmBarcodeTest : UseBase() {
    private val strip = "The film’s colours, start to end"
    private val nobody = object : SiloTransport { override suspend fun send(request: SiloRequest): SiloResponse = error("a barcode asks no outside service: ${request.url}") }

    @Before fun fresh() {
        graph.dataBook.data = TitleData(nobody, { ScoreShelf.Memory() }, "test")
        graph.dataBook.barcode = true; graph.dataBook.asks = false; graph.dataBook.heaviest = 0
        graph.dataBook.barcodeWaitMs = 0; graph.dataBook.betweenSheetsMs = 0
    }
    @After fun asItWas() { graph.standIn = null }

    /** The colour of thumbnail [i]: each its own, and far from its neighbours'. */
    private fun paint(i: Int) = ((i * 53) % 200 + 28 shl 16) or ((i * 29) % 200 + 28 shl 8) or ((i * 97) % 200 + 28)

    /** A film's seek pictures as Silo serves them: sheets of ten by ten thumbnails of 320 by 180, as JPEG files. With [grain] each thumbnail is as busy as a frame of film, so the file is as heavy as a real one. */
    private fun sheets(count: Int, grain: Boolean = false): Trickplay {
        val dir = File(rule.activity.cacheDir, "sheets-$count-$grain").apply { mkdirs() }
        val n = (count + 99) / 100
        val brush = Paint()
        val list = (0 until n).map { s ->
            val bmp = Bitmap.createBitmap(3200, 1800, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            for (t in 0 until 100) { brush.color = 0xFF000000.toInt() or paint(s * 100 + t); c.drawRect((t % 10) * 320f, (t / 10) * 180f, (t % 10 + 1) * 320f, (t / 10 + 1) * 180f, brush) }
            if (grain) {
                val px = IntArray(3200 * 1800); bmp.getPixels(px, 0, 3200, 0, 0, 3200, 1800)
                var r = 12345 + s
                for (i in px.indices) {
                    r = r * 1103515245 + 12345
                    // The same shift up as down, so a thumbnail's mean stays its colour.
                    val d = ((r ushr 16) and 31) - 16 + if ((i % 3200) % 64 < 32) 12 else -12
                    val p = px[i]
                    px[i] = 0xFF000000.toInt() or (((p shr 16 and 255) + d).coerceIn(0, 255) shl 16) or (((p shr 8 and 255) + d).coerceIn(0, 255) shl 8) or ((p and 255) + d).coerceIn(0, 255)
                }
                bmp.setPixels(px, 0, 3200, 0, 0, 3200, 1800)
            }
            val f = File(dir, "sheet-$s.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            bmp.recycle()
            TrickplaySheet(s, f.absolutePath)
        }
        return Trickplay(10_000, 320, 180, 10, 10, count, list)
    }

    private fun near(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) < 12 && abs((a shr 8 and 255) - (b shr 8 and 255)) < 12 && abs((a and 255) - (b and 255)) < 12

    @Test fun aFilmsPageShowsItsBarcode() {
        show(Route.Details("m3")); settle(1500); snap("058-barcode-title")
        assertTrue("${all()}", has(strip))
        assertTrue("OK still plays: ${focusedLabel()}", focusedLabel().contains("Play") || focusedLabel().contains("Resume"))
    }

    @Test fun thePageStandsTheSameWithItAndWithout() {
        Lift.landing = null
        show(Route.Details("m3")); settle(1500)
        val with = Lift.landing!!.top
        assertTrue(has(strip))
        rule.runOnUiThread { graph.dataBook.barcode = false }; settle(800)
        assertFalse("switched off, it is gone", has(strip))
        assertEquals("the title has not moved", with, Lift.landing!!.top, 0.5f)
    }

    @Test fun aSeriesHasNone() { show(Route.Details("s0")); settle(1500); assertFalse(has(strip)) }

    @Test fun thePauseCardCarriesItWithThePlaceTheFilmStandsAt() {
        play("m0", 3000.0); keys(listOf(Key.Enter), 500); settle(16_000); snap("058-barcode-paused")
        assertTrue("${all()}", has("OK plays on"))
        assertTrue("${all()}", has(strip))
    }

    @Test fun switchedOffThePauseCardIsAsItWas() {
        graph.dataBook.barcode = false
        play("m0", 3000.0); keys(listOf(Key.Enter), 500); settle(16_000)
        assertTrue(has("OK plays on")); assertFalse(has(strip))
    }

    /** The whole way: a film's seek pictures are read one small sheet at a time, the barcode is kept, and its pages show it. */
    @Test fun aFilmsBarcodeIsMadeOnceAndKept() {
        val t = sheets(230)
        val said = ArrayList<String>()
        val code = runBlocking { graph.dataBook.makeBarcode("m3", t, { it }, said::add) }
        assertNotNull("$said", code)
        assertEquals(160, code!!.size)
        for (b in listOf(0, 1, 40, 79, 80, 159)) { val want = paint(((b + 0.5) * 230 / 160).toInt()); assertTrue("band $b: ${Integer.toHexString(code.bands[b])} for ${Integer.toHexString(want)}", near(code.bands[b], want)) }
        assertTrue("a sheet is read small: ${graph.dataBook.heaviest} bytes", graph.dataBook.heaviest in 1 until 2_000_000)
        assertTrue("the playback log has a line for it: $said", said.single().startsWith("barcode: 160 bands from 3 sheets"))
        // Asked for again, nothing is read again.
        graph.dataBook.heaviest = 0
        assertEquals(code, runBlocking { graph.dataBook.makeBarcode("m3", t, { error("not read again") }, said::add) })
        assertEquals(0, graph.dataBook.heaviest); assertEquals(1, said.size)
        assertEquals("what the page shows is the one that was made", code, runBlocking { graph.dataBook.data.barcodeOf(graph.catalog.item("m3"), true) })
        show(Route.Details("m3")); settle(1500); snap("058-barcode-made")
        assertTrue(has(strip))
    }

    @Test fun seekPicturesThatCannotBeReadAreSaidInTheLogAndNothingIsKept() {
        val t = sheets(130).let { it.copy(sheets = it.sheets.map { s -> s.copy(url = s.url + ".gone") }) }
        val said = ArrayList<String>()
        assertNull(runBlocking { graph.dataBook.makeBarcode("m4", t, { it }, said::add) })
        assertEquals(listOf("barcode: the seek pictures could not be read"), said)
        assertNull(runBlocking { graph.dataBook.data.barcodes.of("m4") })
    }

    /** What it costs on a device: eight real sheets of 3200 by 1800, unpacked at an eighth, one after the other. */
    @Test fun theCostOfATwoHourFilm() {
        val t = sheets(720, grain = true)
        val book = graph.dataBook
        var open = 0; var most = 0
        val from = System.nanoTime()
        val code = runBlocking {
            BarcodeMaker.make(t) { s, by ->
                open++; most = maxOf(most, open)
                book.sheet(s.url, t.width * t.columns, t.height * t.rows, by).also { open-- }
            }
        }
        val ms = (System.nanoTime() - from) / 1_000_000
        println("BARCODE-COST tv: 160 bands from 8 JPEG sheets of 3200x1800 (${File(t.sheets[0].url).length() / 1024} KB each): $ms ms on this machine, heaviest sheet ${book.heaviest / 1024} KB in memory (picture and pixel numbers together), a whole sheet would be ${3200 * 1800 * 4 / 1024} KB")
        assertNotNull(code); assertEquals(160, code!!.size); assertEquals("one sheet at a time", 1, most)
        for (b in 0 until 160) { val want = paint(((b + 0.5) * 720 / 160).toInt()); assertTrue("band $b", near(code.bands[b], want)) }
        assertTrue("never a whole sheet in memory: ${book.heaviest}", book.heaviest < 3200L * 1800 * 4 / 10)
    }

    @Test fun aSheetThatIsNotThereGivesNoBarcode() {
        val t = sheets(230).let { it.copy(sheets = it.sheets.map { s -> if (s.index == 1) s.copy(url = s.url + ".gone") else s }) }
        assertNull(runBlocking { BarcodeMaker.make(t) { s, by -> graph.dataBook.sheet(s.url, 3200, 1800, by) } })
    }

    @Test fun theSettingIsOnAndStandsWithTheTitlePages() {
        val row = app.aurora.tv.ui.screens.titleDataRows("title-pages", graph).single()
        assertEquals("Film barcode", row.title)
        assertTrue(app.aurora.tv.ui.screens.SettingsPages.match(row, "barcode") >= 4); assertTrue(app.aurora.tv.ui.screens.SettingsPages.match(row, "colours") >= 3)
        show(Route.SettingsPage("looks")); settle(1000)
        var n = 0; while (!focusedLabel().startsWith("Film barcode") && n++ < 40) keys(listOf(Key.DirectionDown), 100)
        snap("058-barcode-setting")
        assertTrue("${all()}", has("Film barcode"))
    }
}
