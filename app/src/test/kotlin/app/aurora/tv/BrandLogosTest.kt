package app.aurora.tv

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

/**
 * 0.33: a network, a studio or a kids' maker shows its logo on its tile, and a director their
 * face. No test reaches the network: a white word drawn here stands in for each logo.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class BrandLogosTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph
    private val dir = File(System.getProperty("java.io.tmpdir"), "brand-marks").apply { mkdirs() }

    private val networks = mapOf(
        "Netflix" to 41, "Apple TV+" to 17, "Prime Video" to 14, "Disney+" to 12, "Hulu" to 8,
        "BBC One" to 30, "Channel 4" to 9, "HBO" to 25, "NBC" to 9, "ABC" to 7, "AMC" to 8, "FX" to 10, "Northlight" to 3,
    )
    private val studios = mapOf("Warner Bros. Pictures" to 60, "Universal Pictures" to 48, "Walt Disney Pictures" to 30, "A24" to 12, "Pixar" to 14, "Film4 Productions" to 6, "Paper Kite Animation" to 8)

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
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.settings.brandLogos = true
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.networks.standIn = Networks.group(networks.keys, networks)
        graph.studios.standIn = Studios.group(studios.keys, studios)
        graph.faces.forget()
        BrandArt.standIn = null
    }

    @After fun tearDown() {
        BrandArt.standIn = null; graph.settings.brandLogos = true
        graph.networks.standIn = null; graph.networks.forget(); graph.studios.standIn = null; graph.studios.forget(); graph.faces.forget()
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

    @Test fun aNetworkWithALogoShowsItInPlaceOfItsName() {
        marks()
        show(Route.Networks); settle(1500)
        snap("202-network-logos")
        assertTrue("the logo is on the tile", logo("Hulu") && logo("Netflix"))
        assertTrue("with the name in type under it, and how many series beside", has("Hulu") && just("8"))
        assertTrue("the tile still says its name aloud", said("Hulu"))
        assertTrue("a network with no logo keeps its name in the display face", has("Channel 4") && has("FX") && !logo("FX"))
    }

    @Test fun aStudioWithALogoShowsIt() {
        marks()
        show(Route.Studios); settle(1500)
        snap("203-studio-logos")
        assertTrue("the logo is on the tile, over the studio's name", logo("Universal") && has("Universal") && just("48"))
        assertTrue(said("Universal"))
        assertTrue("a studio with no logo keeps its name in the display face", has("Pixar") && !logo("Pixar"))
    }

    @Test fun aLogoThatDoesNotLoadLeavesTheName() {
        BrandArt.standIn = { File(dir, "missing-$it.png").toURI().toString() }
        show(Route.Networks); settle(1500)
        assertTrue("the name is back in the display face, and the logo gone", has("Hulu") && has("Netflix") && !logo("Hulu"))
    }

    @Test fun logosOffKeepsEveryNameInType() {
        marks()
        graph.settings.brandLogos = false
        show(Route.Networks)
        assertTrue(has("Hulu") && has("Netflix") && !logo("Hulu") && !logo("Netflix"))
    }

    @Test fun theDemoLoadsNoLogo() {
        // No stand-in: the real table answers, and the demo never asks it.
        show(Route.Networks)
        assertTrue(has("Hulu") && has("Netflix") && !logo("Hulu") && !logo("Netflix"))
    }

    @Test fun aKidsMakerShowsItsLogo() {
        BrandArt.standIn = { mark(it) }
        show(Route.Main(app.aurora.tv.ui.nav.Tab.Kids), 6000)
        snap("204-kids-maker-logos")
        assertTrue("the strip is there", has("Studios and Channels"))
        assertTrue("the maker's logo is on its tile, with its name under it", logo("Paper Kite Animation") && has("Paper Kite Animation"))
        assertFalse("the tile no longer says only Films under a logo", rule.onAllNodesWithText("Films").fetchSemanticsNodes().size > 2)
        assertTrue(said("Paper Kite Animation"))
    }

    @Test fun aDirectorShowsTheirFace() {
        show(Route.Directors); settle(1500)
        assertNotNull("the server's portrait was found", graph.faces.known("Dario Cortese"))
        assertNotNull("under any accent", graph.faces.known("Lea Fontaine"))
    }

    @Test fun facesGoOffWithTheLogos() {
        graph.settings.brandLogos = false
        show(Route.Directors); settle(1500)
        snap("205-directors-no-faces")
        assertNull("no portrait was asked for", graph.faces.known("Dario Cortese"))
        assertTrue(has("Dario Cortese"))
    }
}
