package app.aurora.silo.lounge

import app.aurora.silo.Chapter
import app.aurora.silo.CrewMember
import app.aurora.silo.Item
import app.aurora.silo.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class CinemaTest {
    private fun film(id: String, title: String = "Film $id", genres: List<String> = listOf("Drama"), year: Int = 2015, runtime: Int = 100, imdb: Double? = 7.0,
                     keywords: List<String> = emptyList(), director: String? = null, lang: String = "en", tagline: String? = null, overview: String? = null) =
        Item(id, type = "movie", title = title, genres = genres, year = year, runtime = runtime, ratingImdb = imdb, keywords = keywords, originalLanguage = lang,
            crew = listOfNotNull(director?.let { CrewMember(it, "Director") }), tagline = tagline, overview = overview, backdropUrl = "/$id-wide.jpg", contentRating = "15")

    private fun library(n: Int = 40) = (1..n).map { i ->
        film("f$i", genres = listOf(listOf("Thriller"), listOf("Comedy"), listOf("Drama"), listOf("Action"))[i % 4], year = 1980 + i, runtime = 85 + i, imdb = 6.0 + (i % 5) * 0.5,
            director = "Director ${i % 6}", tagline = "Tagline number $i here", overview = "A long enough description of what happens in this particular story, number $i of many.")
    }

    // ---- Channels

    @Test fun channelsNeedSixFilmsWithAKnownLength() {
        val films = library()
        val channels = Channels.build(films)
        assertTrue(channels.isNotEmpty())
        assertTrue(channels.all { it.films.size >= Channels.MIN_FILMS })
        assertEquals("Everything", channels.last().name)
        assertEquals((1..channels.size).toList(), channels.map { it.number })
        val half = films.first().copy(positionSeconds = 600.0)
        assertTrue(Channels.build(listOf(half) + films.drop(1)).last().films.any { it.id == half.id })
        val unknown = films.first().copy(runtime = null)
        assertFalse(Channels.build(listOf(unknown) + films.drop(1)).last().films.any { it.id == unknown.id })
        assertTrue(Channels.build(films.take(5)).isEmpty())
    }

    @Test fun everyScreenFindsTheSameFilmAtTheSameSecond() {
        val ch = Channels.build(library()).first { it.id == "all" }
        val at = 1_797_000_000L
        val a = Channels.tune(ch, at)!!
        val b = Channels.tune(ch, at)!!
        assertEquals(a.now.item.id, b.now.item.id)
        assertEquals(a.offsetSeconds, b.offsetSeconds)
        assertTrue(a.now.start <= at && at < a.now.end)
        assertEquals(a.now.end, a.next.start)
        // A second later the film is the same, one second further in.
        val c = Channels.tune(ch, at + 1)!!
        if (at + 1 < a.now.end) { assertEquals(a.now.item.id, c.now.item.id); assertEquals(a.offsetSeconds + 1, c.offsetSeconds) }
        // At the end, the film the guide promised starts.
        assertEquals(a.next.item.id, Channels.tune(ch, a.now.end)!!.now.item.id)
    }

    @Test fun theGuideRunsOnWithoutGapsAcrossATurn() {
        val ch = Channels.build(library(8)).last()
        val guide = Channels.guide(ch, 1_797_000_000L, count = 20)
        assertEquals(20, guide.size)
        guide.zipWithNext().forEach { (a, b) -> assertEquals(a.end, b.start); assertFalse(a.item.id == b.item.id) }
    }

    @Test fun joiningStartsFromTheTopInTheFirstMinutesAndWaitsAtTheEnd() {
        val ch = Channels.build(library()).last()
        val t = Channels.tune(ch, 1_797_000_000L)!!
        assertEquals(0.0, Channels.joinAt(Channels.tune(ch, t.now.start + 30)!!)!!, 0.0)
        assertEquals(600.0, Channels.joinAt(Channels.tune(ch, t.now.start + 600)!!)!!, 0.0)
        assertNull(Channels.joinAt(Channels.tune(ch, t.now.end - 60)!!))
    }

    @Test fun channelUpAndDownWrapRound() {
        val chans = Channels.build(library())
        assertEquals(chans.first().id, Channels.neighbour(chans, chans.last().id, up = true)!!.id)
        assertEquals(chans.last().id, Channels.neighbour(chans, chans.first().id, up = false)!!.id)
    }

    // ---- Stinger, intermission, sleep, times

    @Test fun stingersComeFromKeywords() {
        assertEquals(Stinger.None, Stinger.of(film("a")))
        assertEquals(Stinger.After, Stinger.of(film("a", keywords = listOf("heist", "aftercreditsstinger"))))
        assertEquals(Stinger.During, Stinger.of(film("a", keywords = listOf("DuringCreditsStinger"))))
        assertEquals(Stinger.Both, Stinger.of(film("a", keywords = listOf("duringcreditsstinger", "post-credits scene"))))
    }

    @Test fun onlyLongFilmsGetAnIntermissionAtTheChapterNearestTheMiddle() {
        assertNull(Intermission.at(149 * 60.0, emptyList()))
        assertEquals(5400.0, Intermission.at(10800.0, emptyList())!!, 0.0)
        val chapters = listOf(Chapter(0, "One", 0.0, 2000.0), Chapter(1, "Two", 2000.0, 5100.0), Chapter(2, "Three", 5100.0, 9000.0), Chapter(3, "Four", 9000.0, 10800.0))
        assertEquals(5100.0, Intermission.at(10800.0, chapters)!!, 0.0)
    }

    @Test fun theSleepTimerDimsOverItsLastSeconds() {
        assertEquals(0f, SleepTimer.dim(10 * 60_000L), 0f)
        assertEquals(1f, SleepTimer.dim(0), 0f)
        assertTrue(SleepTimer.dim(20_000L) in 0.4f..0.7f)
        assertEquals("15 minutes", SleepTimer.label(15 * 60_000L))
        assertEquals("1 minute", SleepTimer.label(20_000L))
    }

    @Test fun endTimeFollowsSpeed() {
        assertEquals("Ends 22:00", ShowTimes.endsAt(LocalTime.of(21, 0), 3600.0))
        assertEquals("Ends 21:40", ShowTimes.endsAt(LocalTime.of(21, 0), 3600.0, 1.5f))
        assertEquals("Ends 00:30", ShowTimes.endsAt(LocalTime.of(23, 30), 3600.0))
    }

    // ---- Second feature and blind ticket

    @Test fun theSecondFeatureSharesADirectorFirst() {
        val seen = film("seen", genres = listOf("Crime", "Thriller"), director = "Ana Ruiz")
        val same = film("same", genres = listOf("Romance"), director = "Ana Ruiz")
        val genre = film("genre", genres = listOf("Crime", "Thriller"))
        val (pick, why) = SecondFeature.pick(seen, listOf(genre, same))!!
        assertEquals("same", pick.id)
        assertEquals("Also directed by Ana Ruiz", why)
        assertEquals("genre", SecondFeature.pick(seen, listOf(genre))!!.first.id)
        assertNull(SecondFeature.pick(seen, listOf(film("far", genres = listOf("Musical"), year = 1950, imdb = 5.0))))
        assertNull(SecondFeature.pick(seen, listOf(same.copy(userState = UserState(played = true)))))
    }

    @Test fun aBlindTicketKeepsTheNameBack() {
        val films = library(20).map { it.copy(keywords = listOf("heist", "winter", "sequel", it.title.lowercase())) }
        val t = BlindTicket.draw(films, seed = 7)!!
        assertTrue(t.clues.none { it.contains(t.item.title, ignoreCase = true) })
        assertTrue(t.clues.any { it.startsWith("Rated") })
        assertTrue(t.clues.any { it == "Clues: heist, winter" })
        assertEquals(t.item.id, BlindTicket.draw(films, seed = 7)!!.item.id)
        assertFalse(t.item.id == BlindTicket.draw(films, seed = 7, n = 1)!!.item.id)
        assertNull(BlindTicket.draw(emptyList(), 1))
    }

    // ---- Quiz

    @Test fun aRoundAsksTenDifferentFilmsWithOneRightAnswerEach() {
        val round = Quiz.round(library(), seed = 42)
        assertEquals(Quiz.ROUND, round.size)
        assertEquals(round.size, round.map { it.about.id }.distinct().size)
        round.forEach { q ->
            assertEquals(4, q.choices.size)
            assertEquals(4, q.choices.distinct().size)
            assertTrue(q.answer in 0..3)
        }
        assertTrue(round.map { it.kind }.distinct().size >= 4)
        assertEquals(round.map { it.prompt + it.choices }, Quiz.round(library(), seed = 42).map { it.prompt + it.choices })
        assertTrue(Quiz.round(library(3), 1).isEmpty())
    }

    @Test fun quizAnswersAreTrue() {
        val films = library()
        Quiz.round(films, seed = 9, count = 10).forEach { q ->
            val right = q.choices[q.answer]
            when (q.kind) {
                QuizKind.Picture, QuizKind.Tagline, QuizKind.Plot -> assertEquals(q.about.title, right)
                QuizKind.Year -> assertEquals(q.about.year.toString(), right)
                QuizKind.Director -> assertEquals(q.about.crew.first().name, right)
                QuizKind.First -> assertTrue(q.choices.all { t -> films.first { it.title == t }.year!! >= q.about.year!! })
                QuizKind.Longest -> assertTrue(q.choices.all { t -> films.first { it.title == t }.totalSeconds <= q.about.totalSeconds })
            }
        }
    }

    @Test fun aPlotLineDoesNotNameItsFilm() {
        assertEquals("_____ returns to the _____ one last time.", Quiz.mask("Meridian returns to the Harbour one last time.", "Meridian Harbour"))
        assertEquals(200, Quiz.points(true, 20))
        assertEquals(100, Quiz.points(true, 0))
        assertEquals(0, Quiz.points(false, 20))
    }

    // ---- Time machine

    @Test fun theTimeMachineOpensOnTheBusiestYear() {
        val films = listOf(film("a", year = 1994), film("b", year = 1994), film("c", year = 2001))
        assertEquals(1994, TimeMachine.busiest(films, 2026))
        assertEquals(2026, TimeMachine.busiest(emptyList(), 2026))
        assertEquals(2026, TimeMachine.move(2026, 1, 2026))
        assertEquals(TimeMachine.FIRST, TimeMachine.move(TimeMachine.FIRST, -1, 2026))
        assertEquals("In cinemas: Film a, Film b and 1 more.", TimeMachine.headline(films))
        assertNotNull(TimeMachine.premieres(1994).rules.single())
    }

    @Test fun theHouseTakesTheProfilesName() {
        assertEquals("Alex's Cinema", House.name("name", "Alex"))
        assertEquals("Jess' Cinema", House.name("name", "Jess"))
        assertEquals("The Alex Picture House", House.name("picture", "Alex"))
        assertEquals("Home Cinema", House.name("name", " "))
        assertEquals("The Roxy", House.name("roxy", null))
        assertEquals(null, House.name("off", "Alex"))
        House.choices.filter { it != "off" }.forEach { assertTrue(House.name(it, "Alex") != null) }
    }
}
