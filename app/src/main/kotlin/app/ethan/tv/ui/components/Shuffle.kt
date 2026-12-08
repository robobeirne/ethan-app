package app.ethan.tv.ui.components

import app.ethan.silo.Catalog
import app.ethan.silo.PlayRequest
import app.ethan.tv.ui.nav.Navigator
import app.ethan.tv.ui.nav.Route
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Starts a Silo shuffle of a series, season, library or collection and plays its first pick
 * from the beginning. Silo keeps the order, so nothing repeats until everything has played.
 */
fun startShuffle(catalog: Catalog, nav: Navigator, scope: CoroutineScope, kind: String, id: String) {
    scope.launch {
        runCatching { catalog.startShuffle(kind, id) }
            .onSuccess { nav.go(Route.Player(PlayRequest(it.current.id, startAt = 0.0, shuffleId = it.id))) }
            .onFailure { Toast.show(if ((it as? app.ethan.silo.SiloException)?.status == 409) "Nothing here can play." else "Couldn't reach Silo. Try again.") }
    }
}
