package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import app.aurora.silo.Catalog
import app.aurora.silo.HomeSection
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.SearchMemo
import app.aurora.tv.ui.screens.YouMemo
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val L = Key.DirectionLeft
private val OK = Key.Enter

/** Another face on the profile's own page: the new profile's Home stands there, and the remote has something to press. */
class SwitchFromYouTest : UseBase() {
    @Before @After fun fresh() { YouMemo.last = null; graph.standIn = null }

    private fun toJamie() {
        keys(listOf(U), 600); repeat(3) { if (!focusedLabel().startsWith("Jamie")) keys(listOf(Key.DirectionRight), 300) }
        assertTrue(focusedLabel(), focusedLabel().startsWith("Jamie")); keys(listOf(OK), 2500)
        assertEquals("p3", graph.store.profile?.id)
    }

    @Test fun aFacePressedOpensTheirHome() {
        show(Route.Main(Tab.Home)); settle(1200)
        keys(listOf(L), 900); repeat(8) { if (!focusedLabel().startsWith("Alex")) keys(listOf(U), 300) }; keys(listOf(OK), 2500)
        assertTrue("on the profile's page: ${panes()}", tab() == Tab.You)
        toJamie(); snap("switch-you-home")
        assertEquals("their Home, not the page of the one before", Tab.Home, tab())
        assertEquals("something has the focus", 1, focused().size)
        val at = focusedLabel(); keys(listOf(D), 600); assertFalse("and the remote moves it from $at", focusedLabel() == at)
    }

    /** A real server takes its time over a new profile's Home. Nothing stands there to press until it answers, and then the focus is on it. */
    @Test fun aSlowHomeTakesTheFocusWhenItComes() {
        show(Route.Main(Tab.You)); settle(2000)
        val gate = CompletableDeferred<Unit>(); val inner = graph.demoCatalog
        graph.standIn = object : Catalog by inner { override suspend fun home(): List<HomeSection> { gate.await(); return inner.home() } }
        toJamie(); settle(3000); gate.complete(Unit); settle(2500)
        assertEquals(Tab.Home, tab()); assertEquals("something has the focus", 1, focused().size)
    }

    /** The row at the top of the menu is the name, and the name alone. What stands behind it is said on its own page. */
    @Test fun theMenuSaysTheNameAlone() {
        show(Route.Main(Tab.Home)); settle(1200); keys(listOf(L), 1200); snap("rail-name")
        assertTrue("${words()}", "Alex" in words())
        assertFalse("${words()}", words().any { "Coming Up" in it || "Lounge" in it || "unread" in it })
    }

    private fun tab(): Tab = Tab.entries.single { it.label in panes() }
    private fun words() = rule.onAllNodes(SemanticsMatcher("text") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
}

/** While the keys have the focus the first result stands at the top, beside them, after every letter. */
class SearchFromTheTopTest : UseBase() {
    @Before @After fun fresh() { SearchMemo.clear(); graph.pendingSearch = null; graph.settings.recentSearches = "" }

    /** The words of the results in view, and how high they stand. */
    private fun results() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading), useUnmergedTree = true).fetchSemanticsNodes()
        .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }?.let { it to n.boundsInRoot.top.toInt() } }.sortedBy { it.second }

    private fun type(vararg steps: String): List<Pair<String, Int>> {
        for (s in steps) { rule.runOnUiThread { graph.pendingSearch = s }; settle(1600) }
        return results()
    }

    @Test fun everyWordStartsAtTheTop() {
        show(Route.Main(Tab.Search)); settle(1500)
        val steps = listOf("a", "co", "com", "co", "mer", "noor", "n", "ni", "dra", "d", "the", "")
        val typed = steps.map { s -> s to type(s) }
        snap("search-top")
        for ((s, r) in typed) {
            assertTrue("\"$s\" shows something: $r", r.isNotEmpty())
            val top = typed.first().second.first().second
            assertTrue("\"$s\" starts at $top, not at ${r.first()}: $r", kotlin.math.abs(r.first().second - top) <= 4 || s.isEmpty())
        }
    }
}
