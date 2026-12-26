package app.aurora.tv.ui.screens

import app.aurora.silo.Profile
import app.aurora.silo.look.whose
import app.aurora.tv.ui.components.CardRow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Mend
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.glow
import app.aurora.tv.ui.theme.haloOf
import app.aurora.tv.ui.theme.rememberCut
import app.aurora.tv.ui.theme.sway
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Kids mode's own look: a night-sky ground, a sunny focus ring and round, friendly type. */
object KidsLook {
    val sun get() = G.focus
    val onSun get() = G.onFocus
    val head get() = Type.headline
    val row get() = Type.title
    val name get() = Type.label
    /** One colour per row, in turn, for the dot beside its name. */
    val dots get() = app.aurora.tv.ui.theme.Look.now.marks.ifEmpty { listOf(G.accent) }
}

/** One row of the Kids Home. [wide] rows hold landscape cards: what the child was watching. */
data class KidsRow(val id: String, val title: String, val items: List<Item>, val wide: Boolean = false)

/**
 * The rows of the Kids Home, asked of the server now. "Carry on watching" comes from Home's
 * own resume rows; the rest are [Kids.homeRows]. Every title has been through Kids mode's check,
 * because the catalog itself is the Kids one. A title shows in one row only, and a row needs
 * three titles to appear. A server that answers none of it is an error, never an empty Home:
 * the page then keeps what it had, or says it can't be reached.
 */
suspend fun kidsRows(graph: Graph): List<KidsRow> = coroutineScope {
    val catalog = graph.catalog
    val resume = async {
        runCatching { mergeResumeRows(catalog.home()).firstOrNull { it.isResumeRow }?.items.orEmpty() }
    }
    val asked = Kids.homeRows(Kids.level(graph.settings.kidsLevel)).map { r -> async { r to runCatching { catalog.query(r.query).items } } }
    val seen = HashSet<String>()
    val out = ArrayList<KidsRow>()
    val watching = resume.await()
    val answers = asked.awaitAll()
    if (watching.isFailure && answers.all { it.second.isFailure }) throw watching.exceptionOrNull()!!
    watching.getOrDefault(emptyList()).takeIf { it.isNotEmpty() }?.let { out += KidsRow("resume", "Carry on watching", it.take(12), wide = true) }
    for ((row, got) in answers) {
        val fresh = got.getOrDefault(emptyList()).filter { seen.add(it.id) }.take(18)
        if (fresh.size >= 3) out += KidsRow(row.id, row.title, fresh)
    }
    out
}

/**
 * Home in Kids mode. Rows of big posters on a night sky, each title already checked against
 * the child's age band: nothing scary reaches this page. OK opens a title's page. The side bar
 * holds Search, Films, Series and My List, and "Grown-ups" behind a sum.
 */
