package app.aurora.silo.lounge

import app.aurora.silo.CastMember
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SixDegreesTest {
    /** An invented cast table: each title and who played in it. [crew] are credits that are no part played. */
    private class Table(val casts: Map<String, List<String>>, val crew: Map<String, List<String>> = emptyMap(), val broken: Set<String> = emptySet()) : CastSource {
        val asked = ArrayList<String>()
        var together = 0; var most = 0
        private fun star(id: String) = CastMember(id.uppercase(), personId = id)
        private fun card(t: String) = Item(t, type = "movie", title = t.replaceFirstChar { it.uppercase() })
        private suspend fun <T> count(what: String, v: () -> T): T {
            synchronized(asked) { asked += what; together++; most = maxOf(most, together) }
            try { delay(5); if (what in broken) error("no answer"); return v() } finally { synchronized(asked) { together-- } }
        }
        override suspend fun credits(person: String) = count("p:$person") { (casts.filterValues { person in it }.keys + crew[person].orEmpty()).map(::card) }
        override suspend fun title(id: String) = count("t:$id") { card(id).copy(cast = casts.getValue(id).map(::star)) }
    }
    private fun s(id: String) = Star(id, id.uppercase())

    /** a and b share "one"; b and c share "two"; c and d share "three"; d and e share "four"; e and f share "five". */
    private val chain = mapOf("one" to listOf("a", "b"), "two" to listOf("b", "c"), "three" to listOf("c", "d"), "four" to listOf("d", "e"), "five" to listOf("e", "f"), "alone" to listOf("z"))

    @Test fun twoInOneTitleAreOneStepAndThreeQuestions() = runTest {
        val t = Table(chain); val index = CastIndex()
        val r = SixDegrees.search(s("a"), s("b"), index, t) as Degrees.Found
        assertEquals(1, r.steps); assertEquals("one", r.links[0].title.id)
        assertEquals("A was in One with B.", SixDegrees.sentence(r.links))
        assertEquals("each one's titles, and the cast of the one they share: ${t.asked}", setOf("p:a", "p:b", "t:one"), t.asked.toSet())
        assertEquals(3, r.looked.asked)
    }

    @Test fun theShortestChainIsFoundFromBothEnds() = runTest {
        val t = Table(chain + mapOf("long1" to listOf("a", "x"), "long2" to listOf("x", "y"), "long3" to listOf("y", "d")))
        val r = SixDegrees.search(s("a"), s("d"), CastIndex(), t) as Degrees.Found
        assertEquals(listOf("one", "two", "three"), r.links.map { it.title.id })
        assertEquals(listOf("a", "b", "c", "d"), listOf(r.links[0].from.id) + r.links.map { it.to.id })
        assertEquals("A was in One with B, who was in Two with C, who was in Three with D.", SixDegrees.sentence(r.links))
        assertTrue(r.whole)
        assertTrue("never more than four questions at once: ${t.most}", t.most <= SixDegrees.AT_ONCE)
        assertEquals("nothing is asked twice", t.asked.size, t.asked.toSet().size)
    }

    @Test fun fourStepsAreFoundAndFiveAreNot() = runTest {
        val four = SixDegrees.search(s("a"), s("e"), CastIndex(), Table(chain)) as Degrees.Found
        assertEquals(4, four.steps)
        val five = SixDegrees.search(s("a"), s("f"), CastIndex(), Table(chain))
        assertTrue("$five", five is Degrees.None && five.exhausted)
        assertEquals("No link found within 4 steps on this shelf", SixDegrees.noneWords())
        val island = SixDegrees.search(s("a"), s("z"), CastIndex(), Table(chain))
        assertTrue("someone with no title in common with anybody: $island", island is Degrees.None && island.exhausted)
        assertEquals("the same person is no chain", 0, (SixDegrees.search(s("a"), s("a"), CastIndex(), Table(chain)) as Degrees.Found).steps)
    }

    @Test fun aCreditThatIsNoPartPlayedDoesNotLink() = runTest {
        // b directed "shortcut", in which d plays. The server lists it among b's titles all the same.
        val t = Table(chain + ("shortcut" to listOf("d", "q")), crew = mapOf("b" to listOf("shortcut")))
        val r = SixDegrees.search(s("a"), s("d"), CastIndex(), t) as Degrees.Found
        assertEquals("the way through the film b only directed is not taken", listOf("one", "two", "three"), r.links.map { it.title.id })
        // a directed a film with f in it: no chain of parts played joins them.
        val none = SixDegrees.search(s("a"), s("f"), CastIndex(), Table(chain, crew = mapOf("a" to listOf("five"))))
        assertTrue("$none", none is Degrees.None)
    }

    @Test fun whatWasReadIsKeptSoTheNextSearchAsksNothing() = runTest {
        val t = Table(chain); val index = CastIndex()
        SixDegrees.search(s("a"), s("d"), index, t)
        val first = t.asked.size
        assertTrue(first > 0)
        val again = SixDegrees.search(s("a"), s("d"), index, t) as Degrees.Found
        assertEquals("the second search asks nothing", first, t.asked.size)
        assertEquals(0, again.looked.asked); assertEquals(3, again.steps)
        // And the same after the index was written down and read back.
        val kept = CastIndex.decode(index.encode())
        val third = SixDegrees.search(s("d"), s("a"), kept, t) as Degrees.Found
        assertEquals(first, t.asked.size); assertEquals(listOf("three", "two", "one"), third.links.map { it.title.id })
        assertEquals("the index alone knows the chain too", 3, SixDegrees.known(s("a"), s("d"), kept)?.size)
        assertNull("and says nothing where it holds none", SixDegrees.known(s("a"), s("z"), kept))
        assertEquals(0, CastIndex.decode("not an index").titlesKnown); assertEquals(0, CastIndex.decode(null).titlesKnown)
    }

    @Test fun aSearchStopsAtItsLimitOfQuestionsAndTheNextCarriesOn() = runTest {
        // A wide shelf: a and b each played in twelve films with four strangers each, and one stranger of each side shares a film.
        val wide = HashMap<String, List<String>>()
        (0 until 12).forEach { i -> wide["a$i"] = listOf("a") + (0 until 4).map { "xa${i}_$it" }; wide["b$i"] = listOf("b") + (0 until 4).map { "xb${i}_$it" } }
        wide["bridge"] = listOf("xa11_3", "xb11_3")
        val t = Table(wide); val index = CastIndex()
        val looks = ArrayList<Looked>()
        val first = SixDegrees.search(s("a"), s("b"), index, t, cap = 30) { looks += it }
        assertTrue("thirty questions do not reach the bridge: $first", first is Degrees.None && !first.exhausted)
        assertTrue("the limit holds: ${t.asked.size}", t.asked.size <= 30)
        assertTrue("the page hears how far the search has come", looks.size > 2 && looks.last().titles > 0)
        assertTrue(looks.last().words.startsWith("Looked at "))
        var r: Degrees = first
        var rounds = 0
        while (r !is Degrees.Found && rounds++ < 10) r = SixDegrees.search(s("a"), s("b"), index, t, cap = 30)
        assertEquals("further searches carry on from what was read", listOf("a11", "bridge", "b11"), (r as Degrees.Found).links.map { it.title.id })
        assertEquals("nothing was asked twice on the way", t.asked.size, t.asked.toSet().size)
    }

    @Test fun aTitleTheServerCannotReadIsPassedOver() = runTest {
        val t = Table(chain + ("other" to listOf("b", "c")), broken = setOf("t:two"))
        val r = SixDegrees.search(s("a"), s("d"), CastIndex(), t) as Degrees.Found
        assertEquals(listOf("one", "other", "three"), r.links.map { it.title.id })
    }

    @Test fun withoutASourceOnlyTheIndexAnswers() = runTest {
        val index = CastIndex()
        val none = SixDegrees.search(s("a"), s("b"), index, null)
        assertTrue("nothing known and nobody to ask: $none", none is Degrees.None && !none.exhausted)
        index.learn(Item("one", title = "One", cast = listOf(CastMember("A", personId = "a"), CastMember("B", personId = "b"), CastMember("No id"))))
        index.learn(Star("a", "A"), listOf(Item("one", title = "One"), Item("ep", type = "episode")))
        val found = SixDegrees.search(s("a"), s("b"), index, null) as Degrees.Found
        assertEquals(1, found.steps); assertEquals(0, found.looked.asked)
        assertEquals("only people with an id stand in a cast", listOf("a", "b"), index.cast("one"))
        assertEquals("episodes are no credits", listOf("one"), index.credits("a"))
    }

    @Test fun thePuzzleOfADayIsTheSameAllDayAndPrefersThreeSteps() = runTest {
        val t = Table(chain); val index = CastIndex()
        assertNull("an empty index has no pair to offer", SixDegrees.daily(index, 100))
        SixDegrees.warm(index, t, chain.keys.map { Item(it, title = it) }, most = 8)
        listOf("a", "b", "c", "d", "e", "f").forEach { index.learn(s(it), t.credits(it)) }
        val today = SixDegrees.daily(index, 20_000)!!
        val again = SixDegrees.daily(index, 20_000)!!
        assertEquals(today.a to today.b, again.a to again.b)
        assertEquals("a pair three steps apart is there to be drawn", 3, today.links?.size)
        assertEquals("Link ${today.a.name} to ${today.b.name} in 3", today.words)
        assertTrue("other days draw other pairs", (20_001L..20_012L).map { d -> SixDegrees.daily(index, d)!!.let { it.a.id + it.b.id } }.toSet().size > 2)
        assertTrue(index.faces(3).size == 3)
    }

    // ---- The demo library

    @Test fun theDemoLibraryHoldsAChainOfThreeSteps() = runTest {
        val demo = DemoCatalog(latencyMs = 0); val index = CastIndex()
        val seo = demo.person("p10").let { Star(it.id, it.name, it.photoUrl) }
        val rui = demo.person("p3").let { Star(it.id, it.name, it.photoUrl) }
        val r = SixDegrees.search(seo, rui, index, CatalogCast(demo))
        assertTrue("$r", r is Degrees.Found)
        assertEquals(listOf("Hanul", "Ice Road", "The Long Field"), (r as Degrees.Found).links.map { it.title.title })
        assertEquals("Mi-rae Seo was in Hanul with Yusuf Tan, who was in Ice Road with Ove Halvorsen, who was in The Long Field with Rui Andrade.", SixDegrees.sentence(r.links))
        assertTrue("the whole demo is read in fewer questions than the limit: ${r.looked.asked}", r.looked.asked < SixDegrees.CAP)
        assertNotNull(r.links[0].title.poster)
        val lea = demo.person("p11").let { Star(it.id, it.name, it.photoUrl) }
        val far = SixDegrees.search(seo, lea, index, CatalogCast(demo))
        assertTrue("five steps apart on the demo shelf: $far", far is Degrees.None && far.exhausted)
        assertFalse(index.together("p10", "p3")); assertTrue(index.together("p10", "p15"))
    }
}
