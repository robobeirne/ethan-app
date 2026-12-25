package app.aurora.touch

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.look.Looks
import app.aurora.touch.design.Palette
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoundFiveRulesTest {
    private fun at(id: String, type: String, day: Int) = Item(id, type, id, positionSeconds = 600.0, durationSeconds = 6_000.0, progressUpdatedAt = "2026-05-${day.toString().padStart(2, '0')}T20:00:00Z")

    /** One row for all that was begun: by the day it was watched, whatever it is, and what comes next in a series after it. */
    @Test fun whatWasBegunIsOneRowNewestFirst() {
        val films = HomeSection(CW_FILMS, "Films", "continue_watching", items = listOf(at("f1", "movie", 9), at("f2", "movie", 2)))
        val series = HomeSection(CW_SERIES, "Series", "continue_watching", items = listOf(at("e1", "episode", 12), at("e2", "episode", 5), Item("next", "episode", "next")))
        val one = oneRow(listOf(films, series))
        assertEquals(listOf("e1", "f1", "e2", "f2", "next"), one.items.map { it.id })
        assertTrue(one.isResumeRow)
    }

    @Test fun tabsThatDoNotFitGoBehindMore() {
        assertEquals(3, fitting(listOf(100f, 100f, 100f), 4f, 308f, 60f), "all of them, and no More")
        assertEquals(2, fitting(listOf(100f, 100f, 100f), 4f, 307f, 60f))
        assertEquals(1, fitting(listOf(500f, 100f), 4f, 200f, 60f), "never a line without one")
    }

    private fun ratio(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }

    /** The quietest words of a look read on every ground they lie on. */
    @Test fun mutedWordsRead() {
        for (l in Looks.adults + Looks.children) { val p = Palette(l)
            for ((name, g) in listOf("ground" to p.ground, "surface" to p.surface, "surfaceHi" to p.surfaceHi)) assertTrue(ratio(p.muted, g) >= 4.5f, "${l.id} on $name: ${ratio(p.muted, g)}")
        }
    }

    /** Classic has one red: its rule under the place you are in, Play, and how far a film has got. What is new is white. */
    @Test fun classicKeepsItsRed() {
        val p = Palette(Looks.classic)
        assertEquals(androidx.compose.ui.graphics.SolidColor(p.red), p.accentLine)
        assertTrue(p.main.red > p.main.green * 2)
    }

    /** In a look of few colours no two neighbours on the wheel wear the same tone. */
    @Test fun kindsDiffer() {
        for (l in listOf(Looks.house, Looks.neon)) { val p = Palette(l)
            val tones = listOf(Color(0xFFD94A4A), Color(0xFFC9B23A), Color(0xFF3FB25C), Color(0xFF38B5C4), Color(0xFF3B5BD9), Color(0xFFC43BC0)).map(p::kind)
            assertEquals(tones.size, tones.distinct().size, l.id)
        }
    }

    /** The server knows on and off. Never is this device's, and wins over both. */
    @Test fun aSkipIsAskAlwaysOrNever() {
        assertEquals("ask", Roaming.skipWord("recap", false)); assertEquals("always", Roaming.skipWord("recap", true))
        Prefs.chooseSkipNever("recap", true)
        assertEquals("never", Roaming.skipWord("recap", true)); assertEquals("ask", Roaming.skipWord("credits", false))
        Prefs.chooseSkipNever("recap", false)
        assertEquals("ask", Roaming.skipWord("recap", false))
    }

    /** A setting is found by its name and by the one it had. */
    @Test fun oldNamesStillFindTheirSettings() {
        for ((q, title) in listOf("Next Up opens" to "Offer the next episode", "Next episode countdown" to "Count down for", "Next episode starts after" to "Count down for"))
            assertTrue(SettingsPages.search(q).any { it.title == title }, "$q finds $title")
    }
}
