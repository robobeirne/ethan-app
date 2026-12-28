package app.aurora.phone

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The phone app against each scenario of tools/fake-silo/server.py: what a real server does on a bad
 * day as well as a good one. Each test starts from a clean install (the test orchestrator clears the
 * app's data), and each checks what the server saw as well as what the screen shows.
 */
@RunWith(AndroidJUnit4::class)
class ScenarioTests {

    /** An episode left at 30 s: the page offers Resume and the player starts there, less the 5 s rewind. */
    @Test fun resumeStartsWhereTheEpisodeWasLeft(): Unit = with(Driver("resume", "resume")) {
        launch(); signIn()
        playFirstEpisode("Resume S1:E1")
        // 25 s is inside the intro (18 to 38 s), past the recap: Skip Intro, and no recap pill.
        glimpse("Skip Intro", 30_000)
        assertTrue("no recap pill when playback starts past the recap", !shows("Recap skipped"))
        snap("resumed")
        device.pressBack()
        find("First Light", 20_000)
        val s = waitState("the stream closed") { it.open.isEmpty() }
        assertTrue("the stream stopped past 18 s, not near the start: ${s.stopPositions}", s.stopPositions.all { it >= 18 })
    }

    /** A film in two versions: the one picked under More plays, and Play without saving keeps the pick and leaves no trace. */
    @Test fun pickedVersionAndIncognitoReachTheServer(): Unit = with(Driver("versions", "film")) {
        launch(); signIn()
        tap("More info")
        find("Night Signal")
        tapExact("More")
        tap("Version")
        find("720p")
        snap("versions")
        tap("720p")
        tapExact("Play")
        waitState("the 720p file started", 30_000) { it.startFiles == listOf("fm1a") }
        Thread.sleep(3_000)
        snap("film-playing")
        device.pressBack()
        find("Night Signal", 20_000)
        waitState("the stream closed") { it.open.isEmpty() }

        tapExact("More")
        tap("Play without saving to history")
        val s = waitState("a second start, of the picked file", 30_000) { it.starts.size == 2 }
        assertEquals("the picked version again", "fm1a", s.startFiles[1])
        assertEquals("Silo keeps no place for an incognito stream", "client", s.starts[1].optString("progress_persistence"))
        assertEquals("the first stream let Silo keep its place", "server", s.starts[0].optString("progress_persistence"))
        Thread.sleep(3_000)
        device.pressBack()
        find("Night Signal", 20_000)
        waitState("both streams closed") { it.open.isEmpty() }
    }

    /** A file with two sound tracks and two subtitle tracks: the player's sheet lists both languages of each. */
    @Test fun soundAndSubtitleTracksAreOffered(): Unit = with(Driver("tracks", "tracks")) {
        launch(); signIn(); playFirstEpisode()
        glimpse("Recap skipped", 45_000)
        tapControl("Sound and subtitles", opens = "Subtitles: French")
        find("Subtitles: French"); find("Subtitles: English"); find("Holding the subtitles button") // off is a switch above the languages
        snap("subtitle-menu")
        tap("Subtitles: French")
        Thread.sleep(1_500)
        snap("french-subtitles")
        // The sheet stays while languages are tried, until it is closed.
        tap("Close")
        // The clip is a minute long and the rest takes a while: it waits here.
        device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)
        // The sheet slides away, and a line on the picture says the choice for a few seconds more: until both are gone the sheet is not open anew.
        gone("Subtitles: French")
        // Subtitles and sound are the two halves of one sheet on a phone.
        tapControl("Sound and subtitles", opens = "Subtitles: French")
        tapExact("Sound")
        find("Sound: English"); find("Sound: French")
        snap("sound-menu")
        tap("Sound: French"); tap("Close")
        gone("Sound: French")
        val across = acrossTheScreen()
        // The picture switches between Fit and Fill, and the button then offers the way back.
        tapControl("Fill screen", opens = "Fit screen")
        snap("picture-fill")
        if (across) { device.pressBack(); find("Full screen") } // the film stands up again, and goes on
        device.pressBack() // out of the player: its own title names the episode too
        gone("Fit screen")
        find("First Light", 20_000)
        waitState("the stream closed") { it.open.isEmpty() }
    }

    /** A stream that stops sending data: the prompt comes, Try again opens a fresh stream where it was, and the stuck one is closed. */
    @Test fun stalledStreamOffersTryAgain(): Unit = with(Driver("stall", "stall")) {
        launch(); signIn(); playFirstEpisode()
        find("The stream stopped loading", 75_000)
        snap("stalled")
        tapExact("Try again")
        // The new stream starts near 21 s, inside the intro.
        glimpse("Skip Intro", 45_000)
        snap("recovered")
        val s = waitState("a second stream opened and the stuck one closed") { it.starts.size == 2 && it.starts[0].getString("session") in it.stopped }
        val at = s.starts[1].optDouble("start_position", 0.0)
        assertTrue("the second stream starts where the first stuck, not at 0: $at", at >= 10)
        device.pressBack()
        find("First Light", 20_000)
        waitState("every stream closed") { it.open.isEmpty() }
    }

    /** One connection dies under the film: it reads on over a new one, in the same stream, and nobody is asked anything. */
    @Test fun aDeadConnectionIsReplacedWithoutAWord(): Unit = with(Driver("deadline", "deadline")) {
        launch(); signIn(); playFirstEpisode()
        // The credits from 45 s offer the next episode: the film got past the place where the connection died, at about 21 s.
        glimpse("Next in", 120_000)
        snap("played-on")
        val s = state()
        // The credits are also where the next episode's stream opens ahead. That one is not a second try at this film.
        val here = s.starts.filter { it.getString("file") == "f1" }
        assertTrue("one stream all the way: $s", here.size == 1)
        assertTrue("beside it only the next episode, once: $s", s.starts.size <= 2 && s.starts.all { it.getString("file") in listOf("f1", "f2") })
        assertTrue("read again over a new connection", s.reads(here[0].getString("session")) >= 2)
        device.pressBack()
        waitState("both streams closed") { it.open.isEmpty() }
    }

    /** The account has used its streams: Silo's own words show, and nothing is left open. */
    @Test fun streamLimitShowsSilosMessage(): Unit = with(Driver("limit", "limit")) {
        launch(); signIn(); playFirstEpisode()
        find("as many videos at once", 30_000)
        snap("limit")
        tapExact("Close")
        find("Play S1:E1", 20_000)
        val s = state()
        assertTrue("the start was refused: $s", s.refusedStarts >= 1 && s.starts.isEmpty())
    }

    /** Home's first call meets an expired token: the app refreshes it and Home shows, with no sign-in again. */
    @Test fun expiredTokenIsRefreshed(): Unit = with(Driver("expired", "expired")) {
        launch(); signIn()
        snap("home")
        val s = state()
        assertTrue("the app refreshed its token once: $s", s.refreshes >= 1)
        assertEquals("one sign-in only", 1, s.logins)
    }

    /** A wrong password says so, in the TV app's words, and keeps the sign-in screen. */
    @Test fun wrongPasswordSaysSo(): Unit = with(Driver("bad-password", "badlogin")) {
        launch(); signIn(home = false)
        find("That username and password don’t match.", 20_000)
        snap("refused")
        // The button reads "Signing in…" until the answer is in, and the screen's text reaches the test a moment late.
        findExact("Sign in")
    }

    /** No server at the address: the app says it can't reach it. */
    @Test fun unreachableServerSaysSo(): Unit = with(Driver("unreachable")) {
        launch(); signIn(address = "10.0.2.2:9", home = false)
        find("Can’t reach your server", 30_000)
        snap("unreachable")
    }

    /** Two profiles, one behind a PIN: a wrong PIN is refused, the right one opens Home. */
    @Test fun pinProfileRefusesWrongPinThenOpens(): Unit = with(Driver("pin", "pin")) {
        launch(); signIn(home = false)
        find("Little one", 30_000)
        snap("profiles")
        tap("Grown-up")
        find("PIN for Grown-up")
        pad("0000")
        tapExact("Open")
        find("Wrong PIN")
        snap("wrong-pin")
        pad("1234")
        tapExact("Open")
        find("More info", 30_000)
        assertEquals(listOf("0000", "1234"), state().pins)
    }

    /** A PIN goes in on the app's own pad, a key for each digit. */
    private fun Driver.pad(pin: String) = pin.forEach { tapExact(it.toString()); Thread.sleep(150) }

    /** Home's first call fails and every call is slow: the app offers Try again, and Home comes. */
    @Test fun flakyServerRecovers(): Unit = with(Driver("flaky", "flaky")) {
        launch(); signIn(home = false)
        val until = System.currentTimeMillis() + 40_000
        while (System.currentTimeMillis() < until && !shows("More info")) {
            // The button leaves by itself once a tap has worked, also between this look and the next tap.
            if (shows("Try again")) { snap("problem"); tapIfThere("Try again") }
            Thread.sleep(500)
        }
        find("More info", 5_000)
        snap("home")
    }

    /** The episode as an HLS stream: it plays past the recap and the intro button comes. */
    @Test fun hlsStreamPlays(): Unit = playsThrough("hls")

    /** The episode as HEVC: it plays past the recap and the intro button comes. */
    @Test fun hevcFilePlays(): Unit = playsThrough("hevc")

    private fun playsThrough(scenario: String): Unit = with(Driver(scenario, scenario)) {
        launch(); signIn(); playFirstEpisode()
        glimpse("Recap skipped", 45_000)
        glimpse("Skip Intro", 30_000)
        snap("playing")
        assertTrue("no player error", !shows("This video stopped"))
        device.pressBack()
        find("First Light", 20_000)
        waitState("the stream closed") { it.open.isEmpty() }
    }

    /** Turning the phone on the title page and in the player: the page stays, and the player carries on with the same stream. */
    @Test fun rotationKeepsPageAndStream(): Unit = with(Driver("rotation")) {
        try {
            launch(); signIn()
            tap("More info")
            find("Play S1:E1")
            device.setOrientationLeft()
            find("Play S1:E1", 10_000)
            snap("title-landscape")
            device.setOrientationNatural()
            tap("Play S1:E1")
            glimpse("Recap skipped", 45_000)
            device.setOrientationRight()
            Thread.sleep(2_000)
            snap("player-turned")
            device.setOrientationLeft()
            glimpse("Skip Intro", 30_000)
            assertEquals("one stream, never reopened by a turn", 1, state().starts.size)
            device.pressBack()
            find("First Light", 20_000)
            waitState("the stream closed") { it.open.isEmpty() }
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    /**
     * Leaving mid-episode: Home pauses the film and gives its stream back to Silo, so nothing stays
     * open if Android then ends the app. Coming back opens a fresh stream at the same second, paused;
     * Back closes it. With every screen ended out of sight, the app comes back signed in. The restart
     * of the whole process runs in phone-e2e, which can end the app's process from outside it.
     */
    @Test fun leavingAndComingBackMidEpisode(): Unit = with(Driver("restart")) {
        launch(); signIn(); playFirstEpisode()
        glimpse("Recap skipped", 45_000)
        leavePaused()
        val left = waitState("the stream closed when the app left the screen") { it.starts.size == 1 && it.open.isEmpty() }
        val at = left.stopPositions.last()
        assertTrue("the stream stopped past the recap, at $at s", at >= 15)
        relaunch()
        val back = waitState("a fresh stream at the same second", 30_000) { it.starts.size == 2 }
        val from = back.starts.last().optDouble("start_position", -1.0)
        assertTrue("the second stream starts where the first stopped: $from s, stopped at $at s", from >= at - 1)
        // The player comes back paused; a tap brings its controls and the close button.
        Thread.sleep(2_000)
        assertTrue("no progress past the place while paused", state().positions
            .filter { it.optString("session") == back.starts.last().optString("session") }.all { it.optDouble("position") <= from + 2 })
        if (!shows("Close the player")) tapPicture()
        find("Close the player", 20_000)
        snap("back-in-player")
        device.pressBack()
        find("First Light", 20_000)
        waitState("the stream closed") { it.open.isEmpty() }

        // Android ends the screens of an app out of sight when it needs the room. Ending them by hand
        // runs the same path; the stream is closed already, and nothing reopens it.
        tap("Play S1:E1")
        glimpse("Recap skipped", 45_000)
        leavePaused()
        waitState("the third stream closed when the app left the screen") { it.starts.size == 3 && it.open.isEmpty() }
        endEveryScreen()
        relaunch()
        // Every screen ended, so the app starts afresh, still signed in: Home, or the page it kept.
        val until = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < until && !shows("More info") && !shows("S1:E1")) Thread.sleep(500)
        assertTrue("signed in after the restart", shows("More info") || shows("S1:E1"))
        assertTrue("no sign-in screen", !shows("Try the demo library"))
        assertTrue("no stream opened by the restart", state().let { it.starts.size == 3 && it.open.isEmpty() })
        snap("signed-in-after-restart")
    }

    /** Ends every screen of the app while it is out of sight, as Android does when it needs the room. */
    private fun endEveryScreen() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        inst.runOnMainSync {
            val monitor = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
            listOf(androidx.test.runner.lifecycle.Stage.PAUSED, androidx.test.runner.lifecycle.Stage.STOPPED)
                .flatMap { monitor.getActivitiesInStage(it) }
                .forEach { it.finish() }
        }
        inst.waitForIdleSync()
    }

    private fun Driver.relaunch() {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(1_000)
        dismissSystemDialog()
    }
}
