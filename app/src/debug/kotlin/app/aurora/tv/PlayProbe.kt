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
 */
class PlayProbe : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as AuroraApp).graph
        val server = intent.getStringExtra("server") ?: return finish()
        val title = intent.getStringExtra("title") ?: return finish()
        lifecycleScope.launch {
            graph.silo.login(server, "tester", "tester")
            graph.store.profile = graph.silo.profiles().first()
            graph.onScreen(true)
            setContent { AuroraRoot(graph, link = Route.Player(PlayRequest(title, startAt = 0.0)), onLinkUsed = {}) }
        }
    }
}
