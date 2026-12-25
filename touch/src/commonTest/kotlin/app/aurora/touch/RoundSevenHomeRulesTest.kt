package app.aurora.touch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.touch.design.CINEMA
import app.aurora.touch.design.Subject
import app.aurora.touch.design.plate
import app.aurora.touch.design.riseOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The seventh round's rules for Home, its cards and its pictures. */
class RoundSevenHomeRulesTest {
    private fun section(id: String, n: Int, day: Int) = HomeSection(id, id, "continue_watching", items = List(n) { Item("$id$it", "movie", "$id$it", progressUpdatedAt = "2026-01-${day + it}T00:00:00Z") })

    @Test fun aPhoneHasOneRowOfWhatWasBegun() {
        val films = section(CW_FILMS, 5, 10); val series = section(CW_SERIES, 4, 20)
        val phone = begunRows(listOf(films, series), wide = false)
        assertEquals(listOf(CW_ALL), phone.map { it.id })
        assertEquals("${CW_SERIES}3", phone.first().items.first().id, "the last watched is first, film or series")
        assertEquals(9, phone.first().items.size)
        assertEquals(2, begunRows(listOf(films, series), wide = true).size, "two long rows have room on a wide page")
        assertEquals(1, begunRows(listOf(films, section(CW_SERIES, 1, 20)), wide = true).size)
        assertEquals(CW_FILMS, begunRows(listOf(films), wide = false).single().id)
    }

    @Test fun cardsAreCutClearlyOrStandInTheMargins() {
        for (room in 560..1500 step 7) for (count in 1..14) {
            val w = roomyCard(279.dp, count, room.dp, 12.dp).value; val step = w + 12f; val all = count * step - 12f
            assertTrue(w <= 279 * 1.4f + 0.1f && w >= 279 * 0.75f, "$count cards in $room: $w")
            if (all <= room + 0.5f) continue
            // What shows of the card that the window's edge falls on.
            val share = ((room + 16f) % step) / w
            assertTrue(share in 0.35f..0.45f, "$count cards in $room: $share of the last one shows")
        }
    }

    /** A thing at the left and one at the right, as a tower and the sun: both stand clear of the words. */
    @Test fun aWideSubjectClearsTheWords() {
        val map = FloatArray(Subject.W * Subject.H)
        for (y in 6..13) { map[y * Subject.W + 8] = 1f / 24; map[y * Subject.W + 22] = 1f / 24; map[y * Subject.W + 23] = 1f / 24 }
        val box = Size(1280f, 576f); val words = 588f / 1280f
        val r = Subject.aside(box, 16f / 9f, Offset(0.55f, 0.5f), map, Rect(0.51f, 0.24f, 0.9f, 0.62f), words, 0.2f, 0.24f, 0.16f)
        assertTrue(Subject.covered(box, r, map, words, 0.2f) < 0.02f, "nothing of it lies under the words: $r")
        assertTrue(r.left + r.width * 24 / Subject.W <= 1280f, "and nothing left the window: $r")
        assertTrue(r.height >= box.height * 0.83f && r.right >= box.width - 1f, "the picture still fills its side: $r")
    }

    @Test fun underTabsAPictureMayBeginLower() {
        val box = Size(360f, 280f); val free = Rect(0.3f, 0.6f, 0.7f, 0.62f)
        val r = Subject.place(box, 16f / 9f, Offset(0.5f, 0.3f), free, foot = 0.16f, roof = 0.45f)
        assertTrue(r.top + 0.3f * r.height >= 0.6f * box.height - 1f, "its subject stands under the tabs: $r")
        assertEquals(0f, Subject.place(box, 16f / 9f, Offset(0.5f, 0.3f), free, foot = 0.16f).top, "elsewhere no picture leaves its top bare")
    }

    @Test fun aFilmsPlateStandsClearOfItsWords() {
        for (bare in listOf(true, false)) {
            val phone = plate(Size(411f, 457f), null, bare, 24f, 16f)
            assertTrue(phone.bottom < 457f * 0.7f && phone.height > 180f, "$phone")
            // Paper keeps the clock clear; Classic's frame begins at the very top, with no black band over it.
            if (bare) assertEquals(0f, phone.top) else assertTrue(phone.top >= 24f, "$phone")
            val wide = plate(Size(1280f, 576f), 0.46f, bare, 24f, 16f)
            assertTrue(wide.left >= 1280f * 0.46f - 1f && wide.bottom < 576f && wide.width > 600f, "$wide")
        }
        val c = plate(Size(1280f, 576f), 0.46f, true, 24f, 16f)
        assertEquals(CINEMA, c.width / c.height, 0.01f)
        assertEquals(1280f, c.right, "a cinema's frame runs to the edge"); assertEquals(0f, c.top, "and to the top")
    }

    @Test fun rowsRiseOneAfterAnother() {
        assertEquals(1f, riseOf(0, 0f)); assertEquals(0f, riseOf(0, 180f))
        assertTrue(riseOf(2, 100f) > riseOf(1, 100f) && riseOf(1, 100f) > riseOf(0, 100f))
        assertEquals(0f, riseOf(40, 420f), "the last one in sight is in place when the clock ends")
    }

    @Test fun letteringKeepsItsShapeOnTheWay() {
        val a = Rect(16f, 500f, 316f, 584f); val b = Rect(16f, 300f, 396f, 396f)
        for (k in listOf(0f, 0.3f, 0.5f, 1f)) letteringAt(a, b, k).let { assertEquals(a.width / a.height, it.width / it.height, 0.001f); assertEquals(16f, it.left) }
        assertEquals(b.top, letteringAt(a, b, 1f).top); assertEquals(b.height, letteringAt(a, b, 1f).height)
    }
}
