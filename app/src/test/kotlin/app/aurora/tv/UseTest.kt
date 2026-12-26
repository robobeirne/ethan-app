package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.text.TextLayoutResult
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.player.KeyTip
import app.aurora.tv.ui.player.PlaybackPart
import app.aurora.tv.ui.screens.FIND_SETTING
import app.aurora.tv.ui.theme.Look
import app.aurora.tv.ui.theme.Palette
import app.aurora.tv.ui.theme.TextSize
import app.aurora.tv.ui.theme.contrast
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val R = Key.DirectionRight
private val L = Key.DirectionLeft
private val U = Key.DirectionUp
private val D = Key.DirectionDown
private val OK = Key.Enter

/** What the ease-of-use tests share: the demo with every choice as a new TV has it, and short ways to read the page. */
@OptIn(ExperimentalTestApi::class)
abstract class UseBase : ScreensBase() {
    @Before fun plain() { usual() }
    @After fun leave() { usual(); Toast.message?.let(Toast::hide); rule.runOnUiThread { graph.dress() } }
    private fun usual() {
        graph.settings.textSize = "normal"; graph.settings.strongContrast = false; graph.settings.playbackPart = "Speed"; graph.settings.ownRows = ""
        TextSize.now = TextSize.Normal; Look.strong = false
    }
    /** What stands on the page, words and descriptions. */
    protected fun all(): List<String> = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
        n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    }
    protected fun has(text: String) = all().any { it.contains(text, ignoreCase = true) }
    protected fun click(text: String, after: Long = 900) {
        rule.onAllNodes((hasText(text, substring = true) or hasContentDescription(text, substring = true)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(after)
    }
    /** The texts whose last line ends in dots or whose words run out of their box. */
    protected fun cut(): Set<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
        val got = mutableListOf<TextLayoutResult>()
        rule.runOnUiThread { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(got) }
        got.filter { r -> (r.lineCount == 1 && r.multiParagraph.maxIntrinsicWidth > r.size.width + 1) || r.multiParagraph.didExceedMaxLines || (0 until r.lineCount).any(r::isLineEllipsized) }.map { it.layoutInput.text.text.replace(Regex("\\d"), "0") }
    }.toSet()
    protected fun play(id: String, at: Double, ms: Long = 2500) = rule.setContent { AuroraRoot(graph, Route.Player(PlayRequest(id, startAt = at))) }.also { settle(ms) }
    protected fun hold(key: Key, ms: Long = 900, after: Long = 900) {
        rule.onRoot().performKeyInput { keyDown(key); advanceEventTime(ms); keyUp(key) }; settle(after)
    }
}

/** The player: the sleep timer within reach, the sheet that remembers, the strip that knows what was watched. */
class UsePlayerTest : UseBase() {
    @Test fun theSleepTimerIsFourPressesAway() {
        play("m0", 3000.0)
        keys(listOf(D), 600)
        keys(listOf(L), 600)
        assertEquals("Left of Play is the timer", "Sleep timer", focusedLabel())
        snap("use-bar-sleep")
        keys(listOf(OK), 900)
        assertTrue("on the time most people pick: ${focusedLabel()}", focusedLabel().startsWith("30 min"))
        snap("use-sleep-sheet")
        keys(listOf(OK), 900)
        assertTrue("it counts down: ${focusedLabel()}", has("Sleep in 30 minutes"))
        assertFalse("and the sheet has gone", has("End of film"))
        assertEquals("back on Play, so OK pauses", "Pause", focusedLabel())
        keys(listOf(L), 400)
        assertTrue("the timer, one press away: ${focusedLabel()}", "Sleep in 30 minutes" in focusedLabel())
        keys(listOf(R), 400)
        assertEquals("Right from it is Play again", "Pause", focusedLabel())
    }

    @Test fun theSheetOpensOnThePartUsedLast() {
        play("m3", 600.0)
        keys(listOf(Key.Info), 1200)
        assertTrue("on the parts, not on a speed: ${focusedLabel()}", focusedLabel().startsWith("Speed"))
        keys(listOf(D, D), 600)
        assertTrue(focusedLabel(), focusedLabel().startsWith("Picture"))
        keys(listOf(R, OK), 600)
        back(600)
        keys(listOf(Key.Info), 1200)
        assertTrue("back on what was changed last: ${focusedLabel()}", focusedLabel().startsWith("Picture"))
        assertEquals("and the next film too", PlaybackPart.Picture.name, graph.settings.playbackPart)
    }

