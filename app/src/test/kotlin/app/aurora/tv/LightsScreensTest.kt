package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.performScrollToNode
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.silo.lights.LightsSetup
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.TvLights
import app.aurora.tv.ui.screens.LightsAsk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

private val D = Key.DirectionDown
private val OK = Key.Enter

/** House lights (0.58): off until set up, and then a film tells the lamps what it does. No real lamp is asked here. */
@OptIn(ExperimentalTestApi::class)
class LightsScreensTest : UseBase() {
    private val seen = CopyOnWriteArrayList<Triple<String, String, String>>()
    private var pressed = false

    private val house = object : SiloTransport {
        override suspend fun send(request: SiloRequest): SiloResponse {
            seen += Triple(request.method, request.url, request.body?.decodeToString().orEmpty())
            val path = request.url.substringAfter("://").substringAfter('/', "")
            val body = when {
                request.url.startsWith("https://discovery.meethue.com") -> """[{"id":"x","internalipaddress":"192.168.1.20"}]"""
                path == "api" -> if (pressed) """[{"success":{"username":"house-key"}}]""" else """[{"error":{"type":101,"description":"link button not pressed"}}]"""
                path.endsWith("/groups") -> """{"1":{"name":"Lounge","type":"Room"},"2":{"name":"Kitchen","type":"Room"}}"""
                path.endsWith("/action") -> """[{"success":{}}]"""
                "/groups/" in path -> """{"state":{"any_on":true},"action":{"on":true,"bri":200}}"""
                else -> "{}"
            }
            return object : SiloResponse {
                override val code = 200
                override fun header(name: String): String? = null
                override fun string() = body
                override fun read(buffer: ByteArray) = -1
                override fun close() {}
            }
        }
    }

    @Before fun clean() { graph.settings.lights = ""; TvLights.transport = house; LightsAsk.open = null; seen.clear() }
    @After fun tidy() { graph.settings.lights = ""; TvLights.transport = null; LightsAsk.open = null }

    private fun events() = seen.filter { "/api/webhook/" in it.second }.map { Regex("\"event\":\"(\\w+)\"").find(it.third)!!.groupValues[1] }
    private fun waitFor(n: Int) { var i = 0; while (seen.size < n && i++ < 40) settle(100) }

