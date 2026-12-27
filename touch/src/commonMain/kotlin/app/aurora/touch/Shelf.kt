package app.aurora.touch

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import app.aurora.touch.design.left
import app.aurora.touch.design.notch
import app.aurora.touch.design.melts
import app.aurora.touch.design.Headed
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.tap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.Chip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import app.aurora.touch.design.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.BrowseQuery
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.scoredHere
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.SCORE_RANGES
import app.aurora.touch.library.SORTS
import app.aurora.touch.library.gridCaption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A page of titles that loads more as it is scrolled. */
class Pager(private val fetch: suspend (cursor: String?) -> Pair<List<Item>, String?>) {
    /** How many titles of the list stand before the first one here, for a list that was opened at a letter. */
    var above by mutableStateOf(0)
        private set
    private var before: (suspend (from: Int, count: Int) -> List<Item>)? = null
    private var climbing = false

    /** Opens the list at its title number [at]. [before] reads [count] titles from number [from] on, for a scroll back up. */
    fun from(at: Int, before: suspend (from: Int, count: Int) -> List<Item>): Pager = apply { if (items.isEmpty()) above = at; this.before = before }

    /** Reads what stands above the first title here. A failed try is silent: the next scroll asks again. */
    suspend fun up() {
        val ask = before ?: return
        if (climbing || above == 0 || items.isEmpty()) return
        climbing = true
        try {
            val n = minOf(above, STEP_UP)
            val got = ask(above - n, n)
            val here = items.mapTo(HashSet()) { it.id }
            Snapshot.withMutableSnapshot { items.addAll(0, got.filter { it.id !in here }); above -= n }
        } catch (e: CancellationException) { throw e } catch (_: Throwable) {} finally { climbing = false }
    }

    /** Reads on until the list is whole or an answer fails: a sort or a choice made here needs every title. */
    suspend fun all() { while (!done && error == null) { if (busy) kotlinx.coroutines.delay(50) else more() } }

    val items = mutableStateListOf<Item>()
    var error by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var done by mutableStateOf(false)
    private var cursor: String? = null
    /** True for titles already in hand: whoever read them reads them again. */
    private var fixed = false
    /** The [Fresh.round] these titles belong to. */
    internal var round = Fresh.round

    /** Reads the first page again and puts it in place of the old titles in one step. A failed try leaves them. */
    suspend fun again() {
        round = Fresh.round
        if (busy || fixed || before != null) return
        busy = true; Fresh.busy++
        try {
            val (page, next) = fetch(null)
            // What was read further down stays, so a reload never throws the reader back up the page.
            val here = page.mapTo(HashSet()) { it.id }
            val tail = if (next == null) emptyList() else items.drop(page.size).filter { it.id !in here }
            Snapshot.withMutableSnapshot { items.clear(); items += page.distinctBy { it.id }; items += tail }
            if (tail.isEmpty()) { cursor = next; done = next == null || page.isEmpty() }
            error = null
        } catch (e: CancellationException) { throw e } catch (e: Throwable) { if (items.isEmpty()) error = failureText(e) } finally { busy = false; Fresh.busy-- }
    }

    suspend fun more() {
        if (busy || done) return
        busy = true; error = null
        try {
            val (page, next) = fetch(cursor)
            val seen = items.mapTo(HashSet()) { it.id }
            items += page.filter { it.id !in seen }
            cursor = next
            done = next == null || page.isEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = failureText(e)
        } finally { busy = false }
    }

    companion object {
        /** A grid of titles already in hand. */
        fun of(all: List<Item>) = Pager { all to null }.apply { items += all.distinctBy { it.id }; done = true; fixed = true }
    }
}

/** Titles read at a time on the way back up from a letter: whole lines for a grid of two to six. */
private const val STEP_UP = 60

/** A Home row in full. */
@Composable
fun RowScreen(sectionId: String, name: String, width: Int) {
    val env = LocalEnv.current
    val pager = rememberPager("row", sectionId, env.demo, env.store.profile?.id) { cursor ->
        val p = env.catalog.browse(BrowseQuery(source = "section", sectionId = sectionId, sort = null, cursor = cursor, limit = 100))
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
    }
    SkyBox { Headed(app.aurora.silo.look.RowNames.plain(name)) { PagedGrid(pager, width, rememberLazyGridState()) } }
}

/** The width from which a grid has a pane of its own at the left. */
private const val PANE = 840

/** A grid whose cards are the page's own: how many stand side by side, the room between them, and how one is drawn. */
class Cell(val across: Int, val gap: Dp, val draw: @Composable (Item) -> Unit)

