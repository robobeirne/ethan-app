package app.aurora.touch

import app.aurora.touch.design.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.Season
import app.aurora.silo.PlayRequest
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.T
import app.aurora.touch.design.quiet
import app.aurora.touch.design.TitleArt
import app.aurora.touch.design.Type
import app.aurora.touch.design.choice
import app.aurora.touch.design.remainingText
import kotlinx.coroutines.launch

/** What a person changed on a card this session, so every row and grid shows it at once. */
object Changed {
    /** Titles taken out of Continue Watching, by card id. */
    val gone = mutableStateMapOf<String, Boolean>()
    /** Titles hidden with Not interested, by title id. */
    val hidden = mutableStateMapOf<String, Boolean>()
    /** Watched marks set by hand, by card id. */
    val played = mutableStateMapOf<String, Boolean>()
    /** Marks set on many episodes at once: under a series' id, or a season's, as [seasonKey] writes it. */
    private val whole = mutableStateMapOf<String, Boolean>()
    /** The season of every episode marked by hand, so a later mark on all of it wins. */
    private val within = HashMap<String, String>()

    private fun seasonKey(series: String, season: Int?) = "$series/$season"

    /** Differs whenever one of the marks changed: a key for what is worked out from them. */
    val mark: Int get() = ((gone.toMap().hashCode() * 31 + hidden.toMap().hashCode()) * 31 + played.toMap().hashCode()) * 31 + whole.toMap().hashCode()

    /** The mark set by hand on [item], or on the season or series it belongs to. Null when none was. */
    private fun byHand(item: Item): Boolean? = played[item.id] ?: item.seriesId?.takeIf { item.isEpisode }?.let { whole[seasonKey(it, item.seasonNumber)] ?: whole[it] }
    fun played(item: Item): Boolean = byHand(item) ?: item.played
    /** How far [item] was watched. Every mark, watched or not, clears the place. */
    fun progress(item: Item): Float? = if (byHand(item) != null) null else item.progress
    /** Episodes still to see. A mark on the whole series says more than the count that came with the card. */
    fun left(item: Item): Int? = if (byHand(item) != null) null else app.aurora.touch.design.episodesLeft(item)

    /** The rows' own view of [items]: what was taken out is out. */
    fun left(items: List<Item>, resume: Boolean): List<Item> =
        if (gone.isEmpty() && hidden.isEmpty() && played.isEmpty() && whole.isEmpty()) items
        else items.filter { !(resume && (gone[it.id] == true || byHand(it) == true)) && hidden[it.detailTarget] != true }

    /** Shows [items] as watched or not. The answer takes it back, to what stood on screen before. */
    internal fun mark(items: List<Item>, on: Boolean): () -> Unit {
        val was = items.map { it.id to played[it.id] }
        items.forEach { i -> played[i.id] = on; i.seriesId?.let { within[i.id] = seasonKey(it, i.seasonNumber) } }
        return { was.forEach { (id, b) -> if (b == null) played -= id else played[id] = b } }
    }

    /** The same for every episode of a series, or of one [season]: what was marked one by one in it gives way. */
    internal fun markAll(series: String, season: Int?, on: Boolean): () -> Unit {
        val key = if (season == null) series else seasonKey(series, season)
        fun under(k: String) = k == key || season == null && k.startsWith("$series/")
        val one = played.filter { (id, _) -> within[id]?.let(::under) == true }
        val all = whole.filter { (k, _) -> under(k) }
        val self = played[series]
        one.keys.forEach { played -= it }; all.keys.forEach { whole -= it }
        whole[key] = on
        // The card of the series itself: finished only when all of it is.
        if (season == null) played[series] = on
        return {
            whole -= key; whole.putAll(all); played.putAll(one)
            if (season == null) { if (self == null) played -= series else played[series] = self }
        }
    }

