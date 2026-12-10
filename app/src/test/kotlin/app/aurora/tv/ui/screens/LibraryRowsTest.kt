package app.aurora.tv.ui.screens

import app.aurora.silo.Item
import app.aurora.silo.discover.brandOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LibraryRowsTest {
    private fun show(id: String, network: String, last: String?) = Item(id, type = "series", title = id, networks = listOf(network), lastAirDate = last)
    private fun film(id: String, studio: String, released: String) = Item(id, type = "movie", title = id, studios = listOf(studio), releaseDate = released)

    @Test fun cutoffCountsBackInDays() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.MARCH, 1) }
        assertEquals("2025-12-01", cutoffDate(90, now))
    }

    @Test fun brandsMergeAcrossRenames() {
        assertEquals("HBO", brandOf("HBO Max"))
        assertEquals("HBO", brandOf("Max"))
        assertEquals("Prime Video", brandOf("Amazon"))
        assertEquals("Northlight", brandOf(" Northlight "))
    }

    @Test fun newOnNetworkKeepsRecentNewestFirst() {
        val all = listOf(
            show("a", "HBO", "2026-11-20"), show("b", "HBO Max", "2026-12-01"), show("c", "Max", "2024-01-01"),
            show("d", "HBO", "2026-10-01"), show("e", "BBC One", "2026-12-02"),
        )
        val (fresh, full) = brandRows(all, "series", "2026-09-10")
        val newOn = fresh.single { it.title == "New on HBO" }
        assertEquals(listOf("b", "a", "d"), newOn.items.map { it.id })
        assertEquals(listOf("b", "a", "d", "c"), full.single { it.title == "HBO Series" }.items.map { it.id })
        assertTrue(fresh.none { "BBC" in it.title }) // one title is not a row
    }

    @Test fun filmsUseStudiosAndReleaseDates() {
        val all = listOf(film("x", "A24", "2026-11-01"), film("y", "A24", "2026-10-15"), film("z", "A24", "2019-05-01"), film("w", "A24", "2018-01-01"))
        val (fresh, full) = brandRows(all, "movies", "2026-09-10")
        assertEquals("New from A24", fresh.single().title)
        assertEquals("From A24", full.single().title)
        assertNull(newRow(all, "movies", "2026-09-10")) // two new films is too few for New Releases
    }

    @Test fun shortDatesDropThisYear() {
        val y = Calendar.getInstance().get(Calendar.YEAR)
        assertEquals("3 Dec", shortDate("$y-12-03"))
        assertEquals("3 Dec 2019", shortDate("2019-12-03"))
    }
}
