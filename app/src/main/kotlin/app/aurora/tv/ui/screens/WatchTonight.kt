package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Backdrop
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.HeroInfo
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** Where a Watch Tonight pick came from, in words. */
fun pickReason(item: Item, cold: Boolean): String = when (item.watchTonightSource) {
    "continue_watching" -> "You started this"
    "next_up" -> "Next episode for you"
    else -> if (cold) "Popular on your server" else "Picked for your taste"
}

/**
 * "Can't decide?": one title at a time from Silo's Watch Tonight picks. For you mixes
 * what you started with taste picks; Something new skips what you've begun. Next pick
 * moves on, and Silo never offers a passed title again in this deck.
 */
@Composable
fun WatchTonightScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("discover") }
    val deck = remember { mutableStateListOf<Item>() }
    val passed = remember { mutableStateListOf<String>() }
    var at by remember { mutableStateOf(0) }
    var cold by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(true) }
    var state by remember { mutableStateOf<Any?>(null) } // null loading, Unit ready, Throwable failed
    val playFocus = remember { FocusRequester() }

    suspend fun fill() {
        runCatching { graph.catalog.watchTonightCards(mode, passed.toList() + deck.map { it.id }) }
            .onSuccess { page ->
                cold = page.isCold; more = page.hasMore
                if (page.pagingLimited) passed.clear()
                deck += page.items.filter { n -> deck.none { it.id == n.id } }
                state = Unit
            }
            .onFailure { if (deck.isEmpty()) state = it }
    }
    LaunchedEffect(mode) { deck.clear(); passed.clear(); at = 0; state = null; fill() }

    val pick = deck.getOrNull(at)
    Box(Modifier.fillMaxSize().background(G.ground)) {
        app.aurora.tv.ui.theme.Sky(follow = true)
        Backdrop(pick?.let { it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl })
        when {
            state == null -> Centered { Spinner(36.dp) }
            state is Throwable -> Centered { ErrorPanel(state as Throwable, { scope.launch { state = null; fill() } }) }
            pick == null -> {
                app.aurora.tv.ui.components.EmptySpot("That’s every pick for now", if (mode == "continue") "Nothing is in progress. Try Something new." else "You’ve passed on everything Silo had in mind. Come back later or start again.", app.aurora.tv.ui.components.Icons.film, if (mode == "continue") "Something new" else "Start again") { if (mode == "continue") mode = "discover" else scope.launch { state = null; fill() } }
            }
            else -> Column(Modifier.align(Alignment.BottomStart).padding(start = G.contentX, bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Chip("For you", mode == "discover") { mode = "discover" }
                    Chip("Pick up again", mode == "continue") { mode = "continue" }
                }
                T(pickReason(pick, cold), Type.caption, color = G.accent)
                HeroInfo(pick, showScores = graph.settings.showScores && graph.store.profile?.isChild != true && !graph.kids)
                Gap(h = 4.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val started = pick.progress != null
                    PillButton(if (started) "Resume" else "Play", Icons.play, focusRequester = playFocus,
                        onClick = { nav.go(Route.Player(PlayRequest(pick.playTarget))) })
                    PillButton("Next pick", Icons.next, onClick = {
                        passed += pick.id
                        at++
                        // Keep three picks ahead so Next never waits.
                        if (more && deck.size - at < 3) scope.launch { fill() }
                    })
                    PillButton("More info", Icons.info, onClick = { nav.go(Route.Details(pick.detailTarget)) })
                    val inList = app.aurora.tv.ui.components.Listed.of(pick.detailTarget, pick.userState?.inWatchlist)
                    PillButton(null, if (inList) Icons.check else Icons.plus, active = inList, label = if (inList) "Remove from My List" else "Add to My List", onClick = {
                        scope.launch {
                            runCatching { graph.catalog.setWatchlist(pick.detailTarget, !inList) }
                                .onSuccess {
                                    app.aurora.tv.ui.components.Listed.now[pick.detailTarget] = !inList
                                    Toast.show(if (inList) "Removed from My List" else "Added to My List")
                                    deck[at] = pick.copy(userState = (pick.userState ?: app.aurora.silo.UserState()).copy(inWatchlist = !inList))
                                }
                                .onFailure { Toast.show("Couldn’t reach Silo. Try again.") }
                        }
                    })
                }
                T("${at + 1} of ${deck.size}${if (more) "+" else ""}", Type.caption, color = G.inkDim)
            }
        }
    }
    LaunchedEffect(state == Unit, mode) { if (state == Unit && pick != null) playFocus.focusSoon() }
}
