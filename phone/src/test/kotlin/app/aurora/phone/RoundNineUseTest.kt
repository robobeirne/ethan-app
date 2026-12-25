package app.aurora.phone

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import app.aurora.silo.Account
import app.aurora.silo.Catalog
import app.aurora.silo.ClientInfo
import app.aurora.silo.DeviceProfile
import app.aurora.silo.InMemorySessionStore
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.SessionStore
import app.aurora.silo.SiloClient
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
import app.aurora.silo.offline.Rated
import app.aurora.silo.offline.Stage
import app.aurora.silo.offline.StatusEvent
import app.aurora.silo.offline.Why
import app.aurora.touch.Keep
import app.aurora.touch.KidsMode
import app.aurora.silo.PlayRequest
import app.aurora.touch.Prefs
import app.aurora.touch.Tab
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import app.aurora.touch.clearTheTable
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.io.files.Path
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread

/** The steps both halves of round nine share. */
@OptIn(ExperimentalTestApi::class)
abstract class NineSteps(protected val device: String) {
    protected abstract val page: ComposeTestRule
    protected fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    protected fun shows(m: SemanticsMatcher) = page.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    protected fun waitFor(m: SemanticsMatcher) = page.orPicture(this) { page.waitUntilAtLeastOneExists(m, 10_000) }
    protected fun waitFor(t: String) = waitFor(words(t))
    protected fun gone(t: String) = page.orPicture(this) { page.waitUntil(8_000) { page.waitForIdle(); !shows(words(t)) } }
    protected fun tap(m: SemanticsMatcher) { page.onAllNodes(m and hasClickAction()).onLast().performSemanticsAction(SemanticsActions.OnClick); page.waitForIdle() }
    protected fun tap(t: String) = tap(hasText(t) or hasContentDescription(t))
    protected fun boxes(m: SemanticsMatcher): List<Rect> = page.onAllNodes(m).fetchSemanticsNodes().map { it.boundsInRoot }
    protected fun snap(name: String) { page.mainClock.advanceTimeBy(800); page.waitForIdle(); page.hung(); page.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-nine-$name.png") }
    /** Brings [m] into view in whichever list of the page holds it, once the page has it. */
    protected fun find(m: SemanticsMatcher) {
        val end = System.currentTimeMillis() + 10_000
        while (!shows(m) && System.currentTimeMillis() < end) {
            for (i in page.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices) { if (shows(m)) return; runCatching { page.onAllNodes(hasScrollToNodeAction())[i].performScrollToNode(m) }; page.waitForIdle() }
            Thread.sleep(50); page.mainClock.advanceTimeBy(100)
        }
    }
}

/** Round nine in the app: Back goes where one came from, nothing is silent, and what was chosen is said and kept. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundNineUseBase(device: String) : NineSteps(device) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    override val page: ComposeTestRule get() = rule

    @Before fun fresh() = clearTheTable()
    @After fun away() { clearTheTable(); Prefs.chooseForeignApart(true) }

    protected fun into() { waitFor("Try the demo library"); tap("Try the demo library"); waitFor("Alex"); tap("Alex"); waitFor("Continue watching") }
    protected fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle() }
    protected fun settings(name: String) {
        rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        find(hasText(name)); waitFor(name)
        tap(hasText(name)); rule.waitForIdle()
    }
    private val chosen = SemanticsMatcher("the tab in view") { it.config.getOrNull(SemanticsProperties.Selected) == true && it.config.getOrNull(SemanticsProperties.Role) == androidx.compose.ui.semantics.Role.Tab }

    /** From Films to Search and back: Films, not Home. Then Home, and no further. */
    @Test fun backGoesToTheTabBefore() {
        into(); tap("Films"); waitFor("Genres"); tap("Search"); gone("Genres")
        back(); waitFor("Genres"); back(); waitFor("Continue watching"); assertFalse(rule.activity.isFinishing)
    }

