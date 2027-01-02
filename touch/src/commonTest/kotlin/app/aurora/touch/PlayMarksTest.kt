package app.aurora.touch

import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.PlayRequest
import app.aurora.silo.PlaybackPlan
import app.aurora.silo.SettingKeys
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Stream
import app.aurora.silo.Version
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayMarksTest {
    private fun started(segments: List<MarkerSegment>, start: Double = 0.0): StartedPlayback {
        val v = Version("f1", markerSegments = segments)
        val w = Item("e1", type = "episode", versions = listOf(v))
        return StartedPlayback(w, v, PlaybackPlan(delivery = "direct", stream = Stream("u")), "s", "i", "u", start)
    }

    @AfterTest fun reset() {
        Roaming.put(Roaming.SKIP_MODE, JsonPrimitive("ask"))
        Roaming.put(Roaming.SKIP_RECAP, JsonPrimitive(false))
        Roaming.put(SettingKeys.NEXT_PROMPT, JsonPrimitive(30))
    }

    @Test fun introOffersASkipButtonButNotInItsLastTwoSeconds() {
        val m = PlayMarks(started(listOf(MarkerSegment("intro", 60.0, 90.0))))
        assertNull(m.skipAt(59.0))
        assertEquals("intro", m.skipAt(70.0)?.kind)
        assertNull(m.skipAt(89.0))
        assertEquals("Skip Intro", PlayMarks.label("intro"))
    }

    @Test fun marksFromTheCrowdFillTheGapsAndSilosOwnWin() {
        val crowd = listOf(MarkerSegment("intro", 12.0, 78.0), MarkerSegment("credits", 1300.0, 1400.0))
        val bare = PlayMarks(started(emptyList()), crowd)
        assertEquals("intro", bare.skipAt(20.0)?.kind)
        assertNull(bare.skipAt(1350.0), "the crowd's end credits open Next Up, as Silo's do")
        assertTrue(bare.nextOpens(1300.0, 1400.0)); assertFalse(bare.nextOpens(1299.0, 1400.0))
        val own = PlayMarks(started(listOf(MarkerSegment("intro", 60.0, 90.0))), crowd)
        assertNull(own.skipAt(20.0), "Silo marked the intro: the crowd's is left out")
        assertEquals(listOf(60.0, 1300.0), own.segments.map { it.start })
        assertEquals(PlayMarks(started(listOf(MarkerSegment("intro", 60.0, 90.0)))).segments, PlayMarks(started(listOf(MarkerSegment("intro", 60.0, 90.0))), emptyList()).segments)
    }

    @Test fun endCreditsLeaveTheSkipToNextUp() {
        val m = PlayMarks(started(listOf(MarkerSegment("credits", 100.0, 120.0), MarkerSegment("credits", 1300.0, 1400.0))))
        assertEquals("credits", m.skipAt(110.0)?.kind)
        assertNull(m.skipAt(1350.0))
        assertFalse(m.nextOpens(1299.0, 1400.0))
        assertTrue(m.nextOpens(1300.0, 1400.0))
    }

    @Test fun withoutMarkersNextUpOpensAtTheProfilesPrompt() {
        Roaming.put(SettingKeys.NEXT_PROMPT, JsonPrimitive(20))
        val m = PlayMarks(started(emptyList()))
        assertFalse(m.nextOpens(1379.0, 1400.0))
        assertTrue(m.nextOpens(1380.0, 1400.0))
    }

    @Test fun skipsItselfOnceWhenTheProfileAsks() {
        val seg = MarkerSegment("recap", 0.0, 40.0)
        val m = PlayMarks(started(listOf(seg)))
        assertFalse(m.skipsItself(seg))
        Roaming.put(Roaming.SKIP_RECAP, JsonPrimitive(true))
        assertTrue(m.skipsItself(seg))
        assertFalse(m.skipsItself(seg))
    }

    @Test fun neverHidesTheIntroButton() {
        Roaming.put(Roaming.SKIP_MODE, JsonPrimitive("never"))
        assertNull(PlayMarks(started(listOf(MarkerSegment("intro", 60.0, 90.0)))).skipAt(70.0))
    }

    @Test fun aResumeStartsAFewSecondsEarlyAndANamedStartDoesNot() {
        val st = started(emptyList(), start = 600.0)
        assertEquals(600.0 - Prefs.resumeRewind, PlayMarks.startSeconds(PlayRequest("e1"), st))
        assertEquals(600.0, PlayMarks.startSeconds(PlayRequest("e1", startAt = 600.0), st))
        assertEquals(4.0, PlayMarks.startSeconds(PlayRequest("e1"), started(emptyList(), start = 4.0)))
    }

    @Test fun aRecapOrCreditsSetToNeverOffersNoButton() {
        val m = PlayMarks(started(listOf(MarkerSegment("recap", 60.0, 90.0), MarkerSegment("credits", 100.0, 120.0), MarkerSegment("credits", 1300.0, 1400.0))))
        try {
            Prefs.chooseSkipNever("recap", true)
            assertNull(m.skipAt(70.0)); assertEquals("credits", m.skipAt(110.0)?.kind)
            Prefs.chooseSkipNever("credits", true)
            assertNull(m.skipAt(110.0))
        } finally { Prefs.chooseSkipNever("recap", false); Prefs.chooseSkipNever("credits", false) }
        assertEquals("recap", m.skipAt(70.0)?.kind)
    }
}
