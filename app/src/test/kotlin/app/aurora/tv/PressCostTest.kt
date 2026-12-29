package app.aurora.tv

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.aurora.tv.ui.nav.Route
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What one press of the remote makes the app build again. A Fire TV answers a press late when a whole page is built for it,
 * so each kind of press has a ceiling. The figures are counts, the same on every machine: about half as much again as the
 * press costs today, and far under what it cost when 0.57.0 answered slowly.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeTracingApi::class)
class PressCostTest : ScreensBase() {
    private val built = HashMap<String, Int>()
    private var on = false

    private fun count() = Composer.setTracer(object : CompositionTracer {
        override fun isTraceInProgress() = on
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { val n = info.substringBefore(" ("); built[n] = (built[n] ?: 0) + 1 }
        override fun traceEventEnd() {}
    })

    @After fun quiet() { on = false }

    private fun press(k: Key, atMost: Int, what: String) {
        built.clear(); on = true
        rule.onRoot().performKeyInput { pressKey(k) }
        settle(1000); on = false
        val sum = built.values.sum()
        val most = built.entries.sortedByDescending { it.value }.take(8).joinToString { "${it.key.substringAfterLast("ui.")} ${it.value}" }
        assertTrue("$what built nothing: the count itself is broken", sum > 0)
        assertTrue("$what built $sum parts, at most $atMost: $most", sum <= atMost)
    }

    /** Before: about 1,680 for a card and 1,980 for a row. */
    @Test fun aPressOnHomeBuildsTheCardsAndNotThePage() {
        graph.settings.providerRow = true
        count(); show(Route.Main()); settle(3000)
        press(Key.DirectionDown, 900, "Down to the first row")
        repeat(3) { press(Key.DirectionRight, 800, "One card on") }
        val menu = built.filterKeys { "SideRail" in it || "RailItem" in it }
        assertTrue("The side menu was built again for a press in a row: $menu", menu.isEmpty())
        press(Key.DirectionDown, 1100, "One row down")
    }

    /** Before: 239 for a button, 325 for the first. */
    @Test fun aButtonLightsUpWithoutBuildingItsPage() {
        count(); show(Route.Details("m0")); settle(2500)
        press(Key.DirectionRight, 230, "One button on")
        press(Key.DirectionRight, 100, "The next button")
    }

    /** Before: 5,600 to open the side menu, since every frame of its opening built all of it. */
    @Test fun theSideMenuOpensWithoutBuildingItselfOnEveryFrame() {
        count(); show(Route.Main()); settle(3000)
        press(Key.DirectionLeft, 400, "Opening the menu")
        press(Key.DirectionDown, 120, "One entry down")
        press(Key.DirectionRight, 400, "Closing the menu")
    }
}
