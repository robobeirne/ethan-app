package app.aurora.phone

import androidx.compose.ui.unit.dp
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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.isToggleable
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
import androidx.compose.ui.test.performTextClearance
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
import app.aurora.touch.Page
import app.aurora.touch.TitleAsked
import app.aurora.silo.PlayRequest
import app.aurora.touch.Prefs
import app.aurora.touch.Tab
import app.aurora.touch.TouchApp
import app.aurora.touch.TouchEnv
import app.aurora.touch.clearTheTable
import app.aurora.touch.library.BrowseFilter
import androidx.lifecycle.Lifecycle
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

/** Round ten with a server that can fall silent, downloads on the device and somebody else's hands on it. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class TenServer(device: String = "phone") : NineSteps(device) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()
    override val page: ComposeTestRule get() = rule
    /** What the server says of who lives here. */
    protected var profiles = """{"items":[{"id":"p1","name":"Sam","is_child":true}]}"""

    protected val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
    protected val seen = Collections.synchronizedList(ArrayList<String>())
    protected val session = InMemorySessionStore("ten").apply { server = "http://127.0.0.1:${socket.localPort}"; accessToken = "t"; refreshToken = "r"; account = Account(id = "a1", username = "sam"); profile = Profile("p1", "Sam") }
    protected val owner = Owner(session.server!!, "a1", "p1")
    protected val kept = object : Keep { val all = HashMap<String, String>(); override fun get(key: String) = all[key]; override fun set(key: String, value: String?) { if (value == null) all.remove(key) else all[key] = value } }
    protected var net = Net.Free
    protected var lock: ((() -> Unit) -> Unit)? = null
    protected lateinit var library: OfflineLibrary
    protected lateinit var env: TouchEnv

    private val can = DownloadCapability("available", allowed = true, enabled = true, presets = listOf("original", "2mbps"),
        options = listOf(QualityOption("original"), QualityOption("2mbps", 2_000, 720)), transcodeEnabled = true, transcodeAllowed = true, season = true, bulkQuality = true)
    private val api = object : DownloadApi {
        override fun downloadRequest(acting: Acting, id: String, from: Long, until: Long?, tag: String?): app.aurora.silo.SiloRequest = throw NotImplementedError()
        override fun refusal(code: Int, body: String): SiloException = throw NotImplementedError()
        override suspend fun downloadCapability() = can
        override suspend fun createDownload(acting: Acting, request: DownloadRequest, cursor: String?): DownloadPage {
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
        override fun net() = this@TenServer.net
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
                        path.endsWith("/profiles") -> 200 to profiles
                        path.endsWith("/auth/logout") -> 200 to "{}"
                        else -> 404 to """{"title":"not found","status":404}"""
                    }
                    val b = body.toByteArray()
                    s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
                }
            }
        }
    }
    @After fun away() { runCatching { socket.close() }; clearTheTable(); Prefs.chooseKidsMode(""); Prefs.chooseGrownPin(""); Prefs.chooseSimple(false, "") }

    protected fun film(id: String, title: String, stage: Stage, why: Why = Why.None, byChild: Boolean = false, who: Owner = owner) =
        LocalDownload(id, "e-$id", who, contentId = id, title = title, year = 2024, stage = stage, why = why, bytes = 5_000_000_000, done = if (stage == Stage.Done) 5_000_000_000 else 2_100_000_000, media = "media.mp4", assets = true,
            addedAt = id.hashCode().toLong(), duration = 6_000.0, rated = Rated("U"), byChild = byChild)

    /** [who]: "kids", "simple" or nobody in particular. [silent]: the server is gone before the app opens. */
    protected fun start(who: String = "", silent: Boolean = false, items: List<LocalDownload> = emptyList(), pin: String? = null) {
        app.aurora.touch.Memo.clear()  // What an earlier test read would stand in for the silent server.
        val hash = pin?.let { app.aurora.touch.SimpleLock.hash(it) }
        if (who == "kids") { kept["prefs.p1.kidsMode"] = "on"; kept["kids.pin.asked"] = "1"; if (hash != null) kept["prefs.grownPin"] = hash }
        if (who == "simple") { kept["prefs.p1.simple"] = "true"; kept["prefs.p1.simplePin"] = hash ?: "x" }
        if (silent) socket.close()
        File(tmp.root, "book.json").writeText(SiloJson.encodeToString(Book.serializer(), Book(items, capability = can)))
        items.forEach { d -> File(tmp.root, d.key).mkdirs(); if (d.stage == Stage.Done) File(tmp.root, "${d.key}/${d.media}").writeText("film") }
        library = OfflineLibrary(api, session, Path(tmp.root.path), host)
        val graph = RuntimeEnvironment.getApplication().graph
        val client = SiloClient(session, ClientInfo("Test", version = "test"))
        env = object : TouchEnv by graph {
            override val store: SessionStore get() = session
            override val silo: SiloClient get() = client
            override var demo = false
            private val base: Catalog = if (silent) client else object : Catalog by graph.demoCatalog { override suspend fun profiles() = client.profiles() }
            override val catalog: Catalog get() = KidsMode.over(base)
            override val offline get() = library
            override val keep: Keep get() = kept
            override val asked = MutableStateFlow<Tab?>(null)
            override val builtInServer get() = ""
            override fun play(item: Item, request: PlayRequest) { played += request }
            override fun deviceLock(): ((() -> Unit) -> Unit)? = lock
        }
        rule.setContent { TouchApp(env) }
    }
    protected val played = ArrayList<PlayRequest>()
    protected fun type(text: String) { rule.onAllNodes(hasSetTextAction()).onLast().performTextInput(text); rule.waitForIdle() }
    protected fun digits(pin: String) { pin.forEach { d -> tap(hasText("$d") or hasContentDescription("$d")) }; rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    /** The server answers, or does not, on a thread of its own. */
    protected fun await(t: String) = rule.orPicture(this) { rule.waitUntil(15_000) { Thread.sleep(20); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); shows(words(t)) } }
    protected fun shot(name: String) { page.mainClock.advanceTimeBy(800); page.waitForIdle(); page.hung(); page.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-r10-$name.png") }
    /** The app goes out of sight and comes back. */
    protected fun leave(meanwhile: () -> Unit = {}) { rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED); meanwhile(); rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); rule.waitForIdle() }
    protected fun answerTheSum() {
        waitFor("What is")
        val sum = Regex("What is (\\d+) (?:×|times|x) (\\d+)").find(rule.onAllNodes(hasText("What is", substring = true)).onFirst().fetchSemanticsNode().config[SemanticsProperties.Text].joinToString(" ") { it.text })!!
        digits((sum.groupValues[1].toInt() * sum.groupValues[2].toInt()).toString())
    }
}

