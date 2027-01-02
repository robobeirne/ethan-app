package app.aurora.silo.titles

import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.SiloJson
import app.aurora.silo.TimeRange
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrowdMarkersTest {
    // The site's own answers, as it gave them on 1 January 2027.
    private val episode = """{"tvdb_id":81189,"type":"tv","season":1,"episode":1,"intro":[{"start_ms":228643,"end_ms":246648}],"credits":[{"start_ms":3433060,"end_ms":null}]}"""
    private val movie = """{"tvdb_id":169,"type":"movie","intro":[{"start_ms":null,"end_ms":40500}],"credits":[{"start_ms":7755698,"end_ms":8164197}]}"""
    private fun obj(s: String) = SiloJson.parseToJsonElement(s) as JsonObject
    private fun seg(kind: String, a: Double, b: Double) = MarkerSegment(kind, a, b)
    private var now = 1_000_000_000_000L
    private fun site(net: Net, shelf: Shelf = Shelf()) = IntroDb(net, shelf, "App/1.2 (test)") { now }
    private val ep = Item("e1", "episode", "Pilot", seriesId = "s1", seasonNumber = 1, episodeNumber = 1)
    private val series = Item("s1", "series", "A Series", tmdbId = "1396")

    @Test fun anEpisodeIsAskedForByItsSeriesNumberSeasonAndEpisode() = runBlocking {
        val net = Net { Triple(200, episode, emptyMap()) }
        val ask = CrowdRules.ask(ep, series, 3480.0)!!
        assertEquals(listOf(seg("intro", 228.643, 246.648), seg("credits", 3433.06, 3480.0)), site(net).marks(ask))
        assertEquals("https://api.theintrodb.org/v4/media?tmdb_id=1396&season=1&episode=1&duration_ms=3480000", net.asked.single().url)
        assertTrue("the app says who it is", net.asked.single().headers.contains("User-Agent" to "App/1.2 (test)"))
    }

    @Test fun aFilmIsAskedForByItsNumberAndAnIntroFromTheStartIsRead() = runBlocking {
        val net = Net { Triple(200, movie, emptyMap()) }
        val ask = CrowdRules.ask(Item("m", "movie", "A Film", tmdbId = "603", imdbId = "tt0133093"), null, 8164.2)!!
        assertEquals(listOf(seg("intro", 0.0, 40.5), seg("credits", 7755.698, 8164.197)), site(net).marks(ask))
        assertEquals("https://api.theintrodb.org/v4/media?tmdb_id=603&duration_ms=8164200", net.asked.single().url)
        assertEquals("imdb_id=tt0133093&duration_ms=60000", CrowdRules.ask(Item("m", "movie", "A Film", imdbId = "tt0133093"), null, 60.0)!!.query)
    }

    @Test fun nobodyIsAskedAboutATitleWithoutANumber() {
        assertNull(CrowdRules.ask(Item("m", "movie", "A Film"), null, 6000.0))
        assertNull("an episode needs its series' number", CrowdRules.ask(ep, series.copy(tmdbId = null), 3000.0))
        assertNull(CrowdRules.ask(ep, null, 3000.0))
        assertNull(CrowdRules.ask(ep.copy(episodeNumber = null), series, 3000.0))
        assertNull("a number no title has", CrowdRules.ask(Item("m", "movie", "A Film", tmdbId = "99999999"), null, 6000.0))
        assertNull(CrowdRules.ask(Item("m", "movie", "A Film", imdbId = "nm0000123"), null, 6000.0))
        assertNull(CrowdRules.ask(series, null, 6000.0))
        assertEquals("specials are season 0", 0, CrowdRules.ask(ep.copy(seasonNumber = 0), series, 3000.0)!!.season)
    }

    @Test fun nonsenseIsRejected() {
        val d = 3000.0
        assertNull("an end before its start", CrowdRules.sane("intro", 90_000, 30_000, d))
        assertNull("an intro of eleven minutes", CrowdRules.sane("intro", 0, 660_000, d))
        assertEquals(seg("intro", 0.0, 600.0), CrowdRules.sane("intro", null, 600_000, d))
        assertNull("an intro in the second half", CrowdRules.sane("intro", 1_600_000, 1_660_000, d))
        assertNull("an intro that runs past the end", CrowdRules.sane("intro", 20_000, 80_000, 60.0))
        assertNull("an intro without an end", CrowdRules.sane("intro", 30_000, null, d))
        assertNull("credits that start the film", CrowdRules.sane("credits", 0, 60_000, d))
        assertNull("credits in the first half", CrowdRules.sane("credits", 1_000_000, null, d))
        assertNull("credits that start after the end", CrowdRules.sane("credits", 3_100_000, null, d))
        assertNull("credits without a start", CrowdRules.sane("credits", null, 2_990_000, d))
        assertEquals("credits to the end", seg("credits", 2900.0, 3000.0), CrowdRules.sane("credits", 2_900_000, null, d))
        assertEquals("a little past the end ends with the file", seg("credits", 2900.0, 3000.0), CrowdRules.sane("credits", 2_900_000, 3_060_000, d))
        assertNull("far past the end: another cut of the film", CrowdRules.sane("credits", 2_900_000, 3_400_000, d))
        assertNull("too short for a button", CrowdRules.sane("recap", 10_000, 13_000, d))
        assertNull("the site's way to say there is none", CrowdRules.sane("recap", null, null, d)); assertNull(CrowdRules.sane("preview", 0, 0, d))
        assertNull("a kind nobody knows", CrowdRules.sane("advert", 10_000, 40_000, d))
        assertNull("a file of unknown length", CrowdRules.sane("intro", 10_000, 40_000, 0.0))
        assertNull("negative", CrowdRules.sane("intro", -5_000, 40_000, d))
        assertEquals(seg("preview", 2950.0, 3000.0), CrowdRules.sane("preview", 2_950_000, null, d))
    }

    @Test fun anAnswerWithUnknownOrBrokenFieldsIsReadAsFarAsItGoes() {
        val odd = obj("""{"tvdb_id":1,"new_field":[1,2],"intro":[{"start_ms":"x","end_ms":60000},{"start_ms":30000.0,"end_ms":90000,"confidence":0.9},"junk",{"end_ms":null}],"recap":{"start_ms":0},"credits":null,"preview":[{"start_ms":2950000}]}""")
        assertEquals(listOf(seg("intro", 0.0, 60.0), seg("intro", 30.0, 90.0), seg("preview", 2950.0, 3000.0)), CrowdRules.read(odd, 3000.0))
        assertTrue(CrowdRules.read(obj("{}"), 3000.0).isEmpty())
    }

    @Test fun silosMarksAlwaysWinAndTheCrowdFillsTheGaps() {
        val crowd = listOf(seg("recap", 0.0, 25.0), seg("intro", 30.0, 90.0), seg("credits", 2900.0, 3000.0))
        assertEquals("nothing from Silo: all of the crowd's", crowd, CrowdRules.fill(emptyList(), null, crowd))
        val own = listOf(seg("intro", 40.0, 100.0))
        assertEquals("Silo's intro stays, the crowd's intro goes, and its recap too: it runs into nothing of Silo's, so it stays",
            listOf(seg("recap", 0.0, 25.0), seg("intro", 40.0, 100.0), seg("credits", 2900.0, 3000.0)), CrowdRules.fill(own, null, crowd))
        assertEquals("a crowd range that runs into one of Silo's is left out", listOf(seg("intro", 20.0, 100.0), seg("credits", 2900.0, 3000.0)), CrowdRules.fill(listOf(seg("intro", 20.0, 100.0)), null, crowd))
        assertEquals("Silo's single credits range counts as its credits", own, CrowdRules.fill(own, TimeRange(2800.0, 3000.0), listOf(seg("credits", 2900.0, 3000.0))))
        assertTrue("the very same list when the crowd adds nothing", CrowdRules.fill(own, null, emptyList()) === own)
        assertEquals("recap, credits", CrowdRules.added(own, null, crowd)); assertEquals("", CrowdRules.added(own, TimeRange(2800.0, 3000.0), listOf(seg("intro", 1.0, 30.0))))
    }

    @Test fun theCrowdIsAskedOnlyWhereSiloLeftAGap() {
        assertTrue(CrowdRules.needed(emptyList(), null))
        assertTrue("no credits", CrowdRules.needed(listOf(seg("intro", 1.0, 30.0)), null))
        assertTrue("no intro", CrowdRules.needed(listOf(seg("recap", 1.0, 30.0)), TimeRange(2900.0, 3000.0)))
        assertFalse(CrowdRules.needed(listOf(seg("intro", 1.0, 30.0)), TimeRange(2900.0, 3000.0)))
        assertFalse(CrowdRules.needed(listOf(seg("intro", 1.0, 30.0), seg("credits", 2900.0, 3000.0)), null))
        assertTrue("an empty range is no mark", CrowdRules.needed(listOf(seg("intro", 30.0, 30.0), seg("credits", 2900.0, 3000.0)), null))
    }

    @Test fun marksAreKeptForAMonthAndNothingKnownForADay() = runBlocking {
        val shelf = Shelf(); var body = episode; var code = 200
        val net = Net { Triple(code, body, emptyMap()) }
        val ask = CrowdRules.ask(ep, series, 3480.0)!!
        site(net, shelf).marks(ask)
        val again = site(net, shelf)
        assertEquals(2, again.marks(ask).size); assertEquals(1, net.asked.size)
        now += IntroDb.KEEP_MS - 1; again.marks(ask); assertEquals(1, net.asked.size)
        now += 1; code = 404; body = """{"error":"media not found for provided tmdb_id","code":"media_not_found"}"""
        assertTrue(again.marks(ask).isEmpty()); assertEquals(2, net.asked.size)
        assertTrue(site(net, shelf).marks(ask).isEmpty()); assertEquals("nothing known is kept too", 2, net.asked.size)
        now += 86_400_000; again.marks(ask); assertEquals("for a day", 3, net.asked.size)
        assertEquals("another cut of the film is another question", 4, again.marks(ask.copy(seconds = 3700.0)).size.let { net.asked.size })
    }

    @Test fun aFailureIsNotKeptAndAPauseIsHonoured() = runBlocking {
        var code = 500; var head = emptyMap<String, String>()
        val net = Net { Triple(code, """{"error":"Failed to resolve episode mapping"}""", head) }
        val s = site(net); val ask = CrowdRules.ask(ep, series, 3480.0)!!
        assertTrue(s.marks(ask).isEmpty()); s.marks(ask); assertEquals("asked again: an error is no answer", 2, net.asked.size)
        code = 429; head = mapOf("Retry-After" to "10")
        s.marks(ask); s.marks(ask); s.marks(ask.copy(episode = 2)); assertEquals(3, net.asked.size)
        now += 10_000; code = 200
        s.marks(ask); assertEquals(4, net.asked.size)
        assertTrue(site(Net { null }).marks(ask).isEmpty())
    }

    @Test fun aBrokenFileHarmsNothing() = runBlocking {
        val ask = CrowdRules.ask(ep, series, 3480.0)!!
        val shelf = Shelf().apply { t = "junk\n${ask.key}|x\n${ask.key}|$now|intro:1000:31000|advert:5:9000|intro:9:1|credits:a:b\n" }
        assertEquals(listOf(seg("intro", 1.0, 31.0)), site(Net { null }, shelf).marks(ask))
    }

    @Test fun theHolderAsksOnlyWhenThereIsAGapAndNeverInTheDemo() = runBlocking {
        val net = Net { r -> Triple(200, movie, emptyMap()) }
        val data = TitleData(net, { Shelf() }, "App/1")
        val demo = DemoCatalog()
        val film = demo.item("m3")
        val got = data.crowdMarks(demo, film, emptyList(), null, film.totalSeconds, demo = true)
        assertEquals(listOf("intro", "credits"), got.map { it.kind }); assertTrue("the demo asks nobody", net.asked.isEmpty())
        assertEquals(film.totalSeconds, got.last().end, 0.001)
        assertTrue(data.crowdMarks(demo, film, listOf(seg("intro", 1.0, 30.0)), TimeRange(5000.0, 5400.0), film.totalSeconds, demo = true).isEmpty())
        // Outside the demo a film without a number asks nobody, and one with a number asks once.
        assertTrue(data.crowdMarks(demo, film, emptyList(), null, 8164.2, demo = false).isEmpty()); assertTrue(net.asked.isEmpty())
        val known = Item("x", "movie", "A Film", tmdbId = "603")
        assertEquals(2, data.crowdMarks(demo, known, emptyList(), null, 8164.2, demo = false).size); assertEquals(1, net.asked.size)
        assertTrue("a file of unknown length asks nobody", data.crowdMarks(demo, known, emptyList(), null, 0.0, demo = false).isEmpty())
    }
}
