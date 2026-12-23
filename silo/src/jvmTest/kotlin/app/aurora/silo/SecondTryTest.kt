package app.aurora.silo

import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ConnectException
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.Collections
import javax.net.SocketFactory

/** One connection that fails on its way out, as on a phone between two masts: the page still opens. */
class SecondTryTest {
    private val server = MockWebServer()
    private val seen: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val store = InMemorySessionStore("aurora-test")

    /** How many of the next connections fail, and how many were asked for. */
    @Volatile private var bad = 0
    @Volatile private var tried = 0
    private val http = OkHttpClient.Builder().socketFactory(object : SocketFactory() {
        override fun createSocket(): Socket = object : Socket() {
            override fun connect(endpoint: SocketAddress?, timeout: Int) {
                tried++
                if (bad > 0) { bad--; throw ConnectException("no way through") }
                super.connect(endpoint, timeout)
            }
        }
        override fun createSocket(host: String?, port: Int) = throw UnsupportedOperationException()
        override fun createSocket(host: String?, port: Int, local: InetAddress?, localPort: Int) = throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int) = throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int, local: InetAddress?, localPort: Int) = throw UnsupportedOperationException()
    }).build()
    private val client = SiloClient(store, ClientInfo("Phone", platform = "android", version = "test"), http)

    @Before fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += "${request.method} ${request.url.encodedPath}"
                return MockResponse.Builder().addHeader("Content-Type", "application/json").body("""{"items":[],"sections":[]}""").build()
            }
        }
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        store.server = "http://127.0.0.1:${server.port}"
        store.accessToken = "AT1"; store.refreshToken = "RT1"
    }
    @After fun down() = server.close()

    @Test fun oneLostConnectionDoesNotCostThePage() = runBlocking {
        bad = 1
        client.home()
        assertEquals(1, seen.count { it.startsWith("GET") })
    }

    @Test fun aServerThatStaysAwayIsSaidToBeAway() = runBlocking {
        bad = 99
        val e = runCatching { client.home() }.exceptionOrNull()
        assertTrue("$e", e is SiloException && e.isOffline)
        assertEquals("a second try and no third", 2, tried)
    }

    @Test fun aCallThatChangesSomethingIsNotSentAgain() = runBlocking {
        bad = 1
        assertTrue(runCatching { client.clearProgress("m1") }.isFailure)
        assertEquals(1, tried)
        assertTrue(seen.isEmpty())
    }
}
