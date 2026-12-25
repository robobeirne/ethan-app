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

    /** The pill never lies on the row it speaks of. */
    @Test fun thePillKeepsClearOfTheRowTouched() {
        assertEquals(0, liftOver(null, 891, 76)); assertEquals(0, liftOver(300f, 891, 76), "a row high on the page")
        assertEquals(0, liftOver(870f, 891, 76), "the bar itself")
        val touch = 780f
        assertTrue(liftOver(touch, 891, 76) >= 891 - 76 - touch + 48, "the pill's foot stands over the finger")
    }
}
