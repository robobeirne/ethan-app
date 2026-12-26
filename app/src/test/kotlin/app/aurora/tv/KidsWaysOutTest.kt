package app.aurora.tv

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import app.aurora.silo.Catalog
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.SiloException
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.PendingUpdate
import app.aurora.tv.update.Release
import app.aurora.tv.update.ReleaseAsset
import app.aurora.tv.update.UpdateCheck
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Every way out of Kids mode, walked as a child would: each holds "Try again" at most, and a grown-up behind the PIN or the sum. */
class KidsWaysOutTest : UseBase() {
    private val alex = Profile("p1", "Alex", isPrimary = true)
    private val child = Profile("p4", "Kids", isChild = true)
    private val server = "http://127.0.0.1:9"
    /** What leads out, by the words on it. None of these may be pressed on a child's page. */
    private val out = listOf("Sign in", "Check for updates", "Use another server", "Use a password instead", "Explore the demo", "Install", "Sign out", "Open the full settings", "Notifications")

    @Before @After fun fresh() {
        Undo.flush(); graph.standIn = null; PendingUpdate.offer = null; PendingUpdate.prompt = false; graph.signedOut = false
        graph.settings.kidsPin = ""; graph.settings.pinTries = ""; graph.settings.pinOffered = false; graph.settings.leftBySum = false
        graph.store.profile = alex; graph.settings.kidsMode = "auto"; graph.grownUp = false; graph.kidsChanged()
    }

