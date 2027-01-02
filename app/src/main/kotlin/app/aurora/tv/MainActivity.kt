package app.aurora.tv

import app.aurora.silo.look.provider
import android.os.Bundle
import android.app.SearchManager
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.aurora.tv.ui.components.Screensaver
import app.aurora.tv.ui.nav.Tab
import kotlinx.coroutines.delay
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.NavHost
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.BrowseScreen
import app.aurora.tv.ui.screens.ReportsScreen
import app.aurora.tv.ui.screens.ConnectScreen
import app.aurora.tv.ui.screens.PersonScreen
import app.aurora.tv.ui.screens.RailPage
import app.aurora.tv.ui.screens.HomeRowsScreen
import app.aurora.tv.ui.screens.SubtitleStyleScreen
import app.aurora.tv.ui.screens.DetailsScreen
import app.aurora.tv.ui.screens.MainScreen
import app.aurora.tv.ui.screens.ProfilesScreen
import app.aurora.tv.ui.screens.SignInScreen
import app.aurora.tv.ui.player.PlayerScreen

class MainActivity : ComponentActivity() {
    private val link = mutableStateOf<Route?>(null)
    /** Someone put the TV app on a phone or tablet: tell them once, before anything else. */
    private val wrongApp = mutableStateOf(false)
    private val phoneAppHere = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val graph = (application as AuroraApp).graph
        if (savedInstanceState == null) link.value = linkRoute(intent, graph)
        wrongApp.value = PhoneApp.shouldTell(this)
        setContent {
            if (wrongApp.value) app.aurora.tv.ui.screens.PhoneAppNotice(
                installed = phoneAppHere.value,
                onGet = { PhoneApp.get(this) },
                onStay = { PhoneApp.stay(this); wrongApp.value = false },
            ) else AuroraRoot(graph, link = link.value, onLinkUsed = { link.value = null })
        }
        // Speed on this Fire TV: the window reports each frame it draws, and the second frame
        // callback means the first frame is out.
        Pulse.watch(window)
        // The window opens on the mark (res/drawable/splash). Once the app has drawn, the mark goes:
        // the pages paint the whole screen, and a picture under them would be drawn for nothing.
        android.view.Choreographer.getInstance().let { c -> c.postFrameCallback { c.postFrameCallback { Pulse.firstFrame(); window.setBackgroundDrawable(null) } } }
    }

    override fun onStart() { super.onStart(); (application as AuroraApp).graph.onScreen(true) }

    // Back from the download: the button opens the phone app once it is installed.
    override fun onResume() { super.onResume(); if (wrongApp.value) phoneAppHere.value = PhoneApp.installed(this) }

    override fun onStop() { app.aurora.tv.ui.components.Undo.flush(); (application as AuroraApp).graph.onScreen(false); super.onStop() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        link.value = linkRoute(intent, (application as AuroraApp).graph)
    }
}

/**
 * Where a link or a voice search asks to go: aurora://search?query=..,
 * aurora://item/<id>, aurora://play/<id>, or the system search action.
 */
fun linkRoute(intent: Intent?, graph: Graph): Route? {
    intent ?: return null
    if (intent.action == Intent.ACTION_SEARCH) {
        graph.pendingSearch = intent.getStringExtra(SearchManager.QUERY) ?: intent.getStringExtra("query")
        return Route.Main(Tab.Search)
    }
    val uri = intent.data ?: return null
    if (uri.scheme != Brand.KEY) return null
    val id = uri.pathSegments.firstOrNull() ?: uri.getQueryParameter("id")
    return when (uri.host) {
        "search" -> { graph.pendingSearch = uri.getQueryParameter("query"); Route.Main(Tab.Search) }
        "item" -> id?.let { Route.Details(it) }
        // A link from outside Aurora (a web page, another app) never starts playback by itself:
        // it opens the title page, where Play is one press away.
        "play" -> id?.let { Route.Details(it) }
        "home" -> Route.Main()
        else -> null
    }
}

