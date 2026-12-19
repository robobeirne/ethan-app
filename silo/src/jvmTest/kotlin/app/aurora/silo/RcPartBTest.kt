package app.aurora.silo

import app.aurora.silo.lounge.Idle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules from the release-candidate check, Part B, on a Fire TV Cube. */
class RcPartBTest {
    /** Play after a 70 s pause took 25 s to a picture: the server had closed the idle connection. */
    @Test fun playAfterALongSilentPauseOpensTheConnectionAgain() {
        assertTrue(Idle.reopen(pausedMs = 70_000, silentMs = 70_000))
        assertFalse("a short pause keeps the connection", Idle.reopen(pausedMs = 20_000, silentMs = 20_000))
        assertFalse("bytes still flowing during the pause: the connection is alive", Idle.reopen(pausedMs = 70_000, silentMs = 5_000))
        assertFalse("nothing known of the connection: leave it", Idle.reopen(pausedMs = 70_000, silentMs = null))
    }

    /** Two 4K films never showed a picture subtitle: 240 s of the film took the server longer than 40 s to read. */
    @Test fun aSlowServerIsAskedForShorterStretches() {
        assertEquals(Sup.WINDOW_S, Sup.windowS(false))
        assertEquals(Sup.SHORT_WINDOW_S, Sup.windowS(true))
        assertTrue("half the read", Sup.SHORT_WINDOW_S * 2 <= Sup.WINDOW_S)
        assertTrue("a short stretch still outlasts its lead and the renewal", Sup.SHORT_WINDOW_S > Sup.LEAD_S + Sup.RENEW_S)
        assertEquals("https://silo.example/a/4.sup?windowed=1&position=10.000&duration=120", Sup.windowUrl("https://silo.example/a/4.sup", 10.0, Sup.SHORT_WINDOW_S))
    }

    @Test fun theAskingLastsLongEnoughForTheServerToCopyTheTrack() {
        assertTrue("about a quarter of an hour", Sup.WAITS_MS.sum() >= 15 * 60_000L)
        assertTrue("never more than two minutes between asks", Sup.WAITS_MS.all { it <= 120_000L })
    }

    @Test fun aStretchCutOffByTheClockIsHeldOnlyToItsLastPicture() {
        val from = 600_000_000L
        val shots = listOf(Sup.Shot(from + 5_000_000, ByteArray(0)), Sup.Shot(from + 40_000_000, ByteArray(0)))
        assertEquals("a whole answer holds the stretch asked for", from + 120_000_000L, Sup.heldTo(from, 120, true, shots))
        assertEquals("a cut answer holds up to its last picture", from + 41_000_000L, Sup.heldTo(from, 120, false, shots))
        assertEquals(from + 120_000_000L, Sup.heldTo(from, 120, false, emptyList()))
    }
}
