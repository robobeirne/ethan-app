package app.aurora.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.components.cutAbove
import app.aurora.tv.ui.components.lightUnder
import app.aurora.tv.ui.components.stillHere
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.Look
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** The ninth round of the beauty audit: what can be measured of it. */
@OptIn(ExperimentalTestApi::class)
class RoundNineLookTest : UseBase() {
    @After fun calm() { Lift.strained = false; Lift.aloft = false; graph.settings.look = "aurora"; graph.settings.kidsMode = "off"; graph.settings.simpleMode = false; Look.film = false; Look.stage = false; Look.child(null) }
    private fun wear(id: String) { graph.settings.look = id; graph.dress() }
    private val d get() = rule.activity.resources.displayMetrics.density
    private fun boxes(t: String, part: Boolean = false): List<Rect> = rule.onAllNodes(hasText(t, part) or hasContentDescription(t, part), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.width > 0 && it.height > 0 }

    @Test fun theRowMakersButtonStandsInsideTheSafeEdgeOnePressFromAnyRule() {
        show(Route.RowMaker(0))
        val b = boxes("Add this row to Home").first()
        assertTrue("$b", b.bottom / d <= 540 - 27 && b.right / d <= 960 - 48)
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionRight), 400)
        assertEquals("Add this row to Home", focusedLabel())
        keys(listOf(Key.DirectionLeft), 400)
        assertFalse("and back among the rules", focusedLabel() == "Add this row to Home")
    }

    @Test fun whoseSettingsStandClearOfTheTitleAndOfTheList() {
        show(Route.Main(Tab.Settings))
        val whose = boxes("For Alex").first(); val find = boxes("Find a setting").first()
        assertTrue("air over the list: $whose $find", (find.top - whose.bottom) / d >= 12)
        assertTrue("the last group keeps inside the safe edge", boxes("About and updates").maxOf { it.bottom } / d <= 540 - 27)
    }

    /** One treatment in every look: on the line of the tabs, under the buttons, off the picture. */
    @Test fun theSagaRoadStandsDownWithTheTabs() {
        show(Route.Details("m0"))
        for (l in listOf("aurora", "noir", "classic", "daylight")) {
            rule.runOnUiThread { wear(l) }; settle(1500)
            val road = boxes("Open the road", part = true).first(); val more = boxes("More").first(); val tab = boxes("Details").first()
            assertTrue("$l: clear of the buttons: $road $more", road.top >= more.bottom + 8 * d)
            assertTrue("$l: on the line of the tabs: $road $tab", abs(road.center.y - tab.center.y) <= 6 * d)
            assertTrue("$l: clear of the tabs, inside the margin: $road $tab", road.left >= tab.right + 16 * d && road.right / d <= 912.5f)
        }
    }

    @Test fun skipIntroClosesRoundItsWords() {
        show(Route.Player(PlayRequest("s0e1x2", startAt = 40.0))); settle(1000)
        keys(listOf(Key.DirectionDown), 900)
        val rest = boxes("Skip intro").maxOf { it.width }
        keys(listOf(Key.DirectionUp), 1200)
        assertEquals("Skip intro", focusedLabel())
        assertTrue("the key's room goes with the key: $rest, ${focused().first()}", focused().first().width < rest - 30 * d)
    }

    @Test fun theStoryStandsUnderTheEpisodeItTellsOf() {
        show(Route.Player(PlayRequest("s0e1x4", startAt = 900.0)))
        keys(listOf(Key.DirectionDown, Key.DirectionRight, Key.DirectionRight, Key.DirectionRight, Key.Enter), 2500)
        repeat(4) {
            assertEquals("${focusedLabel()} rests on the margin", 84f, focused().first().left / d, 2f)
            keys(listOf(Key.DirectionRight), 900)
        }
    }

    @Test fun simpleModesCardsKeepTheMargins() {
        graph.settings.simpleMode = true
        rule.setContent { AuroraRoot(graph) }; settle()
        val first = boxes("Play ", part = true).filter { it.width / d > 200 }.groupBy { it.top }.values.first().sortedBy { it.left }
        assertTrue("three whole cards: $first", first.count { it.left / d >= 83 && it.right / d <= 912.5f } == 3)
    }

    /** The page keeps its own look until the film has covered it. */
    @Test fun aPageOnPaperChangesNothingUntilTheFilmCoversIt() {
        wear("daylight"); show(Route.Details("m3")); val before = Look.film
        rule.mainClock.autoAdvance = false
        rule.onRoot().performKeyInput { pressKey(Key.Enter) }
        rule.mainClock.advanceTimeBy(150)
        assertEquals("while it shows", before, Look.film)
        rule.mainClock.autoAdvance = true; settle(1500)
        assertTrue("and then it is a film's", Look.film)
    }

    @Test fun aListFadesByWhatHasGoneAndNeverWhatStandsWhole() {
        val list = LazyListState()
        rule.setContent { Box(Modifier.fillMaxSize()) { LazyColumn(state = list) { items(20) { Box(Modifier.fillMaxWidth().height(100.dp)) } } } }
        fun at(px: Int): Float { rule.runOnUiThread { kotlinx.coroutines.runBlocking { list.scrollToItem(1, px) } }; rule.waitForIdle(); return list.cutAbove(56f) }
        assertEquals("whole at the top", 0f, at(0), 0f)
        assertEquals("a few points gone", 6f, at(6), 0f)
        assertEquals("well on its way", 56f, at(90), 0f)
        assertEquals("its last points: the next row is not touched", 8f, at((100 * d).toInt() - 8), 1f)
    }

    /** Only what is bright and stands under the lettering is held back. */
    @Test fun theMoonBehindTheTitleIsFound() {
        fun sky(mx: Float, my: Float, ground: Float = 0.12f) = FloatArray(24 * 14) { i -> if (hypot(i % 24 + 0.5f - mx, i / 24 + 0.5f - my) < 1.4f) 0.8f else ground }
        val under = lightUnder(sky(9f, 5f), 24, 14)
        assertTrue("shaded where it stands", under.veil > 0.4f && abs(under.x - 9f / 24) < 0.05f && abs(under.y - 5f / 14) < 0.06f)
        assertEquals("a moon on the right is the picture's", 0f, lightUnder(sky(19f, 4f), 24, 14).veil, 0f)
        assertEquals("a dark picture is left alone", 0f, lightUnder(sky(40f, 40f), 24, 14).veil, 0f)
    }

    @Test fun theLightsGoDownWithoutMovingThePage() {
        val live = setOf("main", "details:m3")
        assertEquals(Lift.Turn.Lights, Lift.turn("details:m3", "player:m3", live))
    }

    @Test fun aRowLeavesAsOneAndAStripStoodOnStaysWhole() {
        assertEquals("a row at rest, the air over its heading gone", 1f, stillHere(gone = 20f, left = 88f), 0f)
        assertTrue("a row on its way out is thinner than it was", stillHere(gone = 85f, left = 74f) in 0.2f..0.8f)
        assertEquals("and gone before its last points are cut", 0f, stillHere(gone = 110f, left = 49f), 0f)
        assertEquals("two strips in one row: the second one stood on is all there", 1f, stillHere(gone = 180f, left = 138f), 0f)
    }
}
