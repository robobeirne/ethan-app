package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.silo.discover.Networks
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Networks, driven with the remote: the page of channels and streaming services, the grid a
 * tile opens, the row on Categories and the button on the Series tab.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class NetworksScreenTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    /** The networks of a well-stocked server, by the names TMDB files them under. */
    private val bigServer = mapOf(
        "Netflix" to 41, "Apple TV+" to 17, "Prime Video" to 14, "Disney+" to 12, "Hulu" to 8, "Paramount+" to 5, "Peacock" to 3,
        "BBC One" to 30, "BBC Two" to 12, "BBC iPlayer" to 4, "ITV1" to 11, "ITVX" to 2, "Channel 4" to 9, "E4" to 3, "Sky Atlantic" to 6, "Channel 5" to 2,
        "RTÉ One" to 3, "TG4" to 1, "Dave" to 2,
        "HBO" to 25, "Max" to 3, "NBC" to 9, "ABC" to 7, "CBS" to 6, "FOX" to 5, "AMC" to 8, "FX" to 10, "Showtime" to 4, "Starz" to 2, "The CW" to 2,
        "Comedy Central" to 3, "Adult Swim" to 2, "National Geographic" to 2, "PBS" to 1,
        "DR1" to 3, "SVT1" to 2, "NRK1" to 2, "tvN" to 2, "Canal+" to 1, "ZDF" to 1,
        "Northlight" to 3, "Halcyon" to 4, "Fjordline" to 1,
    )

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.networks.standIn = null; graph.networks.forget()
    }

    @After fun tearDown() { graph.networks.standIn = null; graph.networks.forget() }

    private fun show(route: Route) { rule.setContent { AuroraRoot(graph, route) }; settle() }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun back(after: Long = 2500) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    private fun keys(k: List<Key>, after: Long = 2500) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes()
    private fun focusedLabel(): String = focused().firstOrNull()?.config?.let { c ->
        c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
    }.orEmpty()

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun labelled(text: String) = rule.onAllNodes(hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    @Test fun theServersNetworksShowWithTheirCounts() {
        show(Route.Networks)
        assertTrue(has("NETWORKS"))
        assertTrue(has("3 in all"))
        assertTrue(has("More channels"))
        listOf("HALCYON", "NORTHLIGHT", "FJORDLINE").forEach { assertTrue("no $it tile", has(it)) }
        assertEquals("focus starts on the biggest network", "Halcyon, 4 series", focusedLabel())
        keys(listOf(Key.DirectionRight))
        assertEquals("Northlight, 3 series", focusedLabel())
        snap("134-networks-demo")
    }

    @Test fun aTileOpensThatNetworksSeries() {
        show(Route.Networks)
        keys(listOf(Key.Enter), after = 3500)
        assertTrue("the grid is named after the network", has("Halcyon"))
        listOf("Hollow Pines", "The Ninth Precinct", "Kitchen Brigade", "Fernhill").forEach { assertTrue("$it is missing from Halcyon", labelled(it) || has(it)) }
        assertFalse("a Northlight series is not on Halcyon", labelled("Lowtide") || has("Lowtide"))
        snap("135-network-series")
        back()
        assertEquals("Back lands on the tile that was opened", "Halcyon, 4 series", focusedLabel())
    }

    @Test fun aForeignChannelKeepsItsSeries() {
        // Ice Road is Norwegian. Its channel's grid holds it, though other grids keep to English.
        show(Route.Networks)
        keys(listOf(Key.DirectionRight, Key.DirectionRight))
        assertEquals("Fjordline, 1 series", focusedLabel())
        keys(listOf(Key.Enter), after = 3500)
        assertTrue("Ice Road shows on its own channel", labelled("Ice Road") || has("Ice Road"))
        back()
        assertEquals("Fjordline, 1 series", focusedLabel())
    }

    @Test fun aBigServerSitsOnShelves() {
        graph.networks.standIn = Networks.group(bigServer.keys, bigServer)
        show(Route.Networks)
        assertTrue(has("Streaming services"))
        assertTrue(has("British and Irish channels"))
        assertEquals("Netflix, 41 series", focusedLabel())
        listOf("NETFLIX", "APPLE TV", "PRIME VIDEO", "BBC", "ITV", "CHANNEL 4").forEach { assertTrue("no $it tile", has(it)) }
        assertTrue("BBC One, Two and iPlayer are one tile", has("46 series"))
        snap("136-networks-shelves")
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertEquals("two rows down is the first British and Irish channel", "BBC, 46 series", focusedLabel())
        keys(listOf(Key.DirectionDown, Key.DirectionDown))
        assertEquals("HBO, 28 series", focusedLabel())
        assertTrue(has("American channels"))
        snap("137-networks-american")
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        assertTrue("the page ends with the channels it has no shelf for: ${focusedLabel()}", has("More channels"))
        snap("138-networks-world")
    }

    @Test fun categoriesLeadSeriesWithTheNetworkRow() {
        graph.networks.standIn = Networks.group(bigServer.keys, bigServer)
        show(Route.Main(Tab.Browse))
        assertFalse("films keep their studios row", has("Channels and streaming services"))
        keys(listOf(Key.DirectionRight, Key.Enter, Key.DirectionDown, Key.DirectionDown))
        assertTrue(has("Channels and streaming services"))
        assertEquals("the row starts with the biggest network", "BBC, 46 series", focusedLabel())
        snap("139-categories-networks")
        keys(List(18) { Key.DirectionRight })
        assertTrue("the row ends with a way to all of them: ${focusedLabel()}", focusedLabel().startsWith("All ") && focusedLabel().endsWith("networks"))
        keys(listOf(Key.Enter), after = 3500)
        assertTrue("the last tile opens the Networks page", has("NETWORKS") && has("Streaming services"))
    }

    @Test fun theRowSitsBetweenLibrariesAndTheRowsBelow() {
        show(Route.Main(Tab.Browse))
        keys(listOf(Key.DirectionRight, Key.Enter, Key.DirectionDown, Key.DirectionDown))
        assertEquals("Halcyon, 4 series", focusedLabel())
        keys(listOf(Key.DirectionDown))
        assertTrue("Down from the row keeps focus on the page: '${focusedLabel()}'", focusedLabel().isNotEmpty() && !focusedLabel().contains("series,"))
        keys(listOf(Key.DirectionUp))
        assertEquals("Up comes back to the row", "Halcyon, 4 series", focusedLabel())
    }

    @Test fun theSeriesTabHasANetworksButton() {
        show(Route.Main(Tab.Series))
        assertTrue(has("Networks"))
    }

    @Test fun theFilmsTabHasNone() {
        show(Route.Main(Tab.Films))
        assertFalse("films have studios, not networks", has("Networks"))
    }
}