/**
 * Posters in a grid, more loading near the end. [caption] adds a line under each title: a score,
 * a date, a share watched. [empty] is the heading and line an empty grid shows. On a tablet [lead]
 * names a pane at the left with the first title set large, and [aside] is a pane of the page's own;
 * on a phone [aside] stands over the grid. [dots] puts the menu's three dots on every card.
 */
@Composable
fun PagedGrid(
    pager: Pager, width: Int, state: LazyGridState, header: (@Composable () -> Unit)? = null,
    caption: ((Item) -> String?)? = null, empty: Pair<String, String> = "Nothing here" to "Silo returned no titles.",
    actions: ((Item) -> List<Pair<String, () -> Unit>>)? = null, lead: String? = null, aside: (@Composable () -> Unit)? = null, dots: Boolean = false,
    /** Another cell than the poster, as a child's place has. */
    cell: Cell? = null,
    /** Titles begun: a tap plays, the cards say so, and their menu can take them out of Continue watching. */
    resume: Boolean = false,
    /** Puts what was read in another order, or shows a part of it. The page has then read all of it. */
    arrange: ((List<Item>) -> List<Item>)? = null,
    /** What still belongs here: a title taken off My List goes at once. */
    keep: ((Item) -> Boolean)? = null,
    /** Room at the right edge for the letters, which then lie beside the posters and not on them. */
    lane: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(pager) { if (pager.items.isEmpty()) pager.more() }
    LaunchedEffect(pager, Fresh.round) { if (pager.round != Fresh.round) pager.again() }
    LaunchedEffect(pager, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= state.layoutInfo.totalItemsCount - 12) pager.more()
        }
    }
    // Opened at a letter, the list also grows upwards: what comes before stands there as the finger goes up.
    LaunchedEffect(pager, state) { snapshotFlow { (pager.items.isNotEmpty() && state.firstVisibleItemIndex < 12) to pager.above }.collect { (near, above) -> if (near && above > 0) pager.up() } }
    if (arrange != null) LaunchedEffect(pager, pager.done) { pager.all() }
    ToTop { state.animateScrollToItem(0) }
    val paned = width >= PANE
    val shown = (if (actions != null) pager.items else Changed.left(pager.items, resume)).let { l -> if (keep == null) l else l.filter(keep) }.let { l -> if (arrange == null) l else if (pager.done || pager.error != null) arrange(l) else emptyList() }
    val first = shown.firstOrNull().takeIf { paned && lead != null }
    val side = first != null || (paned && aside != null)
    // The fewer there are, the larger the first of them stands, as far as its Play button stays in the window: a list of one or two fills the page as one of thirty does.
    val few = pager.done && shown.size <= 5
    // A list that is all here and longer than that: as many columns, as wide a first one, as let the posters fill the window.
    val set = if (first == null || few || !pager.done || cell != null) null else besideLead(shown.size - 1, width, windowHigh() - 172 - (if (header != null) 64 else 0), ((windowHigh() - 450) * 16f / 9f).toInt() + 16)
    val shape = if (few && shown.size <= 2) 16f / 9f else if (set != null) ((set.second - 16f) / (windowHigh() - 450f).coerceAtLeast(1f)).coerceIn(4f / 3f, 16f / 9f) else 4f / 3f
    val room = ((windowHigh() - 450) * shape).toInt() + 16
    val pane = if (set != null) set.second else if (first == null || !few) (width * 0.3f).toInt().coerceIn(280, 400) else (width * when (shown.size) { 1 -> 0.72f; 2 -> 0.56f; 3 -> 0.46f; else -> 0.40f }).toInt().coerceAtMost(room).coerceIn(280, 840)
    Row(Modifier.fillMaxSize()) {
        if (side) Column(Modifier.width(pane.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = G.gutter, top = 8.dp, bottom = foot(24))) {
            if (first != null) LeadTitle(lead!!, first, shape, caption?.invoke(first), actions?.invoke(first).orEmpty()) else aside?.invoke()
        }
        Grid(pager, shown.drop(if (first != null) 1 else 0), if (side) width - pane else width, state, if (side || aside == null) header else ({ Column(Modifier.fillMaxWidth()) { if (!paned) aside(); header?.invoke() } }),
            caption, empty, actions, dots, first != null, cell, resume, lane, set?.first) { scope.launch { pager.more() } }
    }
}

/**
 * How a tablet's page of [n] posters beside a large first title is set out in a window with [high] dp for them: the columns, and
 * how wide the first one's own is, [most] at most. The posters are as large as lets all of them stand in the window, and what they
 * leave of [width] the first one has. Null where they are too many for one window: the list then scrolls in the usual columns.
 */
internal fun besideLead(n: Int, width: Int, high: Int, most: Int): Pair<Int, Int>? = besideLead(n, width, high, most, false) ?: besideLead(n, width, high, most, true)

