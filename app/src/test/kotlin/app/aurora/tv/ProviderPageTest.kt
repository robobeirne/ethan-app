package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Profile
import app.aurora.silo.discover.BrandArt
import app.aurora.silo.discover.Networks
import app.aurora.silo.discover.Studios
import app.aurora.tv.ui.nav.Route
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class ProviderPageTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph
    private val films = listOf("Harbour Pictures", "Lantern Films", "Greyhound")
    private val all = listOf(
        app.aurora.silo.discover.Provider("Netflix", 0xFFB20710, listOf("Halcyon", "Northlight"), films, 9),
        app.aurora.silo.discover.Provider("Disney+", 0xFF113CCF, listOf("Northlight", "Fjordline"), films, 5),
        app.aurora.silo.discover.Provider("HBO", 0xFF3A1B6B, listOf("Halcyon"), films, 5),
        app.aurora.silo.discover.Provider("Apple TV", 0xFF3A3A3C, listOf("Halcyon"), films, 5),
        app.aurora.silo.discover.Provider("Prime Video", 0xFF146EB4, listOf("Northlight"), films, 4),
        app.aurora.silo.discover.Provider("BBC", 0xFF8A1538, listOf("BBC Two"), emptyList(), 1),
    )
    private val dir = File(System.getProperty("java.io.tmpdir"), "brand-marks").apply { mkdirs() }


    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = true
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.settings.brandLogos = true
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.providers.standIn = all; app.aurora.tv.ui.screens.RowsMemo.clear(); app.aurora.tv.ui.theme.Look.guest(null)
        graph.faces.forget()
        BrandArt.standIn = null
    }

    @After fun tearDown() {
        BrandArt.standIn = null; graph.settings.brandLogos = true
        graph.providers.standIn = null; graph.providers.forget(); app.aurora.tv.ui.theme.Look.guest(null)
    }

    /** A white word on nothing, the shape of a logo: a wide picture with a clear ground. */
    private fun mark(name: String): String {
        val file = File(dir, name.filter(Char::isLetterOrDigit).lowercase() + ".png")
        if (!file.exists()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 96f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            val w = paint.measureText(name).toInt() + 24
            val bmp = Bitmap.createBitmap(w, 132, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawText(name, 12f, 100f, paint)
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return file.toURI().toString()
    }

    /** The brands with a stand-in here. The rest keep their name, whatever the real table holds. */
    private val drawn = setOf("Netflix", "Apple TV", "Prime Video", "Disney+", "Hulu", "HBO", "NBC", "ABC", "AMC", "Warner Bros.", "Universal", "Disney", "A24")
    private fun marks() { BrandArt.standIn = { if (it in drawn) mark(it) else null } }

    private fun show(route: Route, ms: Long = 4500) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun just(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    /** True while the tile of [name] draws a logo, or waits for one. */
    private fun logo(name: String) = rule.onAllNodes(androidx.compose.ui.test.hasTestTag("logo:$name"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun said(text: String) = rule.onAllNodes(hasContentDescription(text, substring = true, ignoreCase = true)).fetchSemanticsNodes().isNotEmpty()

    private fun keys(a: Key, b: Key? = null) { listOfNotNull(a, b).forEach { rule.onRoot().performKeyInput { pressKey(it) }; settle(400) }; settle(1200) }
    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().flatMap { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty() }
    private fun look() = app.aurora.tv.ui.theme.Look.now.id
    private fun tagged(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasTestTag(t), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun aTileOnHomeTurnsTheAppIntoItsProviderAndBackTurnsItBack() {
        marks(); show(Route.Main()); settle(1500)
        var n = 0; while (focused().none { it.startsWith("Netflix.") } && n++ < 5) keys(Key.DirectionDown)
        snap("560-home-providers")
        assertTrue("the row stands under what is being watched: ${focused()}", focused().any { it.startsWith("Netflix.") })
        assertTrue(has("Providers")); val own = look()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }; settle(500)
        snap("561-curtain")
        assertTrue("its colour and logo come first", tagged("curtain"))
        settle(4000); snap("562-netflix")
        org.junit.Assert.assertEquals("provider-netflix", look()); assertTrue(!tagged("curtain") && tagged("mark:Netflix"))
        assertTrue("both ways into the whole of it", has("All series") && has("All films"))
        keys(Key.DirectionDown); snap("563-netflix-rows"); keys(Key.DirectionDown); keys(Key.DirectionDown); snap("564-netflix-top"); keys(Key.DirectionDown); keys(Key.DirectionDown); snap("565-netflix-genres")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(1500)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(2500)
        snap("566-home-again")
        org.junit.Assert.assertEquals("Home wears the profile's own look again", own, look())
        assertTrue("focus is back on the tile: ${focused()}", focused().any { it.startsWith("Netflix.") })
    }

    @Test fun aTitleOpenedThereKeepsItsColours() {
        marks(); show(Route.Provider(all[1]), 5500); snap("567-disney")
        keys(Key.DirectionDown); keys(Key.DirectionDown, Key.DirectionCenter); settle(2500); snap("568-disney-title")
        org.junit.Assert.assertEquals("provider-disney+", look().replace("disneyplus", "disney+"))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(1500)
        assertTrue("the curtain comes down once", !tagged("curtain")); snap("569-disney-back")
    }

    @Test fun eachHasItsOwnRoom() { marks(); show(Route.Provider(all[2]), 5500); snap("570-hbo") }
    @Test fun aProviderWithoutALogoIsNamedInType() { show(Route.Provider(all[4]), 5500); snap("571-prime"); assertTrue(has("Prime Video")) }

    @Test fun theRowCanBeSwitchedOff() {
        graph.settings.providerRow = false
        show(Route.Main()); keys(Key.DirectionDown, Key.DirectionDown); assertTrue(!has("Providers"))
        graph.settings.providerRow = true
    }
}
