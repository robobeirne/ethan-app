package app.aurora.tv

import app.aurora.tv.ui.player.OneStream
import app.aurora.tv.ui.player.SeekQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** Faults a Fire TV Cube reported on 0.40.0, each held here by the rule that answers it. */
class CubeReport40Test {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Quick jumps on a film the server makes ended in "Your account is already playing as many videos at
     * once as it's allowed to" on four films of five. Each jump closed one stream in the background and
     * opened the next at once, so Silo counted several streams from one television. The count of streams
     * open from this app, as Silo would see it, never passes one now.
     */
    @Test fun quickJumpsNeverHoldTwoStreams() = runBlocking {
        val streams = OneStream(scope)
        val log = Collections.synchronizedList(mutableListOf<String>())
        var open = 0; var most = 0
        fun opened(n: Int) = synchronized(log) { open++; most = maxOf(most, open); log += "open $n" }
        fun closed(n: Int) = synchronized(log) { open--; log += "close $n" }
        // A stream is playing. Five jumps follow, each closing the stream before it, as the player does.
        opened(0)
        var last = 0
        withTimeout(20_000) {
            for (n in 1..5) {
                val was = last
                streams.close { delay(120); closed(was) }   // Silo takes a moment to let a stream go
                streams.open { delay(40); opened(n) }      // and a moment to open the next
                last = n
            }
        }
        assertEquals("one stream at a time, as Silo counts them", 1, most)
        assertEquals(listOf("open 0", "close 0", "open 1", "close 1", "open 2", "close 2", "open 3", "close 3", "open 4", "close 4", "open 5"), log.toList())
    }

    /** A press which moves the jump on while a stream opens: the opening left behind opens nothing, and the one in flight ends before the next begins. */
    @Test fun aJumpLeftBehindOpensNothing() = runBlocking {
        val streams = OneStream(scope)
        val log = Collections.synchronizedList(mutableListOf<String>())
        val firstMayEnd = CompletableDeferred<Unit>()
        val first = scope.launch { streams.open { log += "first begins"; firstMayEnd.await(); log += "first ends" } }
        while ("first begins" !in log) delay(5)
        val second = scope.launch { streams.open { log += "second opens" } }
        val third = scope.async { streams.open { log += "third opens"; 3 } }
        delay(60)
        assertEquals("the openings behind wait their turn", listOf("first begins"), log.toList())
        second.cancelAndJoin()
        firstMayEnd.complete(Unit)
        assertEquals(3, withTimeout(5_000) { third.await() })
        first.join()
        assertEquals(listOf("first begins", "first ends", "third opens"), log.toList())
        assertFalse("second opens" in log)
    }

    /** A close which hangs, on a server that has stopped answering, holds the next opening a few seconds and no longer. */
    @Test fun aCloseThatHangsDoesNotHoldTheNextStreamForLong() = runBlocking {
        val streams = OneStream(scope)
        streams.close { delay(60_000) }
        val began = System.nanoTime()
        withTimeout(OneStream.MAX_WAIT_MS + 3_000) { streams.open { } }
        val waited = (System.nanoTime() - began) / 1_000_000
        assertTrue("waited $waited ms", waited >= OneStream.MAX_WAIT_MS - 200 && waited < OneStream.MAX_WAIT_MS + 2_500)
        assertTrue("a press is never held longer than a viewer would wait for a jump", OneStream.MAX_WAIT_MS <= 5_000L)
    }

    /**
     * Twenty presses a second apart counted as three to seven: each press landed after the 0.6 s the app
     * waited and opened a stream of its own. The wait now matches the time bar's own, so a steady run of
     * presses is one jump, and every press in it counts.
     */
    @Test fun aSteadyRunOfPressesIsOneJump() {
        assertTrue("presses a second apart fall inside the wait", SeekQueue.SETTLE_MS > 1_000L)
        var heading = 4_095.0
        repeat(19) { heading = SeekQueue.add(heading, 30.0, 7_200.0) }
        assertEquals("twenty presses of thirty seconds are ten minutes", 4_095.0 + 19 * 30.0, heading, 0.0)
    }
}
