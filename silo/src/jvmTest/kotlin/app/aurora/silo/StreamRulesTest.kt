package app.aurora.silo

import app.aurora.silo.lounge.BufferBudget
import app.aurora.silo.lounge.DeadLine
import app.aurora.silo.lounge.Resume
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.util.Collections
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** 0.52: how a stream is held, resumed and read again, and what a title page reads ahead for the player. */
class StreamRulesTest {
    private val cube = 512L * 1024 * 1024
    private val stick = 192L * 1024 * 1024

    @Test fun aShortJumpBackIsHeldUnlessTheFilmIsTooHeavy() {
        assertEquals(15_000, BufferBudget.behindMs(cube, 25_000))
        assertTrue("38 Mbps still covers ten seconds", BufferBudget.behindMs(cube, 38_000) >= 11_000)
        assertEquals("a film of 80 Mbps keeps its memory for what comes", 0, BufferBudget.behindMs(cube, 80_200))
        assertEquals("nothing is promised for a stream of unknown weight", 0, BufferBudget.behindMs(cube, null))
    }

    @Test fun whatIsHeldAheadAndBehindFitsUnderTheCap() {
        for (heap in listOf(stick, 256L * 1024 * 1024, cube)) for (kbps in listOf(4_000, 12_000, 25_000, 38_000, 80_000)) {
            val behind = BufferBudget.behindMs(heap, kbps)
            if (behind == 0) continue
            val ms = behind.toLong() + BufferBudget.windowMs(BufferBudget.bytes(heap, kbps, behind), kbps)
            assertTrue("$kbps kbps in ${heap shr 20} MB", ms * kbps / 8 <= BufferBudget.cap(heap))
        }
    }

    /** Amazon asks for under 400 MB, and the app read 310 MB at its fullest with 137 MB of film. */
    @Test fun aRoomyDeviceHoldsMoreFilmAndAStickNoMoreThanBefore() {
        for (kbps in listOf(4_000, 12_000, 25_000, 38_000, 55_000, 80_000)) {
            val behind = BufferBudget.behindMs(cube, kbps)
            val held = BufferBudget.bytes(cube, kbps, behind) + behind.toLong() * kbps / 8
            assertTrue("$kbps kbps: ${held shr 20} MB in all", held <= BufferBudget.MOST)
        }
        val heavy = BufferBudget.windowMs(BufferBudget.bytes(cube, 80_000, 0), 80_000)
        assertTrue("80 Mbps held 13 s before: $heavy", heavy in 17_000..20_000)
        val light = BufferBudget.windowMs(BufferBudget.bytes(cube, 8_000, BufferBudget.behindMs(cube, 8_000)), 8_000)
        assertEquals("a light film rides out two minutes", 120_000, light)
        assertEquals((stick / 3).toInt(), BufferBudget.bytes(stick, 25_000, 0))
    }

    @Test fun aPlayerForManyFilmsHoldsBehindOnlyWithMemoryToSpare() {
        assertEquals(0, BufferBudget.behindMs(256L * 1024 * 1024))
        assertEquals(11_000, BufferBudget.behindMs(cube))
        for (mb in listOf(192, 256, 384, 480, 512, 1024)) {
            val heap = mb * 1024L * 1024
            // Two seconds more behind, as it is kept from the last whole picture on.
            val behind = BufferBudget.behindMs(heap).let { if (it == 0) 0L else (it + 2_000L) * BufferBudget.HEAVIEST_KBPS / 8 }
            assertTrue("$mb MB: what lies behind never takes the memory the film needs ahead", behind + 3_000L * BufferBudget.HEAVIEST_KBPS / 8 <= BufferBudget.cap(heap))
        }
    }

    @Test fun aThinLineWaitsForFiveSecondsAndAFastOneForTwo() {
        assertEquals(2_000L, Resume.needMs(25_000, 60_000, null))
        assertEquals("75 Mbps for a film of 60", 5_000L, Resume.needMs(60_000, 75_000, null))
        assertEquals("exactly 30% to spare is enough", 2_000L, Resume.needMs(60_000, 78_000, null))
        assertEquals("a second stop within two minutes", 5_000L, Resume.needMs(25_000, 60_000, 90_000))
        assertEquals("a stop long after the last", 2_000L, Resume.needMs(25_000, 60_000, 600_000))
        assertEquals("no figures, no longer wait", 2_000L, Resume.needMs(null, null, null))
    }