@Composable
fun KidsHome() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val key = Triple(graph.store.profile?.id, graph.demo, graph.settings.kidsLevel)
    androidx.compose.runtime.DisposableEffect(key) { onDispose { RowsMemo.seen("kids:$key") } }
    val loader = rememberLoader("kids-home" to key, initial = RowsMemo.get<List<KidsRow>>("kids:$key") ?: RowsMemo.last("kids:$key")) { kidsRows(graph).also { RowsMemo.put("kids:$key", it) } }
    LaunchedEffect(graph.homeTick) { if (graph.homeTick > 0) loader.retry() }
    // The page wears the child's place from its first frame, however Kids mode came on.
    androidx.compose.runtime.SideEffect { if (graph.kids && app.aurora.tv.ui.theme.Look.now.spec !in app.aurora.silo.look.Looks.children) graph.dress() }
    // Settings opened by a grown-up close again once the child is back on Home.
    LaunchedEffect(Unit) { graph.grownUp = false }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val list = rememberLazyListState()
    // Before the page moves, the picture of the place is what it shows. Among the rows it steps back.
    val atTop by remember { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 8 } }
    LaunchedEffect(atTop) { app.aurora.tv.ui.theme.Room.large = atTop }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { app.aurora.tv.ui.theme.Room.large = false } }
    // Hold OK, or Menu, on any card. What a menu takes away leaves the row at once.
    var menu by remember { mutableStateOf<Pair<KidsRow, Item>?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(40.dp) }
            is Load.Failed -> Centered {
                KidsTrouble(l.error, loader::retry)
            }
            is Load.Ready -> {
                val rows = remember(l.value, hidden) { l.value.map { r -> r.copy(items = r.items.filter { "${r.id}|${it.id}" !in hidden && "*|${it.detailTarget}" !in hidden }) }.filter { it.items.isNotEmpty() } }
                if (rows.isEmpty()) Centered {
                    Column(Modifier.width(520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        T("Nothing here yet", KidsLook.head)
                        Gap(h = 8.dp)
                        T("Kids mode shows films and series rated for ${Kids.level(graph.settings.kidsLevel).label.lowercase()}. A grown-up can change the age band under Grown-ups in the side bar.", Type.body, color = G.inkDim)
                    }
                } else app.aurora.tv.ui.components.RowPages(
                    // The first row keeps the greeting over it. Every other row comes up whole, its heading at the top.
                    head = { if (last == null || last?.startsWith("${rows.first().id}|") == true) 464.dp else 60.dp },
                ) { inRow -> LazyColumn(state = list, modifier = Modifier.fillMaxSize().topFade { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }, contentPadding = PaddingValues(top = G.safeTop + 2.dp, bottom = 192.dp)) {
                    item(key = "head") { KidsHeader(graph.store.profile?.name, rows.first().wide) }
                    rows.forEachIndexed { ri, row ->
                        item(key = "row:${row.id}") {
                            Column(Modifier.padding(bottom = 16.dp)) {
                                Row(Modifier.padding(start = G.contentX, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(KidsLook.dots[ri % KidsLook.dots.size]))
                                    Gap(w = 12.dp)
                                    T(row.title, KidsLook.row, maxLines = 1)
                                }
                                inRow { CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    itemsIndexed(row.items, key = { _, it -> it.id }) { i, item ->
                                        val k = "${row.id}|${item.id}"
                                        val fr = remember { FocusRequester() }
                                        KidsCard(item, row.wide, app.aurora.tv.ui.components.ICING[i % 2], if (ri == 0 && i == 0) Modifier.focusRequester(first).focusRequester(fr) else Modifier.focusRequester(fr), onFocus = { if (it) last = k }, onMenu = { menu = row to item }) {
                                            // What was being watched carries on at once; anything else opens its page, where a series shows its episodes.
                                            openItem(nav, item, row.wide)
                                        }
                                        if (k == last) LaunchedEffect(Unit) { delay(60); fr.focusSoon() }
                                    }
                                } }
                            }
                        }
                    }
                } }
                LaunchedEffect(rows.isEmpty()) { if (last == null && rows.isNotEmpty()) first.focusSoon() }
            }
        }
        app.aurora.tv.ui.components.ActionPanel(menu?.second, menu?.let { (row, item) ->
            app.aurora.tv.ui.components.cardActions(item, if (row.wide) HomeSection(app.aurora.tv.ui.components.MERGED_ROW, row.title, "continue_watching") else null, graph.catalog, nav, scope,
                hide = { hidden = hidden + it.replaceBefore('|', if (it.startsWith("*")) "*" else row.id) }, refresh = loader::retry, canClearProgress = true,
                unhide = { hidden = hidden - it.replaceBefore('|', if (it.startsWith("*")) "*" else row.id) })
        }.orEmpty()) { menu = null }
    }
}

/** The greeting. Under it the look's picture keeps the room its moon, its whale or its stage needs to be seen before the first card. */
@Composable
private fun KidsHeader(name: String?, still: Boolean) {
    val nav = LocalNav.current
    // A row of stills with their names under them is the higher one: it comes up, so the posters of the next row look in at the foot.
    Row(Modifier.fillMaxWidth().padding(start = G.contentX, end = G.safeX, bottom = if (still) 96.dp else 144.dp), verticalAlignment = Alignment.CenterVertically) {
        // The face itself stands in the side bar, right beside this line.
        T(name?.let { "Hi, $it!" } ?: "Hi!", KidsLook.head, maxLines = 1)
        Gap(w = 24.dp)
        PillButton(LocalGraph.current.kidsPlace.name, Icons.sparkle, onClick = { nav.go(Route.Looks(kids = true)) }, label = "Change the place. Now: " + LocalGraph.current.kidsPlace.name)
        Gap(w = 12.dp)
        PillButton("My picture", Icons.person, onClick = { nav.go(Route.Faces) }, label = "Change my picture")
    }
}

