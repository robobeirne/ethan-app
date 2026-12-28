package app.aurora.tv.player

import app.aurora.stream.FilmFirst
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** 0.57: a film which has run dry gets the whole line, and no picture is lost for it. */
class FilmFirstTest {
    private val server = MockWebServer()
    private val http = OkHttpClient()
    @Before fun up() { server.start(); repeat(4) { server.enqueue(MockResponse(body = "picture")) } }
    @After fun down() { FilmFirst.waiting = false; server.close() }
    private fun ask(c: OkHttpClient) = c.newCall(Request.Builder().url(server.url("/poster")).build())

    @Test fun picturesWaitWhileTheFilmWaits() {
        val pictures = FilmFirst.pictures(http)
        assertEquals("picture", ask(pictures).execute().use { it.body.string() }); assertEquals(1, server.requestCount)
        FilmFirst.waiting = true
        val done = CountDownLatch(1)
        thread { ask(pictures).execute().close(); done.countDown() }
        assertFalse("held", done.await(500, TimeUnit.MILLISECONDS)); assertEquals("and not even asked for", 1, server.requestCount)
        assertEquals("the film's own client goes on", "picture", ask(http).execute().use { it.body.string() })
        FilmFirst.waiting = false
        assertTrue("free at once", done.await(2, TimeUnit.SECONDS)); assertEquals(3, server.requestCount)
    }

    @Test fun aPictureNobodyWantsAnyMoreLetsGo() {
        FilmFirst.waiting = true
        val call = ask(FilmFirst.pictures(http)); val done = CountDownLatch(1)
        thread { runCatching { call.execute().close() }; done.countDown() }
        Thread.sleep(100); call.cancel()
        assertTrue(done.await(2, TimeUnit.SECONDS)); assertEquals(0, server.requestCount)
    }

    @Test fun picturesHaveTheirOwnPlacesInTheQueue() {
        val pictures = FilmFirst.pictures(http)
        assertNotSame(http.dispatcher, pictures.dispatcher); assertSame("the same connections", http.connectionPool, pictures.connectionPool)
    }
}
