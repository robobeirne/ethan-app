package app.aurora.silo.discover

import app.aurora.silo.BrowseQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.UserState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverTest {
    private fun film(id: String, genres: List<String>, kw: List<String> = emptyList(), country: String = "US", imdb: Double = 7.0,
                     played: Boolean = false, lang: String = "en", year: Int = 2015) =
        Item(id, type = "movie", title = id, genres = genres, keywords = kw, countries = listOf(country), ratingImdb = imdb,
            originalLanguage = lang, year = year, userState = UserState(played = played))
    private fun show(id: String, genres: List<String>, kw: List<String> = emptyList(), country: String = "US", network: String = "HBO") =
        Item(id, type = "series", title = id, genres = genres, keywords = kw, countries = listOf(country), networks = listOf(network))

    @Test fun keywordsMatchWholeWordsOnly() {
        assertTrue(film("a", emptyList(), listOf("outer space")).kw("space"))
        assertFalse(film("b", emptyList(), listOf("spaceship")).kw("space"))
        assertFalse(film("c", emptyList(), listOf("award ceremony")).kw("war"))
    }

    @Test fun thrillerSeriesExistWithoutATvThrillerGenre() {
        val us = (1..4).map { show("s$it", listOf("Crime", "Mystery")) }
        // Danish series with no language on record count as foreign since 0.46: Nordic Noir holds them, Thriller does not.
        val dk = (1..4).map { show("d$it", listOf("Crime", "Mystery"), country = "DK") }
        val lists = ListEngine.build(us + dk + show("x", listOf("Comedy")), SERIES)
        assertEquals(us.map { it.id }.toSet(), lists.single { it.id == "thriller" }.items.map { it.id }.toSet())
        assertEquals("Thriller Series", lists.single { it.id == "thriller" }.title)
        assertEquals(4, lists.single { it.id == "nordicnoir" }.items.size)
        assertEquals("HBO", lists.single { it.id == "brand-hbo" }.title)
        assertTrue(lists.none { it.id == "romcom" }) // nothing qualifies, so no empty list
    }

    @Test fun filmsAndSeriesGetTheirOwnNames() {
        val lib = (1..3).map { film("f$it", listOf("Thriller"), kw = listOf("heist")) } + (1..3).map { show("s$it", listOf("Drama"), kw = listOf("heist")) }
        assertEquals("Heist Films", ListEngine.build(lib, MOVIES).single { it.id == "heist" }.title)
        assertEquals("Heist Series", ListEngine.build(lib, SERIES).single { it.id == "heist" }.title)
    }

    @Test fun tasteFollowsWhatYouWatched() {
        val lib = listOf(
            film("seenHeist1", listOf("Crime"), listOf("heist", "bank robbery"), played = true),
            film("seenHeist2", listOf("Crime"), listOf("heist", "con artist"), played = true),
            film("newHeist", listOf("Crime"), listOf("heist"), imdb = 6.5),
            film("romcom", listOf("Romance", "Comedy"), listOf("wedding"), imdb = 7.5),
            film("horror", listOf("Horror"), listOf("ghost"), imdb = 7.6),
        )
        val r = Recommender(lib, Signals(history = lib.take(2)))
        assertTrue(r.personal)
        assertEquals("newHeist", r.topPicks(MOVIES).first().id)
        assertNull(r.score(lib[0])) // watched titles are not recommended again
        val because = r.becauseYouWatched(MOVIES, n = 3)
        assertTrue(because.isEmpty()) // fewer than four similar unseen titles: no row
        val reason = r.reason(lib[2])
        assertNotNull(reason)
        assertTrue(reason!!.text()!!.startsWith("Because you watched seenHeist"))
        assertTrue(r.match(lib[2])!! >= MIN_SHOWN_MATCH)
        // A romantic comedy shares nothing with two heist films: no match is shown, rather than a hollow "60%".
        assertNull(r.match(lib[3]))
    }

    @Test fun thumbsDownPushesAway() {
        val lib = listOf(
            film("hated", listOf("Horror"), listOf("ghost", "haunted house")),
            film("loved", listOf("Drama"), listOf("chef", "restaurant")),
            film("ghost2", listOf("Horror"), listOf("ghost"), imdb = 8.5),
            film("chef2", listOf("Drama"), listOf("chef"), imdb = 6.0),
            film("other", listOf("Western"), imdb = 6.0),
        )
        val r = Recommender(lib, Signals(ratings = mapOf("hated" to 2, "loved" to 10, "other" to 7)))
        assertTrue(r.score(lib[3])!! > r.score(lib[2])!!) // taste beats a higher IMDb score
        assertTrue(r.reason(lib[3])!!.loved)
    }

    @Test fun coldStartFallsBackToQuality() {
        val lib = listOf(film("ok", listOf("Drama"), imdb = 6.0), film("great", listOf("Drama"), imdb = 8.8))
        val r = Recommender(lib)
        assertFalse(r.personal)
        assertNull(r.match(lib[1]))
        assertEquals("great", r.topPicks(null).first().id)
    }

    @Test fun demoLibrary() = runTest {
        val demo = DemoCatalog(latencyMs = 0)
        val lib = demo.browse(BrowseQuery(limit = 500)).items
        val r = Recommender(lib, Signals(demo.history(), demo.myRatings()))
        for (kind in listOf(MOVIES, SERIES)) {
            val lists = ListEngine.build(lib, kind, r::rank)
            println("== $kind: ${lists.size} lists")
            lists.groupBy { it.group }.forEach { (g, l) -> println("  ${g.label(kind)}: " + l.joinToString { "${it.title} (${it.items.size})" }) }
            println("  Top picks: " + r.topPicks(kind, 8).joinToString { "${it.title} ${r.match(it)}%" })
            r.becauseYouWatched(kind).forEach { (a, l) -> println("  Because you watched ${a.title}: " + l.take(5).joinToString { it.title }) }
            println("  Favourite lists: " + r.favouriteLists(lists).joinToString { it.title })
            println("  Different: " + r.somethingDifferent(kind, 5).joinToString { it.title })
            r.topPicks(kind, 3).forEach { println("  Why ${it.title}: ${r.reason(it)?.text()}") }
            assertTrue(lists.size >= 10)
        }
    }
}