/** A big card cut to the shape of the place it hangs in. In focus it wears a sunny border and moves the way its place moves. */
@Composable
private fun KidsCard(item: Item, wide: Boolean, dough: Color, modifier: Modifier, onFocus: (Boolean) -> Unit, onMenu: () -> Unit, onClick: () -> Unit) {
    // Six posters or three stills stand whole on a page. Of the next one only its edge shows, never half a name.
    val w = if (wide) 272.dp else 128.dp
    val h = if (wide) 153.dp else 192.dp
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val under = if (item.isEpisode) item.episodeLabel else null
    var focused by remember { mutableStateOf(false) }
    val shape = rememberCut()
    // A biscuit holds its picture inside its rim: the scallops stay whole at rest, and no word meets one.
    val place = app.aurora.tv.ui.theme.Look.now
    val tray = place.spec.cut == app.aurora.silo.look.Cut.Scallop
    val rim = if (tray) app.aurora.tv.ui.components.RIM else 0.dp
    val inside = RoundedCornerShape(if (tray) G.rSmall else 0.dp)
    Column(Modifier.width(w)) {
        Box(Modifier.sway(focused)) {
            // The place's own light falls round the card, outside its border.
            if (focused) Box(Modifier.matchParentSize().glow(shape, G.haloOf(KidsLook.sun)))
            // A tray's ring stands outside its scallops alone: drawn first, twice as wide, with the tray laid over its inner half.
            if (focused && tray) Box(Modifier.matchParentSize().graphicsLayer { scaleX = 1.07f; scaleY = 1.07f }.drawBehind {
                drawOutline(shape.createOutline(size, layoutDirection, this), Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
            })
            if (focused && place.scene == app.aurora.silo.look.Scene.Sea) Bubbles(item.id)
            Focusable(onClick, modifier.size(w, h), shape = shape, scale = 1.07f, ring = false, onLongClick = onMenu, onPlay = app.aurora.tv.ui.components.playKey(item),
                onFocus = { focused = it; onFocus(it) }, label = name + (under?.let { ", $it" } ?: "") + if (item.isSeries) ", series" else "") { f ->
                val art = if (wide) (item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl else item.posterUrl ?: item.seriesPosterUrl
                if (rim > 0.dp) Box(Modifier.fillMaxSize().background(if (f) KidsLook.sun else dough))
                Art(art, Modifier.fillMaxSize().padding(rim).clip(inside), placeholder = G.surface)
                if (art == null) T(name, KidsLook.name, Modifier.align(Alignment.Center).padding(12.dp), maxLines = 4)
                if (wide) {
                    Box(Modifier.fillMaxSize().padding(rim).clip(inside).background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to G.artShade.copy(alpha = 0.7f))))
                    if (f) Box(Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(KidsLook.sun), contentAlignment = Alignment.Center) { Icon(Icons.play, 22.dp, KidsLook.onSun) }
                    // Clear of the corners, whatever the card's cut.
                    item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 12.dp).fillMaxWidth().height(5.dp)) }
                }
                // The edge is drawn at rest too, thin: the shape reads before the hand is on it.
                if (!tray || !f) Box(Modifier.fillMaxSize().border(if (f) 4.dp else 1.5.dp, if (f) KidsLook.sun else G.ink.copy(alpha = if (rim > 0.dp) 0.12f else 0.3f), shape))
            }
        }
        // A poster carries its own name. A still does not: its name stands under it, on the line of the place's own border.
        if (wide) {
            Gap(h = 12.dp)
            // In from the card's edge, under its flat part: the card that only peeks in shows no letter of its name.
            T(name, KidsLook.name, Modifier.padding(horizontal = 16.dp), color = if (focused) G.ink else G.inkDim, maxLines = 1)
            T(under.orEmpty(), Type.meta, Modifier.padding(horizontal = 16.dp), color = G.muted, maxLines = 1)
        }
    }
}

/** Three bubbles that rise from a card as it takes focus, once. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Bubbles(of: String) {
    if (app.aurora.tv.ui.theme.Motion.reduced) return
    val up = remember(of) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(of) { up.animateTo(1f, androidx.compose.animation.core.tween(1900, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
        val t = up.value
        if (t >= 1f) return@Canvas
        for ((x, r, late) in BUBBLES) {
            val k = ((t - late) / (1f - late)).coerceIn(0f, 1f)
            if (k <= 0f) continue
            val a = (1f - k) * 0.9f; val at = androidx.compose.ui.geometry.Offset(size.width * x + kotlin.math.sin(k * 9f + x * 6) * 3.dp.toPx(), 8.dp.toPx() - k * 58.dp.toPx())
            drawCircle(Color.White.copy(alpha = a), r.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = a), r.dp.toPx() * 0.26f, at - androidx.compose.ui.geometry.Offset(r.dp.toPx() * 0.3f, r.dp.toPx() * 0.35f))
        }
    }
}
private val BUBBLES = listOf(Triple(0.30f, 5f, 0f), Triple(0.62f, 3.4f, 0.14f), Triple(0.48f, 6.4f, 0.28f))

/**
 * What a child sees where a page has failed: another try, and the way to a grown-up behind the PIN or the sum.
 * Nothing else stands here. The settings and the sign-in, which mend some of these faults, are on the far side of that
 * door. [onPass] is for a page with a way of its own once a grown-up has answered.
 */
