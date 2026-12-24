package app.aurora.tv.ui.player

import app.aurora.silo.Chapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StopsTest {
    @Test fun aFilesOwnChaptersCount() {
        val c = listOf(Chapter(0, "Opening", 0.0, 300.0), Chapter(1, "Arrival", 300.0, 900.0))
        val s = Stops.of(c, 900.0)
        assertFalse(s.even); assertTrue(s.any); assertEquals(c, s.list)
    }

    @Test fun aFilmWithNoneGetsEvenSteps() {
        val s = Stops.of(emptyList(), 7200.0)
        assertTrue(s.even)
        assertEquals(24, s.list.size)
        assertEquals(listOf(0.0, 300.0, 600.0), s.list.take(3).map { it.start })
        assertEquals(7200.0, s.list.last().end, 0.0)
        // One chapter for the whole film is none.
        assertTrue(Stops.of(listOf(Chapter(0, "Film", 0.0, 7200.0)), 7200.0).even)
        assertEquals("a 45 minute episode goes in twos", 120.0, Stops.of(emptyList(), 2700.0).list[1].start, 0.0)
    }

    @Test fun aShortClipOrAnUnknownLengthHasNoStrip() {
        assertFalse(Stops.of(emptyList(), 0.0).any)
        assertFalse(Stops.of(emptyList(), 400.0).any)
    }
}
