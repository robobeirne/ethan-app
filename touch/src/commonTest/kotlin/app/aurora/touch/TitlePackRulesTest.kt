package app.aurora.touch

import androidx.compose.ui.graphics.Color
import app.aurora.silo.discover.Laurels
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.SERIES
import app.aurora.silo.look.Looks
import app.aurora.silo.title.Ribbon
import app.aurora.silo.title.RibbonKind
import app.aurora.touch.design.contrast
import app.aurora.touch.library.Way
import app.aurora.touch.library.moreDoors
import app.aurora.touch.title.LAUREL
import app.aurora.touch.title.LAUREL_ON_PAPER
import app.aurora.touch.title.isLaurels
import app.aurora.touch.title.ribbonWords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the title pack's pages rest on, where it can be counted. */
class TitlePackRulesTest {
    /** A narrow poster takes the longest words that stand whole on it: each ribbon has shorter ones ready, and the last still says a thing. */
    @Test fun aRibbonHasShorterWordsForANarrowPoster() {
        assertEquals(listOf("New episode", "New"), ribbonWords(Ribbon(RibbonKind.NewEpisode, "New episode")))
        assertEquals(listOf("Returns 12 Jan", "Back 12 Jan", "12 Jan"), ribbonWords(Ribbon(RibbonKind.Returns, "Returns 12 Jan")))
        assertEquals(listOf("Starts 3 Mar", "From 3 Mar", "3 Mar"), ribbonWords(Ribbon(RibbonKind.Returns, "Starts 3 Mar")))
        assertEquals(listOf("Returns today", "Back today", "Today"), ribbonWords(Ribbon(RibbonKind.Returns, "Returns today")))
        assertEquals(listOf("Returns Jan 2028", "Back Jan 2028", "Jan 2028"), ribbonWords(Ribbon(RibbonKind.Returns, "Returns Jan 2028")))
        assertEquals(listOf("Ended"), ribbonWords(Ribbon(RibbonKind.Ended, "Ended")))
        assertEquals(listOf("Cancelled"), ribbonWords(Ribbon(RibbonKind.Cancelled, "Cancelled")))
        for (k in RibbonKind.entries) ribbonWords(Ribbon(k, "Returns 12 Jan")).let { w -> assertTrue(w.zipWithNext().all { (a, b) -> b.length < a.length }, "$k: each shorter than the one before") }
    }

    /** The laurel's gold reads on every ground it is set on: the dark pages, and its darker cut on paper. */
    @Test fun theLaurelReadsOnEveryPage() {
        for (look in Looks.adults + Looks.children) {
            val ground = Color(look.ground)
            val ink = if (look.light) LAUREL_ON_PAPER else LAUREL
            assertTrue(contrast(ink, ground) >= 4.5f, "${look.id}: ${contrast(ink, ground)}")
        }
    }

    /** Films has one door to the films the Academy honoured, beside Best Picture. Series has none. */
    @Test fun theAcademyHasOneDoorOnFilms() {
        val doors = moreDoors(MOVIES)
        val door = doors.single { it.key == "more:laurels" }
        assertEquals("Oscar winners", door.name)
        assertEquals(Way.Saga(Laurels.WINNERS), door.way)
        assertEquals(doors.indexOfFirst { it.key == "more:bestpicture" } + 1, doors.indexOf(door))
        assertTrue(moreDoors(SERIES).none { it.key == "more:laurels" })
        assertTrue(isLaurels(Laurels.WINNERS) && isLaurels(Laurels.NOMINEES))
        assertFalse(isLaurels(app.aurora.silo.discover.Awards.BEST_PICTURE))
    }
}