    @Test fun aDeadConnectionIsReplacedAfterSixSeconds() {
        fun due(stuck: Long = 6_000, tries: Int = 0, silent: Long? = 6_000, own: Boolean = true, jump: Long? = null, choosing: Boolean = false) = DeadLine.due(stuck, tries, silent, own, jump, choosing)
        assertTrue(due())
        assertFalse("bytes still come", due(silent = 400))
        assertFalse("not yet", due(stuck = 5_000))
        assertFalse("the server makes this stream and may be at work", due(own = false))
        assertFalse("tried once already: the longer waits take over", due(tries = 1))
        assertFalse("a jump a moment ago", due(jump = 8_000))
        assertTrue("a jump long ago", due(jump = 60_000))
        assertFalse("the viewer is choosing a place", due(choosing = true))
        assertFalse("nothing ever arrived: that is the start's own wait", due(silent = null))
    }

    @Test fun twoConnectionsSayWhereTheLimitIs() {
        assertEquals("Two connections at once: 118 Mbps. One connection is the limit here.", togetherText(62_000, 118_000))
        assertEquals("Two connections at once: 66 Mbps. The line itself is the limit.", togetherText(62_000, 66_000))
    }

    // ---- Read ahead ----

    @Test fun oneReadingServesOneStartAndNoOlderOne() {
        val clock = TestTimeSource(); val a = WatchAhead(clock); val film = Item("m1", type = "movie", title = "One")
        a.keep("m1", "p1", film, a.changes)
        assertNull("another title", a.take("m2", "p1")); assertNull("another profile", a.take("m1", "p2"))
        assertNotNull(a.take("m1", "p1")); assertNull("used once", a.take("m1", "p1"))
        a.keep("m1", "p1", film, a.changes); clock += 61.seconds
        assertNull("over a minute old", a.take("m1", "p1"))
        val asked = a.changes; a.drop(); a.keep("m1", "p1", film, asked)
        assertNull("asked for before a change, answered after it", a.take("m1", "p1"))
    }

    private val server = MockWebServer()
    private val seen: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val store = InMemorySessionStore("aurora-test")
    private val client = SiloClient(store, ClientInfo("Living room", version = "test"))
    @Volatile private var probes = 0
    @Volatile private var refuseSecond = false

    @Before fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                seen += "${request.method} $path"
                if (path.endsWith("bandwidth-probe")) {
                    val n = synchronized(this) { ++probes }
                    if (refuseSecond && n == 2) return MockResponse.Builder().code(429).build()
                    return MockResponse.Builder().body(okio.Buffer().write(ByteArray(300_000))).build()
                }
                return MockResponse.Builder().addHeader("Content-Type", "application/json").body("""{"content_id":"m1","id":"m1","type":"movie","title":"One"}""").build()
            }
        }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        store.server = "http://127.0.0.1:${server.port}"; store.accessToken = "AT1"; store.refreshToken = "RT1"
    }
    @After fun down() = server.close()
    private fun asks() = seen.count { it.startsWith("GET") && "/watch/" in it }

    @Test fun playUsesWhatTheTitlePageRead() = runBlocking {
        client.watchAhead("m1"); client.watchAhead("m1")
        assertEquals("a fresh reading is not made twice", 1, asks())
        client.watch("m1"); assertEquals("Play asks for nothing", 1, asks())
        client.watch("m1"); assertEquals("Try again asks", 2, asks())
    }

    @Test fun aChangeInBetweenMakesPlayAskAgain() = runBlocking {
        client.watchAhead("m1")
        client.setWatched("m1", true)
        client.watch("m1")
        assertEquals("marked as watched: the old place no longer counts", 2, asks())
    }

    @Test fun twoTestsRunTogetherOrGiveNoFigure() = runBlocking {
        fun apart() = OkHttpTransport(OkHttpClient.Builder().connectionPool(ConnectionPool()).build())
        assertNotNull(client.measureTogether(apart(), size = 300_000, maxMs = 1_000)); assertEquals(2, probes)
        probes = 0; refuseSecond = true
        assertNull("the server would not run both", client.measureTogether(apart(), size = 300_000, maxMs = 1_000))
    }
}
