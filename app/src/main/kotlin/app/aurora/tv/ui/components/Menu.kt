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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.aurora.silo.Catalog
import app.aurora.silo.HomeSection
import app.aurora.silo.WatchState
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

class MenuAction(
    val label: String, val icon: ImageVector?,
    /** Starts a new group: a little air stands above it. */
    val apart: Boolean = false,
    val run: () -> Unit,
)

/** My List, changed from any page: the same words, and the same way back, wherever it is pressed. */
object MyList {
    fun set(catalog: Catalog, scope: CoroutineScope, id: String, on: Boolean, title: String? = null, then: () -> Unit = {}) {
        scope.launch {
            val was = Listed.now[id] ?: !on
            Listed.now[id] = on
            runCatching { catalog.setWatchlist(id, on) }.onSuccess {
                if (on) Toast.show("Added to My List") else Undo.after("Removed from My List", title) {
                    scope.launch {
                        runCatching { catalog.setWatchlist(id, true) }.onSuccess { Listed.now[id] = true; Toast.show("Back on My List"); then() }
                            .onFailure { Toast.show("Couldn\u2019t reach Silo. It is still off My List.") }
                    }
                }
            }.onFailure { Listed.now[id] = was; Toast.show("Couldn\u2019t reach Silo. My List has not changed.") }
            then()
        }
    }
}

/** The name at the head of a title's menu: a series for its episode. */
internal val Item.menuName: String get() = if (isEpisode) seriesTitle ?: title else title

/** The title's facts in the panel's own ink: the line over a hero is lit for dark art, and vanishes on paper. */
@Composable
private fun MenuFacts(item: Item, modifier: Modifier) {
    val graph = app.aurora.tv.LocalGraph.current
    val year = (item.year ?: item.releaseDate?.take(4)?.toIntOrNull() ?: item.firstAirDate?.take(4)?.toIntOrNull())?.toString()
    val length = item.seasonCount?.takeIf { item.isSeries }?.let { if (it == 1) "1 season" else "$it seasons" } ?: runtimeText(item.totalSeconds).takeIf { it.isNotEmpty() }
    val facts = if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title) else listOfNotNull(year, length, item.contentRating, qualityBadge(item)?.takeIf { it == "4K" })
    val best = item.allRatings.firstOrNull { it.source == "imdb" }?.takeIf { !item.isEpisode && !graph.kids && graph.settings.showScores }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        facts.forEach { T(it, Type.meta, color = G.inkDim, maxLines = 1) }
        best?.let { T("${it.display.ifBlank { it.score.toInt().toString() }} IMDb", Type.meta, color = G.inkDim, maxLines = 1) }
    }
}

/**
 * A side panel of actions for one title, opened by holding OK or pressing
 * Menu. Back or any action closes it. Every list in the app offers the same
 * actions, so a title can always be tidied away from where it is.
 */
