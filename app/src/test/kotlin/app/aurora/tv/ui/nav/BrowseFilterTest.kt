package app.aurora.tv.ui.nav

import app.aurora.tv.ui.screens.toQuery
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowseFilterTest {
    @Test fun libraryRoundTripsAndReachesTheQuery() {
        val f = BrowseFilter(title = "Movies - 4K", libraryId = "7", sort = "title")
        assertEquals(f, BrowseFilter.decode(f.encode()))
        assertEquals("7", f.toQuery().libraryId)
    }

    @Test fun filtersSavedBeforeLibrariesStillLoad() {
        val old = listOf("movie", "Drama", "", "", "", "", "all", "added_at", "").joinToString("\u001f")
        assertEquals(BrowseFilter(type = "movie", genre = "Drama"), BrowseFilter.decode(old))
    }

    @Test fun tomatoRangesRoundTripAndBecomeRules() {
        val f = BrowseFilter(type = "movie", critics = "75-", audience = "-60")
        assertEquals(f, BrowseFilter.decode(f.encode()))
        val rules = f.toQuery().rules.associateBy { it.field }
        assertEquals("gte", rules.getValue("rating_rt_critic").op)
        assertEquals("lt", rules.getValue("rating_rt_audience").op)
        assertEquals(2, f.activeCount)
    }
}
