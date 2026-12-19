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

    @Test fun heroSkipsContinueWatchingAndEpisodes() {
        val resume = HomeSection("c", "Continue Watching", sectionType = "continue_watching", items = listOf(Item(id = "r", backdropUrl = "/b/r")))
        val latest = HomeSection("l", "Latest", items = listOf(Item(id = "e", type = "episode", backdropUrl = "/b/e"), Item(id = "x"), Item(id = "y", backdropUrl = "/b/y")))
        assertEquals("y", heroOf(listOf(resume, latest))?.id)
        val featured = HomeSection("f", "Featured", featured = true, items = listOf(Item(id = "z", backdropUrl = "/b/z")))
        assertEquals("z", heroOf(listOf(resume, latest, featured))?.id)
    }

    @Test fun cardsFitAboutThreeAndAHalfOnAPhone() {
        assertTrue(cardWidthDp(360) in 96..130)
        assertEquals(150, cardWidthDp(1200))
    }
}
