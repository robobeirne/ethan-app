package app.ethan.tv

import android.os.Bundle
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
import app.ethan.tv.ui.screens.ConnectScreen
import app.ethan.tv.ui.screens.PersonScreen
import app.ethan.tv.ui.screens.DetailsScreen
import app.ethan.tv.ui.screens.MainScreen
import app.ethan.tv.ui.screens.ProfilesScreen
import app.ethan.tv.ui.screens.SignInScreen
import app.ethan.tv.ui.player.PlayerScreen
import app.ethan.tv.ui.theme.G

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val graph = (application as EthanApp).graph
        setContent { EthanRoot(graph) }
    }
}

/** Where a launch begins: sign-in when there is no server, profiles when no one is picked, else Home. */
fun startRoute(graph: Graph): Route = when {
    graph.demo -> if (graph.store.profile == null) Route.Profiles else Route.Main()
    graph.store.server == null || graph.store.accessToken == null -> Route.Connect
    graph.store.profile == null -> Route.Profiles
    else -> Route.Main()
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun EthanRoot(graph: Graph, start: Route = remember { startRoute(graph) }) {
    val nav = remember { Navigator(start) }
    // A remote drives everything: D-pad focus must work even when the system reports touch mode.
    val inputMode = LocalInputModeManager.current
    DisposableEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard); onDispose { } }
    CompositionLocalProvider(LocalGraph provides graph, LocalNav provides nav) {
        Box(Modifier.fillMaxSize().background(G.ground)) {
            NavHost(nav) { route ->
                when (route) {
                    Route.Connect -> ConnectScreen()
                    is Route.SignIn -> SignInScreen(route.server, route.name)
                    Route.Profiles -> ProfilesScreen()
                    is Route.Main -> MainScreen(route.tab)
                    is Route.Details -> DetailsScreen(route.id)
                    is Route.Player -> PlayerScreen(route.request)
                    is Route.Browse -> BrowseScreen(route.filter)
                    is Route.Person -> PersonScreen(route.id, route.name)
                }
            }
        }
    }
}
