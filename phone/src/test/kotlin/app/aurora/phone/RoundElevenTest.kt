package app.aurora.phone

import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.autofill.FillableData
import androidx.compose.ui.autofill.createFromText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import app.aurora.touch.KidsMode
import app.aurora.touch.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The grown-ups' door: nothing answers for them, and nothing they left open stays open. */
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class RoundElevenDoorTest : TenServer() {
    private fun filled(): List<Boolean> = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map { n ->
        n.config.getOrNull(SemanticsProperties.ContentDataType) != ContentDataType.None && n.config.getOrNull(SemanticsActions.OnFillData)?.action?.invoke(FillableData.createFromText("right")!!) == true
    }

    /** A password the device keeps would open the door for whoever holds it. */
    @Test fun nothingFillsThePasswordIn() {
        start("kids"); waitFor("Grown-ups"); tap("Grown-ups"); answerTheSum(); tap(words("Use the Silo password")); waitFor("Your Silo password")
        assertEquals(listOf(false), filled().distinct())
    }

    @Test fun norAtAChildsEndedSignIn() { session.accessToken = null; start("kids"); waitFor("Password of sam"); assertEquals(listOf(false), filled().distinct()) }

    /** A grown-up's own page is filled in as ever. */
    @Test fun aGrownUpsSignInIsFilledIn() { session.accessToken = null; start(); waitFor("Server address"); assertTrue(filled().last()) }

    /** "Sign out?" asked by a grown-up who then put the phone down. */
    @Test fun aQuestionLeftOpenClosesWithTheDoor() {
        session.profile = null; start("kids", silent = true, pin = "2468"); await("Your server isn’t answering")
        tap("Sign out"); waitFor("Enter the PIN"); digits("2468"); waitFor("You need your Silo name")
        leave(); gone("You need your Silo name"); assertEquals("t", session.accessToken)
    }

    /** On one profile a grown-up's own searches stay theirs. */
    @Test fun aChildSeesNoGrownUpsSearches() {
        kept["search.recent.p1"] = "the long goodbye"; start("kids"); waitFor("Hi, Sam!"); tap(hasContentDescription("Search")); waitFor(hasSetTextAction()); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertFalse(shows(words("the long goodbye")))
    }

    /** What is offered has something behind it. */
    @Test fun aChildsSearchOffersNoGenreOfGrownUps() {
        start("kids"); waitFor("Hi, Sam!"); tap(hasContentDescription("Search")); waitFor(hasSetTextAction()); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        for (w in listOf("Horror", "Crime", "Thriller", "War")) assertFalse(w, shows(hasText(w)))
        type("horr"); rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle(); assertFalse(shows(hasText("Horror")))
    }
}

/** Words that stand whole, on every shape of window. */
abstract class RoundElevenBase(device: String) : RoundTenUseBase(device) {
    private fun lines(m: SemanticsMatcher): TextLayoutResult = ArrayList<TextLayoutResult>().also { l ->
        rule.onAllNodes(m and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(l) }
    }.first()
    protected fun whole(text: String, most: Int = 1) { val r = lines(hasText(text)); assertFalse("\"$text\" is cut", r.hasVisualOverflow); assertTrue("\"$text\" on ${r.lineCount} lines", r.lineCount <= most) }

    /** Everything on an episode's menu is read to its end, words before notes. */
    @Test fun anEpisodesMenuSaysItsWordsWhole() {
        into(); openSeries()
        val dots = SemanticsMatcher("an episode's dots") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Options for") && "Season" !in it && "Fernhill" !in it } == true }
        find(hasText("Season 2") and hasClickAction()); tap(hasText("Season 2"));
        val later = dots and hasContentDescription("S2", substring = true); find(later); waitFor(later); tap(later); waitFor("Mark as watched"); shot("episode-menu")
        inReach("Mark as watched")
        for (w in listOf("Play", "Start again", "Mark as watched", "Mark all before this as watched")) if (shows(hasText(w))) whole(w, if (w.length > 26) 2 else 1)
        assertTrue("its note too", !shows(hasText("Mark all before this as watched")) || shows(hasText("Season 1", substring = true)))
    }
    /** What a menu is for is in view as it opens, not below the edge. */
    protected fun inReach(word: String) {
        val b = boxes(hasText(word)).maxOf { it.bottom }; val foot = rule.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
        assertTrue("\"$word\" ends at $b of $foot", b <= foot)
    }
    protected fun openSeries() { tap("Series"); waitFor("Genres"); val card = hasContentDescription("Fernhill", substring = true) and !hasContentDescription("Options", substring = true) and hasClickAction()
        find(card); tap(card); waitFor("Rate"); rule.waitForIdle() }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundElevenTest : RoundElevenBase("phone")

/** On its side there is no room for a face and a whole name in one line: the names stand under the faces. */
@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class SideRoundElevenTest : RoundElevenBase("side") {
    @Test fun aCardsMenuOpensWithSomethingToDo() {
        into(); tap("Films"); waitFor("Genres"); tap(hasText("All films")); val dots = hasContentDescription("Options for", substring = true) and hasClickAction()
        find(dots); tap(dots); waitFor("Play"); shot("card-menu"); inReach("Play")
    }
    @Test fun theCastHasWholeNames() {
        into(); openSeries(); if (shows(hasText("Cast") and hasClickAction())) tap(hasText("Cast")) else find(hasText("Cast"))
        rule.waitForIdle(); shot("cast")
        val names = rule.onAllNodes(hasContentDescription("Noor", substring = true) or hasText("Noor", substring = true), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }
        names.distinct().forEach { whole(it, 2) }
    }
}

/** A tablet held upright: the film's name clears the page's own name and its tabs, and episodes have a line to themselves. */
@Config(qualifiers = "w800dp-h1280dp-port-xhdpi", sdk = [34])
class UprightRoundElevenTest : RoundElevenBase("upright") {
    private fun clears(tab: String, name: String) {
        // The film arrives after the tabs: a busy machine measured the page before its Play stood there.
        val start = (hasText("Play") or hasText("Resume")) and hasClickAction()
        waitFor(hasText(tab) and hasClickAction()); waitFor(start); repeat(3) { Thread.sleep(100); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }; shot("head-${name.lowercase()}")
        val foot = boxes(hasText(tab) and hasClickAction()).first().bottom
        val play = boxes(start).minOf { it.top }
        val dp = rule.activity.resources.displayMetrics.density
        // Between the tabs and Play stand the film's name on two lines, its facts and its story.
        assertTrue("$name: ${(play - foot) / dp} dp", (play - foot) / dp >= 200)
    }
    @Test fun aPagesNameAndItsFilmStandApart() { into(); tap("Films"); clears("Featured", "Films"); tap("Series"); clears("Featured", "Series"); tap("Kids"); clears("Series", "Kids") }
    @Test fun anEpisodeHasTheWholeLine() {
        into(); openSeries(); val m = SemanticsMatcher("an episode's dots") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("Options for") && "Season" !in it && "Fernhill" !in it } == true }
        find(m); shot("episodes")
        val dots = boxes(m); assertTrue("${dots.size} episodes in view", dots.size >= 2 && dots.zipWithNext().all { (a, b) -> b.top > a.top + 40 })
    }
}