    /** What was watched since is right again on the server: nothing set by hand may stand over it. */
    fun watchedAnew() { gone.clear(); played.clear(); whole.clear(); within.clear() }
    fun clear() { hidden.clear(); watchedAnew() }
}

/** The kind of row a card stands in. Continue Watching adds Remove to the card's menu. */
val LocalResumeRow = compositionLocalOf { false }

/** One line of a menu. */
class Act(val label: String, val icon: ImageVector, val sub: String? = null, val danger: Boolean = false, val run: () -> Unit)

/** The menu of a card: held, or opened by its three dots. The app's root draws it over any page. */
object CardMenu {
    class Open(val item: Item, val resume: Boolean, val extra: List<Pair<String, () -> Unit>>, val lift: app.aurora.touch.design.Lift? = null, val own: List<Act>? = null, val head: (@Composable (beside: Boolean) -> Unit)? = null)

    var open by mutableStateOf<Open?>(null)
        private set

    /** True while the menu stands beside its card: the page under both is out of focus. */
    var aside by mutableStateOf(false)
        internal set

    fun open(item: Item, resume: Boolean = false, extra: List<Pair<String, () -> Unit>> = emptyList()) { open = Open(item, resume, extra, lift(item.id)) }
    private fun lift(id: String) = app.aurora.touch.design.Lift.of(id).also { l -> Touched.card = l?.rect()?.let { it.top to it.bottom } }
    /** The menu of one episode in its list: the same menu, with what can be done to an episode there. [head] tells what it is about. */
    fun episode(ep: Item, acts: List<Act>, head: @Composable (beside: Boolean) -> Unit) { open = Open(ep, false, emptyList(), lift(ep.id), acts, head) }
    fun close() { open = null }

    @Composable
    fun Host() {
        val o = open
        val ask = DownloadAsk.item
        if (o != null) { when {
            besideCard(o) -> MenuBeside(o, o.own ?: actsOf(o))
            o.own != null -> ActSheet(o.own, CardMenu::close) { o.head?.invoke(false) }
            else -> MenuSheet(o)
        } }
        if (ask != null) DownloadAsk.Sheet(ask)
    }
}

/** Said after Not interested, with the place it can be brought back from. */
internal const val HIDDEN_KEPT = "Not interested. History keeps it under that name"

/** The actions of a card, in the TV's order. */
@Composable
private fun actsOf(o: CardMenu.Open): List<Act> {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = Notice.scope
    val offline = rememberOffline()
    val item = o.item
    val target = item.detailTarget
    val listed = Listed.of(target, item.userState?.inWatchlist)
    val watched = Changed.played(item)
    fun play(req: PlayRequest) = env.start(item, req)
    return buildList {
        val left = remainingText(item)
        if (!item.isSeries || item.playContentId != null) {
            add(Act(if (Changed.progress(item) != null) "Resume" else "Play", Icons.play, left.takeIf { Changed.progress(item) != null }) { play(PlayRequest(item.playTarget)) })
            if (item.resumeSeconds > 0 && Changed.progress(item) != null) add(Act("Start again", Icons.restart) { play(PlayRequest(item.playTarget, startAt = 0.0)) })
        }
        add(Act(if (listed) "Remove from My List" else "Add to My List", if (listed) Icons.check else Icons.plus) { Doing.list(env, target, !listed) })
        if (o.resume) add(Act("Remove from Continue watching", Icons.minusCircle) {
            Changed.gone[item.id] = true
            Notice.undoable("Removed from Continue watching", undo = { Changed.gone -= item.id }, many = "removed") {
                // The row holds what was begun and what comes next; Silo keeps the two apart.
                runCatching { env.catalog.dismiss(if (item.resumeSeconds <= 0 && item.isEpisode) "next_up" else "continue_watching", item) }
                    .onFailure { Changed.gone -= item.id; Notice.show(NO_REACH) }
            }
        })
        if (!KidsMode.on) add(Act(if (watched) "Mark as unwatched" else "Mark as watched", if (watched) Icons.circle else Icons.checkCircle) {
            if (item.isSeries) Ask.put(seriesWatched(item, !watched) { Doing.watched(env, item, !watched) }) else Doing.watched(env, item, !watched)
        })
        if (offline?.usable == true && (if (item.isSeries) offline.capability?.season == true else offline.find(item.id) == null))
            add(Act("Download", Icons.download) { if (item.isSeries) DownloadAsk.many(env) { DownloadAsk.open(item) } else DownloadAsk.open(item) })
        o.extra.forEach { (label, run) -> add(Act(label, Icons.more, run = run)) }
        if (o.extra.isEmpty() && !KidsMode.on) add(Act("Not interested", Icons.block) {
            Changed.hidden[target] = true
            Notice.undoable(HIDDEN_KEPT, undo = { Changed.hidden -= target }, many = "hidden") {
                runCatching { env.catalog.setNotInterested(target, true); app.aurora.touch.library.Books.forget() }
                    .onFailure { Changed.hidden -= target; Notice.show(NO_REACH) }
            }
        })
        add(Act("Details", Icons.info) { o.lift?.let(app.aurora.touch.design.Lift::mark); nav.open(Page.Title(target, item.title)) })
    }
}