@Composable
fun ActionPanel(item: Item?, actions: List<MenuAction>, onClose: () -> Unit) = Side.Panel {
    var tall by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Side.Ground(item != null, 372.dp) { with(density) { tall.toDp() } - G.safeTop }
    AnimatedVisibility(
        item != null, Modifier.fillMaxSize(),
        enter = sideIn(),
        exit = sideOut(),
    ) {
        val it = item ?: return@AnimatedVisibility
        val first = remember { FocusRequester() }
        // The last change made can still be taken back: first in the menu while it is news, second once OK should play again.
        val name = it.menuName
        val leads = remember { Undo.leads(name) }
        val undo = remember { Undo.line(name) }?.let { MenuAction(it, Icons.restart, apart = false) { Undo.take() } }
        val lines = if (leads) listOfNotNull(undo) + actions else actions.take(1) + listOfNotNull(undo) + actions.drop(1)
        // The card that opened this panel: a question one of its actions asks returns focus there.
        val opener = remember { FocusTrail.last }
        androidx.compose.runtime.DisposableEffect(Unit) { FocusTrail.origin = opener; onDispose { if (FocusTrail.origin === opener) FocusTrail.origin = null } }
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(
                Modifier.fillMaxHeight().width(372.dp)
                    .modal().semantics { paneTitle = "Actions for ${it.title}" }
                    // Long menus scroll: the last line is as reachable as the first.
                    .verticalScroll(rememberScrollState())
                    .wrapContentHeight(Alignment.Top).onSizeChanged { tall = it.height }
                    .padding(horizontal = 24.dp, vertical = G.safeTop),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // In plain type: the page behind may be showing the title's own lettering.
                T(name, Type.title, Modifier.padding(start = 16.dp).semantics { heading() }, maxLines = 2)
                Gap(h = 4.dp)
                MenuFacts(it, Modifier.padding(start = 16.dp))
                Gap(h = 8.dp)
                lines.forEachIndexed { i, a ->
                    if (a.apart || leads && undo != null && i == 1) Gap(h = 8.dp)
                    Focusable({ a.run(); onClose() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false,
                        focusRequester = if (i == 0) first else null) { f ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 38.dp).background(turning(if (f) G.focus else Color.Transparent).value).padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { a.icon?.let { ic -> Icon(ic, 18.dp, if (f) G.onFocus else G.inkDim) } }
                            Gap(w = 12.dp)
                            T(a.label, Type.label, color = if (f) G.onFocus else G.ink, maxLines = 2)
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
 * In Kids mode, where the library itself is the child's, a card plays, starts
 * over, is kept on My List and opens its page: what tidies a grown-up's books stays away.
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
    /** Puts back a card [hide] took away, when the viewer undoes it. */
    unhide: (String) -> Unit = {},
): List<MenuAction> = buildList {
    // Every server action says how it went: a silent failure looks like a broken remote.
    fun send(done: String, block: suspend () -> Unit) = scope.launch {
        runCatching { block() }.onSuccess { Toast.show(done) }.onFailure { Toast.show("Couldn’t reach Silo. Try again.") }
        refresh()
    }
    val child = catalog is app.aurora.silo.discover.KidsCatalog
    val resumable = item.progress != null
    val ep = item.episodeLabel?.let { " $it" } ?: ""
    add(MenuAction((if (resumable) "Resume" else "Play") + ep, Icons.play) { nav.go(Route.Player(PlayRequest(item.playTarget))) })
    // What people open this menu for stands next: taking a title out of a row it is done with, or keeping one.
    if (!child && row != null && (row.isResumeRow || row.isNextUpRow)) {
        // A merged row holds both kinds: a card with no progress came from Next Up.
        val nextUp = row.isNextUpRow || (row.id == MERGED_ROW && item.resumeSeconds <= 0.0)
        val surface = if (nextUp) "next_up" else "continue_watching"
        add(MenuAction(if (nextUp) "Remove from Next Up" else "Remove from Continue Watching", Icons.close) {
            val key = "${row.id}|${item.id}"
            hide(key)
            Undo.later(if (nextUp) "Removed from Next Up" else "Removed from Continue Watching", item.menuName, back = { unhide(key) }, done = refresh) { catalog.dismiss(surface, item) }
        })
    }
    val inList = Listed.of(item.detailTarget, item.userState?.inWatchlist)
    val listed = MenuAction(if (inList) "Remove from My List" else "Add to My List", if (inList) Icons.check else Icons.plus) { MyList.set(catalog, scope, item.detailTarget, !inList, item.menuName, refresh) }
    val watched = item.played
    val seen = MenuAction(if (watched) "Mark as unwatched" else "Mark as watched", Icons.eye) {
        val mark = { mark(scope, catalog, !watched, if (watched) "Marked as unwatched" else "Marked as watched", { WatchState.of(catalog, item) }, { catalog.setWatched(item.id, !watched) }, about = item.menuName) { refresh() } }
        // A whole series changes many episodes in one press: ask first.
        if (item.isSeries) Confirm.ask(seriesMarkTitle(item.title, !watched), seriesMarkDetail(!watched), seriesMarkYes(!watched) to mark) else mark()
    }
    // The two marks people set by hand, side by side. An episode is ticked off more often than its series is listed.
    if (child) add(listed) else if (item.isEpisode) { add(seen); add(listed) } else { add(listed); add(seen) }
    // On the title's own page there is nowhere to go.
    if ((nav.current as? Route.Details)?.id != item.detailTarget) add(MenuAction(if (item.isEpisode) "Episodes and info" else "More info", Icons.info, apart = true) { nav.go(Route.Details(item.detailTarget)) })
    if (resumable) add(MenuAction("Start from the beginning", Icons.toStart) { nav.go(Route.Player(PlayRequest(item.playTarget, startAt = 0.0))) })
    if (child) return@buildList
    // No resume point, no watched mark, nothing in the history: for a peek at someone else's series, or a present to check.
    add(MenuAction("Play without saving to history", Icons.incognito) { nav.go(Route.Player(PlayRequest(item.playTarget, incognito = true))) })
    if (resumable && !item.isSeries && canClearProgress) add(MenuAction("Clear progress", Icons.backspace, apart = true) {
        // Keeps watched state and history: only the resume point goes, and the card leaves Continue Watching.
        val key = row?.takeIf { it.isResumeRow }?.let { "${it.id}|${item.id}" }
        key?.let(hide)
        Undo.later("Progress cleared", item.menuName, back = { key?.let(unhide) }, done = refresh) { catalog.clearProgress(item.id) }
    })
    if (!item.isEpisode) add(MenuAction("Not interested", Icons.eyeOff, apart = !(resumable && !item.isSeries && canClearProgress)) {
        val key = "*|${item.detailTarget}"
        hide(key)
        Undo.later(NOT_INTERESTED, item.menuName, back = { unhide(key) }, done = refresh) { catalog.setNotInterested(item.detailTarget, true); app.aurora.tv.AuroraApp.forgetTaste() }
    })
}

/** Said after a press on Not interested, on every page: what it did and where to undo it one day. */
internal const val NOT_INTERESTED = "Not interested. My List keeps it under that name"

/** Options left in sight above the chosen one when a panel opens. */
private const val ABOVE_CHOSEN = 4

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
    /** A sign before an option's name, by value: a list of things to do has them, as a card's own menu does. */
    icons: Map<String, androidx.compose.ui.graphics.vector.ImageVector> = emptyMap(),
    onClose: () -> Unit,
) = Side.Panel {
    // Kept while the panel leaves: its ground goes with it, not before it.
    val rows = remember { intArrayOf(0) }.also { if (title != null) it[0] = options.size }[0]
    Side.Ground(title != null, 372.dp) { G.safeTop + 48.dp + (if (notes.isEmpty()) 42.dp else 58.dp) * rows }
    AnimatedVisibility(
        title != null, Modifier.fillMaxSize(),
        enter = sideIn(),
        exit = sideOut(),
    ) {
        val sel = remember { FocusRequester() }
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxHeight().width(372.dp).semantics { paneTitle = title.orEmpty() }.padding(top = G.safeTop, start = 24.dp, end = 24.dp)) {
                T(title.orEmpty(), Type.title, Modifier.padding(start = 16.dp).semantics { heading() }, maxLines = 2)
                Gap(h = 12.dp)
                androidx.compose.foundation.lazy.LazyColumn(Modifier.modal(), state = list, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 80.dp)) {
                    items(options.size) { i ->
                        val (value, label) = options[i]
                        val isSel = value == selected || (selected == null && i == 0)
                        val ticked = if (checked != null) value in checked else isSel && ticks
                        Focusable({ onPick(value); if (checked == null) onClose() },
                            // The tick is a picture: said aloud, with where this one stands among the others.
                            Modifier.fillMaxWidth().semantics { if (checked == null && ticks) this.selected = ticked; stateDescription = if (ticked && checked == null) "Chosen, ${i + 1} of ${options.size}" else "${i + 1} of ${options.size}" }, shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false,
                            focusRequester = if (isSel) sel else null, label = if (checked != null) "$label, ${if (ticked) "in" else "not in"}" else null) { f ->
                            val note = notes[value]
                            Row(Modifier.fillMaxWidth().height(if (note == null) 38.dp else 54.dp).background(turning(if (f) G.focus else Color.Transparent).value).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (icons.isNotEmpty()) { Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { icons[value]?.let { Icon(it, 18.dp, if (f) G.onFocus else G.inkDim) } }; Gap(w = 12.dp) }
                                Column(Modifier.weight(1f)) {
                                    T(label, Type.label, color = if (f) G.onFocus else if (isSel || ticked || !ticks) G.ink else G.inkDim, maxLines = 1)
                                    if (note != null) T(note, Type.meta, color = if (f) G.onFocusDim else G.inkDim, maxLines = 1)
                                }
                                if (ticked) Icon(Icons.check, 16.dp, if (f) G.onFocus else G.accent)
                            }
                        }
                    }
                }
            }
        }
        LaunchedEffect(title) {
            // The chosen one may lie far down a long list, where nothing is drawn yet: bring it into view, then give it the focus.
            val at = options.indexOfFirst { it.first == selected }
            if (at >= 0) list.scrollToItem((at - ABOVE_CHOSEN).coerceAtLeast(0))
            sel.focusSoon()
        }
    }
}


