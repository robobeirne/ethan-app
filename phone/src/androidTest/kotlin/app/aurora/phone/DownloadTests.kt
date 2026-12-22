package app.aurora.phone

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Downloads against tools/fake-silo/server.py: Android's own job brings a file over, the player
 * plays it with every connection off, and each fault of a server or a link ends the way it should.
 */
@RunWith(AndroidJUnit4::class)
class DownloadTests {

    /** An episode comes over, then plays with no connection: skips, chapters, the next one. Its place goes up once the link is back. */
    @Test fun anEpisodePlaysWithNoConnection(): Unit = with(Driver("dl-offline", "dl")) {
        launch(); signIn(); tap("More info")
        tap("Download S1:E1"); allowNotifications()
        waitState("the server heard it arrived", 60_000) { it.completed == listOf("dl-e1") }
        find("S1:E1: Downloaded")
        snap("downloaded")
        offline {
            tap("Play S1:E1")
            find("Recap skipped", 30_000)
            snap("playing-offline")
            if (!shows("Chapters")) tapPicture()
            findExact("Chapters", 10_000).click()
            tap("Three")
            // 40 s, past the intro. The next episode is not on the phone, so no card comes.
            Thread.sleep(3_000)
            snap("third-chapter")
            device.pressBack()
            find("S1:E1: Downloaded", 20_000)
        }
        val s = waitState("the place went up once the link was back", 60_000) { st -> st.synced.any { it.optString("item") == "e1" } }
        assertTrue("past the third chapter's start: ${s.synced}", s.synced.last { it.optString("item") == "e1" }.getLong("position_ms") >= 39_000)
        assertTrue("no stream was opened: ${s.starts}", s.starts.isEmpty())
    }

    /** The whole season, then a start with no connection: the app opens on the downloads and plays one. */
    @Test fun aSeasonAndAStartWithNoConnection(): Unit = with(Driver("dl-season", "dl")) {
        launch(); signIn(); tap("More info")
        tap("Download Season 1"); tap("Original file"); allowNotifications()
        waitState("both episodes arrived", 90_000) { it.completed.toSet() == setOf("dl-e1", "dl-e2") }
        offline {
            startAfresh()
            find("You are offline", 30_000)
            snap("offline-start")
            tap("Open Test Pattern")
            find("Second Wind")
            snap("episodes")
            tap("Play S1:E2")
            find("Recap skipped", 30_000)
            snap("playing")
            device.pressBack()
            find("Second Wind", 20_000)
        }
        assertTrue("no stream was opened", state().starts.isEmpty())
    }

    /** The link drops at 40 % and the sign-in runs out: the file goes on from where it stopped. */
    @Test fun aCutTransferGoesOn(): Unit = with(Driver("dl-cut", "dl-cut")) {
        launch(); signIn(); tap("More info")
        tap("Download S1:E1"); allowNotifications()
        val s = waitState("it arrived in the end", 90_000) { it.completed == listOf("dl-e1") }
        assertEquals("two transfers: ${s.transfers}", 2, s.transfers.size)
        assertTrue("the second asked for the rest only: ${s.transfers}", s.transfers[0] == 0L && s.transfers[1] > 0)
        assertTrue("the sign-in was renewed", s.refreshes >= 1)
        find("S1:E1: Downloaded")
    }

    /** The server cleaned its file up: the app asks for it again and fetches it. */
    @Test fun aCleanedUpFileIsAskedForAgain(): Unit = with(Driver("dl-gone", "dl-gone")) {
        launch(); signIn(); tap("More info")
        tap("Download S1:E1"); allowNotifications()
        val s = waitState("it arrived in the end", 90_000) { it.completed == listOf("dl-e1") }
        assertEquals("asked for again once", 1, s.preparedAgain)
    }

    /** A file larger than the phone: it says so, and nothing comes over. */
    @Test fun aFileTooLargeSaysSo(): Unit = with(Driver("dl-huge", "dl-huge")) {
        launch(); signIn(); tap("More info")
        tap("Download S1:E1"); allowNotifications()
        find("Not enough free space", 45_000)
        snap("no-space")
        assertTrue("no byte was sent", state().transfers.isEmpty())
    }

    /** The administrator takes a download back: it leaves the phone when the app opens next, and the server hears so. */
    @Test fun aDownloadTakenBackLeavesThePhone(): Unit = with(Driver("dl-back", "dl-back")) {
        launch(); signIn(); tap("More info")
        tap("Download S1:E1"); allowNotifications()
        waitState("it arrived", 60_000) { it.completed == listOf("dl-e1") }
        device.pressHome()
        Thread.sleep(1_500)
        startAfresh()
        waitState("the entry was confirmed gone", 45_000) { it.removed == listOf("dl-e1") }
        tap("More info")
        find("Download S1:E1")
    }

    /** A film in a smaller copy: the size is asked, the server makes the file, it comes over and plays from the phone. */
    @Test fun aSmallerCopyIsMadeAndPlays(): Unit = with(Driver("dl-film", "dl-film")) {
        launch(); signIn(); tap("More info")
        find("Night Signal")
        findExact("Download").click()
        find("Original file")
        snap("quality")
        tap("5 Mbps"); allowNotifications()
        val s = waitState("the copy arrived", 90_000) { it.completed == listOf("dl-m1") }
        assertEquals("5mbps", s.downloads.single().getString("quality"))
        findExact("Downloaded", 20_000)
        findExact("Play").click()
        Thread.sleep(5_000)
        snap("playing")
        assertTrue("no player error", !shows("This video stopped"))
        device.pressBack()
        find("Night Signal", 20_000)
        assertTrue("the phone's own copy plays, with no stream", state().starts.isEmpty())
    }

    /** Android asks once whether the app shows notifications. The download goes on either way. */
    private fun Driver.allowNotifications() {
        val until = System.currentTimeMillis() + 6_000
        while (System.currentTimeMillis() < until) {
            device.findObject(By.text("Allow"))?.let { it.click(); return }
            Thread.sleep(300)
        }
    }

    /** Runs [block] with Wi-Fi and mobile data off, then waits for the link to the fake server. */
    private fun Driver.offline(block: () -> Unit) {
        try {
            device.executeShellCommand("svc wifi disable"); device.executeShellCommand("svc data disable")
            Thread.sleep(3_000)
            block()
        } finally {
            device.executeShellCommand("svc wifi enable"); device.executeShellCommand("svc data enable")
            val until = System.currentTimeMillis() + 60_000
            while (System.currentTimeMillis() < until && runCatching { state() }.isFailure) Thread.sleep(1_000)
        }
    }

    /** A new start from the launcher, with no page kept. */
    private fun Driver.startAfresh() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(1_500)
        dismissSystemDialog()
    }
}