/** The question before every episode of a series changes. */
fun seriesWatched(item: Item, on: Boolean, yes: () -> Unit) = Ask.Question(
    if (on) "Mark all of ${item.title} as watched?" else "Mark all of ${item.title} as unwatched?",
    if (on) "Every episode gets a watched mark." else "Every episode loses its watched mark and resume point. Your watch history stays.",
    listOf(Ask.Choice(if (on) "Mark as watched" else "Mark as unwatched", act = yes)),
)

/** The changes more than one screen makes, with their words, their Undo and what happens when the server does not answer. */
object Doing {
    /** The calls about one title on My List: what the server holds, what is wanted now, and the last call sent. */
    private class Turn(var held: Boolean) { var want = !held; var last: kotlinx.coroutines.Job? = null }
    private val turns = HashMap<String, Turn>()

    fun list(env: TouchEnv, id: String, on: Boolean, said: (Boolean) -> Unit = {}) {
        fun put(want: Boolean, tell: Boolean) {
            Listed.now[id] = want; said(want)
            // One call at a time for a title: an Undo faster than the server waits for the call before it, or the two could land the wrong way round.
            val turn = turns.getOrPut(id) { Turn(!want) }
            turn.want = want
            val before = turn.last
            turn.last = Notice.scope.launch {
                before?.join()
                // Asked for something else since: that call is on its way, and this one has nothing to say.
                if (turn.want != want) return@launch
                runCatching { env.catalog.setWatchlist(id, want) }
                    .onSuccess { turn.held = want }
                    .onFailure { if (turn.want == want) { val was = turn.held; turn.want = was; Listed.now[id] = was; said(was); Notice.show("Couldn't change My List. Try again.") } }
            }.also { job -> job.invokeOnCompletion { if (turns[id]?.last === job) turns -= id } }
            if (tell) Notice.undoable(if (want) "Added to My List" else "Removed from My List", undo = { put(!want, false) }, many = if (want) "added" else "removed", commit = null)
        }
        put(on, true)
    }

    /**
     * Marks a film, an episode or a whole series. The server hears of it when Undo is over, for a
     * mark clears where each title was stopped and there is no taking that back: until then the
     * change stands on this device alone, and Undo leaves every mark and place as it was.
     */
    fun watched(env: TouchEnv, item: Item, on: Boolean) = mark(
        if (item.isSeries) Changed.markAll(item.id, null, on) else Changed.mark(listOf(item), on),
        if (on) "Marked as watched" else "Marked as unwatched", on,
    ) { env.catalog.setWatched(item.id, on); 0 }