/** Every way out of a child's pages and of Simple mode, tried one by one: none is open without a grown-up. */
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class RoundTenWaysOutTest : TenServer() {
    private val out = listOf("Change server", "Sign out", "Try the demo library", "Leave the demo", "Switch profile", "Server address", "Sign in from another device", "Turn off Kids mode", "127.0.0.1")
    private fun closed(where: String) = out.forEach { assertFalse("$where shows \"$it\"", shows(words(it))) }
    private fun open(p: Page) { val put = TitleAsked::class.java.methods.first { it.name.startsWith("setPage") }; rule.runOnUiThread { put.invoke(TitleAsked, p) }; rule.waitForIdle() }

    /** The places of the bar and all the pages a link, a card or a notification can open, with no server behind any of them. */
    @Test fun noPageOfAChildLeadsOut() {
        start("kids", silent = true, items = listOf(film("n-a", "The Salt Road", Stage.Done), film("n-b", "Paper Harbour", Stage.Failed)))
        await("Your server isn’t answering"); closed("Home"); assertTrue(shows(words("Ask a grown-up")) && shows(words("Try again"))); shot("kids-no-server")
        for (t in listOf("Films", "Series", "Search", "My List")) {
            tap(hasContentDescription(t)); rule.waitForIdle()
            if (t == "Search") { type("harbour"); rule.mainClock.advanceTimeBy(2_000) }
            await("Your server isn’t answering"); closed(t); assertTrue("$t asks for a grown-up", shows(words("Ask a grown-up")))
        }
        val filter = BrowseFilter(title = "Drama")
        val pages = listOf(Page.Title("m1", "Low Tide"), Page.Row("r1", "New"), Page.Browse(filter), Page.Brand(filter), Page.Makers(true), Page.Makers(false), Page.Roads("sagas"), Page.Roads("actors"), Page.Saga("none"),
            Page.Categories("movies"), Page.List("movies", "x"), Page.ComingUp, Page.Notifications, Page.Places, Page.History, Page.Person("p9", "Somebody"), Page.Collection("c1", "Mine", false), Page.Collection("c1", "Theirs", true),
            Page.BoxSet("b1", null, "A set"), Page.Settings(), Page.Settings("account"), Page.Settings("kids"), Page.Downloaded("s1", "A series"), Page.Lounge("night"), Page.Provider(app.aurora.silo.discover.Provider("Netflix", 0xFFB20710, listOf("Halcyon"), emptyList())), Page.Place(Tab.Downloads), Page.Place(Tab.More), Page.Place(Tab.Lounge), Page.Place(Tab.World), Page.Place(Tab.Kids))
        for (p in pages) {
            open(p); repeat(8) { Thread.sleep(30); rule.mainClock.advanceTimeBy(150); rule.waitForIdle() }
            closed("$p"); assertFalse("$p leads to Settings", shows(words("Search settings")))
            if (shows(words("Your server isn’t answering"))) assertTrue("$p asks for a grown-up", shows(words("Ask a grown-up")))
        }
        // A notification leads to the downloads. A child deletes nothing there.
        for (t in Tab.entries) { env.asked.value = t; repeat(4) { Thread.sleep(20); rule.mainClock.advanceTimeBy(150); rule.waitForIdle() }; closed("asked for $t") }
        assertFalse(shows(words("Delete"))); assertEquals(2, library.mine().size); assertTrue(KidsMode.on)
    }

    /** The PIN needs no server. Behind it stands the way to another one. */
    @Test fun thePinOpensTheDoorWithNoServer() {
        start("kids", silent = true, pin = "2468"); await("Ask a grown-up"); tap(words("Ask a grown-up")); waitFor("Enter the PIN")
        digits("1111"); waitFor("Wrong PIN"); closed("a wrong PIN"); digits("2468"); waitFor("Change server"); shot("grown-ups")
        tap(words("Change server")); waitFor("Go to this address"); shot("change-server")
        leave(); assertFalse("the door closed behind them", shows(words("Go to this address")))
        assertEquals("t", session.accessToken)
    }

    @Test fun theScreenLockOpensItToo() {
        var asks = 0; lock = { asks++; it() }
        start("kids", silent = true); await("Ask a grown-up"); tap(words("Ask a grown-up")); waitFor("Change server"); assertEquals("the list itself is open", 0, asks)
        tap(words("Change server")); waitFor("Go to this address"); assertEquals(1, asks)
    }

    /** Neither: only the server knows the password, and the app says so. */
    @Test fun withNeitherItSaysThePlainTruth() {
        start("kids", silent = true); await("Ask a grown-up"); tap(words("Ask a grown-up")); answerTheSum()
        waitFor("Use the Silo password"); for (w in listOf("Sign out", "Settings", "Change server")) assertFalse("a sum opens $w", shows(words(w) and hasClickAction()))
        tap(words("Use the Silo password")); waitFor("Your Silo password"); type("right"); tap("Go on"); await("only it knows the password"); shot("only-the-server"); assertFalse(shows(words("Turn off Kids mode")))
    }

    /** The server ended the sign-in. A child finds no other server, no demo and no other account behind it. */
    @Test fun anEndedSignInIsNoWayOut() {
        start("kids", pin = "2468"); waitFor("Hi, Sam!")
        rule.runOnUiThread { session.accessToken = null; session.refreshToken = null; env.silo.onSignedOut?.invoke() }
        waitFor("You were signed out"); closed("the ended sign-in"); waitFor("Password of sam"); shot("signed-out")
        type("wrong"); tap("Sign in"); await("don’t match"); closed("a wrong password")
        tap("Other ways to sign in"); waitFor("Enter the PIN"); digits("1111"); waitFor("Wrong PIN"); closed("a wrong PIN"); digits("2468"); waitFor("Server address"); assertTrue(shows(words("Try the demo library")))
        leave(); waitFor("You were signed out"); closed("back after leaving")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextClearance(); type("right"); tap("Sign in"); await("Hi, Sam!"); assertTrue("it is the child's again", KidsMode.on)
    }

    /** The app starts again with that sign-in gone. */
    @Test fun aStartWithoutASignInIsNoWayOut() {
        session.accessToken = null; start("kids"); waitFor("You were signed out"); closed("the start")
        tap("Other ways to sign in"); waitFor("Your Silo password"); type("right"); tap("Go on"); await("Try the demo library")
    }

    /** Nobody's lock: whoever has none finds the page as it always was. */
    @Test fun aGrownUpsSignInIsWhole() {
        session.accessToken = null; start(); waitFor("Try the demo library"); waitFor("Server address"); assertFalse(shows(words("You were signed out")))
    }

    @Test fun simpleModeLeadsOutNowhere() {
        start("simple", silent = true, pin = "2468"); await("Your server isn’t answering"); closed("Simple mode"); assertTrue(shows(words("Grown-ups"))); shot("simple-no-server")
        tap(words("Grown-ups")); waitFor("Enter the PIN"); digits("1111"); waitFor("Wrong PIN"); assertTrue(Prefs.simple)
        digits("2468"); await("Change server"); assertFalse(Prefs.simple)
    }

    @Test fun simpleModeKeepsItsLineWithDownloadsAndAfterItsSignInEnded() {
        start("simple", silent = true, items = listOf(film("n-a", "The Salt Road", Stage.Done)), pin = "2468"); await("The Salt Road"); find(words("Grown-ups")); assertTrue(shows(words("Grown-ups"))); closed("downloads")
        rule.runOnUiThread { session.accessToken = null; env.silo.onSignedOut?.invoke() }
        waitFor("You were signed out"); closed("Simple mode's ended sign-in"); tap("Other ways to sign in"); waitFor("Enter the PIN"); digits("2468"); waitFor("Try the demo library")
    }

    /** "Who's watching?" with no list to show: this device remembers that a child uses it. */
    @Test fun theProfilesPageStaysShutWithoutItsList() {
        session.profile = null; start("kids", silent = true, pin = "2468"); await("Your server isn’t answering")
        assertFalse(shows(words("Change server"))); shot("profiles-no-server")
        tap("Sign out"); waitFor("Enter the PIN"); digits("1111"); waitFor("Wrong PIN"); assertFalse(shows(words("You need your Silo name")))
        digits("2468"); waitFor("You need your Silo name"); tap(words("Cancel"))
        tap(words("Ask a grown-up")); waitFor("Enter the PIN"); digits("2468"); waitFor("Go to this address")
        assertEquals("t", session.accessToken)
    }

    /** A sum opens no Sign out, there or anywhere. */
    @Test fun aSumSignsNobodyOut() {
        session.profile = null; start(); await("Who’s watching?"); await("Sam"); tap("Sign out"); waitFor("Your Silo password"); assertFalse(shows(words("What is")))
        type("right"); tap("Go on"); await("You need your Silo name")
    }

    // ---------- the password sheet and the time away ----------

    private fun atThePassword() { start("kids"); waitFor("Grown-ups"); tap("Grown-ups"); answerTheSum(); tap(words("Use the Silo password")); waitFor("Your Silo password"); type("right") }
    private val typed get() = rule.onAllNodes(hasSetTextAction()).onLast().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    @Test fun thePasswordSheetWaitsAndForgetsWhatWasTyped() {
        atThePassword(); assertTrue(typed.isNotEmpty())
        leave { org.robolectric.shadows.ShadowSystemClock.advanceBy(90, java.util.concurrent.TimeUnit.SECONDS) }
        waitFor("Your Silo password"); assertEquals("", typed); assertFalse(shows(words("Turn off Kids mode")))
        type("right"); tap("Go on"); await("Turn off Kids mode")
        leave(); gone("Turn off Kids mode"); assertFalse("what was proved is over", shows(words("Your Silo password")))
    }
}

