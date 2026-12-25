package app.aurora.tv

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.look.Looks
import app.aurora.silo.look.Rooms
import app.aurora.silo.look.Scene
import app.aurora.tv.ui.components.cardWord
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.player.titledFor
import app.aurora.tv.ui.screens.TonightFacts
import app.aurora.tv.ui.screens.keyPicture
import app.aurora.tv.ui.screens.tonightBill
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Palette
import app.aurora.tv.ui.theme.Room
import app.aurora.tv.ui.theme.contrast
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** The seventh round of the beauty audit: what each fault looked like, and that it is gone. */
@OptIn(ExperimentalTestApi::class)
class RoundSevenLookTest : UseBase() {
    @After fun calm() { app.aurora.tv.ui.theme.Today.now = { LocalDate.now() }; app.aurora.tv.ui.theme.Today.clock = { LocalTime.now() }; graph.settings.tonightStrip = false; Lift.strained = false; graph.settings.look = "aurora"; graph.settings.kidsMode = "off"; graph.kidsChanged(); rule.runOnUiThread { graph.dress() } }
    private fun wear(id: String) { graph.settings.look = id; graph.dress() }

    @Test fun aCardSaysOneThing() {
        val film = Item("a", title = "A", type = "movie")
        assertEquals("Top 10", cardWord(film, null, ranked = true))
        assertEquals("what is new comes before a rank", "New season", cardWord(film, "New season", ranked = true))
        assertNull(cardWord(film, null, ranked = false))
        assertNull("a tick stands there already", cardWord(film.copy(userState = app.aurora.silo.UserState(played = true)), null, ranked = true))
    }

    @Test fun thePlayerNeverNamesTheFilmBefore() {
        val old = Item("old", title = "Old"); val new = Item("new", title = "New")
        assertEquals("Old", titledFor("old", null, old, "old", new) { null }?.title)
        // The next film is asked for. Until it is read, [early] is still the old one's.
        assertEquals("New", titledFor("new", old, old, "old", new) { null }?.title)
        assertEquals("New", titledFor("new", old, old, "old", null) { new }?.title)
        assertNull("no name is better than a wrong one", titledFor("new", old, old, "old", null) { null })
    }

    @Test fun theFilmPickedAtTheEndKeepsItsOwnNameToTheEnd() {
        val total = runBlocking { graph.demoCatalog.watch("m3") }.totalSeconds
        val was = runBlocking { graph.demoCatalog.item("m3") }.title
        play("m3", total - 3, 6500)
        val pick = focusedLabel()
        keys(listOf(Key.Enter), 3000)
        keys(listOf(Key.DirectionDown), 900)
        assertFalse("still named $was after $pick: ${all()}", all().any { it == was })
    }

    @Test fun theTopOfHomeFollowsTonight() {
        graph.settings.tonightStrip = true
        app.aurora.tv.ui.theme.Today.now = { LocalDate.of(2026, 12, 12) }; app.aurora.tv.ui.theme.Today.clock = { LocalTime.of(20, 15) }
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown), 1500)
        repeat(3) { if (!focusedLabel().contains("Tonight’s film")) keys(listOf(Key.DirectionRight), 1500) }
        val film = focusedLabel()
        assertTrue(film, film.contains("Tonight’s film"))
        val name = film.substringAfter("Tonight’s film").trimStart('.', ',', ' ').substringBefore('.').substringBefore(',')
        val ofIt = runBlocking { graph.demoCatalog.search(name) }.first { it.title == name }.overview!!.take(24)
        assertTrue("the top tells of $name", has(ofIt))
        val bills = tonightBill(TonightFacts(film = Item("f", title = "Film", type = "movie")), LocalDate.of(2026, 6, 3), LocalTime.of(20, 0))
        assertEquals("a tile that is a film brings it along", "f", bills.first { it.key == "film" }.film?.id)
        assertTrue("one that leads to no film brings none", tonightBill(TonightFacts(), LocalDate.of(2026, 12, 3), LocalTime.NOON).first { it.key == "advent" }.film == null)
        snap("r7-tonight-1"); keys(listOf(Key.DirectionRight), 1500); snap("r7-tonight-2"); assertFalse("the door is no film: $ofIt", has(ofIt)); keys(listOf(Key.DirectionRight), 1500); snap("r7-tonight-3")
    }

    @Test fun theMoveGetsLighterThenComesBack() {
        Lift.strained = false
        val bar = Lift.STRAIN_TURNS
        Lift.judge(bar, 60.0)
        assertEquals("lighter, not gone", 1, Lift.step); assertFalse(Lift.strained)
        // The lighter one keeps the beat: [REST_TURNS] of them, and the full one is tried again.
        fun after(from: Long, was: Double, turns: Long, share: Double) = (was * from + share * turns) / (from + turns)
        var n = bar; var p = 60.0
        fun run(turns: Long, share: Double) { p = after(n, p, turns, share); n += turns; Lift.judge(n, p) }
        run(Lift.REST_TURNS, 99.0); assertEquals(0, Lift.step)
        run(bar, 60.0); assertEquals(1, Lift.step)
        run(Lift.REST_TURNS, 99.0); assertEquals("the second try waits longer", 1, Lift.step)
        run(Lift.REST_TURNS, 99.0); assertEquals(0, Lift.step)
        run(bar, 60.0); run(bar, 60.0); assertTrue("too much even so: a fade", Lift.strained)
    }

    @Test fun classicIsRedWhereNoirHasNoColour() {
        val classic = Palette(Looks.adult("classic")); val noir = Palette(Looks.adult("noir"))
        assertTrue(classic.accent.red > classic.accent.blue * 2)
        assertEquals(noir.accent.red, noir.accent.blue, 0.05f)
        assertTrue("white on the red reads: ${contrast(classic.onAccent, classic.accent)}", contrast(classic.onAccent, classic.accent) >= 4.5f)
        assertNotEquals("nor do they share a button", classic.control, noir.control)
    }

    @Test fun aChildsPlaceKeepsAFriendOnAFilmAndNoSunIsSliced() {
        for (s in listOf(Scene.Night, Scene.Sea, Scene.Space, Scene.Jungle)) { assertTrue(Room.friends(s)); assertNotNull(Rooms.sign(s, false)) }
        assertTrue(Room.sunny(Route.Main(), Tab.Settings))
        for (t in listOf(Tab.Home, Tab.Films, Tab.MyList)) assertFalse("$t has cards on the road", Room.sunny(Route.Main(), t))
    }

    @Test fun choosersStandOnThePagesMargin() = assertTrue(G.titleX > G.safeX)

    @Test fun everyKeyOfTheRemoteIsShown() {
        for (k in listOf("OK", "Hold OK", "Back", "Left and Right", "Up", "Down", "Menu", "Fast forward and Rewind")) assertNotNull(k, keyPicture(k))
        show(Route.SettingsPage("remote")); snap("r7-remote")
    }

    @Test fun theNameOfAProfileIsWholeUnderWideLetters() {
        wear("noir"); show(Route.Main(Tab.Settings)); assertTrue(all().any { it.startsWith("For ") }); snap("r7-noir-settings")
    }

    @Test fun aWaitingRequestStandsUnderItsPoster() {
        show(Route.Main(Tab.Search)); settle(900)
        assertTrue(has("Search")); snap("r7-search")
    }
}
