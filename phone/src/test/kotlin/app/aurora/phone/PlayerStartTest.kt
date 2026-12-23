package app.aurora.phone

import android.net.ConnectivityManager
import android.os.Looper
import androidx.media3.common.Player
import app.aurora.silo.Account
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
        File(dir, "film/media.mp4").writeBytes(ByteArray(64))
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).setDefaultNetworkActive(false)
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).setActiveNetworkInfo(null)
        app.graph.store.apply { server = owner.server; accessToken = "t"; account = Account(id = "a1", username = "sam"); profile = Profile("p1", "Sam") }
        screen = Robolectric.buildActivity(PlayerActivity::class.java, PlayerActivity.intent(app, "Night Signal", PlayRequest("m1")))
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

    @Test fun aViewerWhoLeftInTheMeantimeComesBackToAPausedFilm() {
        screen.create().start().stop(); untilLoaded()
        assertFalse("it plays out of sight", player.playWhenReady)
        screen.start()
        assertFalse("coming back is paused, as for a stream", player.playWhenReady)
    }
}
