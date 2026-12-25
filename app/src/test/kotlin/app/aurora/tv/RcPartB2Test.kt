package app.aurora.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.AudioTrack
import app.aurora.silo.Profile
import app.aurora.silo.Version
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.player.PlayGate
import app.aurora.tv.ui.player.nightModeHelp
import app.aurora.tv.ui.screens.LEAVE_ASK_MS
import app.aurora.tv.ui.screens.leaveAsk
import app.aurora.tv.ui.screens.versionNotes
import app.aurora.tv.ui.screens.versionSize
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

/** Faults from the 0.46.1 retest of the release-candidate check, Part B, on a Fire TV Cube. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class RcPartB2Test {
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
        graph.store.profile = Profile("p1", "Alex", isPrimary = true)
        PlayGate.open()
    }

    @After fun tearDown() { graph.profileChanged(); PlayGate.open() }

    private fun show(route: Route, ms: Long = 5000) { rule.setContent { AuroraRoot(graph, route) }; settle(ms) }
    private fun settle(ms: Long = 3000) {
        repeat((ms / 100).toInt()) { i ->
            Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
            if (i % 5 == 4) rule.onRoot().captureToImage()
        }
    }
    private fun key(k: Key, after: Long = 800) { rule.onRoot().performKeyInput { pressKey(k) }; settle(after) }
    private fun back(after: Long = 600) { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(after) }

    /** Back on Home read as dead: the second press came after the 3 s ask had run out, and only asked again. */
    @Test fun aSlowSecondBackOnHomeStillLeaves() {
        show(Route.Main())
        back()
        assertEquals("the ask stands", leaveAsk(), Toast.message)
        settle(5_000)
        assertEquals("still standing five seconds on", leaveAsk(), Toast.message)
        back()
        assertTrue("the app is leaving", rule.activity.isFinishing)
    }

    @Test fun anyOtherKeyEndsTheAsk() {
        show(Route.Main())
        back()
        assertEquals(leaveAsk(), Toast.message)
        key(Key.DirectionDown)
        assertNull("the ask went with the key", Toast.message)
        back()
        assertFalse("one Back after a key only asks", rule.activity.isFinishing)
        assertTrue("the ask stands for longer than it did", LEAVE_ASK_MS >= 8_000L)
    }

    /** Night mode on a Dolby Digital+ bitstream broke the sound to 2 channels, though its help said it passed untouched. */
    @Test fun nightModeSaysItLeavesABitstreamAlone() {
        assertTrue(nightModeHelp(bitstream = true).startsWith("Not for this sound"))
        assertTrue("names the receiver's own setting", "Dynamic range" in nightModeHelp(bitstream = true))
        assertTrue(nightModeHelp(bitstream = false).startsWith("Works on sound the Fire TV decodes"))
    }

    /** The Cube, woken with the TV off, started the film again by itself. */
    @Test fun aPlayFromOutsideIsHeldBackJustAfterTheAppComesBack() {
        PlayGate.hold(now = 1_000)
        assertFalse(PlayGate.lets("play", now = 2_000))
        assertTrue("the hold runs out", PlayGate.lets("play", now = 1_000 + PlayGate.HOLD_MS))
        PlayGate.hold(now = 1_000)
        PlayGate.open()
        assertTrue("a key on the remote ends the hold", PlayGate.lets("play", now = 2_000))
    }

    /** A version list showed a size on two rows of four. */
    @Test fun everyVersionRowCarriesASize() {
        val a = Version("1", resolution = "2160p", hdr = true, audioTracks = listOf(AudioTrack("dts", channels = 8, default = true)), fileSize = 55_000_000_000)
        val b = Version("2", resolution = "1080p", audioTracks = listOf(AudioTrack("ac3", channels = 6, default = true)), bitrate = 10_000, durationSeconds = 5_400.0)
        val c = Version("3", resolution = "720p", audioTracks = listOf(AudioTrack("aac", channels = 2, default = true)), bitrate = 4_000_000)
        val d = Version("4", resolution = "480p")
        assertEquals("55 GB", versionSize(a))
        assertEquals("from the bitrate and the length", "about 6.8 GB", versionSize(b))
        assertEquals("4 Mbps", versionSize(c))
        assertNull(versionSize(d))
        val notes = versionNotes(listOf(a, b, c, d))
        assertTrue(notes["1"]!!.endsWith("55 GB"))
        assertTrue(notes["2"]!!.endsWith("about 6.8 GB"))
        assertTrue(notes["3"]!!.endsWith("4 Mbps"))
    }
}
