package app.aurora.phone

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The phone app on an emulator against tools/fake-silo/server.py: sign in, open the series, play
 * the first episode and act on its marks, then let Next Up carry on to the second. The fake server
 * keeps what the app reported, so the test also checks that every stream opened is closed again:
 * a Silo account counts streams, and one left open blocks the next device.
 *
 * Runs only where a fake server answers, on CI's emulator job, on a phone screen and again on a
 * tablet screen:
 *   ./gradlew :phone:connected<Brand>DebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099
 */
@RunWith(AndroidJUnit4::class)
class PlayerOnFakeServerTest {

    @Test fun twoEpisodesWithSkipsUndoAndNextUp(): Unit = with(Driver("player")) {
        launch()
        find("Try the demo library")
        snap("sign-in-empty")
        signIn()
        snap("home")
        playFirstEpisode()

        // 2 to 15 s is a recap the profile skips itself: the pill says so and offers it back.
        glimpse("Recap skipped", 45_000)
        // Tap at once: a screenshot first can take seconds on a busy emulator, the controls hide in
        // that time, and the pill moves down onto the time bar, so the tap lands on the bar instead.
        tapGlimpsed("Watch the recap")
        // Given back once, the recap plays and offers a Skip button instead.
        glimpse("Skip Recap", 15_000)
        snap("skip-recap")
        tapGlimpsed("Skip Recap")
        // 18 to 38 s is the intro: a button, never a skip by itself.
        glimpse("Skip Intro", 20_000)
        snap("skip-intro")
        tapGlimpsed("Skip Intro")

        // The credits from 45 s offer the next episode with a countdown. Upright it is a line under the film: "Next in 8".
        glimpse("Next in", 45_000)
        glimpse("Second Wind")
        // Tap at once here too: during a screenshot the countdown can run out, and the next episode starts by itself.
        tapGlimpsed("Play next episode")

        // The second episode plays from its start (its own recap is skipped again) and the first stream is closed.
        glimpse("Recap skipped", 45_000)
        snap("second-episode")
        waitState("the first episode's stream closed and the second opened") { s ->
            s.startFiles == listOf("f1", "f2") && s.starts[0].getString("session") in s.stopped
        }

        // Back leaves the player, and the second stream is closed too.
        device.pressBack()
        find("First Light", 20_000)
        snap("back-on-title")
        val end = waitState("both streams closed") { s -> s.open.isEmpty() }
        assertTrue("progress reported while playing", end.progress >= 1)
    }
}
