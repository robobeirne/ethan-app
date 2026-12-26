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
        graph.store.profile = child; graph.settings.kidsMode = "auto"; graph.settings.kidsPin = ""; graph.settings.pinOffered = true; graph.settings.leftBySum = false
        graph.store.profile = alex; graph.settings.kidsMode = "auto"; graph.grownUp = false; graph.kidsChanged()
    }

    @Test fun noKeyLeadsBackFromAChildsProfileToAGrownUps() {
        show(Route.Main(Tab.You)); settle(1500); click("Kids", 2500)
        assertEquals("the child is watching", "p4", graph.store.profile?.id)
        assertFalse("no offer to undo: ${all()}", has("press Menu"))
        assertTrue("the way out has the name it has in the menu: ${all()}", has("“Grown-ups” in the menu"))
        keys(listOf(Key.Back), 800); keys(listOf(Key.Menu), 900)
        assertEquals("and Menu does not take it back", "p4", graph.store.profile?.id)
    }

    @Test fun aChildsFirstVisitIsNeverAskedForAPin() {
        graph.store.profile = child; graph.kidsChanged()
        show(Route.Main()); settle(1500)
        assertFalse("${all()}", has("A PIN") || has("What stops"))
    }

    /** Who stands here has answered the sum, and that may be the child: a PIN chosen now could shut the grown-ups out. */
    @Test fun behindTheSumNoPinIsOfferedNorChosen() {
        graph.store.profile = child; graph.kidsChanged(); graph.grownUp = true
        show(Route.KidsSetup); settle(1500); snap("kids-lock-setup")
        assertFalse("nothing is asked: ${all()}", has("What stops a child leaving") || has("Choose a PIN"))
        click("Grown-ups’ door", 1200)
        assertFalse("and the tile opens no pad: ${all()}", has("Choose a PIN") || has("4-digit"))
        assertTrue("it says where: ${all()}", has("outside Kids mode"))
        assertTrue(graph.settings.kidsPin.isEmpty())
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
