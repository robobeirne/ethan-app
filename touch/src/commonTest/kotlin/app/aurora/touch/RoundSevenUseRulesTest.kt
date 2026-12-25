package app.aurora.touch

import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.EVERY_LANGUAGE
import app.aurora.touch.library.INTERNATIONAL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Round seven: which grids hold English titles alone, what the language filter offers, and where the pill stands. */
class RoundSevenUseRulesTest {
    @Test fun aGridKnowsWhetherItHoldsEnglishTitlesAlone() {
        assertTrue(BrowseFilter(type = "movie").englishAlone)
        assertTrue(BrowseFilter(type = "movie", genre = "Drama").englishAlone)
        assertFalse(BrowseFilter(type = "movie", language = EVERY_LANGUAGE).englishAlone)
        assertFalse(BrowseFilter(type = "movie", language = "fr").englishAlone)
        assertFalse(BrowseFilter(type = "movie", country = "FR").englishAlone)
        assertFalse(BrowseFilter(type = "movie", preset = INTERNATIONAL).englishAlone)
    }

    @Test fun allLanguagesIsNoRule() {
        val every = BrowseFilter(type = "movie", language = EVERY_LANGUAGE)
        assertEquals(BrowseFilter(type = "movie").toQuery(foreignApart = false), every.toQuery(foreignApart = true))
        assertEquals(1, every.activeCount, "it is a filter in force: the page says so and it can be taken off")
        assertTrue(BrowseFilter(type = "movie", language = "fr").toQuery(foreignApart = true).rules.any { it.field == "original_language" })
    }

    @Test fun theLanguageFilterStartsWithWhatTheGridHolds() {
        val apart = tonguesOffered(listOf("en", "fr", "ko"), apart = true)
        assertEquals(listOf(null, EVERY_LANGUAGE), apart.take(2).map { it.first }); assertEquals(listOf("English", "All languages"), apart.take(2).map { it.second })
        assertEquals(setOf("fr", "ko"), apart.drop(2).map { it.first }.toSet(), "English is not offered twice")
        val whole = tonguesOffered(listOf("en", "fr"), apart = false)
        assertEquals("All languages", whole.first().second); assertEquals(setOf(null, "en", "fr"), whole.map { it.first }.toSet())
    }

    /** The pill keeps its place above the bar. The page moves up where what was changed would lie under it. */
    @Test fun thePageGivesWayToThePill() {
        assertEquals(0, giveWay(null, null, 891, 76)); assertEquals(0, giveWay(300f, null, 891, 76), "a row high on the page")
        assertEquals(0, giveWay(870f, null, 891, 76), "the bar itself")
        val pill = 891 - 76 - 68
        val touch = 780f
        assertTrue(touch + 28 - giveWay(touch, null, 891, 76) <= pill, "the row the finger was on ends over the pill")
        val card = 660f to 770f
        assertTrue(card.second + 40 - giveWay(300f, card, 891, 76) <= pill, "so does the card whose menu was open, with the line under it")
        assertEquals(0, giveWay(780f, 100f to 200f, 891, 76), "a card high on the page stays where it is, wherever the finger was")
    }

    @Test fun aRowOfHomeMovesOnePlace() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").shifted(1, -1)); assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").shifted(1, 1))
        assertEquals(listOf("a", "b"), listOf("a", "b").shifted(0, -1)); assertEquals(listOf("a", "b"), listOf("a", "b").shifted(1, 1))
    }
}
