package app.aurora.tv

import app.aurora.tv.ui.theme.Type
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The type scale, the ruler and the corners, held. Every text size, space and corner written in the
 * app's source is on its scale. A new screen that needs one more fails here first.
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

    @Test fun theScaleHasSixSizesAndNoTwoAreNeighbours() {
        assertEquals(6, Type.SIZES.size)
        assertEquals("nothing a person reads is under 28 pixels on a 1080p screen", 14, Type.SIZES.min())
        Type.SIZES.zipWithNext().forEach { (a, b) -> assertTrue("$a and $b nearly match", b >= a * 1.14f) }
    }

    @Test fun everyTextSizeInTheAppIsOnTheScale() {
        val all = uses()
        assertTrue("the scan found the app's text: ${all.size}", all.size > 60)
        val off = all.filter { u -> u.size !in Type.SIZES && u.size != Type.NUMBER }
        assertTrue("off the scale:\n" + off.joinToString("\n") { "${it.file}:${it.line} ${it.size}sp ${it.text}" }, off.isEmpty())
    }

    @Test fun theNamedStylesAreOnTheScale() {
        val sizes = listOf(Type.display, Type.headline, Type.lead, Type.title, Type.body, Type.meta, Type.label, Type.caption, Type.marquee, Type.page).map { it.fontSize.value.toInt() }
        assertTrue("$sizes", Type.SIZES.containsAll(sizes))
    }

    /** One ruler for space: what stands between two things is 4, 8, 12, 16, 24, 32 or 48. Hairlines of 1 and 2 are drawing, and past 56 it is a page's own layout. */
    @Test fun everySpaceIsOnTheRuler() {
        val ruler = setOf(0, 1, 2, 4, 8, 12, 16, 24, 32, 48)
        val call = Regex("""(?:\.padding|PaddingValues|\bGap|spacedBy)\(([^()]*)\)""")
        val off = ArrayList<String>()
        source.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, l ->
                call.findAll(l).forEach { m ->
                    Regex("""(?<![\w.\-+*/ ])\s*(\d+(?:\.\d+)?)\.dp(?!\s*[-+*/])""").findAll(m.groupValues[1]).forEach { v ->
                        val n = v.groupValues[1].toDouble()
                        if (n < 56 && (n % 1 != 0.0 || n.toInt() !in ruler)) off += "${f.name}:${i + 1} ${v.value.trim()} in ${l.trim().take(120)}"
                    }
                }
            }
        }
        assertTrue("off the ruler:\n" + off.joinToString("\n"), off.isEmpty())
    }

    /** Three corners and the pill, all from the look in use. */
    @Test fun everyCornerComesFromTheLook() {
        val off = ArrayList<String>()
        source.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            f.readLines().forEachIndexed { i, l -> if (Regex("""RoundedCornerShape\(\d+(\.\d+)?\.dp""").containsMatchIn(l)) off += "${f.name}:${i + 1} ${l.trim().take(120)}" }
        }
        assertTrue("corners set by hand:\n" + off.joinToString("\n"), off.isEmpty())
    }
}
