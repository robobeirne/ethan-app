package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.silo.Season
import app.aurora.silo.SubtitleResult
import app.aurora.silo.SubtitleSearch
import app.aurora.silo.Trickplay
import app.aurora.silo.TrickplaySheet
import app.aurora.touch.Prefs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import app.aurora.silo.Chapter
import app.aurora.touch.TouchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The player's own controls and sheets on a phone and a tablet: the pictures, and the buttons do what they say. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PlayerControlsBase(private val device: String) {
    @get:Rule val rule = createComposeRule()

    private val state = ChromeState(
        title = "Night Signal", detail = "S1:E1  ·  First Light  ·  Ends 22:41", playing = true,
        positionMs = 1_234_000, durationMs = 3_100_000, bufferedMs = 1_500_000, episode = true,
    )
    private val sound = listOf(TrackChoice("English · 5.1", true) {}, TrackChoice("French · Stereo", false) {})
    private val subs = listOf(TrackChoice("Off", false) {}, TrackChoice("English · SDH", true) {}, TrackChoice("French", false) {})

    /** A stand-in for the film: a dusk gradient, so the scrims show. */
    private val picture = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2B3A55), Color(0xFF7A4E3A), Color(0xFF14161C))))

    private fun snap(name: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-$name.png") }

    @Test fun controls() {
        var fill = false
        var panel: ChromePanel? = null
        rule.setContent {
            TouchTheme { Box(picture) { PlayerControls(state, true, ChromeActions(setFill = { fill = it })) { panel = it } } }
        }
        snap("controls")
        rule.onNodeWithContentDescription("Fill screen").performClick()
        assertTrue("the Fit button asks for Fill", fill)
        rule.onNodeWithContentDescription("Sound and subtitles").performClick()
        assertEquals(ChromePanel.Tracks, panel)
        rule.onNodeWithContentDescription("Close the player").assertExists()
        rule.onNodeWithContentDescription("Back 10 seconds").assertExists()
        rule.onNodeWithContentDescription("Forward 30 seconds").assertExists()
        rule.onNodeWithContentDescription("Pause").assertExists()
    }

    /** White icons on a white scene: the controls must still read. */
    @Test fun controlsOnABrightScene() {
        rule.setContent { TouchTheme { Box(Modifier.fillMaxSize().background(Color.White)) { PlayerControls(state.copy(fill = true, playing = false), true, ChromeActions()) {} } } }
        snap("bright")
    }

    /** A stream loading after a jump keeps the jump buttons: the next tap adds another. */
    @Test fun jumpsStayWhileLoading() {
        var jumps = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { TouchTheme { Box(picture) { PlayerControls(state.copy(loading = true), true, ChromeActions(forward = { jumps++ })) {} } } }
        rule.mainClock.advanceTimeBy(1_000)
        repeat(2) { rule.onNodeWithContentDescription("Forward 30 seconds").performClick(); rule.mainClock.advanceTimeBy(100) }
        assertEquals(2, jumps)
    }

    /** Out fills, in fits again: the second pinch must see what the first one chose. */
    @Test fun pinchFillsAndFits() {
        var fill by mutableStateOf(false)
        var taps = 0
        rule.setContent { Box(Modifier.fillMaxSize().testTag("film").pictureGestures({ fill }, { taps++ }, ChromeActions(setFill = { fill = it }))) }
        fun pinch(from: Float, to: Float) = rule.onNodeWithTag("film").performTouchInput {
            pinch(center - Offset(from, 0f), center - Offset(to, 0f), center + Offset(from, 0f), center + Offset(to, 0f))
        }
        pinch(100f, 300f); rule.waitForIdle()
        assertTrue("a pinch out fills", fill)
        pinch(300f, 100f); rule.waitForIdle()
        assertTrue("a pinch in fits", !fill)
        assertEquals("a pinch is no tap", 0, taps)
    }

    @Test fun tracksSheet() {
        rule.setContent {
            TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), {}, sound, subs) } }
        }
        rule.onNodeWithContentDescription("Subtitles: English · SDH").assertExists()
        rule.onNodeWithContentDescription("Sound: French · Stereo").assertExists()
        snap("tracks")
    }

    /** The list opens at the chapter playing now, and a tap goes to the start of another. */
    @Test fun chaptersSheet() {
        val chapters = listOf("Cold open", "The harbour", "", "Low tide").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) }
        var panel: ChromePanel? = null
        var to = -1L
        var open by mutableStateOf(false)
        rule.setContent {
            TouchTheme { Box(picture) {
                if (open) PlayerPanel(ChromePanel.Chapters, state.copy(chapters = chapters), ChromeActions(seekTo = { to = it }), { panel = it }, sound, subs)
                else PlayerControls(state.copy(chapters = chapters), true, ChromeActions()) { panel = it }
            } }
        }
        rule.onNodeWithContentDescription("Chapters").performClick()
        assertEquals(ChromePanel.Chapters, panel)
        open = true
        // 20:34 in: the third chapter, which has no name of its own.
        rule.onNodeWithContentDescription("Chapter: 20:00   Chapter 3").assertIsSelected()
        snap("chapters")
        rule.onNodeWithContentDescription("Chapter: 30:00   Low tide").performClick()
        assertEquals(1_800_000L, to)
        assertEquals("the list closes", null, panel)
    }

    /** One chapter is the whole film: no button for it. */
    @Test fun oneChapterGetsNoButton() {
        rule.setContent { TouchTheme { Box(picture) { PlayerControls(state.copy(chapters = listOf(Chapter(0, "Film", 0.0, 3100.0))), true, ChromeActions()) {} } } }
        rule.onNodeWithContentDescription("Chapters").assertDoesNotExist()
    }

    private val ep = Item("e2", "episode", "Low Tide", seriesId = "s1", seriesTitle = "Night Signal", seasonNumber = 1, episodeNumber = 2, runtime = 48)
    private fun panel(p: ChromePanel, desk: PlayerDesk, state: ChromeState = this.state, go: (ChromePanel?) -> Unit = {}) =
        rule.setContent { TouchTheme { Box(picture) { PlayerPanel(p, state, ChromeActions(), go, sound, subs, desk) } } }

    /** The mark, the switch for louder voices and the three ways on from the subtitles. */
    @Test fun soundAndSubtitlesHoldEverything() {
        var louder: Boolean? = null
        var to: ChromePanel? = null
        val described = listOf(TrackChoice("English · Stereo", true) {}, TrackChoice("English · Stereo (2)", false, described = true) {})
        rule.setContent { TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), { to = it }, described, subs, PlayerDesk(louder = false, setLouder = { louder = it }, canFind = true)) } } }
        rule.onNodeWithContentDescription("Sound: English · Stereo (2), audio description").assertExists()
        snap("tracks-all")
        rule.onNodeWithText("Louder voices", useUnmergedTree = false).performClick()
        assertEquals(true, louder)
        for ((word, want) in listOf("Find subtitles" to ChromePanel.Find, "How subtitles look" to ChromePanel.Look, "Timing" to ChromePanel.Timing)) {
            rule.onNodeWithText(word).performScrollTo().performClick()
            assertEquals(want, to)
        }
    }

    @Test fun episodesPlayFromInsideThePlayer() {
        val list = (1..8).map { ep.copy(id = "e$it", title = listOf("First Light", "Low Tide", "The Pilot Boat", "Fog", "Bearings", "Undertow", "Landfall", "Home Water")[it - 1], episodeNumber = it) }
        var played: Item? = null
        var asked = 0
        panel(ChromePanel.Episodes, PlayerDesk(item = ep, seasons = { listOf(Season(1, "Season 1"), Season(2, "Season 2")) }, episodes = { n -> asked = n; if (n == 1) list else list.map { it.copy(id = "s2" + it.id, seasonNumber = 2) } }, play = { played = it }))
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Low Tide, playing now", substring = true).fetchSemanticsNodes().isNotEmpty() }
        snap("episodes")
        rule.onNodeWithContentDescription("The Pilot Boat", substring = true).performClick()
        assertEquals("e3", played?.id)
        rule.onNodeWithContentDescription("Season 2").performClick()
        rule.waitUntil(5_000) { asked == 2 }
    }

    /** A list that fails says so and tries again. */
    @Test fun episodesThatFailOfferTryAgain() {
        var calls = 0
        panel(ChromePanel.Episodes, PlayerDesk(item = ep, seasons = { if (calls++ == 0) error("down") else listOf(Season(1, "Season 1")) }, episodes = { listOf(ep) }))
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Try again").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Try again").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Low Tide", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun sleepTimerTakesMinutesOrTheEnd() {
        var set: Int? = 0
        panel(ChromePanel.Sleep, PlayerDesk(item = ep, sleep = 30, setSleep = { set = it }))
        rule.onNodeWithContentDescription("Sleep timer: 30 minutes").assertIsSelected()
        snap("sleep")
        rule.onNodeWithContentDescription("Sleep timer: At the end of this episode").performClick()
        assertEquals(PlayerActivity.END, set)
        rule.onNodeWithContentDescription("Sleep timer: Off").performClick()
        assertEquals(null, set)
    }

    @Test fun subtitlesAreLargerColouredAndHigherAtOnce() {
        Prefs.chooseSubSize(100); Prefs.chooseSubColor("white"); Prefs.chooseSubGround("shadow"); Prefs.chooseSubHeight("low")
        panel(ChromePanel.Look, PlayerDesk())
        rule.onNodeWithContentDescription("Larger").performClick()
        rule.onNodeWithContentDescription("Colour: Yellow").performClick()
        snap("look")
        rule.onNodeWithContentDescription("Behind the letters: Dark box").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Height: High").performScrollTo().performClick()
        assertEquals(listOf<Any>(125, "yellow", "box", "high"), listOf(Prefs.subSize, Prefs.subColor, Prefs.subGround, Prefs.subHeight))
        Prefs.chooseSubSize(100); Prefs.chooseSubColor("white"); Prefs.chooseSubGround("shadow"); Prefs.chooseSubHeight("low")
    }

    @Test fun subtitleTimingMovesInSteps() {
        var delay by mutableStateOf(0)
        rule.setContent { TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Timing, state, ChromeActions(), {}, sound, subs, PlayerDesk(delayMs = delay, setDelay = { delay = it })) } } }
        rule.onNodeWithText("0.1 s later").performClick()
        rule.onNodeWithText("1 s later").performClick()
        assertEquals(1100, delay)
        snap("timing")
        rule.onNodeWithText("Back to original timing").performScrollTo().performClick()
        assertEquals(0, delay)
    }

    @Test fun missingSubtitlesAreFoundAndFetched() {
        var got: SubtitleResult? = null
        var closed = false
        rule.setContent { TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Find, state, ChromeActions(), { if (it == null) closed = true }, sound, subs, PlayerDesk(item = ep,
            find = { l -> SubtitleSearch(listOf(SubtitleResult("7", "opensubtitles", l, "Night.Signal.S01E02.1080p.WEB", downloads = 4210), SubtitleResult("8", "opensubtitles", l, "Night Signal 1x02 HI", downloads = 310, hearingImpaired = true))) }, fetch = { got = it })) } } }
        rule.onNodeWithText("English").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Night.Signal.S01E02.1080p.WEB").fetchSemanticsNodes().isNotEmpty() }
        snap("find")
        rule.onNodeWithText("Night.Signal.S01E02.1080p.WEB").performClick()
        rule.waitUntil(5_000) { closed }
        assertEquals("7", got?.id)
    }

    /** Paused, the film shows who plays in it; the sheet names what else of theirs is here. */
    @Test fun pausedShowsWhoIsInIt() {
        val cast = listOf(CastMember("Mara Venn", "Ines", personId = "p1"), CastMember("Tom Okafor", "The keeper", personId = "p2"), CastMember("Lise Brandt", "Radio voice"))
        var p by mutableStateOf<ChromePanel?>(null)
        val st = state.copy(playing = false, faces = cast, smallWindow = true, sleep = "28 minutes")
        rule.setContent { TouchTheme { Box(picture) { PlayerControls(st, true, ChromeActions()) { p = it }; p?.let { PlayerPanel(it, st, ChromeActions(), { n -> p = n }, sound, subs, PlayerDesk(titlesOf = { listOf(Item("m1", "movie", "Harbour Lights", year = 2021)) })) } } } }
        snap("paused")
        rule.onNodeWithContentDescription("Who is in it").performClick()
        snap("cast")
        rule.onNodeWithText("Mara Venn").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Harbour Lights").fetchSemanticsNodes().isNotEmpty() }
    }

    /** While the thumb moves the time: the clock, the chapter and the bar's marks. */
    @Test fun scrubbingShowsTheTimeAndTheChapter() {
        val chapters = listOf("Cold open", "The harbour", "The long night", "Low tide", "Credits").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) }
        var to = -1L
        rule.setContent { TouchTheme { Box(picture) { PlayerControls(state.copy(chapters = chapters, trick = Trickplay(10_000, 320, 180, 5, 5, 310, (0..12).map { TrickplaySheet(it, "sheet$it") })), true, ChromeActions(seekTo = { to = it })) {} } } }
        val bar = rule.onNodeWithContentDescription("Time bar")
        bar.performTouchInput { down(center); moveBy(Offset(120f, 0f)); moveBy(Offset(120f, 0f)) }
        snap("scrub")
        bar.performTouchInput { up() }
        rule.waitForIdle()
        assertTrue("lifting the finger goes there: $to", to > 1_550_000)
    }

    /** Locked, a tap does nothing but show the way out. */
    @Test fun lockedScreenOpensOnlyByItsButton() {
        var locked by mutableStateOf(true)
        var behind = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { TouchTheme { Box(picture) {
            Box(Modifier.fillMaxSize().testTag("under").pictureGestures({ false }, { behind++ }, ChromeActions(back = { behind++ })))
            if (locked) LockLayer { locked = false }
        } } }
        rule.mainClock.advanceTimeBy(600)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-locked.png")
        rule.onRoot().performTouchInput { click(Offset(width * 0.2f, height * 0.3f)) }
        rule.mainClock.advanceTimeBy(600)
        assertEquals("the film felt nothing", 0, behind)
        rule.onNodeWithContentDescription("Unlock the screen").performClick()
        rule.mainClock.advanceTimeBy(600)
        assertTrue(!locked)
    }

    /** A finger drawn up the left half is light, the right half sound; up is more. */
    @Test fun dragsSetLightAndSound() {
        val seen = mutableListOf<Pair<Boolean, Float>>()
        var done = 0
        rule.setContent { Box(Modifier.fillMaxSize().testTag("film").pictureGestures({ false }, {}, ChromeActions(level = { l, by -> seen += l to by }, levelDone = { done++ }))) }
        val film = rule.onNodeWithTag("film")
        film.performTouchInput { swipe(Offset(width * 0.2f, height * 0.8f), Offset(width * 0.2f, height * 0.3f), 200) }
        rule.waitForIdle()
        assertTrue("light, and more of it", seen.isNotEmpty() && seen.all { it.first } && seen.sumOf { it.second.toDouble() } > 0.3)
        seen.clear()
        film.performTouchInput { swipe(Offset(width * 0.8f, height * 0.3f), Offset(width * 0.8f, height * 0.8f), 200) }
        rule.waitForIdle()
        assertTrue("sound, and less of it", seen.isNotEmpty() && seen.none { it.first } && seen.sumOf { it.second.toDouble() } < -0.3)
        assertEquals(2, done)
    }

    @Test fun levelBars() {
        rule.setContent { TouchTheme { Box(picture) { LevelBar(true, 0.7f, Modifier.align(Alignment.CenterEnd).padding(24.dp)); LevelBar(false, 0.4f, Modifier.align(Alignment.CenterStart).padding(24.dp)) } } }
        rule.onNodeWithContentDescription("Brightness 70 percent").assertExists()
        rule.onNodeWithContentDescription("Volume 40 percent").assertExists()
        snap("levels")
    }

    @Test fun speedSheet() {
        var speed = 1f
        rule.setContent {
            TouchTheme { Box(picture) { PlayerPanel(ChromePanel.Speed, state, ChromeActions(setSpeed = { speed = it }), {}, sound, subs) } }
        }
        snap("speed")
        rule.onNodeWithContentDescription("Speed: 1.5×").performClick()
        assertEquals(1.5f, speed)
    }
}

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhonePlayerControlsTest : PlayerControlsBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPlayerControlsTest : PlayerControlsBase("tablet")
