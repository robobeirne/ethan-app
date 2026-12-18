package app.aurora.silo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules from the 0.46.1 retest of the release-candidate check, Part B, on a Fire TV Cube. */
class RcPartB2Test {
    /** The first stretch of picture subtitles took 40 s to come in whole, and nothing showed until then. */
    @Test fun picturesStillStreamingInAreUsedEverySecond() {
        assertTrue("a second on, more bytes in", Sup.partDue(lastMs = 0, nowMs = 1_000, lastBytes = 0, bytes = 4_096))
        assertFalse("too soon", Sup.partDue(lastMs = 0, nowMs = 400, lastBytes = 0, bytes = 4_096))
        assertFalse("nothing new came in", Sup.partDue(lastMs = 0, nowMs = 5_000, lastBytes = 4_096, bytes = 4_096))
    }

    /** A text subtitle came back with 0 bytes after 13 s, and nothing ever showed. */
    @Test fun anEmptyTextSubtitleIsAskedForOnceMore() {
        assertTrue(Sup.askAgain(ok = true, bytes = 0, attempt = 1))
        assertTrue("no body at all", Sup.askAgain(ok = true, bytes = null, attempt = 1))
        assertFalse("once only", Sup.askAgain(ok = true, bytes = 0, attempt = 2))
        assertFalse("a file with lines in it", Sup.askAgain(ok = true, bytes = 800, attempt = 1))
        assertFalse("an error answer is not asked again", Sup.askAgain(ok = false, bytes = 0, attempt = 1))
    }
}
