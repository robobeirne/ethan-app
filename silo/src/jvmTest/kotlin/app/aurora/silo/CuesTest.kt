package app.aurora.silo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuesTest {
    @Test fun srt() {
        val c = Cues.read("\uFEFF1\r\n00:00:01,000 --> 00:00:02,500\r\n<i>Hello</i>\r\nthere\r\n\r\n2\r\n01:00:00,000 --> 01:00:02,000\r\n{\\an8}Up & away\r\n")
        assertEquals(2, c.size)
        assertNull(c.at(0.99)); assertEquals("Hello\nthere", c.at(1.0)); assertNull("gone at its end", c.at(2.5))
        assertEquals("Up & away", c.at(3601.0))
    }

    @Test fun webVtt() {
        val c = Cues.read("WEBVTT\n\nNOTE a remark\n\nSTYLE\n::cue { color: red }\n\nintro\n00:01.000 --> 00:02.000 line:10% align:start\n<v Ann>Fish &amp; chips &lt;3\n\n00:00:03.000 --> 00:00:04.000\n- One\n- Two\n")
        assertEquals("Fish & chips <3", c.at(1.5)); assertEquals("- One\n- Two", c.at(3.5)); assertEquals(2, c.size)
    }

    @Test fun ass() {
        val c = Cues.read("[Script Info]\nTitle: x\n\n[V4+ Styles]\nFormat: Name\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\\i1}Well, yes{\\i0}\\NNo\nComment: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,not shown\nDialogue: 0,0:00:01.00,0:00:03.00,Default,,0,0,0,,{\\p1}m 0 0 l 10 10\n")
        assertEquals("Well, yes\nNo", c.at(2.0)); assertEquals(1, c.size)
    }

    @Test fun linesThatOverlapStandUnderEachOther() {
        val c = Cues.read("1\n00:00:00,000 --> 00:00:10,000\nSign\n\n2\n00:00:02,000 --> 00:00:03,000\nWords\n\n3\n00:00:04,000 --> 00:00:05,000\nMore\n")
        assertEquals("Sign", c.at(1.0)); assertEquals("Sign\nWords", c.at(2.5)); assertEquals("Sign", c.at(3.5)); assertEquals("Sign\nMore", c.at(4.5)); assertNull(c.at(10.0))
    }

    @Test fun noEmptyLineBetweenCues() {
        val c = Cues.read("1\n00:00:01,000 --> 00:00:02,000\nOne\n2\n00:00:03,000 --> 00:00:04,000\n1984\n")
        assertEquals("One", c.at(1.0)); assertEquals("a number as the words", "1984", c.at(3.0))
    }

    @Test fun junkIsEmptyAndNoFault() {
        assertEquals(0, Cues.read("").size); assertEquals(0, Cues.read("<html>no</html>").size); assertNull(Cues.read("").at(1.0))
        assertTrue(Cues.knows("SRT")); assertTrue(Cues.knows("ass")); assertFalse("pictures", Cues.knows("sup"))
    }
}
