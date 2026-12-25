package app.aurora.touch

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.T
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

    fun played(item: Item): Boolean = played[item.id] ?: item.played
    /** The rows' own view of [items]: what was taken out is out. */
    fun left(items: List<Item>, resume: Boolean): List<Item> =
        if (gone.isEmpty() && hidden.isEmpty() && played.isEmpty()) items
        else items.filter { !(resume && (gone[it.id] == true || played[it.id] == true)) && hidden[it.detailTarget] != true }

    fun clear() { gone.clear(); hidden.clear(); played.clear() }
}

/** The kind of row a card stands in. Continue Watching adds Remove to the card's menu. */
val LocalResumeRow = compositionLocalOf { false }

/** One line of a menu. */
class Act(val label: String, val icon: ImageVector, val sub: String? = null, val danger: Boolean = false, val run: () -> Unit)

/** The menu of a card: held, or opened by its three dots. The app's root draws it over any page. */
object CardMenu {
    class Open(val item: Item, val resume: Boolean, val extra: List<Pair<String, () -> Unit>>)

    var open by mutableStateOf<Open?>(null)
        private set

    fun open(item: Item, resume: Boolean = false, extra: List<Pair<String, () -> Unit>> = emptyList()) { open = Open(item, resume, extra) }
    fun close() { open = null }

    @Composable
    fun Host() {
        val o = open
        val ask = DownloadAsk.item
        if (o != null) MenuSheet(o)
        if (ask != null) DownloadAsk.Sheet(ask)
    }
}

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
            add(Act(if (item.progress != null) "Resume" else "Play", Icons.Filled.PlayArrow, left) { play(PlayRequest(item.playTarget)) })
            if (item.resumeSeconds > 0) add(Act("Start again", Icons.Filled.Replay) { play(PlayRequest(item.playTarget, startAt = 0.0)) })
        }
        add(Act(if (listed) "Remove from My List" else "Add to My List", if (listed) Icons.Filled.Check else Icons.Filled.Add) { Doing.list(env, target, !listed) })
        if (o.resume) add(Act("Remove from Continue Watching", Icons.Outlined.RemoveCircleOutline) {
            Changed.gone[item.id] = true
            Notice.undoable("Removed from Continue Watching", undo = { Changed.gone -= item.id }) {
                // The row holds what was begun and what comes next; Silo keeps the two apart.
                runCatching { env.catalog.dismiss(if (item.resumeSeconds <= 0 && item.isEpisode) "next_up" else "continue_watching", item) }
                    .onFailure { Changed.gone -= item.id; Notice.show(NO_REACH) }
            }
        })
        if (!KidsMode.on) add(Act(if (watched) "Mark as unwatched" else "Mark as watched", if (watched) Icons.Outlined.RadioButtonUnchecked else Icons.Outlined.CheckCircle) {
            if (item.isSeries) Ask.put(seriesWatched(item, !watched) { Doing.watched(env, item, !watched) }) else Doing.watched(env, item, !watched)
        })
        if (offline?.usable == true && !item.isSeries && offline.find(item.id) == null)
            add(Act("Download", Icons.Outlined.FileDownload) { DownloadAsk.item = item })
        o.extra.forEach { (label, run) -> add(Act(label, Icons.Outlined.MoreHoriz, run = run)) }
        if (o.extra.isEmpty() && !KidsMode.on) add(Act("Not interested", Icons.Outlined.Block) {
            Changed.hidden[target] = true
            Notice.undoable("Hidden from your recommendations", undo = { Changed.hidden -= target }) {
                runCatching { env.catalog.setNotInterested(target, true); app.aurora.touch.library.Books.forget() }
                    .onFailure { Changed.hidden -= target; Notice.show(NO_REACH) }
            }
        })
        add(Act("Details", Icons.Outlined.Info) { nav.open(Page.Title(target, item.title)) })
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
    fun list(env: TouchEnv, id: String, on: Boolean, said: (Boolean) -> Unit = {}) {
        fun put(want: Boolean, tell: Boolean) {
            Listed.now[id] = want; said(want)
            Notice.scope.launch {
                runCatching { env.catalog.setWatchlist(id, want) }
                    .onFailure { Listed.now[id] = !want; said(!want); Notice.show("Couldn't change My List. Try again.") }
            }
            if (tell) Notice.undoable(if (want) "Added to My List" else "Removed from My List", undo = { put(!want, false) }, commit = null)
        }
        put(on, true)
    }

    fun watched(env: TouchEnv, item: Item, on: Boolean, said: (Boolean) -> Unit = {}) {
        fun put(want: Boolean, tell: Boolean) {
            Changed.played[item.id] = want; said(want)
            Notice.scope.launch {
                runCatching { env.catalog.setWatched(item.id, want) }
                    .onFailure { Changed.played[item.id] = !want; said(!want); Notice.show(NO_REACH) }
            }
            if (tell) Notice.undoable(if (want) "Marked as watched" else "Marked as unwatched", undo = { put(!want, false) }, commit = null)
        }
        put(on, true)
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
        Box(Modifier.fillMaxWidth().aspectRatio(2.1f)) {
            val img = if (item.isEpisode) item.seriesBackdropUrl ?: item.backdropUrl ?: item.stillUrl else item.backdropUrl ?: item.posterUrl
            Art(env.catalog.imageUrl(img), "", Modifier.fillMaxSize(), alignment = Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33000000), 0.35f to Color(0x26000000), 1f to G.surface)))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 6.dp)) {
                TitleArt(item, env.catalog::imageUrl, height = 56.dp, maxWidth = 220.dp)
                val line = if (item.isEpisode) listOfNotNull(item.episodeLabel, item.title).joinToString("  ") else factsLine(item)
                if (line.isNotBlank()) T(line, Type.meta, Modifier.padding(top = 6.dp), maxLines = 1)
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
    ModalBottomSheet(onDismissRequest = onClose, sheetState = state, containerColor = G.surface, dragHandle = null, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Box {
                head()
                Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x99FFFFFF)))
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp).windowInsetsPadding(WindowInsets.navigationBars)) {
                acts.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) {
                            haptic.choice()
                            // The sheet leaves first, so what follows is seen.
                            scope.launch { state.hide() }.invokeOnCompletion { onClose(); a.run() }
                        }.semantics { contentDescription = listOfNotNull(a.label, a.sub).joinToString(", ") }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(a.icon, null, Modifier.size(24.dp), tint = if (a.danger) G.alert else G.ink)
                        Gap(w = 18.dp)
                        T(a.label, Type.title, Modifier.weight(1f), color = if (a.danger) G.alert else G.ink, weight = FontWeight.Medium, maxLines = 2)
                        a.sub?.let { T(it, Type.meta, Modifier.padding(start = 12.dp), color = G.muted, maxLines = 1) }
                    }
                }
            }
        }
    }
}

