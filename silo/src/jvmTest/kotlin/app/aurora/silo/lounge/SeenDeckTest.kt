package app.aurora.silo.lounge

import app.aurora.silo.DemoCatalog
import app.aurora.silo.ExternalRating
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.UserState
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeenDeckTest {
    private fun film(id: String, year: Int? = 2010, imdb: Double? = 7.0, state: UserState? = null, at: Double? = null, places: Int = 1, rating: Int? = null) =
        Item(id, type = "movie", title = id, year = year, ratingImdb = imdb, userState = state, positionSeconds = at, userRating = rating,
            ratings = (1..places).map { ExternalRating("s$it", "S$it", 70.0, "7") })

    @Test fun theDeckHoldsOnlyWhatTheProfileHasSaidNothingAbout() {
        val titles = listOf(
            film("open"), film("seen", state = UserState(played = true)), film("begun", at = 600.0), film("listed", state = UserState(inWatchlist = true)),
            film("turned-down", state = UserState(notInterested = true)), film("rated", rating = 8), Item("ep", type = "episode"), film("open"),
        )
        assertEquals(listOf("open"), SeenDeck.deal(titles, emptyList(), 2027).map { it.id })
        assertTrue(SeenDeck.deal(emptyList(), emptyList(), 2027).isEmpty())
    }

    @Test fun wellKnownAndOlderFilmsComeFirst() {
        val classic = film("classic", year = 1994, imdb = 8.8, places = 4)
        val recent = film("recent", year = 2026, imdb = 8.8, places = 4)
        val obscure = film("obscure", year = 1994, imdb = 5.1, places = 1)
        val unscored = film("unscored", year = null, imdb = null, places = 0)
        assertEquals(listOf("classic", "recent", "obscure", "unscored"), SeenDeck.deal(listOf(unscored, obscure, recent, classic), emptyList(), 2027).map { it.id })
        assertTrue(SeenDeck.known(classic, 2027) > SeenDeck.known(recent, 2027))
        // A film dated after this year is not "older than nothing".
        assertTrue(SeenDeck.known(film("ahead", year = 2031), 2027) < SeenDeck.known(film("old", year = 2001), 2027))
    }

    @Test fun aSittingIsThirtyCardsAndSkippedCardsWaitAtTheBack() {
        val titles = (1..80).map { film("f%02d".format(it), imdb = 9.0 - it * 0.05) }
        val first = SeenDeck.deal(titles, emptyList(), 2027)
        assertEquals(30, first.size)
        assertEquals("f01", first.first().id)
        val again = SeenDeck.deal(titles, listOf("f02", "f01"), 2027, size = 80)
        assertEquals("f03", again.first().id)
        assertEquals(listOf("f02", "f01"), again.takeLast(2).map { it.id })
    }

    @Test fun answersMoveOnAndTheLastCanBeTakenBack() {
        var s = Sitting(listOf(film("a"), film("b"), film("c")))
        assertEquals("a", s.card?.id); assertEquals("b", s.next?.id); assertNull(s.last); assertNull(s.due)
        s = s.answer(Swipe.Seen)
        assertEquals("b", s.card?.id); assertEquals("a", s.last?.item?.id); assertNull("the last answer is held back", s.due)
        s = s.answer(Swipe.MyList)
        assertEquals("a", s.due?.item?.id); assertEquals(Swipe.Seen, s.due?.swipe)
        s = s.undo()
        assertEquals("b", s.card?.id); assertEquals(1, s.answers.size)
        s = s.answer(Swipe.NotForMe).answer(Swipe.Skip)
        assertTrue(s.over); assertNull(s.card)
        assertEquals("the sitting is over: no card takes another answer", 3, s.answer(Swipe.Seen).answers.size)
        assertEquals("1 seen, 1 not for you", s.summary)
        assertEquals(s.answers.size, Sitting(emptyList()).undo().answers.size + 3)
    }

    @Test fun theClosingCardCountsInPlainWords() {
        var s = Sitting((1..20).map { film("f$it") })
        repeat(12) { s = s.answer(Swipe.Seen) }; repeat(5) { s = s.answer(Swipe.MyList) }; repeat(3) { s = s.answer(Swipe.NotForMe) }
        assertEquals("12 seen, 5 for My List, 3 not for you", s.summary)
        var none = Sitting(listOf(film("a"), film("b")))
        repeat(2) { none = none.answer(Swipe.Skip) }
        assertEquals("Nothing marked this time", none.summary)
    }

    @Test fun skippedCardsAreRememberedAndAnsweredOnesForgotten() {
        var s = Sitting(listOf(film("a"), film("b"), film("c")))
        s = s.answer(Swipe.Skip).answer(Swipe.Seen).answer(Swipe.Skip)
        assertEquals(listOf("x", "a", "c"), SeenDeck.remember(listOf("b", "x", "a"), s))
        val many = (1..SeenDeck.KEPT + 50).map { "id$it" }
        assertEquals(SeenDeck.KEPT, SeenDeck.remember(many, Sitting(emptyList())).size)
        assertEquals("id${SeenDeck.KEPT + 50}", SeenDeck.remember(many, Sitting(emptyList())).last())
    }

    @Test fun eachAnswerReachesSiloAsWhatItMeans() = runBlocking {
        val demo = DemoCatalog(0)
        val cards = SeenDeck.deal(SeenDeck.shelf(demo), emptyList(), 2027)
        assertTrue(cards.size >= 4)
        assertTrue(cards.none { it.played || it.userState?.inWatchlist == true })
        val (seen, listed, passed, skipped) = cards
        SeenDeck.send(demo, Answer(seen, Swipe.Seen)); SeenDeck.send(demo, Answer(listed, Swipe.MyList))
        SeenDeck.send(demo, Answer(passed, Swipe.NotForMe)); SeenDeck.send(demo, Answer(skipped, Swipe.Skip))
        assertTrue(demo.item(seen.id).played)
        assertNull("a mark is no resume point: nothing joins Continue Watching", demo.item(seen.id).progress)
        assertTrue(demo.item(listed.id).userState!!.inWatchlist)
        // Not for me keeps the film in the library: its page still opens.
        assertTrue(demo.item(passed.id).userState!!.notInterested)
        assertFalse(demo.item(skipped.id).let { it.played || it.userState!!.inWatchlist || it.userState!!.notInterested })
        // None of the three comes up at the next sitting; the skipped one may.
        val next = SeenDeck.deal(SeenDeck.shelf(demo), emptyList(), 2027).map { it.id }
        assertTrue(listOf(seen.id, listed.id, passed.id).none { it in next })
    }

    @Test fun aMarkByHandIsNoPlayInTheYear() {
        val utc = TimeZone.of("UTC")
        fun at(id: String, source: String?) = film(id).copy(watch = HistoryWatch(id, "2026-05-0${id.length}T20:00:00Z", 0.0, true, source))
        val history = listOf(at("a", "playback"), at("bb", "manual"), at("ccc", null), at("dddd", "import"))
        assertEquals(listOf("dddd", "ccc", "a"), plays(history, utc).map { it.item.id })
    }
}
