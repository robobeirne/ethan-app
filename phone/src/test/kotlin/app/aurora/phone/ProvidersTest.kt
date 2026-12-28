package app.aurora.phone

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.FacetValue
import app.aurora.silo.Profile
import app.aurora.silo.discover.BrandArt
import app.aurora.touch.Keep
import app.aurora.touch.Prefs
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The row of providers on Home, and the page each opens in its own colours. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ProvidersBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val shelf = object : Keep { val m = mutableMapOf<String, String?>(); override fun get(key: String) = m[key]; override fun set(key: String, value: String?) { m[key] = value } }

    /** The demo's own channels and studios under the names a real server gives. */
    private val channels = mapOf("Netflix" to listOf("Halcyon", "Northlight"), "Disney+" to listOf("Northlight"), "Apple TV+" to listOf("Fjordline"), "BBC Two" to listOf("BBC Two"))
    private val makers = mapOf("Netflix Studios" to listOf("Harbour Pictures", "Lantern Films", "Greyhound"), "Walt Disney Pictures" to listOf("Lantern Films"), "Apple Studios" to listOf("Greyhound"))

    private fun mark(name: String): String {
        val file = File(File(System.getProperty("java.io.tmpdir"), "provider-marks").apply { mkdirs() }, name.filter(Char::isLetterOrDigit).lowercase() + ".png")
        if (!file.exists()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 96f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            val bmp = Bitmap.createBitmap(paint.measureText(name).toInt() + 24, 132, Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawText(name, 12f, 100f, paint)
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return file.toURI().toString()
    }

    private fun start() {
        BrandArt.standIn = { if (it == "BBC") null else mark(it) }
        val graph = RuntimeEnvironment.getApplication().let { (it as PhoneApp).graph }
        graph.demo = true; graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        val demo = graph.demoCatalog
        val env = object : TouchEnv by graph {
            override val catalog: Catalog = object : Catalog by demo {
                override suspend fun facets(type: String?) = demo.facets(type).copy(networks = channels.keys.toList(), studios = makers.keys.toList())
                override suspend fun facetValues(facet: String, type: String?, limit: Int) = if (facet == "network") listOf(FacetValue("Netflix", 41), FacetValue("Disney+", 12), FacetValue("Apple TV+", 9), FacetValue("BBC Two", 30)) else demo.facetValues(facet, type, limit)
                override suspend fun query(q: CatalogQuery) = demo.query(q.copy(anyOf = q.anyOf.map { g -> g.flatMap { r -> (channels + makers)[r.value.jsonPrimitive.content]?.map { r.copy(value = JsonPrimitive(it)) } ?: listOf(r) } }))
            }
            override val keep: Keep get() = shelf
        }
        rule.setContent { TouchApp(env) }
    }
    @Before fun fresh() = app.aurora.touch.clearTheTable()
    @After fun away() { BrandArt.standIn = null; RuntimeEnvironment.getApplication().let { (it as PhoneApp).graph.store.profile = null } }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun there(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(t: String) { rule.onAllNodes(words(t) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun down(t: String) = rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(words(t))
    private fun snap(name: String) {
        repeat(4) { Thread.sleep(150); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-providers-$name.png")
    }

    @Test fun aTileTurnsTheAppIntoItsProvider() {
        start(); waitFor("Continue watching"); down("Providers"); waitFor("Netflix, films and series"); snap("home")
        tap("Netflix, films and series"); waitFor("All series"); snap("netflix")
        assertTrue(there("All films"))
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("curtain"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
        assertTrue("a score is no rank of the day", !there("today"))
        rule.onAllNodes(hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onLast().performScrollToNode(words("Top 10 by IMDb score")); snap("netflix-rows")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; snap("back")
        assertTrue("Home stands as it was left", there("Netflix, films and series") && !there("All films"))
    }

    @Test fun anotherHasItsOwnColours() { start(); waitFor("Continue watching"); down("Providers"); tap("Disney+, films and series"); waitFor("All series"); snap("disney") }

    @Test fun theRowCanBeSwitchedOff() {
        shelf["prefs.p1.providerRow"] = "false"
        start(); waitFor("Continue watching"); down("All series"); rule.waitForIdle()
        assertTrue(!there("Netflix, films and series")); assertTrue(!Prefs.providerRow)
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneProvidersTest : ProvidersBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletProvidersTest : ProvidersBase("tablet")