    private fun asChild() { graph.store.profile = child; graph.profileChanged(); graph.settings.kidsMode = "auto"; graph.settings.pinTries = ""; graph.kidsChanged(); assertTrue(graph.kids) }
    /** This TV as it stands at home: a server of its own, and a sign-in that has run out. */
    private fun signedOutChild() { graph.enterDemo(false); graph.store.server = server; graph.store.accessToken = null; asChild() }
    private fun pressable(text: String) = rule.onAllNodes((hasContentDescription(text, substring = true) or androidx.compose.ui.test.hasText(text, substring = true)) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    private fun shut(where: String) = out.forEach { assertFalse("$it, $where: ${all()}", pressable(it)) }
    /** The gate stands in a window of its own, so its keys are pressed by name. */
    private fun digits(s: String) = s.forEach { d -> rule.onNode(hasContentDescription("$d") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); settle(150) }
    private fun sum(): String { val (a, b) = Regex("(\\d+) × (\\d+)").find(all().joinToString(" "))!!.destructured; return "${a.toInt() * b.toInt()}" }
    private fun failing(e: Exception) { val inner = graph.demoCatalog; graph.standIn = object : Catalog by inner { override suspend fun query(q: CatalogQuery) = throw e } }

    @Test fun everyErrorHoldsTwoButtonsAndNeitherLeadsOut() {
        asChild()
        var e by mutableStateOf<Exception?>(null)
        var again = 0
        val nav = Navigator(Route.Main())
        rule.setContent { CompositionLocalProvider(LocalGraph provides graph, LocalNav provides nav) {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.DisposableEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard); onDispose { } }
            e?.let { app.aurora.tv.ui.theme.SkyBox { app.aurora.tv.ui.components.Centered { androidx.compose.runtime.key(it) { ErrorPanel(it, { again++ }) } } } }
        } }
        val kinds = listOf(401, 422, 404, 0, 500).map { SiloException(it, "said") } + SiloException(200, "odd", SiloException.UNREADABLE) + java.io.IOException("gone") + IllegalStateException("odd")
        for (k in kinds) {
            e = k; settle(900)
            shut("$k"); assertFalse("go back is Back's work", pressable("Go back"))
            assertTrue("$k: ${all()}", pressable("Try again") && pressable("Ask a grown-up"))
            // Trying again cures neither an ended sign-in nor an old app: there the grown-up stands first.
            val cure = app.aurora.tv.ui.components.mendOf(k).let { it == app.aurora.tv.ui.components.Mend.SignIn || it == app.aurora.tv.ui.components.Mend.Update }
            assertEquals("$k", if (cure) "Ask a grown-up" else "Try again", focusedLabel())
            if (k is SiloException && k.status == 401) { assertTrue("it says why: ${all()}", has("signed in again")); snap("r9-kids-signin") }
        }
        snap("kids-out-error")
        keys(listOf(Key.Enter), 400); assertEquals(1, again)
        keys(listOf(Key.DirectionRight), 400); assertEquals("Ask a grown-up", focusedLabel())
        assertEquals("nothing opened", listOf<Route>(Route.Main()), nav.stack.toList())
    }

    @Test fun aPageThatWantsASignInWantsTheSumFirst() {
        asChild(); failing(SiloException(401, "no"))
        graph.store.server = server
        show(Route.Browse(BrowseFilter(type = "movie", title = "Films"))); settle(1500); snap("kids-out-signin")
        shut("a page that failed")
        click("Ask a grown-up", 1200)
        assertTrue("the sum: ${all()}", has("Grown-ups only"))
        digits("11"); settle(600)
        assertFalse("a wrong answer opens nothing", graph.grownUp || pressable("Use another server"))
        digits(sum()); settle(2500)
        assertTrue("a grown-up signs in: ${all()}", pressable("Use another server"))
    }

    @Test fun aPageThatWantsAnUpdateWantsThePinFirst() {
        asChild(); failing(SiloException(422, "no"))
        graph.settings.kidsPin = app.aurora.tv.ui.screens.SimpleLock.hash("2580")
        show(Route.Browse(BrowseFilter(type = "movie", title = "Films"))); settle(1500)
        shut("a page that failed")
        click("Ask a grown-up", 1200)
        assertTrue("the PIN: ${all()}", has("Enter the grown-ups’ PIN"))
        digits("1111"); settle(600); assertFalse(graph.grownUp)
        digits("2580"); settle(1500)
        assertTrue("the page about updates: ${panes()}", panes().any { it.startsWith("Settings") })
        back(2000)
        assertFalse("and with the page the visit ends", graph.grownUp)
    }

    @Test fun aSignInThatRunsOutWhileAChildWatchesStaysShut() {
        asChild(); graph.store.server = server
        show(Route.Main()); settle(1500)
        rule.runOnUiThread { graph.signedOut = true }; settle(2000); snap("kids-out-expired")
        shut("the sign-in ran out")
        assertEquals("Ask a grown-up", focusedLabel())
        assertEquals("still the child", "p4", graph.store.profile?.id)
        click("Ask a grown-up", 1200); digits(sum()); settle(2500)
        assertTrue("${all()}", pressable("Use another server"))
    }

    @Test fun startingAgainWithoutASignInIsNoWayOutEither() {
        signedOutChild()
        val start = startRoute(graph)
        assertEquals("never the choice of servers", Route.SignIn(server, expired = true), start)
        show(start); settle(1200)
        shut("a cold start")
        keys(listOf(Key.Enter), 1000); assertTrue("the sum: ${all()}", has("Grown-ups only"))
        graph.store.profile = alex; graph.kidsChanged()
        assertEquals("a grown-up's TV starts as it did", Route.Connect, startRoute(graph))
    }

    @Test fun theChoiceOfServersIsShutToo() {
        signedOutChild(); show(Route.Connect); settle(1200)
        shut("the choice of servers")
        assertTrue("${all()}", pressable("Ask a grown-up"))
        assertFalse("the demo has no children in it", graph.demo)
    }

    @Test fun anotherServerIsAPageFurtherAndBackReturns() {
        graph.enterDemo(false); graph.store.server = server; graph.store.profile = alex
        val nav = arrayOfNulls<Navigator>(1)
        rule.setContent { AuroraRoot(graph, Route.SignIn(server, expired = true)); nav[0] = null }; settle(2500)
        click("Use another server", 1500)
        assertTrue("${panes()}", "Connect to your server" in panes())
        back(1500)
        assertTrue("Back is the sign-in: ${panes()}, ${all()}", "Sign in" in panes() && has("Your sign-in has expired"))
    }

    @Test fun anUpdateAsksNoChild() {
        PendingUpdate.offer = UpdateCheck.Available(Release("v99.0.0"), ReleaseAsset("a.apk", "http://127.0.0.1:9/a.apk")); PendingUpdate.prompt = true
        asChild(); show(Route.Main()); settle(1500)
        shut("an update is ready"); assertFalse("${all()}", has("99.0.0"))
        assertTrue("it waits for a grown-up's Home", PendingUpdate.prompt)
    }

    @Test fun noKeyOfTheRemoteLeadsOut() {
        asChild(); show(Route.Main()); settle(1500)
        for (k in listOf(Key.Menu, Key.Settings, Key.Info, Key.Search, Key.Guide, Key.MediaNext, Key.Captions, Key.ButtonStart, Key.Notification, Key.Bookmark)) {
            keys(listOf(k), 500); shut("$k"); if (!panes().any { it == "Home" }) back(600)
            assertEquals("p4", graph.store.profile?.id); assertFalse(graph.grownUp)
        }
        keys(listOf(Key.DirectionLeft), 900); keys(listOf(Key.Menu), 900)
        shut("Menu in the side menu"); assertTrue("${panes()}", "Home" in panes())
        assertFalse("no list of the household: ${all()}", has("Sam") || has("Jamie"))
    }

    @Test fun aLinkOpensNoSettingsAndAChildsSearch() {
        fun to(u: String) = linkRoute(Intent(Intent.ACTION_VIEW, Uri.parse("${Brand.KEY}://$u")), graph)
        listOf("settings", "profiles", "connect", "demo", "inbox", "kids", "signin").forEach { assertEquals(it, null, to(it)) }
        asChild()
        val link = to("search?query=me")
        rule.setContent { AuroraRoot(graph, Route.Main(), link = link) }; settle(3000)
        assertTrue("${panes()}", "Search" in panes()); shut("a search from outside")
        assertTrue("the words came along: ${all()}", all().any { it == "me" })
    }

    @Test fun theNewsIsNotReadToAChild() { asChild(); show(Route.Main()); settle(1200); assertFalse("${all()}", has("Coming Up") || has("unread")) }

    @Test fun aVisitEndsWhenTheGrownUpGoesBackByAnyWay() {
        asChild(); show(Route.Main()); settle(1500)
        click("Grown-ups", 1000); digits(sum()); settle(1500)
        assertTrue(graph.grownUp && "Kids mode" in panes())
        back(2500)
        assertFalse("Back shuts the door", graph.grownUp)
        assertTrue("whoever solved it may be the child", graph.settings.leftBySum)
    }

    // ---- The PIN

    @Test fun aChildsProfileAsksAGrownUpForAPinOnce() {
        show(Route.Main(Tab.You)); settle(1500); click("Kids", 1200); snap("kids-pin-offer")
        assertTrue("${all()}", has("Set a PIN for grown-ups?") && pressable("Choose a PIN") && pressable("Not now"))
        assertEquals("nobody has moved yet", "p1", graph.store.profile?.id)
        click("Not now", 2500)
        assertEquals("it opens as it is", "p4", graph.store.profile?.id)
        assertTrue(graph.settings.kidsPin.isEmpty() && graph.settings.pinOffered)
        assertFalse("and is not asked again", app.aurora.tv.ui.screens.offersPin(graph, child))
    }

    @Test fun backFromTheQuestionStaysWhereYouWere() {
        show(Route.Profiles); settle(1500)
        repeat(5) { if (!focusedLabel().startsWith("Kids")) keys(listOf(Key.DirectionRight), 400) }
        keys(listOf(Key.Enter), 1200)
        assertTrue("${all()}", has("Set a PIN for grown-ups?"))
        back(1200)
        assertEquals("p1", graph.store.profile?.id)
        assertTrue("on the faces: ${focusedLabel()}", focusedLabel().startsWith("Kids"))
        click("Kids", 2500); assertEquals("the second press just opens it", "p4", graph.store.profile?.id)
    }

    @Test fun thePinChosenThereStandsBeforeTheWayOut() {
        show(Route.Profiles); settle(1500); click("Kids", 1200); click("Choose a PIN", 1000)
        assertTrue("${all()}", has("Choose a 4-digit PIN")); digits("1234"); settle(600); digits("1234"); settle(2500)
        assertEquals("p4", graph.store.profile?.id)
        assertTrue("kept as a hash", graph.settings.kidsPin.isNotEmpty() && "1234" !in graph.settings.kidsPin)
        click("Grown-ups", 1000); assertTrue("${all()}", has("Enter the grown-ups’ PIN"))
    }

    @Test fun aGrownUpsProfileAsksNothing() {
        show(Route.Profiles); settle(1500); click("Jamie", 2500)
        assertEquals("p3", graph.store.profile?.id); assertFalse(graph.settings.pinOffered)
    }

    /** The sum, Kids mode off and on again, or a grown-up's profile: none of it lets the one who solved it choose the PIN. */
    @Test fun solvingTheSumNeverLetsAChildSetThePin() {
        asChild(); show(Route.Main()); settle(1500)
        click("Grown-ups", 1000); digits(sum()); settle(1500)
        rule.runOnUiThread { app.aurora.tv.ui.screens.setKids(graph, false) }; settle(800)
        click("Grown-ups’ door", 900); click("Choose a PIN", 1200)
        assertTrue("it asks for this TV's account: ${all()}", has("Sign in to choose a PIN"))
        assertFalse("${all()}", has("Choose a 4-digit PIN"))
        assertFalse("nor is it offered as a face is pressed", app.aurora.tv.ui.screens.offersPin(graph, child))
    }
}

