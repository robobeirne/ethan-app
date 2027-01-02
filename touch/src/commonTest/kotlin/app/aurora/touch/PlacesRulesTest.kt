package app.aurora.touch

import app.aurora.silo.lounge.Listen
import app.aurora.silo.lounge.Quotes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 0.58: what the player gained is found in Settings by its name and by the words a viewer would try. */
class PlacesRulesTest {
    private fun found(q: String) = SettingsPages.search(q).map { it.title }

    @Test fun theNewSettingsAreFoundByName() {
        for (title in listOf("Moments", Quotes.TITLE, Listen.LABEL, "Home Assistant", "Philips Hue", "Send the title", "Only between set hours"))
            assertEquals(title, found(title).first(), "$title is found by its name")
    }

    @Test fun andByTheWordsAViewerWouldTry() {
        for ((q, title) in listOf("bookmark" to "Moments", "quote" to Quotes.TITLE, "lock screen" to Listen.LABEL, "background" to Listen.LABEL,
            "lamps" to "Home Assistant", "lamps" to "Philips Hue", "webhook" to "Home Assistant", "bridge" to "Philips Hue", "sunset" to "Only between set hours", "house lights" to "Send the title"))
            assertTrue(title in found(q), "$q finds $title: ${found(q)}")
    }

    @Test fun theLampsStandOnAPageOfTheirOwn() {
        assertTrue(SettingsPages.search("lamps").all { it.page == LIGHTS_PAGE })
        assertEquals("playback", SettingsPages.search("bookmark").single().page)
    }
}
