package app.aurora.silo.lounge

import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DuelsTest {
    private fun film(id: String) = Item(id, type = "movie", title = id)
    private fun pool(n: Int) = (1..n).map { film("f$it") }

    @Test fun theStepFallsFrom32To16OverTenDuels() {
        assertEquals(32.0, Ladder.k(0), 0.0)
        assertEquals(24.0, Ladder.k(5), 0.0)
        assertEquals(16.0, Ladder.k(10), 0.0)
        assertEquals(16.0, Ladder.k(400), 0.0)
        assertEquals(32.0, Ladder.k(-3), 0.0)
    }

    @Test fun equalsTradeHalfTheStepAndAnUpsetTradesMore() {
        val l = Ladder().won("a", "b")
        assertEquals(Rated("a", 1516, 1), l.of("a"))
        assertEquals(Rated("b", 1484, 1), l.of("b"))
        assertEquals(1, l.duels)
        assertEquals(Rated("never", 1500, 0), l.of("never"))
        // The lower one wins: more changes hands than when the higher one does.
        val upset = l.won("b", "a").of("b").rating - l.of("b").rating
        val expected = l.won("a", "b").of("a").rating - l.of("a").rating
        assertTrue("$upset > $expected", upset > expected)
        assertEquals(l.of("a"), l.won("a", "a").of("a"))
    }

    @Test fun aSettledFilmMovesLessThanANewOne() {
        var l = Ladder()
        repeat(12) { i -> l = if (i % 2 == 0) l.won("old", "x$i") else l.won("x$i", "old") }
        assertEquals(12, l.of("old").duels)
        val before = l.of("old").rating
        val after = l.won("new", "old")
        val lost = before - after.of("old").rating
        val won = after.of("new").rating - Ladder.START
        assertTrue("the newcomer gains $won, the settled film loses $lost", won > lost)
        assertTrue(lost in 1..16)
    }

    @Test fun theLadderIsKeptAsShortTextAndReadBack() {
        var l = Ladder()
        l = l.won("movie:heat-1995", "m,2").won("m,2", "series|3").passed("movie:heat-1995", "series|3")
        val text = l.encode()
        val back = Ladder.decode(text)
        listOf("movie:heat-1995", "m,2", "series|3").forEach { assertEquals(l.of(it), back.of(it)) }
        assertEquals(l.last, back.last)
        assertEquals(l.duels, back.duels)
        assertEquals(text, back.encode())
        assertTrue("id, rating and duels, a dozen signs past the id: ${text.length}", text.length < 90)
        // Nothing kept, or something else entirely: an empty ladder, never a crash.
        assertEquals(0, Ladder.decode("").size)
        assertEquals(0, Ladder.decode("rubbish").size)
        assertEquals(1, Ladder.decode("\u001ea\u001f12\u001f3\u001eb\u001fx\u001f1\u001e\u001f1\u001f1\u001ec\u001f5").size)
        assertEquals(Rated("a", 1512, 3), Ladder.decode("\u001ea\u001f12\u001f3").of("a"))
    }

    @Test fun theSamePairNeverMeetsTwiceInARow() {
        for (n in listOf(3, 4, 10, 40)) {
            var l = Ladder(); val random = Random(n); var before: Set<String>? = null
            repeat(300) { i ->
                val (a, b) = l.pair(pool(n), random)!!
                assertFalse(a.id == b.id)
                assertFalse("pool of $n, duel $i", setOf(a.id, b.id) == before)
                before = setOf(a.id, b.id)
                l = when (i % 5) { 0 -> l.passed(a.id, b.id); 1, 2 -> l.won(a.id, b.id); else -> l.won(b.id, a.id) }
            }
        }
    }

    @Test fun twoFilmsMeetOnceAndThenTheLadderWaits() {
        val l = Ladder()
        assertNull(l.pair(pool(1), Random(1)))
        assertNull(l.pair(emptyList(), Random(1)))
        val (a, b) = l.pair(pool(2), Random(1))!!
        assertNull(l.won(a.id, b.id).pair(pool(2), Random(1)))
        assertNull(l.passed(a.id, b.id).pair(pool(2), Random(1)))
        assertNotNull(l.won(a.id, b.id).pair(pool(3), Random(1)))
    }

    @Test fun theFilmWithFewestDuelsIsAskedAboutAndMeetsANearEqual() {
        var l = Ladder()
        // Six films have met often: f1 far ahead, f6 far behind, the others level.
        repeat(8) { l = l.won("f1", "f6"); l = l.won("f2", "f3").won("f3", "f2"); l = l.won("f4", "f5").won("f5", "f4") }
        val seen = HashMap<String, Int>()
        repeat(60) { s ->
            val (a, b) = l.pair(pool(6) + film("new"), Random(s))!!
            assertTrue("the film with no duels is one of the two", a.id == "new" || b.id == "new")
            val rival = if (a.id == "new") b.id else a.id
            seen[rival] = (seen[rival] ?: 0) + 1
        }
        assertTrue("it meets the level films, not the extremes: $seen", (seen["f1"] ?: 0) + (seen["f6"] ?: 0) < 6)
        // Both sides of the screen get it.
        assertEquals(2, (0..40).map { s -> l.pair(pool(6) + film("new"), Random(s))!!.first.id == "new" }.distinct().size)
    }

    @Test fun theTopListShowsAfterTwentyDuelsBestFirst() {
        var l = Ladder(); val random = Random(5); val films = pool(12)
        // The lower the number, the better the film: the viewer always picks it.
        var n = 0
        while (l.duels < 19) { val (a, b) = l.pair(films, random)!!; l = if (a.id.drop(1).toInt() < b.id.drop(1).toInt()) l.won(a.id, b.id) else l.won(b.id, a.id); n++ }
        assertFalse(l.ranked)
        val (a, b) = l.pair(films, random)!!
        l = if (a.id.drop(1).toInt() < b.id.drop(1).toInt()) l.won(a.id, b.id) else l.won(b.id, a.id)
        assertTrue(l.ranked)
        val top = l.top(films + film("never-met"))
        assertTrue(top.none { it.item.id == "never-met" })
        assertEquals((1..top.size).toList(), top.map { it.place })
        assertTrue(top.zipWithNext().all { (x, y) -> x.rated.rating >= y.rated.rating })
        assertTrue("the best film stands in the top three: ${top.map { it.item.id }}", top.take(3).any { it.item.id == "f1" })
        assertTrue(top.last().item.id in listOf("f10", "f11", "f12"))
        assertEquals(3, l.top(films, 3).size)
    }

    @Test fun thinDataSaysSoInPlainWords() {
        assertEquals("A first guess", Ladder.sure(1))
        assertEquals("Still settling", Ladder.sure(4))
        assertEquals("", Ladder.sure(6))
        val r = Ranked(1, film("a"), Rated("a", 1520, 2))
        assertEquals("A first guess", r.sure)
    }

    @Test fun duelsAreHeldBetweenWatchedFilmsAndSeriesOnlyWhenAsked() = runBlocking {
        val demo = DemoCatalog(0)
        val films = Ladder.pool(demo, series = false)
        assertTrue(films.isNotEmpty())
        assertTrue(films.all { it.played && !it.isSeries })
        val show = demo.query(app.aurora.silo.CatalogQuery(type = "series")).items.first()
        demo.setWatched(show.id, true)
        assertTrue(Ladder.pool(demo, series = false).none { it.isSeries })
        assertTrue(Ladder.pool(demo, series = true).any { it.id == show.id })
    }

    @Test fun onlySixHundredTitlesAreRemembered() {
        var l = Ladder()
        repeat(Ladder.KEPT) { l = l.won("a$it", "b$it") }
        assertEquals(Ladder.KEPT, l.size)
        assertTrue(l.encode().length < 12_000)
    }
}