/** [narrow]: where no set of posters as high as the window lets them leaves the first one its room, they give way to it. */
private fun besideLead(n: Int, width: Int, high: Int, most: Int, narrow: Boolean): Pair<Int, Int>? = (2..8).mapNotNull { c ->
    val rows = (n + c - 1) / c
    val room = if (narrow) (width - 48f - 16f * (c - 1) - 300f) / c else 300f
    val w = minOf(((high + 32f) / rows - 64f) / 1.5f, room, 300f)
    val pane = (width - 48f - c * w - 16f * (c - 1)).toInt()
    if (w < 120f || pane < 300) null else Triple(c, minOf(pane, most), (c * rows - n) * 1f / n + maxOf(0, pane - most) / width.toFloat() * 3f)
}.minByOrNull { it.third }?.let { it.first to it.second }

@Composable
private fun Grid(
    pager: Pager, shown: List<Item>, width: Int, state: LazyGridState, header: (@Composable () -> Unit)?, caption: ((Item) -> String?)?, empty: Pair<String, String>,
    actions: ((Item) -> List<Pair<String, () -> Unit>>)?, dots: Boolean, led: Boolean, cell: Cell?, resume: Boolean, lane: androidx.compose.ui.unit.Dp, across: Int? = null, retry: () -> Unit,
) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    if (shown.isEmpty()) {
        if (led) return
        Column(Modifier.fillMaxSize()) {
            if (header != null) Box(Modifier.padding(horizontal = G.gutter)) { header() }
            when {
                pager.error != null -> Problem(pager.error!!, onRetry = retry)
                pager.done -> EmptyNote(empty.first, empty.second)
                else -> Waiting(bones = app.aurora.touch.design.Bones.Grid)
            }
        }
        return
    }
    val seen = windowHigh()
    val columns = posterColumns(width).let { base ->
        when {
            cell != null -> cell.across
            across != null -> across
            // In a low window, a phone on its side, a whole poster and its name fit between the head and the foot.
            seen < 480 -> maxOf(base, kotlin.math.ceil((width - 48f) / ((seen - 172f) / 1.5f + 8f)).toInt())
            // A short list on a tablet takes larger posters until they fill the window.
            pager.done && (isWide(width) || led && width >= 400) && (header == null || led) -> fillingColumns(shown.size, width, seen - 172, base).let { c -> if (c == base) evenColumns(base, shown.size) else c }
            pager.done -> evenColumns(base, shown.size)
            else -> base
        }
    }
    // A narrow card's mark says it in one short word, and is never cut.
    val narrow = (width.dp - G.gutter * 2 - lane - G.cardGap * (columns - 1)) / columns < 112.dp
    LazyVerticalGrid(
        GridCells.Fixed(columns), state = state, modifier = Modifier.fillMaxSize().melts { state.left() },
        contentPadding = PaddingValues(start = G.gutter, end = G.gutter + lane, top = 8.dp, bottom = foot(24)),
        horizontalArrangement = Arrangement.spacedBy(cell?.gap ?: G.cardGap), verticalArrangement = Arrangement.spacedBy(cell?.gap ?: 16.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        // The grid's own actions (Remove from history) join the card's menu.
        items(shown, key = { it.id }) { item ->
            if (cell != null) Box(Modifier.animateItem()) { cell.draw(item) }
            else CompositionLocalProvider(LocalDots provides dots) {
                // A series no episode is known of opens its page; everything else that was begun plays on.
                val plays = resume && !item.isSeries
                PosterCard(item, env.catalog, onHold = { CardMenu.open(item, plays, actions?.invoke(item).orEmpty()) }, modifier = Modifier.animateItem(), small = narrow, line = caption?.invoke(item), plays = plays) {
                    if (plays && !env.demo) env.play(item, app.aurora.silo.PlayRequest(item.playTarget)) else nav.open(Page.Title(item.detailTarget, item.title))
                }
            }
        }
        if (pager.busy) items(columns) { app.aurora.touch.design.BonePoster() }
        pager.error?.let { e -> item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(e, Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
                Gap(h = 8.dp)
                PillButton("Try again", onClick = retry)
            }
        } }
    }
}

