package app.aurora.tv

import app.aurora.tv.ui.player.OneStream
import app.aurora.silo.Item
import app.aurora.silo.lounge.LiveStats
import app.aurora.tv.ui.player.SeekQueue
import app.aurora.tv.ui.player.Stuck
import app.aurora.tv.ui.player.kindWord
import app.aurora.tv.ui.player.titleInFull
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

    /**
     * A film stood for two minutes with the server silent. The third try came 1.4 s after bytes had started
     * to arrive again and dropped the connection which carried them. A stream which delivers gets longer.
     */
    @Test fun aStreamWhichDeliversAgainIsNotOpenedAnew() {
        assertTrue("silent and stuck: open it again", Stuck.reopen(45_060, 2, msSinceLastByte = 88_042, choosingAPlace = false))
        assertFalse("bytes 1.4 s ago: leave it", Stuck.reopen(45_060, 2, msSinceLastByte = 1_370, choosingAPlace = false))
        assertTrue("bytes arrive and the picture still stands much longer: open it again", Stuck.reopen(45_000 + Stuck.FLOWING_GRACE_MS, 2, msSinceLastByte = 200, choosingAPlace = false))
        assertTrue("nothing ever arrived", Stuck.reopen(15_000, 0, msSinceLastByte = null, choosingAPlace = false))
        assertFalse("the viewer is picking a place on the time bar: the stream opens there, not here", Stuck.reopen(60_000, 0, msSinceLastByte = 60_000, choosingAPlace = true))
        assertFalse("no try is left", Stuck.reopen(600_000, 3, msSinceLastByte = 600_000, choosingAPlace = false))
    }

    /** The choice screen printed "1048 Mbps" for a link nobody had measured: 1024 times 1024 kbps is Android's stand-in. */
    @Test fun aLinkNobodyMeasuredIsNotQuoted() {
        assertEquals(null, LiveStats.measuredLink(1_048_576))
        assertEquals(null, LiveStats.measuredLink(0))
        assertEquals(null, LiveStats.measuredLink(null))
        assertEquals(702_000, LiveStats.measuredLink(702_000))
        val said = LiveStats.stallCause(msSinceLastByte = 60_000, flowingKbps = 0, needKbps = 20_992, linkKbps = LiveStats.measuredLink(1_048_576))
        assertFalse(said, said.contains("Mbps"))
        assertTrue(said, said.startsWith("Your server has sent nothing for 60 s."))
    }

    /** "Episode 7 has stopped" named nothing, and the card after an episode read "Play next film". */
    @Test fun anEpisodeIsNamedWithItsSeriesAndCalledAnEpisode() {
        val episode = Item("e7", type = "episode", title = "The Long Table", seriesId = "s1", seriesTitle = "Lowtide", seasonNumber = 2, episodeNumber = 7)
        assertEquals("Lowtide · S2:E7 · The Long Table", titleInFull(episode))
        assertEquals("a film keeps its own name", "Harbour Lights", titleInFull(Item("m1", type = "movie", title = "Harbour Lights")))
        assertEquals("an episode with no series named keeps its own name", "The Long Table", titleInFull(episode.copy(seriesTitle = null)))
        assertEquals("episode", kindWord(episode))
        assertEquals("a list which leaves the type out: the series tells", "episode", kindWord(Item("e8", title = "Next", seriesId = "s1")))
        assertEquals("episode", kindWord(Item("e8", title = "Next", episodeNumber = 8)))
        assertEquals("film", kindWord(Item("m1", type = "movie", title = "Harbour Lights")))
    }
}
