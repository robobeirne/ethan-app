package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.tv.ui.nav.Route
import com.github.takahirom.roborazzi.captureRoboImage
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The sign-in screens as a new viewer sees them, for the setup guide sent to
 * family and friends. Images land in app/build/outputs/roborazzi/guide-*.png.
 * Set GUIDE_SERVER to show a real address; the code is a sample.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class GuideScreensTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var graph: Graph
    private val shown = System.getenv("GUIDE_SERVER") ?: "silo.example.com"
    private val server = MockWebServer()

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/api/v2/auth/device/start" -> json(
                    """{"device_code":"dc","user_code":"48217730","verification_uri":"https://$shown/activate",
                    "verification_uri_complete":"https://$shown/activate?code=48217730","expires_in":900,"interval":30,
                    "client_purpose":"device_login","device_name":"Fire TV","device_platform":"firetv","expires_at":"t","match_code":"m","temporary":false}""", 201)
                "/api/v2/auth/device/poll" -> json("""{"status":"pending","opened":false,"poll_after":30,"profile_id":"","profile_token":"","temporary":false}""")
                else -> json("""{"title":"Not found","status":404}""", 404)
            }
        }
        server.start()
    }

    @After fun tearDown() = server.close()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private fun show(route: Route) { rule.setContent { AuroraRoot(graph, route) }; settle() }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    private fun node(label: String) = rule.onNodeWithContentDescription(label, useUnmergedTree = false)
    private fun light(label: String) { node(label).performSemanticsAction(SemanticsActions.RequestFocus); settle(800) }
    private fun type(text: String) = text.forEach { node(it.toString()).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    /** The address as a new viewer types it: the page before, the letters, the hyphen on the second page of keys, and the end. */
    @Test fun address() {
        graph.enterDemo(false)
        graph.store.server = null
        show(Route.Connect)
        snap("guide-1-connect")
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        settle(2000)
        snap("guide-1-empty")
        val parts = shown.split("-", limit = 2)
        type(parts[0]); light(parts[0].last().toString())
        snap("guide-1-first")
        if (parts.size == 2) {
            light("#+="); snap("guide-1-symbols")
            node("#+=").performSemanticsAction(SemanticsActions.OnClick); settle(500)
            type("-"); light("-"); snap("guide-1-hyphen")
            light("abc"); snap("guide-1-letters")
            node("abc").performSemanticsAction(SemanticsActions.OnClick); settle(500)
            type(parts[1])
        }
        light("Connect")
        snap("guide-1-address")
    }

    @Test fun code() {
        graph.enterDemo(false)
        show(Route.SignIn(server.url("/").toString().trimEnd('/'), "Silo"))
        settle(3000)
        snap("guide-2-code")
    }

    @Test fun profiles() {
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = null
        show(Route.Profiles)
        snap("guide-3-profiles")
    }

    @Test fun home() {
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        show(Route.Main())
        snap("guide-4-home")
    }
}
