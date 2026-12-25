package app.aurora.tv

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.AudioTrack
import app.aurora.silo.Item
import app.aurora.silo.PlaybackPlan
import app.aurora.silo.SelectedTracks
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Stream
import app.aurora.silo.TrackIdentity
import app.aurora.silo.Version
import app.aurora.silo.lounge.DirectPlay
import app.aurora.silo.lounge.PlayerThread
import app.aurora.silo.lounge.SoundPick
import app.aurora.tv.device.DeviceCapabilities
import app.aurora.tv.ui.player.AudioSubtitlePanel
import app.aurora.tv.ui.player.PlayerHealth
import app.aurora.tv.ui.player.StalledCurtain
import app.aurora.tv.ui.player.soundAtStart
import app.aurora.tv.ui.player.soundTracks
import app.aurora.tv.ui.player.stereoNote
import app.aurora.tv.ui.screens.versionNotes
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A Fire TV Cube's report on 0.42.0, 15 December 2026: the screens and the device profile behind four faults. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class CubeReport42Test {
    @get:Rule val rule = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The panel reads the profile's own language and look of subtitles. */
    private val graph get() = ApplicationProvider.getApplicationContext<AuroraApp>().graph

    private fun settle(ms: Long = 1500) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).fetchSemanticsNodes().isNotEmpty()

    // A film with two files, as on the server: 4K with Dolby Digital+, and 1080p with TrueHD first and Dolby Digital second.
    private val uhd = Version("71", resolution = "2160p", hdr = true, audioTracks = listOf(AudioTrack("eac3", "eng", channels = 6, default = true)), fileSize = 21_000_000_000)
    private val hd = Version("72", resolution = "1080p", audioTracks = listOf(
        AudioTrack("truehd", "eng", channels = 8, default = true), AudioTrack("ac3", "eng", channels = 6), AudioTrack("ac3", "eng", title = "Commentary", channels = 2),
    ))
    private val film = Item("f1", type = "movie", title = "The Lighthouse Keeper", versions = listOf(uhd, hd))
    private fun started(asked: Version, playing: Version, sound: Int, delivery: String = "original_http", refused: String? = null) = StartedPlayback(
        film, asked, PlaybackPlan(delivery = delivery, stream = Stream("/s"), selectedTracks = SelectedTracks(audio = TrackIdentity("a", sound)), effectiveFileId = playing.fileId),
        "S1", "inst", "http://s/s", 0.0, refused,
    )

    @Test fun theFileSentAsItIsIsDeclaredWithoutAChannelCeiling() {
        val d = DeviceCapabilities.measure(ApplicationProvider.getApplicationContext(), "0.43.0").context.deliveries
        assertNull("5.1 in a file plays: the player mixes it down", d.getValue(SoundPick.ORIGINAL).maxChannels)
        assertEquals("a stream the server makes fits the receiver", 2, d.getValue("progressive").maxChannels)
        assertEquals(2, d.getValue("hls").maxChannels)
        assertTrue(SoundPick.CLAIM in d.getValue(SoundPick.ORIGINAL).validatedClaims)
        assertFalse("no claim on a stream the server makes", DirectPlay.DV8_CLAIM in d.getValue("hls").validatedClaims)
    }

    @Test fun theTelevisionIsReadAgainAndTheDecodersAreNot() {
        val graph = ApplicationProvider.getApplicationContext<AuroraApp>().graph
        val a = graph.device
        assertTrue("the same reading inside a few seconds", a === graph.device)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(6))
        assertFalse("a new reading after that: a television woken later is seen", a === graph.device)
        assertEquals("what the device decodes does not change", a.capabilities.codecsVideo, graph.device.capabilities.codecsVideo)
    }

    /** The sound of the file which plays, not of the file asked for. */
    @Test fun theSoundFollowsTheFileWhichPlays() {
        val st = started(asked = uhd, playing = hd, sound = 1)
        assertEquals(3, soundTracks(st))
        assertEquals("the plan's track is selected in the file", 1, soundAtStart(st))
        assertTrue(st.swapped); assertEquals("72", st.playing.fileId)
        // The plan says what reaches the device before the decoder does.
        val remade = started(uhd, hd, 1, delivery = "server_remux_progressive").let { it.copy(plan = it.plan.copy(effectiveRecipe = app.aurora.silo.EffectiveRecipe(audioCodec = "aac", audioChannels = 2))) }
        assertTrue("said from the plan alone", stereoNote(remade, playedChannels = null)!!.contains("5.1 sound into stereo"))
        assertNull("a file sent as it is loses nothing", stereoNote(st, 2))
    }

    /** The panel listed one row and marked none: no focus, no key did anything. It lists the playing file and a row takes the focus. */
    @Test fun theTrackPanelOfASwappedFileTakesTheFocus() {
        var picked = -1
        rule.setContent {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph) { AudioSubtitlePanel(started(asked = uhd, playing = hd, sound = 1), current = null, onAudio = { picked = it }, onSubtitle = {}) }
        }
        settle()
        assertTrue("the playing file's first track", has("TrueHD"))
        assertTrue(has("Commentary"))
        assertFalse("not the asked file's only track", has("Dolby Digital+"))
        val rows = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes()
        assertEquals("one row holds the focus", 1, rows.size)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/232-player-tracks-of-playing-file.png")
        assertEquals("nothing is picked for the viewer", -1, picked)
    }

    /** A plan which names a track the list does not have still leaves a row with the focus. */
    @Test fun aTrackNumberTheListLacksStillLeavesAFocusedRow() {
        rule.setContent {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides graph) { AudioSubtitlePanel(started(asked = uhd, playing = uhd, sound = 4), current = null, onAudio = {}, onSubtitle = {}) }
        }
        settle()
        assertEquals(1, rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes().size)
    }

    /** A player which stopped answering is not mended by a new stream: the restart comes first. */
    @Test fun aStuckPlayerOffersARestartFirst() {
        var asked = ""
        rule.setContent {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            StalledCurtain(film, PlayerThread.STUCK, canLower = false,
                onRetry = { asked = "retry" }, onLower = { asked = "lower" }, onBack = { asked = "back" }, onRestart = { asked = "restart" })
        }
        settle()
        assertTrue(has("The Lighthouse Keeper")); assertTrue(has("This film has stopped"))
        assertTrue(has("the player in this app has stopped answering"))
        assertFalse("the server is not blamed", has("server has sent nothing"))
        rule.onNodeWithText("Restart the app").assertIsFocused()
        assertTrue(has("Try again")); assertTrue(has("Back"))
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/233-player-stuck-restart.png")
        assertTrue("nothing is chosen for the viewer", asked.isEmpty())
    }

    @Test fun aLivingThreadsPlaceIsReadForTheLog() {
        val t = Thread { Thread.sleep(3_000) }.apply { name = "ExoPlayer:Playback"; start() }
        Thread.sleep(150)
        val lines = PlayerHealth.places(t)
        assertTrue(lines.first(), lines.first().startsWith("ExoPlayer:Playback (TIMED_WAITING): "))
        assertTrue("where it stands", "Thread.sleep" in lines.first())
        t.interrupt()
    }

    /** Two rows read "4K HDR / DTS 7.1" and nothing told them apart. */
    @Test fun twinVersionsAreToldApartBySize() {
        val a = Version("1", resolution = "2160p", hdr = true, audioTracks = listOf(AudioTrack("dts", channels = 8, default = true)), fileSize = 58_400_000_000)
        val b = Version("2", resolution = "2160p", hdr = true, audioTracks = listOf(AudioTrack("dts", channels = 8, default = true)), fileSize = 21_900_000_000)
        val c = Version("3", resolution = "2160p", hdr = true, audioTracks = listOf(AudioTrack("eac3", channels = 6, default = true)), fileSize = 14_000_000_000)
        val d = Version("4", resolution = "1080p", audioTracks = listOf(AudioTrack("truehd", channels = 8, default = true)), bitrate = 38_153)
        val notes = versionNotes(listOf(a, b, c, d))
        assertEquals("DTS 7.1 · 58 GB", notes["1"])
        assertEquals("DTS 7.1 · 21 GB", notes["2"])
        // Since 0.46.2 every row carries its size: the 0.46.1 retest found rows without one.
        assertEquals("Dolby Digital+ 5.1 · 14 GB", notes["3"])
        assertEquals("TrueHD 7.1 · 38 Mbps", notes["4"])
        // No size from the server: the bitrate tells twins apart.
        val e = Version("5", resolution = "1080p", audioTracks = listOf(AudioTrack("ac3", channels = 6)), bitrate = 9_800)
        val f = Version("6", resolution = "1080p", audioTracks = listOf(AudioTrack("ac3", channels = 6)), bitrate = 4_200_000)
        assertEquals(mapOf("5" to "Dolby Digital 5.1 · 9 Mbps", "6" to "Dolby Digital 5.1 · 4 Mbps"), versionNotes(listOf(e, f)))
        assertEquals("kilobits stay", 38_153L, app.aurora.tv.ui.screens.versionKbps(38_153))
        assertEquals("bits become kilobits", 24_897L, app.aurora.tv.ui.screens.versionKbps(24_897_000))
        assertEquals(900L, app.aurora.tv.ui.screens.versionKbps(900_000))
    }
}
