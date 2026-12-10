package app.aurora.tv

import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.screens.SEE_ALL_AFTER
import app.aurora.tv.ui.screens.SimpleLock
import app.aurora.tv.ui.screens.seeAllOf
import app.aurora.tv.ui.screens.simpleRows
import app.aurora.tv.ui.screens.withRowsAfterResume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules behind own Home rows, the See all tile and Simple mode, without a screen. */
class OwnRowsTest {
    private val comedies = OwnRow("", BrowseFilter(type = "movie", genre = "Comedy", watched = "unwatched", sort = "rating_imdb"))
    private val mix = OwnRow("Friday night", BrowseFilter(type = "series", sort = "random"), posters = true)

    @Test fun rowsSurviveASaveAndARead() {
        val saved = OwnRows.save(listOf(comedies, mix))
        assertEquals(listOf(comedies, mix), OwnRows.parse(saved))
        assertTrue(OwnRows.parse("").isEmpty())
        assertTrue("rubbish reads as no rows", OwnRows.parse("not a row").isEmpty())
    }

    @Test fun aRowIsNamedAfterItsRules() {
        assertEquals("Top rated unwatched comedy films", comedies.title())
        assertEquals("a name someone gave wins", "Friday night", mix.title())
        assertEquals("A mix of series", OwnRows.autoName(mix.filter))
        assertEquals("Recently added films and series", OwnRows.autoName(BrowseFilter()))
        assertEquals("Newest watched drama films from the 1990s", OwnRows.autoName(BrowseFilter(type = "movie", genre = "Drama", decade = 1990, watched = "watched", sort = "release_date")))
        assertEquals("Series, A to Z", OwnRows.autoName(BrowseFilter(type = "series", sort = "title")))
        assertEquals("Top rated films with IMDb 8 and up in Movies - 4K",
            OwnRows.autoName(BrowseFilter(type = "movie", sort = "rating_imdb", minImdb = 8.0, libraryId = "L9"), "Movies - 4K"))
    }

    @Test fun rowsAreAddedChangedMovedAndRemoved() {
        var saved = OwnRows.put("", 0, comedies)
        saved = OwnRows.put(saved, 1, mix)
        assertEquals(2, OwnRows.parse(saved).size)
        saved = OwnRows.put(saved, 0, comedies.copy(posters = true))
        assertTrue("the first row changed in place", OwnRows.parse(saved)[0].posters)
        saved = OwnRows.move(saved, 1, -1)
        assertEquals("Friday night", OwnRows.parse(saved)[0].name)
        assertEquals("a move off the end changes nothing", saved, OwnRows.move(saved, 0, -1))
        saved = OwnRows.remove(saved, 0)
        assertEquals(listOf(comedies.copy(posters = true)), OwnRows.parse(saved))
    }

    @Test fun homeHoldsAtMostEightOwnRows() {
        var saved = ""
        repeat(12) { saved = OwnRows.put(saved, it, comedies) }
        assertEquals(OwnRows.MAX, OwnRows.parse(saved).size)
    }

    @Test fun ownRowIdsNameTheirPlace() {
        assertEquals(3, OwnRows.indexOf(OwnRows.ID + 3))
        assertNull(OwnRows.indexOf("recently-added"))
    }

    // ---- See all

    private fun items(n: Int, prefix: String = "t") = (1..n).map { Item("$prefix$it", type = "movie", title = "$prefix$it") }
    private fun row(id: String, n: Int, type: String = "genre", title: String = id, hasMore: Boolean = false, total: Int = 0) =
        HomeSection(id = id, title = title, sectionType = type, items = items(n, id), hasMore = hasMore, totalCount = total)

    @Test fun aLongRowGetsASeeAllTile() {
        assertNull("a short row needs none", seeAllOf(row("short", 12)))
        assertNull(seeAllOf(row("edge", SEE_ALL_AFTER)))
        assertEquals(30, seeAllOf(row("long", 30))?.count)
        assertEquals("the server's total is the count", 143, seeAllOf(row("server", 12, hasMore = true, total = 143))?.count)
        val unknown = seeAllOf(row("more", 12, hasMore = true))
        assertNotNull(unknown)
        assertNull("no total, no number on the tile", unknown?.count)
    }

    @Test fun rowsThatResumeAndTopTenHaveNoTile() {
        assertNull(seeAllOf(row("cw", 40, type = "continue_watching")))
        assertNull(seeAllOf(row("nu", 40, type = "next_up")))
        assertNull(seeAllOf(row("top", 40, type = "top_10")))
        assertNull(seeAllOf(row(app.aurora.tv.ui.screens.NEXT_FILM_ROW, 40, type = "next_film")))
    }

    @Test fun ownRowsGoUnderTheRowsThatResume() {
        val home = listOf(row("cw", 2, type = "continue_watching"), row("nu", 2, type = "next_up"), row("new", 5), row("drama", 5))
        val out = withRowsAfterResume(home, listOf(row("mine", 3)))
        assertEquals(listOf("cw", "nu", "mine", "new", "drama"), out.map { it.id })
        assertEquals("with nothing to resume they lead", listOf("mine", "new"), withRowsAfterResume(listOf(row("new", 5)), listOf(row("mine", 3))).map { it.id })
        assertEquals(home, withRowsAfterResume(home, emptyList()))
    }

    // ---- Simple mode

    @Test fun thePinOpensOnlyWithTheRightDigits() {
        val saved = SimpleLock.hash("2580")
        assertTrue(SimpleLock.opens(saved, "2580"))
        assertFalse(SimpleLock.opens(saved, "2581"))
        assertFalse("no PIN set opens nothing", SimpleLock.opens("", "0000"))
        assertFalse(SimpleLock.valid("12a4"))
        assertFalse(SimpleLock.valid("123"))
        assertFalse("the PIN itself is not what is kept", saved.contains("2580"))
    }

    @Test fun simpleHomeShowsEachTitleOnceInAFewRows() {
        val same = items(4, "x")
        val home = listOf(
            HomeSection(id = "a", title = "A", sectionType = "genre", items = same),
            HomeSection(id = "b", title = "B", sectionType = "genre", items = same + items(20, "y")),
            HomeSection(id = "empty", title = "Empty", sectionType = "genre"),
        ) + (1..8).map { row("r$it", 3) }
        val rows = simpleRows(home)
        assertEquals("six rows at most", 6, rows.size)
        assertEquals(4, rows[0].items.size)
        assertEquals("the second row holds none of the first row's films", 12, rows[1].items.size)
        assertTrue(rows[1].items.none { it.id.startsWith("x") })
        assertEquals(rows.flatMap { it.items }.size, rows.flatMap { it.items }.map { it.id }.toSet().size)
    }
}
