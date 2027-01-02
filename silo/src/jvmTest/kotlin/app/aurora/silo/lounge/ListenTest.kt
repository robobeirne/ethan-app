package app.aurora.silo.lounge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenTest {
    @Test fun aLockedScreenKeepsTheSoundOnlyInListenMode() {
        assertEquals(Listen.Away.PlaysOn, Listen.away(listening = true, wantsPlay = true, over = false))
        assertEquals("not listening: the stream goes back, as before", Listen.Away.Parks, Listen.away(listening = false, wantsPlay = true, over = false))
        assertEquals("paused when the screen locked", Listen.Away.Parks, Listen.away(listening = true, wantsPlay = false, over = false))
        assertEquals("the film is over", Listen.Away.Parks, Listen.away(listening = true, wantsPlay = true, over = true))
        assertEquals(Listen.Away.Parks, Listen.dismissed())
    }

    @Test fun aLongPauseOutOfSightGivesTheStreamBack() {
        assertTrue(Listen.holds(listening = true, pausedMs = 60_000))
        assertFalse(Listen.holds(listening = true, pausedMs = Listen.PAUSE_KEEPS_MS))
        assertFalse(Listen.holds(listening = false, pausedMs = 0))
    }

    @Test fun afterACallTheFilmPlaysOnOnlyIfItPlayedBeforeAndTheCallWasShort() {
        assertTrue(Listen.resumes(listening = true, playedBefore = true, mayResume = true, goneMs = 120_000))
        assertFalse("paused before the call", Listen.resumes(listening = true, playedBefore = false, mayResume = true, goneMs = 1_000))
        assertFalse("the system says not to", Listen.resumes(listening = true, playedBefore = true, mayResume = false, goneMs = 1_000))
        assertFalse("an hour on the phone", Listen.resumes(listening = true, playedBefore = true, mayResume = true, goneMs = 3_600_000))
        assertFalse(Listen.resumes(listening = false, playedBefore = true, mayResume = true, goneMs = 1_000))
    }

    @Test fun theEndOfAnEpisodePlaysOnOnlyWhereItWouldByItself() {
        fun end(listening: Boolean = true, out: Boolean = true, next: Boolean = true, auto: Boolean = true, sleep: Boolean = false, asks: Boolean = false) =
            Listen.atEnd(listening, out, next, auto, sleep, asks)
        assertEquals(Listen.End.Next, end())
        assertEquals("the last episode", Listen.End.Stop, end(next = false))
        assertEquals("the sleep timer said the end of this one", Listen.End.Stop, end(sleep = true))
        assertEquals("autoplay off, and nobody to press", Listen.End.Stop, end(auto = false))
        assertEquals("nobody to answer Still watching?", Listen.End.Stop, end(asks = true))
        assertEquals("in sight, the card waits for a tap", Listen.End.Wait, end(out = false, auto = false))
        assertEquals("in sight, the question is asked", Listen.End.Wait, end(out = false, asks = true))
        assertEquals("not listening, in sight: as it always was", Listen.End.Next, end(listening = false, out = false))
    }

    @Test fun theWords() {
        assertEquals("Stop after this episode", Listen.sleepLabel(-1, episode = true))
        assertEquals("Stop after this film", Listen.sleepLabel(-1, episode = false))
        assertEquals("Stop after 30 minutes", Listen.sleepLabel(30, episode = true))
        assertEquals("41:07 of 1:52:00", Listen.place(2467.0, 6720.0))
        assertEquals("0:05", Listen.place(5.0, 0.0))
        assertEquals(15, Listen.JUMP_S)
    }
}
