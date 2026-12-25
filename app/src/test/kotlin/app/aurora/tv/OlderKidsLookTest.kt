package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import app.aurora.silo.look.DrawnFaces
import app.aurora.silo.look.Looks
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The four places made for a child of eight to twelve: what each of their pages shows, and that no nursery is left in them. */
abstract class OlderPlace(private val id: String) : ScreensBase() {
    private fun wear() { graph.settings.kidsMode = "on"; graph.settings.kidsLevel = "older"; graph.settings.kidsLook = id; graph.kidsChanged() }

    @Test fun homeOpensOnThePicture() {
        wear(); show(Route.Main(Tab.Home)); settle(1500)
        assertEquals(id, Look.now.id); snap("270-$id-home")
        keys(listOf(Key.DirectionDown, Key.DirectionRight), 900); snap("271-$id-rows")
    }
    @Test fun aFilmsPageAndTheLists() {
        wear(); show(Route.Details("kf0")); settle(1500); snap("272-$id-film")
    }
    @Test fun theFilmsPage() { wear(); show(Route.Main(Tab.Films)); settle(1500); snap("273-$id-films") }
    @Test fun myList() { wear(); show(Route.Main(Tab.MyList)); settle(1500); snap("274-$id-list") }
}
class OnStageTest : OlderPlace("concert") // @Test @Test
class MatchDayTest : OlderPlace("pitch") // @Test @Test
class LevelUpTest : OlderPlace("blocks") // @Test @Test
class HeroCityTest : OlderPlace("city") // @Test @Test

class OlderKidsChooserTest : ScreensBase() {
    private fun has(text: String) = rule.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** An eleven-year-old is not asked where to go, and is not offered the sweet shop. */
    @Test fun theChooserOffersTheirOwnPlaces() {
        graph.settings.kidsMode = "on"; graph.settings.kidsLevel = "older"; graph.kidsChanged()
        show(Route.Looks(true)); settle(2000); snap("275-older-places")
        assertTrue(has("Pick your look")); for (l in Looks.older) assertTrue(l.name, has(l.name)); assertFalse(has("Sweet Shop"))
    }

    /** A child puts a drawn face beside their name, sees it at once, and takes it off again. */
    @Test fun aFaceIsChosenAndTakenOff() {
        graph.settings.kidsMode = "on"; graph.settings.kidsLevel = "older"; graph.settings.kidsLook = "pitch"; graph.kidsChanged()
        val me = graph.store.profile!!.id
        show(Route.Faces); settle(2000); snap("276-faces")
        for (f in DrawnFaces.all) assertTrue(f.name, has(f.name)); assertFalse(has("Use my letter instead"))
        // The singer, then two to the right: the dancer.
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter), 600)
        assertEquals("dancer", graph.settings.drawn[me])
        assertEquals("it is still worn after a restart", "dancer", Settings(rule.activity.applicationContext.getSharedPreferences(Brand.KEY + "-settings", android.content.Context.MODE_PRIVATE)).drawn[me])
        graph.settings.draw(me, null)
        assertTrue(graph.settings.drawn.isEmpty())
    }

    @Test fun theProfilesShowTheirFaces() {
        graph.settings.look = "aurora"; graph.dress()
        graph.settings.draw(graph.store.profile!!.id, "fox"); show(Route.Profiles); settle(2500); snap("277-picker")
        graph.settings.draw(graph.store.profile!!.id, null)
    }
}