/** Where a launch begins: sign-in when there is no server, profiles when no one is picked or the door asks who it is, else Home. */
fun startRoute(graph: Graph): Route = when {
    graph.demo -> if (graph.store.profile == null || graph.asks(cold = true) != Door.Asks.Nothing) Route.Profiles else Route.Main()
    // A fresh install with the family server built in goes straight to the login.
    graph.store.server == null && Brand.SERVER.isNotEmpty() -> Route.SignIn(Brand.SERVER)
    // A child's TV whose sign-in has run out opens where a grown-up signs in again, and not on the choice of servers.
    graph.store.accessToken == null && graph.kids && graph.store.profile != null && graph.store.server != null -> Route.SignIn(graph.store.server!!, expired = true)
    graph.store.server == null || graph.store.accessToken == null -> Route.Connect
    graph.store.profile == null || graph.asks(cold = true) != Door.Asks.Nothing -> Route.Profiles
    else -> Route.Main()
}

/** The pages only a grown-up opens from Kids mode. The child's own chooser of places is not one of them. */
internal fun behindDoor(r: Route): Boolean = when (r) {
    Route.KidsSetup, Route.Profiles, is Route.SettingsPage, Route.HomeRows, Route.SubtitleStyle, Route.Reports, Route.SimpleSetup, is Route.RowMaker -> true
    is Route.Main -> r.tab == Tab.Settings
    else -> false
}

/** The pages of Simple mode: its Home and the film, with the door and the sign-in before them, and the page that turns the mode on. */
internal fun simpleOpens(r: Route): Boolean = when (r) {
    is Route.Main, is Route.Player, is Route.SignIn, Route.Connect, Route.Profiles, Route.SimpleSetup -> true
    else -> false
}

/** One of those pages is open, on top or underneath, or on its way in. */
private fun doorOpen(nav: Navigator) = nav.tab == Tab.Settings || nav.wantTab == Tab.Settings || nav.stack.any(::behindDoor)

@OptIn(ExperimentalComposeUiApi::class)
/** Pages made like a film, on a dark ground of their own whatever the look. */
private val THEATRE = setOf(Route.WatchTonight, Route.Advent, Route.YearReview, Route.MovieNight, Route.Badges, Route.Channels, Route.Networks, Route.Quiz, Route.BlindTicket, Route.TimeMachine, Route.TasteSeed)