/** The first title of a list, set large in the pane beside the grid: its picture, its facts, its story and the way in. */
@Composable
private fun LeadTitle(head: String, item: Item, shape: Float, line: String?, actions: List<Pair<String, () -> Unit>>) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val lift = rememberLift(item)
    val name = item.seriesTitle?.takeIf { item.isEpisode } ?: item.title
    val open = { nav.open(Page.Title(item.detailTarget, item.title)) }
    val menu = { CardMenu.open(item, extra = actions) }
    T(head, Type.lead, Modifier.semantics { heading() })
    Gap(h = 12.dp)
    Column(Modifier.fillMaxWidth().lifts(lift).tap(listOfNotNull(name, line).joinToString(", "), menu, onTap = open)) {
        Lifted(lift, Modifier.fillMaxWidth().aspectRatio(shape).background(G.surface, RoundedCornerShape(G.rPanel)), RoundedCornerShape(G.rPanel)) {
            app.aurora.touch.design.HeroArt(env.catalog.imageUrl((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl), name, Modifier.fillMaxSize(),
                androidx.compose.ui.geometry.Rect(0.25f, 0.2f, 0.75f, 0.7f), app.aurora.touch.design.Melt(), grey = G.mono)
            Changed.progress(item)?.let { app.aurora.touch.design.ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth()) }
        }
        Gap(h = 12.dp)
        T(name, Type.page, maxLines = 2)
        if (item.isEpisode) T(listOfNotNull(item.episodeLabel, item.title).joinToString("  "), Type.label, maxLines = 2)
        // What the posters say under them in this list the line of facts says here: a score stands on the page once.
        val scored = line != null && "IMDb" in line
        if (line != null && !scored) T(line, Type.meta, maxLines = 1)
        Gap(h = 8.dp)
        app.aurora.touch.design.FactsLine(item, end = line?.substringBefore("  ·  ")?.takeIf { scored && it.endsWith("%") }?.let { "$it Critics" })
        item.overview?.takeIf { it.isNotBlank() && !(Prefs.hidePlots && !item.played) }?.let { Gap(h = 12.dp); T(it, Type.body, maxLines = 5) }
    }
    Gap(h = 16.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PillButton(if (Changed.progress(item) != null) "Resume" else "Play", Icons.play, primary = true, onClick = { if (env.demo) open() else env.play(item, PlayRequest(item.playTarget)) })
        Box(Modifier.size(48.dp).tap("Options for $name", null, menu), contentAlignment = Alignment.Center) { Icon(Icons.more, null, Modifier.size(24.dp), tint = G.ink) }
    }
}

/** An empty page: the look's own scene, a heading and one line under it. */
@Composable
fun EmptyNote(head: String, line: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.film, more: @Composable () -> Unit = {}) =
    app.aurora.touch.design.Scenelet(icon, head, line, modifier, more)

/** A list to pick one from, rising from the bottom, as the TV's option panel. What follows a line break in a name is its small print. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <K> ChoiceSheet(title: String?, options: List<Pair<K, String>>, current: K?, onPick: (K) -> Unit, off: Set<K> = emptySet(), icon: ((K) -> androidx.compose.ui.graphics.vector.ImageVector?)? = null, find: String? = null, onClose: () -> Unit) {
    if (title == null) return
    var sought by remember(title.substringBefore('\n')) { mutableStateOf("") }
    val shown = if (find == null || sought.isBlank()) options else options.filter { it.second.contains(sought.trim(), ignoreCase = true) }
    LowSheet(onClose, androidx.compose.material3.rememberModalBottomSheetState(), beside = true) {
        val leave = LocalLeave.current ?: { then -> then() }
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            T(title.substringBefore('\n'), Type.sheet, Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = if ('\n' in title) 0.dp else 8.dp).semantics { heading() }, maxLines = 3)
            if ('\n' in title) T(title.substringAfter('\n'), Type.meta, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
            if (find != null) SearchField(sought, find, Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) { sought = it }
            if (find != null && shown.isEmpty()) T("Nothing by that name.", Type.body, Modifier.padding(horizontal = 24.dp, vertical = 16.dp), color = G.inkDim)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(shown, key = { it.second }) { (k, label) ->
                    val on = k == current
                    // One that cannot be had stands dim, with the reason under it.
                    val can = k !in off
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(can, role = Role.Button) { leave { onPick(k); onClose() } }.semantics { selected = on }.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        icon?.invoke(k)?.let { Icon(it, null, Modifier.size(24.dp), tint = G.ink); app.aurora.touch.design.Gap(w = 16.dp) }
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            T(label.substringBefore('\n'), Type.body, color = if (on) G.ink else if (can) G.inkDim else G.muted, weight = if (on) FontWeight.SemiBold else null)
                            if ('\n' in label) T(label.substringAfter('\n'), Type.caption, color = G.muted)
                        }
                        if (on) Icon(Icons.check, null, Modifier.size(20.dp), tint = G.ink)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** A page's filters, kept in words, so a page come back to is filtered as it was. */
internal val FilterSaver = androidx.compose.runtime.saveable.Saver<BrowseFilter, String>({ kotlinx.serialization.json.Json.encodeToString(BrowseFilter.serializer(), it) }, { kotlinx.serialization.json.Json.decodeFromString(BrowseFilter.serializer(), it) })

