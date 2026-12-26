package app.aurora.touch

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.offline.DownloadCapability
import app.aurora.silo.offline.QualityOption
import app.aurora.touch.design.Glance
import app.aurora.touch.design.Subject
import app.aurora.touch.design.wholeWords
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The small rules of the pages, apart from any page. */
class RulesTest {
    @Test fun aCutLineEndsOnAWordThatMeansSomething() {
        assertEquals("The Lion…", wholeWords("The Lion and the Witch", 16))
        assertEquals("Salt…", wholeWords("Salt & Smoke", 7))
        assertEquals("One night…", wholeWords("One night, when the sea went out", 21))
        assertNull(wholeWords("Short", 9))
    }

    @Test fun aStoryIsCutAfterASentence() {
        val t = "A navigator maps the border between day and night. When the ship loses its last beacon she turns back. Nobody follows."
        assertEquals("A navigator maps the border between day and night.", shortOf(t, 80))
        assertEquals("A navigator maps the border between day and night. When the ship loses its last beacon she turns back.", shortOf(t, 110))
        assertEquals("Too short to cut.", shortOf("Too short to cut.", 80))
    }

    @Test fun aGridLeavesNoLonePosterOnItsLastRow() {
        for (base in 4..8) for (count in 1..base * 3) {
            val c = evenColumns(base, count)
            assertTrue(c in minOf(3, base - 2)..base + 1, "$base columns became $c")
            if (count > c) assertTrue(count % c != 1 || (maxOf(3, base - 2)..base + 1).all { count % it == 1 || (it - count % it) % it >= (c - count % c) % c }, "$count titles in $c columns end on one")
        }
        assertEquals(4, evenColumns(5, 8))
        assertEquals(6, evenColumns(6, 400))
    }

    @Test fun aFewCardsGrowToTakeTheRowAndManyKeepTheirSize() {
        assertEquals((1116.dp - 36.dp) / 3.4f, roomyCard(279.dp, 12, 1100.dp, 12.dp))
        assertEquals(279.dp * 1.4f, roomyCard(279.dp, 1, 1100.dp, 12.dp))
        assertEquals((1100.dp - 24.dp) / 3, roomyCard(279.dp, 3, 1100.dp, 12.dp))
        assertEquals(200.dp, roomyCard(200.dp, 1, 380.dp, 12.dp))
    }

    @Test fun aSizeIsCalledByAPlainWord() {
        fun cap(vararg kbps: Int) = DownloadCapability("available", true, true, listOf("original") + kbps.map { "${it / 1000}mbps" }, kbps.map { QualityOption("${it / 1000}mbps", kbps = it) }, true, true)
        val three = cap(10_000, 5_000, 2_000)
        assertEquals(listOf("Best", "High", "Good", "Small"), listOf("original", "10mbps", "5mbps", "2mbps").map { qualityWord(it, three) })
        val five = cap(20_000, 10_000, 5_000, 2_000, 1_000)
        assertEquals(listOf("Very high", "High", "Good", "Small", "Smallest"), listOf("20mbps", "10mbps", "5mbps", "2mbps", "1mbps").map { qualityWord(it, five) })
        assertEquals("Good", qualityWord("5mbps", cap(5_000)))
    }

    @Test fun dataIsSaidInGigabytesAnHour() {
        assertEquals("9 GB", hourText(20_000)); assertEquals("3.6 GB", hourText(8_000)); assertEquals("0.9 GB", hourText(2_000))
    }

    @Test fun thePictureMovesUntilItsSubjectStandsClear() {
        val box = Size(400f, 600f); val free = Rect(0.3f, 0.2f, 0.7f, 0.5f)
        val r = Subject.place(box, 16f / 9f, Offset(0.8f, 0.5f), free)
        val x = r.left + 0.8f * r.width
        assertTrue(x in 0.3f * 400f - 1..0.7f * 400f + 1, "the subject stands at $x")
        assertTrue(r.left <= 0f && r.right >= box.width, "no bare side")
        // With nothing to find it stands in the middle.
        val m = Subject.place(box, 16f / 9f, null, free)
        assertEquals(200f, m.center.x, 0.5f)
        // Down it goes only as far as the page's ground takes over.
        val low = Subject.place(Size(1000f, 500f), 2f, Offset(0.5f, 0.9f), free, foot = 0.4f)
        assertTrue(low.top >= -200.5f && low.top < 0f, "the top is at ${low.top}")
    }

    @Test fun theSubjectOfAPictureIsWhatDiffers() {
        val sky = 0xFF405060.toInt(); val figure = 0xFFE0C090.toInt()
        val px = IntArray(Subject.W * Subject.H) { i -> val x = i % Subject.W; val y = i / Subject.W; if (x in 22..25 && y in 5..12) figure else sky }
        val at = assertNotNull(Subject.find(px))
        assertTrue(at.x in 0.62f..0.85f && at.y in 0.3f..0.7f, "found at $at")
        assertNull(Subject.find(IntArray(px.size) { sky }))
    }

    @Test fun aPageKnowsTheTitleItsCardShowed() {
        repeat(40) { Glance.keep(Item("t$it", type = "movie", title = "T$it")) }
        assertEquals("T39", Glance.of("t39")?.title); assertNull(Glance.of("t1"))
    }

    @Test fun aPlaceComesBackAsItWasLeft() {
        val nav = Nav(Gate.Library)
        nav.choose(Tab.Films); nav.open(Page.Title("a", "A"))
        nav.choose(Tab.Series)
        assertTrue(nav.pages.isEmpty())
        nav.choose(Tab.Films)
        assertEquals(listOf<Page>(Page.Title("a", "A")), nav.pages.toList())
        // One more tap closes what is open, the next goes to the top.
        nav.choose(Tab.Films); assertTrue(nav.pages.isEmpty())
        val was = nav.again; nav.choose(Tab.Films); assertEquals(was + 1, nav.again)
    }

    @Test fun theWordsOfAPageFollowItsPicture() {
        assertEquals(0f, wordsAt(0.4f)); assertEquals(1f, wordsAt(1f)); assertTrue(wordsAt(0.7f) in 0.3f..0.6f)
    }
}
