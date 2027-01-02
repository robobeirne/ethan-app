package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.tv.ui.components.endsText
import app.aurora.tv.ui.components.remainingEnds
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.RowsMemo
import app.aurora.tv.ui.screens.TonightFacts
import app.aurora.tv.ui.screens.programmeDay
import app.aurora.tv.ui.screens.resumeLead
import app.aurora.tv.ui.screens.tonightBill
import app.aurora.tv.ui.theme.Aurora
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Today
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

/**
 * 0.35: the app's own look. Northern light on every ground, a green accent, Home that opens on
 * the title in progress, tonight's programme under it, and the Classic look kept for good.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class AuroraLookTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        Today.now = { LocalDate.of(2026, 12, 12) }
        Today.clock = { LocalTime.of(20, 15) }
        Look.id = "aurora"
        PagedCache.clear(); RowsMemo.clear()
    }

    @After fun tearDown() {
        Today.now = { LocalDate.now() }; Today.clock = { LocalTime.now() }
        Look.id = "aurora"; RowsMemo.clear()
    }

    private fun show(route: Route, ms: Long = 5000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun keys(k: List<Key>) { k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(400) }; settle(1500) }
    private fun focusedLabel(): String = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: c.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
    }.orEmpty()

    /** The remote's Back, through the activity, as Fire OS delivers it. */
    private fun remoteBack() {
        rule.runOnUiThread {
            val a = rule.activity
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK))
            a.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK))
        }
        settle(3000)
    }

    // ---- The programme, as plain facts ----

    private val film = Item(id = "f1", title = "Harbour Lights", type = "movie", durationSeconds = 6720.0)

    @Test fun tonightsFilmSaysWhenItWouldEnd() {
        val bill = tonightBill(TonightFacts(film = film), LocalDate.of(2026, 6, 3), LocalTime.of(20, 15))
        val b = bill.first()
        assertEquals("film", b.key)
        assertEquals("Harbour Lights", b.name)
        assertTrue(b.line, b.line.contains("1h 52m"))
        assertTrue(b.line, b.line.contains("ends 22:07"))
        assertEquals(Route.Details("f1"), b.route)
    }

    @Test fun theGamesAlwaysStandOnTheBill() {
        val keys = tonightBill(TonightFacts(), LocalDate.of(2026, 6, 3), LocalTime.NOON).map { it.key }
        // The Lounge left the side rail in 0.37: its tile closes the programme.
        assertEquals(listOf("ticket", "night", "quiz", "lounge"), keys)
    }

    @Test fun adventHangsInDecemberUntilTheDoorIsOpened() {
        val day = LocalDate.of(2026, 12, 12)
        val closed = tonightBill(TonightFacts(), day, LocalTime.NOON)
        assertEquals("Door 12", closed.first { it.key == "advent" }.name)
        val opened = tonightBill(TonightFacts(adventOpened = setOf(12)), day, LocalTime.NOON)
        assertFalse(opened.any { it.key == "advent" })
        assertFalse(tonightBill(TonightFacts(), LocalDate.of(2026, 11, 30), LocalTime.NOON).any { it.key == "advent" })
    }

    @Test fun theYearInReviewShowsAtTheTurnOfTheYear() {
        fun year(day: LocalDate) = tonightBill(TonightFacts(watchedThisYear = 41), day, LocalTime.NOON).firstOrNull { it.key == "year" }
        assertEquals("Your 2026", year(LocalDate.of(2026, 12, 20))?.name)
        assertTrue(year(LocalDate.of(2026, 12, 20))!!.line.startsWith("41 titles watched"))
        assertEquals("Your 2026", year(LocalDate.of(2027, 1, 5))?.name)
        assertNull(year(LocalDate.of(2027, 1, 20)))
        assertNull(year(LocalDate.of(2026, 7, 1)))
    }

    @Test fun theDayIsSpelledOut() = assertEquals("Saturday 12 December", programmeDay(LocalDate.of(2026, 12, 12)))

    @Test fun theGreetingFollowsTheHour() {
        assertEquals("Good morning", Today.greeting(LocalTime.of(7, 30)))
        assertEquals("Good afternoon", Today.greeting(LocalTime.of(15, 0)))
        assertEquals("Good evening", Today.greeting(LocalTime.of(21, 0)))
        assertEquals("Still up", Today.greeting(LocalTime.of(1, 0)))
    }

    // ---- Home opens on the title in progress ----

    private fun row(id: String, type: String, vararg items: Item) = HomeSection(id, id, type, items = items.toList())

    @Test fun homeLeadsWithTheFirstTitleInProgress() {
        val half = Item(id = "half", durationSeconds = 6000.0, positionSeconds = 3000.0)
        val rows = listOf(row("top", "top_picks", Item(id = "pick")), row("cw", "continue_watching", half, Item(id = "other")))
        assertEquals("half", resumeLead(rows)?.id)
        assertNull(resumeLead(listOf(row("top", "top_picks", Item(id = "pick")))))
        assertNull(resumeLead(listOf(row("cw", "continue_watching"))))
    }

    @Test fun endTimesAreForTitlesThatCanStartNow() {
        val now = LocalTime.of(21, 0)
        assertEquals("Ends 22:52", endsText(film, now))
        assertNull("a series has no single end", endsText(Item(id = "s", type = "series", durationSeconds = 3000.0), now))
        assertNull("no length, no end", endsText(Item(id = "x", type = "movie"), now))
        val half = film.copy(positionSeconds = 3360.0)
        assertNull("a film in progress says it beside its time left", endsText(half, now))
        assertEquals("56 min left, ends 21:56", remainingEnds(half, now))
    }

    // ---- The sky ----

    @Test fun theCurtainIsBrightAtItsHemAndDarkBelowIt() {
        val light = Aurora.light(seed = 3, hem = 0.30f, sway = 0.085f, waves = 1.15f, reach = 0.40f)
        fun rowMean(y: Int) = (0 until Aurora.W).map { light[y * Aurora.W + it] }.average()
        val hem = (0.22f * Aurora.H).toInt()..(0.40f * Aurora.H).toInt()
        val brightest = hem.maxOf(::rowMean)
        assertTrue("the hem carries light", brightest > 0.15)
        assertTrue("the lower half of the screen stays dark for the page", rowMean((0.62f * Aurora.H).toInt()) < 0.01)
        assertTrue("no value leaves 0 to 1", light.all { it in 0f..1f })
        assertTrue("the sides fade out", light[(0.3f * Aurora.H).toInt() * Aurora.W] < 0.05f)
    }

    @Test fun classicKeepsTheOldRedOnItsLine() {
        val aurora = G.accent
        Look.id = "classic"
        assertNotEquals(aurora, G.accent)
        assertEquals("the old red on the line of progress", androidx.compose.ui.graphics.Color(0xFFE8473B), G.progress)
        assertEquals("its deeper brother on what is on and what starts the film", app.aurora.tv.ui.theme.CLASSIC_RED, G.accent)
        assertEquals("what you stand on is white", androidx.compose.ui.graphics.Color.White, G.focus)
        assertEquals(androidx.compose.ui.graphics.Color.White, G.onAccent)
        assertEquals("on true black", androidx.compose.ui.graphics.Color.Black, G.ground)
    }

    /** With a film on the screen what has focus is white in every look, so the film's own colour stands alone on its line. */
    @Test fun aFilmsPageHasOneColour() {
        try {
            for (l in app.aurora.silo.look.Looks.adults) {
                Look.id = l.id; Look.film = true
                assertEquals(l.id, androidx.compose.ui.graphics.Color.White, G.focus)
                assertEquals(l.id, androidx.compose.ui.graphics.Color(0xFF101114), G.onFocus)
            }
        } finally { Look.film = false }
    }

    /** A side panel lets the page through. Its words still stand 4.5 to 1 or more on the darkest and on the brightest picture under them. */
    @Test fun wordsOnASidePanelReadOnAnyPicture() {
        val black = androidx.compose.ui.graphics.Color.Black; val white = androidx.compose.ui.graphics.Color.White
        for (l in app.aurora.silo.look.Looks.every) {
            val panel = androidx.compose.ui.graphics.Color(l.panel).copy(alpha = 1f)
            val bright = l.light
            for (under in listOf(black, white)) {
                val paper = androidx.compose.ui.graphics.lerp(under, panel, if (bright) app.aurora.tv.ui.components.PAPER else app.aurora.tv.ui.components.NIGHT)
                for (ink in listOf(l.ink, l.inkDim)) assertTrue("${l.id} on $under", app.aurora.tv.ui.theme.contrast(androidx.compose.ui.graphics.Color(ink), paper) >= 4.5f)
            }
        }
    }

    /** A bright look keeps its title pages bright. The player lowers the lights in every look. */
    @Test fun aTitlePageStaysInTheLooksOwnLight() {
        graph.settings.look = "daylight"; Look.id = "daylight"
        show(Route.Details("s0"))
        assertTrue("paper", Look.now.spec.light)
        snap("220-title-daylight")
    }

    // ---- Screens ----

    @Test fun homeOpensOnWhatYouAreWatching() {
        show(Route.Main())
        assertTrue("the billboard says how much is left", (has("min left") && has("ends ")))
        assertEquals("Resume", focusedLabel())
        assertTrue("it says when the title would end", (has("min left") && has("ends ")))
        snap("214-home-aurora")
    }

    @Test fun aPickForYouBringsBackTheServersBillboard() {
        graph.settings.homeOpens = "pick"
        show(Route.Main())
        assertEquals("Play", focusedLabel())
    }

    @Test fun tonightSitsUnderContinueWatchingAndBackReturnsToItsTile() {
        show(Route.Main())
        // 0.47: under both Continue Watching rows, films then series.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight))
        assertTrue(has("Tonight"))
        assertTrue(has("Saturday 12 December"))
        val tile = focusedLabel()
        assertTrue(tile, tile.contains("Tonight’s film", ignoreCase = true) || tile.contains("On air", ignoreCase = true) || tile.contains("Advent", ignoreCase = true))
        snap("215-home-tonight")
        keys(listOf(Key.Enter))
        remoteBack()
        assertEquals(tile, focusedLabel())
    }

    @Test fun tonightCanBeSwitchedOff() {
        graph.settings.tonightStrip = false
        show(Route.Main())
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown))
        assertFalse(has("Saturday 12 December"))
    }

    @Test fun theProfilePickerGreetsYouUnderTheSky() {
        show(Route.Profiles)
        assertTrue(has("Good evening."))
        assertTrue(has("Who’s watching?"))
        snap("216-profiles-aurora")
        keys(listOf(Key.DirectionRight))
        snap("217-profiles-second-light")
    }

    @Test fun flatPagesStandOnTheSky() {
        show(Route.Main(Tab.Settings))
        snap("218-settings-aurora")
    }

    @Test fun classicLookIsStillThere() {
        graph.settings.look = "classic"; Look.id = "classic"
        show(Route.Main())
        assertEquals("Resume", focusedLabel())
        snap("219-home-classic")
    }

    @Test fun everyLookHasADoor() {
        show(Route.Looks(kids = false)); settle(1500)
        listOf("Aurora", "Daylight", "Picture House", "Noir", "Neon", "Classic").forEach { assertTrue(it, has(it)) }
        snap("240-looks")
    }

    @Test fun aChildPicksAPlace() {
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Looks(kids = true)); settle(1500)
        listOf("Bedtime", "Deep Sea", "Outer Space", "Jungle", "Sweet Shop").forEach { assertTrue(it, has(it)) }
        snap("241-places")
    }

    @Test fun theLookIsASetting() {
        show(Route.SettingsPage("interface"))
        assertTrue(has("Look"))
        assertTrue(has("Aurora"))
    }
}
