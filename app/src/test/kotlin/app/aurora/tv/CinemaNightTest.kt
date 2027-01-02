package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.Intermission
import app.aurora.silo.lounge.TimeMachine
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.theme.Today
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * 0.24, driven with the remote against the demo library: the Lounge's channels, quiz, blind
 * ticket and time machine, and the player's cinema touches: the film end page, the
 * intermission, the credit scene note, the sleep timer and subtitles after a jump back.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class CinemaNightTest {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private lateinit var graph: Graph
    /** 9 December 2026, 20:15 UTC: the second every channel is asked about. */
    private val evening = 1_796_847_300L

    @OptIn(coil3.annotation.DelicateCoilApi::class)
    @Before fun setUp() {
        coil3.SingletonImageLoader.reset()
        // An offer to undo from the test before would take this one's Menu key.
        app.aurora.tv.ui.components.Undo.flush()
        app.aurora.tv.ui.components.loaderDispatcher = kotlinx.coroutines.Dispatchers.Main
        Today.now = { LocalDate.of(2026, 12, 9) }
        graph = (ApplicationProvider.getApplicationContext<AuroraApp>()).graph
        graph.enterDemo(true)
        // These tests count Home's rows. "Your next film" loads late and has its own tests in HabitsScreenTest.
        graph.settings.nextFilmRow = false
        graph.settings.onThisDay = false
        graph.settings.providerRow = false
        // Tonight's programme has its own tests in AuroraLookTest: these count Home's rows.
        graph.settings.tonightStrip = false
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        graph.lounge.clock = { evening }
    }

    @After fun tearDown() { Today.now = { LocalDate.now() }; graph.lounge.clock = { System.currentTimeMillis() / 1000 } }

    private fun show(route: Route) { rule.setContent { AuroraRoot(graph, route) }; settle() }

    private fun settle(ms: Long = 4000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }

    private fun back(after: Long = 2500) {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(after)
    }

    private fun keys(k: List<Key>, after: Long = 2500) {
        k.forEach { key -> rule.onRoot().performKeyInput { pressKey(key) }; settle(300) }
        settle(after)
    }

    /**
     * Reads what a page already loaded. Discovery loads in the app's own scope on the test clock,
     * so a read before any page is up would wait for ever: call this after [show].
     */
    private fun <T> read(block: suspend () -> T): T = kotlinx.coroutines.runBlocking { block() }

    private fun focused() = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes()
    private fun focusedLabel(): String = focused().firstOrNull()?.config?.let { c ->
        c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString()
            ?: c.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString()
    }.orEmpty()
    private fun snap(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    // ---- The Lounge

    @Test fun theLoungeHoldsTwelveTilesInDecember() {
        show(Route.Main(Tab.Lounge)); settle(2000)
        val first = read { graph.lounge.channels() }.first()
        assertTrue("the channels door says what is on", has("On now: ${graph.lounge.tune(first)!!.now.item.title}"))
        assertTrue("what is on now leads the page: ${focusedLabel()}", focusedLabel().startsWith("Channels"))
        val met = linkedSetOf("Channels")
        fun step(k: Key): String { keys(listOf(k)); return focusedLabel().substringBefore('.').also { met += it } }
        assertEquals("right of it is the road under way", "Sagas", step(Key.DirectionRight))
        assertEquals("and under that today’s door", "Advent Calendar", step(Key.DirectionDown))
        step(Key.DirectionDown); keys(List(4) { Key.DirectionLeft })
        met += focusedLabel().substringBefore('.')
        repeat(9) { step(Key.DirectionRight) }
        listOf("Directors", "Actors", "Movie Night", "Quiz Night", "Blind Ticket", "Time Machine", "Your 2026", "Badges", "Can’t Decide?").forEach { assertTrue("no $it door: $met", it in met) }
        val twelve = setOf("Channels", "Sagas", "Advent Calendar", "Directors", "Actors", "Movie Night", "Quiz Night", "Blind Ticket", "Time Machine", "Your 2026", "Badges", "Can’t Decide?")
        assertEquals("twelve doors in December, ahead of the newer ones: $met", 12, met.count { it in twelve })
    }

    // ---- Channels

    @Test fun theGuideSaysWhatIsOnEveryChannel() {
        show(Route.Channels); settle(2000)
        val channels = read { graph.lounge.channels() }
        assertTrue("the demo library fills several channels: ${channels.map { it.name }}", channels.size >= 4)
        assertTrue(has("CHANNELS"))
        val one = graph.lounge.tune(channels[0])!!
        assertTrue("focus starts on channel 1: ${focusedLabel()}", focusedLabel().startsWith("Channel 1, ${channels[0].name}. On now: ${one.now.item.title}"))
        assertTrue(has("Next at"))
        assertTrue("the film after it is listed", has(one.next.item.title))
        snap("122-channels")
        keys(listOf(Key.DirectionDown))
        assertTrue("down moves to channel 2: ${focusedLabel()}", focusedLabel().startsWith("Channel 2, ${channels[1].name}"))
        assertTrue("the page follows focus", has("Next at") && has(graph.lounge.tune(channels[1])!!.next.item.title))
    }

    @Test fun tuningInJoinsTheFilmAndLeavesNoTrace() {
        show(Route.Channels); settle(1500)
        val channels = read { graph.lounge.channels() }
        val ch = channels[0]
        val on = graph.lounge.tune(ch)!!
        val film = if (Channels.joinAt(on) != null) on.now.item else on.next.item
        val before = read { graph.demoCatalog.watch(film.id) }.resumeSeconds
        keys(listOf(Key.Enter), after = 3500)
        assertTrue("the banner names the channel", has(ch.name.uppercase()))
        assertTrue("and the film on air", has(film.title))
        keys(listOf(Key.Enter), after = 1000) // pause: the controls come back
        assertTrue("the controls name the channel", has("CHANNEL 1 · ${ch.name.uppercase()}"))
        assertTrue(has("Next channel"))
        val edge = rule.activity.resources.displayMetrics.let { it.widthPixels - 48 * it.density }
        val last = rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Playback")).fetchSemanticsNodes().first().boundsInRoot.right
        assertTrue("no button on the row is cut: $last of $edge", last < edge - 1f)
        snap("123-channel-on-air")
        back(600); back(2000)
        assertTrue("Back returns to the guide", has("Next at"))
        assertEquals("a channel moves no resume point", before, read { graph.demoCatalog.watch(film.id) }.resumeSeconds, 0.001)
    }

    @Test fun theChannelKeySurfs() {
        show(Route.Channels); settle(1500)
        val channels = read { graph.lounge.channels() }
        keys(listOf(Key.Enter), after = 3500)
        assertTrue(has(channels[0].name.uppercase()))
        keys(listOf(Key.PageUp), after = 3500)
        // The controls name the channel on one line, the banner that follows them on two: either says where the dial stands.
        assertTrue("channel up tunes to channel 2", has(channels[1].name.uppercase()))
        assertFalse(has(channels[0].name.uppercase()))
        keys(listOf(Key.PageDown, Key.PageDown), after = 3500)
        assertTrue("and down goes round the end", has(channels.last().name.uppercase()))
    }

    // ---- Quiz Night

    @Test fun quizNightAsksTenAndKeepsScore() {
        show(Route.Quiz); settle(1500)
        val round = read { graph.lounge.quiz(Today.date.toEpochDay()) }
        assertEquals(10, round.size)
        assertTrue(has("QUIZ NIGHT"))
        assertTrue(has("Question 1 of 10"))
        assertTrue(has(round[0].prompt))
        assertTrue("focus starts on answer A: ${focusedLabel()}", focusedLabel().startsWith("A. "))
        snap("124-quiz")
        round.forEachIndexed { i, q ->
            assertTrue("question ${i + 1} is up", has("Question ${i + 1} of 10"))
            // Every answer right but the third, which takes a wrong one.
            val pick = if (i == 2) (q.answer + 1) % 4 else q.answer
            keys(List(pick) { Key.DirectionDown } + Key.Enter, after = 300)
            if (i == 0) { assertTrue(has("Right.")); snap("125-quiz-right") }
            if (i == 2) assertTrue("a miss names the answer", has("It was ${q.choices[q.answer]}"))
            settle(3200)
        }
        assertTrue(has("FINAL SCORE"))
        assertTrue(has("9 of 10 right"))
        assertTrue(has("Projectionist grade."))
        assertTrue("the score is kept as the best", graph.settings.quizBest >= 900)
        assertTrue("focus is on New round: ${focusedLabel()}", focusedLabel().contains("New round"))
        snap("126-quiz-score")
        keys(listOf(Key.Enter))
        assertTrue("a new round starts at question 1", has("Question 1 of 10"))
    }

    // ---- Blind Ticket

    @Test fun theBlindTicketKeepsItsNameBack() {
        show(Route.BlindTicket); settle(1500)
        val ticket = read { graph.lounge.ticket(0) }!!
        assertTrue(has("BLIND TICKET"))
        assertTrue(has("ADMIT"))
        assertTrue(has("? ? ?"))
        assertFalse("the name is nowhere on the page", has(ticket.item.title) || has(ticket.item.title.uppercase()))
        ticket.clues.forEach { assertTrue("clue missing: $it", has(it)) }
        assertTrue("focus starts on Start the film: ${focusedLabel()}", focusedLabel().contains("Start the film"))
        snap("127-blind-ticket")
        keys(listOf(Key.DirectionRight, Key.DirectionRight, Key.Enter))
        assertTrue("Reveal shows the name", has(ticket.item.title.uppercase()))
        assertTrue(has("More info"))
        snap("128-blind-ticket-revealed")
        keys(listOf(Key.DirectionLeft, Key.Enter))
        val other = read { graph.lounge.ticket(1) }!!
        assertNotEquals(ticket.item.id, other.item.id)
        assertTrue("another ticket hides its name again", has("? ? ?"))
    }

    // ---- Time Machine

    @Test fun theTimeMachineTurnsToAYear() {
        show(Route.TimeMachine); settle(2500)
        val year = TimeMachine.busiest(read { graph.lounge.films() }, 2006)
        assertTrue(has("TIME MACHINE"))
        assertTrue("the dial opens on the fullest year: ${focusedLabel()}", focusedLabel().startsWith("Year $year"))
        assertTrue(has("New in cinemas, $year"))
        assertTrue(has("In cinemas:"))
        snap("129-time-machine")
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft))
        assertTrue("left turns the dial back: ${focusedLabel()}", focusedLabel().startsWith("Year ${year - 2}"))
        assertTrue(has("New in cinemas, ${year - 2}") || has("Nothing on your server came out this year."))
        keys(listOf(Key.DirectionDown))
        assertFalse("down leaves the dial for a shelf: ${focusedLabel()}", focusedLabel().startsWith("Year"))
    }

    // ---- The player

    @Test fun theControlsTellTheTime() {
        show(Route.Player(PlayRequest("m0", startAt = 600.0)))
        keys(listOf(Key.Enter), after = 1000)
        assertTrue("when the film ends", has("Ends "))
        assertFalse("formats stay out of the picture", has("Direct play") || has("4K"))
        rule.onNodeWithContentDescription("Playback").performClick(); settle(1500)
        rule.onNodeWithText("Stream").performClick(); settle(1200)
        assertTrue("they are in the Playback sheet", has("4K · Dolby Vision · Dolby Digital+") && has("Direct play"))
    }

    @Test fun aFilmEndsOnItsOwnPage() {
        val film = read { graph.demoCatalog.watch("m0") }
        show(Route.Player(PlayRequest("m0", startAt = film.totalSeconds - 3))); settle(4000)
        assertTrue(has("The end"))
        assertTrue("its name, in its own lettering or in type", has(film.title) || rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(film.title)).fetchSemanticsNodes().isNotEmpty())
        assertTrue(has("How was it?"))
        assertTrue("a second feature is offered", has("Second feature"))
        assertTrue("what follows leads: ${focusedLabel()}", focusedLabel().startsWith("Play "))
        snap("130-film-end")
        keys(listOf(Key.DirectionLeft, Key.DirectionLeft), 300)
        assertTrue("the thumbs are to the left: ${focusedLabel()}", focusedLabel().contains("I like this"))
        keys(listOf(Key.Enter))
        assertTrue(has("Rated."))
        assertEquals("the thumb is saved as Silo's 7", 7, read { graph.demoCatalog.watch("m0") }.userRating)
    }

    @Test fun backInTheCreditsShowsTheEndPageFirst() {
        val film = read { graph.demoCatalog.watch("m0") }
        show(Route.Player(PlayRequest("m0", startAt = film.totalSeconds - 120)))
        settle(3000) // the controls hide themselves
        assertFalse(has("The end"))
        back()
        assertTrue("Back in the credits opens the end page: focus ${focusedLabel()}, controls ${has("Ends ")}", has("The end"))
        assertTrue(has("How was it?"))
    }

    @Test fun intermissionStartsOff() {
        assertFalse("a new viewer gets no break offer until they turn it on", graph.settings.intermission)
    }

    @Test fun aLongFilmOffersAnIntermission() {
        graph.settings.intermission = true
        val film = read { graph.demoCatalog.watch("m17") }
        val at = Intermission.at(film.totalSeconds, film.versions.firstOrNull()?.chapters.orEmpty())!!
        show(Route.Player(PlayRequest("m17", startAt = at - 2)))
        assertTrue("the break is offered as the film passes its middle", has("Intermission: take 10 minutes"))
        settle(3500) // the controls hide themselves; OK goes on meaning pause, so the offer waits one press Up away
        assertFalse("the offer takes no key unasked: ${focusedLabel()}", focusedLabel().contains("Intermission"))
        keys(listOf(Key.DirectionUp), after = 700)
        assertTrue("focus is on the offer: ${focusedLabel()}", focusedLabel().contains("Intermission"))
        keys(listOf(Key.Enter), after = 1500)
        assertTrue(has("INTERMISSION"))
        assertTrue(has("The film starts again at"))
        assertTrue("focus is on Back to the film: ${focusedLabel()}", focusedLabel().contains("Back to the film"))
        snap("131-intermission")
        keys(listOf(Key.Enter), after = 1500)
        assertFalse("OK ends the break", has("INTERMISSION"))
    }

    @Test fun aShorterFilmOffersNone() {
        graph.settings.intermission = true
        val film = read { graph.demoCatalog.watch("m0") }
        show(Route.Player(PlayRequest("m0", startAt = film.totalSeconds / 2 - 2))); settle(2500)
        assertFalse(has("Intermission"))
    }

    @Test fun theCreditsSayWhenToStaySeated() {
        val film = read { graph.demoCatalog.watch("m17") }
        show(Route.Player(PlayRequest("m17", startAt = film.totalSeconds - 200))); settle(1500)
        assertTrue("the film holds a scene after its credits", has("Stay seated: there's a scene after the credits."))
        snap("132-stay-seated")
    }

    @Test fun theSleepTimerSetsFromThePlaybackPanel() {
        show(Route.Player(PlayRequest("m0", startAt = 600.0)))
        keys(listOf(Key.Enter), after = 1000)
        rule.onNodeWithContentDescription("Playback").performClick(); settle(2000)
        // 0.37: the timer is a part of the panel. Opening it shows the times.
        rule.onNodeWithText("Sleep timer").performClick(); settle(1200)
        assertTrue(has("End of film"))
        snap("133-sleep-timer")
        rule.onNodeWithText("30 min").performClick(); settle(1000)
        assertTrue("the pick leaves the sheet open", has("End of film"))
        back(1000)
        assertTrue("the controls count it down", has("Sleep in 30 minutes"))
    }

    @Test fun aJumpBackShowsTheLineYouMissed() {
        show(Route.Player(PlayRequest("m0", startAt = 600.0)))
        keys(listOf(Key.Enter), after = 800) // pause, controls up
        assertFalse(has("We were never meant to find this place."))
        keys(listOf(Key.MediaRewind, Key.Enter), after = 1000)
        assertTrue("subtitles show after a jump back", has("We were never meant to find this place."))
        graph.settings.subsOnSkipBack = true
    }

    @Test fun theSettingTurnsSubtitlePeeksOff() {
        graph.settings.subsOnSkipBack = false
        show(Route.Player(PlayRequest("m0", startAt = 600.0)))
        keys(listOf(Key.Enter), after = 800)
        keys(listOf(Key.MediaRewind, Key.Enter), after = 1000)
        assertFalse(has("We were never meant to find this place."))
        graph.settings.subsOnSkipBack = true
    }
}
