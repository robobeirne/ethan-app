package app.ethan.tv

import android.os.Bundle
import android.app.SearchManager
import android.content.Intent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.ethan.tv.ui.components.Screensaver
import app.ethan.tv.ui.nav.Tab
import kotlinx.coroutines.delay
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.NavHost
import app.ethan.tv.ui.nav.Navigator
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.screens.BrowseScreen
import app.ethan.tv.ui.screens.ReportsScreen
import app.ethan.tv.ui.screens.ConnectScreen
import app.ethan.tv.ui.screens.PersonScreen
import app.ethan.tv.ui.screens.RailPage
import app.ethan.tv.ui.screens.HomeRowsScreen
import app.ethan.tv.ui.screens.SubtitleStyleScreen
import app.ethan.tv.ui.screens.DetailsScreen
import app.ethan.tv.ui.screens.MainScreen
import app.ethan.tv.ui.screens.ProfilesScreen
import app.ethan.tv.ui.screens.SignInScreen
import app.ethan.tv.ui.player.PlayerScreen
import app.ethan.tv.ui.theme.G

class MainActivity : ComponentActivity() {
    private val link = mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val graph = (application as EthanApp).graph
        if (savedInstanceState == null) link.value = linkRoute(intent, graph)
        setContent { EthanRoot(graph, link = link.value, onLinkUsed = { link.value = null }) }
    }

    override fun onStart() { super.onStart(); (application as EthanApp).graph.onScreen(true) }

    override fun onStop() { (application as EthanApp).graph.onScreen(false); super.onStop() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        link.value = linkRoute(intent, (application as EthanApp).graph)
    }
}

/**
 * Where a link or a voice search asks to go: ethan://search?query=..,
 * ethan://item/<id>, ethan://play/<id>, or the system search action.
 */
fun linkRoute(intent: Intent?, graph: Graph): Route? {
    intent ?: return null
    if (intent.action == Intent.ACTION_SEARCH) {
        graph.pendingSearch = intent.getStringExtra(SearchManager.QUERY) ?: intent.getStringExtra("query")
        return Route.Main(Tab.Search)
    }
    val uri = intent.data ?: return null
    if (uri.scheme != "ethan") return null
    val id = uri.pathSegments.firstOrNull() ?: uri.getQueryParameter("id")
    return when (uri.host) {
        "search" -> { graph.pendingSearch = uri.getQueryParameter("query"); Route.Main(Tab.Search) }
        "item" -> id?.let { Route.Details(it) }
        // A link from outside Ethan (a web page, another app) never starts playback by itself:
        // it opens the title page, where Play is one press away.
        "play" -> id?.let { Route.Details(it) }
        "home" -> Route.Main()
        else -> null
    }
}

