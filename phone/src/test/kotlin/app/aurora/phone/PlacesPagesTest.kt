package app.aurora.phone

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.lights.LightsSetup
import app.aurora.silo.lounge.Listen
import app.aurora.silo.lounge.Quotes
import app.aurora.touch.LightsKeep
import app.aurora.touch.MomentShelf
import app.aurora.touch.Page
import app.aurora.touch.TitleAsked
import app.aurora.touch.TouchApp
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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CopyOnWriteArrayList

/** 0.58 on the touch pages: the moments a profile saved, and the lamps of the room in Settings. No real lamp is asked here. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PlacesPagesBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val graph get() = (RuntimeEnvironment.getApplication() as PhoneApp).graph
    private val asked = CopyOnWriteArrayList<Pair<String, String>>()
    private val house = FakeHouse(pressed = false) { url, body -> asked += url to body }
    private val film = Item("m1", type = "movie", title = "The Lantern Keeper")

    @Before fun fresh() { app.aurora.touch.clearTheTable(); PhoneLights.transport = house; LightsKeep.open = null }
    @After fun away() {
        LightsKeep.change(graph) { LightsSetup() }; LightsKeep.open = null; PhoneLights.transport = null
        MomentShelf.of(graph).let { s -> s.all.forEach { s.remove(it.id) }; s.chooseMoments(true); s.chooseLines(true); s.chooseListen(true) }
        graph.store.profile = null; app.aurora.touch.clearTheTable()
    }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun waitGone(t: String) = rule.orPicture(this) { rule.waitUntil(10_000) { !shows(t) } }
    /** Brings [t] into sight, in whichever list of the page holds it. */
    private fun find(t: String) {
        if (rule.onAllNodes(words(t) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) return
        val lists = rule.onAllNodes(hasScrollToNodeAction()); val n = lists.fetchSemanticsNodes().size
        for (i in n - 1 downTo 0) if (runCatching { lists[i].performScrollToNode(words(t)) }.isSuccess) break
        rule.waitForIdle()
    }
    /** The line or button of exactly this name; where there is none, the first whose words hold it. */
    private fun tap(t: String) {
        val exact = (hasText(t) or hasContentDescription(t)) and hasClickAction()
        val m = if (rule.onAllNodes(exact).fetchSemanticsNodes().isNotEmpty()) exact else words(t) and hasClickAction()
        rule.onAllNodes(m).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }
    private fun type(t: String) { rule.onAllNodes(hasSetTextAction()).onLast().apply { performTextClearance(); performTextInput(t) }; rule.waitForIdle() }
    private fun snap(name: String) {
        rule.waitForIdle(); repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$name.png")
    }
    private fun start() {
        graph.demo = true; graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        rule.setContent { TouchApp(graph) }; waitFor("Continue watching")
    }
    private fun open(p: Page) { val put = TitleAsked::class.java.methods.first { it.name.startsWith("setPage") }; rule.runOnUiThread { put.invoke(TitleAsked, p) }; rule.waitForIdle() }
    private fun save() {
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        val shelf = MomentShelf.of(graph)
        shelf.save(film, 754.0, 1_000); shelf.save(film, 3_730.0, 2_000)
        shelf.rename(shelf.all.first { it.at == 754.0 }.id, "The boat comes in")
    }

    /** All the moments of a profile, the newest first: renamed, removed, and brought back with Undo. */
    @Test fun theMomentsPageListsRenamesAndRemoves() {
        save(); start(); open(Page.Lounge("moments"))
        waitFor("The boat comes in"); waitFor("Moment at 1:02:10"); waitFor("kept on this device"); snap("moments-page")
        tap("Rename Moment at 1:02:10"); waitFor("Name this moment"); type("The storm"); snap("moments-rename")
        tap("Save"); waitFor("The storm"); assertFalse(shows("Moment at 1:02:10"))
        assertEquals(listOf("The storm", "The boat comes in"), app.aurora.silo.lounge.Moments.newest(MomentShelf.of(graph).all).map { it.name })
        tap("Remove The storm"); waitFor("Undo"); assertEquals(1, MomentShelf.of(graph).all.size)
        tap("Undo"); waitFor("Rename The storm"); assertEquals(2, MomentShelf.of(graph).all.size)
        // A demo title has no video: the tap says so in place of playing.
        tap("The boat comes in"); waitFor("Demo titles have no video")
    }

    /** The Lounge has a door to them once there is one, and none before. */
    @Test fun theLoungeHasADoorOnceAMomentIsSaved() {
        start(); rule.place("You", "Switch profile"); find("The Lounge"); tap("The Lounge"); waitFor("Quiz Night")
        assertFalse("nothing saved, no door", shows("places you saved"))
        rule.runOnUiThread { save() }; rule.waitForIdle()
        find("2 places you saved"); rule.onAllNodes(words("2 places you saved") and hasClickAction()).onFirst().performScrollTo(); snap("moments-lounge")
        tap("2 places you saved"); waitFor("The boat comes in")
    }

    /** A title's own page lists what was saved in it. */
    @Test fun aTitleShowsItsMoments() {
        save(); start(); open(Page.Title("m1", "The Lantern Keeper")); waitFor("A lighthouse keeper")
        find("Moments"); if (rule.onAllNodes(hasText("Moments") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) tap("Moments")
        find("The boat comes in"); waitFor("The boat comes in"); snap("moments-title")
        assertTrue(shows("Remove The boat comes in"))
    }

    /** The three switches of the player stand on the Playback page, each with what it does. */
    @Test fun thePlayersSwitchesStandInPlayback() {
        start(); open(Page.Settings("playback")); waitFor("Preferred quality")
        find("In the player"); for (t in listOf("Moments", Quotes.TITLE, Listen.LABEL)) { find(t); assertTrue(t, shows(t)) }
        find(Listen.LABEL); snap("settings-player")
    }

    /** House lights: off until set up, with what leaves the house said before anything does. */
    @Test fun theLampsAreOffUntilSetUp() {
        start(); open(Page.Settings("lights")); waitFor("What it does"); snap("lights-page")
        assertFalse(LightsKeep.setup(graph).any)
        for (t in listOf("Home Assistant", "Home Assistant address", "Webhook ID", "Send the title", "Philips Hue", "Hue bridge", "Only between set hours", "Try it now", "Last problem")) { find(t); assertTrue(t, shows(t)) }
        find("Try it now"); tap("Try it now"); waitFor("Turn on Home Assistant or Philips Hue first")
        Thread.sleep(200); assertTrue("nothing left the device: $asked", asked.isEmpty())
    }

    /** Home Assistant: an address and a webhook ID, and the page says when one is missing. The ID is never shown again. */
    @Test fun homeAssistantTakesAnAddressAndAWebhook() {
        start(); open(Page.Settings("lights")); waitFor("What it does")
        rule.runOnUiThread { LightsKeep.change(graph) { it.copy(ha = true) } }; rule.waitForIdle()
        find("Not ready yet"); assertTrue(shows("Not ready yet"))
        find("Home Assistant address"); tap("Home Assistant address"); waitFor("The address you open Home Assistant at")
        type("not an address at all"); tap("Save"); waitFor("This is not an address"); snap("lights-address")
        type("homeassistant.local:8123"); tap("Save"); waitGone("The address you open Home Assistant at")
        assertEquals("http://homeassistant.local:8123", LightsKeep.setup(graph).haAddress)
        find("Webhook ID"); tap("Webhook ID"); waitFor("Anyone who knows the ID")
        type("film night"); tap("Save"); waitFor("no spaces or slashes")
        type("film-night-58"); tap("Save"); waitGone("Anyone who knows the ID")
        assertTrue(LightsKeep.setup(graph).haReady); assertFalse("the ID is not read out on the page", shows("film-night-58"))
        snap("lights-page-set")
        find("Try it now"); tap("Try it now"); rule.orPicture(this) { rule.waitUntil(15_000) { rule.mainClock.advanceTimeBy(500); asked.size >= 3 } }
        assertTrue("$asked", asked.all { it.first == "POST http://homeassistant.local:8123/api/webhook/film-night-58" })
        assertTrue("no title goes along: $asked", asked.all { "\"title\":\"\"" in it.second })
    }

    /** Philips Hue: found only when asked, paired with a press of its button, then a room is chosen. */
    @Test fun hueIsFoundPairedAndGivenARoom() {
        start(); open(Page.Settings("lights")); waitFor("What it does")
        find("Hue bridge"); tap("Hue bridge"); waitFor("Find my bridge"); snap("lights-hue-find")
        Thread.sleep(150); assertTrue("nothing is asked before Find my bridge: $asked", asked.isEmpty())
        tap("Find my bridge"); waitFor("Found your bridge"); assertEquals("GET https://discovery.meethue.com", asked.single().first.trimEnd('/'))
        tap("Pair"); waitFor("The button was not pressed yet"); snap("lights-hue-press")
        house.pressed = true; tap("Pair"); waitFor("Choose the lamps which follow your films"); waitFor("Kitchen"); snap("lights-hue-rooms")
        assertEquals("house-key", LightsKeep.setup(graph).hueUser); assertFalse("the key is not shown", shows("house-key"))
        tap("Kitchen"); assertEquals("2", LightsKeep.setup(graph).hueGroup)
        tap("Done"); waitGone("Choose the lamps which follow your films"); assertTrue(LightsKeep.setup(graph).hueReady)
        assertTrue("the bridge is asked over plain http at home only: $asked", asked.drop(1).all { it.first.substringAfter(' ').startsWith("http://192.168.1.20/") })
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhonePlacesPagesTest : PlacesPagesBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPlacesPagesTest : PlacesPagesBase("tablet")
