package app.aurora.tv

import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.CalendarDay
import app.aurora.silo.CalendarEvent
import app.aurora.silo.Profile
import androidx.compose.ui.graphics.TransformOrigin
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.player.PlaybackPart
import app.aurora.tv.ui.player.playbackValue
import app.aurora.tv.ui.screens.PagedCache
import app.aurora.tv.ui.screens.RowsMemo
import app.aurora.tv.ui.screens.TonightFacts
import app.aurora.tv.ui.screens.YouMemo
import app.aurora.tv.ui.screens.leadOf
import app.aurora.tv.ui.screens.nextUp
import app.aurora.tv.ui.screens.taglineOf
import app.aurora.tv.ui.screens.nextUpLine
import app.aurora.tv.ui.screens.shelfRow
import app.aurora.tv.ui.screens.tonightBill
import app.aurora.tv.ui.screens.youDoors
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * 0.37: the side rail holds six destinations. Categories moved to Films and Series.
 * Notifications, Coming Up and the Lounge moved to the profile's page.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class TrackBTest {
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
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        PagedCache.clear(); RowsMemo.clear()
        YouMemo.last = null; YouMemo.profile = null
        Lift.keep(emptySet()); Lift.on = true; graph.settings.pageLift = true; graph.settings.posterShelf = true
    }

    @After fun tearDown() { RowsMemo.clear(); YouMemo.last = null }

    private fun show(route: Route, ms: Long = 5000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun keys(k: List<Key>, after: Long = 2000) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    /** Left, with nothing further left to reach, opens the side menu. Back no longer does. */
    private fun openRail() = keys(listOf(Key.DirectionLeft, Key.DirectionLeft), 1500)

    private fun back(after: Long = 3000) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun exact(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
    private fun panes(): List<String> = rule.onAllNodes(SemanticsMatcher("pane") { it.config.getOrNull(SemanticsProperties.PaneTitle) != null })
        .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.PaneTitle) }

    private fun focusedLabel(): String {
        val n = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().single()
        val c = n.config
        return c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(SemanticsProperties.Text)?.joinToString()
            ?: n.boundsInRoot.toString()
    }

    // ---- The map ----

    @Test fun everyPageKnowsWhereTheRailStands() {
        assertEquals(Tab.Films, Tab.Browse.rail)
        assertEquals(Tab.You, Tab.Coming.rail)
        assertEquals(Tab.You, Tab.Lounge.rail)
        assertEquals(Tab.You, Tab.Inbox.rail)
        listOf(Tab.Search, Tab.Home, Tab.Films, Tab.Series, Tab.Kids, Tab.MyList, Tab.Settings, Tab.You).forEach { assertEquals(it, it.rail) }
    }

    @Test fun theProfilesPageHoldsThreeDoors() {
        val doors = youDoors(unread = 2, notifications = true, coming = "Lowtide S4:E1, tomorrow", adventLine = null)
        assertEquals(listOf("inbox", "coming", "lounge"), doors.map { it.key })
        assertEquals("2 unread.", doors[0].line)
        assertEquals("Next: Lowtide S4:E1, tomorrow.", doors[1].line)
    }

    @Test fun aServerWithoutNotificationsShowsNoDoorForThem() {
        val doors = youDoors(unread = 0, notifications = false, coming = null, adventLine = "Advent: door 12 is ready.")
        assertEquals(listOf("coming", "lounge"), doors.map { it.key })
        assertEquals("Advent: door 12 is ready.", doors.last().line)
        assertEquals("New episodes and home releases.", doors[0].line)
    }

    @Test fun theNextThingOnTheCalendarIsSaidInAFewWords() {
        val today = LocalDate.of(2026, 12, 12)
        fun day(d: LocalDate, title: String, s: Int? = null, e: Int? = null) =
            CalendarDay(d.toString(), listOf(CalendarEvent(contentId = "x", type = "episode", title = title, seasonNumber = s, episodeNumber = e)))
        assertNull(nextUp(emptyList(), today))
        assertNull(nextUp(listOf(CalendarDay(today.toString())), today))
        assertEquals("Lowtide S4:E1, today", nextUpLine(listOf(day(today.plusDays(3), "Later"), day(today, "Lowtide", 4, 1)), today))
        assertEquals("Lowtide S4:E1, tomorrow", nextUpLine(listOf(day(today.plusDays(1), "Lowtide", 4, 1)), today))
        assertEquals("Ninefold, Wednesday", nextUpLine(listOf(day(today.plusDays(4), "Ninefold")), today))
        assertEquals("Ninefold, 2 January", nextUpLine(listOf(day(LocalDate.of(2027, 1, 2), "Ninefold")), today))
    }

    @Test fun tonightCarriesTheCalendarAndTheLounge() {
        val day = LocalDate.of(2026, 6, 12)
        val bare = tonightBill(TonightFacts(), day, LocalTime.of(20, 0))
        assertEquals("the Lounge closes the programme", "lounge", bare.last().key)
        assertEquals(Route.Lounge, bare.last().route)
        assertFalse("no date, no tile", bare.any { it.key == "coming" })
        val full = tonightBill(TonightFacts(coming = "Lowtide S4:E1" to "tomorrow"), day, LocalTime.of(20, 0))
        val coming = full.single { it.key == "coming" }
        assertEquals("Lowtide S4:E1", coming.name)
        assertEquals("Coming up · Tomorrow", coming.kicker)
        assertEquals(Route.Coming, coming.route)
        assertTrue("the calendar comes before the games", full.indexOf(coming) < full.indexOfFirst { it.key == "ticket" })
    }

    // ---- A page opens from its card ----

    @Test fun aPageOpensFromItsCardAndFoldsBackIntoIt() {
        val card = TransformOrigin(0.3f, 0.8f)
        Lift.put("details:m1", card)
        val forward = Lift.turn("main", "details:m1", setOf("main", "details:m1"), moving = true)
        assertEquals(Lift.Turn.Open(card), forward)
        val back = Lift.turn("details:m1", "main", setOf("main"), moving = true)
        assertEquals(Lift.Turn.Fold(card), back)
        assertEquals("a page nobody pressed a card for fades", Lift.Turn.Fade, Lift.turn("main", "details:zz", setOf("main", "details:zz"), moving = true))
        assertEquals("the setting, or Reduce motion, means a fade", Lift.Turn.Fade, Lift.turn("main", "details:m1", setOf("main", "details:m1"), moving = false))
        Lift.keep(setOf("main"))
        assertNull("a page off the stack is forgotten", Lift.of("details:m1"))
    }

    @Test fun theOpeningPointStaysOnTheScreen() {
        assertEquals(TransformOrigin(0.25f, 0.5f), Lift.origin(480f, 540f, 1920f, 1080f))
        assertEquals("a card half off the edge still opens from the edge", TransformOrigin(1f, 0f), Lift.origin(2100f, -40f, 1920f, 1080f))
        assertNull(Lift.origin(10f, 10f, 0f, 0f))
    }

    @Test fun aTitleOpensFromTheCardThatWasPressed() {
        show(Route.Main())
        // Down from Resume past Continue Watching, where OK plays, to Top Picks, where OK opens the title. Then right twice.
        // 0.47: Continue Watching is two rows, films and series.
        keys(listOf(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionRight, Key.DirectionRight), 1200)
        val focused = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().single().boundsInRoot
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        keys(listOf(Key.DirectionCenter), 2500)
        assertTrue("a title page opened: ${panes()}", "Title page" in panes())
        val key = Lift.keys().single { it.startsWith("details:") }
        val at = Lift.of(key)!!
        assertEquals("the page opens from the card's middle, across", focused.center.x / root.width, at.pivotFractionX, 0.03f)
        assertEquals("and down", focused.center.y / root.height, at.pivotFractionY, 0.03f)
        assertTrue("a card's place, not the screen's middle: $at", at.pivotFractionX < 0.45f)
        back()
        assertTrue("Back lands on Home: ${panes()}", "Home" in panes() && "Title page" !in panes())
        assertNull("the card's page is forgotten once it left", Lift.of(key))
    }

    @Test fun thePageTurnHasASwitch() {
        show(Route.SettingsPage("interface"))
        // The row sits under Look: step down the page until it comes into view.
        var seen = has("Pages open from the card")
        repeat(10) { if (!seen) { keys(listOf(Key.DirectionDown), 300); seen = has("Pages open from the card") } }
        assertTrue("Navigation & Cards holds the switch", seen)
        snap("225-pages-open-from-the-card")
        assertTrue("on from the start", graph.settings.pageLift && Lift.on)
        graph.settings.pageLift = false; Lift.on = false
        try {
            assertEquals(Lift.Turn.Fade, Lift.turn("main", "details:m1", setOf("main", "details:m1")))
        } finally { graph.settings.pageLift = true; Lift.on = true }
    }

    // ---- The title page reads in two voices ----

    @Test fun aSynopsisLeadsWithItsFirstSentence() {
        val (lead, rest) = leadOf("An illustrator draws the moon wrong for a children's book. The tides begin to follow the drawing. Nobody notices at first.")
        assertEquals("An illustrator draws the moon wrong for a children's book.", lead)
        assertEquals("The tides begin to follow the drawing. Nobody notices at first.", rest)
        assertEquals("one sentence stays whole", "" , leadOf("Nine strangers wake in a hotel where every floor is the same day.").second)
        val dr = leadOf("Dr. Halloran returns to the island she left as a child. The lighthouse is lit again.")
        assertEquals("a title is no sentence", "Dr. Halloran returns to the island she left as a child.", dr.first)
        assertEquals("a first stop that comes too early sets nothing apart", "", leadOf("No. It is not. This is the rest of a much longer plot that runs on.").second)
        assertEquals("" to "", leadOf("  "))
    }

    @Test fun aTaglineLeadsOnlyWhenItSaysSomethingNew() {
        fun film(tagline: String?, plot: String?) = app.aurora.silo.Item(id = "f", title = "Paper Moons", type = "movie", tagline = tagline, overview = plot)
        assertEquals("Draw it and it comes true.", taglineOf(film("Draw it and it comes true.", "An illustrator draws the moon wrong.")))
        assertNull("no plot: the tagline is the synopsis already", taglineOf(film("Draw it and it comes true.", null)))
        assertNull("the plot opens with the same words", taglineOf(film("An illustrator draws the moon wrong.", "An illustrator draws the moon wrong for a book.")))
        assertNull(taglineOf(film(" ", "A plot.")))
        assertNull(taglineOf(film(null, "A plot.")))
    }

    // ---- One shelf of posters on Home ----

    @Test fun homeStandsItsNewArrivalsAsPosters() {
        fun film(i: Int) = app.aurora.silo.Item(id = "m$i", title = "Film $i", type = "movie")
        fun row(id: String, type: String, items: List<app.aurora.silo.Item>) = app.aurora.silo.HomeSection(id, id, type, items = items)
        val films = (1..6).map(::film)
        val episodes = films.map { it.copy(type = "episode") }
        assertEquals("ra", shelfRow(listOf(row("cw", "continue_watching", films), row("tp", "recommended_for_you", films), row("ra", "recently_added", films), row("rr", "recently_released", films))))
        assertNull("a row of episodes keeps its stills", shelfRow(listOf(row("ra", "recently_added", episodes))))
        assertNull("four posters are no shelf", shelfRow(listOf(row("ra", "recently_added", films.take(4)))))
        assertNull(shelfRow(listOf(row("tp", "recommended_for_you", films))))
    }

    @Test fun theShelfShowsOnHomeAndHasASwitch() {
        show(Route.Main())
        // Down the page until focus stands in New on Your Server: right under its heading.
        fun onShelf(): androidx.compose.ui.geometry.Rect? {
            val head = rule.onAllNodesWithText("New on your server").fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return null
            val card = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return null
            return card.takeIf { it.top >= head.top && it.top - head.bottom < 80f }
        }
        var card = onShelf()
        repeat(9) { if (card == null) { keys(listOf(Key.DirectionDown), 900); card = onShelf() } }
        assertTrue("focus reached the shelf", card != null)
        assertTrue("focus is on a poster, taller than wide: $card", card!!.height > card!!.width)
        snap("224-home-poster-shelf")
        assertTrue(graph.settings.posterShelf)
    }

    // ---- The player's panel reads at a glance ----

    @Test fun eachPartOfThePanelSaysWhatItStandsAt() {
        fun v(part: PlaybackPart, speed: Float = 1f, quality: String = "auto", lowered: Boolean = false, sleep: Int? = null, left: Long? = null, episode: Boolean = false, night: Boolean = false) =
            playbackValue(part, speed, quality, lowered, "Fit", "4K HDR", sleep, left, episode, night, "Direct play")
        assertEquals("Normal", v(PlaybackPart.Speed))
        assertEquals("1.25×", v(PlaybackPart.Speed, speed = 1.25f))
        assertEquals("Auto", v(PlaybackPart.Quality))
        assertEquals("Auto (lowered)", v(PlaybackPart.Quality, lowered = true))
        assertEquals("720p", v(PlaybackPart.Quality, quality = "720p"))
        assertEquals("Fit", v(PlaybackPart.Picture))
        assertEquals("4K HDR", v(PlaybackPart.Version))
        assertEquals("Off", v(PlaybackPart.Sleep))
        assertEquals("30 min", v(PlaybackPart.Sleep, sleep = 30))
        assertEquals("End of film", v(PlaybackPart.Sleep, sleep = -1))
        assertEquals("End of episode", v(PlaybackPart.Sleep, sleep = -1, episode = true))
        assertEquals("Night mode", v(PlaybackPart.Sound, night = true))
        assertEquals("As mixed", v(PlaybackPart.Sound))
        assertEquals("Direct play", v(PlaybackPart.Stream))
    }

    @Test fun thePanelListsItsPartsAndOpensOneAtATime() {
        show(Route.Player(app.aurora.silo.PlayRequest("m3", startAt = 600.0)), 5000)
        keys(listOf(Key.Info), 1500)
        listOf("Speed", "Voices", "Picture", "Sleep timer", "Stream").forEach { assertTrue("$it is a part", exact(it) == 1) }
        assertTrue("focus starts on the parts: ${focusedLabel()}", focusedLabel().startsWith("Speed"))
        assertFalse("another part's choices wait until it is opened", has("End of film"))
        keys(listOf(Key.DirectionRight), 600)
        assertTrue("Right is the speed in use: ${focusedLabel()}", focusedLabel().startsWith("Normal"))
        keys(listOf(Key.DirectionUp), 600)
        assertTrue("Up moves along the speeds: ${focusedLabel()}", focusedLabel().startsWith("0.75×"))
        keys(listOf(Key.DirectionLeft), 600)
        assertTrue("Left returns to the open part's name: ${focusedLabel()}", focusedLabel().startsWith("Speed"))
        keys(listOf(Key.DirectionDown, Key.DirectionDown), 800)
        assertTrue("Down moves along the parts: ${focusedLabel()}", focusedLabel().startsWith("Picture"))
        assertTrue("and their choices show", has("The whole picture"))
        assertFalse("the speeds made way", has("2.5×"))
        snap("226-playback-parts")
        keys(listOf(Key.DirectionRight), 600)
        assertTrue("Right lands on the choice in use: ${focusedLabel()}", focusedLabel().startsWith("Fit"))
        keys(listOf(Key.DirectionRight), 600)
        assertTrue("Right from a choice goes nowhere: no other part opens by accident: ${focusedLabel()}", focusedLabel().startsWith("Fit"))
        keys(listOf(Key.DirectionLeft), 600)
        assertTrue("Left returns to the part's name: ${focusedLabel()}", focusedLabel().startsWith("Picture"))
    }

    // ---- The rail ----

    @Test fun theRailHoldsSixDestinations() {
        show(Route.Main())
        openRail()
        assertTrue("the side menu holds focus: ${focusedLabel()}", focusedLabel().startsWith("Home"))
        listOf("Search", "Home", "Films", "Series", "Kids", "My List", "Settings").forEach { assertTrue("$it is on the rail", exact(it) >= 1) }
        listOf("Coming Up", "Lounge", "Notifications").forEach { assertEquals("$it left the rail", 0, exact(it)) }
        // Categories is a word at the top of Home, right of the open menu, and no row of the menu itself.
        val words = rule.onAllNodesWithText("Categories").fetchSemanticsNodes().map { it.boundsInRoot.left }
        val menu = rule.onAllNodesWithText("International").fetchSemanticsNodes().maxOf { it.boundsInRoot.right }
        assertTrue("Categories left the rail: $words, the menu ends at $menu", words.isNotEmpty() && words.all { it > menu })
        assertTrue("the profile's row says for the ear what waits behind it: ${focusedLabel()}", rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Coming Up", substring = true)).fetchSemanticsNodes().isNotEmpty())
        snap("221-rail-six")
    }

    @Test fun theProfileRowOpensThePageAboutYou() {
        show(Route.Main())
        openRail()
        // Home is the second item under the profile's row.
        keys(listOf(Key.DirectionUp, Key.DirectionUp, Key.DirectionCenter))
        assertTrue("You is on screen: ${panes()}", "You" in panes())
        listOf("Notifications", "Coming Up", "The Lounge").forEach { assertEquals("$it is a door", 1, exact(it)) }
        assertTrue("focus waits on the first door, not on another person: ${focusedLabel()}", focusedLabel().startsWith("Notifications"))
        snap("222-you")
    }

    @Test fun theLoungeIsOneDoorAwayAndBackLandsOnItsDoor() {
        show(Route.Main(Tab.You))
        rule.onNodeWithText("The Lounge").performClick(); settle(2500)
        assertTrue("the Lounge opened: ${panes()}", "The Lounge" in panes())
        assertTrue(has("Movie Night"))
        back()
        assertTrue("back on the profile's page: ${panes()}", "You" in panes())
        assertTrue("on the door that was opened: ${focusedLabel()}", focusedLabel().startsWith("The Lounge"))
    }

    @Test fun notificationsAndTheCalendarOpenFromTheirDoors() {
        show(Route.Main(Tab.You))
        rule.onNodeWithText("Notifications").performClick(); settle(2500)
        assertTrue("${panes()}", "Notifications" in panes())
        assertTrue(has("New episode of"))
        back()
        rule.onNodeWithText("Coming Up").performClick(); settle(2500)
        assertTrue("${panes()}", "Coming Up" in panes())
        assertTrue(has("Shows you watch"))
    }

    @Test fun filmsAndSeriesOpenCategories() {
        show(Route.Main(Tab.Series))
        // 0.47: Categories is a tile in the last strip, More ways in. The remote reaches it by focus, then presses it.
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction() and
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange))[0]
            .performScrollToNode(androidx.compose.ui.test.hasContentDescription("Categories,", substring = true)); settle(1500)
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Categories,", substring = true)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.RequestFocus); settle(600)
        assertTrue("the chip holds focus: ${focusedLabel()}", focusedLabel().contains("Categories"))
        keys(listOf(Key.DirectionCenter), 3000)
        assertTrue("${panes()}", "Categories" in panes())
        assertTrue("the page has its own tools", has("Filter everything"))
        snap("223-categories-from-series")
        back()
        assertTrue("back on Series: ${panes()}", "Series" in panes())
        assertTrue("on the chip that was pressed: ${focusedLabel()}", focusedLabel().contains("Categories"))
    }

    @Test fun kidsModeKeepsTheShortRoadToWhoIsWatching() {
        graph.settings.kidsMode = "on"
        try {
            show(Route.Main())
            openRail()
            assertTrue("the row still says Switch profile", has("Switch profile"))
            assertEquals("no Categories chip in Kids mode", 0, exact("Categories"))
        } finally { graph.settings.kidsMode = "auto" }
    }
}