@Composable
internal fun KidsTrouble(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier, retryFocus: FocusRequester? = null, grab: Boolean = true, onPass: (() -> Unit)? = null) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val again = retryFocus ?: remember { FocusRequester() }
    val mend = app.aurora.tv.ui.components.mendOf(error).let { if (it == Mend.Back && nav.stack.size < 2) Mend.Again else it }
    // A title the child's shelf keeps shut answers 403: see KidsCatalog.
    val (head, says) = if (error is app.aurora.silo.SiloException && error.status == 403) "This one is not in Kids mode" to "Press Back and choose another." else when (mend) {
        Mend.Back -> "This one has gone" to "Press Back and choose another."
        Mend.SignIn -> GROWN_UP_MENDS to "This TV has to be signed in again. Your films are still there."
        Mend.Update -> GROWN_UP_MENDS to "The app needs an update. Your films are still there."
        Mend.Server -> "We can’t reach your films right now" to "They are still there. Ask a grown-up, or try again in a minute."
        Mend.Again -> "That didn’t work" to "Try again in a minute, or ask a grown-up."
    }
    Column(modifier.widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T(head, KidsLook.head, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
        Gap(h = 8.dp)
        T(says, Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
        Gap(h = 24.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Where trying again mends nothing, the grown-up stands first, and the focus is there.
            val asks = !graph.settings.simpleMode
            val grownUp = asks && (mend == Mend.SignIn || mend == Mend.Update)
            if (!grownUp) PillButton("Try again", Icons.restart, onClick = onRetry, focusRequester = again)
            // Simple mode has a door and a PIN of its own on its page, and this one would lead round it.
            if (asks) AskAGrownUp(again.takeIf { grownUp }) {
                val server = graph.store.server
                when {
                    onPass != null -> onPass()
                    mend == Mend.SignIn && server != null -> nav.signInAgain(server, graph.store.profile?.id)
                    mend == Mend.Update -> nav.go(Route.SettingsPage("about"))
                    else -> nav.go(Route.KidsSetup)
                }
            }
            if (grownUp) PillButton("Try again", Icons.restart, onClick = onRetry)
        }
    }
    if (grab) LaunchedEffect(Unit) { again.focusSoon() }
}

private const val GROWN_UP_MENDS = "A grown-up can mend this"

/** The one button of a child's page that leads out of it. The PIN or the sum stands behind it, and [onPass] behind that. */
@Composable
internal fun AskAGrownUp(focus: FocusRequester? = null, onPass: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    PillButton("Ask a grown-up", Icons.lock, onClick = { asking = true }, focusRequester = focus)
    if (asking) GrownUpDoor({ asking = false }) { asking = false; onPass() }
}

/** [GrownUpGate] in a window of its own, over whatever page asks for it. */
@Composable
internal fun GrownUpDoor(onCancel: () -> Unit, onPass: () -> Unit) =
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        GrownUpGate(remember { GrownUpSum.of(System.currentTimeMillis() / 60_000) }, onCancel, onPass)
    }

/** True where the pages of the sign-in stand before a child, or before whoever Simple mode is for: they lead to another server and to the demo, where neither mode holds. */
internal fun signInShut(graph: Graph): Boolean = (graph.kids || graph.settings.simpleMode) && graph.store.profile != null && !graph.grownUp

