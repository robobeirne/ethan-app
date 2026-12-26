package app.aurora.phone

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import app.aurora.touch.design.DemoScenes
import android.graphics.ImageDecoder
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.DeviceProfile
import app.aurora.silo.InMemorySessionStore
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloException
import app.aurora.silo.SiloJson
import app.aurora.silo.SiloResponse
import app.aurora.silo.offline.Acting
import app.aurora.silo.offline.Book
import app.aurora.silo.offline.DownloadApi
import app.aurora.silo.offline.DownloadCapability
import app.aurora.silo.offline.DownloadEntry
import app.aurora.silo.offline.DownloadPage
import app.aurora.silo.offline.DownloadRequest
import app.aurora.silo.offline.LocalDownload
import app.aurora.silo.offline.Net
import app.aurora.silo.offline.OfflineHost
import app.aurora.silo.offline.OfflineLibrary
import app.aurora.silo.offline.OfflineManifest
import app.aurora.silo.offline.Owner
import app.aurora.silo.offline.ProgressEvent
import app.aurora.silo.offline.ProgressResult
import app.aurora.silo.offline.QualityOption
import app.aurora.silo.offline.Stage
import app.aurora.silo.offline.StatusEvent
import app.aurora.silo.offline.Why
import app.aurora.touch.Tab
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.io.files.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import app.aurora.touch.Notice
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The download buttons, the Downloads page, its settings and a start with no connection, on a phone
 * and a tablet. The titles are the demo library's; the downloads sit in a folder of the test's own.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DownloadsScreenBase(private val device: String) {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val owner = Owner("https://media.example", "a1", "p1")
    private val session = InMemorySessionStore("test").apply { server = owner.server; accessToken = "t"; account = Account(id = "a1", username = "sam"); profile = Profile("p1", "Sam") }
    private var net = Net.Free
    private var room = 41_300_000_000
    private var asked: DownloadRequest? = null
    private var played: PlayRequest? = null
    private var refuse: String? = null
    private var capability = DownloadCapability("available", allowed = true, enabled = true, presets = listOf("original", "10mbps", "5mbps", "2mbps"),
        options = listOf(QualityOption("original"), QualityOption("10mbps", 10_000, 1080), QualityOption("5mbps", 5_000, 1080), QualityOption("2mbps", 2_000, 720)),
        transcodeEnabled = true, transcodeAllowed = true, season = true, bulkQuality = true)

    private val api = object : DownloadApi {
        override fun downloadRequest(acting: app.aurora.silo.offline.Acting, id: String, from: Long, until: Long?, tag: String?): app.aurora.silo.SiloRequest = throw NotImplementedError()
        override fun refusal(code: Int, body: String): app.aurora.silo.SiloException = throw NotImplementedError()
        override suspend fun downloadCapability() = if (net == Net.None) throw SiloException(0, "offline") else capability
        override suspend fun createDownload(acting: Acting, request: DownloadRequest, cursor: String?): DownloadPage {
            refuse?.let { throw SiloException(403, it) }
            asked = request
            return DownloadPage(items = listOf(DownloadEntry(id = "new", contentId = request.contentId, episodeId = request.episodeId, status = "preparing", quality = request.quality, revision = 1)))
        }
        override suspend fun downloads(acting: Acting) = emptyList<DownloadEntry>()
        override suspend fun downloadManifest(acting: Acting, id: String): OfflineManifest = throw SiloException(404, "")
        override suspend fun removeDownload(acting: Acting, id: String) = Unit
        override suspend fun prepareDownload(acting: Acting, id: String): DownloadEntry = throw SiloException(404, "")
        override suspend fun reportDownload(acting: Acting, id: String, event: StatusEvent) = Unit
        override suspend fun openDownload(acting: Acting, id: String, from: Long, tag: String?): SiloResponse = throw SiloException(404, "")
        override suspend fun openAsset(acting: Acting, path: String): SiloResponse = throw SiloException(404, "")
        override suspend fun syncProgress(acting: Acting, events: List<ProgressEvent>) = emptyList<ProgressResult>()
    }
    private val host = object : OfflineHost {
        override fun start() = Unit
        override fun net() = this@DownloadsScreenBase.net
        override fun freeBytes() = room
        override fun wholeBytes() = 128_000_000_000
        override fun device(): DeviceProfile = PhoneCapabilities.measure(RuntimeEnvironment.getApplication(), "test")
        override suspend fun opens(path: String) = true
    }
    private lateinit var library: OfflineLibrary
    private lateinit var env: TouchEnv

    private fun film(id: String, title: String, stage: Stage, bytes: Long, done: Long = bytes, why: Why = Why.None, problem: String? = null, at: Double = 0.0) =
        LocalDownload(id, "e-$id", owner, contentId = id, title = title, year = 2024, stage = stage, why = why, problem = problem, bytes = bytes, done = done, media = "media.mp4", assets = true, addedAt = id.hashCode().toLong(), position = at, duration = 6_000.0)
    private fun episode(n: Int, stage: Stage = Stage.Done, watched: Boolean = false) =
        LocalDownload("ep$n", "e-ep$n", owner, contentId = "show", episodeId = "show-$n", title = listOf("First Light", "Second Wind", "Third Rail")[n - 1], seriesTitle = "Lowtide", season = 1, episode = n, stage = stage,
            bytes = 1_100_000_000, done = 1_100_000_000, media = "media.mp4", assets = true, addedAt = 5, watched = watched, duration = 3_000.0)

    /** Artwork as the download job leaves it on disk, drawn from the demo's scenes. */
    private fun artwork(key: String, kind: String, scene: String, seed: Int) {
        val f = File(tmp.root, "$key/artwork/$kind").apply { parentFile!!.mkdirs() }
        f.outputStream().use { DemoScenes.draw(scene, seed).asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Starts the app with [items] on the device. */
    private fun start(items: List<LocalDownload>, over: Catalog? = null) {
        File(tmp.root, "book.json").writeText(SiloJson.encodeToString(Book.serializer(), Book(items, capability = capability)))
        items.forEachIndexed { i, d ->
            File(tmp.root, d.key).mkdirs()
            if (d.stage == Stage.Done) File(tmp.root, "${d.key}/${d.media}").writeText("film")
            artwork(d.key, "poster", "poster", i + 11)
            artwork(d.key, "series_poster", "poster", 4)
            artwork(d.key, "backdrop", "still", i + 11)
        }
        library = OfflineLibrary(api, session, Path(tmp.root.path), host)
        val graph = RuntimeEnvironment.getApplication().graph
        env = object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override var demo = false
            override val catalog: Catalog get() = over ?: graph.demoCatalog
            override val offline get() = library
            override val keep: app.aurora.touch.Keep get() = shelf8
            override val asked = MutableStateFlow<Tab?>(null)
            override fun play(item: Item, request: PlayRequest) { played = request }
        }
        rule.setContent { TouchApp(env) }
    }

    private val shelf get() = listOf(
        film("m-a", "The Salt Road", Stage.Transferring, 5_200_000_000, 2_100_000_000),
        film("m-b", "Paper Harbour", Stage.Preparing, 0).copy(made = 0.42),
        film("m-c", "Glass Weather", Stage.Queued, 3_000_000_000, 0, Why.Wifi),
        film("m-d", "Night Signal", Stage.Failed, 3_000_000_000, 0, problem = "This device cannot play AV1 video, and your server makes no smaller copy of it."),
        film("m-e", "Long Shadows", Stage.Done, 4_100_000_000, at = 2_400.0),
        episode(1, watched = true), episode(2), episode(3),
    )

    private fun waitFor(text: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(hasText(text, substring = true) or hasContentDescription(text, substring = true), 10_000) }
    private fun press(m: SemanticsMatcher) = rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
    private fun press(text: String) = press(hasText(text) or hasContentDescription(text))
    private fun snap(name: String) {
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        // A sheet or a dialog is a window of its own, on top.
        rule.hung()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-downloads-$name.png")
    }

    @Before fun fresh() { app.aurora.touch.clearTheTable(); played = null; asked = null; readOnePicture() }

    /**
     * Robolectric 4.18 crashes when two pictures are the first it reads from files, at the same moment:
     * its native code keeps the thread that looks up the Java classes in one variable, with no lock
     * (JniConstants), and the second thread overwrites it. The test process then ends. So one picture
     * is read here, alone, before a page asks for several.
     */
    private fun readOnePicture() {
        val png = tmp.newFile("first.png")
        png.outputStream().use { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(png))
    }

    private val shelf8 = object : app.aurora.touch.Keep { val all = HashMap<String, String>(); override fun get(key: String) = all[key]; override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value } }

    // ---------- a child with the device ----------

    private val forAll = app.aurora.silo.offline.Rated("U"); private val adult = app.aurora.silo.offline.Rated("18")
    /** One film for everyone, one for adults, one nobody wrote a certificate down of, and a series for children. */
    private val mixed get() = listOf(film("k-a", "Paper Harbour", Stage.Done, 2_000_000_000).copy(rated = forAll), film("k-b", "Long Shadows", Stage.Done, 4_100_000_000).copy(rated = adult), film("k-c", "Night Signal", Stage.Done, 3_000_000_000),
        // Keys of their own: a test before this one may have been in the middle of deleting "ep1".
        episode(1).copy(key = "k-1", seriesRated = forAll), episode(2).copy(key = "k-2", seriesRated = forAll))
    private fun toAChild(noServer: Boolean) {
        shelf8["prefs.p1.kidsMode"] = "on"; shelf8["kids.pin.asked"] = "1"; if (noServer) net = Net.None
        val graph = RuntimeEnvironment.getApplication().graph
        start(mixed, app.aurora.touch.KidsMode.over(if (noServer) Gone(graph.demoCatalog) else graph.demoCatalog))
    }
    /** No server: every question fails. */
    private class Gone(c: Catalog) : Catalog by c {
        override suspend fun home() = throw SiloException(0, "offline")
        override suspend fun query(q: app.aurora.silo.CatalogQuery) = throw SiloException(0, "offline")
        override suspend fun libraries() = throw SiloException(0, "offline")
        override suspend fun item(id: String) = throw SiloException(0, "offline")
    }
    private fun shows(t: String) = rule.onAllNodes(hasText(t, substring = true) or hasContentDescription(t, substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** Flight mode, then the app again: the way round the lock there once was. */
    @Test fun offlineAChildSeesOnlyWhatPassesTheAgeCheck() {
        toAChild(noServer = true)
        waitFor("Ready to watch"); waitFor("Paper Harbour"); waitFor("Lowtide"); snap("kids-offline")
        for (t in listOf("Long Shadows", "Night Signal", "Edit", "Delete")) assertFalse(t, shows(t))
        press(hasContentDescription("Paper Harbour", substring = true)); assertEquals("k-a", played!!.contentId)
        press(hasContentDescription("Lowtide", substring = true)); waitFor("Second Wind"); snap("kids-offline-series")
        for (t in listOf("Edit", "Delete", "Options for")) assertFalse(t, shows(t))
    }

    /** The notification of a download leads to the page of downloads: a child's page of them. */
    @Test fun theNotificationOpensAChildsPage() {
        toAChild(noServer = false)
        waitFor("Hi, Sam!"); waitFor("Ready to watch"); snap("kids-home-ready")
        env.asked.value = Tab.Downloads
        rule.waitUntil(10_000) { rule.waitForIdle(); !shows("Hi, Sam!") }; waitFor("Paper Harbour"); snap("kids-downloads")
        for (t in listOf("Long Shadows", "Night Signal", "Edit", "Options for", "free")) assertFalse(t, shows(t))
        // Held down, a line does not go into Edit either.
        assertTrue(rule.onAllNodes(hasContentDescription("Paper Harbour", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)).fetchSemanticsNodes().isEmpty())
        env.asked.value = Tab.More; rule.waitForIdle(); assertFalse("no page of a grown-up's", shows("Sign out"))
    }

    /** No room left: a child is told who can help, and gets no list to delete from. */
    @Test fun aChildIsNotSentToDelete() {
        room = 1_100_000_000
        toAChild(noServer = false)
        waitFor("Hi, Sam!"); press("Films"); waitFor("Cartoons"); waitFor("Bramble Hollow"); press(hasContentDescription("Bramble Hollow", substring = true))
        waitFor("Download"); assertTrue("no More that holds a second Play alone", rule.onAllNodes(hasText("More") and hasClickAction()).fetchSemanticsNodes().isEmpty())
        press(hasText("Download") or hasContentDescription("Download"))
        waitFor("A grown-up can clear room."); snap("kids-no-room")
        assertFalse(shows("Make room")); assertFalse(shows("Choose downloads to delete"))
    }

    /** Simple mode has no page of downloads. What is here stands on its one page, also when the server does not answer. */
    @Test fun simpleModeShowsWhatIsReady() {
        shelf8["prefs.p1.simple"] = "true"; shelf8["prefs.p1.simplePin"] = "x"; net = Net.None
        start(mixed, Gone(RuntimeEnvironment.getApplication().graph.demoCatalog))
        waitFor("Ready to watch"); waitFor("Long Shadows"); snap("simple-offline")
        press(hasContentDescription("Long Shadows", substring = true)); assertEquals("k-b", played!!.contentId)
    }

    @Test fun onePressStopsEverythingOnItsWay() {
        start(shelf)
        env.asked.value = Tab.Downloads
        waitFor("Pause all"); press("Pause all")
        waitFor("Resume all")
        rule.waitUntil(5_000) { library.book.value.items.none { it.stage in listOf(Stage.Transferring, Stage.Preparing, Stage.Queued) } }
        assertEquals("what is kept stays as it is", 4, library.book.value.items.count { it.stage == Stage.Done })
    }

    @Test fun thePageShowsEveryStateAndPlays() {
        start(shelf)
        env.asked.value = Tab.Downloads
        waitFor("Long Shadows")
        snap("page")
        for (line in listOf("Your server is making this file: 42%", "Waiting for Wi-Fi", "cannot play this film’s picture format")) waitFor(line)
        press(hasContentDescription("Play Long Shadows", substring = true))
        assertEquals("m-e", played!!.contentId)
        assertNull("it goes on where it was", played!!.startAt)
        press(hasContentDescription("Options for The Salt Road"))
        waitFor("Pause")
        snap("options")
        press(hasText("Pause"))
        rule.waitUntil(5_000) { library.find("m-a")!!.stage == Stage.Paused }
    }

    @Test fun aSeriesOpensItsEpisodesAndEditDeletesSeveral() {
        start(shelf)
        env.asked.value = Tab.Downloads
        waitFor("Long Shadows")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription("Open Lowtide", substring = true))
        press(hasContentDescription("Open Lowtide", substring = true))
        waitFor("Third Rail")
        snap("series")
        press("Edit")
        waitFor("First Light")
        rule.waitForIdle()
        press(hasContentDescription("First Light", substring = true))
        press(hasContentDescription("Second Wind", substring = true))
        waitFor("Delete 2")
        snap("edit")
        press(hasText("Delete 2", substring = true))
        // Two at once are a question first, with the room they free.
        waitFor("Delete 2 downloads?")
        assertEquals("nothing goes before the answer", 3, library.mine().count { it.isEpisode })
        press(hasText("Delete 2 downloads, 2.2 GB") and hasClickAction())
        // Five seconds to think again, then the files go.
        waitFor("Undo")
        assertTrue("the files wait for the five seconds", File(tmp.root, "ep1").exists())
        rule.mainClock.advanceTimeBy(6_000)
        rule.waitUntil(5_000) { rule.waitForIdle(); library.mine().count { it.isEpisode } == 1 }
        rule.waitUntil(5_000) { rule.waitForIdle(); !File(tmp.root, "ep1").exists() && !File(tmp.root, "ep2").exists() }
        assertTrue("the third one stays", File(tmp.root, "ep3").exists())
    }

    /** What goes is hidden while Undo stands. After a change of place no such mark is left to hide a download of the next one. */
    @Test fun noMarkOfWhatGoesOutlivesAChangeOfPlace() {
        start(shelf.filter { it.stage == Stage.Done })
        env.asked.value = Tab.Downloads
        waitFor("Long Shadows"); press(hasContentDescription("Options for Long Shadows")); waitFor("Delete")
        press(hasText("Delete", substring = true)); waitFor("Undo")
        fun listed() = app.aurora.touch.Offline(library, library.book.value, emptyMap(), false).mine.any { it.key == "m-e" }
        rule.runOnUiThread {
            assertFalse("hidden while Undo stands", listed())
            app.aurora.touch.clearTheTable()
            assertTrue("its book has it still, and nothing hides it", listed())
        }
        rule.waitUntil(5_000) { rule.waitForIdle(); library.mine().none { it.key == "m-e" } }
    }

    @Test fun offlineStartsOnTheDownloads() {
        net = Net.None
        start(shelf.filter { it.stage == Stage.Done })
        waitFor("You are offline. These play without a connection.")
        snap("offline")
    }

    @Test fun anOnlineStartIsHomeAsEver() {
        start(shelf)
        waitFor("More info")
    }

    @Test fun aFilmAsksForItsQualityWithSizes() {
        start(emptyList())
        waitFor("More info")
        press("Films")
        waitFor("Genres")
        press("More info")
        waitFor("Rate")
        fun more() = rule.onAllNodes(hasContentDescription("More") and hasClickAction()).onFirst().getUnclippedBoundsInRoot()
        rule.waitForIdle(); val was = more()
        press(hasContentDescription("Download"))
        waitFor("Original file")
        snap("quality")
        assertEquals("nothing on the page moves under the open list", was, more())
        press(hasText("5 Mbps", substring = true))
        rule.waitUntil(5_000) { asked != null }
        assertEquals("5mbps", asked!!.quality)
        assertNull("the server picks the file to make it from", asked!!.fileId)
        waitFor("Download: ")
        everyWordStandsApart()
    }

    /** The narrowest phone in use: the words take a second row before they touch. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") fun theWordsStandApartOnASmallPhone() {
        room = 9_000_000_000
        start(emptyList())
        waitFor("More info"); press("Films"); waitFor("Genres"); press("More info"); waitFor("Rate")
        press(hasContentDescription("Download")); waitFor("9.0 GB free")
        press(hasText("5 Mbps", substring = true)); waitFor("Download: ")
        everyWordStandsApart("-small")
    }

    private fun everyWordStandsApart(size: String = "") {
        snap("title$size")
        wordsStandApart("Waiting")
        // Every state of the button leaves its neighbours alone, and so does every rating.
        rule.runOnUiThread { Notice.settle() }
        for ((stage, word) in listOf(Stage.Transferring to "42%", Stage.Done to "Downloaded", Stage.Paused to "Paused")) {
            library.pretend { it.copy(stage = stage, bytes = 5_000_000_000, done = 2_100_000_000) }
            waitFor(word); wordsStandApart(word); snap("title$size-" + stage.name.lowercase())
        }
    }

    /** The words under the buttons, as they are drawn: none touches the next, and none leaves the screen. */
    private fun wordsStandApart(fifth: String) {
        rule.waitForIdle()
        val all = listOf("My List", "Rate", "Mark watched", fifth, "More").map { w -> rule.onAllNodesWithText(w, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot() to w }
        for ((a, x) in all) for ((b, y) in all) if (x != y && a.top < b.bottom && b.top < a.bottom) assertTrue("$x and $y stand apart: $a $b", a.right + 7.dp <= b.left || b.right + 7.dp <= a.left)
        val wide = rule.onAllNodes(isRoot()).onFirst().getUnclippedBoundsInRoot().right
        for ((a, x) in all) assertTrue("$x is on the screen", a.left >= 0.dp && a.right <= wide)
    }

    private fun OfflineLibrary.pretend(change: (LocalDownload) -> LocalDownload) {
        val f = OfflineLibrary::class.java.getDeclaredField("_book").apply { isAccessible = true }.get(this)
        @Suppress("UNCHECKED_CAST") (f as MutableStateFlow<Book>).let { b -> b.value = b.value.copy(items = b.value.items.map(change)) }
    }

    /** No room for a film: Make room opens the downloads with what has been watched ticked, and once it is gone the sizes are back. */
    @Test fun makeRoomLeadsToTheDownloadsAndBack() {
        room = 4_200_000_000
        start(shelf.filter { it.stage == Stage.Done })
        waitFor("More info")
        press("Films"); waitFor("Genres"); press("More info"); waitFor("Rate")
        press(hasContentDescription("Download"))
        waitFor("Make room"); waitFor("1 GB is kept free for this ${device.substringBefore('-')}"); snap("make-room")
        press(hasText("Make room", substring = true))
        waitFor("What you have watched is ticked."); waitFor("Delete 1"); waitFor("1 of 3 episodes ticked"); snap("make-room-edit")
        press(hasText("Delete 1", substring = true))
        waitFor("Delete this download?"); waitFor("Lowtide")
        assertEquals("nothing goes before the answer", 4, library.mine().size)
        room = 9_000_000_000
        press(hasText("Delete it, 1.1 GB") and hasClickAction())
        waitFor("9.0 GB free"); waitFor("5 Mbps"); snap("make-room-made")
        assertEquals(3, library.mine().size); assertFalse(File(tmp.root, "ep1").exists())
    }

    /** With nothing to delete, the phone's own storage page is the way. */
    @Test fun withNothingToDeleteMakeRoomOpensThePhonesStorage() {
        var opened = 0
        val was = app.aurora.touch.MakeRoom.settings
        app.aurora.touch.MakeRoom.settings = { opened++ }
        try {
            room = 4_200_000_000
            start(emptyList()); waitFor("More info")
            press("Films"); waitFor("Genres"); press("More info"); waitFor("Rate")
            press(hasContentDescription("Download")); waitFor("Make room"); press(hasText("Make room", substring = true))
            rule.waitForIdle(); assertEquals(1, opened)
        } finally { app.aurora.touch.MakeRoom.settings = was }
    }

    /** A copy larger than what is free says so before it starts, and cannot be picked. */
    @Test fun aSizeThatDoesNotFitIsSaidBeforeItStarts() {
        room = 4_200_000_000
        start(emptyList())
        waitFor("More info")
        press("Films"); waitFor("Genres"); press("More info"); waitFor("Rate")
        press(hasContentDescription("Download"))
        waitFor("more"); waitFor("4.2 GB free")
        snap("does-not-fit")
        val large = rule.onAllNodes(hasText("Needs ", substring = true)).fetchSemanticsNodes()
        assertTrue("the sizes that do not fit say what they miss", large.isNotEmpty())
        assertTrue("and they are not for pressing", rule.onAllNodes(hasText("Needs ", substring = true) and hasClickAction() and androidx.compose.ui.test.isEnabled()).fetchSemanticsNodes().isEmpty())
        press(hasText("2 Mbps", substring = true))
        rule.waitUntil(5_000) { asked != null }
        assertEquals("2mbps", asked!!.quality)
    }

    /** The arrow at an episode starts at once with the usual size, unless there is no room for it. */
    @Test fun anEpisodeWithNoRoomAsksForASize() {
        room = 1_200_000_000
        start(emptyList())
        waitFor("More info")
        press("Series"); waitFor("Genres"); press("More info")
        waitFor("Options for Season 1")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription("Download S1:E1", substring = true))
        press(hasContentDescription("Download S1:E1", substring = true))
        waitFor("Needs "); snap("episode-no-room")
        assertNull("nothing starts by itself", asked)
    }

    @Test fun aRefusalShowsTheServersWords() {
        refuse = "You have reached your limit of 10 downloads."
        start(emptyList())
        waitFor("More info")
        press("Films"); waitFor("Genres"); press("More info"); waitFor("Rate")
        press(hasContentDescription("Download"))
        press(hasText("Original file", substring = true))
        waitFor("You have reached your limit of 10 downloads.")
        assertTrue(library.mine().isEmpty())
    }

    @Test fun aSeasonHasOneButtonAndEachEpisodeItsOwn() {
        start(emptyList())
        waitFor("More info")
        press("Series"); waitFor("Genres"); press("More info")
        waitFor("Options for Season 1")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription("Download S1:E1", substring = true))
        snap("episodes")
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription("Options for Season 1"))
        press(hasContentDescription("Options for Season 1")); waitFor("Mark season as watched"); waitFor("Download the whole series"); snap("season-options")
        press(hasText("Download the season"))
        waitFor("episodes")
        snap("season")
        // The files as they are would not fit on this device. The small copies do.
        press(hasText("2 Mbps", substring = true))
        rule.waitUntil(5_000) { asked != null }
        assertEquals(true, asked!!.series); assertEquals(1, asked!!.season)
    }

    @Test fun noButtonWhereTheServerHasNoDownloads() {
        capability = DownloadCapability("available")
        start(emptyList())
        waitFor("More info")
        press("Films"); waitFor("Genres"); press("More info"); waitFor("Rate")
        assertTrue(rule.onAllNodes(hasContentDescription("Download")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun settingsAndSigningOut() {
        start(shelf)
        waitFor("More info")
        rule.place("You", "Sign out")
        waitFor("Sign out")
        snap("you")
        press("Settings"); waitFor("Playback")
        // A tablet shows the list and a page side by side: the list is the one with the search field.
        val list = hasScrollToNodeAction() and hasAnyDescendant(hasText("Search settings"))
        rule.onAllNodes(list).onLast().performScrollToNode(hasText("Downloads"))
        press(hasText("Downloads") and hasAnyAncestor(hasScrollToNodeAction()))
        waitFor("Download on mobile data")
        waitFor("Other"); snap("settings")
    }

    @Test fun signingOutAsksFirst() {
        start(shelf)
        waitFor("More info")
        rule.place("You", "Sign out"); waitFor("Sign out")
        press("Sign out")
        waitFor("Sign out and delete the downloads?")
        snap("sign-out")
        press("Cancel")
        assertEquals(shelf.size, library.mine().size)
    }
}

@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PhoneDownloadsScreenTest : DownloadsScreenBase("phone")

@Config(sdk = [34], qualifiers = "w1280dp-h800dp-land-xhdpi")
class TabletDownloadsScreenTest : DownloadsScreenBase("tablet")
