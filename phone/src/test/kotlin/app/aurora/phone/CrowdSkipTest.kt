package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.PlaybackPlan
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Stream
import app.aurora.silo.TimeRange
import app.aurora.silo.Version
import app.aurora.touch.DataPrefs
import app.aurora.touch.PlayMarks
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchTheme
import app.aurora.touch.crowdMarksFor
import app.aurora.touch.design.PillButton
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 0.58: where Silo marks no intro or credits, TheIntroDB's marks go through the same Skip button of the touch players. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class CrowdSkipBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val kit by lazy { TitleDataKit(rule, this, device, "crowd") }
    private val good = """{"tmdb_id":603,"type":"movie","intro":[{"start_ms":null,"end_ms":70500}],"credits":[{"start_ms":5700000,"end_ms":null}],"recap":[{"start_ms":90000,"end_ms":80000}]}"""

    @Before fun fresh() { kit.before(); kit.answer = { good } }
    @After fun away() = kit.after()

    private fun started(watch: Item, v: Version) = StartedPlayback(watch.copy(versions = listOf(v)), v, PlaybackPlan(delivery = "direct", stream = Stream("u")), "s", "i", "u", 0.0)
    private val film = Item("m1", "movie", "Glass Orchard", tmdbId = "603")
    private fun marks(st: StartedPlayback) = runBlocking { crowdMarksFor(kit.env, st) }

    @Test fun offUntilTheViewerTurnsItOn() {
        assertFalse(DataPrefs.crowdMarks(kit.env))
        assertNull(marks(started(film, Version("f1", durationSeconds = 6000.0))))
        assertTrue("nobody is asked", kit.asked.isEmpty())
    }

    @Test fun aFilmSiloDidNotMarkGetsTheSameSkipButton() {
        DataPrefs.chooseCrowdMarks(kit.env, true)
        val st = started(film, Version("f1", durationSeconds = 6000.0))
        val m = marks(st)!!
        assertEquals(listOf("intro", "credits"), m.segments.map { it.kind })
        val offer = m.skipAt(20.0)!!
        assertEquals("intro", offer.kind); assertEquals(70.5, offer.end, 0.01)
        assertNull("the end credits open Next Up and get no button", m.skipAt(5800.0)); assertTrue(m.nextOpens(5700.0, 6000.0)); assertFalse(m.nextOpens(5600.0, 6000.0))
        val r = kit.asked.single()
        assertEquals("the film's number and its length, and nothing else", "https://api.theintrodb.org/v4/media?tmdb_id=603&duration_ms=6000000", r.url)
        assertTrue("the app says who it is", r.headers.any { it.first == "User-Agent" && it.second.startsWith(kit.graph.brandName + "/") })
        assertFalse("nothing of Silo's goes with it", r.headers.any { it.first.equals("Authorization", true) || it.first.equals("Cookie", true) })
        // As the player draws it: its controls, and the Skip button the marks offer at this place.
        val state = ChromeState(title = "Glass Orchard", detail = "2024  ·  Ends 22:41", playing = true, positionMs = 20_000, durationMs = 6_000_000, bufferedMs = 90_000, quality = "1080p", logo = "demo:logo/3/Glass Orchard")
        rule.setContent { TouchTheme { Box(Modifier.fillMaxSize().background(Color(0xFF14161C))) {
            app.aurora.touch.Art("demo:backdrop/3/Glass Orchard", "", Modifier.fillMaxSize())
            PlayerControls(state, false, ChromeActions()) {}
            PillButton(PlayMarks.label(offer.kind), primary = true, onClick = {}, modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp))
        } } }
        kit.snap("skip-intro")
        assertTrue(kit.shows("Skip Intro"))
    }

    @Test fun anEpisodeIsAskedForByItsSeriesNumber() {
        DataPrefs.chooseCrowdMarks(kit.env, true)
        kit.numbers = { if (it.isSeries) it.copy(tmdbId = "1399") else it }
        kit.answer = { """{"intro":[{"start_ms":30000,"end_ms":95000}]}""" }
        val series = runBlocking { kit.graph.demoCatalog.item("s0") }
        val ep = Item("e9", "episode", "An episode", seriesId = series.id, seasonNumber = 2, episodeNumber = 5)
        val m = marks(started(ep, Version("f1", durationSeconds = 2700.0, credits = TimeRange(2600.0, 2700.0))))!!
        assertEquals("https://api.theintrodb.org/v4/media?tmdb_id=1399&season=2&episode=5&duration_ms=2700000", kit.asked.single().url)
        assertEquals("intro", m.skipAt(40.0)?.kind)
    }

    @Test fun silosOwnMarksWinAndThenNobodyIsAsked() {
        DataPrefs.chooseCrowdMarks(kit.env, true)
        val own = listOf(MarkerSegment("intro", 100.0, 160.0), MarkerSegment("credits", 5800.0, 6000.0))
        assertNull(marks(started(film, Version("f1", durationSeconds = 6000.0, markerSegments = own))))
        assertTrue("Silo left no gap: nobody is asked", kit.asked.isEmpty())
        // Silo has the intro only: the crowd's intro is left out, its credits fill the gap.
        val m = marks(started(film, Version("f1", durationSeconds = 6000.0, markerSegments = own.take(1))))!!
        assertEquals(listOf(100.0, 5700.0), m.segments.map { it.start })
    }

    @Test fun nonsenseFromTheCrowdIsLeftOut() {
        DataPrefs.chooseCrowdMarks(kit.env, true)
        // An intro of twenty minutes, and credits before the film has started.
        kit.answer = { """{"intro":[{"start_ms":0,"end_ms":1200000}],"credits":[{"start_ms":5000,"end_ms":9000}]}""" }
        assertNull(marks(started(film, Version("f1", durationSeconds = 6000.0))))
        assertEquals(1, kit.asked.size)
    }

    @Test fun aSiteThatDoesNotAnswerLeavesThePlayerAsItWas() {
        DataPrefs.chooseCrowdMarks(kit.env, true); kit.code = 500
        assertNull(marks(started(film, Version("f1", durationSeconds = 6000.0))))
    }

    @Test fun theDemoLibraryInventsItsMarksAndAsksNobody() {
        DataPrefs.asksInDemo = false; DataPrefs.chooseCrowdMarks(kit.env, true)
        assertEquals("intro", marks(started(film, Version("f1", durationSeconds = 6000.0)))?.skipAt(20.0)?.kind)
        assertTrue(kit.asked.isEmpty())
    }

    @Test fun theSettingIsOffAndSaysWhatLeavesTheHouse() {
        rule.setContent { TouchApp(kit.env) }
        kit.findSetting("introdb", "Skip markers from TheIntroDB"); kit.snap("setting")
        assertFalse(DataPrefs.crowdMarks(kit.env))
        assertTrue("the sentence under it says what leaves the house", kit.shows("Sends the title's TMDB number, season, episode and length to theintrodb.org"))
        kit.tap("Skip markers from TheIntroDB")
        rule.waitUntil(5_000) { rule.waitForIdle(); DataPrefs.crowdMarks(kit.env) }
    }
}

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhoneCrowdSkipTest : CrowdSkipBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletCrowdSkipTest : CrowdSkipBase("tablet")