    @Test fun theStripTicksAndTimesAndMarks() {
        play("s0e1x4", 900.0)
        keys(listOf(D), 600)
        click("Episodes", 2500)
        assertTrue("the length: ${all()}", all().any { Regex("\\d+m").matches(it) })
        assertTrue("the playing one says so: ${focusedLabel()}", focusedLabel().endsWith("now playing"))
        keys(listOf(R), 700)
        // The demo's next episode has been seen: its mark goes and comes back.
        val was = focusedLabel()
        fun seen() = focusedLabel().contains("watched", true)
        val before = seen()
        keys(listOf(Key.Menu), 900)
        val mark = if (before) "Mark as unwatched" else "Mark as watched"
        assertTrue("${all()}", has(mark) && has("Play S1:E5"))
        snap("use-strip-menu")
        click(mark, 1200)
        snap("use-strip")
        assertEquals("marked at once: ${focusedLabel()}", !before, seen())
        rule.runOnUiThread { Undo.take() }; settle(900)
        assertEquals("and Menu takes it back", was, focusedLabel())
    }

    @Test fun aKeyIsToldOncePerFilmAndFiveTimesInAll() {
        val c = rule.activity
        assertEquals(KeyTip.Hold, KeyTip.next(c, true))
        assertEquals("a film without chapters keeps that one for later", KeyTip.Sleep, KeyTip.next(c, false))
        assertEquals(KeyTip.Up, KeyTip.next(c, true))
        assertEquals(KeyTip.Titles, KeyTip.next(c, true))
        assertEquals(KeyTip.Page, KeyTip.next(c, true))
        assertNull("then never again", KeyTip.next(c, true))
    }

    @Test fun theKeyStandsOverThePictureAndGoes() {
        play("m0", 3000.0, 2500)
        var n = 0
        while (!has(KeyTip.Hold.text) && n++ < 120) settle(100)
        assertTrue("told once the picture is clean", has(KeyTip.Hold.text))
        snap("use-key-tip")
        settle(9000)
        assertFalse("and gone", has(KeyTip.Hold.text))
    }

    @Test fun wordsStandAsLongAsTheyTake() {
        assertEquals(2_700L, Toast.time("Two words", spoken = false))
        assertEquals("no longer than nine seconds", 9_000L, Toast.time("a ".repeat(60).trim(), spoken = false))
        assertTrue("longer when read aloud", Toast.time("Two words", spoken = true) > Toast.time("Two words", spoken = false))
        show(Route.Main(Tab.Settings))
        rule.runOnUiThread { Toast.stay("The film stopped.") }
        settle(12_000)
        assertEquals("it waits for somebody", "The film stopped.", Toast.message)
        keys(listOf(D), 300)
        assertNull("a key says it was read", Toast.message)
    }
}

/** Settings: every row is found, signing out has a name, text and contrast grow, rows are carried by hand. */
class UseSettingsTest : UseBase() {
    /** What people type, and what must stand among the answers. */
    private val asked = mapOf(
        "password" to "Password", "server" to "Server", "text size" to "Text size", "screen reader" to "Screen reader", "voiceview" to "Screen reader",
        "log out" to "Leave the demo library", "contrast" to "Stronger contrast", "bigger" to "Text size", "sign out" to "Sign out", "remote" to "Remote keys", "email" to "Daily digest", "bedtime" to "Sleep timer",
    )