fun seriesMarkTitle(title: String, watched: Boolean) = "Mark all of $title as ${if (watched) "watched" else "unwatched"}?"
fun seriesMarkDetail(watched: Boolean) =
    if (watched) "Every episode in every season is marked watched." else "Every episode goes back to unwatched and its resume point is cleared. Your watch history stays."
fun seriesMarkYes(watched: Boolean) = if (watched) "Mark every episode watched" else "Mark every episode unwatched"

/** One question, asked before a press changes a lot at once. */
class Ask(val title: String, val detail: String, val choices: List<Pair<String, () -> Unit>>, val returnTo: FocusRequester?, val stay: String = "Cancel")

/**
 * Asks before a whole series or season is marked. Cancel has focus first, so a second
 * press of OK by accident changes nothing. Back cancels too.
 */
object Confirm {
    var current by androidx.compose.runtime.mutableStateOf<Ask?>(null)
        private set

    /** [stay] names the button which changes nothing, and which has the focus. */
    fun ask(title: String, detail: String, vararg choices: Pair<String, () -> Unit>, stay: String = "Cancel") {
        current = Ask(title, detail, choices.toList(), FocusTrail.origin ?: FocusTrail.last, stay)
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
        // The question rises into place, as everything a press calls up does.
        val rise = remember(a) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(a) { rise.animateTo(1f, app.aurora.tv.ui.theme.Motion.soft()) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.graphicsLayer { alpha = rise.value.coerceIn(0f, 1f); val z = 0.94f + 0.06f * rise.value; scaleX = z; scaleY = z }
                    .width(520.dp).semantics { paneTitle = a.title }.background(G.panel, RoundedCornerShape(G.rPanel)).padding(32.dp)
                    .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                T(a.title, Type.title, maxLines = 3)
                T(a.detail, Type.body, maxLines = 4)
                Gap(h = 8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(a.stay, onClick = { close() }, focusRequester = first)
                    a.choices.forEach { (label, run) -> PillButton(label, onClick = { close(); run() }) }
                }
            }
        }
        // The action panel that asked is closing and hands focus to its card: take it after that.
        LaunchedEffect(a) { kotlinx.coroutines.delay(120); first.focusSoon() }
    }
}
