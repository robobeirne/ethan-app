package app.aurora.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.nav.Route
import kotlinx.coroutines.launch

/**
 * Debug builds only, for .github/scripts/tv-play.sh: signs in to the server named in the intent and plays a title.
 * From there on everything is the app itself: its pages, its player and its talk with the server.
 * With no server in the intent it opens the demo library, for .github/scripts/tv-press.sh: on Home, or in the title named.
 */
class PlayProbe : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as AuroraApp).graph
        val title = intent.getStringExtra("title")
        val server = intent.getStringExtra("server")
        if (server == null) {
            graph.enterDemo(true)
            graph.store.profile = app.aurora.silo.Profile("p1", "Alex", isPrimary = true)
            graph.onScreen(true)
            return setContent { AuroraRoot(graph, if (title == null) Route.Main() else Route.Player(PlayRequest(title, startAt = 600.0))) }
        }
        if (title == null) return finish()
        lifecycleScope.launch {
            graph.silo.login(server, "tester", "tester")
            graph.store.profile = graph.silo.profiles().first()
            graph.onScreen(true)
            setContent { AuroraRoot(graph, link = Route.Player(PlayRequest(title, startAt = 0.0)), onLinkUsed = {}) }
        }
    }
}
