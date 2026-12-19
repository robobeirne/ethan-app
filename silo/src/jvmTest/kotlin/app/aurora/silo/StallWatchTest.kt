package app.aurora.silo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StallWatchTest {
    private var clock = 0L
    private val w = StallWatch { clock }

    private fun play(ms: Long): Boolean { var fired = false; val end = clock + ms; while (clock < end) { fired = w.update(true, false, 20_000, 0) || fired; clock += 250 }; return fired }
    private fun stall(ms: Long, buffered: Long = 0, silence: Long? = 0): Boolean {
        var fired = false; val end = clock + ms
        while (clock < end) { fired = w.update(false, true, buffered, silence) || fired; clock += 250 }
        return fired
    }
    private fun resume() = w.update(true, false, 5_000, 0)

    private fun started() { w.newPlan(hls = false); play(12_000) }

    @Test fun twoShortStallsFire() {
        started()
        stall(1_500); assertFalse(resume())
        play(30_000)
        stall(1_500); assertTrue(resume())
    }

    @Test fun oneLongStallFiresWhileItLasts() {
        started()
        assertTrue(stall(6_500))
    }

    @Test fun shortBlipsDoNotCount() {
        started()
        repeat(5) { stall(750); assertFalse(resume()); play(5_000) }
    }

    @Test fun stallsOutsideTheWindowDoNotAddUp() {
        started()
        stall(1_500); resume()
        play(130_000)
        stall(1_500); assertFalse(resume())
    }

    @Test fun graceAndSeeksAreExempt() {
        w.newPlan(hls = false)
        play(2_000)
        assertFalse(stall(7_000)) // inside the 10 s grace, then only 0 s past it... counts from the grace end
        resume(); play(20_000)
        w.exempt()
        assertFalse(stall(8_000))
        assertFalse(resume())
    }

    @Test fun nothingBeforeTheFirstFrame() {
        w.newPlan(hls = false)
        assertFalse(stall(20_000))
    }

    @Test fun silentLinkIsAnOutage() {
        started()
        assertFalse(stall(8_000, silence = 5_000))
        // On HLS the server may hold a segment request silent for a while: 5 s is not an outage there.
        w.newPlan(hls = true); play(12_000)
        assertTrue(stall(7_000, silence = 5_000))
    }

    @Test fun ampleBufferMeansTheDecoderIsBehind() {
        started()
        assertFalse(stall(9_000, buffered = 12_000))
        assertFalse(resume())
    }

    @Test fun suppressionHoldsTheTriggerOff() {
        started()
        w.suppress(StallWatch.NO_LOWER_COOLDOWN_MS)
        assertFalse(stall(7_000))
    }

    @Test fun stepDownIsExact() {
        assertEquals(15484, stepDown(22120))
        assertEquals(44100, stepDown(63000))
    }
}