    private fun key(says: String) {
        val k = SemanticsMatcher("the key $says") { n -> (n.config.getOrNull(SemanticsProperties.ContentDescription) ?: n.config.getOrNull(SemanticsProperties.Text)?.map { it.text })?.any { it.equals(says, true) } == true }
        rule.onAllNodes(k and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle()
    }

    @Test fun theWordsPeopleUseFindTheirRow() {
        show(Route.SettingsPage(FIND_SETTING))
        val none = asked.filter { (word, row) ->
            repeat(14) { key("Delete") }; word.forEach { key(if (it == ' ') "Space" else it.toString()) }; settle(900)
            if (word == "password" || word == "text size") snap("use-find-${word.replace(' ', '-')}")
            !has(row)
        }
        assertEquals("nothing found for", emptyMap<String, String>(), none)
    }

    @Test fun signingOutIsTheLastRowOfAccount() {
        show(Route.SettingsPage("account")); settle(1000)
        snap("use-account")
        assertTrue("${all()}", has("Leave the demo library"))
        assertTrue(has("Password"))
    }

    @Test fun theRemotePageNamesEveryKey() {
        show(Route.SettingsPage("remote")); settle(800)
        snap("use-remote")
        assertTrue("${all()}", has("On the pages") || has("Hold OK"))
    }

    @Test fun textGrowsAtOnceAndIsKept() {
        show(Route.SettingsPage("accessibility")); settle(800)
        snap("use-access")
        assertFalse("nothing to look up on the web", has("Contrast and language"))
        click("Text size"); click("Largest")
        assertEquals("largest", graph.settings.textSize)
        assertEquals(TextSize.Largest, TextSize.now)
        settle(800); snap("use-access-largest")
        click("Stronger contrast"); if (!Look.strong) click("On")
        assertTrue(graph.settings.strongContrast && Look.strong)
        settle(800); snap("use-access-strong")
    }

    @Test fun strongerContrastIsStrongInEveryLook() {
        for (spec in app.aurora.silo.look.Looks.every) {
            val p = Palette(spec, strong = true)
            for (g in listOf(p.ground, p.surface, p.panel)) {
                assertTrue("${spec.id} muted ${contrast(p.muted, g)}", contrast(p.muted, g) >= 7f)
                assertTrue("${spec.id} dim ${contrast(p.inkDim, g)}", contrast(p.inkDim, g) >= 7f)
            }
        }
    }

    @Test fun aRowIsCarriedByHand() {
        show(Route.HomeRows); settle(800)
        fun order() = runBlocking { graph.catalog.homeRowSettings() }.map { it.id }
        val was = order()
        keys(listOf(OK), 500)
        assertTrue("in hand: ${focusedLabel()}", has("In your hand"))
        keys(listOf(D, D), 500)
        snap("use-carry")
        assertEquals("nothing is kept while it is carried", was, order())
        keys(listOf(OK), 800)
        assertEquals("two places for two presses", listOf(was[1], was[2], was[0]), order().take(3))
        val now = order()
        keys(listOf(OK, U), 400); back(600)
        assertEquals("Back puts it where it was", now, order())
        assertTrue(has("Move a row"))
    }

    @Test fun aFullHomeOffersARowToGive() {
        graph.settings.ownRows = OwnRows.save(List(OwnRows.MAX) { OwnRow("Mine $it", BrowseFilter(type = "movie"), posters = false) })
        show(Route.HomeRows); settle(800)
        scroller().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 4000f) }; settle(500)
        click("Make your own row")
        assertTrue("${all()}", has("Delete which?"))
        snap("use-rows-full")
        click("Mine 2")
        assertEquals(OwnRows.MAX - 1, OwnRows.parse(graph.settings.ownRows).size)
    }

    @Test fun theSubtitleStyleComesBack() {
        val c = graph.catalog
        val mine = runBlocking { c.subtitleStyle() }.copy(fontSize = "xxlarge")
        runBlocking { c.saveSubtitleStyle(mine) }
        show(Route.SubtitleStyle); settle(800)
        click("Reset", 1200)
        assertEquals("Subtitle style reset", Undo.text)
        rule.runOnUiThread { Undo.take() }; settle(1200)
        assertEquals("xxlarge", runBlocking { graph.catalog.subtitleStyle() }.fontSize)
    }
}

/** The largest text on the main pages: nothing is cut that Normal shows whole. */
class UseLargestTest : UseBase() {
    /** Words which run on for lines are cut at every size: the page holds a summary, and its panel the whole. */
    private fun short(s: String) = s.length <= 40

