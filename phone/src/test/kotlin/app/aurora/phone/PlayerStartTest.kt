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
import app.aurora.silo.offline.OfflineManifest
import app.aurora.silo.offline.Owner
import app.aurora.silo.offline.Stage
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

    @Test fun aFilmPausedByHandStaysPaused() {
        screen.create().start(); untilLoaded()
        player.playWhenReady = false
        screen.stop(); org.robolectric.shadows.ShadowSystemClock.advanceBy(5, java.util.concurrent.TimeUnit.SECONDS); screen.restart()
        assertFalse(player.playWhenReady)
    }

    private fun set(name: String, v: Any?) = PlayerActivity::class.java.getDeclaredMethod("set" + name.replaceFirstChar(Char::uppercase), v?.javaClass?.let { if (it == java.lang.Boolean::class.java) Boolean::class.java else it } ?: Any::class.java).apply { isAccessible = true }.invoke(screen.get(), v)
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