/** What a child may start alone, and what asks a grown-up first. */
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class RoundTenChildTest : TenServer() {
    /** The big Play plays, begun or not. The picture beside it still opens the page. */
    @Test fun theBigPlayPlays() {
        start("kids"); waitFor("Hi, Sam!"); val play = hasContentDescription("Play ", substring = true) and hasClickAction()
        waitFor(play); shot("kids-home"); tap(play); rule.waitUntil(8_000) { rule.waitForIdle(); played.isNotEmpty() }
    }

    /** A whole season waits for the PIN; one film does not. */
    @Test fun aSeasonAsksAGrownUp() {
        start("kids", pin = "2468"); waitFor("Hi, Sam!"); tap(hasContentDescription("Series")); waitFor("Cartoons"); waitFor("Fernhill")
        tap(hasContentDescription("Fernhill", substring = true)); waitFor(hasText("Download") and hasClickAction()); tap(hasText("Download"))
        waitFor("Enter the PIN"); shot("season-door"); assertFalse(shows(words("Which season?"))); digits("2468"); await("Download Fernhill")
    }

    @Test fun aFilmNeedsNobody() {
        start("kids", pin = "2468"); waitFor("Hi, Sam!"); tap(hasContentDescription("Films")); waitFor("Cartoons")
        val card = SemanticsMatcher("a card") { it.config.getOrNull(SemanticsActions.OnLongClick) != null }
        waitFor(card); rule.onAllNodes(card).onFirst().performSemanticsAction(SemanticsActions.OnClick); waitFor(hasText("Download") and hasClickAction()); tap(hasText("Download"))
        waitFor("2 Mbps"); assertFalse(shows(words("Enter the PIN")))
    }
}