/** What a child, or a TV in Simple mode, shows when the sign-in has run out. No second try helps there, so a grown-up is the only way on. */
@Composable
internal fun KidsSignedOut() {
    val ask = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox {
        Centered {
            Column(Modifier.widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(GROWN_UP_MENDS, KidsLook.head, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
                Gap(h = 8.dp)
                T("This TV has to be signed in again. Your films are still there.", Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
                Gap(h = 24.dp)
                AskAGrownUp(ask) { }
            }
        }
    }
    LaunchedEffect(Unit) { ask.focusSoon() }
}

/**
 * A sum past the times tables a child learns by heart, such as 4 × 17. The same two numbers for a whole visit, so a
 * wrong guess teaches nothing new. It asks only where nobody has chosen a PIN.
 */
class GrownUpSum(val a: Int, val b: Int) {
    val answer: Int get() = a * b
    val text: String get() = "$a × $b"
    companion object {
        /** 3 to 8 times 12 to 29, never a round ten nor an eleven: the answer always has two digits, from 36 to 98. */
        internal val all: List<GrownUpSum> = (3..8).flatMap { a -> (12..29).filter { b -> b % 10 != 0 && b != 21 && b != 22 && a * b in 36..98 }.map { b -> GrownUpSum(a, b) } }
        /** The stride through the list: every sum has its turn, and no two in a row have the same answer. */
        private val step: Int = (17 until 17 + all.size).first { s ->
            val turns = all.indices.map { all[it * s % all.size] }
            turns.toSet().size == all.size && turns.indices.all { turns[it].answer != turns[(it + 1) % turns.size].answer }
        }
        /** Neighbouring [seed]s give sums far apart in the list, so the next one is no hint. */
        fun of(seed: Long): GrownUpSum = all[(Math.floorMod(seed, all.size.toLong()) * step % all.size).toInt()]
    }
}

/**
 * The door out of Kids mode. With a PIN set, the PIN. Without one, a sum past the times tables: it keeps
 * a young child on their side of the app and is no lock against an older one. Either way a run of
 * wrong answers closes the pad for a while, so neither gives way to guessing. A right one opens [onPass].
 */
@Composable
fun GrownUpGate(sum: GrownUpSum, onCancel: () -> Unit, onPass: () -> Unit) {
    val graph = LocalGraph.current
    val s = graph.settings
    // A sum may have been solved by the child: from then on a first PIN asks for this TV's account. See NewPin.
    fun open(bySum: Boolean) { if (bySum) s.leftBySum = true; s.pinTries = ""; graph.grownUp = true; onPass() }
    // Simple mode has a PIN of its own, chosen as it was turned on. Nothing less opens this door there.
    val simple = s.simpleMode
    val key = if (simple) s.simplePin else s.kidsPin
    if (key.isNotEmpty()) {
        var forgot by remember { mutableStateOf(false) }
        if (forgot) ServerCheck(onCancel = { forgot = false }) { if (!simple) { s.kidsPin = ""; Toast.show("The PIN is cleared. A sum asks from now on.") }; open(bySum = false) }
        else SimplePinPad(if (simple) "Enter the PIN of Simple mode" else "Enter the grown-ups’ PIN", onCancel, guard = s, reset = { forgot = true }) { pin ->
            if (SimpleLock.opens(key, pin)) { open(bySum = false); null } else "Wrong PIN. Try again."
        }
        return
    }
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val pause = pinPause(s.pinTries)
    val shut = pause > 0
    CodePad(
        when { shut -> "Too many tries. Wait ${PinTries.words(pause)}."; wrong -> "Not quite. What is ${sum.text}?"; else -> "Grown-ups only. What is ${sum.text}?" },
        wrong = wrong || shut, typed = typed, slots = 2, show = true,
        onDigit = { d ->
            wrong = false; typed += d
            if (typed.length == 2) {
                if (typed.toIntOrNull() == sum.answer) open(bySum = true) else { wrong = true; typed = ""; s.pinTries = PinTries.wrong(s.pinTries, pinClock(), PinTries.SUM_FREE) }
            }
        },
        onDelete = { typed = typed.dropLast(1); wrong = false }, onCancel = onCancel,
        foot = if (shut) "The pad opens again by itself." else "Two digits. Three wrong answers close the pad for a minute.", closed = shut,
    )
}

/**
 * Kids mode for the profile watching now, on or off. Where that is what the kind of profile gives by
 * itself, nothing is written down, so a profile marked as a child's later on still gets it.
 */
internal fun setKids(graph: Graph, on: Boolean) {
    graph.settings.kidsMode = if ((graph.store.profile?.isChild == true) == on) "auto" else if (on) "on" else "off"
    graph.kidsChanged()
}

/**
 * Grown-ups: Kids mode for this profile on this Fire TV. Whether it is on, the age band, the place it
 * looks like, the PIN that leaves it, and the way to the full settings. The place shows beside them,
 * as the child will see it. Reached through [GrownUpGate] from Kids mode, or from Settings.
 */
@Composable
fun KidsSetupScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val s = graph.settings
    val name = graph.store.profile?.name ?: "this profile"
    var panel by remember { mutableStateOf<String?>(null) }
    var choosing by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val level = Kids.level(s.kidsLevel)
    val child = graph.store.profile?.isChild == true
    val place = graph.kidsPlace
    val pane = remember { mutableStateOf<RowHelp?>(null) }
    // Three films of the child's own shelf for the picture of the page.
    val faces = rememberLoader("kids-faces" to s.kidsLevel) { kidsFaces(graph) }.load.value.orEmpty()
    app.aurora.tv.ui.theme.SkyBox {
        val films = remember { graph.memoryHome().orEmpty().flatMap { it.items }.distinctBy { it.seriesId ?: it.id }.take(6) }
        val look = app.aurora.tv.ui.theme.Look.of(place)
        androidx.compose.runtime.CompositionLocalProvider(LocalRowHelp provides pane) { Column(Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp).width(828.dp)) {
            T("Kids mode", Type.page)
            Gap(h = 8.dp)
            // Two lines, and no more: whose it is, and what it is not.
            T(when {
                graph.kids && child -> "On for $name, because this is a child’s profile."
                graph.kids -> "On for $name. You turned it on here."
                child -> "Off for $name, though this is a child’s profile."
                else -> "Off for $name."
            }, Type.body, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = G.ink, weight = FontWeight.SemiBold, maxLines = 2)
            Gap(h = 4.dp)
            T("It is a filter, not a lock. Silo’s web app sets hard limits.", Type.body)
            Gap(h = 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ChoiceTile("Kids mode", if (graph.kids) "On" else "Off", "A Home of its own for $name on this Fire TV, with one colourful place to look at. A profile marked as a child’s has it from the start.", Modifier.weight(1f), first, onClick = {
                    val on = !graph.kids
                    setKids(graph, on)
                    // You are still a grown-up here: Back goes to the settings you came from, and the child's Home is the last button's work.
                    graph.grownUp = on
                    Toast.show(if (on) "Kids mode is on for $name" else "Kids mode is off for $name")
                    // The way out is chosen as the mode goes on, not found out later by a child.
                    if (on && s.kidsPin.isEmpty()) panel = "ask"
                }) { if (graph.kids) PlacePicture(look, name, faces) else AppPicture(films) }
                ChoiceTile("Ages", level.label, level.note + " Lists, search and ideas keep to it.", Modifier.weight(1f), onClick = { panel = "level" }) { AgesPicture(level) }
                ChoiceTile("Place", place.name, "What the child’s pages look like. The child may change it too, from the top of their Home.", Modifier.weight(1f), onClick = { nav.go(Route.Looks(kids = true)) }) { LookDoor(look, Modifier.fillMaxSize()) }
                ChoiceTile("Grown-ups’ door", if (s.kidsPin.isEmpty()) "A sum, no PIN yet" else "PIN",
                    if (s.kidsPin.isEmpty()) "A sum such as 4 × 17 stands before the settings and the other profiles. A PIN is safer. " + (if (graph.kids) PIN_OUTSIDE else "It stops an older child too.") else "Your PIN stands before the settings and the other profiles, for every child on this TV.",
                    Modifier.weight(1f), 
                    // Whoever solved the sum may be the child: a PIN of theirs would shut the grown-ups out.
                    onClick = { if (graph.kids) Toast.show(PIN_OUTSIDE) else panel = "door" }) { DoorPicture(pin = s.kidsPin.isNotEmpty()) }
            }
            Gap(h = 16.dp)
            ChoiceHelp(lines = 2)
            Gap(h = 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Go to ${whose(name)} Home", Icons.home, onClick = { graph.grownUp = false; nav.reset(Route.Main()) })
                if (graph.kids) PillButton("Open the full settings", Icons.gear, onClick = { graph.grownUp = true; nav.home(app.aurora.tv.ui.nav.Tab.Settings) })
            }
        } }
        OptionPanel(
            when (panel) { "ask" -> "What stops a child leaving?"; "level" -> "Ages"; "door" -> "Grown-ups’ door"; else -> null },
            when (panel) { "level" -> KidsLevel.entries.map { it.key to it.label }; "ask" -> DOORS; "door" -> if (s.kidsPin.isEmpty()) listOf("pin" to "Choose a PIN", "sum" to "A sum") else listOf("pin" to "The PIN you chose", "new" to "Choose a new PIN", "sum" to "A sum"); else -> emptyList() },
            when (panel) { "level" -> level.key; "door" -> if (s.kidsPin.isEmpty()) "sum" else "pin"; else -> null },
            ticks = panel != "ask",
            notes = when (panel) { "ask", "door" -> DOOR_NOTES; "level" -> KidsLevel.entries.associate { it.key to it.note.substringBefore(". ") }; else -> emptyMap() },
            onPick = { v ->
                when (panel) {
                    "level" -> { s.kidsLevel = v; panel = null; graph.kidsChanged() }
                    "door" -> { panel = null; if (v == "sum") s.kidsPin = "" else if (v == "new" || s.kidsPin.isEmpty()) choosing = true }
                    "ask" -> { panel = null; if (v == "pin") choosing = true }
                }
            },
        ) { panel = null }
        if (choosing) NewPin({ choosing = false }) { Toast.show("The PIN is set. Forgot it one day? Your Silo password clears it.") }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

private val DOORS = listOf("pin" to "A PIN", "sum" to "A sum")
private val DOOR_NOTES = mapOf("pin" to "Four digits. Recommended", "sum" to "4 × 17. Stops the very young")

/** The grown-ups' PIN, from a grown-up's own settings: chosen, changed or taken away. One for every child on this television. */
@Composable
internal fun GrownUpsPin(open: Boolean, onDone: () -> Unit) {
    if (!open) return
    val s = LocalGraph.current.settings
    val had = remember { s.kidsPin.isNotEmpty() }
    var choosing by remember { mutableStateOf(!had) }
    OptionPanel(if (had && !choosing) "Grown-ups’ PIN" else null, listOf("new" to "Choose a new PIN", "sum" to "No PIN, a sum instead"), null, ticks = false, notes = mapOf("sum" to "Stops the very young"), onPick = { v ->
        if (v == "new") choosing = true else { s.kidsPin = ""; Toast.show("The PIN is gone. A sum asks from now on."); onDone() }
    }) { if (!choosing) onDone() }
    if (choosing) androidx.compose.ui.window.Dialog(onDismissRequest = onDone, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        NewPin(onDone) { Toast.show("The PIN is set, for every child on this TV. Forgot it one day? Your Silo password clears it.") }
    }
}

/** Where the PIN is chosen, said to whoever looks for it inside Kids mode. */
internal const val PIN_OUTSIDE = "Set it in a grown-up’s own settings, outside Kids mode."

/**
 * A new PIN for the grown-ups, typed twice. Once somebody has left Kids mode by the sum, a first PIN asks for this
 * TV's account before it: the one who solved it may be the child, and their PIN would shut the grown-ups out.
 */
@Composable
internal fun NewPin(onClose: () -> Unit, onSet: () -> Unit) {
    val s = LocalGraph.current.settings
    var known by remember { mutableStateOf(s.kidsPin.isNotEmpty() || !s.leftBySum) }
    var step by remember { mutableStateOf("new") }
    var chosen by remember { mutableStateOf("") }
    if (!known) ServerCheck(onClose, title = "Sign in to choose a PIN", act = "Choose a PIN") { known = true }
    else ChoosePin(step, chosen, onStep = { st, pin -> if (st == null) onClose() else { step = st; chosen = pin } }) { pin ->
        s.kidsPin = SimpleLock.hash(pin); s.pinTries = ""; s.leftBySum = false; onSet()
    }
}

/** True when opening [p] is the moment to ask a grown-up for a PIN: a child's profile, from outside Kids mode, with no PIN yet, and never asked before. */
internal fun offersPin(graph: Graph, p: Profile): Boolean = graph.settings.let { p.isChild && !graph.kids && it.kidsPin.isEmpty() && !it.pinOffered && !it.leftBySum }

/** Asked once, before [to] opens for the first time on this TV: a PIN for the way back out. "Not now" opens the profile as it is, and Back stays here. */
@Composable
internal fun PinOffer(to: Profile?, onStay: () -> Unit, onOpen: (Profile) -> Unit) {
    val s = LocalGraph.current.settings
    var choosing by remember(to?.id) { mutableStateOf(false) }
    // Asked from a list of profiles, it waits until that panel has gone: one panel holds focus fast, and this one would open without it.
    var clear by remember(to?.id) { mutableStateOf(false) }
    LaunchedEffect(to?.id) {
        if (to == null) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { app.aurora.tv.ui.components.FocusTrail.panels }.first { it == 0 }
        s.pinOffered = true; clear = true
    }
    OptionPanel(if (to != null && clear && !choosing) "Set a PIN for grown-ups?" else null, listOf("pin" to "Choose a PIN", "later" to "Not now"), null, ticks = false,
        notes = mapOf("pin" to "It alone leads out again", "later" to "A sum stands there: 4 × 17"),
        onPick = { v -> if (v == "pin") choosing = true else to?.let(onOpen) }) { if (!choosing) onStay() }
    if (to != null && choosing) androidx.compose.ui.window.Dialog(onDismissRequest = onStay, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        NewPin(onStay) { onOpen(to) }
    }
}

/** Three films of the child's own rows, as its Home asks for them: faces for a picture of that page. */
internal suspend fun kidsFaces(graph: Graph): List<Item> {
    val level = Kids.level(graph.settings.kidsLevel)
    val found = linkedMapOf<String, Item>()
    for (row in Kids.homeRows(level)) {
        if (found.size >= 3) break
        graph.catalog.query(row.query).items.filter { it.posterUrl != null && Kids.suits(it, level) && app.aurora.silo.discover.KidsShelf.fits(it) }.forEach { found.putIfAbsent(it.id, it) }
    }
    return found.values.take(3)
}

/** The child's Home in small, in the place chosen: its greeting in its own letters, and three cards in its own cut. */
@Composable
private fun BoxScope.PlacePicture(p: app.aurora.tv.ui.theme.Palette, name: String, faces: List<Item>) {
    val cut = remember(p.id) { app.aurora.tv.ui.theme.CutShape(p.spec.cut, p.spec.corner * 0.3f) }
    LookDoor(p, Modifier.fillMaxSize())
    Column(Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) {
        T("Hi, $name!", p.styles.label.copy(fontFamily = p.styles.display.fontFamily, fontWeight = p.styles.display.fontWeight), color = p.ink, maxLines = 1)
        Gap(h = 8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { i ->
                Box(Modifier.size(32.dp, 48.dp).clip(cut).background(p.surfaceHi)) {
                    faces.getOrNull(i)?.posterUrl?.let { Art(it, Modifier.fillMaxSize(), placeholder = Color.Transparent) }
                    if (i == 0) Box(Modifier.fillMaxSize().border(2.dp, p.focus, cut))
                }
            }
        }
    }
}

/** Children side by side, each older and taller than the last: those [level] is for stand in the light. */
@Composable
private fun BoxScope.AgesPicture(level: KidsLevel) = Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
    KidsLevel.entries.forEachIndexed { i, l ->
        val c = if (l <= level) G.accent else G.fill(0.16f)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size((16 + 2 * i).dp).background(c, CircleShape))
            Box(Modifier.size((24 + 2 * i).dp, (28 + 12 * i).dp).background(c, RoundedCornerShape(topStart = G.rCard, topEnd = G.rCard)))
        }
    }
}