    /** The same for the [episodes] of one season. */
    fun season(env: TouchEnv, series: Item, s: Season, on: Boolean) = mark(
        Changed.markAll(series.id, s.number, on), "${seasonName(s)} marked as ${if (on) "watched" else "unwatched"}", on,
    ) {
        val id = s.contentId
        if (id != null) { env.catalog.setWatched(id, on); 0 } else each(env, env.catalog.episodes(series.id, s.number).filter { it.played != on || it.resumeSeconds > 0 }, on)
    }

    /** The same for some episodes, one by one. */
    fun watched(env: TouchEnv, items: List<Item>, on: Boolean) = mark(
        Changed.mark(items, on), "${items.size} episode${if (items.size == 1) "" else "s"} marked as ${if (on) "watched" else "unwatched"}", on,
    ) { each(env, items, on) }

    /** The [episodes] of a season before the one in hand, with every season [earlier] than it. */
    fun before(env: TouchEnv, series: Item, earlier: List<Season>, episodes: List<Item>) {
        if (earlier.isEmpty()) return watched(env, episodes, true)
        val undo = earlier.map { Changed.markAll(series.id, it.number, true) } + Changed.mark(episodes, true)
        mark({ undo.asReversed().forEach { it() } }, "All before this marked as watched", true) {
            earlier.sumOf { s -> val id = s.contentId
                if (id == null) each(env, env.catalog.episodes(series.id, s.number).filter { !it.played || it.resumeSeconds > 0 }, true)
                else try { env.catalog.setWatched(id, true); 0 } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { maxOf(1, s.episodeCount) }
            } + each(env, episodes, true)
        }
    }

    private suspend fun each(env: TouchEnv, items: List<Item>, on: Boolean): Int = items.count { i ->
        try { env.catalog.setWatched(i.id, on); false } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { true }
    }

    /** [send] answers how many titles the server did not take. */
    private fun mark(back: () -> Unit, said: String, on: Boolean, send: suspend () -> Int) =
        Notice.undoable(said, undo = back, many = if (on) "marked as watched" else "marked as unwatched") {
            val missed = try { send() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { -1 }
            if (missed != 0) back()
            if (missed < 0) Notice.show(NO_REACH) else if (missed > 0) Notice.show("Couldn't change $missed of them. Try again.")
            // What is next, and how much is left, is for the server to say.
            Fresh.ask()
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuSheet(o: CardMenu.Open) {
    val env = LocalEnv.current
    val item = o.item
    val acts = actsOf(o)
    ActSheet(acts, CardMenu::close) {
        // The title's own picture on top, so there is no doubt which card this is.
        // On a phone on its side it is a strip: whole, it would fill the sheet and leave what there is to do below the edge.
        Box(Modifier.fillMaxWidth().then(if (windowHigh() < 480) Modifier.height(144.dp) else Modifier.aspectRatio(2.1f))) {
            val img = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl ?: item.stillUrl else item.backdropUrl ?: item.posterUrl
            Art(env.catalog.imageUrl(img), "", Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33000000), 0.35f to Color(0x26000000), 1f to G.surface)))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 8.dp)) {
                TitleArt(item, env.catalog::imageUrl, height = 56.dp, maxWidth = 220.dp)
                val line = if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title).joinToString("  ") else factsLine(item)
                if (line.isNotBlank()) T(line, Type.meta, Modifier.padding(top = 8.dp), maxLines = 1)
            }
        }
    }
}

/** A sheet of actions, each an icon and words. [head] stands on top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActSheet(acts: List<Act>, onClose: () -> Unit, head: @Composable () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    LowSheet(onClose, state, beside = true) {
        val leave = LocalLeave.current
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            head()
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
                acts.forEach { a ->
                    ActRow(a) {
                        haptic.choice()
                        // The sheet leaves first, so what follows is seen.
                        if (leave != null) leave { onClose(); a.run() } else scope.launch { state.hide() }.invokeOnCompletion { onClose(); a.run() }
                    }
                }
            }
        }
    }
}

/** A question before something that cannot be taken back, or that touches much at once. Cancel is always there. */
object Ask {
    class Choice(val label: String, val danger: Boolean = false, val act: () -> Unit)
    class Question(val title: String, val text: String?, val choices: List<Choice>, val no: String = "Cancel")

