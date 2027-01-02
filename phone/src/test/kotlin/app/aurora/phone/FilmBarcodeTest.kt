package app.aurora.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.aurora.silo.Trickplay
import app.aurora.silo.TrickplaySheet
import app.aurora.silo.titles.Barcode
import app.aurora.touch.DataPrefs
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchTheme
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

private const val STRIP = "The film's colours, start to end"

/** 0.58: the film's colours as a strip on its title page, made once from its seek pictures, and the setting for it. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class FilmBarcodeBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val kit by lazy { TitleDataKit(rule, this, device, "barcode") }

    @Before fun fresh() { kit.before(); PhoneBarcode.waitMs = 0; PhoneBarcode.betweenMs = 0; PhoneBarcode.heaviest = 0 }
    @After fun away() { kit.after(); PhoneBarcode.waitMs = 30_000; PhoneBarcode.betweenMs = 1_500 }
    private fun start() = rule.setContent { TouchApp(kit.env) }
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication()

    /** The colour of thumbnail [i]: each its own, and far from its neighbours'. */
    private fun paint(i: Int) = ((i * 53) % 200 + 28 shl 16) or ((i * 29) % 200 + 28 shl 8) or ((i * 97) % 200 + 28)
    private fun near(a: Int, b: Int) = abs((a shr 16 and 255) - (b shr 16 and 255)) < 12 && abs((a shr 8 and 255) - (b shr 8 and 255)) < 12 && abs((a and 255) - (b and 255)) < 12

    /** A film's seek pictures as Silo serves them: sheets of ten by ten thumbnails of 320 by 180, as JPEG files, each thumbnail as busy as a frame of film. */
    private fun sheets(count: Int): Trickplay {
        val dir = File(rule.activity.cacheDir, "sheets-$device-$count").apply { mkdirs() }
        val brush = Paint()
        val list = (0 until (count + 99) / 100).map { s ->
            val bmp = Bitmap.createBitmap(3200, 1800, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            for (t in 0 until 100) { brush.color = 0xFF000000.toInt() or paint(s * 100 + t); c.drawRect((t % 10) * 320f, (t / 10) * 180f, (t % 10 + 1) * 320f, (t / 10 + 1) * 180f, brush) }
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
            val f = File(dir, "sheet-$s.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            bmp.recycle()
            TrickplaySheet(s, f.absolutePath)
        }
        return Trickplay(10_000, 320, 180, 10, 10, count, list)
    }

    @Test fun aFilmsPageShowsItsBarcodeOnceThisDeviceHasMadeOne() {
        start(); kit.openFilm()
        assertFalse("none is kept yet, and none is shown", kit.shows(STRIP))
        runBlocking { kit.data.barcodes.keep(kit.opened!!, Barcode.demo(kit.opened!!)) }
        kit.waitFor(STRIP); kit.reach(STRIP); kit.snap("title")
        assertTrue("a barcode asks no outside service", kit.asked.isEmpty())
        rule.runOnUiThread { DataPrefs.chooseBarcode(kit.env, false) }
        rule.waitUntil(5_000) { rule.waitForIdle(); !kit.shows(STRIP) }
    }

    @Test fun theDemoLibraryHasOneForEveryFilm() {
        DataPrefs.asksInDemo = false
        start(); kit.openFilm()
        kit.waitFor(STRIP)
    }

    /** The whole way: seek pictures are read one small sheet at a time and the barcode is kept. The figures go to the hand-in. */
    @Test fun aBarcodeIsMadeOnceFromSmallSheetsAndKept() {
        val t = sheets(720)
        val from = System.nanoTime()
        val app = app
        val code = kit.offMain { PhoneBarcode.make(app, kit.data, "m3", t) }
        val ms = (System.nanoTime() - from) / 1_000_000
        println("BARCODE-COST $device: 160 bands from 8 JPEG sheets of 3200x1800 (${File(t.sheets[0].url).length() / 1024} KB each): $ms ms on this machine, heaviest sheet ${PhoneBarcode.heaviest / 1024} KB in memory (picture and pixel numbers together), a whole sheet would be ${3200 * 1800 * 4 / 1024} KB")
        assertNotNull(code); assertEquals(160, code!!.size)
        for (b in 0 until 160) { val want = paint(((b + 0.5) * 720 / 160).toInt()); assertTrue("band $b: ${Integer.toHexString(code.bands[b])} for ${Integer.toHexString(want)}", near(code.bands[b], want)) }
        assertTrue("never a whole sheet in memory: ${PhoneBarcode.heaviest}", PhoneBarcode.heaviest in 1 until 3200L * 1800 * 4 / 10)
        // Asked for again, nothing is read again.
        PhoneBarcode.heaviest = 0
        assertEquals(code, kit.offMain { PhoneBarcode.make(app, kit.data, "m3", t.copy(sheets = t.sheets.map { it.copy(url = it.url + ".gone") })) })
        assertEquals(0, PhoneBarcode.heaviest)
    }

    @Test fun seekPicturesThatCannotBeReadLeaveNothingBehind() {
        val t = sheets(130).let { it.copy(sheets = it.sheets.map { s -> s.copy(url = s.url + ".gone") }) }
        val app = app
        assertNull(kit.offMain { PhoneBarcode.make(app, kit.data, "m4", t) })
        assertNull(runBlocking { kit.data.barcodes.of("m4") })
    }

    @Test fun theSettingIsOnAndOneTapTurnsItOff() {
        start(); kit.findSetting("barcode", "Film barcode"); kit.snap("setting")
        assertTrue(DataPrefs.barcode(kit.env))
        kit.tap("Film barcode")
        rule.waitUntil(5_000) { rule.waitForIdle(); !DataPrefs.barcode(kit.env) }
    }
}

/** 0.58: the player's time bar stands on the film's barcode. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class BarcodeTimeBarBase(private val device: String) {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createComposeRule()
    private val state = ChromeState(title = "Glass Orchard", detail = "2024  ·  Ends 22:41", playing = false, positionMs = 1_234_000, durationMs = 6_180_000, bufferedMs = 1_500_000, quality = "1080p", logo = "demo:logo/3/Glass Orchard")
    private fun strips() = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(STRIP)).fetchSemanticsNodes().size
    private fun show(s: ChromeState) = rule.setContent { TouchTheme { Box(Modifier.fillMaxSize().background(Color(0xFF14161C))) { app.aurora.touch.Art("demo:backdrop/3/Glass Orchard", "", Modifier.fillMaxSize()); PlayerControls(s, true, ChromeActions()) {} } } }

    @Test fun theTimeBarStandsOnTheFilmsColours() {
        show(state.copy(barcode = Barcode.demo("m3")))
        rule.waitForIdle(); repeat(4) { Thread.sleep(120); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-058-barcode-player.png")
        assertEquals(1, strips())
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Time bar")).fetchSemanticsNodes().let { assertEquals("the bar is still the bar", 1, it.size) }
    }

    @Test fun withoutABarcodeTheBarIsAsItWas() { show(state); rule.waitForIdle(); assertEquals(0, strips()) }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneFilmBarcodeTest : FilmBarcodeBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletFilmBarcodeTest : FilmBarcodeBase("tablet")

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhoneBarcodeTimeBarTest : BarcodeTimeBarBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletBarcodeTimeBarTest : BarcodeTimeBarBase("tablet")
