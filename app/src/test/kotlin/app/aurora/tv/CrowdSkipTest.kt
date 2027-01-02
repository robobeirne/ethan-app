package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.silo.titles.TitleData
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.SRow
import app.aurora.tv.ui.screens.SettingsPages
import app.aurora.tv.ui.screens.titleDataRows
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 0.58: where Silo marks no intro or credits, TheIntroDB's marks go through the same Skip buttons, once the viewer turns it on. */
class CrowdSkipTest : UseBase() {
    private class Numbered(private val inner: Catalog) : Catalog by inner {
        override suspend fun item(id: String) = inner.item(id).let { if (it.isSeries || it.isEpisode) it else it.copy(tmdbId = "603") }
    }
    private val asked = mutableListOf<SiloRequest>()
    private var answer = """{"tmdb_id":603,"type":"movie","intro":[{"start_ms":null,"end_ms":70500}],"credits":[{"start_ms":99999999,"end_ms":null}],"recap":[{"start_ms":90000,"end_ms":80000}]}"""

    @Before fun link() {
        graph.standIn = Numbered(DemoCatalog(0))
        graph.dataBook.asks = true; graph.dataBook.barcode = false
        graph.dataBook.data = TitleData(object : SiloTransport {
            override suspend fun send(request: SiloRequest): SiloResponse {
                asked += request
                return object : SiloResponse {
                    override val code = 200
                    override fun header(name: String): String? = null
                    override fun string() = answer
                    override fun read(buffer: ByteArray) = -1
                    override fun close() {}
                }
            }
        }, { ScoreShelf.Memory() }, "${Brand.NAME}/test")
    }
    @After fun unlink() { graph.standIn = null; graph.dataBook.crowdMarks = false }

    private fun said(line: String) = org.robolectric.shadows.ShadowLog.getLogsForTag(app.aurora.tv.ui.player.Trace.TAG).any { line in (it.msg ?: "") }

    @Test fun offUntilTheViewerTurnsItOn() {
        assertFalse(graph.dataBook.crowdMarks)
        play("m3", 20.0)
        assertTrue("nobody is asked", asked.isEmpty()); assertFalse("${all()}", has("Skip intro"))
    }

    @Test fun aFilmSiloDidNotMarkGetsTheSameSkipButton() {
        graph.dataBook.crowdMarks = true
        play("m3", 20.0); snap("058-crowd-skip-intro")
        assertTrue("${all()}", has("Skip intro"))
        val r = asked.single()
        assertTrue("the film's number and its length, and nothing else: ${r.url}", Regex("https://api\\.theintrodb\\.org/v4/media\\?tmdb_id=603&duration_ms=\\d+").matches(r.url))
        assertTrue("the app says who it is", r.headers.any { it.first == "User-Agent" && it.second.startsWith(Brand.NAME + "/") })
        assertFalse("nothing of Silo's goes with it", r.headers.any { it.first.equals("Authorization", true) || it.first.equals("Cookie", true) })
        assertTrue("the log says where the mark is from", said("markers: intro from TheIntroDB"))
        assertEquals("Skip intro", focusedLabel())
        keys(listOf(Key.Enter), 1500)
        assertFalse("past the intro, the button has gone: ${all()}", has("Skip intro"))
    }

    @Test fun nonsenseFromTheCrowdIsLeftOut() {
        // An intro of twenty minutes, and credits before the film has started.
        answer = """{"intro":[{"start_ms":0,"end_ms":1200000}],"credits":[{"start_ms":5000,"end_ms":9000}]}"""
        graph.dataBook.crowdMarks = true
        play("m3", 20.0)
        assertEquals(1, asked.size); assertFalse("${all()}", has("Skip intro")); assertFalse(said("from TheIntroDB"))
    }

    @Test fun silosOwnMarksWinAndThenNobodyIsAsked() {
        graph.dataBook.crowdMarks = true
        // This episode has its intro and its credits from Silo.
        play("s0e1x2", 40.0)
        assertTrue("${all()}", has("Skip intro")); assertTrue("Silo left no gap: nobody is asked", asked.isEmpty()); assertFalse(said("from TheIntroDB"))
    }

    @Test fun theDemoLibraryInventsItsMarksAndAsksNobody() {
        graph.dataBook.asks = false; graph.dataBook.crowdMarks = true
        play("m3", 20.0)
        assertTrue("${all()}", has("Skip intro")); assertTrue(asked.isEmpty())
    }

    @Test fun theSettingSaysWhatLeavesTheHouse() {
        val row = titleDataRows("playback", graph).single() as SRow.Pick
        assertEquals("Skip markers from TheIntroDB", row.title); assertEquals("off", row.choice.current)
        assertTrue(row.choice.help, "TMDB number, its season, episode and length go to theintrodb.org" in row.choice.help)
        for (w in listOf("introdb", "skip markers", "crowd", "theintrodb")) assertTrue(w, SettingsPages.match(row, w) >= 3)
        row.choice.set("on"); assertTrue(graph.dataBook.crowdMarks)
        show(Route.SettingsPage("watching")); settle(1200)
        var n = 0; while (!focusedLabel().startsWith("Skip markers from TheIntroDB") && n++ < 30) keys(listOf(Key.DirectionDown), 100)
        snap("058-crowd-setting")
        assertTrue("with the other skipping settings: ${all()}", has("Skip markers from TheIntroDB"))
    }
}
