package app.aurora.tv.player

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import androidx.media3.exoplayer.upstream.DefaultAllocator
import app.aurora.stream.ChunkedSource
import app.aurora.stream.FilmLoad
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 0.52: what both Android players do with a stream: small reads out of memory, and how long a stopped film waits. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FilmStreamTest {
    private val film = ByteArray(200_000) { (it * 31).toByte() }

    /** Counts what reaches the network, and hands out at most [most] bytes a time, as a network does. */
    private inner class Net(private val most: Int = Int.MAX_VALUE, private val inner: ByteArrayDataSource = ByteArrayDataSource(film)) : DataSource by inner {
        var reads = 0
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int { reads++; return inner.read(buffer, offset, minOf(length, most)) }
    }
    private fun spec(at: Long = 0) = DataSpec.Builder().setUri("https://films.test/one").setPosition(at).build()
    private fun DataSource.all(step: (Int) -> Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(100_000); var i = 0
        while (true) { val n = read(b, 0, step(i++)); if (n == C.RESULT_END_OF_INPUT) break; out.write(b, 0, n) }
        return out.toByteArray()
    }

    @Test fun byteByByteReadsReachTheNetworkInChunks() {
        val net = Net(); val s = ChunkedSource(net); s.open(spec())
        assertArrayEquals(film, s.all { 1 })
        assertTrue("${net.reads} reads for ${film.size} bytes", net.reads <= film.size / ChunkedSource.CHUNK + 2)
    }

    @Test fun mixedReadsKeepEveryByteInItsPlace() {
        val s = ChunkedSource(Net(most = 5_000)); s.open(spec())
        assertArrayEquals(film, s.all { listOf(1, 8, 70_000, 3, 32_768, 4_000)[it % 6] })
    }

    @Test fun openedAgainElsewhereNothingOldIsLeft() {
        val s = ChunkedSource(Net()); s.open(spec()); s.read(ByteArray(10), 0, 10); s.close()
        s.open(spec(150_000)); val b = ByteArray(4); s.read(b, 0, 4)
        assertArrayEquals(film.copyOfRange(150_000, 150_004), b)
    }

    @Test fun whatTheNetworkHasIsHandedOnAtOnce() {
        val net = Net(most = 700); val s = ChunkedSource(net); s.open(spec())
        assertEquals("no wait for a full chunk", 700, s.read(ByteArray(20_000), 0, 20_000)); assertEquals(1, net.reads)
    }

    private var link: Int? = 60_000
    private var room = true
    private val id = PlayerId.UNSET
    private val timeline = SinglePeriodTimeline(3_600_000_000L, true, false, false, null, MediaItem.fromUri("https://films.test/one"))
    private fun load(need: Int?) = FilmLoad(DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE), 100_000_000, 15_000, { room }, { 24_000 }, { need }, { link }).also { it.onPrepared(id) }
    private fun at(aheadMs: Long, again: Boolean, stop: Long = C.TIME_UNSET, speed: Float = 1f) =
        LoadControl.Parameters(id, timeline, MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0)), 0, aheadMs * 1000, speed, true, again, C.TIME_UNSET, stop)

    @Test fun aStartNeedsOneSecondOnAnyLine() {
        val l = load(80_000)
        assertFalse(l.shouldStartPlayback(at(900, again = false))); assertTrue(l.shouldStartPlayback(at(1_000, again = false)))
    }

    @Test fun aStoppedFilmWaitsForFiveSecondsOnAThinLine() {
        val thin = load(55_000)
        assertFalse(thin.shouldStartPlayback(at(4_000, true, stop = 1_000))); assertTrue(thin.shouldStartPlayback(at(5_000, true, stop = 1_000)))
        val fast = load(25_000)
        assertTrue(fast.shouldStartPlayback(at(2_000, true, stop = 1_000)))
        assertFalse("it stopped again a minute later", fast.shouldStartPlayback(at(2_000, true, stop = 61_000)))
        assertTrue("an hour later is another story", fast.shouldStartPlayback(at(2_000, true, stop = 3_661_000)))
    }

    @Test fun aFullMemoryNeverKeepsAFilmStanding() {
        room = false
        assertTrue(load(55_000).shouldStartPlayback(at(2_500, true, stop = 1_000)))
        assertFalse(load(55_000).shouldContinueLoading(at(2_500, true)))
    }

    @Test fun itReadsAheadToTheWindowAndNoFurther() {
        val l = load(25_000)
        assertTrue(l.shouldContinueLoading(at(23_000, false))); assertFalse(l.shouldContinueLoading(at(24_000, false)))
        assertEquals(15_000_000L, l.getBackBufferDurationUs(id))
    }
}
