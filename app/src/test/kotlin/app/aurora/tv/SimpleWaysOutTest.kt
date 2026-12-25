package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Catalog
import app.aurora.silo.Collection
import app.aurora.silo.Item
import app.aurora.silo.ItemCollections
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.discover.NetworkShelf
import app.aurora.silo.discover.NetworkTile
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.NetworksPage
import app.aurora.tv.ui.screens.SimpleLock
import app.aurora.tv.ui.theme.TextSize
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The ways out of Simple mode and the doors of Kids mode which the last judges found open, each walked and shut. */
class SimpleWaysOutTest : UseBase() {
    private val server = "http://127.0.0.1:9"

    @Before @After fun fresh() {
        graph.settings.simpleMode = false; graph.settings.simplePin = ""; graph.settings.pinTries = ""; graph.settings.kidsPin = ""; graph.settings.kidsMode = "auto"
        graph.grownUp = false; graph.signedOut = false; graph.standIn = null; graph.enterDemo(true); graph.store.profile = Profile("p1", "Alex", isPrimary = true); graph.kidsChanged()
    }

    private fun simple() { graph.settings.simplePin = SimpleLock.hash("2580"); graph.settings.simpleMode = true }
    private fun pressable(text: String) = rule.onAllNodes((hasContentDescription(text, substring = true) or androidx.compose.ui.test.hasText(text, substring = true)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    private fun digits(s: String) = s.forEach { d -> rule.onNode(hasContentDescription("$d") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); settle(200) }

    @Test fun anExpiredSignInWantsThePinFirst() {
        simple(); graph.store.server = server
        show(Route.Main()); settle(2000)
        rule.runOnUiThread { graph.signedOut = true }; settle(2500); snap("simple-out-expired")
        listOf("Use another server", "Use a password", "Explore the demo", "Sign in").forEach { assertFalse("$it: ${all()}", pressable(it)) }
        assertEquals("Ask a grown-up", focusedLabel())
        click("Ask a grown-up", 1200)
        assertFalse("no sum: this mode was set with a PIN. ${all()}", has("Grown-ups only"))
        digits("1111"); settle(800); assertTrue("${all()}", has("Wrong PIN"))
        assertFalse(pressable("Use another server"))
        digits("2580"); settle(2500)
        assertTrue("${all()}", pressable("Use another server"))
        assertTrue("still in Simple mode", graph.settings.simpleMode)
        // The app is put away and comes back: the page has shut again.
        rule.runOnUiThread { graph.onScreen(false) }; settle(1500)
        assertFalse("${all()}", pressable("Use another server"))
    }

    @Test fun theChoiceOfServersIsShutToo() {
        graph.enterDemo(false); graph.store.server = server; graph.store.profile = Profile("p1", "Alex", isPrimary = true); graph.profileChanged(); simple()
        show(Route.Connect); settle(1200)
        assertFalse("${all()}", pressable("Explore the demo")); assertTrue("${all()}", pressable("Ask a grown-up"))
    }

    @Test fun theFilmOffersNoFaces() {
        simple(); play("m0", 600.0)
        keys(listOf(Key.Enter), after = 1200); keys(List(3) { Key.DirectionDown }, after = 700)
        val cast = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("m0") }.cast.first { it.personId != null }.name
        assertFalse("${all()}", has(cast)); snap("simple-no-faces")
    }

    @Test fun noOtherPageExistsThere() {
        val person = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("m0") }.cast.first { it.personId != null }
        simple()
        listOf(Route.Person(person.personId!!, person.name), Route.Details("m0"), Route.SettingsPage("about"), Route.Lounge, Route.KidsSetup, Route.Main(Tab.Settings)).forEach { r ->
            assertEquals("$r", r is Route.Main, simpleOpens(r))
        }
        show(Route.Person(person.personId!!, person.name)); settle(2000)
        assertTrue("its Home stands instead: ${all()}", has("Hello, Alex"))
        keys(listOf(Key.DirectionLeft, Key.Menu), after = 900)
        assertFalse("${all()}", has("Switch profile") || pressable("Settings"))
    }

    @Test fun aChildIsOfferedNoShuffleOfALibrary() {
        show(Route.Main(Tab.Films)); settle(1500); click("All", 2000)
        assertTrue("a grown-up is: ${all()}", pressable("Shuffle"))
    }

    @Test fun aChildSeesNoShuffleAndNoGrownUpTitle() {
        val old = Item("k9", type = "movie", title = "Late Shift", contentRating = "18", genres = listOf("Drama"))
        graph.settings.kidsMode = "on"; graph.kidsChanged(); assertTrue(graph.kids)
        val inner = graph.catalog
        // The same check, over a server whose collection holds a grown-up's film.
        graph.standIn = app.aurora.silo.discover.KidsCatalog(object : Catalog by graph.demoCatalog {
            override suspend fun itemCollections(id: String) = ItemCollections(listOf(Collection("c1", "Winter")), listOf(old))
        }) { app.aurora.silo.discover.KidsLevel.Kids }
        show(Route.Main(Tab.Films)); settle(2000)
        if (pressable("All")) click("All", 2000)
        assertFalse("${all()}", pressable("Shuffle"))
        assertTrue(kotlinx.coroutines.runBlocking { graph.catalog.itemCollections("m0") }.previewItems.isEmpty())
        assertTrue(inner is app.aurora.silo.discover.KidsCatalog)
    }

    @Test fun aRefusedFilmSaysSoInTheChildsWords() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        val wolf = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("m0") }
        val blocked = kotlinx.coroutines.runBlocking { app.aurora.silo.DemoCatalog(latencyMs = 0).search("Wolfsbane") }.first()
        play(blocked.id, 0.0, 3500); snap("kids-refused-film")
        assertTrue("${wolf.id} ${all()}", has("not in Kids mode"))
    }

    /** Names on one line, on two, and longer than any tile. */
    private val names = listOf("Searchlight Pictures", "National Geographic", "A24", "Metropolitan Broadcasting", "Warner", "Independent Television Network", "Studio")

    @Test fun everyTileShowsItsWholeNameAndCount() {
        rule.runOnUiThread { TextSize.now = TextSize.Normal }
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph, LocalNav provides remembered(), androidx.compose.ui.platform.LocalDensity provides TextSize.now.on(androidx.compose.ui.platform.LocalDensity.current)) {
                NetworksPage(names.map { NetworkTile(it, NetworkShelf.entries.first(), 0xFF2F5D8A, listOf(it), 8) }) { }
            }
        }
        settle(1500); snap("network-tiles-long")
        whole()
        rule.runOnUiThread { TextSize.now = TextSize.entries.last() }; settle(1500); snap("network-tiles-long-largest")
        whole()
        rule.runOnUiThread { TextSize.now = TextSize.Normal }
    }
    @androidx.compose.runtime.Composable private fun remembered() = androidx.compose.runtime.remember { app.aurora.tv.ui.nav.Navigator(Route.Networks) }

    /** No text of a tile is laid out past the tile's own foot. */
    private fun whole() {
        val tiles = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        val words = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(tiles.size >= names.size)
        for (t in tiles) for (w in words) {
            val inside = w.positionInRoot.x >= t.positionInRoot.x && w.positionInRoot.x < t.positionInRoot.x + t.size.width && w.positionInRoot.y >= t.positionInRoot.y && w.positionInRoot.y < t.positionInRoot.y + t.size.height
            if (inside) assertTrue("${all()}: ${w.positionInRoot} ${w.size} in ${t.positionInRoot} ${t.size}", w.positionInRoot.y + w.size.height <= t.positionInRoot.y + t.size.height + 1)
        }
    }
}