/** What stands before the settings: a sum to work out, or four dots under a lock. */
@Composable
private fun BoxScope.DoorPicture(pin: Boolean) =
    if (!pin) T("4 × 17 = ?", Type.headline, Modifier.align(Alignment.Center), maxLines = 1)
    else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        app.aurora.tv.ui.components.Icon(Icons.lock, 28.dp, G.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(4) { Box(Modifier.size(12.dp).background(G.ink, CircleShape)) } }
    }

/** Hides what has gone up past the top of a [moved] list, before it meets what the place has hanging there. */
private fun Modifier.topFade(moved: () -> Boolean): Modifier = graphicsLayer { compositingStrategy = if (moved()) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }.drawWithContent {
    drawContent()
    if (moved()) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0.8f to Color.Transparent, 1f to Color.Black, endY = 60.dp.toPx()), size = size.copy(height = 60.dp.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
}

/** Asks for a new PIN twice. Two that differ start again, and say so on the pad itself. */
@Composable
internal fun ChoosePin(step: String?, chosen: String, onStep: (String?, String) -> Unit, onSet: (String) -> Unit) {
    if (step == null) return
    androidx.compose.runtime.key(step) {
        SimplePinPad(when (step) { "new" -> "Choose a 4-digit PIN"; "differ" -> "Those two PINs differ. Choose a 4-digit PIN"; else -> "Enter the PIN once more" }, onCancel = { onStep(null, "") }) { pin ->
            if (step != "again") onStep("again", pin) else if (pin != chosen) onStep("differ", "") else { onStep(null, ""); onSet(pin) }
            null
        }
    }
}