/** A question before something that cannot be taken back, or that touches much at once. Cancel is always there. */
object Ask {
    class Choice(val label: String, val danger: Boolean = false, val act: () -> Unit)
    class Question(val title: String, val text: String?, val choices: List<Choice>)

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
        fun leave(then: () -> Unit) { scope.launch { state.hide() }.invokeOnCompletion { if (now === q) now = null; then() } }
        ModalBottomSheet(onDismissRequest = { now = null }, sheetState = state, containerColor = G.surface, dragHandle = null, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T(q.title, Type.lead)
                q.text?.let { T(it, Type.body) }
                Gap(h = 8.dp)
                q.choices.forEachIndexed { i, c -> WideButton(c.label, primary = i == 0 && !c.danger, danger = c.danger) { haptic.choice(); leave(c.act) } }
                WideButton("Cancel") { leave {} }
            }
        }
    }
}

/** A button as wide as its place: white for the main one, red letters for one that deletes. */
@Composable
fun WideButton(text: String, icon: ImageVector? = null, primary: Boolean = false, danger: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fg = when { primary -> Color.Black; danger -> G.alert; else -> G.ink }
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = text }
            .clip(RoundedCornerShape(27.dp)).background(if (primary) G.ink else Color(0x1FF5F5F2)).heightIn(min = 54.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(24.dp), tint = fg); Gap(w = 10.dp) }
        T(text, Type.title, color = fg, weight = FontWeight.SemiBold, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** The line of small dots on a card that opens its menu without a hold. */
@Composable
fun MoreDots(label: String, modifier: Modifier = Modifier, onTap: () -> Unit) {
    // The mark is small, the target is not.
    Box(modifier.size(48.dp).clickable(role = Role.Button, onClick = onTap).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x99101114)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MoreVert, null, Modifier.size(18.dp), tint = Color.White)
        }
    }
}

/** Another person, another place: no question, menu, line or mark of the last one stays. What was still waiting for Undo is carried out first. */
fun clearTheTable() {
    Notice.settle()
    Ask.drop(); CardMenu.close(); DownloadAsk.item = null; GrownUps.asking = false
    Changed.clear(); Listed.now.clear()
}
