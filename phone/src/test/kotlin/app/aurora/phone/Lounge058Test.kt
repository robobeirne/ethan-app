package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.silo.CatalogQuery
import app.aurora.silo.DemoCatalog
import app.aurora.silo.HistoryWatch
import app.aurora.silo.Item
import app.aurora.silo.lounge.Almanac
import app.aurora.touch.LoungeTwo
import app.aurora.touch.clearTheTable
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The steps the Lounge's three newer pages share: into the demo, to a door of the Lounge, and a picture of what stands there. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class Lounge058Steps(protected val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() = clearTheTable()
    @After fun away() { clearTheTable(); Almanac.now = { app.aurora.silo.today() }; LoungeTwo.historySource = null }

    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun shows(t: String) = shows(words(t))
    protected fun waitFor(m: SemanticsMatcher) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(m, 15_000) }
    protected fun waitFor(t: String) = waitFor(words(t))
    protected fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    protected fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    protected fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    protected fun snap(name: String) { rule.mainClock.advanceTimeBy(800); rule.waitForIdle(); rule.hung(); rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$name.png") }
    /** Brings [m] into view in whichever list of the page holds it, once the page has it. */
    protected fun find(m: SemanticsMatcher, within: Long = 10_000) {
        val end = System.currentTimeMillis() + within
        while (!shows(m) && System.currentTimeMillis() < end) {
            for (i in rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices) { if (shows(m)) return; runCatching { rule.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(m) }; rule.waitForIdle() }
            Thread.sleep(50); rule.mainClock.advanceTimeBy(100)
        }
    }
    /** Home, from wherever the test stands, scrolled to the rows under the ones that carry on. */
    protected fun home() {
        // The door itself, and no switch whose name ends in Home.
        val door = SemanticsMatcher("the Home door") { n ->
            (n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).any { it == "Home" || it.startsWith("Home, ") }
        } and hasClickAction() and !SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        repeat(4) {
            rule.onAllNodes(door).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            repeat(10) { rule.waitForIdle(); Thread.sleep(50); rule.mainClock.advanceTimeBy(200) }
            find(words("Top picks for you"), 3_000)
            if (shows("Top picks for you")) return
        }
        waitFor("Top picks for you")
    }
    protected fun into() { waitFor("Try the demo library"); tap("Try the demo library"); waitFor("Alex"); tap("Alex"); waitFor("Continue watching") }
    protected fun hub() {
        if (device != "tablet") { rule.place("You", "Switch profile"); tap(words("The Lounge")) } else rule.place("Lounge", "Tonight")
        waitFor("Movie Night")
    }
    protected fun lounge(name: String) { hub(); tap(hasContentDescription(name, substring = true)) }
    protected fun films(): List<Item> = kotlinx.coroutines.runBlocking { DemoCatalog(latencyMs = 0).query(CatalogQuery(type = "movie", limit = 60)).items }
    protected fun Item.on(iso: String) = copy(watch = HistoryWatch(id, iso, durationSeconds ?: 0.0, true))
}

/** Weekly quests on a phone and a tablet. */
abstract class Quests058Base(device: String) : Lounge058Steps(device) {
    @Before fun week() { Almanac.now = { LocalDate(2027, 1, 6) } }

    @Test fun theWeekShowsThreeQuestsWithTitlesThatWouldDoThem() {
        LoungeTwo.historySource = { emptyList() }
        into(); hub()
        waitFor("3 quests this week")
        rule.onAllNodes(hasContentDescription("Six Degrees", substring = true)).onFirst().performScrollTo(); rule.waitForIdle()
        snap("lounge-doors")
        tap(hasContentDescription("Quests", substring = true))
        waitFor("4 Jan to 10 Jan. 0 of 3 done.")
        assertTrue("no stamps yet", shows("No stamps yet"))
        assertTrue("each quest says how far along it is", rule.onAllNodes(words("0 of ")).fetchSemanticsNodes().size >= 3)
        assertTrue("and offers titles", shows("Any of these would do it"))
        snap("quests-week")
    }

