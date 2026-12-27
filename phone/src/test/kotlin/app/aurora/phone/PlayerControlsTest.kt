package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.height
import app.aurora.touch.PictureQuality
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
        positionMs = 1_234_000, durationMs = 3_100_000, bufferedMs = 1_500_000, episode = true, quality = "1080p", smallWindow = true,
        logo = "demo:logo/7/Night Signal",
    )
    private val sound = listOf(TrackChoice("English · 5.1", true) {}, TrackChoice("French · Stereo", false) {})
    private val subs = listOf(TrackChoice("Off", false) {}, TrackChoice("English · SDH", true) {}, TrackChoice("French", false) {})

    /** A stand-in for the film: one of the demo's own scenes, so the scrims and the bars show on a picture. */
    @androidx.compose.runtime.Composable
    private fun Film(content: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Color(0xFF14161C))) {
        app.aurora.touch.Art("demo:backdrop/7/Night Signal", "", Modifier.fillMaxSize())
        // The film's light, as the player reads it from the frame on screen.
        val light = androidx.compose.runtime.remember {
            val b = app.aurora.touch.design.DemoScenes.draw("backdrop", 7).asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            val small = android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createScaledBitmap(b, 96, 54, true), 16, 9, true)
            val m = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics
            androidx.compose.runtime.mutableStateOf<FilmLight?>(FilmLight(small.asImageBitmap(), androidx.compose.ui.geometry.Rect(0f, 0f, m.widthPixels.toFloat(), m.heightPixels.toFloat())))
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalFilmLight provides light) { content() }
    }

    /** One sheet of small pictures for the time bar: a sun that climbs over a hill, a little further in each. */
    private fun sheet(): String {
        val f = java.io.File(System.getProperty("java.io.tmpdir"), "trick-$device.png")
        val b = android.graphics.Bitmap.createBitmap(1600, 900, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b); val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 25) {
            val x = (i % 5) * 320f; val y = (i / 5) * 180f
            c.save(); c.clipRect(x, y, x + 320f, y + 180f)
            p.shader = android.graphics.LinearGradient(0f, y, 0f, y + 180f, 0xFF3A2A55.toInt(), 0xFFE08A55.toInt(), android.graphics.Shader.TileMode.CLAMP); c.drawRect(x, y, x + 320f, y + 180f, p)
            p.shader = null; p.color = 0xFFFFE2A8.toInt(); c.drawCircle(x + 210f, y + 130f - i * 3f, 24f, p)
            p.color = 0xFF1B1A2B.toInt(); c.drawOval(x - 80f, y + 110f, x + 250f, y + 300f, p); c.drawOval(x + 150f, y + 130f, x + 420f, y + 300f, p)
            c.restore()
        }
        f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f.toURI().toString()
    }


    private fun snap(name: String) { rule.waitForIdle(); repeat(4) { Thread.sleep(120); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }; rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-$name.png") }

    @Test fun controls() {
        var fill = false
        var panel: ChromePanel? = null
        rule.setContent {
            TouchTheme { Film { PlayerControls(state, true, ChromeActions(setFill = { fill = it })) { panel = it } } }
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
        // Three buttons have words. The marks everybody knows stand in the corners without, and the others wait behind More.
        for (w in listOf("Sound and subtitles", "Episodes", "Next")) rule.onNodeWithText(w, useUnmergedTree = true).assertIsDisplayed()
        for (n in listOf("Small window", "Lock the screen", "Fill screen", "More buttons")) rule.onNodeWithContentDescription(n).assertIsDisplayed()
        for (n in listOf("Quality, now 1080p", "Speed: Normal", "Sleep timer")) rule.onNodeWithContentDescription(n).assertDoesNotExist()
        rule.onNodeWithContentDescription("More buttons").performClick()
        assertEquals(ChromePanel.More, panel); assertEquals(listOf("Quality", "Speed", "Sleep timer"), PanelFrom.rest)
    }

    /** What is in force comes out from behind More and says so itself. */
    @Test fun aTimerAndASpeedShowThemselves() {
        var panel: ChromePanel? = null
        rule.setContent { TouchTheme { Film { PlayerControls(state.copy(sleep = "28 minutes", speed = 1.5f), true, ChromeActions()) { panel = it } } } }
        snap("in-force")
        rule.onNodeWithText("28 minutes", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("Speed: 1.5×").assertIsDisplayed().performClick(); assertEquals(ChromePanel.Speed, panel)
    }

    /** A film held on its side by a tap has a way back beside the lock, and its chapters where an episode has Next. */
    @Test fun aFilmHasItsChaptersInTheBar() {
        var lay = true
        val st = state.copy(title = "Harbour Lights", detail = "Ends 22:41", episode = false, laid = true, chapters = listOf("Cold open", "Low tide").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) })
        rule.setContent { TouchTheme { Film { PlayerControls(st, true, ChromeActions(lay = { lay = it })) {} } } }
        snap("film")
        for (w in listOf("Sound and subtitles", "More to watch", "Chapters")) rule.onNodeWithText(w, useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithContentDescription("Hold upright").performClick(); assertEquals(false, lay)
    }

    /** A narrow window shows the most used buttons whole, Next among them, and the rest stand behind More, each with its words and what it is set to. */
    @Test fun aNarrowWindowKeepsEveryButton() {
        var p by mutableStateOf<ChromePanel?>(null); var locked = 0
        val st = state.copy(chapters = listOf("Cold open", "Low tide").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) })
        val acts = ChromeActions(lock = { locked++ })
        rule.setContent { TouchTheme { Box(Modifier.size(640.dp, 360.dp)) { Film { PlayerControls(st, p == null, acts) { p = it }; PlayerPanels(p, st, acts, { p = it }, sound, subs, PlayerDesk()) } } } }
        snap("narrow")
        for (n in listOf("Sound and subtitles", "Episodes", "Next episode", "More buttons", "Fill screen", "Lock the screen", "Small window")) {
            val b = rule.onNodeWithContentDescription(n).assertIsDisplayed().getUnclippedBoundsInRoot(); assertTrue("$n is whole without a scroll: $b", b.left >= 0.dp && b.right <= 640.dp)
        }
        rule.onNodeWithContentDescription("More buttons").performClick(); rule.waitForIdle(); snap("narrow-more")
        for (n in listOf("Chapters", "Quality, now 1080p", "Speed: Normal", "Sleep timer")) rule.onNodeWithContentDescription(n).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Chapters").performScrollTo().performClick(); assertEquals("a page of its own in the same place", ChromePanel.Chapters, p)
        p = null; rule.waitForIdle(); rule.onNodeWithContentDescription("Lock the screen").performClick(); assertEquals(1, locked)
    }

    /** Hidden, nothing is left to press; shown again, all is back. */
    @Test fun theBarsLeaveAndComeBack() {
        var on by mutableStateOf(true)
        rule.setContent { TouchTheme { Film { PlayerControls(state, on, ChromeActions()) {} } } }
        on = false; rule.waitForIdle()
        rule.onNodeWithContentDescription("Pause").assertDoesNotExist()
        on = true; rule.waitForIdle()
        rule.onNodeWithContentDescription("Pause").assertIsDisplayed()
    }

    /** Two taps at a side jump, and each quick one after them jumps again. One tap later on is a tap. */
    @Test fun quickTapsGoOnJumping() {
        var on = 0; var back = 0; var taps = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { Box(Modifier.fillMaxSize().testTag("film").pictureGestures({ false }, { taps++ }, ChromeActions(forward = { on++ }, back = { back++ }))) }
        fun tap(x: Float, after: Long = 120) { rule.onNodeWithTag("film").performTouchInput { down(Offset(width * x, height * 0.5f)); advanceEventTime(40); up(); advanceEventTime(after) }; rule.mainClock.advanceTimeBy(after) }
        repeat(4) { tap(0.9f) }
        assertEquals("two taps are the first jump, the next two are one each", 3, on)
        assertEquals("none of them called up the controls", 0, taps)
        repeat(2) { tap(0.1f) }
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals("the other side starts its own run", 1, back)
        rule.onNodeWithTag("film").performTouchInput { advanceEventTime(2_000) }
        tap(0.9f, 900)
        assertEquals("a single tap long after is a tap", 1, taps)
        assertEquals(3, on)
        tap(0.5f)
        assertEquals("in the middle it is one at once", 2, taps)
    }

    /** Held down, twice the speed; lifted, back. No tap comes of it. */
    @Test fun aHeldFingerRunsTheFilmFaster() {
        val seen = mutableListOf<Boolean>(); var taps = 0
        rule.setContent { Box(Modifier.fillMaxSize().testTag("film").pictureGestures({ false }, { taps++ }, ChromeActions(hold = { seen += it }))) }
        rule.onNodeWithTag("film").performTouchInput { down(Offset(width * 0.8f, height * 0.5f)); advanceEventTime(900) }
        rule.mainClock.advanceTimeBy(900)
        assertEquals(listOf(true), seen)
        rule.onNodeWithTag("film").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf(true, false), seen)
        assertEquals(0, taps)
    }

    /** White icons on a white scene: the controls must still read. */
    @Test fun controlsOnABrightScene() {
        rule.setContent { TouchTheme { Box(Modifier.fillMaxSize().background(Color.White)) { PlayerControls(state.copy(fill = true, playing = false), true, ChromeActions()) {} } } }
        snap("bright")
        val shot = rule.onRoot().pixels("build/outputs/roborazzi/$device-player-bright.png"); val dp = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics.density
        fun light(c: Float) = if (c <= 0.03928f) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        // The brightest spot of what lies just around each mark, against the mark's own white: 3 to 1 for a sign, 4.5 for the seconds in the jumps.
        for ((n, least) in listOf("Play" to 3.0, "Back 10 seconds" to 4.5, "Forward 30 seconds" to 4.5, "Lock the screen" to 3.0, "Fit screen" to 3.0, "More buttons" to 3.0, "Sound and subtitles" to 4.5)) {
            val b = rule.onNodeWithContentDescription(n).getUnclippedBoundsInRoot()
            val under = listOf(b.left + 2.dp to b.top + 2.dp, b.right - 2.dp to b.top + 2.dp, b.left + 2.dp to b.bottom - 2.dp, b.right - 2.dp to b.bottom - 2.dp)
                .maxOf { (x, y) -> shot.getPixel((x.value * dp).toInt().coerceIn(0, shot.width - 1), (y.value * dp).toInt().coerceIn(0, shot.height - 1)).let { p -> light((p and 255) / 255f) } }
            val has = (light(0.93f) + 0.05) / (under + 0.05)
            assertTrue("$n on snow: $has", has >= least)
        }
    }

    /** A stream loading after a jump keeps the jump buttons: the next tap adds another. */
    @Test fun jumpsStayWhileLoading() {
        var jumps = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { TouchTheme { Film { PlayerControls(state.copy(loading = true), true, ChromeActions(forward = { jumps++ })) {} } } }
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
            TouchTheme { Film { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), {}, sound, subs) } }
        }
        rule.onNodeWithContentDescription("Subtitles: English · SDH").assertExists()
        rule.onNodeWithContentDescription("Sound: French · Stereo").assertExists()
        snap("tracks")
    }

    /** Sound and subtitles are tried by ear and eye: a pick applies at once, the tick moves, and the panel stays until Done. */
    @Test fun aPickKeepsTheSoundPanelOpen() {
        var picked = ""
        var closed = 0
        var on by mutableStateOf("en")
        val t = listOf(TrackChoice("Off", true) { picked = "off" }, TrackChoice("German", false) { picked = "de" })
        rule.setContent {
            val s = listOf(TrackChoice("English", on == "en") { picked = "en"; on = "en" }, TrackChoice("French", on == "fr") { picked = "fr"; on = "fr" }); TouchTheme { Film { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), { if (it == null) closed++ }, s, t, PlayerDesk(louder = false)) } } }
        rule.onNodeWithContentDescription("Sound: French").performClick()
        assertEquals("fr" to 0, picked to closed); rule.onNodeWithContentDescription("Sound: French").assertIsSelected()
        rule.onNodeWithContentDescription("Subtitles: German").performScrollTo().performClick()
        assertEquals("de" to 0, picked to closed)
        rule.onNodeWithText("Louder voices").performScrollTo().performClick()
        assertEquals("a switch stays open", 0, closed)
        rule.onNodeWithContentDescription("Close").performClick(); assertEquals(1, closed)
    }

    /** What plays now, the sizes with what they cost, and the film's own files. */
    @Test fun qualityIsChosenInWords() {
        var picked = ""; var file = ""; var closed = 0
        val q = QualityDesk("1080p", "8 Mbps, 3.6 GB an hour", listOf(
            PictureQuality.Choice("auto", "Auto", "The best your connection carries", true), PictureQuality.Choice("source", "Original", "24 Mbps, 10.8 GB an hour", false),
            PictureQuality.Choice("1080p", "1080p", "8 Mbps, 3.6 GB an hour", false), PictureQuality.Choice("720p", "720p", "4 Mbps, 1.8 GB an hour", false),
        ), { picked = it }, listOf(QualityDesk.File("4K HDR · EAC3 · 51 min", true) {}, QualityDesk.File("1080p · AAC · 51 min", false) { file = "b" }))
        panel(ChromePanel.Quality, PlayerDesk(quality = q)) { if (it == null) closed++ }
        rule.onNodeWithText("Playing now: 1080p").assertExists()
        snap("quality")
        rule.onNodeWithContentDescription("Quality: 720p, 4 Mbps, 1.8 GB an hour").performScrollTo().performClick()
        assertEquals("720p", picked)
        rule.onNodeWithContentDescription("Version: 1080p · AAC · 51 min").performScrollTo().performClick()
        assertEquals("b" to 2, file to closed)
    }

    /** Pushed out by a finger, the panel goes; pushed a little, it settles back. */
    @Test fun aPanelIsPushedOutByAFinger() {
        var p by mutableStateOf<ChromePanel?>(null)
        rule.setContent { TouchTheme { Film { PlayerControls(state, true, ChromeActions()) { p = it }; PlayerPanels(p, state, ChromeActions(), { p = it }, sound, subs, PlayerDesk()) } } }
        rule.onNodeWithContentDescription("More buttons").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription("Speed: Normal").performScrollTo().performClick()
        rule.waitForIdle()
        val title = rule.onNodeWithContentDescription("Speed: 0.5×")
        title.performTouchInput { swipe(center, center + Offset(0f, 40.dp.toPx()), 600) }
        rule.waitForIdle()
        assertEquals("a small push is no goodbye", ChromePanel.Speed, p)
        title.performTouchInput { swipe(center, center + Offset(0f, 700f), 160) }
        rule.waitForIdle()
        assertEquals(null, p)
        rule.onNodeWithContentDescription("Speed: 1.5×").assertDoesNotExist()
    }

    /** The list opens at the chapter playing now, and a tap goes to the start of another. */
    @Test fun chaptersSheet() {
        val chapters = listOf("Cold open", "The harbour", "", "Low tide").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) }
        var panel: ChromePanel? = null
        var to = -1L
        var open by mutableStateOf(false)
        rule.setContent {
            TouchTheme { Film {
                if (open) PlayerPanel(ChromePanel.Chapters, state.copy(chapters = chapters), ChromeActions(seekTo = { to = it }), { panel = it }, sound, subs)
                else PlayerControls(state.copy(chapters = chapters, episode = false), true, ChromeActions()) { panel = it }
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
        rule.setContent { TouchTheme { Film { PlayerControls(state.copy(chapters = listOf(Chapter(0, "Film", 0.0, 3100.0))), true, ChromeActions()) {} } } }
        rule.onNodeWithContentDescription("Chapters").assertDoesNotExist()
    }

    private val ep = Item("e2", "episode", "Low Tide", seriesId = "s1", seriesTitle = "Night Signal", seasonNumber = 1, episodeNumber = 2, runtime = 48)
    private fun panel(p: ChromePanel, desk: PlayerDesk, state: ChromeState = this.state, go: (ChromePanel?) -> Unit = {}) =
        rule.setContent { TouchTheme { Film { PlayerPanel(p, state, ChromeActions(), go, sound, subs, desk) } } }

    /** The mark, the switch for louder voices and the three ways on from the subtitles. */
    @Test fun soundAndSubtitlesHoldEverything() {
        var louder: Boolean? = null
        var to: ChromePanel? = null
        val described = listOf(TrackChoice("English · Stereo", true) {}, TrackChoice("English · Stereo (2)", false, described = true) {})
        rule.setContent { TouchTheme { Film { PlayerPanel(ChromePanel.Tracks, state, ChromeActions(), { to = it }, described, subs, PlayerDesk(louder = false, setLouder = { louder = it }, canFind = true)) } } }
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
        val list = (1..8).map { ep.copy(id = "e$it", title = listOf("First Light", "Low Tide", "The Pilot Boat", "Fog", "Bearings", "Undertow", "Landfall", "Home Water")[it - 1], episodeNumber = it, stillUrl = "demo:still/${it * 3}/Night Signal") }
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
        rule.setContent { TouchTheme { Film { PlayerPanel(ChromePanel.Timing, state, ChromeActions(), {}, sound, subs, PlayerDesk(delayMs = delay, setDelay = { delay = it })) } } }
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
        rule.setContent { TouchTheme { Film { PlayerPanel(ChromePanel.Find, state, ChromeActions(), { if (it == null) closed = true }, sound, subs, PlayerDesk(item = ep,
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
        val cast = listOf(CastMember("Mara Venn", "Ines", photoUrl = "demo:face/9/Mara Venn", personId = "p1"), CastMember("Tom Okafor", "The keeper", photoUrl = "demo:face/10/Tom Okafor", personId = "p2"), CastMember("Lise Brandt", "Radio voice", photoUrl = "demo:face/12/Lise Brandt"))
        var p by mutableStateOf<ChromePanel?>(null)
        val st = state.copy(playing = false, faces = cast, smallWindow = true, sleep = "28 minutes")
        var played = ""; var saved: Pair<String, Boolean>? = null
        val film = Item("m1", "movie", "Harbour Lights", year = 2021, posterUrl = "demo:poster/5/Harbour Lights")
        val desk = PlayerDesk(titlesOf = { listOf(film) }, about = { it.copy(overview = "A keeper leaves the lamp dark for one night, and the town finds out who was counting on it.", runtime = 104, genres = listOf("Drama", "Mystery")) }, play = { played = it.id }, list = { i, on -> saved = i.id to on })
        rule.setContent { TouchTheme { Film { PlayerControls(st, p == null || device == "tablet", ChromeActions()) { p = it }; p?.let { PlayerPanel(it, st, ChromeActions(), { n -> p = n }, sound, subs, desk) } } } }
        snap("paused")
        rule.onNodeWithContentDescription("Who is in it").performClick()
        snap("cast")
        rule.onNodeWithText("Mara Venn").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Harbour Lights").fetchSemanticsNodes().isNotEmpty() }
        // The list leads on: the title's own short page, and Play there.
        rule.onNodeWithText("Harbour Lights").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("A keeper leaves", substring = true).fetchSemanticsNodes().isNotEmpty() }
        snap("about")
        rule.onNodeWithContentDescription("Add to My List").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("m1" to true, saved)
        rule.onNodeWithContentDescription("Play Harbour Lights").performScrollTo().performClick()
        assertEquals("m1", played)
        rule.waitForIdle()
        assertEquals("the panel makes room for the film", null, p)
    }

    /** One touch at a time, over a film that goes on, and each of them once. */
    @Test fun aFilmTellsOneOfItsTouches() {
        val kept = HashMap<String, String>()
        val keep = object : app.aurora.touch.Keep { override fun get(key: String) = kept[key]; override fun set(key: String, value: String?) { if (value == null) kept -= key else kept[key] = value } }
        val all = app.aurora.touch.PictureTouches.all.map { it.how }
        val first = app.aurora.touch.PictureTouches.hint(keep)!!
        rule.setContent { TouchTheme { Film { TouchHint(first, Modifier.align(Alignment.TopCenter).padding(top = 80.dp)) } } }
        rule.onNodeWithText("Tap twice at a side", substring = true).assertIsDisplayed()
        rule.onNodeWithText(all[1], substring = true).assertDoesNotExist()
        snap("touches")
        assertEquals("the films after it tell the others", all.drop(1), List(all.size - 1) { app.aurora.touch.PictureTouches.hint(keep)?.how })
        assertEquals("then none", null, app.aurora.touch.PictureTouches.hint(keep))
        kept.keys.toList().forEach { kept[it] = "yes" }
        assertEquals("nor to anyone who was shown them all in the days of the card", null, app.aurora.touch.PictureTouches.hint(keep))
    }

    /** The next episode waits for whoever wants the credits, and says so. */
    @Test fun nextUpOffersTheCredits() {
        var stay = 0
        rule.setContent { TouchTheme { Film { NextUpCard("Night Signal  ·  S1:E2  ·  Low Tide", 9, false, {}, { stay++ }, Modifier.align(Alignment.BottomEnd).padding(24.dp).widthIn(max = 440.dp)) } } }
        snap("next")
        rule.onNodeWithText("Watch the credits").performClick()
        assertEquals(1, stay)
    }

    /** While the thumb moves the time: the clock, the chapter and the bar's marks. */
    @Test fun scrubbingShowsTheTimeAndTheChapter() {
        val chapters = listOf("Cold open", "The harbour", "The long night", "Low tide", "Credits").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) }
        var to = -1L
        rule.setContent { TouchTheme { Film { PlayerControls(state.copy(chapters = chapters, trick = Trickplay(10_000, 320, 180, 5, 5, 310, sheet().let { u -> (0..12).map { TrickplaySheet(it, u) } })), true, ChromeActions(seekTo = { to = it })) {} } } }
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
        rule.setContent { TouchTheme { Film {
            Box(Modifier.fillMaxSize().testTag("under").pictureGestures({ false }, { behind++ }, ChromeActions(back = { behind++ })))
            if (locked) LockLayer { locked = false }
        } } }
        rule.mainClock.advanceTimeBy(600)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-locked.png")
        rule.onRoot().performTouchInput { click(Offset(width * 0.2f, height * 0.3f)) }
        rule.mainClock.advanceTimeBy(600)
        assertEquals("the film felt nothing", 0, behind)
        // A tap is not enough; held until the ring is full it opens.
        rule.onNodeWithContentDescription("Unlock the screen").performClick()
        rule.mainClock.advanceTimeBy(600)
        assertTrue("one tap leaves it locked", locked)
        rule.onNodeWithContentDescription("Unlock the screen").performTouchInput { down(center) }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(HOLD_MS / 2L); assertTrue("half way is not there", locked)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-locked-held.png")
        rule.mainClock.advanceTimeBy(HOLD_MS.toLong())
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
        rule.setContent { TouchTheme { Film { LevelBar(true, 0.7f, Modifier.align(Alignment.CenterEnd).padding(24.dp)); LevelBar(false, 0.4f, Modifier.align(Alignment.CenterStart).padding(24.dp)) } } }
        rule.onNodeWithContentDescription("Brightness 70 percent").assertExists()
        rule.onNodeWithContentDescription("Volume 40 percent").assertExists()
        snap("levels")
    }

    @Test fun speedSheet() {
        var speed = 1f
        rule.setContent {
            TouchTheme { Film { PlayerPanel(ChromePanel.Speed, state, ChromeActions(setSpeed = { speed = it }), {}, sound, subs) } }
        }
        snap("speed")
        rule.onNodeWithContentDescription("Speed: 1.5×").performClick()
        assertEquals(1.5f, speed)
    }
}

/** The player of a device held upright: the picture at the top, all the rest under it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class UprightPlayerBase(private val device: String) {
    @get:Rule val rule = createComposeRule()
    private val state = ChromeState(
        title = "Night Signal", detail = "S1:E1  ·  First Light  ·  Ends 22:41", playing = true, positionMs = 1_234_000, durationMs = 3_100_000, bufferedMs = 1_500_000,
        episode = true, quality = "1080p", smallWindow = true, logo = "demo:logo/7/Night Signal", chapters = listOf("Cold open", "The harbour", "Low tide").mapIndexed { i, t -> Chapter(i, t, i * 600.0, (i + 1) * 600.0) },
    )
    private val sound = listOf(TrackChoice("English · 5.1", true) {}, TrackChoice("French · Stereo", false) {})
    private val subs = listOf(TrackChoice("Off", false) {}, TrackChoice("English · SDH", true) {}, TrackChoice("French", false) {})
    private fun snap(name: String) { rule.waitForIdle(); repeat(4) { Thread.sleep(120); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }; rule.onRoot().captureRoboImage("build/outputs/roborazzi/$device-player-$name.png") }

    @androidx.compose.runtime.Composable
    private fun Page(state: ChromeState, actions: ChromeActions = ChromeActions(), panel: ChromePanel? = null, onPanel: (ChromePanel?) -> Unit = {}, desk: PlayerDesk = PlayerDesk(), over: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}, slot: (@androidx.compose.runtime.Composable () -> Unit)? = null) =
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val (top, tall) = uprightPicture(maxWidth, maxHeight, 24.dp)!!
            app.aurora.touch.Art("demo:backdrop/7/Night Signal", "", Modifier.padding(top = top).fillMaxWidth().height(tall))
            UprightPlayer(state, actions, onPanel, top, tall, Color(0xFF5B7FD6), slot)
            PlayerPanels(panel, state, actions, onPanel, sound, subs, desk, top + tall)
            over()
        }

    @Test fun everythingIsUnderThePicture() {
        var lay = false; var panel by mutableStateOf<ChromePanel?>(null); var paused = 0; var to = -1L
        rule.setContent { TouchTheme(stage = true) { Page(state, panel = panel, actions = ChromeActions(lay = { lay = it }, playPause = { paused++ }, seekTo = { to = it }), onPanel = { panel = it }) { app.aurora.touch.design.PillButton("Back to 5:12", app.aurora.touch.design.Icons.restart, onClick = {}) } } }
        snap("upright")
        val picture = rule.onRoot().getUnclippedBoundsInRoot().let { uprightPicture(it.width, it.height, 24.dp)!! }
        // Every size shows the three most used and keeps the others one tap behind More.
        val behind = listOf("Sound", "Quality, now 1080p", "Speed: Normal", "Chapters", "Sleep timer")
        for (n in listOf("Pause", "Back 10 seconds", "Forward 30 seconds", "Time bar", "Sound and subtitles", "Episodes", "Quality, now 1080p", "Speed: Normal", "Chapters", "Next episode", "Sleep timer", "More buttons") - behind.toSet()) {
            rule.onNodeWithContentDescription(n).performScrollTo().assertIsDisplayed()
            assertTrue("$n is under the picture", rule.onNodeWithContentDescription(n).getUnclippedBoundsInRoot().top >= picture.first + picture.second)
        }
        rule.onNodeWithContentDescription("Pause").performScrollTo().performClick(); assertEquals(1, paused)
        rule.onNodeWithContentDescription("More buttons").performClick(); rule.waitForIdle(); assertEquals(ChromePanel.More, panel); snap("upright-more")
        behind.forEach { rule.onNodeWithContentDescription(it).performScrollTo().assertIsDisplayed() }
        rule.onNodeWithContentDescription("Quality, now 1080p").performScrollTo().performClick(); assertEquals(ChromePanel.Quality, panel)
        panel = null; rule.waitForIdle()
        // The sound has a line of its own there: it opens the sheet at that part.
        rule.onNodeWithContentDescription("More buttons").performClick(); rule.waitForIdle(); rule.onNodeWithContentDescription("Sound").performClick(); assertEquals(ChromePanel.Tracks, panel); assertTrue(PanelFrom.sound)
        panel = null; rule.waitForIdle(); rule.onNodeWithContentDescription("Sound and subtitles").performClick(); assertTrue("the subtitles button opens the subtitles", !PanelFrom.sound); panel = null; rule.waitForIdle()
        for (n in listOf("Lock the screen", "Small window")) rule.onNodeWithContentDescription(n).assertIsDisplayed()
        // The bar runs from edge to edge. Full screen stands at the end of the line under it, where a thumb reaches it.
        val bar = rule.onNodeWithContentDescription("Time bar").performScrollTo().getUnclippedBoundsInRoot(); val full = rule.onNodeWithContentDescription("Full screen").getUnclippedBoundsInRoot()
        val wide = rule.onRoot().getUnclippedBoundsInRoot().right
        assertTrue("$bar from edge to edge", wide - bar.right == bar.left)
        assertTrue("$full ends the line under $bar", full.right >= bar.right && full.top < bar.bottom + 4.dp && full.bottom > bar.bottom)
        for (w in listOf("Subtitles", "Episodes", "Next", "More")) rule.onNodeWithText(w).assertExists()
        rule.onNodeWithContentDescription("Full screen").performClick(); assertTrue(lay)
        rule.onNodeWithContentDescription("Time bar").performScrollTo().performTouchInput { click(Offset(width * 0.5f, height * 0.5f)) }
        assertTrue("half way: $to", to in 1_500_000L..1_600_000L)
    }

    @Test fun pausedItShowsWhoIsInIt() {
        val cast = listOf(CastMember("Mara Venn", "Ines", photoUrl = "demo:face/9/Mara Venn", personId = "p1"), CastMember("Tom Okafor", "The keeper", photoUrl = "demo:face/10/Tom Okafor", personId = "p2"), CastMember("Lise Brandt", "Radio voice", photoUrl = "demo:face/12/Lise Brandt"))
        rule.setContent { TouchTheme(stage = true) { Page(state.copy(playing = false, faces = cast)) } }
        snap("upright-paused")
        rule.onNodeWithContentDescription("Who is in it").performScrollTo().assertIsDisplayed()
    }

    /** The button does not move under the thumb when a tap on it pauses the film. */
    @Test fun thePlayButtonStaysWhereItWas() {
        val cast = listOf(CastMember("Mara Venn", "Ines", personId = "p1"))
        var playing by mutableStateOf(true)
        rule.setContent { TouchTheme(stage = true) { Page(state.copy(playing = playing, faces = cast)) } }
        val was = rule.onNodeWithContentDescription("Pause").getUnclippedBoundsInRoot()
        playing = false; rule.waitForIdle()
        assertEquals(was, rule.onNodeWithContentDescription("Play").getUnclippedBoundsInRoot())
    }

    /** A panel leaves the picture in sight. */
    @Test fun panelsRiseUnderThePicture() {
        var p by mutableStateOf<ChromePanel?>(ChromePanel.Tracks)
        rule.setContent { TouchTheme(stage = true) { Page(state, panel = p, onPanel = { p = it }) } }
        rule.waitForIdle()
        val picture = rule.onRoot().getUnclippedBoundsInRoot().let { uprightPicture(it.width, it.height, 24.dp)!! }
        assertTrue(rule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot().top >= picture.first + picture.second)
        rule.onNodeWithContentDescription("Subtitles: French").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("a pick leaves it open", ChromePanel.Tracks, p)
        rule.onNodeWithContentDescription("Close").performClick(); rule.waitForIdle()
        assertEquals(null, p)
        rule.onNodeWithContentDescription("Close").assertDoesNotExist()
    }

    /** The sheet under the film is the same glass as the panels over it: the film's light falls on it, from the film down. Without that light it is solid, and nothing of the page shows through. */
    @Test fun theSheetUnderTheFilmIsGlass() {
        val light = androidx.compose.runtime.mutableStateOf<FilmLight?>(null)
        rule.setContent { TouchTheme(stage = true) { androidx.compose.runtime.CompositionLocalProvider(LocalFilmLight provides light) { Page(state, panel = ChromePanel.Tracks) } } }
        fun shot(name: String): android.graphics.Bitmap { snap(name); return rule.onRoot().pixels("build/outputs/roborazzi/$device-player-$name.png") }
        val solid = shot("upright-solid")
        val (top, tall) = rule.onRoot().getUnclippedBoundsInRoot().let { uprightPicture(it.width, it.height, 24.dp)!! }
        val d = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics
        val b = app.aurora.touch.design.DemoScenes.draw("backdrop", 7).asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        val small = android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createScaledBitmap(b, 96, 54, true), 16, 9, true)
        rule.runOnUiThread { light.value = FilmLight(small.asImageBitmap(), androidx.compose.ui.geometry.Rect(0f, top.value * d.density, d.widthPixels.toFloat(), (top + tall).value * d.density)) }
        val glass = shot("upright-tracks")
        // Level with the cross, in the middle of the sheet, no word stands.
        val close = rule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot(); val x = glass.width / 2; val y = ((close.top + close.bottom).value / 2 * d.density).toInt()
        fun far(p: Int, q: Int) = listOf(16, 8, 0).sumOf { kotlin.math.abs((p shr it and 255) - (q shr it and 255)) }
        assertTrue("the film's light is in the glass", far(solid.getPixel(x, y), glass.getPixel(x, y)) > 12)
    }

    @Test fun theLastEpisodeHasNoNext() {
        rule.setContent { TouchTheme(stage = true) { Page(state.copy(hasNext = false)) } }
        rule.onNodeWithContentDescription("Next episode").assertDoesNotExist(); rule.onNodeWithContentDescription("Episodes").assertExists()
    }

    @Test fun theEndOfAFilmGoesSomewhere() {
        val next = app.aurora.silo.Item("m2", "movie", "Harbour Lights II", year = 2021, backdropUrl = "demo:backdrop/8/Harbour Lights II"); val like = (1..3).map { app.aurora.silo.Item("l$it", "movie", "Low Tide $it", year = 2010 + it, backdropUrl = "demo:backdrop/$it/Low Tide") }
        var played: String? = null; var rated: app.aurora.touch.Thumb? = null; var closed = 0; var opened: String? = null; val saved = androidx.compose.runtime.mutableStateListOf<String>()
        rule.setContent { TouchTheme(stage = true) { EndPage(Finale("Harbour Lights", null, next = next, more = like, picture = "demo:backdrop/5/Harbour Lights", logo = "demo:logo/5/Harbour Lights"), { it },
            EndPicks({ played = it.id }, { opened = it.id }, { it.id in saved }, { i, on -> if (on) saved += i.id else saved -= i.id }), { rated = it }) { closed++ } } }
        snap("end")
        rule.onNodeWithContentDescription(app.aurora.touch.Thumb.Love.label).assertIsDisplayed().performClick(); assertEquals(app.aurora.touch.Thumb.Love, rated)
        for (w in listOf("Not for me", "Like", "Love")) rule.onNodeWithText(w, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Play the next film").performScrollTo().performClick(); assertEquals("m2", played); played = null
        rule.onNodeWithContentDescription("Play Next in the series of films, Harbour Lights II, 2021").performScrollTo().performClick(); assertEquals("m2", played)
        rule.onNodeWithContentDescription("Play Low Tide 3, 2013").performScrollTo().performClick(); assertEquals("l3", played)
        // The words open its page, the plus keeps it.
        rule.onNodeWithText("Low Tide 2").performScrollTo().performClick(); assertEquals("l2", opened); assertEquals("l3", played)
        rule.onNodeWithContentDescription("Add Low Tide 1 to My List").performScrollTo().performClick(); assertEquals(listOf("l1"), saved.toList())
        rule.onNodeWithContentDescription("Remove Low Tide 1 from My List").assertExists()
        rule.onNodeWithContentDescription("Close").performScrollTo().performClick(); assertEquals(1, closed)
    }

    /** Both answers stand whole and in view, whatever the size of the letters and the screen. */
    @Test fun theQuestionWhetherSomebodyIsThereFits() {
        var go = 0; var close = 0
        rule.setContent { TouchTheme(stage = true) { Box(Modifier.fillMaxSize()) { Page(state); StillThere("Low Tide", { go++ }, { close++ }) } } }
        snap("still-watching"); rule.onNodeWithText("Are you still watching?").assertIsDisplayed()
        rule.onNodeWithText("Keep watching").assertIsDisplayed().performClick(); rule.onNodeWithText("Close").assertIsDisplayed().performClick(); assertEquals(1 to 1, go to close)
    }

    @Test fun nextUpAndTheTouchesFit() {
        var touches by mutableStateOf(false)
        var play = 0; var stay = 0
        rule.setContent { TouchTheme(stage = true) { Page(state, slot = { if (!touches) NextLine("S1:E2  ·  Low Tide", 9, false, { play++ }, { stay++ }) }, over = {
            if (touches) Box(Modifier.padding(top = 80.dp).fillMaxWidth().height(230.dp)) { app.aurora.touch.PictureTouches.all.maxBy { it.does.length }.let { TouchHint(it, Modifier.align(Alignment.Center).padding(16.dp)) } }
        }) } }
        snap("upright-next")
        rule.onNodeWithText("Next in 9").assertIsDisplayed()
        // It covers nothing: every button of the player stands clear of it, whole and in view.
        val offer = rule.onNodeWithContentDescription("Play next episode").assertIsDisplayed().getUnclippedBoundsInRoot(); val end = rule.onRoot().getUnclippedBoundsInRoot().bottom
        for (n in listOf("Time bar", "Pause", "Back 10 seconds", "Forward 30 seconds", "Sound and subtitles", "Episodes", "Next episode") + "More buttons") {
            val b = rule.onNodeWithContentDescription(n).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$n is in view without a scroll: ${b.bottom} of $end", b.bottom <= end)
            assertTrue("$n is clear of the offer", b.bottom <= offer.top || b.top >= offer.bottom)
        }
        // Nor does it touch the line that says which episode this is.
        val line = rule.onNodeWithText("S1:E1  ·  First Light", substring = true).getUnclippedBoundsInRoot(); val said = rule.onNodeWithText("Next in 9").getUnclippedBoundsInRoot()
        assertTrue("$said keeps clear of $line", said.top >= line.bottom + 16.dp)
        rule.onNodeWithContentDescription("Play next episode").performClick(); rule.onNodeWithContentDescription("Watch the credits").performClick()
        assertEquals(1 to 1, play to stay)
        touches = true
        snap("upright-touches")
        rule.onNodeWithText(app.aurora.touch.PictureTouches.all.maxBy { it.does.length }.does).assertIsDisplayed()
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneUprightPlayerTest : UprightPlayerBase("phone")

@Config(qualifiers = "w800dp-h1280dp-port-xhdpi", sdk = [34])
class TabletUprightPlayerTest : UprightPlayerBase("tablet")

@Config(qualifiers = "w360dp-h640dp-port-xhdpi", sdk = [34])
class SmallUprightPlayerTest : UprightPlayerBase("small")

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhonePlayerControlsTest : PlayerControlsBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPlayerControlsTest : PlayerControlsBase("tablet")