/**
 * A grid of titles under a filter, as the TV's browse page: its name, then Sort, Watched, Score,
 * Genre and Decade as chips that each open a list. A filter chip that is on reads as what it holds.
 */
@Composable
fun BrowseScreen(initial: BrowseFilter, width: Int) {
    val env = LocalEnv.current
    var f by rememberSaveable(initial, stateSaver = FilterSaver) { mutableStateOf(initial) }
    val asked = f
    val reading = remember(f) { mutableStateOf(0) }
    val pager = rememberPager("browse", f, Prefs.foreignApart, env.demo, env.store.profile?.id, Prefs.mdbKey.isNotEmpty()) { cursor ->
        val p = env.titles(asked.toQuery(foreignApart = Prefs.foreignApart).copy(cursor = cursor)) { reading.value = it }
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
    }
    SkyBox { Headed(app.aurora.silo.look.RowNames.plain(f.title ?: "Browse")) { Column(Modifier.fillMaxSize()) {
        FilterChips(f, SORTS + moreScoreSorts(), pager, reading.value, genre = initial.genre == null, decade = initial.decade == null, language = initial.language == null) { f = it }
        PagedGrid(pager, width, rememberLazyGridState(), caption = { scoreCaption(it, f.toQuery()) ?: gridCaption(it, f.sort) },
            empty = "Nothing matches" to "No titles on your server fit these filters. Take one off to see more.")
    } } }
}

/** The choice that opens the page of score rules. */
private const val COMBINE = "combine"

