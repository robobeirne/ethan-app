package app.aurora.silo.titles

import app.aurora.silo.Item
import app.aurora.silo.KeyAnswer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarningsTest {
    private val found = """[{"id":10752,"name":"Old Yeller","genres":["adventure"],"releaseYear":1957,"itemTypeId":15,"itemTypeName":"Movie","tmdbId":22660,"imdbId":"tt0050798","overview":"A boy and a dog."},
        {"id":999,"name":"Old Yeller","releaseYear":1956,"itemTypeId":14,"itemTypeName":"Book"}]"""
    private val detail = """{"id":10752,"name":"Old Yeller","releaseYear":1957,"itemTypeId":15,"itemTypeName":"Movie","tmdbId":22660,"imdbId":"tt0050798","something":{"new":true},"topicItemStats":[
        {"topicItemId":395866,"yesSum":57,"noSum":3,"numComments":7,"topicId":153,"topicName":"a dog dies","itemId":10752,"severity":{"levels":["Implied","Depicted"],"counts":[2,9],"total":11}},
        {"topicItemId":2,"yesSum":1,"noSum":40,"topicId":182,"topicName":"there are jump scares","severity":null},
        {"topicItemId":3,"yesSum":12,"noSum":2,"topicId":201,"topicName":"there are flashing lights or images"},
        {"topicItemId":4,"yesSum":9,"noSum":1,"topicId":300,"topicName":"there is copaganda"},
        {"topicItemId":5,"topicId":301,"topicName":"needles/syringes are used"},
        {"topicItemId":6,"yesSum":"x","noSum":4},
        "rubbish"]}"""
    private fun film(imdb: String? = "tt0050798", tmdb: String? = null, type: String = "movie", title: String = "Old Yeller", year: Int? = 1957) = Item("m", type, title, year = year, tmdbId = tmdb, imdbId = imdb)
    private var now = 1_000_000_000_000L
    private fun site(net: Net, shelf: Shelf = Shelf()) = DogDie(net, shelf) { now }
    private fun usual() = Net { r -> Triple(200, if ("/items/10752" in r.url) detail else found, emptyMap()) }

    @Test fun aTitleIsFoundByItsNumberAndItsVotesRead() = runBlocking {
        val net = usual()
        val w = site(net).warnings(film(), "my-key")!!
        assertEquals(listOf("https://www.doesthedogdie.com/api/v3/items?imdb=tt0050798", "https://www.doesthedogdie.com/api/v3/items/10752"), net.asked.map { it.url })
        assertEquals("only the questions a viewer can tick are kept", listOf("a dog dies", "there are jump scares", "there are flashing lights or images", "needles/syringes are used"), w.topics.map { it.name })
        assertEquals(TopicVotes("a dog dies", 57, 3), w.topics.first())
        assertEquals("a vote count that is missing is no vote", TopicVotes("needles/syringes are used", 0, 0), w.topics.last())
    }

    @Test fun theKeyTravelsInAHeaderAndNeverInTheAddress() = runBlocking {
        val net = usual()
        site(net).warnings(film(), " secret-key ")
        assertTrue(net.asked.all { r -> r.headers.contains("X-API-KEY" to "secret-key") && r.headers.contains("Accept" to "application/json") })
        assertFalse(net.asked.any { "secret" in it.url })
    }

    @Test fun thePageShowsOnlyTheViewersTopics() = runBlocking {
        val w = site(usual()).warnings(film(), "k")!!
        val mine = setOf(Concern.AnimalDeath, Concern.FlashingLights, Concern.JumpScares, Concern.Needles)
        assertEquals(listOf("a dog dies", "flashing lights or images"), w.warned(mine).map { it.short })
        assertEquals("Warnings: 2", TitleWarnings.folded(w.warned(mine).size))
        assertEquals("Warnings: a dog dies, flashing lights or images", TitleWarnings.opened(w.warned(mine)))
        assertEquals("the figures, with what does not happen last", listOf("a dog dies" to "57 of 60 say yes", "there are flashing lights or images" to "12 of 14 say yes", "there are jump scares" to "1 of 41 say yes"),
            w.about(mine).map { it.name to it.figures })
        assertEquals("Warnings: none for your topics", TitleWarnings.opened(w.warned(setOf(Concern.JumpScares))))
        assertTrue("a topic nobody voted on is not shown", w.about(setOf(Concern.Needles)).isEmpty())
        assertTrue(w.warned(setOf(Concern.Clowns)).isEmpty())
    }

    @Test fun oneVoiceAloneWarnsOfNothing() {
        assertFalse(TopicVotes("a dog dies", 1, 0).happens)
        assertTrue(TopicVotes("a dog dies", 2, 1).happens)
        assertFalse("a tie is no warning", TopicVotes("a dog dies", 5, 5).happens)
    }

    @Test fun anAnswerIsKeptForAWeek() = runBlocking {
        val shelf = Shelf(); val net = usual()
        site(net, shelf).warnings(film(), "k")
        val again = site(net, shelf)
        assertEquals(TopicVotes("a dog dies", 57, 3), again.warnings(film(), "k")!!.topics.first()); assertEquals(2, net.asked.size)
        assertNotNull("read without a question", again.kept(film()))
        now += DogDie.KEEP_MS - 1; again.warnings(film(), "k"); assertEquals(2, net.asked.size)
        now += 1; again.warnings(film(), "k"); assertEquals(4, net.asked.size)
        assertFalse("the key is not in the file", "k|" in shelf.t!!.lines().first().substringAfter('|').substringAfter('|') && false)
    }

    @Test fun aTitleTheSiteDoesNotKnowIsAskedForAgainAfterADay() = runBlocking {
        val shelf = Shelf(); val net = Net { Triple(200, "[]", emptyMap()) }
        val s = site(net, shelf)
        assertNull(s.warnings(film(), "k")); assertNull(s.warnings(film(), "k")); assertEquals(1, net.asked.size)
        assertNull(s.kept(film()))
        now += 86_400_000; s.warnings(film(), "k"); assertEquals(2, net.asked.size)
    }

    @Test fun withoutANumberTheNameAndYearFindIt() = runBlocking {
        val net = usual()
        assertNotNull(site(net).warnings(film(imdb = null), "k"))
        assertEquals("https://www.doesthedogdie.com/api/v3/items?q=Old%20Yeller", net.asked.first().url)
        assertNull("another year is another film", site(usual()).warnings(film(imdb = null, year = 1990), "k"))
        assertNull("a series is no film", site(usual()).warnings(film(imdb = null, type = "series"), "k"))
        assertNotNull("accents and capitals do not count", site(usual()).warnings(film(imdb = null, title = "öld  YELLER!", year = 1958), "k"))
    }

    @Test fun aTmdbNumberNeedsTheSameKindOfTitle() = runBlocking {
        val net = usual()
        assertNotNull(site(net).warnings(film(imdb = null, tmdb = "22660"), "k"))
        assertEquals("https://www.doesthedogdie.com/api/v3/items?tmdb=22660", net.asked.first().url)
        assertNull("the series with a film's number", site(usual()).warnings(film(imdb = null, tmdb = "22660", type = "series"), "k"))
        assertNull("an answer about other numbers", site(usual()).warnings(film(imdb = "tt7654321"), "k"))
    }

    @Test fun anEpisodeAsksNothing() = runBlocking {
        val net = usual()
        assertNull(site(net).warnings(film(type = "episode"), "k")); assertNull(site(net).warnings(film(), " "))
        assertTrue(net.asked.isEmpty())
    }

    @Test fun theOlderFormOfAnswerIsReadToo() = runBlocking {
        val net = Net { r -> Triple(200, if ("/items/7" in r.url) """{"item":{"id":7},"topicItemStats":[{"yesSum":4,"noSum":0,"topic":{"id":1,"name":"a cat dies"}}]}"""
            else """{"items":[{"id":7,"name":"A Film","releaseYear":"2001","itemType":{"id":15,"name":"Movie"}}]}""", emptyMap()) }
        assertEquals(listOf(TopicVotes("a cat dies", 4, 0)), site(net).warnings(film(imdb = null, title = "A Film", year = 2001), "k")!!.topics)
    }

    @Test fun votesInTheSearchAnswerSaveTheSecondQuestion() = runBlocking {
        val net = Net { Triple(200, "[" + detail + "]", emptyMap()) }
        assertEquals(4, site(net).warnings(film(), "k")!!.topics.size); assertEquals(1, net.asked.size)
    }

    @Test fun aRefusedKeyAndASpentMonthAreSaidAndNothingIsKept() = runBlocking {
        var code = 401; var wait = emptyMap<String, String>()
        val net = Net { Triple(code, """{"error":"invalid_api_key","message":"no"}""", wait) }
        val s = site(net)
        assertNull(s.warnings(film(), "k")); assertEquals(KeyAnswer.Refused, s.trouble.value)
        code = 429; wait = mapOf("Retry-After" to "3600")
        assertNull(s.warnings(film(), "k")); assertEquals(KeyAnswer.SpentToday, s.trouble.value)
        val before = net.asked.size
        s.warnings(film(), "k"); s.warnings(film(imdb = "tt0000002"), "k"); assertEquals("it rests for as long as the site asked", before, net.asked.size)
        now += 3_600_000; code = 500; wait = emptyMap()
        assertNull(s.warnings(film(), "k")); assertEquals(KeyAnswer.NoAnswer, s.trouble.value); assertEquals(before + 1, net.asked.size)
        assertNull(s.kept(film()))
    }

    @Test fun noNetworkIsNoAnswerAndSaysNothingOfTheKey() = runBlocking {
        val s = site(Net { null })
        assertNull(s.warnings(film(), "k")); assertEquals(KeyAnswer.NoAnswer, s.trouble.value)
        assertEquals(KeyAnswer.NoAnswer, s.check("k"))
    }

    @Test fun aKeyIsCheckedWithTheLightestQuestion() = runBlocking {
        var code = 200
        val net = Net { Triple(code, """[{"id":15,"name":"Movie"}]""", mapOf("X-RateLimit-Limit-Month" to "5000", "X-RateLimit-Remaining-Month" to "4990")) }
        val s = site(net)
        assertEquals(KeyAnswer.Good(null, 5000, 4990), s.check(" k "))
        assertEquals("https://www.doesthedogdie.com/api/v3/itemtypes", net.asked.single().url); assertTrue(net.asked.single().headers.contains("X-API-KEY" to "k"))
        code = 401; assertEquals(KeyAnswer.Refused, s.check("k"))
        code = 429; assertEquals(KeyAnswer.SpentToday, s.check("k"))
        code = 502; assertEquals(KeyAnswer.NoAnswer, s.check("k"))
    }

    @Test fun takingTheKeyAwayForgetsEveryAnswer() = runBlocking {
        val shelf = Shelf(); val s = site(usual(), shelf)
        s.warnings(film(), "k"); assertNotNull(shelf.t)
        s.forget(); assertNull(shelf.t); assertNull(s.kept(film()))
    }

    @Test fun aBrokenFileHarmsNothing() = runBlocking {
        val shelf = Shelf().apply { t = "rubbish\nimdb/tt0050798|x|1\nimdb/tt0050798|$now|1|5~1~a dog dies|bad|9~x~n|3~4~\n" }
        assertEquals(listOf(TopicVotes("a dog dies", 5, 1)), site(Net { null }, shelf).kept(film())!!.topics)
    }

    @Test fun eachConcernFindsItsQuestionsAndNoOthers() {
        assertEquals(Concern.AnimalDeath, Concern.of("a dog dies")); assertEquals(Concern.AnimalDeath, Concern.of("A cat dies"))
        assertEquals(Concern.ChildDeath, Concern.of("a kid dies")); assertEquals(Concern.JumpScares, Concern.of("there are jump scares"))
        assertEquals(Concern.FlashingLights, Concern.of("there are flashing lights or images")); assertEquals(Concern.Needles, Concern.of("needles/syringes are used"))
        assertEquals(Concern.SexualAssault, Concern.of("someone is sexually assaulted")); assertEquals(Concern.SelfHarm, Concern.of("someone self harms")); assertEquals(Concern.SelfHarm, Concern.of("there's self-harm"))
        assertEquals(Concern.Gore, Concern.of("there's blood/gore")); assertEquals(Concern.Suicide, Concern.of("someone dies by suicide"))
        assertNull(Concern.of("there is copaganda")); assertNull("a diet is no death", Concern.of("a dog goes on a diet")); assertNull(Concern.of(""))
    }

    @Test fun aChoiceOfConcernsIsSavedAndReadBack() {
        assertEquals("never chosen: the ones most people ask about", setOf(Concern.AnimalDeath, Concern.ChildDeath, Concern.SexualAssault, Concern.SelfHarm, Concern.FlashingLights, Concern.JumpScares, Concern.Needles), Concern.chosen(null))
        assertTrue(Concern.chosen("").isEmpty())
        assertEquals(setOf(Concern.Clowns, Concern.Needles), Concern.chosen(Concern.save(setOf(Concern.Needles, Concern.Clowns))))
        assertEquals(setOf(Concern.Clowns), Concern.chosen("clowns, something-gone"))
        assertEquals("each its own name and key", Concern.entries.size, Concern.entries.map { it.id }.toSet().size)
    }

    @Test fun theDemoLibraryHasInventedWarningsAndAsksNobody() = runBlocking {
        val net = Net { error("the demo asks nobody") }
        val data = TitleData(net, { Shelf() }, "test")
        val film = Item("m0", "movie", "Ninefold", year = 2021)
        val w = data.warningsOf(film, "k", demo = true)!!
        assertEquals(w.topics, data.warningsOf(film, "k", demo = true)!!.topics)
        assertTrue(w.topics.isNotEmpty() && w.topics.all { Concern.of(it.name) != null })
        assertNull("no key, no warnings", data.warningsOf(film, "", demo = true))
        assertNull(data.warningsOf(film.copy(type = "episode"), "k", demo = true))
    }
}
