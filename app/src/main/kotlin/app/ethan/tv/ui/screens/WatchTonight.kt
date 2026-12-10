package app.ethan.tv.ui.screens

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
import app.ethan.silo.Item
import app.ethan.silo.PlayRequest
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Backdrop
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.EmptyNote
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.HeroInfo
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.Toast
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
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
        Backdrop(pick?.let { it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl })
        when {
            state == null -> Centered { Spinner(36.dp) }
            state is Throwable -> Centered { ErrorPanel(state as Throwable, { scope.launch { state = null; fill() } }) }
            pick == null -> Centered {
                EmptyNote("That's every pick for now", if (mode == "continue") "Nothing is in progress. Try Something new." else "You've passed on everything Silo had in mind. Come back later or start again.")
            }
            else -> Column(Modifier.align(Alignment.BottomStart).padding(start = G.contentX, bottom = 56.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("For you", mode == "discover") { mode = "discover" }
                    Chip("Pick up again", mode == "continue") { mode = "continue" }
                }
                T(pickReason(pick, cold).uppercase(), Type.caption, color = G.accent)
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
                    val inList = pick.userState?.inWatchlist == true
                    PillButton(null, if (inList) Icons.check else Icons.plus, active = inList, label = if (inList) "Remove from My List" else "Add to My List", onClick = {
                        scope.launch {
                            runCatching { graph.catalog.setWatchlist(pick.detailTarget, !inList) }
                                .onSuccess {
                                    Toast.show(if (inList) "Removed from My List" else "Added to My List")
                                    deck[at] = pick.copy(userState = (pick.userState ?: app.ethan.silo.UserState()).copy(inWatchlist = !inList))
                                }
                                .onFailure { Toast.show("Couldn't reach Silo. Try again.") }
                        }
                    })
                }
                T("${at + 1} of ${deck.size}${if (more) "+" else ""}", Type.caption, color = G.inkDim)
            }
        }
    }
    LaunchedEffect(state == Unit, mode) { if (state == Unit && pick != null) playFocus.focusSoon() }
}
