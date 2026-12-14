package app.aurora.tv.ui.components

import app.aurora.tv.Brand
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.aurora.silo.Catalog
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The id of the row that joins Continue Watching and Next Up. */
const val MERGED_ROW = Brand.KEY + "-merged-continue"

class MenuAction(val label: String, val icon: ImageVector?, val run: () -> Unit)

/**
 * A side panel of actions for one title, opened by holding OK or pressing
 * Menu. Back or any action closes it. Every list in the app offers the same
 * actions, so a title can always be tidied away from where it is.
 */
@Composable
fun ActionPanel(item: Item?, actions: List<MenuAction>, onClose: () -> Unit) {
    AnimatedVisibility(item != null, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.fast))) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)))
    }
    AnimatedVisibility(
        item != null, Modifier.fillMaxSize(),
        enter = slideInHorizontally(tween(G.normal)) { it / 3 } + fadeIn(tween(G.normal)),
        exit = slideOutHorizontally(tween(G.fast)) { it / 3 } + fadeOut(tween(G.fast)),
    ) {
        val it = item ?: return@AnimatedVisibility
        val first = remember { FocusRequester() }
        // The card that opened this panel: a question one of its actions asks returns focus there.
        val opener = remember { FocusTrail.last }
        androidx.compose.runtime.DisposableEffect(Unit) { FocusTrail.origin = opener; onDispose { if (FocusTrail.origin === opener) FocusTrail.origin = null } }
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(
                Modifier.fillMaxHeight().width(340.dp)
                    .background(Brush.horizontalGradient(listOf(Color(0xF21C1C1E), Color(0xFA161618))))
                    .padding(horizontal = 28.dp, vertical = G.safeTop + 8.dp)
                    .modal(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TitleArt(it, maxWidth = 220.dp, height = 56.dp)
                Gap(h = 4.dp)
                MetaLine(it, audio = false)
                Gap(h = 14.dp)
                actions.forEachIndexed { i, a ->
                    Focusable({ a.run(); onClose() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false,
                        focusRequester = if (i == 0) first else null) { f ->
                        Row(
                            Modifier.fillMaxWidth().height(42.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { a.icon?.let { ic -> Icon(ic, 18.dp, if (f) Color.Black else G.inkDim) } }
                            Gap(w = 12.dp)
                            T(a.label, Type.label, color = if (f) Color.Black else G.ink, maxLines = 2)
                        }
                    }
                }
            }
        }
        LaunchedEffect(it.id) { first.focusSoon() }
    }
}

/**
 * The actions for a card. [row] tells which list it sits in, so a Continue
 * Watching card can be removed from that row. [hide] takes the card off the
 * screen at once; [refresh] reloads the page after the server agrees.
 */
fun cardActions(
    item: Item,
    row: HomeSection?,
    catalog: Catalog,
    nav: Navigator,
    scope: CoroutineScope,
    hide: (String) -> Unit,
    refresh: () -> Unit,
    canClearProgress: Boolean = false,
): List<MenuAction> = buildList {
    // Every server action says how it went: a silent failure looks like a broken remote.
    fun send(done: String, block: suspend () -> Unit) = scope.launch {
        runCatching { block() }.onSuccess { Toast.show(done) }.onFailure { Toast.show("Couldn't reach Silo. Try again.") }
        refresh()
    }
    val resumable = item.progress != null
    val ep = item.episodeLabel?.let { " $it" } ?: ""
    add(MenuAction((if (resumable) "Resume" else "Play") + ep, Icons.play) { nav.go(Route.Player(PlayRequest(item.playTarget))) })
    if (resumable) add(MenuAction("Start from the beginning", Icons.restart) { nav.go(Route.Player(PlayRequest(item.playTarget, startAt = 0.0))) })
    // No resume point, no watched mark, nothing in the history: for a peek at someone else's series, or a present to check.
    add(MenuAction("Play without saving to history", Icons.incognito) { nav.go(Route.Player(PlayRequest(item.playTarget, incognito = true))) })
    add(MenuAction(if (item.isEpisode) "Episodes and info" else "More info", Icons.info) { nav.go(Route.Details(item.detailTarget)) })
    val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
    add(MenuAction(if (inList) "Remove from My List" else "Add to My List", if (inList) Icons.check else Icons.plus) {
        send(if (inList) "Removed from My List" else "Added to My List") { catalog.setWatchlist(item.detailTarget, !inList); Listed.now[item.detailTarget] = !inList }
    })
    if (row != null && (row.isResumeRow || row.isNextUpRow)) {
        // A merged row holds both kinds: a card with no progress came from Next Up.
        val nextUp = row.isNextUpRow || (row.id == MERGED_ROW && item.resumeSeconds <= 0.0)
        val surface = if (nextUp) "next_up" else "continue_watching"
        add(MenuAction(if (nextUp) "Remove from Next Up" else "Remove from Continue Watching", Icons.close) {
            hide("${row.id}|${item.id}")
            send(if (nextUp) "Removed from Next Up" else "Removed from Continue Watching") { catalog.dismiss(surface, item) }
        })
    }
    if (resumable && !item.isSeries && canClearProgress) add(MenuAction("Clear progress", Icons.restart) {
        // Keeps watched state and history: only the resume point goes, and the card leaves Continue Watching.
        if (row != null && row.isResumeRow) hide("${row.id}|${item.id}")
        send("Progress cleared") { catalog.clearProgress(item.id) }
    })
    val watched = item.played
    add(MenuAction(if (watched) "Mark as unwatched" else "Mark as watched", Icons.check) {
        val mark = { send(if (watched) "Marked as unwatched" else "Marked as watched") { catalog.setWatched(item.id, !watched) }; Unit }
        // A whole series changes many episodes in one press: ask first.
        if (item.isSeries) Confirm.ask(seriesMarkTitle(item.title, !watched), seriesMarkDetail(!watched), seriesMarkYes(!watched) to mark) else mark()
    })
    if (!item.isEpisode) add(MenuAction("Not interested", Icons.eyeOff) {
        hide("*|${item.detailTarget}")
        send("Hidden from your recommendations") { catalog.setNotInterested(item.detailTarget, true); app.aurora.tv.AuroraApp.forgetTaste() }
    })
}

/**
 * A side panel listing the values of one filter or setting. The current
 * value has a check and takes focus first.
 */
@Composable
fun OptionPanel(
    title: String?, options: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit, ticks: Boolean = true,
    /** Several can be on at once: each pick toggles one, ticks follow this set and the panel stays open. */
    checked: Set<String>? = null,
    /** A second, smaller line under an option's name, by value. A row with one stands taller. */
    notes: Map<String, String> = emptyMap(),
    onClose: () -> Unit,
) {
    AnimatedVisibility(title != null, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.fast))) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)))
    }
    AnimatedVisibility(
        title != null, Modifier.fillMaxSize(),
        enter = slideInHorizontally(tween(G.normal)) { it / 3 } + fadeIn(tween(G.normal)),
        exit = slideOutHorizontally(tween(G.fast)) { it / 3 } + fadeOut(tween(G.fast)),
    ) {
        val sel = remember { FocusRequester() }
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxHeight().width(320.dp).background(Color(0xFA18181A)).padding(top = G.safeTop + 8.dp, start = 24.dp, end = 24.dp)) {
                T(title.orEmpty(), Type.title)
                Gap(h = 12.dp)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.modal(), verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 80.dp)) {
                    items(options.size) { i ->
                        val (value, label) = options[i]
                        val isSel = value == selected || (selected == null && i == 0)
                        val ticked = if (checked != null) value in checked else isSel && ticks
                        Focusable({ onPick(value); if (checked == null) onClose() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false,
                            focusRequester = if (isSel) sel else null, label = if (checked != null) "$label, ${if (ticked) "in" else "not in"}" else null) { f ->
                            val note = notes[value]
                            Row(Modifier.fillMaxWidth().height(if (note == null) 38.dp else 54.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    T(label, Type.label, color = if (f) Color.Black else if (isSel || ticked) G.ink else G.inkDim, maxLines = 1)
                                    if (note != null) T(note, Type.meta, color = if (f) Color(0xCC000000) else G.inkDim, maxLines = 1)
                                }
                                if (ticked) Icon(Icons.check, 16.dp, if (f) Color.Black else G.accent)
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(title) { sel.focusSoon() }
    }
}


fun seriesMarkTitle(title: String, watched: Boolean) = "Mark all of $title as ${if (watched) "watched" else "unwatched"}?"
fun seriesMarkDetail(watched: Boolean) =
    if (watched) "Every episode in every season is marked watched." else "Every episode goes back to unwatched and its resume point is cleared. Your watch history stays."
fun seriesMarkYes(watched: Boolean) = if (watched) "Mark every episode watched" else "Mark every episode unwatched"

/** One question, asked before a press changes a lot at once. */
class Ask(val title: String, val detail: String, val choices: List<Pair<String, () -> Unit>>, val returnTo: FocusRequester?)

/**
 * Asks before a whole series or season is marked. Cancel has focus first, so a second
 * press of OK by accident changes nothing. Back cancels too.
 */
object Confirm {
    var current by androidx.compose.runtime.mutableStateOf<Ask?>(null)
        private set

    fun ask(title: String, detail: String, vararg choices: Pair<String, () -> Unit>) {
        current = Ask(title, detail, choices.toList(), FocusTrail.origin ?: FocusTrail.last)
    }

    fun close() { current = null }

    @Composable
    fun Host() {
        val a = current
        AnimatedVisibility(a != null, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.fast))) {
            Box(Modifier.fillMaxSize().background(Color(0xCC000000)))
        }
        if (a == null) return
        val first = remember(a) { FocusRequester() }
        BackHandler { close() }
        androidx.compose.runtime.DisposableEffect(a) {
            FocusTrail.panels++
            onDispose {
                FocusTrail.panels--
                // After the action panel has handed focus back, so this is the last word on where focus sits.
                a.returnTo?.let { o ->
                    if (FocusTrail.roots > 0) { FocusTrail.lastWord = o; FocusTrail.owed++ }
                    else CoroutineScope(androidx.compose.ui.platform.AndroidUiDispatcher.Main).launch { kotlinx.coroutines.delay(80); o.focusSoon() }
                }
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(520.dp).background(Color(0xFA1C1C1E), RoundedCornerShape(14.dp)).padding(28.dp)
                    .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                T(a.title, Type.title, maxLines = 3)
                T(a.detail, Type.body, maxLines = 4)
                Gap(h = 6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Cancel", onClick = { close() }, focusRequester = first)
                    a.choices.forEach { (label, run) -> PillButton(label, onClick = { close(); run() }) }
                }
            }
        }
        // The action panel that asked is closing and hands focus to its card: take it after that.
        LaunchedEffect(a) { kotlinx.coroutines.delay(120); first.focusSoon() }
    }
}
