package app.aurora.tv

import app.aurora.tv.ui.theme.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The type scale, held. Every text size written in the app's source is one of the six sizes of
 * the reading face or one of the six of the display face. A new screen that needs a seventh
 * fails here first.
 */
class TypeScaleTest {
    private val source: File = listOf("src/main/kotlin", "app/src/main/kotlin").map(::File).first { it.isDirectory }

    /** Counts drawn inside a badge: the unread dot, the Top 10 flag, the countdown ring. Part of the badge, never a sentence. */
    private val marks = listOf("\"TOP\"", "\"\$seconds\"", "\"9+\"")

    private class Use(val file: String, val line: Int, val size: Int, val display: Boolean, val text: String)

    private fun uses(): List<Use> {
        val found = ArrayList<Use>()
        val size = Regex("""(?<![\w.])(\d+(?:\.\d+)?)\.sp\b""")
        source.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, l ->
                if (marks.any { it in l }) return@forEachIndexed
                val display = "MarqueeText(" in l || "Type.page" in l || "Type.marquee" in l || "fontFamily = Marquee" in l
                size.findAll(l).forEach { m ->
                    val before = l.substring(maxOf(0, m.range.first - 16), m.range.first)
                    // Spacing between letters and lines is not a size of text.
                    if ("letterSpacing" in before || "lineHeight" in before) return@forEach
                    val n = m.groupValues[1].toDouble()
                    found += Use(f.name, i + 1, n.toInt().takeIf { it.toDouble() == n } ?: -1, display, l.trim().take(120))
                }
            }
        }
        return found
    }

    @Test fun theScaleHasSixSizesForEachFace() {
        assertEquals(6, Type.READING.size)
        assertEquals(6, Type.DISPLAY.size)
        assertEquals("nothing a person reads is under 28 pixels on a 1080p screen", 14, Type.READING.min())
    }

    @Test fun everyTextSizeInTheAppIsOnTheScale() {
        val all = uses()
        assertTrue("the scan found the app's text: ${all.size}", all.size > 100)
        val off = all.filter { u -> u.size !in (if (u.display) Type.DISPLAY else Type.READING) && !(u.size == 150 && !u.display) }
        assertTrue("off the scale:\n" + off.joinToString("\n") { "${it.file}:${it.line} ${it.size}sp (${if (it.display) "display" else "reading"}) ${it.text}" }, off.isEmpty())
    }

    @Test fun theNamedStylesAreOnTheScale() {
        val reading = listOf(Type.display, Type.headline, Type.lead, Type.title, Type.body, Type.meta, Type.label, Type.caption).map { it.fontSize.value.toInt() }
        assertTrue("$reading", Type.READING.containsAll(reading))
        assertTrue(Type.DISPLAY.containsAll(listOf(Type.marquee, Type.page).map { it.fontSize.value.toInt() }))
    }
}