/** A child's TV signed in again after a cold start goes on as the child's. */
class KidsSignInAgainTest : UseBase() {
    private val web = MockWebServer()
    private val url get() = web.url("/").toString().trimEnd('/')
    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Before fun serve() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/api/v2/auth/device/start" -> json("""{"device_code":"dc","user_code":"48217730","verification_uri":"https://silo.example.com/activate","verification_uri_complete":"https://silo.example.com/activate?code=1","expires_in":900,"interval":1}""", 201)
                "/api/v2/auth/device/poll" -> json("""{"status":"approved","opened":true,"poll_after":2,"profile_id":"","profile_token":"","tokens":{"access_token":"new","refresh_token":"new-r","user":{"id":"7","username":"alex"}}}""")
                "/api/v2/profiles" -> json("""{"items":[{"id":"p1","name":"Alex","is_primary":true},{"id":"p4","name":"Kids","is_child":true}]}""")
                else -> json("""{"title":"Not found","status":404}""", 404)
            }
        }
        web.start()
    }
    @After fun stop() { web.close(); graph.grownUp = false; graph.enterDemo(true) }

    @Test fun theChildCarriesOnAndNotTheRowOfFaces() {
        graph.enterDemo(false); graph.store.server = url; graph.store.accessToken = null
        graph.store.profile = Profile("p4", "Kids", isChild = true); graph.profileChanged(); graph.settings.kidsMode = "auto"; graph.kidsChanged()
        graph.grownUp = true
        show(startRoute(graph)); settle(6000)
        assertEquals("the child is watching", "p4", graph.store.profile?.id)
        assertFalse("${all()}", has("Who’s watching?"))
        assertFalse("and the grown-up's visit is over", graph.grownUp)
    }
}