    private fun check(name: String, route: Route) {
        show(route); settle(1500)
        val at = cut()
        rule.runOnUiThread { graph.settings.textSize = "largest"; graph.dress() }; settle(1500)
        snap("use-largest-$name")
        assertEquals("newly cut on $name", emptyList<String>(), (cut() - at).filter(::short).sorted())
    }
    @Test fun home() = check("home", Route.Main())
    @Test fun films() = check("films", Route.Main(Tab.Films))
    @Test fun search() = check("search", Route.Main(Tab.Search))
    @Test fun list() = check("list", Route.Main(Tab.MyList))
    @Test fun settings() = check("settings", Route.Main(Tab.Settings))
    /** Beside its groups a page of Settings is narrow: every name and every value still stands there whole. */
    @Test fun settingsCutNothing() {
        show(Route.Main(Tab.Settings)); settle(1500)
        val seen = linkedMapOf<String, Set<String>>()
        // The rail holds its names folded away until it has the focus.
        val folded = setOf("", "Alex", "0 unread", "Coming Up", "Search", "Home", "Films", "Series", "Kids", "International", "My List", "Settings")
        repeat(9) { n -> cut().filter { it.trim(',', ' ') !in folded }.filter(::short).takeIf { it.isNotEmpty() }?.let { seen["group ${n + 1}"] = it.toSet() }; keys(listOf(Key.DirectionDown), 700) }
        assertEquals(emptyMap<String, Set<String>>(), seen)
    }
    @Test fun access() = check("access", Route.SettingsPage("accessibility"))
    @Test fun film() = check("film", Route.Details("m0"))
    @Test fun series() = check("series", Route.Details("s0"))
    @Test fun you() = check("you", Route.Main(Tab.You))
    @Test fun lounge() = check("lounge", Route.Lounge)
    @Test fun coming() = check("coming", Route.Coming)
    @Test fun categories() = check("categories", Route.Categories())
    @Test fun profiles() { graph.store.profile = null; check("profiles", Route.Profiles) }
    @Test fun rows() = check("rows", Route.HomeRows)
    @Test fun strong() { graph.settings.strongContrast = true; graph.dress(); check("strong-home", Route.Main()) }
    @Test fun player() {
        play("s0e1x4", 900.0); keys(listOf(OK), 900)
        val at = cut()
        rule.runOnUiThread { graph.settings.textSize = "largest"; graph.dress() }; settle(900)
        snap("use-largest-bar")
        assertEquals(emptyList<String>(), (cut() - at).filter(::short).sorted())
        val edge = rule.activity.resources.displayMetrics.let { it.widthPixels - 48 * it.density }
        // The empty room at the button's end, 12 dp of it, hangs outside so the picture ends where the line does.
        val last = rule.onAllNodes(hasContentDescription("Sleep timer")).fetchSemanticsNodes().first().boundsInRoot.right - 12 * rule.activity.resources.displayMetrics.density
        assertTrue("the row holds all its buttons: $last of $edge", last <= edge + 1f)
    }
}

/** A sign-in that ran out: the page says why, and signing in again leads back to where somebody was. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class SignInAgainTest {
    private val film = Route.Player(PlayRequest("m1", startAt = 60.0))

    @Test fun theSamePersonGoesBackToTheirPages() {
        val nav = Navigator(Route.Main()); nav.go(Route.Details("m1")); nav.go(film)
        nav.signInAgain("https://silo.example.com", "p1")
        assertEquals(Route.SignIn("https://silo.example.com", expired = true), nav.current)
        assertEquals("p1", nav.leftBy)
        nav.begin("p1")
        assertEquals("the film again, from where the server knows it stood", Route.Player(PlayRequest("m1")), nav.current)
        nav.back(); assertEquals(Route.Details("m1"), nav.current)
        nav.back(); assertEquals(Route.Main(), nav.current)
        assertNull("only once", nav.leftBy)
    }

    @Test fun somebodyElseStartsAtHome() {
        val nav = Navigator(Route.Main()); nav.go(Route.Details("m1"))
        nav.signInAgain("https://silo.example.com", "p1")
        nav.reset(Route.Profiles)
        nav.begin("p2")
        assertEquals(Route.Main(), nav.current)
        assertFalse(nav.back())
    }
}
