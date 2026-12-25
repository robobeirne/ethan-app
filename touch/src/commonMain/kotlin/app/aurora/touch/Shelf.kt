package app.aurora.touch

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import app.aurora.touch.design.left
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
import androidx.compose.foundation.clickable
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
        if (busy || fixed) return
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
    actions: ((Item) -> List<Pair<String, () -> Unit>>)? = null, lead: String? = null, aside: (@Composable () -> Unit)? = null, dots: Boolean = false, cell: Cell? = null,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(pager) { if (pager.items.isEmpty()) pager.more() }
    LaunchedEffect(pager, Fresh.round) { if (pager.round != Fresh.round) pager.again() }
    LaunchedEffect(pager, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= state.layoutInfo.totalItemsCount - 12) pager.more()
        }
    }
    ToTop { state.animateScrollToItem(0) }
    val paned = width >= PANE
    val shown = if (actions != null) pager.items else Changed.left(pager.items, false)
    val first = shown.firstOrNull().takeIf { paned && lead != null }
    val side = first != null || (paned && aside != null)
    val pane = if (first != null && shown.size == 1) 560 else (width * 0.3f).toInt().coerceIn(280, 400)
    Row(Modifier.fillMaxSize()) {
        if (side) Column(Modifier.width(pane.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = G.gutter, top = 8.dp, bottom = foot(24))) {
            if (first != null) LeadTitle(lead!!, first, caption?.invoke(first), actions?.invoke(first).orEmpty()) else aside?.invoke()
        }
        Grid(pager, shown.drop(if (first != null) 1 else 0), if (side) width - pane else width, state, if (side || aside == null) header else ({ Column(Modifier.fillMaxWidth()) { if (!paned) aside(); header?.invoke() } }),
            caption, empty, actions, dots, first != null, cell) { scope.launch { pager.more() } }
    }
}