    /** The first tap on Search shows its page. Whoever taps again wants to type. */
    @Test fun theKeyboardWaitsForTheSecondTap() {
        into(); tap("Search"); waitFor(hasSetTextAction()); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        val field = SemanticsMatcher.expectValue(SemanticsProperties.Focused, true) and hasSetTextAction()
        assertFalse("nothing was searched before", shows(field)); snap("search")
        tap(hasText("Search") or hasContentDescription("Search")); waitFor(field)
    }

    /** The choice stands with Home's, says what it does, and is kept. */
    @Test fun titlesInOtherLanguagesHaveAChoice() {
        into(); settings("Home screen"); find(words("Titles in other languages")); waitFor("In International"); snap("home-settings")
        tap(hasText("Titles in other languages")); waitFor("Among all titles"); snap("tongues"); tap(words("Among all titles"))
        rule.waitUntil(5_000) { rule.waitForIdle(); !Prefs.foreignApart }
        waitFor("Among all titles")
    }

    /** A long list has a field to find a word in. */
    @Test fun everyLanguageCanBeFound() {
        into(); settings("Language and subtitles"); find(words("Audio language")); tap(words("Audio language")); waitFor("Find a language"); waitFor("English"); snap("languages")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("gre"); waitFor("Greek"); snap("languages-found")
        assertFalse(shows(hasText("Danish"))); tap(words("Greek")); gone("Find a language"); waitFor("Greek")
    }

    /** One tap moves a row to the top. */
    @Test fun aRowGoesToTheTopInOneTap() {
        into(); settings("Home screen"); find(words("Which rows Home shows")); tap(words("Which rows Home shows")); waitFor("Tap a row to hide it"); snap("rows")
        val rows = SemanticsMatcher("a row") { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.endsWith(", shown") } == true }
        fun names() = rule.onAllNodes(rows).fetchSemanticsNodes().sortedBy { it.boundsInRoot.top }.map { it.config[SemanticsProperties.ContentDescription].first().removeSuffix(", shown") }
        val third = names()[2]; tap(hasContentDescription("Move $third to the top")); rule.waitForIdle()
        find(words("$third, shown")); rule.waitUntil(5_000) { rule.waitForIdle(); names().first() == third }
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundNineUseTest : RoundNineUseBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundNineUseTest : RoundNineUseBase("tablet")

/** The first row of Home stands clear of the bar, or is cut in its picture: never in its words. */
abstract class RoundNineHomeBase(device: String) : RoundNineUseBase(device) {
    @Test fun theFirstRowIsNotCutInItsWords() {
        into(); rule.waitForIdle(); snap("home")
        val dp = rule.activity.resources.displayMetrics.density
        val bar = boxes(hasText("Series") and hasClickAction()).last()
        val left = rule.onAllNodes(hasText(" left", substring = true), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }
        // The first is the big picture's own line.
        val under = left.filter { it.top > left.first().bottom + 40 * dp }
        assertTrue("$under, the bar $bar", under.none { it.bottom > bar.top && it.top < bar.bottom })
    }
}

@Config(qualifiers = "w360dp-h640dp-port-xhdpi", sdk = [34])
class SmallRoundNineUseTest : RoundNineHomeBase("small")

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34], fontScale = 1.6f)
class LargeRoundNineUseTest : RoundNineHomeBase("large")

