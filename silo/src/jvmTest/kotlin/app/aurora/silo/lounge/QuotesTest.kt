package app.aurora.silo.lounge

import app.aurora.silo.Cues
import app.aurora.silo.Item
import app.aurora.silo.SubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuotesTest {
    private val srt = """
        1
        00:00:10,000 --> 00:00:12,000
        We'll meet at the Café,
        at nine.

        2
        00:01:00,000 --> 00:01:02,000
        <i>Don't</i> look at the window!

        3
        00:01:02,000 --> 00:01:03,000
        <i>Don't</i> look at the window!

        4
        00:20:00,500 --> 00:20:03,000
        Señor Muñoz, the WINDOW is open.

        5
        01:10:00,000 --> 01:10:02,000
        Straße nach Süden. Cœur de lion.
    """.trimIndent()
    private val lines = Quotes.lines(Cues.read(srt))

    @Test fun foldingKnowsNoCapitalsAccentsOrPunctuation() {
        assertEquals("well meet at the cafe at nine", Quotes.fold("We'll meet at the Café, at nine."))
        assertEquals("senor munoz", Quotes.fold("¡Señor   Muñoz!"))
        assertEquals("strasse nach suden coeur", Quotes.fold("Straße nach Süden… Cœur"))
        assertEquals("dont", Quotes.fold("Don’t"))
        assertEquals("", Quotes.fold(" ?! … "))
        assertEquals("room 101", Quotes.fold("Room #101."))
    }

    @Test fun aFileBecomesLinesOfOneLineEachAndARepeatCountsOnce() {
        assertEquals(4, lines.size)
        assertEquals("We'll meet at the Café, at nine.", lines[0].text)
        assertEquals(10.0, lines[0].at, 0.0)
        assertEquals("Don't look at the window!", lines[1].text)
    }

    @Test fun linesUpToNowComeFirstTheLatestOnTop() {
        val f = Quotes.search(lines, "window", now = 1500.0)
        assertEquals(listOf(1200.5, 60.0), f.before.map { it.at })
        assertTrue(f.later.isEmpty())
    }

    @Test fun laterLinesStandApart() {
        val f = Quotes.search(lines, "WINDOW", now = 90.0)
        assertEquals(listOf(60.0), f.before.map { it.at })
        assertEquals(listOf(1200.5), f.later.map { it.at })
        assertEquals("Also later in the film (1)", Quotes.laterLabel(f.later.size, episode = false))
        assertEquals("Also later in the episode (12)", Quotes.laterLabel(12, episode = true))
    }

    @Test fun aSearchIgnoresCaseAccentsAndPunctuation() {
        assertEquals(1, Quotes.search(lines, "cafe", 9999.0).before.size)
        assertEquals(1, Quotes.search(lines, "CAFÉ", 9999.0).before.size)
        assertEquals(1, Quotes.search(lines, "dont look", 9999.0).before.size)
        assertEquals(1, Quotes.search(lines, "munoz", 9999.0).before.size)
        assertEquals(1, Quotes.search(lines, "strasse suden", 9999.0).before.size)
        assertEquals("a few letters of a word are enough", 2, Quotes.search(lines, "wind", 9999.0).before.size)
        assertEquals("every word typed must be in the line", 0, Quotes.search(lines, "window harbour", 9999.0).before.size)
        assertTrue(Quotes.search(lines, "zebra", 9999.0).none)
    }

    @Test fun nothingTypedShowsWhatWasSaidLastAndNothingToCome() {
        val f = Quotes.search(lines, "  ", now = 100.0)
        assertEquals(listOf(60.0, 10.0), f.before.map { it.at })
        assertTrue(f.later.isEmpty())
        assertTrue(Quotes.search(lines, "", now = 0.0).none)
        assertTrue(Quotes.search(emptyList(), "x", now = 0.0).none)
    }

    @Test fun aLongListIsCut() {
        val many = List(500) { QuoteLine(it.toDouble(), "the same words") }
        val f = Quotes.search(many, "same", now = 249.0)
        assertEquals(Quotes.MOST, f.before.size); assertEquals(Quotes.MOST, f.later.size)
        assertEquals("the latest before now is first", 249.0, f.before.first().at, 0.0)
        assertEquals(250.0, f.later.first().at, 0.0)
    }

    @Test fun theFilmJumpsTwoSecondsBeforeTheLine() {
        assertEquals(58.0, Quotes.jumpTo(QuoteLine(60.0, "x")), 0.0)
        assertEquals(0.0, Quotes.jumpTo(QuoteLine(1.0, "x")), 0.0)
    }

    private fun track(id: String, codec: String, lang: String?, url: String?, delivery: String = "sidecar", forced: Boolean = false) =
        SubtitleTrack(id, 0, codec, lang, null, forced = forced, delivery = delivery, url = url)

    @Test fun onlyAFileOfWordsCanBeSearched() {
        assertTrue(Quotes.reads(track("a", "subrip", "en", "/s/a.vtt")))
        assertTrue(Quotes.reads(track("a", "ass", "en", "/s/a.ass")))
        assertFalse("pictures hold no words", Quotes.reads(track("p", "hdmv_pgs_subtitle", "en", "/s/p.sup")))
        assertFalse("inside the film, with no address", Quotes.reads(track("e", "subrip", "en", null, delivery = "embedded")))
        assertFalse(Quotes.reads(track("b", "subrip", "en", " ")))
    }

    @Test fun theSubtitleOnScreenIsSearchedElseOneInItsLanguageElseTheViewers() {
        val en = track("en", "subrip", "en", "/s/en.vtt"); val fr = track("fr", "subrip", "fr", "/s/fr.vtt")
        val pgs = track("pgs-fr", "pgs", "fre", "/s/fr.sup"); val forced = track("en-f", "subrip", "en", "/s/enf.vtt", forced = true)
        val all = listOf(forced, pgs, en, fr)
        assertEquals("fr", Quotes.pick(all, fr)?.trackId)
        assertEquals("picture subtitles on: the words in the same language", "fr", Quotes.pick(all, pgs)?.trackId)
        assertEquals("none on: the viewer's language", "fr", Quotes.pick(all, null, listOf(null, "fr"))?.trackId)
        assertEquals("whole subtitles before forced ones", "en", Quotes.pick(all, null)?.trackId)
        assertNull(Quotes.pick(listOf(pgs), pgs))
        assertNull(Quotes.pick(emptyList(), null))
    }

    @Test fun theDemoHasLinesAllThroughTheFilm() {
        val l = DemoLines.of(Item("m0", title = "x"), 7200.0)
        assertTrue(l.size >= 100)
        assertTrue(l.first().at >= 30 && l.last().at < 7200)
        assertEquals(l.map { it.at }.sorted(), l.map { it.at })
        assertTrue(DemoLines.of(null, 30.0).isEmpty())
        assertFalse(Quotes.search(l, "door", 7200.0).none)
    }
}