    @Test fun aWeekOfFilmsTicksTheQuestsAndStampsTheWeek() {
        // Every film of the shelf, watched on the Tuesday: whatever the week asks for is among them.
        val all = films()
        LoungeTwo.historySource = { all.map { it.on("2027-01-05T12:00:00Z") } }
        into(); lounge("Quests")
        waitFor("All three done: the week is stamped.")
        assertTrue(shows("1 stamp so far"))
        assertTrue("a done quest names what did it", shows("Done with"))
        assertFalse(shows("0 of "))
        snap("quests-stamped")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneQuests058Test : Quests058Base("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletQuests058Test : Quests058Base("tablet")

/** "On this day" on Home, in the Lounge and in Settings. */
abstract class OnThisDay058Base(device: String) : Lounge058Steps(device) {
    @Before fun day() { Almanac.now = { LocalDate(2028, 3, 8) } }

    private fun film(title: String) = films().first { it.title == title }

    @Test fun homeHasTheRowAndItsPageShowsTheDayAndWhatWasWatched() {
        LoungeTwo.historySource = { listOf(film("Glass Orchard").on("2027-03-08T12:00:00Z"), film("Northbound").on("2025-03-08T12:00:00Z")) }
        into()
        home()
        assertTrue("the row stands on Home", shows(hasText("On this day") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
        snap("onthisday-home")
        lounge("On This Day")
        waitFor("Released 10 years ago today")
        assertTrue("the day is named", shows("Wednesday 8 March"))
        assertTrue(shows("Also released on this day"))
        assertTrue("the round year's film leads", shows("Ninefold"))
        snap("onthisday-page")
        find(words("A year ago")); waitFor("A year ago")
        assertTrue(shows("Glass Orchard"))
        find(words("Also this week"))
        snap("onthisday-watched")
    }

    @Test fun switchedOffInSettingsTheRowLeavesHome() {
        LoungeTwo.historySource = { emptyList() }
        into(); home()
        assertTrue("the row stands on Home", shows(hasText("On this day") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
        rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        find(hasText("Home screen")); waitFor("Home screen"); tap(hasText("Home screen")); rule.waitForIdle()
        // The page settles first: it opens at its top once its rows have come.
        repeat(8) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
        val row = hasText("On this day") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        val off = row and SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off)
        // A wide page may draw itself again as its rows come: look for the switch until the press lands.
        var tries = 0
        while (!shows(off) && tries++ < 6) {
            find(row)
            runCatching { rule.onAllNodes(row).onFirst().performSemanticsAction(SemanticsActions.OnClick) }
            repeat(4) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            find(row, 3_000)
        }
        waitFor(off)
        snap("onthisday-setting")
        find(row, 3_000)
        assertTrue("the switch stays off", shows(off))
        // Off, the rows sheet is as it was: the row is not listed.
        find(words("Which rows Home shows")); tap(words("Which rows Home shows")); waitFor("Tap a row to hide it")
        assertFalse("off in Settings, it is not among the rows", shows("On this day, shown") || shows("On this day, hidden"))
        rule.onAllNodes(hasContentDescription("Close") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        rule.waitUntil(8_000) { rule.waitForIdle(); !shows("Tap a row to hide it") }
        home()
        assertFalse("switched off, the row is gone", shows(hasText("On this day") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
    }

    @Test fun theRowIsHiddenAmongHomesRowsLikeAnyOther() {
        LoungeTwo.historySource = { emptyList() }
        into()
        rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        find(hasText("Home screen")); waitFor("Home screen"); tap(hasText("Home screen")); rule.waitForIdle()
        find(words("Which rows Home shows")); tap(words("Which rows Home shows")); waitFor("Tap a row to hide it")
        waitFor("On this day, shown")
        snap("onthisday-rows")
        tap(hasContentDescription("On this day, shown")); waitFor("On this day, hidden")
        rule.onAllNodes(hasContentDescription("Close") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        waitFor("Home rows changed")
        rule.waitUntil(8_000) { rule.waitForIdle(); !shows("Tap a row to hide it") }
        // Hidden as any row is hidden: its setting stays on, so the sheet still lists it to be shown again.
        val row = hasText("On this day") and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)
        find(row); waitFor(row and SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        home()
        assertFalse("hidden among the rows, it is off Home", shows(hasText("On this day") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneOnThisDay058Test : OnThisDay058Base("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletOnThisDay058Test : OnThisDay058Base("tablet")

/** Six degrees: the day's puzzle, two actors picked by name, and a pair too far apart. */
@OptIn(ExperimentalTestApi::class)
abstract class SixDegrees058Base(device: String) : Lounge058Steps(device) {
    // The day's pair follows the date: one day for every run.
    @Before fun day() { Almanac.now = { LocalDate(2027, 1, 6) } }

    private fun pick(place: String, typed: String, name: String) {
        tap(words(place)); waitFor(if (place.startsWith("First")) "Pick the first actor" else "Pick the second actor")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput(typed)
        // The sheet lies over the page, whose own row of faces may hold the same name: the sheet's is the last.
        rule.waitUntil(15_000) { rule.waitForIdle(); rule.onAllNodes(hasContentDescription(name) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(hasContentDescription(name) and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        rule.waitUntil(8_000) { rule.waitForIdle(); !shows("Pick the ") }
    }

    @Test fun thePuzzleOfTheDayStandsReadyAndItsAnswerIsOneTapAway() {
        into(); lounge("Six Degrees")
        waitFor("Show the answer"); waitFor("puzzle: Link ")
        snap("six-puzzle")
        tap("Show the answer")
        waitFor("Linked in ")
        snap("six-answer")
    }

    @Test fun twoActorsArePickedByNameAndLinkedThroughThreeTitles() {
        into(); lounge("Six Degrees")
        waitFor("Show the answer")
        tap(words("First actor")); waitFor("Pick the first actor"); snap("six-picker")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("seo")
        rule.onAllNodes(hasContentDescription("Mi-rae Seo") and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
        rule.waitUntil(8_000) { rule.waitForIdle(); !shows("Pick the ") }
        pick("Second actor", "rui", "Rui Andrade")
        waitFor("Ready when you are.")
        tap("Find the link")
        waitFor("Linked in 3 steps.")
        assertTrue("said in plain words", shows("Mi-rae Seo was in Hanul with Yusuf Tan, who was in Ice Road with Ove Halvorsen, who was in The Long Field with Rui Andrade."))
        snap("six-chain")
        // A title of the chain opens its page, and Back shows the chain again.
        tap(hasContentDescription("was in Ice Road", substring = true)); waitFor("Rate")
        back(); waitFor("Linked in 3 steps.")
    }

    @Test fun aPairTooFarApartSaysSoInPlainWords() {
        into(); lounge("Six Degrees")
        waitFor("Show the answer")
        pick("First actor", "seo", "Mi-rae Seo")
        pick("Second actor", "fontaine", "Léa Fontaine")
        tap("Find the link")
        waitFor("No link found within 4 steps on this shelf")
        assertTrue("and how far it looked", shows("Looked at "))
        snap("six-none")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSixDegrees058Test : SixDegrees058Base("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSixDegrees058Test : SixDegrees058Base("tablet")
