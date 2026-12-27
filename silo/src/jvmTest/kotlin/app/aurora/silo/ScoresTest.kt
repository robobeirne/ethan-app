package app.aurora.silo

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoresTest {
    private val all = """{"title":"A Film","ids":{"imdb":"tt1","tmdb":603},"ratings":[
        {"source":"imdb","value":8.7,"score":87,"votes":10},{"source":"metacritic","value":73,"score":73},{"source":"metacriticuser","value":8.9,"score":89},
        {"source":"trakt","value":87,"score":87},{"source":"tomatoes","value":83,"score":83},{"source":"popcorn","value":85,"score":85},{"source":"tmdb","value":82,"score":82},
        {"source":"letterboxd","value":4.2,"score":84},{"source":"rogerebert","value":3.5,"score":88},{"source":"myanimelist","value":8.65,"score":87},{"source":"anilist","value":86,"score":86},
        {"source":"somewhere","value":1,"score":10}]}"""

    /** Answers from [say], and remembers each question. */
    private class Net(val say: (SiloRequest) -> Triple<Int, String, Map<String, String>>?) : SiloTransport {
        val asked = mutableListOf<SiloRequest>()
        override suspend fun send(request: SiloRequest): SiloResponse {
            asked += request
            val (c, b, h) = say(request) ?: throw java.io.IOException("no net for ${request.url}")
            return object : SiloResponse {
                override val code = c
                override fun header(name: String) = h[name]
                override fun string() = b
                override fun read(buffer: ByteArray) = -1
                override fun close() {}
            }
        }
    }
    private fun film(id: String? = "603", type: String = "movie", ratings: List<ExternalRating> = emptyList()) = Item("m", type, "A Film", tmdbId = id, ratings = ratings)
    private var now = 1_000_000_000_000L
    private fun book(net: Net, shelf: ScoreShelf = Shelf()) = MdbList(net, shelf) { now }

    @Test fun allElevenAreReadAndWrittenAsTheirSitesWriteThem() = runBlocking {
        val net = Net { Triple(200, all, emptyMap()) }
        val got = scoresOf(film(), book(net).scores(film(), "k y"))
        assertEquals(listOf("IMDb 8.7", "MyAnimeList 8.65", "AniList 86%", "RT critics 83%", "RT audience 85%", "Metacritic 73", "Metacritic users 8.9", "Letterboxd 4.2", "Roger Ebert 3.5", "Trakt 87%", "TMDB 8.2"),
            got.map { (s, r) -> "${s.tag} ${r.display}" })
        assertEquals("https://api.mdblist.com/tmdb/movie/603/?apikey=k%20y", net.asked.single().url)
    }

    @Test fun aTitleIsAskedForOnceAWeek() = runBlocking {
        val shelf = Shelf()
        val net = Net { Triple(200, all, emptyMap()) }
        book(net, shelf).scores(film(), "k"); val again = book(net, shelf)
        assertEquals("8.65", again.scores(film(), "k").first { it.source == "myanimelist" }.display); assertEquals(1, net.asked.size)
        now += MdbList.KEEP_MS; again.scores(film(), "k"); assertEquals(2, net.asked.size)
        again.scores(film(type = "series"), "k"); assertEquals("https://api.mdblist.com/tmdb/show/603/?apikey=k", net.asked.last().url)
    }

    @Test fun aSpentDayAsksNothingMore() = runBlocking {
        val net = Net { Triple(429, "{}", mapOf("Retry-After" to "3600")) }
        val b = book(net)
        assertTrue(b.scores(film(), "k").isEmpty()); b.scores(film("604"), "k"); assertEquals(1, net.asked.size)
        now += 3_600_000; b.scores(film(), "k"); assertEquals(2, net.asked.size)
    }

    @Test fun aniListIsAskedItselfForAJapaneseSeries() = runBlocking {
        val net = Net { r -> if ("anilist" in r.url) Triple(200, """{"data":{"Media":{"averageScore":86}}}""", emptyMap()) else Triple(200, """{"ids":{"mal":1},"ratings":[{"source":"imdb","value":8.9,"score":89}]}""", emptyMap()) }
        assertEquals(listOf("imdb", "anilist"), book(net).scores(film(type = "series"), "k").map { it.source })
        val sent = net.asked.last()
        assertEquals("POST", sent.method); assertTrue("\"m\":1" in sent.body!!.decodeToString())
        assertTrue("the key goes to MDBList alone", "k" !in sent.url.substringAfter("anilist.co"))
    }

    @Test fun nothingIsAskedWithoutAKeyOrANumber() = runBlocking {
        val net = Net { null }
        val b = book(net)
        b.scores(film(), ""); b.scores(film(null), "k"); b.scores(film(type = "episode"), "k"); assertTrue(net.asked.isEmpty())
        assertTrue(b.scores(film(), "k").isEmpty())
        assertEquals("imdb/movie/tt0133093", MdbList.keyOf(Item("m", "movie", imdbId = "tt0133093")))
        assertNull(MdbList.keyOf(Item("m", "movie", imdbId = "tt01/../x")))
    }

    @Test fun aKeyIsTriedBeforeItIsKept() = runBlocking {
        assertEquals(KeyAnswer.Refused, book(Net { Triple(401, "{}", emptyMap()) }).check("k"))
        assertEquals(KeyAnswer.NoAnswer, book(Net { null }).check("k"))
        assertEquals(KeyAnswer.SpentToday, book(Net { Triple(429, "{}", emptyMap()) }).check("k"))
        assertEquals(KeyAnswer.Good("someone", 1000, 988), book(Net { Triple(200, """{"username":"someone","api_requests":1000,"api_requests_count":12}""", emptyMap()) }).check(" k "))
    }

    @Test fun silosOwnScoresFillTheGapsAndTheChoiceHolds() {
        val own = listOf(ExternalRating("imdb", "IMDb", 80.0, "8.0"), ExternalRating("metacriticuser", "Users", 70.0, "7.0"), ExternalRating("tmdb", "TMDB", 71.0, "7.1"))
        assertEquals("without MDBList TMDB steps back", listOf("8.0", "7.0"), scoresOf(film(ratings = own)).map { it.second.display })
        val more = listOf(ScoreSource.Imdb.rating(81.0)!!)
        assertEquals(listOf("8.1", "7.0", "7.1"), scoresOf(film(ratings = own), more).map { it.second.display })
        assertEquals(listOf("8.1"), scoresOf(film(ratings = own), more, ScoreSource.chosen("imdb,trakt")).map { it.second.display })
        assertEquals("imdb,trakt", ScoreSource.save(ScoreSource.chosen("trakt, imdb,nothing")))
        assertNull(ScoreSource.Imdb.rating(0.0))
    }

    @Test fun aValueOnAnotherScaleIsSetRight() {
        fun one(s: String) = MdbList.ratingsIn(SiloJson.parseToJsonElement("""{"ratings":[$s]}""") as kotlinx.serialization.json.JsonObject).singleOrNull()?.display
        assertEquals("4.1", one("""{"source":"letterboxd","value":8.2,"score":82}"""))
        assertEquals("8.2", one("""{"source":"tmdb","value":82}"""))
        assertNull(one("""{"source":"imdb","value":null,"score":null}""")); assertNull(one("""{"source":"imdb","value":0,"score":0}"""))
    }
}

private class Shelf : ScoreShelf { var t: String? = null; override fun read() = t; override fun write(text: String?) { t = text } }
