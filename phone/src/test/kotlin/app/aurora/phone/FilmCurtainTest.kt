package app.aurora.phone

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.touch.FilmPicture
import app.aurora.touch.filmPicture
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The page's picture grows into the film, and the film shrinks back into it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi", sdk = [34])
class FilmCurtainTest {
    @get:Rule val rule = createComposeRule()

    /** A page says where its picture stands; an episode of the series counts as the series' own. */
    @Test fun thePagesPictureIsKnownWhileItIsThere() {
        var there by mutableStateOf(true)
        rule.setContent { if (there) Box(Modifier.padding(top = 40.dp).fillMaxWidth().height(200.dp).filmPicture("s1", "u")) }
        rule.waitForIdle()
        val at = FilmPicture.of(Item("e1", "episode", "First Light", seriesId = "s1"))!!
        assertEquals(80f, at.at.top, 1f); assertEquals(480f, at.at.bottom, 1f); assertEquals("u", at.url)
        assertNull("another title has none here", FilmPicture.of(Item("m9", "movie", "Fog")))
        there = false; rule.waitForIdle()
        assertNull(FilmPicture.of(Item("s1", "series", "Night Signal")))
    }

    /** A turned device, or a page which was never seen, has no place to go back to: then it fades. */
    @Test fun itGrowsOnlyFromAPageOfTheSameShape() {
        val b = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val r = Rect(0f, 0f, 100f, 50f)
        assertTrue(FilmStage(b, 822, 1782, r).fits(822, 1782))
        assertFalse(FilmStage(b, 822, 1782, r).fits(1782, 822))
        // The still joins later: the film does not wait for it, and it grows from the same place.
        assertTrue(FilmStage(null, 822, 1782, r).apply { page = b }.fits(822, 1782)); assertTrue(FilmStage(null, 822, 1782, r).fits(822, 1782))
        assertFalse(FilmStage(b, 822, 1782, null).fits(822, 1782))
    }

    /** Turned in the meantime, the film goes home to the same part of the page, in its own shape and inside the window. */
    @Test fun aTurnedFilmStillGoesHome() {
        val stage = FilmStage(null, 822, 1782, Rect(0f, 0f, 822f, 940f))
        val home = stage.turned(1782, 822)!!
        assertTrue("$home", home.left >= 0f && home.top >= 0f && home.right <= 1782f && home.bottom <= 822f)
        assertEquals(16f / 9f, home.width / home.height, 0.01f)
        assertTrue("it stands where the picture stood, at the top", home.center.y < 822f / 2)
        assertNull("not turned", stage.turned(822, 1782)); assertNull("only resized", stage.turned(900, 822))
        assertNull("no page", FilmStage(null, 822, 1782, null).turned(1782, 822))
    }

    @Test fun thePictureTravelsFromItsPlaceToTheFilms() {
        // The page as a still: its picture fills the upper half.
        val page = Bitmap.createBitmap(822, 1782, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFF101018.toInt())
            val c = android.graphics.Canvas(this); val p = android.graphics.Paint()
            p.color = 0xFF9A4A7A.toInt(); c.drawRect(0f, 0f, 822f, 940f, p)
            p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(48f, 1010f, 774f, 1110f, 50f, 50f, p)
        }
        val stage = FilmStage(page, 822, 1782, Rect(0f, 0f, 822f, 940f))
        val film = Rect(0f, 160f, 822f, 160f + 822f * 9 / 16)
        var o by mutableStateOf(0f)
        rule.setContent { app.aurora.touch.TouchTheme(stage = true) { Box(Modifier.fillMaxSize().background(Color.Black)) { FilmCurtain(stage, true, "demo:backdrop/7/Night Signal", null, film, { o }, { 1f }) } } }
        for (step in listOf(0f, 0.12f, 0.45f, 1f)) {
            o = step
            rule.waitForIdle(); repeat(4) { Thread.sleep(120); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }
            rule.onRoot().captureRoboImage("build/outputs/roborazzi/phone-player-curtain-${(step * 100).toInt()}.png")
        }
    }
}
