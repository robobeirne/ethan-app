package app.aurora.silo.discover

import app.aurora.silo.Item
import app.aurora.silo.UserData
import app.aurora.silo.UserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTabsTest {
    private fun ids(kind: String, kids: Boolean = false) = LibraryTabs.of(kind, kids).map { it.id }

    @Test fun seriesTabsLeadWithWhatYouWatchNext() {
        assertEquals(listOf("home", "continue", "upcoming", "foryou", "best", "unwatched", "mylist", "all", "genres", "networks", "categories"), ids("series"))
    }

    @Test fun filmTabsKeepThePeopleAndAwards() {
        val f = ids(MOVIES)
        assertEquals(listOf("home", "continue", "upcoming", "foryou", "best", "unwatched", "mylist", "all", "genres"), f.take(9))
        assertTrue(f.containsAll(listOf("studios", "directors", "actors", "bestpicture", "categories")))
        assertFalse("networks" in f)
    }

    @Test fun kidsModeDropsTheGrownUpPages() {
        val f = ids(MOVIES, kids = true)
        assertFalse(f.any { it in setOf("studios", "directors", "actors", "bestpicture", "categories") })
        assertTrue("networks" in ids("series", kids = true))
        assertFalse("categories" in ids("series", kids = true))
    }

    @Test fun everyTabOpensOneWay() {
        for (kind in listOf("series", MOVIES)) for (t in LibraryTabs.of(kind, false)) {
            when (t.id) {
                "home" -> assertEquals(LibraryTabs.Opens.Rows, t.opens)
                "genres" -> assertEquals(LibraryTabs.Opens.List, t.opens)
                "continue", "upcoming", "foryou", "best", "unwatched", "mylist", "all" -> assertEquals(LibraryTabs.Opens.InPlace, t.opens)
                else -> assertEquals(LibraryTabs.Opens.Page, t.opens)
            }
        }
    }

    @Test fun continueOnSeriesUsesTheLastWatchedDateNotProgress() {
        // Silo keeps progress on episodes, so "in progress" never matches a series.
        val a = LibraryTabs.ask("series", "continue")!!
        assertEquals(listOf("watched", "last_watched"), a.rules.map { it.field })
        assertEquals("date_viewed", a.sort)
        assertFalse(a.englishOnly)
        val f = LibraryTabs.ask(MOVIES, "continue")!!
        assertEquals(listOf("in_progress", "watched"), f.rules.map { it.field })
    }

    @Test fun bestOfUsesTheBestOfAllTimeFloors() {
        val s = LibraryTabs.ask("series", "best")!!
        assertEquals("rating_imdb", s.sort)
        assertTrue(s.englishOnly)
        val f = LibraryTabs.ask(MOVIES, "best")!!
        assertEquals(listOf("rating_rt_critic", "rating_imdb"), f.rules.map { it.field })
    }

    @Test fun unwatchedAndMyList() {
        assertEquals(listOf("watched"), LibraryTabs.ask("series", "unwatched")!!.rules.map { it.field })
        assertEquals(listOf("watched", "in_progress"), LibraryTabs.ask(MOVIES, "unwatched")!!.rules.map { it.field })
        assertFalse(LibraryTabs.ask("series", "mylist")!!.englishOnly)
        assertNull(LibraryTabs.ask("series", "all"))
        assertNull(LibraryTabs.ask("series", "upcoming"))
    }

    @Test fun upcomingKeepsToTheTabsKind() {
        assertTrue(LibraryTabs.eventFits("series", "s1"))
        assertFalse(LibraryTabs.eventFits("series", null))
        assertTrue(LibraryTabs.eventFits(MOVIES, null))
        assertFalse(LibraryTabs.eventFits(MOVIES, "s1"))
    }

    @Test fun unwatchedCountOnEveryUnfinishedSeries() {
        val s = Item(id = "s", type = "series")
        assertEquals(54, LibraryTabs.unwatchedCount(s.copy(userState = UserState(unplayedCount = 54))))
        assertEquals(12, LibraryTabs.unwatchedCount(s.copy(userState = UserState(unplayedCount = 12, watchedCount = 30))))
        assertEquals(7, LibraryTabs.unwatchedCount(s.copy(userData = UserData(unplayedCount = 7))))
        assertNull(LibraryTabs.unwatchedCount(s.copy(userState = UserState(played = true, unplayedCount = 0))))
        assertNull(LibraryTabs.unwatchedCount(Item(id = "m", type = "movie", userState = UserState(unplayedCount = 3))))
        assertNull(LibraryTabs.unwatchedCount(s))
    }

    @Test fun everyInPlaceTabSaysWhyItIsEmpty() {
        for (id in listOf("continue", "upcoming", "foryou", "best", "unwatched", "mylist")) {
            val (head, line) = LibraryTabs.empty("series", id)
            assertNotNull(head); assertTrue(line.isNotBlank())
        }
    }
}
