package app.aurora.phone

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.look.Looks
import app.aurora.touch.KidsMode
import app.aurora.touch.Prefs
import app.aurora.touch.design.Look
import app.aurora.touch.design.Palette
import app.aurora.touch.design.Worn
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The six looks and the five places for children, on every main screen. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class LooksBase(private val device: String) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun fresh() { app.aurora.touch.clearTheTable(); wear("aurora") }
    @After fun away() { wear("aurora"); app.aurora.touch.clearTheTable() }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun shows(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    private val tall = hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)
    private fun find(t: String) { if (!shows(hasText(t))) rule.onAllNodes(tall).onLast().performScrollToNode(words(t)); rule.waitForIdle() }
    private fun wear(id: String) = rule.runOnUiThread { Prefs.chooseLook(id) }
    private fun into(who: String, then: String) {
        waitFor("Try the demo library"); tap("Try the demo library")
        waitFor(who); tap(who); waitFor(then)
    }
    private fun snap(name: String) {
        rule.waitForIdle()
        repeat(3) { Thread.sleep(120); rule.mainClock.advanceTimeBy(400); rule.waitForIdle() }
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/looks/$device-$name.png")
    }
    private fun everyLook(page: String) = Looks.adults.forEach { wear(it.id); snap("$page-${it.id}") }

    @Test fun homeAndTitlePage() {
        into("Alex", "Continue watching")
        everyLook("home")
        // Each look sets the page anew, so each one is scrolled to its rows: one scroll before them all left every picture at the top.
        val rows = hasText("Top rated for you")
        Looks.adults.forEach {
            wear(it.id); rule.waitForIdle()
            rule.onAllNodes(tall).onFirst().performScrollToNode(rows)
            snap("rows-${it.id}")
            assertTrue("${it.id}: the row is seen", rule.onAllNodes(rows).fetchSemanticsNodes().any { n -> n.boundsInRoot.height > 0f && n.boundsInRoot.top > 0f })
        }
        rule.onAllNodes(tall).onFirst().performScrollToIndex(0)
        tap("Films"); waitFor("Genres"); everyLook("films"); tap("Home");
        val hero = hasContentDescription("Meridian", substring = true) and hasClickAction()
        // A phone's big picture opens the film. A tablet's has a button for it.
        if (shows(hero)) rule.onAllNodes(hero).onLast().performSemanticsAction(SemanticsActions.OnClick) else tap("More info")
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_000)
        if (!shows(words("Rate")) && shows(words("Details"))) tap(hasText("Details"))
        everyLook("title")
    }

    @Test fun searchYouAndSettings() {
        into("Alex", "Continue watching")
        tap("Search"); waitFor("Browse by genre"); everyLook("search")
        rule.place("You", "Switch profile"); everyLook("you")
        find("Settings"); tap(hasText("Settings")); waitFor("Search settings"); everyLook("settings")
        rule.onAllNodes(tall).onFirst().performScrollToNode(hasText("Look") and hasClickAction()); tap(hasText("Look"))
        waitFor("Picture House"); everyLook("chooser")
        wear("aurora")
        rule.onAllNodes(hasContentDescription("Daylight", substring = true) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals("a tap wears it at once", "daylight", Look.now.spec.id)
        assertTrue("the film's page keeps its lights down", !Look.stage.light)
    }

    @Test fun childrensPlaces() {
        into("Kids", "Hi, Kids!")
        for (p in Looks.little) { rule.runOnUiThread { Prefs.chooseKidsLook(p.id) }; snap("kids-${p.id}") }
        tap("Films"); waitFor("Cartoons")
        for (p in Looks.little) { rule.runOnUiThread { Prefs.chooseKidsLook(p.id) }; snap("kids-films-${p.id}") }
        tap("Home"); waitFor("Hi, Kids!")
        tap("Change the place"); waitFor("Where shall we go?")
        snap("kids-places")
        tap(hasContentDescription("Under the sea", substring = true) or hasContentDescription(Looks.little[1].name, substring = true))
        assertEquals("a tap takes the child there", Looks.little[1].id, Look.now.spec.id)
        assertTrue(KidsMode.on)
        rule.runOnUiThread { Prefs.chooseKidsLook("night") }
    }
    /** From eight to twelve: pictures of their own, on Home, among the rows, on Films, a title's page and in the chooser, and no nursery words. */
    @Test fun olderChildrensPlaces() {
        into("Kids", "Hi, Kids!")
        rule.runOnUiThread { Prefs.chooseKidsLevel("older") }; rule.waitForIdle()
        for (p in Looks.older) { rule.runOnUiThread { Prefs.chooseKidsLook(p.id) }; snap("older-${p.id}"); assertEquals(p.id, Look.now.spec.id) }
        tap("Change the place"); waitFor("Pick your look"); snap("older-places")
        assertTrue("no sweet shop at eleven", !shows(words("Sweet Shop")))
        rule.runOnUiThread { Prefs.chooseKidsLevel("kids"); Prefs.chooseKidsLook("night") }
    }

    /** A drawn face beside the name: chosen with one tap, worn on Home at once, and taken off again. */
    @Test fun aFaceIsChosenAndTakenOff() {
        into("Kids", "Hi, Kids!")
        tap("Change my picture"); waitFor("Who are you today?"); snap("faces-letter")
        assertTrue("the letter stands until a face is chosen", !shows(words("Use my letter instead")))
        for (f in app.aurora.silo.look.DrawnFaces.all) assertTrue(f.name, shows(words(f.name)))
        tap("Fox"); waitFor("Fox, in use"); snap("faces-fox")
        assertEquals(listOf("fox"), Prefs.faces.values.toList())
        tap("Back"); waitFor("Hi, Kids!"); snap("faces-home")
        tap("Change my picture"); waitFor("Use my letter instead"); tap("Use my letter instead")
        assertTrue(Prefs.faces.isEmpty())
    }
}

@Config(qualifiers = "w411dp-h914dp-xhdpi", sdk = [34])
class PhoneLooksTest : LooksBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletLooksTest : LooksBase("tablet")

/** Every look reads: its words stand out from its grounds as the accessibility rules ask. */
class LookContrastTest {
    private fun ratio(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f) }
    private val worn: List<Palette> = (Looks.adults + Looks.children).flatMap { listOf(Look.of(it), Look.of(Looks.onStage(it), Worn.Stage)) }

    @Test fun wordsReadOnEveryGround() {
        val bad = ArrayList<String>()
        for (p in worn) for ((name, ground) in listOf("ground" to p.ground, "surface" to p.surface)) for ((what, ink) in listOf("ink" to p.ink, "inkDim" to p.inkDim, "muted" to p.muted)) {
            val r = ratio(ink, ground); if (r < 4.5f) bad += "${p.spec.id} $what on $name: $r"
        }
        for (p in worn) { val r = ratio(p.onMain, p.main); if (r < 4.5f) bad += "${p.spec.id} the button's word: $r" }
        for (p in worn) { val r = ratio(p.onAccent, p.accent); if (r < 4.5f) bad += "${p.spec.id} the word on the accent: $r" }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun filmsAreNeverWatchedInDaylight() { for (s in Looks.adults + Looks.children) assertFalse(s.id, Looks.onStage(s).light) }
}