/** Round nine with downloads on the device, a child who holds it, and a server that knows a password. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class RoundNineDoorsTest : NineSteps("phone") {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()
    override val page: ComposeTestRule get() = rule

    private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
    private val seen = Collections.synchronizedList(ArrayList<String>())
    private val session = InMemorySessionStore("nine").apply { server = "http://127.0.0.1:${socket.localPort}"; accessToken = "t"; refreshToken = "r"; account = Account(id = "a1", username = "sam"); profile = Profile("p1", "Sam") }
    private val owner = Owner(session.server!!, "a1", "p1")
    private val keep9 = object : Keep { val all = HashMap<String, String>(); override fun get(key: String) = all[key]; override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value } }
    private var net = Net.Free
    private var lock: ((() -> Unit) -> Unit)? = null
    private var asked: DownloadRequest? = null
    private lateinit var library: OfflineLibrary
    private lateinit var env: TouchEnv

    private val can = DownloadCapability("available", allowed = true, enabled = true, presets = listOf("original", "2mbps"),
        options = listOf(QualityOption("original"), QualityOption("2mbps", 2_000, 720)), transcodeEnabled = true, transcodeAllowed = true, season = true, bulkQuality = true)
    private val api = object : DownloadApi {
        override fun downloadRequest(acting: Acting, id: String, from: Long, until: Long?, tag: String?): app.aurora.silo.SiloRequest = throw NotImplementedError()
        override fun refusal(code: Int, body: String): SiloException = throw NotImplementedError()
        override suspend fun downloadCapability() = can
        override suspend fun createDownload(acting: Acting, request: DownloadRequest, cursor: String?): DownloadPage {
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
        override fun net() = this@RoundNineDoorsTest.net
        override fun freeBytes() = 41_300_000_000
        override fun wholeBytes() = 128_000_000_000
        override fun device(): DeviceProfile = PhoneCapabilities.measure(RuntimeEnvironment.getApplication(), "test")
        override suspend fun opens(path: String) = true
    }

    @Before fun fresh() {
        clearTheTable()
        // One picture alone first: see DownloadsScreenTest.readOnePicture.
        val png = tmp.newFile("first.png"); png.outputStream().use { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(png))
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching {
                socket.accept().use { s ->
                    val r = s.getInputStream().bufferedReader(); val first = r.readLine() ?: return@use; var size = 0
                    while (true) { val l = r.readLine(); if (l.isNullOrEmpty()) break; if (l.startsWith("content-length", true)) size = l.substringAfter(':').trim().toInt() }
                    val sent = CharArray(size); var n = 0; while (n < size) { val got = r.read(sent, n, size - n); if (got < 0) break; n += got }
                    val path = first.split(' ')[1].substringBefore('?'); seen += path
                    val (code, body) = when {
                        path.endsWith("/auth/login") -> if ("\"right\"" in String(sent)) 200 to """{"access_token":"AT","refresh_token":"RT","user":{"id":"a1","username":"sam"}}""" else 401 to """{"title":"no","status":401}"""
                        path.endsWith("/auth/logout") -> 200 to "{}"
                        else -> 404 to """{"title":"not found","status":404}"""
                    }
                    val b = body.toByteArray()
                    s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
                }
            }
        }
    }
    @After fun away() { socket.close(); clearTheTable(); Prefs.chooseKidsMode(""); Prefs.chooseGrownPin("") }

    private fun film(id: String, title: String, stage: Stage, why: Why = Why.None, byChild: Boolean = false, who: Owner = owner) =
        LocalDownload(id, "e-$id", who, contentId = id, title = title, year = 2024, stage = stage, why = why, bytes = 5_000_000_000, done = if (stage == Stage.Done) 5_000_000_000 else 2_100_000_000, media = "media.mp4", assets = true,
            addedAt = id.hashCode().toLong(), duration = 6_000.0, rated = Rated("U"), byChild = byChild)

    private fun start(items: List<LocalDownload> = emptyList(), child: Boolean = false) {
        if (child) { keep9["prefs.p1.kidsMode"] = "on"; keep9["kids.pin.asked"] = "1" }
        File(tmp.root, "book.json").writeText(SiloJson.encodeToString(Book.serializer(), Book(items, capability = can)))
        items.forEach { d -> File(tmp.root, d.key).mkdirs(); if (d.stage == Stage.Done) File(tmp.root, "${d.key}/${d.media}").writeText("film") }
        library = OfflineLibrary(api, session, Path(tmp.root.path), host)
        val graph = RuntimeEnvironment.getApplication().graph
        val client = SiloClient(session, ClientInfo("Test", version = "test"))
        env = object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override val silo: SiloClient get() = client
            override var demo = false
            override val catalog: Catalog = if (child) KidsMode.over(graph.demoCatalog) else TwoFiles(graph.demoCatalog)
            override val offline get() = library
            override val keep: Keep get() = keep9
            override val asked = MutableStateFlow<Tab?>(null)
            override fun play(item: Item, request: PlayRequest) = Unit
            override fun deviceLock(): ((() -> Unit) -> Unit)? = lock
        }
        rule.setContent { TouchApp(env) }
    }
    /** Each film in a second, smaller file too. */
    private class TwoFiles(private val c: Catalog) : Catalog by c {
        override suspend fun item(id: String) = c.item(id).let { i -> i.copy(versions = i.versions + i.versions.take(1).map { it.copy(fileId = it.fileId + "-small", resolution = "720p", hdr = false) }) }
    }
    private fun type(text: String) { rule.onAllNodes(hasSetTextAction()).onLast().performTextInput(text); rule.waitForIdle() }
    /** The server answers on a thread of its own. */
    private fun await(t: String) = rule.orPicture(this) { rule.waitUntil(15_000) { Thread.sleep(20); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); shows(words(t)) } }

    @Test fun aChildIsToldWhyItDoesNotPlayYet() {
        start(listOf(film("n-a", "The Salt Road", Stage.Transferring), film("n-b", "Paper Harbour", Stage.Queued, Why.Wifi)), child = true)
        waitFor("Hi, Sam!"); env.asked.value = Tab.Downloads; waitFor("The Salt Road")
        tap(words("The Salt Road")); waitFor("Not here yet: 42%"); snap("not-yet")
        tap(words("Paper Harbour")); waitFor("Not here yet: it waits for Wi-Fi")
    }

    @Test fun aChildCallsOffOnlyWhatItBegan() {
        start(listOf(film("n-a", "The Salt Road", Stage.Transferring), film("n-b", "Paper Harbour", Stage.Paused, byChild = true), film("n-c", "Glass Weather", Stage.Done, byChild = true)), child = true)
        waitFor("Hi, Sam!"); env.asked.value = Tab.Downloads; waitFor("Paper Harbour")
        val dots = hasContentDescription("Options for", substring = true) and hasClickAction()
        assertEquals("its own that is not here, and no other", 1, boxes(dots).size)
        tap(dots); waitFor("Cancel the download"); snap("child-cancel"); tap(words("Cancel the download"))
        rule.waitUntil(5_000) { rule.waitForIdle(); library.mine().none { it.key == "n-b" } }
        assertEquals(2, library.mine().size)
    }

    /** With neither PIN nor lock the password opens the grown-ups' list. A wrong one opens nothing, and the session goes on. */
    @Test fun thePasswordOpensTheGrownUpsDoor() {
        start(child = true); waitFor("Grown-ups"); tap("Grown-ups"); waitFor("What is")
        val sum = Regex("What is (\\d+) (?:×|times|x) (\\d+)").find(rule.onAllNodes(hasText("What is", substring = true)).onFirst().fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text })!!
        (sum.groupValues[1].toInt() * sum.groupValues[2].toInt()).toString().forEach { tap(hasText("$it") or hasContentDescription("$it")) }
        waitFor("Use the Silo password"); snap("harmless"); assertFalse(shows(words("Turn off Kids mode")))
        tap(words("Use the Silo password")); waitFor("Your Silo password"); snap("password")
        type("wrong"); tap("Go on"); await("That is not the password."); assertFalse(shows(words("Turn off Kids mode")))
        type("right"); tap("Go on"); await("Turn off Kids mode"); snap("opened")
        assertEquals("t", session.accessToken); assertEquals("r", session.refreshToken)
        rule.waitUntil(5_000) { seen.any { it.endsWith("/auth/logout") } }
    }

    @Test fun offlineItSaysThatOnlyTheServerKnows() {
        socket.close(); Prefs.chooseGrownPin("x"); keep9["prefs.grownPin"] = Prefs.grownPin
        start(child = true); waitFor("Grown-ups"); tap("Grown-ups"); waitFor("Forgot the PIN?"); tap(words("Forgot the PIN?")); waitFor("Your Silo password")
        type("right"); tap("Go on"); await("Your server can’t be reached"); snap("password-offline")
        assertFalse(shows(words("Choose a new PIN")))
    }

    /** The lock proves who it is, and a new PIN is chosen at once. Nothing is signed out. */
    @Test fun aForgottenPinLeadsToANewOne() {
        lock = { it() }; Prefs.chooseGrownPin("x"); keep9["prefs.grownPin"] = Prefs.grownPin
        val here = listOf(film("n-a", "The Salt Road", Stage.Done)); start(here, child = true)
        waitFor("Grown-ups"); tap("Grown-ups"); waitFor("Forgot the PIN?"); tap(words("Forgot the PIN?")); waitFor("Use the screen lock"); snap("forgot")
        tap("Use the screen lock"); waitFor("Choose a new PIN"); snap("new-pin")
        repeat(2) { "2468".forEach { d -> tap(hasText("$d") or hasContentDescription("$d")) }; rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
        waitFor("Turn off Kids mode"); assertTrue(Prefs.grownPin.isNotEmpty() && Prefs.grownPin != "x")
        assertEquals("t", session.accessToken); assertEquals(1, library.mine().size)
    }

    /** The version chosen is named under Play, and there again the next time. */
    @Test fun theVersionPickedIsNamedAndKept() {
        start(); waitFor("More info"); tap("Films"); waitFor("Genres"); tap("More info"); waitFor("Rate"); assertFalse("nothing was picked", shows(words("Plays ")))
        tap("More"); waitFor("Version"); tap(words("Version")); waitFor("The one that plays best here"); waitFor("720p"); snap("versions")
        tap(words("720p")); waitFor("Plays "); snap("version-named"); assertTrue(shows(hasText("Plays ", substring = true) and hasText("720p", substring = true)))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; waitFor("Genres"); gone("Plays "); tap("More info"); waitFor("Plays ")
        tap(words("Plays ")); waitFor("Automatic"); tap(words("Automatic")); gone("Plays ")
    }

    /** A series' page has the button in words, and it asks which seasons. */
    @Test fun aSeriesHasADownloadButton() {
        start(); waitFor("More info"); tap("Series"); waitFor("Genres"); tap("More info"); waitFor("Rate"); waitFor(hasText("Download") and hasClickAction()); snap("series")
        tap(hasText("Download")); waitFor("Which season?"); waitFor("Both seasons"); snap("which-season")
        tap(words("Season 1")); waitFor("2 Mbps"); tap(words("2 Mbps")); rule.waitUntil(8_000) { rule.waitForIdle(); asked != null }
        assertEquals(1, asked!!.season)
    }

    /** What waits for Wi-Fi says so with a button to the setting that holds it. */
    @Test fun waitingForWifiHasItsButton() {
        net = Net.Metered; start(); waitFor("More info"); tap("Films"); waitFor("Genres"); tap("More info"); waitFor("Rate")
        tap("Download"); waitFor("2 Mbps"); tap(words("2 Mbps")); waitFor("Waits for Wi-Fi"); snap("waits")
        tap(hasText("Settings")); waitFor("Download on mobile data")
    }

    /** The bar says what of its sum is somebody else's. */
    @Test fun theStorageLineNamesTheOthers() {
        start(listOf(film("n-a", "The Salt Road", Stage.Done), film("n-b", "Paper Harbour", Stage.Done, who = Owner(owner.server, "a1", "p2"))))
        waitFor("More info"); env.asked.value = Tab.Downloads; waitFor("of which other profiles"); snap("storage")
    }

    /** Films and Series lead back to the first page before the app is left, and hold more than twelve. */
    @Test fun simpleModeGoesBackAndOn() {
        keep9["prefs.p1.simple"] = "true"; keep9["prefs.p1.simplePin"] = "x"
        start(); waitFor("Films"); tap("Films"); find(words("More films")); if (!shows(words("More films"))) waitFor("More films"); snap("simple-more")
        tap(words("More films")); rule.waitForIdle(); snap("simple-more-2")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); gone("More films"); waitFor("Lowtide")
    }
}
