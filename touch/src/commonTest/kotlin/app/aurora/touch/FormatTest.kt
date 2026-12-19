package app.aurora.touch

import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.UserData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormatTest {
    @Test fun serverAddressAddsTheRightScheme() {
        assertEquals("https://silo.example.com", serverAddress(" silo.example.com/ "))
        assertEquals("http://192.168.1.20:8096", serverAddress("192.168.1.20:8096"))
        assertEquals("http://nas.local", serverAddress("nas.local"))
        assertEquals("http://silo.example.com", serverAddress("http://silo.example.com"))
    }

    @Test fun runtimeReadsLikeSpeech() {
        assertEquals("48 min", runtimeText(48))
        assertEquals("2 h", runtimeText(120))
        assertEquals("1 h 52 min", runtimeText(112))
        assertNull(runtimeText(0))
        assertNull(runtimeText(null))
    }

    @Test fun factsLineNamesYearLengthAndRating() {
        assertEquals("2019  ·  2 h 2 min  ·  15", factsLine(Item(id = "f", year = 2019, runtime = 122, contentRating = "15")))
        assertEquals("2021  ·  3 seasons", factsLine(Item(id = "s", type = "series", year = 2021, seasonCount = 3)))
    }

    @Test fun playLabelResumesOnlyAfterAMinute() {
        assertEquals("Play", playLabel(Item(id = "a", userData = UserData(positionSeconds = 30.0))))
        assertEquals("Resume from 42 min", playLabel(Item(id = "a", userData = UserData(positionSeconds = 42 * 60.0))))
        assertEquals("Play", playLabel(Item(id = "a", userData = UserData(positionSeconds = 4000.0, played = true))))
    }

    @Test fun columnsGrowWithTheScreen() {
        assertEquals(3, posterColumns(360))
        assertEquals(4, posterColumns(450))
        assertTrue(posterColumns(800) >= 5)
        assertTrue(posterColumns(1280) >= 8)
        assertFalse(isWide(411))
        assertTrue(isWide(600))
    }

    @Test fun billboardOpensOnTheTitleInProgressElseTheServersPick() {
        val resume = HomeSection("c", "Continue Watching", sectionType = "continue_watching", items = listOf(Item(id = "r", progressUpdatedAt = "2026-12-01")))
        val latest = HomeSection("l", "Latest", items = listOf(Item(id = "y")))
        val featured = HomeSection("f", "Featured", featured = true, items = listOf(Item(id = "z")))
        assertEquals("r", resumeLead(listOf(resume, latest, featured))?.id)
        assertEquals("z", featuredOf(listOf(latest, featured))?.id)
        assertEquals("y", featuredOf(listOf(resume, latest))?.id)
    }

    @Test fun tidyHomeSplitsContinueWatchingAndKeepsOneRecentlyAdded() {
        val cw = HomeSection("c", "Continue Watching", sectionType = "continue_watching", items = listOf(Item(id = "f1", type = "movie"), Item(id = "e1", type = "episode", seriesId = "s1")))
        val a = HomeSection("a1", "Recently Added Movies", sectionType = "recently_added", libraryId = "m", items = listOf(Item(id = "m1", addedAt = "2026-01-02")))
        val b = HomeSection("a2", "Recently Added TV", sectionType = "recently_added", libraryId = "t", items = listOf(Item(id = "t1", addedAt = "2026-01-03")))
        val out = tidyHome(listOf(cw, a, b))
        assertEquals(listOf(CW_FILMS, CW_SERIES, "a1"), out.map { it.id })
        assertEquals(listOf("t1", "m1"), out[2].items.map { it.id })
    }

    @Test fun cardsFitAboutThreeAndAHalfOnAPhone() {
        assertTrue(cardWidthDp(360) in 96..130)
        assertEquals(150, cardWidthDp(1200))
    }
}
