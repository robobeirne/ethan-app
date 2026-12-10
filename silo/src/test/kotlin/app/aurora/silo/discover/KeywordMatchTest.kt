package app.aurora.silo.discover

import app.aurora.silo.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordMatchTest {
    private fun item(vararg kws: String) = Item(id = "x", keywords = kws.toList())

    @Test fun wholeWordsOnly() {
        assertTrue(item("outer space").kw("space"))
        assertFalse(item("spaceship").kw("space"))
        assertFalse(item("cyberspace").kw("space"))
    }

    @Test fun phrasesAndPunctuation() {
        assertTrue(item("Slow Burn").kw("slow burn"))
        assertTrue(item("post-apocalyptic future").kw("apocalyptic"))
        assertTrue(item("world war ii").kw("war"))
        assertFalse(item("slow", "burn").kw("slow burn"))
    }

    @Test fun anyTermAnyKeyword() {
        assertTrue(item("heist", "bank robbery").kw("robbery", "kidnapping"))
        assertFalse(item().kw("anything"))
        assertTrue(item("Nordic Noir").kw("NORDIC NOIR"))
    }

    @Test fun qualityIsCachedAndUnchanged() {
        val i = Item(id = "q", ratingImdb = 7.0, ratingRtCritic = 80)
        assertEquals((0.5 + 0.8) / 2, i.quality, 1e-9)
        assertEquals(0.5, Item(id = "none").quality, 1e-9)
        assertEquals(i.quality, ListEngine.quality(i), 0.0)
    }
}
