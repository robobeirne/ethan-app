package app.aurora.phone

import android.net.ConnectivityManager
import android.os.Looper
import androidx.media3.common.Player
import app.aurora.silo.Account
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.SiloJson
import app.aurora.silo.offline.Book
import app.aurora.silo.offline.LocalDownload
import app.aurora.silo.offline.OfflineLibrary
import app.aurora.silo.offline.OfflineManifest
import app.aurora.silo.offline.Owner
import app.aurora.silo.offline.Rated
import app.aurora.silo.offline.Stage
import app.aurora.touch.KidsMode
import app.aurora.touch.Prefs
import app.aurora.touch.clearTheTable
import kotlinx.coroutines.async
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A downloaded film starts by itself. With no server to ask it is ready before Android calls the
 * player's screen started, and it once stood paused at 0:00 for that reason.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PlayerStartTest {
    private val app = RuntimeEnvironment.getApplication()
    private lateinit var screen: ActivityController<PlayerActivity>

    @Before fun aFilmOnThePhoneAndNoConnection() {
        val owner = Owner("https://media.example", "a1", "p1")
        val film = LocalDownload("film", "e1", owner, contentId = "m1", title = "Night Signal", stage = Stage.Done, media = "media.mp4", bytes = 1, done = 1, assets = true, duration = 60.0)
        val dir = File(app.filesDir, "offline_downloads").apply { deleteRecursively() }
        File(dir, "film").mkdirs()
        File(dir, "book.json").writeText(SiloJson.encodeToString(Book.serializer(), Book(listOf(film))))
        File(dir, "film/manifest.json").writeText(SiloJson.encodeToString(OfflineManifest.serializer(), OfflineManifest(downloadId = "e1", contentId = "m1", title = "Night Signal", durationSeconds = 60.0)))
        File(dir, "film/media.mp4").writeBytes(silence(60))
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).setDefaultNetworkActive(false)
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).setActiveNetworkInfo(null)
        app.graph.store.apply { server = owner.server; accessToken = "t"; account = Account(id = "a1", username = "sam"); profile = Profile("p1", "Sam") }
        screen = Robolectric.buildActivity(PlayerActivity::class.java, PlayerActivity.intent(app, "Night Signal", PlayRequest("m1")))
    }

    /** A file the player reads for real: [seconds] of silence. An empty one fails on the player's own thread, sooner or later, and a film that failed is not played on. */
    private fun silence(seconds: Int): ByteArray {
        val rate = 8000; val size = rate * 2 * seconds
        return java.nio.ByteBuffer.allocate(44 + size).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray()); putInt(16)
            putShort(1); putShort(1); putInt(rate); putInt(rate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(size)
        }.array()
    }

    private val player: Player get() = PlayerActivity::class.java.getDeclaredField("player").apply { isAccessible = true }.get(screen.get()) as Player

    /** Runs the main thread until the file is in the player. */
    private fun untilLoaded() {
        val end = System.currentTimeMillis() + 10_000
        while (player.mediaItemCount == 0 && System.currentTimeMillis() < end) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() }
        assertTrue("the file reached the player", player.mediaItemCount == 1)
    }

    @Test fun aFileReadyBeforeTheScreenPlays() {
        screen.create(); untilLoaded()
        screen.start()
        assertTrue("the film stands paused", player.playWhenReady)
    }

    @Test fun aFileReadyAfterTheScreenPlays() {
        screen.create().start(); untilLoaded()
        assertTrue("the film stands paused", player.playWhenReady)
    }

    /** A moment away, for a message or a call turned down: the film goes on. Longer than a minute, and it waits. */
    @Test fun aMomentAwayPlaysOnAndALongTimeWaits() {
        screen.create().start().stop(); untilLoaded()
        assertFalse("it plays out of sight", player.playWhenReady)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(20, java.util.concurrent.TimeUnit.SECONDS)
        screen.restart()
        assertTrue("twenty seconds away: it plays on", player.playWhenReady)
        screen.stop()
        assertFalse("it plays out of sight", player.playWhenReady)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(70, java.util.concurrent.TimeUnit.SECONDS)
        screen.restart()
        assertFalse("over a minute away: it waits", player.playWhenReady)
    }

    /** Locked for a child, then a look at a message: it is locked when the film is back. */
    @Test fun aLockOutlivesALeave() {
        screen.create().start(); untilLoaded()
        set("locked", true)
        screen.stop(); org.robolectric.shadows.ShadowSystemClock.advanceBy(5, java.util.concurrent.TimeUnit.SECONDS); screen.restart()
        assertTrue("still locked", get("locked") == true)
    }

    // ---------- a child with the device ----------

    @Suppress("UNCHECKED_CAST")
    private fun inKidsMode(rated: Rated?) {
        // The book was read when the app began, so what it says of the film is changed where it is held.
        val book = OfflineLibrary::class.java.getDeclaredField("_book").apply { isAccessible = true }.get(app.graph.offline) as kotlinx.coroutines.flow.MutableStateFlow<Book>
        book.value = book.value.copy(items = book.value.items.map { it.copy(rated = rated) })
        app.graph.keep["prefs.p1.kidsMode"] = "on"
    }
    @org.junit.After fun noChild() { kids("off"); clearTheTable() }
    private fun kids(mode: String) { app.graph.keep["prefs.p1.kidsMode"] = mode; Prefs.load(app.graph); KidsMode.apply(app.graph, true) }
    private fun untilItSays(): String {
        val end = System.currentTimeMillis() + 15_000
        while (get("problem") == null && System.currentTimeMillis() < end) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() }
        return get("problem") as? String ?: "nothing"
    }

    /** Android may build the player first, with no page before it. A film no one may show a child does not play then either. */
    @Test fun inKidsModeAFileOfUnknownAgeDoesNotPlay() {
        inKidsMode(null)
        screen.create().start()
        org.junit.Assert.assertEquals(KidsMode.NOT_HERE, untilItSays())
        org.junit.Assert.assertEquals(0, player.mediaItemCount)
    }

    @Test fun inKidsModeAFilmForAChildPlays() {
        inKidsMode(Rated("U"))
        screen.create().start(); untilLoaded()
        assertTrue(player.playWhenReady)
    }

    /** The device goes to a child while a film plays in its small window: the film goes. */
    @Test fun aFilmEndsWhenKidsModeBegins() {
        screen.create().start(); untilLoaded()
        kids("on")
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(screen.get().isFinishing)
    }

    // ---------- a connection that drops ----------

    private val waits get() = PlayerActivity::class.java.getDeclaredField("line").apply { isAccessible = true }.get(screen.get()) != null
    /** A film that is not on this device, and nobody at the other end. */
    private fun farAway() { app.graph.store.server = "http://127.0.0.1:1"; screen = Robolectric.buildActivity(PlayerActivity::class.java, PlayerActivity.intent(app, "Far", PlayRequest("m9"))) }

    @Test fun withNoConnectionThePlayerWaitsAndSaysSo() {
        farAway(); screen.create().start()
        org.junit.Assert.assertEquals(PlayerWords.goesOn(), untilItSays()); assertTrue(waits)
        run("letLineGo")
        assertFalse("who pauses ends the wait", waits); assertTrue("and nothing promises it any more", get("problem") == PlayerWords.stopped(androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
    }

    @Test fun nothingWaitsOutOfSight() {
        farAway(); screen.create().start(); untilItSays()
        screen.stop(); assertFalse(waits)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(5, java.util.concurrent.TimeUnit.SECONDS); screen.restart()
        org.junit.Assert.assertEquals("back within a minute it waits on", PlayerWords.goesOn(), untilItSays()); assertTrue(waits)
        screen.pause().stop().destroy(); assertFalse(waits)
    }

    /** A connection that comes back ends the rest at once; the one that was there all along does not. */
    @Test fun aNewConnectionEndsTheWait() = kotlinx.coroutines.runBlocking {
        val net = shadowOf(app.getSystemService(ConnectivityManager::class.java))
        val before = net.networkCallbacks.toSet()
        val job = async(kotlinx.coroutines.Dispatchers.Unconfined) { LineBack.wait(app, null) }
        val ours = (net.networkCallbacks - before).single()
        assertFalse(job.isCompleted)
        ours.onAvailable(org.robolectric.shadows.ShadowNetwork.newInstance(77))
        assertTrue(kotlinx.coroutines.withTimeout(5_000) { job.await() })
        assertTrue("nothing listens on", (net.networkCallbacks - before).isEmpty())
        assertFalse("with no news the pause ends it", LineBack.wait(app, 20))
    }

    @Test fun theServerIsNotAskedForEver() {
        val all = generateSequence(0) { it + 1 }.map(LineBack::pause).takeWhile { it != null }.map { it!! }.toList()
        assertTrue(all.size in 5..12); org.junit.Assert.assertEquals("each rest is as long as the one before, or longer", all.sorted(), all)
        assertTrue(PlayerWords.lineGone(androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        assertFalse("a refusal is no lost line", PlayerWords.lineGone(androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS))
    }

    @Test fun aFilmPausedByHandStaysPaused() {
        screen.create().start(); untilLoaded()
        player.playWhenReady = false
        screen.stop(); org.robolectric.shadows.ShadowSystemClock.advanceBy(5, java.util.concurrent.TimeUnit.SECONDS); screen.restart()
        assertFalse(player.playWhenReady)
    }

    private fun set(name: String, v: Any?) = PlayerActivity::class.java.getDeclaredMethod("set" + name.replaceFirstChar(Char::uppercase), v?.javaClass?.let { when (it) { java.lang.Boolean::class.java -> Boolean::class.java; Integer::class.java -> Int::class.java; else -> it } } ?: Any::class.java).apply { isAccessible = true }.invoke(screen.get(), v)
    private fun get(name: String): Any? = PlayerActivity::class.java.getDeclaredMethod("get" + name.replaceFirstChar(Char::uppercase)).apply { isAccessible = true }.invoke(screen.get())
    private fun run(name: String) { PlayerActivity::class.java.getDeclaredMethod(name).apply { isAccessible = true }.invoke(screen.get()); shadowOf(Looper.getMainLooper()).idle() }

    /** Whoever asked for the credits is asked again at the very end, with no countdown, and is not carried off to the next episode. */
    @Test fun afterTheCreditsTheNextEpisodeWaits() {
        screen.create().start(); untilLoaded()
        val next = Item("e2", "episode", "Low Tide", seriesId = "s1")
        PlayerActivity::class.java.getDeclaredField("next").apply { isAccessible = true }.set(screen.get(), next)
        set("nextDismissed", true)
        run("ended")
        assertTrue("the card is back: ${get("nextUp")}", get("nextUp") == next && get("nextDismissed") == false)
        assertTrue("no countdown", get("countLeft") == null)
        val asked = PlayerActivity::class.java.getDeclaredField("request").apply { isAccessible = true }.get(screen.get()) as PlayRequest
        assertTrue("the film just seen is still the one in the player", asked.contentId == "m1")
    }

    private fun onward(id: String) { PlayerActivity::class.java.getDeclaredMethod("onward", Item::class.java).apply { isAccessible = true }.invoke(screen.get(), Item(id, "episode", "Low Tide", seriesId = "s1")); shadowOf(Looper.getMainLooper()).idle() }
    private val asked get() = (PlayerActivity::class.java.getDeclaredField("request").apply { isAccessible = true }.get(screen.get()) as PlayRequest).contentId

    /** Two episodes began by themselves. Before a third does, the player asks who is there, and stands still until someone says so. */
    @Test fun afterSomeEpisodesNobodyTouchedItAsks() {
        screen.create().start(); untilLoaded()
        onward("e2"); org.junit.Assert.assertEquals("e2", asked); onward("e3"); org.junit.Assert.assertEquals("e3", asked)
        onward("e4"); org.junit.Assert.assertEquals("the third waits", "e3", asked)
        assertTrue("it asks", get("wondering") != null); assertFalse("and is paused", player.playWhenReady)
    }

    /** A hand on the screen or on a button begins the count anew; Never never asks. */
    @Test fun aTouchBeginsTheCountAnew() {
        screen.create().start(); untilLoaded()
        onward("e2"); onward("e3"); screen.get().onUserInteraction(); onward("e4"); org.junit.Assert.assertEquals("e4", asked)
        onward("e5"); set("touched", 7); onward("e6"); org.junit.Assert.assertEquals("e6", asked)
        Prefs.chooseStillEpisodes(0); for (n in 7..12) onward("e$n"); org.junit.Assert.assertEquals("e12", asked); Prefs.chooseStillEpisodes(3)
    }

    /** Held upright, across the screen and back: one screen, one player, and the film goes on. */
    @Test fun turningKeepsTheFilm() {
        RuntimeEnvironment.setQualifiers("w411dp-h891dp-port-xxhdpi")
        screen.create().start().resume(); untilLoaded()
        val before = player; val at = screen.get()
        val on = org.robolectric.RuntimeEnvironment.getApplication().resources.configuration
        for (turn in listOf(android.content.res.Configuration.ORIENTATION_LANDSCAPE, android.content.res.Configuration.ORIENTATION_PORTRAIT)) {
            screen.configurationChange(android.content.res.Configuration(on).apply { orientation = turn; if (turn == android.content.res.Configuration.ORIENTATION_LANDSCAPE) { screenWidthDp = 891; screenHeightDp = 411 } })
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("the same screen", screen.get() === at && !at.isFinishing)
            assertTrue("the same player with its film", player === before && player.mediaItemCount == 1 && player.playWhenReady)
        }
    }
}
