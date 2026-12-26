package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.Catalog
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.SiloException
import app.aurora.tv.Door.Asks
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val R = Key.DirectionRight
private val D = Key.DirectionDown
private val OK = Key.Enter
private const val HOUR = 3_600_000L

class DoorRuleTest {
    private fun asks(choice: String = Door.BREAK, people: Int = 3, pin: Boolean = false, typed: Boolean = false, shut: Boolean = false, cold: Boolean = true, away: Long = 0L) = Door.asks(choice, people, pin, typed, shut, cold, away)

    @Test fun theSettingDecidesWhenItAsks() {
        assertEquals("a start soon after goes on", Asks.Nothing, asks(away = HOUR))
        assertEquals(Asks.Who, asks(away = 2 * HOUR))
        assertEquals("back in the app after a break", Asks.Who, asks(cold = false, away = 3 * HOUR))
        assertEquals(Asks.Who, asks(choice = Door.EVERY))
        assertEquals("a look at another app is no start", Asks.Nothing, asks(choice = Door.EVERY, cold = false, away = HOUR))
        assertEquals(Asks.Nothing, asks(choice = Door.NEVER, away = 9 * HOUR))
        assertEquals("one person is never asked who they are", Asks.Nothing, asks(choice = Door.EVERY, people = 1, away = 9 * HOUR))
    }

    @Test fun aPinIsAskedWhateverTheSettingSays() {
        assertEquals(Asks.Pin, asks(choice = Door.NEVER, pin = true))
        assertEquals(Asks.Pin, asks(choice = Door.NEVER, pin = true, typed = true, cold = false, away = 2 * HOUR))
        assertEquals("typed, and only away a moment", Asks.Nothing, asks(pin = true, typed = true, cold = false, away = HOUR))
        assertEquals("with one profile too", Asks.Pin, asks(pin = true, people = 1))
        assertEquals("who it is comes first, the PIN with the face", Asks.Who, asks(choice = Door.EVERY, pin = true))
    }

    @Test fun aShutTelevisionOffersNobodyElse() {
        assertEquals(Asks.Nothing, asks(choice = Door.EVERY, shut = true, away = 9 * HOUR))
        assertEquals("but it keeps the PIN of its own profile", Asks.Pin, asks(choice = Door.EVERY, shut = true, pin = true))
    }
}

/** The app from its start, as the launcher opens it. */
class DoorScreenTest : UseBase() {
    private val home = listOf(Profile("p1", "Alex", isPrimary = true), Profile("p2", "Sam", hasPin = true), Profile("p3", "Jamie"))
    @Before fun household() { graph.store.household = home; graph.store.seenAt = System.currentTimeMillis() - 60_000; graph.settings.askWho = Door.BREAK }
    private fun start(link: Route? = null, ms: Long = 3500) { rule.setContent { AuroraRoot(graph, link = link) }; settle(ms) }
    private fun away(hours: Int) { graph.store.seenAt = System.currentTimeMillis() - hours * HOUR }

    @Test fun aStartSoonAfterGoesHome() { start(); assertFalse("${all()}", has("Who’s watching?")) }

    @Test fun aStartAfterABreakAsksWithTheLastFaceInFocus() {
        away(3); start(); snap("door-who")
        assertTrue("${all()}", has("Who’s watching?"))
        assertTrue(focusedLabel(), focusedLabel().startsWith("Alex"))
        keys(listOf(OK), 3000)
        assertFalse("one press, and the pages stand: ${all()}", has("Who’s watching?"))
        assertEquals("p1", graph.store.profile?.id)
    }

    @Test fun aLinkWaitsAtTheDoorAndThenOpens() {
        away(3); start(Route.Details("m3"))
        assertTrue("${all()}", has("Who’s watching?"))
        keys(listOf(OK), 3500)
        val title = kotlinx.coroutines.runBlocking { graph.demoCatalog.item("m3") }.title
        assertTrue("on its page: ${all().take(20)}", has(title) && !has("Who’s watching?"))
    }

    @Test fun aPlayFromAnotherAppAsksForThePinFirst() {
        graph.settings.askWho = Door.NEVER; graph.store.profile = home[1]
        start(Route.Player(PlayRequest("m3")))
        snap("door-pin")
        assertTrue("the PIN, and no film behind it: ${all()}", has("PIN") && !has("Pause"))
    }

    @Test fun simpleModeStartsAsItIs() {
        graph.settings.simpleMode = true; away(9); graph.settings.askWho = Door.EVERY
        start(); assertFalse("${all()}", has("Who’s watching?"))
        graph.settings.simpleMode = false
    }

    @Test fun kidsModeWithAPinShowsOneFace() {
        graph.store.profile = home[1]; graph.settings.kidsMode = "on"; graph.kidsChanged()
        start(); back(800); snap("door-kids")
        assertFalse("no other face: ${all()}", has("Jamie") || has("Alex"))
        assertTrue("${all()}", has("Grown-ups") && !has("Leave the demo") && !has("Sign out"))
        graph.settings.kidsMode = "off"; graph.kidsChanged()
    }

    @Test fun backOnScreenAfterABreakAsksAndPutsThePagesBack() {
        start()
        rule.runOnUiThread { graph.onScreen(false); graph.store.seenAt = System.currentTimeMillis() - 3 * HOUR; graph.onScreen(true) }
        settle(2000)
        assertTrue("${all()}", has("Who’s watching?"))
    }

    @Test fun theTokenOfAPinStaysOutOfTheDisk() {
        graph.store.profileToken = "typed-token"
        val c = ApplicationProvider.getApplicationContext<AuroraApp>()
        java.io.File(c.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty().forEach { f -> assertFalse(f.name, "typed-token" in f.readText()) }
        assertNull("a new start has none", PrefsSessionStore(c.getSharedPreferences(Brand.KEY, android.content.Context.MODE_PRIVATE)).profileToken)
    }

    @Test fun theDoorOpensWithTheServerGone() {
        val inner = graph.demoCatalog
        graph.standIn = object : Catalog by inner { override suspend fun profiles(): List<Profile> = throw SiloException(0, "offline") }
        away(3); start(); snap("door-gone")
        assertTrue("the faces this TV knows: ${all()}", has("Alex") && has("Jamie"))
        keys(listOf(OK), 1500)
        assertFalse("and in it goes", has("Who’s watching?"))
        graph.standIn = null
    }

    @Test fun settingsHoldTheChoice() {
        show(Route.Main(Tab.Settings)); settle(1200)
        click("Profiles and kids", 2000); snap("door-setting")
        assertTrue("${all()}", has("Ask who’s watching") && has("After a break"))
        assertTrue("a profile with a PIN says so: ${all().filter { "Sam" in it }}", all().any { "Sam" in it && "PIN" in it })
    }

    @Test fun aChildsCardMenuHoldsFourThingsAtMost() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Main()); settle(2000)
        keys(listOf(D, Key.Menu), 1500); snap("door-kids-menu")
        listOf("Mark as", "Clear progress", "Not interested", "without", "Hide", "history").forEach { assertFalse("$it in ${all()}", rule.onAllNodes(hasText(it, substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) }
        assertTrue("${all()}", has("My List"))
        graph.settings.kidsMode = "off"; graph.kidsChanged()
    }
}
