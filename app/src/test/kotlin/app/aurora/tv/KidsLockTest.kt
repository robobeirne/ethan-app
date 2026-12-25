package app.aurora.tv

import androidx.compose.ui.input.key.Key
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.whichOne
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What keeps a child in Kids mode, and what a child's pages hold. */
class KidsLockTest : UseBase() {
    private val alex = Profile("p1", "Alex", isPrimary = true)
    private val child = Profile("p4", "Kids", isChild = true)

    @Before @After fun fresh() {
        Undo.flush()
        graph.store.profile = child; graph.settings.kidsMode = "auto"; graph.settings.kidsPin = ""; graph.settings.doorAsked = false
        graph.store.profile = alex; graph.settings.kidsMode = "auto"; graph.grownUp = false; graph.kidsChanged()
    }

    @Test fun noKeyLeadsBackFromAChildsProfileToAGrownUps() {
        show(Route.Main(Tab.You)); settle(1500); click("Kids", 2500)
        assertEquals("the child is watching", "p4", graph.store.profile?.id)
        assertFalse("no offer to undo: ${all()}", has("press Menu"))
        keys(listOf(Key.Back), 800); keys(listOf(Key.Menu), 900)
        assertEquals("and Menu does not take it back", "p4", graph.store.profile?.id)
    }

    @Test fun aChildsFirstVisitIsNeverAskedForAPin() {
        graph.store.profile = child; graph.kidsChanged()
        show(Route.Main()); settle(1500)
        assertFalse("${all()}", has("A PIN") || has("What stops"))
        assertFalse(graph.settings.doorAsked)
    }

    @Test fun behindTheSumThePinIsOfferedOnceAndRecommended() {
        graph.store.profile = child; graph.kidsChanged(); graph.grownUp = true
        show(Route.KidsSetup); settle(1500); snap("kids-lock-ask")
        assertTrue("${all()}", has("What stops a child leaving") && has("A PIN") && has("A sum") && has("Recommended"))
        click("A sum", 1200)
        assertTrue(graph.settings.doorAsked)
        assertFalse("answered, it goes: ${all()}", has("What stops a child leaving"))
    }

    @Test fun backIsAnAnswerTooAndTheQuestionStaysAway() {
        graph.store.profile = child; graph.kidsChanged()
        graph.settings.doorAsked = false
        show(Route.KidsSetup); settle(1500)
        assertTrue("asked once, so it is answered whatever comes: ${all()}", has("What stops a child leaving") && graph.settings.doorAsked)
        back(900)
        assertFalse(has("What stops a child leaving"))
    }

    @Test fun aPinChosenThereStandsBeforeTheWayOut() {
        graph.store.profile = child; graph.kidsChanged()
        show(Route.KidsSetup); settle(1500); click("A PIN", 1200)
        snap("kids-lock-pin")
        assertTrue("${all()}", has("Choose a 4-digit PIN"))
        // The pad stands in a window of its own. Robolectric gives such a window no focus, so its digits are pressed by name.
        repeat(2) { for (d in "1234") click("$d", 200); settle(800) }
        assertTrue("kept as a hash", graph.settings.kidsPin.isNotEmpty() && "1234" !in graph.settings.kidsPin)
        assertTrue(graph.settings.doorAsked)
        graph.store.profile = alex
        assertTrue("one PIN for every child on this television", graph.settings.kidsPin.isNotEmpty())
    }

    @Test fun aGrownUpsOwnKidsModeIsNotAskedThere() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Main()); settle(1500)
        assertFalse("${all()}", has("What stops"))
    }

    @Test fun aChildsListIsTheSavedTitlesAlone() {
        runBlocking { assertTrue("a grown-up's list holds titles from outside", graph.catalog.watchlistTitlesOn()) }
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        runBlocking { assertFalse(graph.catalog.watchlistTitlesOn()); assertTrue(graph.catalog.watchlistTitles().isEmpty()) }
        show(Route.Main(Tab.MyList)); settle(1500); snap("kids-lock-list")
        assertTrue("${all()}", listOf("Not on server", "Watched", "Not interested", "Requests", "Sort").none { w -> all().any { it == w } })
    }

    @Test fun aResultSaysWhichOneItIs() {
        assertEquals("2023 · Film · 2h 36m", whichOne(Item(id = "m", type = "movie", title = "Meridian", year = 2023, runtime = 156)))
        assertEquals("2019 · Series", whichOne(Item(id = "s", type = "series", title = "Meridian", year = 2019)))
    }
}
