package app.aurora.silo.title

import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.Person
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloException
import app.aurora.silo.UserState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class CastAgesTest {
    private val today = LocalDate(2027, 1, 1)
    private fun here(day: String) = Here(LocalDate.parse(day))

    @Test fun anAgeCountsTheBirthdayAndNotTheYear() {
        val born = LocalDate(1962, 7, 3)
        assertEquals(33, CastAges.age(born, LocalDate(1996, 7, 2)))
        assertEquals(34, CastAges.age(born, LocalDate(1996, 7, 3)))
        assertEquals(0, CastAges.age(born, LocalDate(1963, 7, 2)))
        assertNull(CastAges.age(born, LocalDate(1962, 7, 2)))
        // Born on 29 February: a year older on 1 March of a year without one.
        assertEquals(0, CastAges.age(LocalDate(2000, 2, 29), LocalDate(2001, 2, 28)))
        assertEquals(1, CastAges.age(LocalDate(2000, 2, 29), LocalDate(2001, 3, 1)))
    }

    @Test fun theLineSaysHereAndNow() {
        assertEquals("34 here, 64 now", CastAges.line(Life("1962-07-03"), here("1996-12-13"), today))
        assertEquals("64 now", CastAges.line(Life("1962-07-03"), null, today))
        // A time of day after the date, as a server may write it.
        assertEquals("34 here, 64 now", CastAges.line(Life("1962-07-03T00:00:00Z"), here("1996-12-13"), today))
    }

    @Test fun someoneWhoDiedIsSaidInWords() {
        assertEquals("34 here, died 2014 aged 63", CastAges.line(Life("1951-07-21", "2014-08-11"), here("1986-06-01"), today))
        // Dead before the birthday of that year.
        assertEquals("34 here, died 2014 aged 62", CastAges.line(Life("1951-08-21", "2014-08-11"), here("1986-06-01"), today))
        assertEquals("Died 2014 aged 63", CastAges.line(Life("1951-07-21", "2014-08-11"), null, today))
        // Out half a year after the death: the age is the one in the film.
        assertEquals("28 here, died 2008 aged 28", CastAges.line(Life("1979-04-04", "2008-01-22"), here("2008-07-18"), today))
        // Old pictures in a film made long after: no age here.
        assertEquals("Died 1977 aged 42", CastAges.line(Life("1935-01-08", "1977-08-16"), here("2022-06-24"), today))
    }

    @Test fun nothingIsSaidWithoutABirthDate() {
        assertNull(CastAges.line(null, here("1996-12-13"), today))
        assertNull(CastAges.line(Life(), here("1996-12-13"), today))
        assertNull(CastAges.line(Life(""), here("1996-12-13"), today))
        assertNull(CastAges.line(Life("1962"), here("1996-12-13"), today))
        assertNull(CastAges.line(Life("not a date"), here("1996-12-13"), today))
        assertNull(CastAges.line(Life("2030-01-01"), here("1996-12-13"), today))
    }

    @Test fun datesThatCannotBeAreLeftOut() {
        // The film is older than the person: only now.
        assertEquals("64 now", CastAges.line(Life("1962-07-03"), here("1950-01-01"), today))
        // Born in 1890 and no death date: the server does not know of it. Only here.
        assertEquals("35 here", CastAges.line(Life("1890-03-01"), here("1925-06-26"), today))
        assertNull(CastAges.line(Life("1890-03-01"), null, today))
        // A death date nobody can read: nothing about now, and no guess.
        assertEquals("34 here", CastAges.line(Life("1962-07-03", "unknown"), here("1996-12-13"), today))
        // Nor does a death before the birth, or one in the days to come, say how old anyone is now.
        assertEquals("34 here", CastAges.line(Life("1962-07-03", "1950-01-01"), here("1996-12-13"), today))
        assertEquals("34 here", CastAges.line(Life("1962-07-03", "2031-01-01"), here("1996-12-13"), today))
    }

    @Test fun aBabyAndAYearAloneAreSaidHonestly() {
        assertEquals("Under 1 here, 9 now", CastAges.line(Life("2017-03-01"), here("2017-11-01"), today))
        assertEquals("About 33 here, 64 now", CastAges.line(Life("1962-07-03"), Here(LocalDate(1996, 7, 1), exact = false), today))
        assertEquals("Aged 34 here, 64 now", CastAges.spoken("34 here, 64 now"))
        assertEquals("Died 2014 aged 63", CastAges.spoken("Died 2014 aged 63"))
    }

    @Test fun hereIsTheReleaseOrTheAirDate() {
        assertEquals(here("1996-12-13"), CastAges.here(Item("m", "movie", "A Film", year = 1996, releaseDate = "1996-12-13")))
        assertEquals(Here(LocalDate(1996, 7, 1), false), CastAges.here(Item("m", "movie", "A Film", year = 1996)))
        assertNull(CastAges.here(Item("m", "movie", "A Film")))
        val series = Item("s", "series", "A Series", year = 2019, firstAirDate = "2019-03-01")
        assertEquals(here("2019-03-01"), CastAges.here(series))
        // The episode the page is on speaks for the series.
        assertEquals(here("2023-05-09"), CastAges.here(series, Item("e", "episode", "Nine", airDate = "2023-05-09")))
        assertEquals(here("2023-05-09"), CastAges.here(Item("e", "episode", "Nine", airDate = "2023-05-09")))
        // An episode with no date of its own falls back on the year, not on the series' first night.
        assertEquals(Here(LocalDate(2019, 7, 1), false), CastAges.here(Item("s", "series", "A Series", year = 2019)))
    }

    private class Shelf : ScoreShelf { var text: String? = null; var writes = 0; override fun read() = text; override fun write(text: String?) { this.text = text; writes++ } }

    /** The demo library, counting the questions about people and how many run at once. */
    private class Counting(val demo: DemoCatalog = DemoCatalog(0)) : Catalog by demo {
        val asked = mutableListOf<String>(); val running = AtomicInteger(); var most = 0
        var fail: (String) -> Exception? = { null }
        override suspend fun person(id: String): Person {
            synchronized(asked) { asked += id }
            val n = running.incrementAndGet(); synchronized(this) { most = maxOf(most, n) }
            try { delay(20); fail(id)?.let { throw it }; return demo.person(id) } finally { running.decrementAndGet() }
        }
    }

    @Test fun peopleAreAskedForFourAtATimeAndOnce() = runBlocking {
        val c = Counting(); var now = 1_000_000_000_000L
        val shelf = Shelf()
        val book = PeopleBook(shelf) { now }
        val ids = (0..11).map { "p$it" }
        val got = book.lives(c, "demo", ids + "p0")
        assertEquals(12, got.size); assertEquals(12, c.asked.size); assertTrue("ran ${c.most} at once", c.most in 2..4)
        assertEquals(Life("1973-04-13", "2024-09-02"), got["p3"]); assertEquals(Life("1970-01-10"), got["p0"])
        book.lives(c, "demo", ids); assertEquals(12, c.asked.size)
        // A new start of the app reads the device's copy.
        val again = PeopleBook(shelf) { now }
        assertEquals(got, again.lives(c, "demo", ids)); assertEquals(12, c.asked.size)
        assertEquals(got.filterKeys { it == "p3" }, again.kept("demo", listOf("p3", "p15")))
        // Another server's people are not these.
        again.lives(c, "other", listOf("p0")); assertEquals(13, c.asked.size)
        // After thirty days the dates are asked for again.
        now += PeopleBook.KEEP_MS; again.lives(c, "demo", listOf("p1")); assertEquals(14, c.asked.size)
    }

    @Test fun aFailureIsAskedAgainAndAStrangerIsRemembered() = runBlocking {
        val c = Counting(); var now = 1_000_000_000_000L
        val book = PeopleBook(Shelf()) { now }
        c.fail = { if (it == "p1") java.io.IOException("no net") else if (it == "p2") SiloException(404, "Not found") else null }
        val got = book.lives(c, "demo", listOf("p0", "p1", "p2"))
        assertEquals(setOf("p0", "p2"), got.keys); assertEquals(Life(), got["p2"])
        c.fail = { null }
        val next = book.lives(c, "demo", listOf("p0", "p1", "p2"))
        assertEquals(4, c.asked.size); assertEquals(Life("1971-02-11"), next["p1"]); assertEquals(Life(), next["p2"])
        // Someone without a birth date is asked for again after three days.
        now += PeopleBook.RETRY_MS; assertEquals(Life("1972-03-12"), book.lives(c, "demo", listOf("p2"))["p2"])
    }

    @Test fun youSawThemInNamesWhatWasWatched() = runBlocking {
        fun film(id: String, title: String, played: Boolean) = Item(id, "movie", title, userState = UserState(played = played))
        val started = Item("s1", "series", "Lowtide", userState = UserState(watchedCount = 3))
        val list = listOf(film("a", "Ninefold", true), film("b", "Northbound", false), started, film("c", "Glass Orchard", true), Item("s2", "series", "Fernhill", userState = UserState()))
        assertEquals(listOf("Ninefold", "Lowtide"), SeenIn.pick(list, null).map { it.title })
        // The title on the page is not news, nor is the series of the episode that plays.
        assertEquals(listOf("Lowtide", "Glass Orchard"), SeenIn.pick(list, list[0]).map { it.title })
        assertEquals(listOf("Ninefold", "Glass Orchard"), SeenIn.pick(list, Item("e", "episode", "Nine", seriesId = "s1")).map { it.title })
        assertEquals("You saw them in Ninefold and Lowtide", SeenIn.line(listOf("Ninefold", "Lowtide")))
        assertEquals("You saw them in Ninefold", SeenIn.line(listOf("Ninefold")))
        assertEquals("You saw Mara Ellison in Ninefold, Lowtide and Hanul", SeenIn.line(listOf("Ninefold", "Lowtide", "Hanul"), "Mara Ellison"))
        assertNull(SeenIn.line(emptyList()))
        assertFalse(SeenIn.watched(film("b", "Northbound", false)))

        // The demo profile has watched A Quiet Harbour: June Okafor is in it.
        val demo = DemoCatalog(0)
        val book = PeopleBook()
        val seen = book.seenIn(demo, "demo", "p2", demo.item("m3"), max = 9).map { it.title }
        assertTrue("$seen", "A Quiet Harbour" in seen && "Glass Orchard" !in seen && "Paper Moons" !in seen)
        assertEquals(2, book.seenIn(demo, "demo", "p2", demo.item("m3")).size)
        assertFalse("A Quiet Harbour" in book.seenIn(demo, "demo", "p2", demo.item("m2"), max = 9).map { it.title })
        assertEquals(emptyList<Item>(), book.seenIn(demo, "demo", "nobody", null))
    }
}
