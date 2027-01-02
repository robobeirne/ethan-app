package app.aurora.silo.discover

import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvMazeTest {
    /** Answers from [say], and remembers each question. */
    private class Net(val say: (SiloRequest) -> Triple<Int, String, Map<String, String>>?) : SiloTransport {
        val asked = mutableListOf<SiloRequest>()
        override suspend fun send(request: SiloRequest): SiloResponse {
            asked += request
            val (c, b, h) = say(request) ?: throw java.io.IOException("no net")
            return object : SiloResponse {
                override val code = c
                override fun header(name: String) = h[name]
                override fun string() = b
                override fun read(buffer: ByteArray) = -1
                override fun close() {}
            }
        }
    }

    // The shape TVmaze answers in, cut down from a real answer: a special has a type of its own, an announced episode no day.
    private val episodes = """[
        {"id":1,"name":"Pilot","season":1,"number":1,"type":"regular","airdate":"2008-01-20","airtime":"22:00","runtime":60,"rating":{"average":8.2}},
        {"id":2,"name":"Two","season":1,"number":2,"type":"regular","airdate":"2008-01-27"},
        {"id":3,"name":"Behind the scenes","season":1,"number":null,"type":"insignificant_special","airdate":"2008-02-01"},
        {"id":4,"name":"Three","season":1,"number":3,"type":"regular","airdate":"2027-03-01"},
        {"id":5,"name":"TBA","season":2,"number":1,"type":"regular","airdate":""},
        {"id":6,"name":"Odd","season":1,"number":2,"type":"regular","airdate":"2008-01-27"},
        "noise", {"season":"x"}]"""

    private fun redirecting() = Net { r ->
        when {
            "/lookup/shows" in r.url -> Triple(301, "null", mapOf("Location" to "https://api.tvmaze.com/shows/169"))
            r.url.endsWith("/shows/169/episodes") -> Triple(200, episodes, emptyMap())
            else -> Triple(404, "{}", emptyMap())
        }
    }
    private var now = 1_800_000_000_000L
    private val today = LocalDate(2027, 1, 1)

    @Test fun aSeriesIsLookedUpByItsImdbNumberAndItsEpisodesRead() = runBlocking {
        val net = redirecting()
        val g = TvMaze(net) { now }.guide(" tt0903747 ")
        assertNotNull(g)
        assertEquals(listOf("https://api.tvmaze.com/lookup/shows?imdb=tt0903747", "https://api.tvmaze.com/shows/169/episodes"), net.asked.map { it.url })
        assertEquals("a special and a repeat are left out", listOf(1 to 1, 1 to 2, 1 to 3, 2 to 1), g!!.episodes.map { it.season to it.number })
        assertEquals(listOf(1, 2), g.aired(1, today))
        assertTrue("an episode with no day has not aired", g.aired(2, today).isEmpty())
        assertEquals(listOf(1, 2, 3), g.aired(1, LocalDate(2027, 3, 1)))
    }

    @Test fun nothingButTheNumberLeavesTheDevice() = runBlocking {
        val net = redirecting()
        TvMaze(net) { now }.guide("tt0903747")
        net.asked.forEach { r ->
            assertEquals("GET", r.method)
            assertNull(r.body)
            assertEquals("no key, no token, no name", listOf("Accept" to "application/json"), r.headers)
            assertTrue(r.url.startsWith("https://api.tvmaze.com/"))
        }
    }

    @Test fun aTransportThatFollowsTheRedirectHandsOverTheShowItself() = runBlocking {
        val net = Net { r -> if ("/lookup/" in r.url) Triple(200, """{"id":82,"name":"A Show"}""", emptyMap()) else if (r.url.endsWith("/shows/82/episodes")) Triple(200, episodes, emptyMap()) else null }
        assertEquals(4, TvMaze(net) { now }.guide("tt0944947")!!.episodes.size)
    }

    @Test fun theAnswerIsKeptOnTheDeviceForAWeek() = runBlocking {
        val shelf = ScoreShelf.Memory()
        val net = redirecting()
        val first = TvMaze(net, shelf) { now }
        first.guide("tt0903747")
        first.guide("tt0903747")
        assertEquals("the second look asks nobody", 2, net.asked.size)
        // The app starts again: the file answers.
        now += 6 * 86_400_000L
        val kept = TvMaze(net, shelf) { now }.guide("tt0903747")!!
        assertEquals(2, net.asked.size)
        assertEquals(listOf(1, 2), kept.aired(1, today))
        assertEquals("an episode with no day comes back without one", null, kept.episodes.single { it.season == 2 }.airdate)
        now += 2 * 86_400_000L
        TvMaze(net, shelf) { now }.guide("tt0903747")
        assertEquals("after a week it is read afresh", 4, net.asked.size)
    }

    @Test fun aSeriesTvmazeDoesNotKnowIsAskedForOnceADay() = runBlocking {
        val shelf = ScoreShelf.Memory()
        val net = Net { Triple(404, """{"name":"Not Found","status":404}""", emptyMap()) }
        assertNull(TvMaze(net, shelf) { now }.guide("tt0000001"))
        assertNull(TvMaze(net, shelf) { now }.guide("tt0000001"))
        assertEquals(1, net.asked.size)
        now += 86_400_000L + 1
        assertNull(TvMaze(net, shelf) { now }.guide("tt0000001"))
        assertEquals(2, net.asked.size)
    }

    @Test fun noNumberNoQuestion() = runBlocking {
        val net = redirecting()
        val t = TvMaze(net) { now }
        listOf(null, "", "603", "tt", "ttabc", "tt123&x=1", "nm0000001").forEach { assertNull("$it", t.guide(it)) }
        assertTrue(net.asked.isEmpty())
    }

    @Test fun noAnswerAndBadAnswersAreNoGuideAndAreNotKept() = runBlocking {
        val dead = Net { null }
        val t = TvMaze(dead) { now }
        assertNull(t.guide("tt0000005")); assertNull(t.guide("tt0000005"))
        assertEquals("asked again the next time: nothing was learnt", 2, dead.asked.size)
        val broken = Net { r -> if ("/lookup/" in r.url) Triple(301, "", mapOf("Location" to "https://api.tvmaze.com/shows/7")) else Triple(200, "<html>", emptyMap()) }
        assertNull(TvMaze(broken) { now }.guide("tt0000005"))
        val error = Net { r -> if ("/lookup/" in r.url) Triple(500, "{}", emptyMap()) else null }
        assertNull(TvMaze(error) { now }.guide("tt0000005"))
        assertEquals(1, error.asked.size)
    }

    @Test fun askedToSlowDownItKeepsQuietForAMinute() = runBlocking {
        val net = Net { Triple(429, "", emptyMap()) }
        val t = TvMaze(net) { now }
        assertNull(t.guide("tt0000005")); assertNull(t.guide("tt0000006"))
        assertEquals(1, net.asked.size)
        now += 61_000
        assertNull(t.guide("tt0000006"))
        assertEquals(2, net.asked.size)
    }

    @Test fun turnedOffItForgetsWhatItRead() = runBlocking {
        val shelf = ScoreShelf.Memory()
        val net = redirecting()
        val t = TvMaze(net, shelf) { now }
        t.guide("tt0903747")
        assertNotNull(shelf.read())
        t.forget()
        assertNull(shelf.read())
        t.guide("tt0903747")
        assertEquals(4, net.asked.size)
    }

    @Test fun theGuideFitsOnlyALibraryNumberedTheSameWay() {
        val g = EpisodeGuide((1..10).map { AiredEpisode(1, it, "2020-01-01") })
        assertTrue(g.fits(1, setOf(1, 2, 10)))
        assertTrue("no number past the guide's last", !g.fits(1, setOf(1, 11)))
        assertTrue("a season it does not know", !g.fits(2, setOf(1)))
        assertTrue("held numbers it knows none of", !EpisodeGuide(listOf(AiredEpisode(1, 5, null))).fits(1, setOf(1)))
    }
}
