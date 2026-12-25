package app.aurora.phone

import app.aurora.touch.design.Scale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The type scale, the ruler, the corners and the icons, held for the phone, the tablet, the iPhone
 * and the iPad. A new screen that needs one size more fails here first.
 */
class DesignRulesTest {
    private val roots: List<File> = listOf("touch/src/commonMain/kotlin", "touch/src/androidMain/kotlin", "touch/src/iosMain/kotlin", "phone/src/main/kotlin", "ios/src/iosMain/kotlin")
        .map { p -> listOf(File(p), File("../$p")).first { it.isDirectory } }

    /** DemoArt paints posters: the size of a film's name on its poster is part of the picture. */
    private fun lines(use: (File, Int, String) -> Unit) = roots.forEach { r ->
        r.walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "DemoArt.kt" }.forEach { f -> f.readLines().forEachIndexed { i, l -> use(f, i + 1, l) } }
    }

    @Test fun sixSizesAndNoTwoAreNeighbours() {
        // A phone has six, a tablet its own six: read from further away, on more paper.
        for (scale in listOf(Scale.SIZES, Scale.ROOMY)) {
            assertEquals(6, scale.size)
            // 14 in the hand; a tablet is read from further off and has nothing under 16.
            assertEquals("the smallest a hand-held screen reads well", if (scale === Scale.ROOMY) 16 else 14, scale.min())
            scale.sorted().zipWithNext().forEach { (a, b) -> assertTrue("$a and $b nearly match", b >= a * 1.14f) }
        }
    }

    @Test fun everyTextSizeIsOnTheScale() {
        val off = ArrayList<String>(); var seen = 0
        val size = Regex("""(?<![\w.])(\d+(?:\.\d+)?)\.sp\b""")
        lines { f, n, l ->
            size.findAll(l).forEach { m ->
                // The name the number is given to: the space between lines and letters is no text size.
                val given = Regex("""(\w+)\s*=(?!=)""").findAll(l.substring(0, m.range.first)).lastOrNull()?.groupValues?.get(1)
                if (given == "letterSpacing" || given == "lineHeight") return@forEach
                seen++
                // A size only tablets have stands where the tablet is asked for.
                val on = if ("roomy" in l) Scale.SIZES + Scale.ROOMY else Scale.SIZES
                if (m.groupValues[1].toDoubleOrNull() !in on.map { it.toDouble() }) off += "${f.name}:$n ${m.value} ${l.trim().take(120)}"
            }
        }
        assertTrue("the scan found the app's text: $seen", seen > 30)
        assertTrue("off the scale:\n" + off.joinToString("\n"), off.isEmpty())
    }

    /** What stands between two things is 4, 8, 12, 16, 24, 32 or 48. Hairlines of 1 and 2 are drawing, and past 56 it is a page's own layout. */
    @Test fun everySpaceIsOnTheRuler() {
        val ruler = setOf(0, 1, 2, 4, 8, 12, 16, 24, 32, 48)
        val call = Regex("""(?:\.padding|PaddingValues|\bGap|spacedBy)\(([^()]*)\)""")
        val off = ArrayList<String>()
        lines { f, n, l ->
            call.findAll(l).forEach { m ->
                Regex("""(?<![\w.\-+*/ ])\s*(\d+(?:\.\d+)?)\.dp(?!\s*[-+*/])""").findAll(m.groupValues[1]).forEach { v ->
                    val d = v.groupValues[1].toDouble()
                    if (d < 56 && (d % 1 != 0.0 || d.toInt() !in ruler)) off += "${f.name}:$n ${v.value.trim()} in ${l.trim().take(120)}"
                }
            }
        }
        assertTrue("off the ruler:\n" + off.joinToString("\n"), off.isEmpty())
    }

    /** Three corners and the pill, all from the look in use. */
    @Test fun everyCornerComesFromTheLook() {
        val off = ArrayList<String>()
        lines { f, n, l -> if (Regex("""RoundedCornerShape\([^)]*\b\d+(\.\d+)?\.dp""").containsMatchIn(l)) off += "${f.name}:$n ${l.trim().take(120)}" }
        assertTrue("corners set by hand:\n" + off.joinToString("\n"), off.isEmpty())
    }

    /** One icon set, drawn for this app. */
    @Test fun noBorrowedIcons() {
        val off = ArrayList<String>()
        lines { f, n, l -> if ("material.icons" in l) off += "${f.name}:$n" }
        assertTrue("Material's icons:\n" + off.joinToString("\n"), off.isEmpty())
    }
}