@Composable
fun AuroraRoot(graph: Graph, start: Route = remember { startRoute(graph) }, link: Route? = null, onLinkUsed: () -> Unit = {}) {
    // A fresh start owes no panel its focus back.
    val nav = remember { app.aurora.tv.ui.components.FocusTrail.returning = null; app.aurora.tv.ui.components.FocusTrail.lastWord = null; app.aurora.tv.ui.components.FocusTrail.openers.clear(); graph.atDoor = Door.Asks.Nothing
        Navigator(start).also { n -> if (start == Route.Profiles) graph.asks(cold = true).let { if (it != Door.Asks.Nothing) n.askWho(graph.store.profile?.id, it) } } }
    // Back after a long time: the one in front of the screen may be somebody else. Their pages wait behind the question.
    LaunchedEffect(graph.atDoor) { val a = graph.atDoor; if (a != Door.Asks.Nothing) { graph.atDoor = Door.Asks.Nothing; nav.askWho(graph.store.profile?.id, a) } }
    // A grown-up's visit to the settings ends by itself. What a child had open, a film among it, stays as it is.
    LaunchedEffect(graph.doorShut) { if (graph.doorShut > 0 && graph.kids && doorOpen(nav)) nav.reset(Route.Main()) }
    // The door falls shut behind a grown-up who has gone back to the child's pages, by whatever way. A page on its way in has a moment to stand.
    val beyond = doorOpen(nav) || nav.current is Route.SignIn || nav.current == Route.Connect
    LaunchedEffect(beyond) { if (!beyond) { delay(500); graph.grownUp = false } }
    // A household nobody has counted yet is counted once, when the app has settled.
    LaunchedEffect(Unit) { if (!graph.demo && graph.store.profile != null && graph.store.household.isEmpty()) { delay(20_000); runCatching { graph.household() } } }
    app.aurora.tv.ui.components.FocusHandBack()
    // A link is someone asking for something: it wakes the app's own screensaver as a key press does.
    var linkSeen by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Links open only once someone is signed in and a profile is chosen. At the door a link waits for the answer.
    LaunchedEffect(link, nav.door) {
        if (nav.door != Door.Asks.Nothing) return@LaunchedEffect
        // Simple mode has one page: a voice search or a link opens nothing there.
        // A link to a main page while one is already open switches its tab: opening "the same page"
        // again changed nothing, so a search link was lost whenever the app sat on Home.
        if (link != null && nav.stack.first() is Route.Main && !graph.settings.simpleMode) { if (link is Route.Main) { nav.home(link.tab); /* It brings its own words. */ nav.newSearch = false } else nav.go(link) }
        if (link != null) { linkSeen++; onLinkUsed() }
    }
    // The server ended the session (refresh token revoked or expired): back to sign-in, once.
    LaunchedEffect(graph.signedOut) {
        if (graph.signedOut) {
            graph.signedOut = false
            val server = graph.store.server
            if (server != null) nav.signInAgain(server, graph.store.profile?.id) else nav.reset(Route.Connect)
        }
    }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var saver by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf(false) }
    // A film that ends by itself lands on Details with no key pressed for two hours: count any page change as activity.
    LaunchedEffect(nav.current, linkSeen) { lastInput = System.currentTimeMillis(); if (linkSeen > 0) saver = false }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            if ((graph.kids || graph.settings.simpleMode) && (graph.grownUp || doorOpen(nav)) && nav.current !is Route.Player && System.currentTimeMillis() - lastInput > Graph.GROWN_UP_MS) graph.shutDoor()
            val m = graph.settings.screensaverMinutes
            if (!saver && m > 0 && nav.current !is Route.Player && nav.current !is Route.Trailer && System.currentTimeMillis() - lastInput > m * 60_000L) saver = true
        }
    }
    // A remote drives everything: D-pad focus must work even when the system reports touch mode.
    val inputMode = LocalInputModeManager.current
    DisposableEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard); onDispose { } }
    // One score on every card, when the profile asks for it. Children's profiles never see scores.
    val cardScore = if (graph.store.profile?.isChild == true || graph.kids) "off" else graph.settings.scoreOnCards
    val density = androidx.compose.ui.platform.LocalDensity.current
    val letters = app.aurora.tv.ui.theme.TextSize.now
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides remember(density, letters) { letters.on(density) }, LocalGraph provides graph, LocalNav provides nav, app.aurora.tv.ui.components.LocalCardScore provides cardScore) {
        // Where focus sits, kept for the page that opens from it. One listener for the whole app.
        // No ground here, and none on the window once the first page shows: each page fills the screen with its own, so the screen is filled once.
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            lastInput = System.currentTimeMillis()
            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) Pulse.key(e.nativeKeyEvent.eventTime)
            if (e.type == KeyEventType.KeyDown) app.aurora.tv.ui.theme.Room.went = e.key
            when {
                saver && e.type == KeyEventType.KeyDown -> { saver = false; swallowUp = true; true }
                swallowUp && e.type == KeyEventType.KeyUp -> { swallowUp = false; true }
                else -> { if (e.type == KeyEventType.KeyDown) { app.aurora.tv.ui.components.Toast.key(); app.aurora.tv.ui.components.Undo.on(nav.current.key to nav.tab) }; false }
            }
            // Menu opens the menu of what has the focus, with Undo as its first line. Where there is none, a menu with that line alone.
        }.onKeyEvent { e -> (e.key == Key.Menu && e.type == KeyEventType.KeyDown && app.aurora.tv.ui.components.Undo.ask()).also { if (it) swallowUp = true } }) {
            // The player and the pages that play like a theatre lower the lights of a bright look, before the page is drawn.
            val dark = nav.current.let { it is Route.Details && !app.aurora.tv.ui.theme.Look.paper || it is Route.Player || it is Route.Trailer || it in THEATRE || it is Route.Saga }
            val film = nav.current.let { it is Route.Player || it is Route.Trailer }
            // A provider's page wears that provider's colours, and so does every page opened from it. Back on Home the profile's own look returns.
            val host = (nav.stack.lastOrNull { it is Route.Provider } as? Route.Provider)?.of
            remember(host, graph.kids) { app.aurora.tv.ui.theme.Look.guest(host?.takeIf { !graph.kids }?.let { app.aurora.silo.look.Looks.provider(it) }); host }
            // A film comes up over the page it was started from, and that page keeps its own look until it is covered: changed before that, it moved under one's eyes.
            val opened = remember { booleanArrayOf(false) }
            remember(dark, film) { if (!film || !opened[0]) { app.aurora.tv.ui.theme.Look.stage = dark; app.aurora.tv.ui.theme.Look.film = film }; opened[0] = true; dark }
            LaunchedEffect(film) { if (film) { delay(app.aurora.tv.ui.nav.Lift.LIGHTS_MS + 40L); app.aurora.tv.ui.theme.Look.stage = true; app.aurora.tv.ui.theme.Look.film = true } }
            // In a film Menu opens sound and subtitles, and that alone: what stood to be undone is settled as it starts.
            LaunchedEffect(film) { if (film) app.aurora.tv.ui.components.Undo.flush() }
            NavHost(nav) { route ->
                // One place decides which pages exist in Simple mode. Any other shows its Home, whatever door led there.
                if (graph.settings.simpleMode && !simpleOpens(route)) app.aurora.tv.ui.screens.SimpleHome() else when (route) {
                    Route.Connect -> ConnectScreen()
                    is Route.SignIn -> SignInScreen(route.server, route.name, route.expired)
                    Route.Profiles -> ProfilesScreen()
                    is Route.Main -> if (graph.settings.simpleMode) app.aurora.tv.ui.screens.SimpleHome() else MainScreen(route.tab)
                    is Route.Details -> RailPage { DetailsScreen(route.id) }
                    is Route.Player -> app.aurora.tv.ui.screens.PreviouslyGate(route.request) { PlayerScreen(route.request) }
                    is Route.Browse -> RailPage { BrowseScreen(route.filter) }
                    is Route.Brand -> RailPage { app.aurora.tv.ui.screens.BrandScreen(route.filter) }
                    is Route.Provider -> RailPage { app.aurora.tv.ui.screens.ProviderScreen(route.of) }
                    is Route.Lists -> RailPage { app.aurora.tv.ui.screens.ListScreen(route.kind, route.id) }
                    Route.WatchTonight -> RailPage { app.aurora.tv.ui.screens.WatchTonightScreen() }
                    is Route.Collection -> RailPage { app.aurora.tv.ui.screens.CollectionScreen(route.id, route.name, route.server) }
                    Route.TasteSeed -> app.aurora.tv.ui.screens.TasteSeedScreen()
                    Route.Taste -> app.aurora.tv.ui.screens.TasteScreen()
                    is Route.BoxSet -> RailPage { app.aurora.tv.ui.screens.BoxSetScreen(route.id, route.libraryId, route.name) }
                    is Route.Person -> RailPage { PersonScreen(route.id, route.name) }
                    Route.HomeRows -> HomeRowsScreen()
                    Route.SubtitleStyle -> SubtitleStyleScreen()
                    Route.Reports -> ReportsScreen()
                    is Route.SettingsPage -> app.aurora.tv.ui.screens.SettingsPageScreen(route.id)
                    Route.Sagas -> RailPage { app.aurora.tv.ui.screens.SagasScreen() }
                    Route.Directors -> RailPage { app.aurora.tv.ui.screens.SagasScreen(directors = true) }
                    Route.Actors -> RailPage { app.aurora.tv.ui.screens.SagasScreen(actors = true) }
                    Route.Studios -> RailPage { app.aurora.tv.ui.screens.StudiosScreen() }
                    is Route.Saga -> RailPage { app.aurora.tv.ui.screens.SagaScreen(route.id) }
                    is Route.Laurels -> RailPage { app.aurora.tv.ui.title.LaurelsScreen(route.id) }
                    Route.Advent -> RailPage { app.aurora.tv.ui.screens.AdventScreen() }
                    Route.YearReview -> app.aurora.tv.ui.screens.YearReviewScreen()
                    Route.MovieNight -> RailPage { app.aurora.tv.ui.screens.MovieNightScreen() }
                    Route.Badges -> RailPage { app.aurora.tv.ui.screens.BadgesScreen() }
                    Route.Channels -> RailPage { app.aurora.tv.ui.screens.ChannelsScreen() }
                    Route.Networks -> RailPage { app.aurora.tv.ui.screens.NetworksScreen() }
                    Route.Quiz -> RailPage { app.aurora.tv.ui.screens.QuizScreen() }
                    Route.BlindTicket -> RailPage { app.aurora.tv.ui.screens.BlindTicketScreen() }
                    Route.TimeMachine -> RailPage { app.aurora.tv.ui.screens.TimeMachineScreen() }
                    Route.Moments -> RailPage { app.aurora.tv.ui.screens.MomentsScreen() }
                    is Route.Trailer -> app.aurora.tv.ui.screens.TrailerScreen(route.video, route.title)
                    is Route.RowGrid -> RailPage { app.aurora.tv.ui.screens.RowGridScreen(route.id, route.title) }
                    is Route.RowMaker -> app.aurora.tv.ui.screens.RowMakerScreen(route.index)
                    Route.SimpleSetup -> app.aurora.tv.ui.screens.SimpleSetupScreen()
                    is Route.Looks -> app.aurora.tv.ui.screens.LooksScreen(route.kids)
                    Route.Faces -> app.aurora.tv.ui.screens.FacesScreen()
                    Route.KidsSetup -> app.aurora.tv.ui.screens.KidsSetupScreen()
                    is Route.Categories -> RailPage { app.aurora.tv.ui.theme.SkyBox(follow = true) { app.aurora.tv.ui.screens.CategoriesTab(route.kind) } }
                    Route.Coming -> RailPage { app.aurora.tv.ui.theme.SkyBox { app.aurora.tv.ui.screens.ComingUpTab() } }
                    Route.Lounge -> RailPage { app.aurora.tv.ui.screens.LoungeTab() }
                    Route.Inbox -> RailPage { app.aurora.tv.ui.theme.SkyBox { app.aurora.tv.ui.screens.InboxTab() } }
                    Route.Passport -> RailPage { app.aurora.tv.ui.screens.PassportScreen() }
                    Route.SeenIt -> app.aurora.tv.ui.screens.SeenItScreen()
                    Route.Duels -> app.aurora.tv.ui.screens.DuelsScreen()
                    Route.Quests -> RailPage { app.aurora.tv.ui.screens.QuestsScreen() }
                    Route.OnThisDay -> RailPage { app.aurora.tv.ui.screens.OnThisDayScreen() }
                    Route.SixDegrees -> RailPage { app.aurora.tv.ui.screens.SixDegreesScreen() }
                }
            }
            // The room's own front. Never before a film, nor on the pages before anyone has chosen a profile.
            app.aurora.tv.ui.theme.Room.Front(shown = !film && !saver && app.aurora.tv.ui.components.FocusTrail.panels == 0 && nav.current !is Route.SignIn && nav.current != Route.Connect && nav.current != Route.Profiles)
            app.aurora.tv.ui.components.Side.Host()
            if (saver) Screensaver()
            app.aurora.tv.ui.components.Confirm.Host()
            app.aurora.tv.ui.screens.SwitchProfile.Host()
            // A message that waits for a key waits behind the screensaver, and is there when a key ends it.
            if (!saver) app.aurora.tv.ui.components.Toast.Host()
            app.aurora.tv.ui.components.Undo.Host()
        }
    }
}