@Composable
private fun Grid(
    pager: Pager, shown: List<Item>, width: Int, state: LazyGridState, header: (@Composable () -> Unit)?, caption: ((Item) -> String?)?, empty: Pair<String, String>,
    actions: ((Item) -> List<Pair<String, () -> Unit>>)?, dots: Boolean, led: Boolean, cell: Cell?, retry: () -> Unit,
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
            // In a low window, a phone on its side, a whole poster and its name fit between the head and the foot.
            seen < 480 -> maxOf(base, kotlin.math.ceil((width - 48f) / ((seen - 172f) / 1.5f + 8f)).toInt())
            // A short list on a tablet takes larger posters until they fill the window.
            pager.done && isWide(width) && header == null -> fillingColumns(shown.size, width, seen - 172, base).let { c -> if (c == base) evenColumns(base, shown.size) else c }
            pager.done -> evenColumns(base, shown.size)
            else -> base
        }
    }
    LazyVerticalGrid(
        GridCells.Fixed(columns), state = state, modifier = Modifier.fillMaxSize().melts { state.left() },
        contentPadding = PaddingValues(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24)),
        horizontalArrangement = Arrangement.spacedBy(cell?.gap ?: G.cardGap), verticalArrangement = Arrangement.spacedBy(cell?.gap ?: 16.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        // The grid's own actions (Remove from history) join the card's menu.
        items(shown, key = { it.id }) { item ->
            if (cell != null) Box(Modifier.animateItem()) { cell.draw(item) }
            else CompositionLocalProvider(LocalDots provides dots) {
                PosterCard(item, env.catalog, onHold = { CardMenu.open(item, extra = actions?.invoke(item).orEmpty()) }, modifier = Modifier.animateItem(), line = caption?.invoke(item)) { nav.open(Page.Title(item.detailTarget, item.title)) }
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
private fun LeadTitle(head: String, item: Item, line: String?, actions: List<Pair<String, () -> Unit>>) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val lift = rememberLift(item)
    val name = item.seriesTitle?.takeIf { item.isEpisode } ?: item.title
    val open = { nav.open(Page.Title(item.detailTarget, item.title)) }
    val menu = { CardMenu.open(item, extra = actions) }
    T(head, Type.lead, Modifier.semantics { heading() })
    Gap(h = 12.dp)
    Column(Modifier.fillMaxWidth().lifts(lift).tap(listOfNotNull(name, line).joinToString(", "), menu, onTap = open)) {
        Lifted(lift, Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(G.surface, RoundedCornerShape(G.rPanel)), RoundedCornerShape(G.rPanel)) {
            app.aurora.touch.design.HeroArt(env.catalog.imageUrl((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl), name, Modifier.fillMaxSize(),
                androidx.compose.ui.geometry.Rect(0.25f, 0.2f, 0.75f, 0.7f), app.aurora.touch.design.Melt(), grey = G.mono)
            item.progress?.let { app.aurora.touch.design.ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth()) }
        }
        Gap(h = 12.dp)
        T(name, Type.page, maxLines = 2)
        if (item.isEpisode) T(listOfNotNull(item.episodeLabel, item.title).joinToString("  "), Type.label, maxLines = 2)
        if (line != null) T(line, Type.meta, maxLines = 1)
        Gap(h = 8.dp)
        app.aurora.touch.design.FactsLine(item)
        item.overview?.takeIf { it.isNotBlank() && !(Prefs.hidePlots && !item.played) }?.let { Gap(h = 12.dp); T(it, Type.body, maxLines = 5) }
    }
    Gap(h = 16.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PillButton(if (item.progress != null) "Resume" else "Play", Icons.play, primary = true, onClick = { if (env.demo) open() else env.play(item, PlayRequest(item.playTarget)) })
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
fun <K> ChoiceSheet(title: String?, options: List<Pair<K, String>>, current: K?, onPick: (K) -> Unit, icon: ((K) -> androidx.compose.ui.graphics.vector.ImageVector?)? = null, onClose: () -> Unit) {
    if (title == null) return
    LowSheet(onClose, androidx.compose.material3.rememberModalBottomSheetState()) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            T(title.substringBefore('\n'), Type.lead, Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = if ('\n' in title) 0.dp else 8.dp).semantics { heading() }, maxLines = 3)
            if ('\n' in title) T(title.substringAfter('\n'), Type.meta, Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(options, key = { it.second }) { (k, label) ->
                    val on = k == current
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { onPick(k); onClose() }.semantics { selected = on }.padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        icon?.invoke(k)?.let { Icon(it, null, Modifier.size(24.dp), tint = G.ink); app.aurora.touch.design.Gap(w = 16.dp) }
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            T(label.substringBefore('\n'), Type.body, color = if (on) G.ink else G.inkDim, weight = if (on) FontWeight.SemiBold else null)
                            if ('\n' in label) T(label.substringAfter('\n'), Type.caption, color = G.muted)
                        }
                        if (on) Icon(Icons.check, null, Modifier.size(20.dp), tint = G.accent)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** A page's filters, kept in words, so a page come back to is filtered as it was. */
private val FilterSaver = androidx.compose.runtime.saveable.Saver<BrowseFilter, String>({ kotlinx.serialization.json.Json.encodeToString(BrowseFilter.serializer(), it) }, { kotlinx.serialization.json.Json.decodeFromString(BrowseFilter.serializer(), it) })

/**
 * A grid of titles under a filter, as the TV's browse page: its name, then Sort, Watched, Score,
 * Genre and Decade as chips that each open a list. A filter chip that is on reads as what it holds.
 */
@Composable
fun BrowseScreen(initial: BrowseFilter, width: Int) {
    val env = LocalEnv.current
    var f by rememberSaveable(initial, stateSaver = FilterSaver) { mutableStateOf(initial) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val facets = rememberLoad(f.type, env.demo) { env.catalog.facets(f.type?.takeIf { it != "video" }) }
    val asked = f
    val pager = rememberPager("browse", f, env.demo, env.store.profile?.id) { cursor ->
        val p = env.catalog.query(asked.toQuery(foreignApart = true).copy(cursor = cursor))
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
    }
    val sortName = SORTS.firstOrNull { it.first == f.sort }?.second ?: "Added to server"
    val watchedNames = listOf("all" to "Any", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched")
    val genres = (facets.state as? Load.Done)?.value?.genres.orEmpty()
    val scoreName = SCORE_RANGES.firstOrNull { it.first == f.minImdb && it.second == f.maxImdb }?.third ?: "Any score"
    SkyBox { Headed(app.aurora.silo.look.RowNames.plain(f.title ?: "Browse")) { Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(bottom = 8.dp)) {
            Chip("Sort: $sortName", opens = true) { open = "sort" }
            Chip(if (f.watched == "all") "Watched" else watchedNames.first { it.first == f.watched }.second, selected = f.watched != "all", opens = true) { open = "watched" }
            Chip(if (f.minImdb == null && f.maxImdb == null) "IMDb score" else "IMDb $scoreName", selected = f.minImdb != null || f.maxImdb != null, opens = true) { open = "score" }
            if (genres.isNotEmpty() && initial.genre == null) Chip(f.genre ?: "Genre", selected = f.genre != null, opens = true) { open = "genre" }
            if (initial.decade == null) Chip(f.decade?.let { "${it}s" } ?: "Decade", selected = f.decade != null, opens = true) { open = "decade" }
        }
        PagedGrid(pager, width, rememberLazyGridState(), caption = { gridCaption(it, f.sort) },
            empty = "Nothing matches" to "No titles on your server fit these filters. Take one off to see more.")
    } } }
    ChoiceSheet(if (open == "sort") "Sort by" else null, SORTS, f.sort, { f = f.copy(sort = it) }) { open = null }
    ChoiceSheet(if (open == "watched") "Watched" else null, watchedNames, f.watched, { f = f.copy(watched = it) }) { open = null }
    ChoiceSheet(if (open == "score") "IMDb score" else null, SCORE_RANGES.map { (it.first to it.second) to it.third }, f.minImdb to f.maxImdb,
        { (a, b) -> f = f.copy(minImdb = a, maxImdb = b) }) { open = null }
    ChoiceSheet(if (open == "genre") "Genre" else null, listOf<String?>(null).map { it to "Every genre" } + genres.map { it to it }, f.genre, { f = f.copy(genre = it) }) { open = null }
    ChoiceSheet(if (open == "decade") "Decade" else null, listOf<Int?>(null).map { it to "Every decade" } + (2020 downTo 1920 step 10).map { it to "${it}s" }, f.decade, { f = f.copy(decade = it) }) { open = null }
}