    /** One page alone, as it stands inside its dialog, with a remote and no finger. */
    private fun page(content: @androidx.compose.runtime.Composable () -> Unit) = rule.setContent {
        androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph, app.aurora.tv.ui.nav.LocalNav provides app.aurora.tv.ui.nav.Navigator(Route.Main())) {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.LaunchedEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
            content()
        }
    }

    /** Into a film by way of a page, so that Back leaves it again. */
    private fun watchFilm() {
        app.aurora.tv.ui.player.MomentBook.save(graph.settings, app.aurora.silo.Item("m0", type = "movie", title = "Ninefold"), 600.0)
        show(Route.Moments)
        keys(listOf(OK), 3500)
        assertEquals(listOf("Player"), panes())
    }

    @Test fun everythingIsOffUntilItIsSetUp() {
        show(Route.SettingsPage("lights"))
        assertTrue("${all()}", has("House lights") && has("Home Assistant") && has("Philips Hue") && has("Send the title"))
        assertTrue("${all()}", has("Not set") && has("Off"))
        assertFalse(TvLights.setup(graph).any)
        assertFalse("the lamps are the room's, not one profile's: ${all()}", has("For Alex"))
        snap("058-lights-page")
    }

    @Test fun withNothingSetUpAFilmSendsNothing() {
        watchFilm()
        keys(listOf(Key.MediaPlayPause), 900)
        backOutOfPlayer()
        assertTrue("nothing left this television: $seen", seen.isEmpty())
    }

    @Test fun aFilmTellsHomeAssistantWhatItDoesAndKeepsItsNameToItself() {
        graph.settings.lights = LightsSetup(ha = true, haAddress = "http://homeassistant.local:8123", haHook = "film-night").encode()
        watchFilm()
        waitFor(1)
        keys(listOf(Key.MediaPlayPause), 900); waitFor(2)
        keys(listOf(Key.MediaPlayPause), 900); waitFor(3)
        backOutOfPlayer(); waitFor(4)
        assertEquals(listOf("play", "pause", "resume", "stop"), events())
        assertEquals(setOf("http://homeassistant.local:8123/api/webhook/film-night"), seen.map { it.second }.toSet())
        assertTrue("no title unless asked for: $seen", seen.all { "\"title\":\"\"" in it.third && "\"kind\":\"film\"" in it.third })
    }

    @Test fun theTitleGoesAlongWhenAskedFor() {
        graph.settings.lights = LightsSetup(ha = true, haAddress = "http://homeassistant.local:8123", haHook = "film-night", sendTitle = true).encode()
        play("m0", 600.0)
        waitFor(1)
        assertTrue("$seen", seen.isNotEmpty() && "\"title\":\"Ninefold\"" in seen[0].third)
    }

    @Test fun aBridgeIsPairedWithItsButtonAndARoomChosen() {
        graph.settings.lights = LightsSetup(hueBridge = "192.168.1.20").encode()
        var closed = 0
        page { app.aurora.tv.ui.screens.HueSetup(graph) { closed++ } }
        settle(1500)
        assertTrue("${all()}", has("Press the round button on your Hue bridge"))
        assertEquals("Pair", focusedLabel())
        snap("058-lights-hue-pair")
        keys(listOf(OK), 1500)
        assertTrue("${all()}", has("The button was not pressed yet"))
        assertEquals("POST http://192.168.1.20/api", seen.last().let { "${it.first} ${it.second}" })
        pressed = true
        keys(listOf(OK), 2000)
        assertTrue("the rooms of the bridge: ${all()}", has("Choose the lamps") && has("All lights") && has("Kitchen") && has("Lounge"))
        assertEquals("house-key", TvLights.setup(graph).hueUser)
        assertEquals("on what is chosen now: every lamp", "All lights, chosen", focusedLabel())
        snap("058-lights-hue-rooms")
        keys(listOf(D, D), 500)
        assertEquals("Lounge", focusedLabel())
        keys(listOf(OK), 900)
        assertEquals("1", TvLights.setup(graph).hueGroup)
        assertEquals("Lounge", TvLights.setup(graph).hueGroupName)
        assertTrue(TvLights.setup(graph).hueReady)
        click("Done", 600)
        assertEquals(1, closed)
    }

    @Test fun thePageShowsWhatIsSetUp() {
        graph.settings.lights = LightsSetup(ha = true, haAddress = "http://homeassistant.local:8123", haHook = "film-night", hue = true, hueBridge = "192.168.1.20", hueUser = "house-key", hueGroup = "1", hueGroupName = "Lounge").encode()
        show(Route.SettingsPage("lights"))
        assertTrue("${all()}", has("http://homeassistant.local:8123") && has("Set"))
        assertFalse("the webhook's ID is not written on the screen: ${all()}", has("film-night"))
        assertFalse("nor the bridge's key", has("house-key"))
        scroller().performScrollToNode(androidx.compose.ui.test.hasText("Room", substring = true)); settle(600)
        assertTrue("${all()}", has("Lounge") && has("192.168.1.20"))
        snap("058-lights-page-set")
    }

    @Test fun findMyBridgeAsksOnlyWhenPressed() {
        page { app.aurora.tv.ui.screens.HueSetup(graph) { } }
        settle(1500)
        assertTrue("it says what leaves the house: ${all()}", has("discovery.meethue.com"))
        assertTrue("nothing asked yet: $seen", seen.isEmpty())
        assertEquals("Find my bridge", focusedLabel())
        snap("058-lights-hue-find")
        keys(listOf(OK), 2000)
        assertEquals("https://discovery.meethue.com", seen.first().second)
        assertEquals("192.168.1.20", TvLights.setup(graph).hueBridge)
        assertTrue("on to the button: ${all()}", has("Press the round button"))
        assertEquals("Pair", focusedLabel())
    }

    @Test fun aFilmDimsTheRoomAndPutsItBack() {
        graph.settings.lights = LightsSetup(hue = true, hueBridge = "192.168.1.20", hueUser = "house-key", hueGroup = "1", hueGroupName = "Lounge").encode()
        watchFilm()
        waitFor(2)
        backOutOfPlayer(); waitFor(3)
        assertEquals(listOf("GET http://192.168.1.20/api/house-key/groups/1", "PUT http://192.168.1.20/api/house-key/groups/1/action", "PUT http://192.168.1.20/api/house-key/groups/1/action"), seen.map { "${it.first} ${it.second}" })
        assertEquals("""{"on":false,"transitiontime":20}""", seen[1].third)
        assertEquals("as it was before the film", """{"on":true,"bri":200,"transitiontime":20}""", seen[2].third)
    }

    @Test fun anAddressIsTypedWithTheRemoteAndChecked() {
        var got: String? = "unset"
        page { app.aurora.tv.ui.components.TypeLinePage("Home Assistant address", listOf("The address you open Home Assistant at, on your home network."), start = "", hint = "http://homeassistant.local:8123",
            check = { t -> if (t.isEmpty() || app.aurora.silo.lights.LightRules.clean(t) != null) null else "This is not an address." }) { got = it } }
        settle(1200)
        assertEquals("on the letters", "a", focusedLabel())
        keys(listOf(OK, Key.DirectionRight, OK), 600)
        assertTrue("${all()}", has("ab"))
        snap("058-lights-address")
        click("Save", 900)
        assertEquals("http or not, a name alone is an address at home", "ab", got)
    }

    @Test fun houseLightsIsFoundInSettings() {
        val page = app.aurora.tv.ui.screens.SettingsPages.byId.getValue("lights")
        assertEquals("House lights", page.title)
        assertTrue("lights" in app.aurora.tv.ui.screens.SettingsPages.searched)
    }
}