/** Round ten in a grown-up's app. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class RoundTenUseBase(device: String) : NineSteps(device) {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    override val page: ComposeTestRule get() = rule
    @Before fun fresh() = clearTheTable()
    @After fun away() = clearTheTable()
    protected fun into() { waitFor("Try the demo library"); tap("Try the demo library"); waitFor("Alex"); tap("Alex"); waitFor("Continue watching") }
    protected fun shot(name: String) { page.mainClock.advanceTimeBy(800); page.waitForIdle(); page.hung(); page.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-r10-$name.png") }
    protected val inUse = SemanticsMatcher.expectValue(SemanticsProperties.Focused, true) and hasSetTextAction()
}

abstract class RoundTenPhoneBase(device: String) : RoundTenUseBase(device) {
    /** My List stands in one place on Home, whatever it holds. */
    @Test fun myListHasItsPlace() {
        into(); shot("home"); val door = hasContentDescription("My List") and hasClickAction(); assertEquals(1, boxes(door).size)
        tap(door); waitFor("Order added"); shot("my-list")
    }

    /** The same first tap for who searched before and who did not. */
    @Test fun searchOpensTheSameWayEachTime() {
        into(); tap("Search"); waitFor(hasSetTextAction()); rule.mainClock.advanceTimeBy(1_000); assertFalse(shows(inUse))
        app.aurora.touch.RecentSearches.set(rule.activity.application.graph, listOf("harbour"))
        tap("Films"); waitFor("Genres"); tap("Search"); waitFor(hasSetTextAction()); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle(); shot("search")
        assertFalse("also after a search", shows(inUse)); tap("Search"); waitFor(inUse)
        app.aurora.touch.RecentSearches.set(rule.activity.application.graph, emptyList())
    }

    /** One line under a setting; the rest a tap away. */
    @Test fun aSettingSaysOneLineFirst() {
        into(); rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        find(hasText("Kids mode")); tap(hasText("Kids mode")); waitFor("A Home made for a child"); assertFalse(shows(words("A PIN guards Settings"))); shot("kids-settings")
        tap(hasContentDescription("How it works: Kids mode")); waitFor("A PIN guards Settings"); shot("kids-settings-open")
    }

    /** A line of Settings says its own name, whatever of its words is in sight: on iPhone the bar over them would else leave it nameless. */
    @Test fun aSettingCarriesItsOwnName() {
        into(); rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        for (t in listOf("Autoplay", "Subtitles", "Look")) assertTrue(t, boxes(hasContentDescription(t, substring = true) and (hasClickAction() or isToggleable())).isNotEmpty())
    }

    /** The page runs on behind the floating bar and shows beside and below it. A finger that misses the bar opens nothing there. */
    @Test fun besideAndBelowTheBarNothingAnswers() {
        into(); val page = rule.onAllNodes(isRoot()).onLast().fetchSemanticsNode().boundsInRoot
        val strip = boxes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).single { it.width == page.width }
        val home = boxes(hasContentDescription("Home") and hasClickAction()).last()
        assertTrue("from the bar's upper edge $home to the foot of the screen: $strip", kotlin.math.abs(strip.top - home.top) <= 1f && strip.bottom == page.bottom && strip.left == page.left && strip.right == page.right)
        for (x in listOf(0.2f, 0.5f, 0.8f)) { rule.onAllNodes(isRoot()).onLast().performTouchInput { click(androidx.compose.ui.geometry.Offset(page.width * x, page.bottom - 3f)) }; rule.waitForIdle() }
        assertTrue("still on Home", shows(words("Continue watching")))
    }

    /** What a screen reader is told of a node: its place on the screen, or nothing where it is covered. */
    private fun told(node: androidx.compose.ui.semantics.SemanticsNode): android.graphics.Rect? {
        val view = (node.root as androidx.compose.ui.platform.ViewRootForTest).view
        return view.accessibilityNodeProvider.createAccessibilityNodeInfo(node.id)?.let { android.graphics.Rect().also(it::getBoundsInScreen) }?.takeIf { !it.isEmpty }
    }
    private fun scroll(by: Float) { rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }; rule.waitForIdle(); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }

    /** The buttons at the bar's edge and behind it that a screen reader is told of with a side too short to point at. */
    private fun slivers(bar: Rect): List<String> {
        val least = with(rule.density) { 47.5f.dp.toPx() }
        return rule.onAllNodes(hasClickAction() or isToggleable()).fetchSemanticsNodes().filter { it.size.height >= least && it.size.width >= least && it.positionInRoot.y + it.size.height > bar.top + 1 && it.boundsInRoot.width >= least }
            .mapNotNull { n -> told(n)?.takeIf { it.height() < least || it.width() < least }?.let { "${n.config.getOrNull(SemanticsProperties.ContentDescription)} $it" } }
    }

    /** Wherever a page stands, the bar leaves no button a few points high or wide for a screen reader: beside it, or above its edge. */
    @Test fun theBarLeavesNoSliver() {
        into(); val bar = boxes(hasContentDescription("Home") and hasClickAction()).last(); val found = mutableListOf<String>()
        val down = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        fun depth() = rule.onAllNodes(down).onLast().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        // A page that has just opened has stood no time at all. What covers a sliver comes once the page has been still for a moment, as after each step below.
        fun walk(page: String) { rule.mainClock.advanceTimeBy(300); rule.waitForIdle(); val from = depth(); for (n in 0..16) { found += slivers(bar).map { "$page, step $n: $it" }; scroll(bar.height * 0.61f) }; assertTrue("$page moved", depth() > from) }
        walk("Home"); tap("Films"); waitFor("Genres"); walk("Films"); tap("Series"); waitFor("Genres"); walk("Series")
        rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings"); walk("Settings")
        assertEquals(found.joinToString("\n"), 0, found.size)
    }

    /**
     * The quick choices at the top of Settings come back whole. Scrolled away and back in small steps, each step
     * moves the lines by what was asked: two choices that came late once pushed everything below them down.
     */
    @Test fun theQuickChoicesComeBackWhole() {
        into(); rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings"); waitFor("Autoplay")
        val wide = rule.onAllNodes(isRoot()).onLast().fetchSemanticsNode().boundsInRoot.width * 0.8f
        val step = with(rule.density) { 47.dp.toPx() }
        fun gone() = rule.onAllNodes(words("Your picture")).fetchSemanticsNodes().isEmpty()
        // The lines the list has put on the page, each with its place. The one it keeps ready below the screen stands nowhere.
        fun lines() = rule.onAllNodes(hasClickAction() and SemanticsMatcher("a line on the page") { it.size.width > wide && it.layoutInfo.isPlaced }).fetchSemanticsNodes().associate { it.id to it.positionInRoot.y }
        var n = 0; while (!gone() && n++ < 40) scroll(step * 4)
        assertTrue("the quick choices are scrolled away", gone())
        n = 0; var measured = false
        while (gone() && n++ < 40) {
            val from = lines(); scroll(-step); val to = lines()
            val both = from.keys.intersect(to.keys)
            both.forEach { assertEquals("step $n moves a line by what was asked", step, to.getValue(it) - from.getValue(it), 2f) }
            measured = both.isNotEmpty()
        }
        assertFalse("the quick choices are back", gone())
        assertTrue("the step that brought them back was measured", measured)
    }

    /** A line of a list that begins just above the bar counts as covered. One that shows enough is told of. */
    @Test fun aLineHalfUnderTheBarIsNoSliver() {
        into(); rule.place("You", "Settings"); tap(words("Settings")); waitFor("Search settings")
        val bar = boxes(hasContentDescription("Home") and hasClickAction()).last(); val wide = rule.onAllNodes(isRoot()).onLast().fetchSemanticsNode().boundsInRoot.width * 0.8f
        val edge = bar.top - with(rule.density) { 2.dp.toPx() }
        // Somewhere in the middle of the list, where it moves both ways: the line nearest to the bar's edge goes there.
        scroll(bar.top / 2)
        val line = rule.onAllNodes(hasClickAction() and SemanticsMatcher("as wide as the list") { it.size.width > wide }).fetchSemanticsNodes().minBy { kotlin.math.abs(it.positionInRoot.y - edge) }.id
        fun node() = rule.onNode(SemanticsMatcher("the line") { it.id == line }).fetchSemanticsNode()
        scroll(node().positionInRoot.y - edge)
        assertEquals("the line begins just above the bar", edge, node().positionInRoot.y, 2f)
        assertEquals("a line with two points in sight is told of", null, told(node()))
        scroll(with(rule.density) { 47.dp.toPx() })
        val seen = told(node())
        assertTrue("a screen reader is told of $seen", seen != null && with(rule.density) { seen.height().toDp() } >= 44.dp)
    }

    /** Words under a card have its menu beside them. */
    @Test fun aCaptionHasItsDots() {
        into(); tap("Films"); waitFor("Genres"); tap(words("All films")); val dots = hasContentDescription("Options for", substring = true) and hasClickAction()
        waitFor(dots); shot("all-films"); tap(dots); waitFor("Mark as watched"); shot("card-menu")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneRoundTenUseTest : RoundTenPhoneBase("phone")

@Config(qualifiers = "w411dp-h891dp-port-notnight-xxhdpi", sdk = [34], fontScale = 1.6f)
class LargeRoundTenUseTest : RoundTenPhoneBase("large")

@Config(qualifiers = "w360dp-h640dp-port-xhdpi", sdk = [34])
class SmallRoundTenUseTest : RoundTenPhoneBase("small")

/** On its side the short rail has no place for My List: Home's head has. */
@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class SideRoundTenUseTest : RoundTenUseBase("side") {
    @Test fun myListStandsOnHome() { into(); shot("home"); val door = hasContentDescription("My List") and hasClickAction(); assertEquals(1, boxes(door).size); tap(door); waitFor("Order added") }
}

/** The rail: the phone's order, every place in view, Settings at the foot. */
abstract class RoundTenRailBase(device: String) : RoundTenUseBase(device) {
    @Test fun everyPlaceIsInViewAndSettingsIsTheLast() {
        into(); rule.waitForIdle(); shot("rail"); val dp = rule.activity.resources.displayMetrics.density; val high = rule.activity.window.decorView.height
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)
        fun at(name: String) = boxes(hasContentDescription(name) and tab).minBy { it.left }
        val order = listOf("Home", "Search", "Films", "Series", "Kids", "International", "My List", "Lounge", "Settings").map { it to at(it) }
        order.zipWithNext { a, b -> assertTrue("${a.first} over ${b.first}", a.second.bottom <= b.second.top + 1) }
        order.forEach { (n, b) -> assertTrue("$n is whole: $b of $high", b.top >= 0 && b.bottom <= high && b.height >= 47.5f * dp) }
        assertTrue("Settings stands at the foot", high - order.last().second.bottom < 24 * dp)
        tap(hasContentDescription("Settings") and tab); waitFor("Search settings"); shot("rail-settings")
        assertTrue(shows(hasContentDescription("Settings") and tab and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)))
        assertFalse("one place is lit", shows(hasContentDescription("Home") and tab and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)))
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; waitFor("Continue watching")
    }
}

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletRoundTenRailTest : RoundTenRailBase("tablet")

@Config(qualifiers = "w1024dp-h600dp-land-hdpi", sdk = [34])
class LowTabletRoundTenRailTest : RoundTenRailBase("low-tablet")