/** What Watched offers on a grid. */
private val WATCHED_CHOICES = listOf("all" to "Any", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched")

/**
 * The filters over a grid: Sort, Watched, IMDb score, Genre and Decade as chips that each open a list.
 * Those in force come first, each with a cross; Clear stands beside the strip, always in view, and under
 * it the number of titles that are left. With room a list opens at its chip, not at the foot of the page.
 */
@Composable
internal fun FilterChips(f: BrowseFilter, sorts: List<Pair<String, String>>, /** The list under the filters, whose own count stands where the app picks the titles itself. */ list: Pager? = null, reading: Int = 0, genre: Boolean = true, decade: Boolean = true, language: Boolean = true, onChange: (BrowseFilter) -> Unit) {
    val env = LocalEnv.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val facets = rememberLoad(f.type, env.demo) { env.catalog.facets(f.type?.takeIf { it != "video" }) }
    val genres = (facets.state as? Load.Done)?.value?.genres.orEmpty()
    val tongues = (facets.state as? Load.Done)?.value?.originalLanguages.orEmpty().filter { it.isNotBlank() }
    // English titles alone stand here until another language is named. The rest are in International.
    val apart = Prefs.foreignApart && f.copy(language = null).englishAlone && tongues.any { it != "en" }
    val rules = f.scoreRules()
    var ruleSheet by rememberSaveable { mutableStateOf(false) }
    val parts = buildList<FilterPart<*>> {
        add(FilterPart("watched", "Watched", if (f.watched == "all") "Watched" else WATCHED_CHOICES.first { it.first == f.watched }.second, f.watched != "all", WATCHED_CHOICES, f.watched, "all") { onChange(f.copy(watched = it)) })
        val quick = SCORE_RANGES.firstOrNull { f.scores == null && it.first == f.minImdb && it.second == f.maxImdb }
        add(FilterPart("score", "Score", when { rules.isEmpty -> "Score"; quick != null -> "IMDb " + quick.third; rules.size == 1 -> rules.words; else -> "${rules.size} score rules" }, !rules.isEmpty,
            SCORE_RANGES.map { "${it.first ?: ""}-${it.second ?: ""}" to (if (it.first == null && it.second == null) it.third else "IMDb " + it.third.replaceFirstChar { c -> c.lowercase() }) } + (COMBINE to "Combine scores…"),
            if (quick != null) "${quick.first ?: ""}-${quick.second ?: ""}" else COMBINE, "-") { v ->
            if (v == COMBINE) { open = null; ruleSheet = true } else v.split('-').let { (a, b) -> onChange(f.copy(minImdb = a.toDoubleOrNull(), maxImdb = b.toDoubleOrNull(), scores = null)) }
        })
        if (genres.isNotEmpty() && genre) add(FilterPart<String?>("genre", "Genre", f.genre ?: "Genre", f.genre != null, listOf<String?>(null).map { it to "Every genre" } + genres.map { it to it }, f.genre, null) { onChange(f.copy(genre = it)) })
        if (decade) add(FilterPart<Int?>("decade", "Decade", f.decade?.let { "${it}s" } ?: "Decade", f.decade != null, listOf<Int?>(null).map { it to "Every decade" } + (2020 downTo 1920 step 10).map { it to "${it}s" }, f.decade, null) { onChange(f.copy(decade = it)) })
        if (language && (f.language != null || tongues.size > 1)) add(FilterPart<String?>("language", "Language", when (f.language) { null -> if (apart) "English" else "Language"; app.aurora.touch.library.EVERY_LANGUAGE -> "All languages"; else -> tongue(f.language) }, f.language != null, tonguesOffered(tongues, apart), f.language, null) { onChange(f.copy(language = it)) })
    }
    val held = parts.filter { it.held }
    val sort = FilterPart("sort", "Sort by", "Sort: " + (sorts.firstOrNull { it.first == f.sort } ?: sorts.first()).second, false, sorts, f.sort, f.sort) { onChange(f.copy(sort = it)) }
    // How many are left, asked apart: the list itself comes page by page and does not wait for a count.
    val alone = apart && f.englishAlone && !KidsMode.on
    val here = f.toQuery().scoredHere(Prefs.mdbKey)
    val asked by produceState<Int?>(null, f, env.demo, held.isEmpty(), alone) {
        value = null
        if (!here && (held.isNotEmpty() || alone)) value = try { env.catalog.query(f.toQuery(foreignApart = Prefs.foreignApart).copy(limit = 1)).let { p -> p.total?.takeIf { p.totalExact } } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }
    val count = if (here) list?.takeIf { it.done && it.error == null }?.items?.size else asked
    val clear = { onChange(f.copy(watched = "all", minImdb = null, maxImdb = null, scores = null, genre = if (genre) null else f.genre, decade = if (decade) null else f.decade, language = if (language) null else f.language)) }
    val nav = LocalNav.current
    val rest = { nav.open(Page.Browse(BrowseFilter(type = f.type, title = "International" + when (f.type) { "movie" -> " films"; "series" -> " series"; else -> "" }, preset = app.aurora.touch.library.INTERNATIONAL, sort = f.sort))) }.takeIf { alone }
    if (ruleSheet) ScoreRulesSheet(rules, onDone = { ruleSheet = false; onChange(f.withRules(it)) }) { ruleSheet = false }
    if (windowWide() < 600) { Column { PhoneFilters(sort, parts, held, count?.let { countWords(it, f.type) }, open, { open = it }, clear, rest); ScoreWords(f, reading.takeIf { list?.items?.isEmpty() == true } ?: 0) }; return }
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChipRow(Modifier.weight(1f)) { (held + sort + (parts - held.toSet())).forEach { p -> androidx.compose.runtime.key(p.id) { FilterChip(p, open == p.id) { open = if (it) p.id else null } } } }
            if (held.isNotEmpty()) Box(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) {
                    clear()
                }.semantics { contentDescription = "Clear filters" }.padding(start = 12.dp, end = G.gutter), contentAlignment = Alignment.Center,
            ) { T("Clear", Type.label, color = G.ink, weight = FontWeight.Bold, maxLines = 1) }
        }
        if (held.isNotEmpty() || rest != null) CountLine(count?.let { countWords(it, f.type) }, rest, Modifier.padding(horizontal = G.gutter))
        ScoreWords(f, reading.takeIf { list?.items?.isEmpty() == true } ?: 0)
    }
}

/** How many titles the grid holds. Where it holds English ones alone it says so, and the words after that lead to the rest. */
@Composable
private fun CountLine(count: String?, rest: (() -> Unit)?, modifier: Modifier = Modifier) {
    if (rest == null) { Box(modifier.heightIn(min = 24.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) { count?.let { T(it, Type.meta, maxLines = 1) } }; return }
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        T(if (count == null) "In English." else "$count in English.", Type.meta, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, maxLines = 1)
        Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = rest).semantics(mergeDescendants = true) { contentDescription = "International holds the rest" }, verticalAlignment = Alignment.CenterVertically) {
            T("International holds the rest", Type.meta, color = G.ink, weight = FontWeight.Medium, maxLines = 1)
            Icon(Icons.chevronRight, null, Modifier.padding(start = 2.dp).size(16.dp), tint = G.inkDim)
        }
    }
}

/** A language by its name; a code the device does not know stands as it is. */
private fun tongue(code: String?): String = code?.let { app.aurora.silo.languageName(it).ifBlank { it.uppercase() } }.orEmpty()

/** What the language filter offers: where foreign titles stand [apart], English first, then all of them, then each by name. */
internal fun tonguesOffered(codes: List<String>, apart: Boolean): List<Pair<String?, String>> =
    (if (apart) listOf(null to "English", app.aurora.touch.library.EVERY_LANGUAGE to "All languages") else listOf(null to "All languages")) +
        codes.filter { !apart || it != "en" }.distinct().map { it to tongue(it) }.distinctBy { it.second }.sortedBy { it.second }

