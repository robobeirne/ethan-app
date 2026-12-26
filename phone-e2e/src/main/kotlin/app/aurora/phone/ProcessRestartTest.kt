package app.aurora.phone

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Android ends the process of an app out of sight when it needs the room, and tells the app nothing.
 * This test does the same to the phone app mid-episode, from a process of its own, then starts it again.
 */
@RunWith(AndroidJUnit4::class)
class ProcessRestartTest {

    /**
     * The viewer leaves mid-episode; the stream goes back to Silo at once, so ending the process
     * leaves nothing open. The app comes back in a new process, signed in, in the player, paused at
     * the second the viewer left. Back closes that stream.
     */
    @Test fun processEndedMidEpisodeComesBackWhereItWas(): Unit = with(Driver("process-restart", "restart")) {
        device.executeShellCommand("pm clear $pkg")
        launch(); signIn(); playFirstEpisode()
        // Past the recap, which skips itself. The intro button stands for twenty seconds, the recap's notice for seven:
        // from this process one look at the screen can take longer than that.
        find("Skip Intro", 60_000)
        leavePaused()
        val left = waitState("the stream closed when the app left the screen") { it.starts.size == 1 && it.open.isEmpty() }
        val at = left.stopPositions.last()
        val before = pid()
        assertTrue("the app's process runs before Android ends it", before.isNotEmpty())

        // am kill ends only a process Android already counts as background. For a second or two
        // after Home the app still counts as recently seen, and Android ignores the command, so
        // send it again until the process is gone, as Android itself would when it needs the room.
        val until = System.currentTimeMillis() + 20_000
        while (pid().isNotEmpty() && System.currentTimeMillis() < until) {
            device.executeShellCommand("am kill $pkg")
            Thread.sleep(500)
        }
        assertTrue("the app's process ended (it was $before, now \"${pid()}\")", pid().isEmpty())
        assertTrue("nothing left open on the server", state().open.isEmpty())

        launch()
        val back = waitState("a fresh stream at the second the viewer left", 45_000) { it.starts.size == 2 }
        val after = pid()
        assertTrue("a new process ($before before, $after after)", after.isNotEmpty() && after != before)
        val from = back.starts.last().optDouble("start_position", -1.0)
        assertTrue("the stream starts where the first stopped: $from s, stopped at $at s", from >= at - 1)
        assertTrue("no sign-in screen", !shows("Try the demo library"))
        Thread.sleep(3_000)
        snap("back-after-restart")
        val session = back.starts.last().optString("session")
        assertTrue("paused: no progress past the place", state().positions.filter { it.optString("session") == session }.all { it.optDouble("position") <= from + 2 })
        if (!shows("Close the player")) tapPicture()
        find("Close the player", 20_000)
        device.pressBack()
        find("First Light", 20_000)
        waitState("every stream closed") { it.open.isEmpty() }
    }

    private fun Driver.pid(): String = device.executeShellCommand("pidof $pkg").trim()
}
