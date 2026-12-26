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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.aurora.tv.ui.components.playsWith

/** The picks dealt on one visit to the page: what was offered, what was passed, and where the viewer is. The last few visits are kept. */
private class Picks {
    val deck = mutableStateListOf<Item>()
    val passed = mutableStateListOf<String>()
    var mode = ""
    var at by mutableStateOf(0)
    var cold by mutableStateOf(false)
    var more by mutableStateOf(true)
    /** Null while loading, Unit when ready, a Throwable when it failed. */
    var state by mutableStateOf<Any?>(null)

    companion object {
        private val kept = object : LinkedHashMap<String, Picks>() { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Picks>) = size > 3 }
        fun of(visit: String): Picks = kept.getOrPut(visit) { Picks() }
    }
}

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
    var mode by rememberSaveable { mutableStateOf("discover") }
    // The picks of this visit. Back from a title's page finds the same ones, at the same place.
    val visit = rememberSaveable { System.nanoTime() }
    val hand = remember { Picks.of("$visit|${graph.demo}|${graph.store.profile?.id}") }
    val deck = hand.deck; val passed = hand.passed
    var at by hand::at
    var cold by hand::cold
    var more by hand::more
    var state by hand::state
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
    LaunchedEffect(mode) {
        if (hand.mode == mode && deck.isNotEmpty()) return@LaunchedEffect
        hand.mode = mode; deck.clear(); passed.clear(); at = 0; state = null; fill()
    }
    fun onward(id: String) {
        passed += id
        at++
        // Keep three picks ahead so Next never waits.
        if (more && deck.size - at < 3) scope.launch { fill() }
    }
    fun back() { if (at > 0) { at--; passed.remove(deck[at].id) } }

    val pick = deck.getOrNull(at)
    // Rewind and Fast forward turn the picks, whichever button has focus. Play plays the one in view.
    Box(Modifier.fillMaxSize().background(G.ground).onPreviewKeyEvent { e ->
        when (e.key) {
            Key.MediaRewind, Key.MediaPrevious -> { if (e.type == KeyEventType.KeyDown) back(); true }
            Key.MediaFastForward, Key.MediaNext -> { if (e.type == KeyEventType.KeyDown) pick?.let { onward(it.id) }; true }
            else -> false
        }
    }.playsWith(pick?.let { p -> { nav.go(Route.Player(PlayRequest(p.playTarget))) } })) {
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
                    PillButton("Next pick", Icons.next, onClick = { onward(pick.id) })
                    // One press too many is one press back.
                    if (at > 0) PillButton("Previous pick", Icons.previous, onClick = {
                        back()
                        // At the first pick this button goes: the one beside it takes focus.
                        if (at == 0) scope.launch { playFocus.focusSoon() }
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