/**
 * The same on a phone, where five chips never fitted: the order, and one door to all filters with how many are in force.
 * Those stand under it, each with its cross, and Clear after the last. Nothing is cut at the edge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneFilters(sort: FilterPart<*>, parts: List<FilterPart<*>>, held: List<FilterPart<*>>, count: String?, open: String?, onOpen: (String?) -> Unit, onClear: () -> Unit, rest: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(start = G.gutter, end = G.gutter, bottom = 8.dp)) {
        // The filters used most stand beside the door to all, as many as the line has room for: none is cut, and none makes a line of its own.
        val usual = USUAL.mapNotNull { id -> parts.firstOrNull { it.id == id && !it.held } }
        FillLine(2, 8.dp) {
            FilterChip(sort, open == sort.id) { onOpen(if (it) sort.id else null) }
            Chip(if (held.isEmpty()) "Filters" else "Filters, ${held.size} on", selected = held.isNotEmpty(), opens = true) { onOpen("all") }
            usual.forEach { p -> androidx.compose.runtime.key(p.id) { FilterChip(p, open == p.id) { onOpen(if (it) p.id else null) } } }
        }
        if (held.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            held.forEach { p -> androidx.compose.runtime.key(p.id) { FilterChip(p, open == p.id) { onOpen(if (it) p.id else null) } } }
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClear).semantics { contentDescription = "Clear filters" }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                T("Clear", Type.label, color = G.ink, weight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (held.isNotEmpty() || rest != null) CountLine(count, rest)
    }
    if (open == "all") LowSheet({ onOpen(null) }) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, top = 16.dp, end = 12.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                T("Filters", Type.sheet, Modifier.weight(1f).semantics { heading() })
                if (held.isNotEmpty()) PlainButton("Clear all") { onClear() }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) { parts.forEach { p -> FilterGroup(p) } }
            // The one filled button of the sheet, always in view: what is chosen above it has an outline and a light fill.
            Box(Modifier.fillMaxWidth().height(1.dp).background(G.line))
            WideButton(if (count != null) "Show $count" else "Show titles", primary = true, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) { onOpen(null) }
        }
    }
}

/** The filters a phone shows beside "Filters", the most used first. */
private val USUAL = listOf("genre", "watched")

/** Its first [must] children one after the other, on a second line where they need one; of the rest those that still fit on the last line. */
@Composable
private fun FillLine(must: Int, gap: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(content) { all, c ->
    val step = gap.roundToPx()
    val each = all.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
    val at = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>()
    var x = 0; var y = 0; var high = 0
    for ((i, p) in each.withIndex()) {
        if (x > 0 && x + p.width > c.maxWidth) { if (i >= must) break; x = 0; y += high; high = 0 }
        at += Triple(p, x, y); x += p.width + step; high = maxOf(high, p.height)
    }
    layout(c.maxWidth, y + high) { at.forEach { (p, left, top) -> p.place(left, top) } }
}

/** One filter with all it offers, to pick from in place. */
@Composable
private fun <K> FilterGroup(p: FilterPart<K>) {
    T(p.title, Type.title, Modifier.padding(top = 12.dp).semantics { heading() })
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { p.options.forEach { (k, word) -> Chip(word, selected = k == p.now) { p.pick(k) } } }
}

/** "42 films", "1 series", "7 titles". */
internal fun countWords(n: Int, type: String?): String = "$n " + when (type) { "movie" -> if (n == 1) "film" else "films"; "series" -> "series"; else -> if (n == 1) "title" else "titles" }

/** One filter: what its chip says, what it offers, and what taking it off leaves. */
private class FilterPart<K>(val id: String, val title: String, val word: String, val held: Boolean, val options: List<Pair<K, String>>, val now: K, private val none: K, val pick: (K) -> Unit) { fun off() = pick(none) }

@Composable
private fun <K> FilterChip(p: FilterPart<K>, open: Boolean, onOpen: (Boolean) -> Unit) {
    val roomy = isWide(with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp().value.toInt() }) && windowHigh() >= 480
    Box {
        if (p.held) app.aurora.touch.design.HeldChip(p.word, p::off) { onOpen(true) } else Chip(p.word, opens = true) { onOpen(true) }
        if (roomy) ChoiceMenu(open, p.title, p.options, p.now, p.pick) { onOpen(false) }
    }
    if (!roomy) ChoiceSheet(if (open) p.title else null, p.options, p.now, p.pick) { onOpen(false) }
}