/** Where a launch begins: sign-in when there is no server, profiles when no one is picked, else Home. */
fun startRoute(graph: Graph): Route = when {
    graph.demo -> if (graph.store.profile == null) Route.Profiles else Route.Main()
    // A fresh install with the family server built in goes straight to the login.
    graph.store.server == null && BuildConfig.DEFAULT_SERVER.isNotEmpty() -> Route.SignIn(BuildConfig.DEFAULT_SERVER)
    graph.store.server == null || graph.store.accessToken == null -> Route.Connect
    graph.store.profile == null -> Route.Profiles
    else -> Route.Main()
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun EthanRoot(graph: Graph, start: Route = remember { startRoute(graph) }, link: Route? = null, onLinkUsed: () -> Unit = {}) {
    // A fresh start owes no panel its focus back.
    val nav = remember { app.ethan.tv.ui.components.FocusTrail.returning = null; app.ethan.tv.ui.components.FocusTrail.openers.clear(); Navigator(start) }
    // Links open only once someone is signed in and a profile is chosen.
    LaunchedEffect(link) {
        // Simple mode has one page: a voice search or a link opens nothing there.
        if (link != null && start is Route.Main && !graph.settings.simpleMode) nav.go(link)
        if (link != null) onLinkUsed()
    }
    // The server ended the session (refresh token revoked or expired): back to sign-in, once.
    LaunchedEffect(graph.signedOut) {
        if (graph.signedOut) {
            graph.signedOut = false
            val server = graph.store.server
            nav.reset(if (server != null) Route.SignIn(server) else Route.Connect)
        }
    }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var saver by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf(false) }
    // A film that ends by itself lands on Details with no key pressed for two hours: count any page change as activity.
    LaunchedEffect(nav.current) { lastInput = System.currentTimeMillis() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            val m = graph.settings.screensaverMinutes
            if (!saver && m > 0 && nav.current !is Route.Player && nav.current !is Route.Trailer && System.currentTimeMillis() - lastInput > m * 60_000L) saver = true
        }
    }
    // A remote drives everything: D-pad focus must work even when the system reports touch mode.
    val inputMode = LocalInputModeManager.current
    DisposableEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard); onDispose { } }
    // One score on every card, when the profile asks for it. Children's profiles never see scores.
    val cardScore = if (graph.store.profile?.isChild == true || graph.kids) "off" else graph.settings.scoreOnCards
    CompositionLocalProvider(LocalGraph provides graph, LocalNav provides nav, app.ethan.tv.ui.components.LocalCardScore provides cardScore) {
        Box(Modifier.fillMaxSize().background(G.ground).onPreviewKeyEvent { e ->
            lastInput = System.currentTimeMillis()
            when {
                saver && e.type == KeyEventType.KeyDown -> { saver = false; swallowUp = true; true }
                swallowUp && e.type == KeyEventType.KeyUp -> { swallowUp = false; true }
                else -> false
            }
        }) {
            NavHost(nav) { route ->
                when (route) {
                    Route.Connect -> ConnectScreen()
                    is Route.SignIn -> SignInScreen(route.server, route.name)
                    Route.Profiles -> ProfilesScreen()
                    is Route.Main -> if (graph.settings.simpleMode) app.ethan.tv.ui.screens.SimpleHome() else MainScreen(route.tab)
                    is Route.Details -> RailPage { DetailsScreen(route.id) }
                    is Route.Player -> PlayerScreen(route.request)
                    is Route.Browse -> RailPage { BrowseScreen(route.filter) }
                    is Route.Lists -> RailPage { app.ethan.tv.ui.screens.ListScreen(route.kind, route.id) }
                    Route.WatchTonight -> RailPage { app.ethan.tv.ui.screens.WatchTonightScreen() }
                    is Route.Collection -> RailPage { app.ethan.tv.ui.screens.CollectionScreen(route.id, route.name, route.server) }
                    Route.TasteSeed -> app.ethan.tv.ui.screens.TasteSeedScreen()
                    Route.Taste -> app.ethan.tv.ui.screens.TasteScreen()
                    is Route.BoxSet -> RailPage { app.ethan.tv.ui.screens.BoxSetScreen(route.id, route.libraryId, route.name) }
                    is Route.Person -> RailPage { PersonScreen(route.id, route.name) }
                    Route.HomeRows -> HomeRowsScreen()
                    Route.SubtitleStyle -> SubtitleStyleScreen()
                    Route.Reports -> ReportsScreen()
                    is Route.SettingsPage -> app.ethan.tv.ui.screens.SettingsPageScreen(route.id)
                    Route.Sagas -> RailPage { app.ethan.tv.ui.screens.SagasScreen() }
                    Route.Directors -> RailPage { app.ethan.tv.ui.screens.SagasScreen(directors = true) }
                    Route.Studios -> RailPage { app.ethan.tv.ui.screens.StudiosScreen() }
                    is Route.Saga -> RailPage { app.ethan.tv.ui.screens.SagaScreen(route.id) }
                    Route.Advent -> RailPage { app.ethan.tv.ui.screens.AdventScreen() }
                    Route.YearReview -> app.ethan.tv.ui.screens.YearReviewScreen()
                    Route.MovieNight -> RailPage { app.ethan.tv.ui.screens.MovieNightScreen() }
                    Route.Badges -> RailPage { app.ethan.tv.ui.screens.BadgesScreen() }
                    Route.Channels -> RailPage { app.ethan.tv.ui.screens.ChannelsScreen() }
                    Route.Networks -> RailPage { app.ethan.tv.ui.screens.NetworksScreen() }
                    Route.Quiz -> RailPage { app.ethan.tv.ui.screens.QuizScreen() }
                    Route.BlindTicket -> RailPage { app.ethan.tv.ui.screens.BlindTicketScreen() }
                    Route.TimeMachine -> RailPage { app.ethan.tv.ui.screens.TimeMachineScreen() }
                    is Route.Trailer -> app.ethan.tv.ui.screens.TrailerScreen(route.video, route.title)
                    is Route.RowGrid -> RailPage { app.ethan.tv.ui.screens.RowGridScreen(route.id, route.title) }
                    is Route.RowMaker -> app.ethan.tv.ui.screens.RowMakerScreen(route.index)
                    Route.SimpleSetup -> app.ethan.tv.ui.screens.SimpleSetupScreen()
                    Route.KidsSetup -> app.ethan.tv.ui.screens.KidsSetupScreen()
                }
            }
            if (saver) Screensaver()
            app.ethan.tv.ui.components.Confirm.Host()
            app.ethan.tv.ui.components.Toast.Host()
        }
    }
}