    var now by mutableStateOf<Question?>(null)
        private set

    fun put(q: Question) { now = q }
    fun drop() { now = null }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Host() {
        val q = now ?: return
        val haptic = LocalHapticFeedback.current
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        LowSheet({ now = null }, state, beside = true) {
            val back = LocalLeave.current
            fun leave(then: () -> Unit) { val gone = { if (now === q) now = null; then() }; if (back != null) back(gone) else scope.launch { state.hide() }.invokeOnCompletion { gone() } }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T(q.title, Type.lead)
                q.text?.let { T(it, Type.body) }
                Gap(h = 8.dp)
                q.choices.forEachIndexed { i, c -> WideButton(c.label, primary = i == 0 && !c.danger, danger = c.danger) { haptic.choice(); leave(c.act) } }
                WideButton(q.no) { leave {} }
            }
        }
    }
}

/** A button as wide as its place: white for the main one, red letters for one that deletes. */
@Composable
fun WideButton(text: String, icon: ImageVector? = null, primary: Boolean = false, danger: Boolean = false, modifier: Modifier = Modifier, on: Boolean = true, onClick: () -> Unit) {
    val fg = when { primary -> G.onMain; danger -> G.alert; else -> G.ink }
    Row(
        modifier.fillMaxWidth().graphicsLayer { alpha = if (on) 1f else 0.35f }.clickable(on, role = Role.Button, onClick = onClick).semantics { contentDescription = text }
            .then(if (primary) Modifier.clip(G.pill).background(G.main) else Modifier.quiet()).heightIn(min = 54.dp).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(24.dp), tint = fg); Gap(w = 8.dp) }
        T(text, Type.title, color = fg, weight = FontWeight.SemiBold, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** The line of small dots on a card that opens its menu without a hold. [mark] moves the dots within their target. */
@Composable
fun MoreDots(label: String, modifier: Modifier = Modifier, bare: Boolean = false, mark: Modifier = Modifier, onTap: () -> Unit) {
    // Half gone at the edge of the screen it is no target yet, and nobody is told of one: a scroll brings it whole.
    val whole = remember { androidx.compose.runtime.mutableStateOf(true) }
    // The mark is small, the target is not.
    // Not even an empty node stays: a screen reader on iPhone would stop on it and say nothing.
    val open by rememberUpdatedState(onTap)
    val spoken = if (whole.value) Modifier.clickable(role = Role.Button) { open() }.semantics { contentDescription = label } else Modifier.pointerInput(Unit) { detectTapGestures { open() } }
    Box(modifier.size(48.dp).onGloballyPositioned { c -> val seen = c.boundsInWindow(); whole.value = seen.isEmpty || seen.height >= c.size.height * 0.92f && seen.width >= c.size.width * 0.92f }) {
        Box(Modifier.fillMaxSize().then(spoken), contentAlignment = Alignment.Center) {
            if (bare) Icon(Icons.moreUp, null, mark.size(20.dp), tint = G.inkDim)
            else Box(Modifier.size(30.dp).clip(G.pill).background(Color(0x99101114)), contentAlignment = Alignment.Center) {
                Icon(Icons.moreUp, null, Modifier.size(18.dp), tint = Color.White)
            }
        }
    }
}

/** Another person, another place: no question, menu, line or mark of the last one stays. What was still waiting for Undo is carried out first. */
fun clearTheTable() {
    Notice.settle()
    Ask.drop(); CardMenu.close(); DownloadAsk.item = null; GrownUps.drop(); Proof.drop(); MakeRoom.drop(); noneLeaving()
    Changed.clear(); Listed.now.clear(); SearchMemo.clear(); Inbox.forget(); app.aurora.touch.Lounge.night = null
}