/** The list of a chip, at the chip. A long one stands in two or three columns, all of it in view. */
@Composable
private fun <K> ChoiceMenu(open: Boolean, title: String, options: List<Pair<K, String>>, now: K, onPick: (K) -> Unit, onClose: () -> Unit) {
    val rows = ((windowHigh() - 240) / 48).coerceIn(4, 9)
    val columns = ((options.size + rows - 1) / rows).coerceIn(1, 3)
    val deep = (options.size + columns - 1) / columns
    androidx.compose.material3.DropdownMenu(open, onClose, containerColor = sheetPaper(), border = androidx.compose.foundation.BorderStroke(1.dp, G.line), shape = RoundedCornerShape(G.rPanel)) {
        T(title, Type.sheet, Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() })
        Row(Modifier.padding(horizontal = 8.dp)) {
            options.chunked(deep).forEach { line -> Column(Modifier.width(if (columns == 1) 264.dp else 200.dp)) {
                line.forEach { (k, word) ->
                    val on = k == now
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button) { onPick(k); onClose() }.semantics { selected = on }.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(word, Type.body, Modifier.weight(1f), color = if (on) G.ink else G.inkDim, weight = if (on) FontWeight.SemiBold else null, maxLines = 1)
                        if (on) Icon(Icons.check, null, Modifier.size(20.dp), tint = G.ink)
                    }
                }
            } }
        }
    }
}

/** The lane the letters have to themselves at the right edge. The posters give up what it takes beyond the page's margin. */
internal val LANE = 28.dp

/** How far in from the page's edge a finger finds [LetterStrip]: its lane, and a little of the posters' edge. */
internal const val STRIP = 32

/**
 * The letters of a list sorted A to Z, down its right edge. A finger laid on it and drawn along it names the
 * letter it is over, large beside it, and lets go of the list there. A screen reader moves it as a slider.
 * In a low window every second or third letter is a dot, and the finger still finds them all.
 */
@Composable
internal fun LetterStrip(letters: List<app.aurora.silo.Letter>, now: String?, onPick: (app.aurora.silo.Letter) -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var held by remember(letters) { mutableStateOf<Int?>(null) }
    val at = letters.indexOfFirst { it.letter == now }.coerceAtLeast(0)
    val pick by androidx.compose.runtime.rememberUpdatedState(onPick)
    fun spoken(l: app.aurora.silo.Letter) = if (l.letter == "#") "Numbers and symbols" else l.letter
    BoxWithConstraints(Modifier.width(STRIP.dp).fillMaxHeight().padding(top = 8.dp, bottom = foot(16)), contentAlignment = Alignment.Center) {
        val room = maxHeight
        val each = (room / letters.size).coerceAtMost(24.dp)
        val step = kotlin.math.ceil(14f / each.value.coerceAtLeast(1f)).toInt().coerceAtLeast(1)
        Box(Modifier.width(STRIP.dp).height(each * letters.size).semantics {
            contentDescription = "Jump to a letter"
            stateDescription = spoken(letters[at])
            progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(at.toFloat(), 0f..(letters.size - 1).coerceAtLeast(1).toFloat(), (letters.size - 2).coerceAtLeast(0))
            setProgress { v -> pick(letters[v.toInt().coerceIn(0, letters.lastIndex)]); true }
        }.pointerInput(letters) {
            awaitEachGesture {
                fun over(y: Float) = (y / size.height * letters.size).toInt().coerceIn(0, letters.lastIndex)
                val down = awaitFirstDown()
                down.consume(); held = over(down.position.y); haptic.notch()
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    c.consume()
                    if (!c.pressed) { held?.let { pick(letters[it]) }; break }
                    over(c.position.y).let { if (it != held) { held = it; haptic.notch() } }
                }
                held = null
            }
        }) {
            // The letters are marks on a scale: they keep their size when the text grows, and the held one stands large.
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1f)) {
                Column(Modifier.clearAndSetSemantics {}) { letters.forEachIndexed { i, l ->
                    val on = i == (held ?: at)
                    Box(Modifier.padding(start = STRIP.dp - LANE).width(LANE).height(each), contentAlignment = Alignment.Center) {
                        if (i % step == 0 || on) T(l.letter, Type.caption, color = if (on) G.ink else G.inkDim, weight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                        else if (i % step == step / 2) Box(Modifier.size(4.dp).clip(CircleShape).background(G.muted))
                    }
                } }
                held?.let { i ->
                    Box(Modifier.align(Alignment.TopStart).offset { androidx.compose.ui.unit.IntOffset(-72.dp.roundToPx(), (each * i + each / 2 - 32.dp).roundToPx()) }.requiredSize(64.dp).clip(CircleShape).background(G.surfaceHi).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                        T(letters[i].letter, Type.headline)
                    }
                }
            }
        }
    }
}
