package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.touch.clearTheTable
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread

/** Signing in with a code, against a server of the test's own over a real socket. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class OwnServerTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
    private val seen = Collections.synchronizedList(ArrayList<String>())
    @Volatile private var approved = false
    private val at get() = "http://127.0.0.1:${socket.localPort}"

    private fun answer(path: String): Pair<Int, String> = when {
        path.endsWith("/auth/device/start") -> 200 to """{"device_code":"d1","user_code":"KTRM4827","verification_uri":"https://silo.example.com/link","verification_uri_complete":"https://silo.example.com/link?code=KTRM4827","expires_in":900,"interval":2}"""
        path.endsWith("/auth/device/poll") -> 200 to if (approved) """{"status":"approved","tokens":{"access_token":"AT","refresh_token":"RT"}}""" else """{"status":"pending","opened":true,"poll_after":2}"""
        path.endsWith("/profiles") -> 200 to """{"items":[{"id":"p1","name":"Sam"},{"id":"p2","name":"Robin"}]}"""
        else -> 404 to """{"title":"not found","status":404}"""
    }

    @Before fun open() {
        clearTheTable()
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching {
                socket.accept().use { s ->
                    val r = s.getInputStream().bufferedReader(); val first = r.readLine() ?: return@use; var size = 0
                    while (true) { val l = r.readLine(); if (l.isNullOrEmpty()) break; if (l.startsWith("content-length", true)) size = l.substringAfter(':').trim().toInt() }
                    repeat(size) { r.read() }
                    val path = first.split(' ')[1].substringBefore('?'); seen += path
                    val (code, body) = answer(path); val b = body.toByteArray()
                    s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
                }
            }
        }
    }
    @After fun shut() { socket.close(); clearTheTable() }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    /** The app waits seconds between two questions, by its own clock. */
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntil(25_000) { Thread.sleep(20); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty() } }
    private fun tap(t: String) { rule.onAllNodes((hasText(t) or hasContentDescription(t)) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    @Test fun aCodeSignsInWithNoPasswordTyped() {
        val store = RuntimeEnvironment.getApplication().graph.store
        waitFor("Sign in from another device"); tap("Sign in from another device"); waitFor("address first.")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput(at); tap("Sign in from another device")
        waitFor("KTRM 4827"); waitFor("The code is open there."); rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/phone-ten-code.png")
        approved = true
        waitFor("Robin")
        assertEquals("AT", store.accessToken); assertEquals(at, store.server)
        assertTrue("$seen", seen.none { it.endsWith("/auth/login") || it.endsWith("/auth/device/cancel") })
    }
}
