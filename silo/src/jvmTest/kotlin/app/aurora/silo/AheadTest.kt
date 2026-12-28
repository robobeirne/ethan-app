package app.aurora.silo

import app.aurora.silo.lounge.Ahead
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.57: the next episode's stream opens while the card counts, and none is ever left open. */
@OptIn(ExperimentalCoroutinesApi::class)
class AheadTest {
    @Test fun whatIsOpenedIsTakenOnce() = runTest {
        val closed = ArrayList<String>(); val a = Ahead<String, String>(backgroundScope) { closed += it }
        var asked = 0
        a.open("two") { asked++; "stream two" }; a.open("two") { asked++; "again" }
        assertEquals("one ask, however often the card draws", 1, asked)
        assertEquals("stream two", a.await(a.claim("two")!!))
        assertNull("taken is taken", a.claim("two")); a.drop(); runCurrent()
        assertEquals("the stream in use is not closed", emptyList<String>(), closed)
    }

    @Test fun anotherEpisodeOrAnotherChoiceGivesItBack() = runTest {
        val closed = ArrayList<String>(); val a = Ahead<Pair<String, String>, String>(backgroundScope) { closed += it }
        a.open("two" to "English") { "stream two" }
        assertNull(a.claim("two" to "French")); runCurrent()
        assertEquals(listOf("stream two"), closed)
        a.open("two" to "French") { "in French" }; a.open("three" to "French") { "three" }; runCurrent()
        assertEquals("a new opening closes the one before", listOf("stream two", "in French"), closed)
    }

    @Test fun aStreamStillOpeningIsClosedWhenItComes() = runTest {
        val closed = ArrayList<String>(); val a = Ahead<String, String>(backgroundScope) { closed += it }
        val server = CompletableDeferred<Unit>()
        a.open("two") { server.await(); "stream two" }
        a.drop(); runCurrent(); assertEquals("nothing to close yet", emptyList<String>(), closed)
        server.complete(Unit); runCurrent(); assertEquals(listOf("stream two"), closed)
    }

    @Test fun whoLeavesDuringTheWaitLeavesNothingOpen() = runTest {
        val closed = ArrayList<String>(); val a = Ahead<String, String>(backgroundScope) { closed += it }
        val server = CompletableDeferred<Unit>()
        a.open("two") { server.await(); "stream two" }
        val coming = a.claim("two")!!
        val page = launch { a.await(coming) }; runCurrent(); page.cancelAndJoin()
        server.complete(Unit); runCurrent(); assertEquals(listOf("stream two"), closed)
    }

    @Test fun theOneWhoTakesItWaitsForIt() = runTest {
        val a = Ahead<String, String>(backgroundScope) { }
        val server = CompletableDeferred<Unit>()
        a.open("two") { server.await(); "stream two" }
        val page = async { a.await(a.claim("two")!!) }; runCurrent(); assertFalse(page.isCompleted)
        server.complete(Unit); assertEquals("stream two", page.await())
    }

    @Test fun aRefusalIsSilent() = runTest {
        val closed = ArrayList<String>(); val a = Ahead<String, String>(backgroundScope) { closed += it }
        a.open("two") { error("the account plays as much as it may") }
        assertNull("the usual opening takes over", a.await(a.claim("two")!!))
        assertEquals(emptyList<String>(), closed)
    }

    @Test fun onlyWithFilmInHandAndFromTheBeginning() {
        assertTrue(Ahead.calm(12_000, 40_000)); assertFalse(Ahead.calm(4_000, 40_000))
        assertTrue("all that is left is here", Ahead.calm(4_000, 5_000)); assertTrue(Ahead.calm(0, 1_000))
        assertTrue(Ahead.fresh(0.0)); assertFalse("closed unwatched it would lose its place", Ahead.fresh(340.0))
    }
}
