package app.aurora.touch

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
        fun of(items: List<Item>) = Pager { items to null }
    }
}

/** A Home row in full. */
@Composable
fun RowScreen(sectionId: String, name: String, width: Int) {
    val env = LocalEnv.current
    val pager = remember(sectionId) {
        Pager { cursor ->
            val p = env.catalog.browse(BrowseQuery(source = "section", sectionId = sectionId, sort = null, cursor = cursor, limit = 100))
            p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
        }
    }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar(name)
        PagedGrid(pager, width, rememberLazyGridState())
    } }
}

/**
 * Posters in a grid, more loading near the end. [caption] adds a line under each title: a score,
 * a date, a share watched. [empty] is the heading and line an empty grid shows.
 */
@Composable
fun PagedGrid(
    pager: Pager, width: Int, state: LazyGridState, header: (@Composable () -> Unit)? = null,
    caption: ((Item) -> String?)? = null, empty: Pair<String, String> = "Nothing here" to "Silo returned no titles.",
    actions: ((Item) -> List<Pair<String, () -> Unit>>)? = null,
) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(pager) { if (pager.items.isEmpty()) pager.more() }
    LaunchedEffect(pager, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= state.layoutInfo.totalItemsCount - 12) pager.more()
        }
    }
    if (pager.items.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            header?.invoke()
            when {
                pager.error != null -> Problem(pager.error!!, onRetry = { scope.launch { pager.more() } })
                pager.done -> EmptyNote(empty.first, empty.second)
                else -> Waiting()
            }
        }
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(posterColumns(width)), state = state, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24)),
        horizontalArrangement = Arrangement.spacedBy(G.cardGap), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        // The grid's own actions (Remove from history) join the card's menu.
        items(if (actions != null) pager.items else Changed.left(pager.items, false), key = { it.id }) { item ->
            Column {
                PosterCard(item, env.catalog, onHold = { CardMenu.open(item, extra = actions?.invoke(item).orEmpty()) }, modifier = Modifier.animateItem()) { nav.open(Page.Title(item.detailTarget, item.title)) }
                caption?.invoke(item)?.let { T(it, Type.caption, Modifier.padding(start = 2.dp), color = G.muted, maxLines = 1) }
            }
        }
        pager.error?.let { e -> item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(e, Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
                Gap(h = 10.dp)
                app.aurora.touch.design.PillButton("Try again", onClick = { scope.launch { pager.more() } })
            }
        } }
        if (pager.busy && pager.items.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Waiting(Modifier.height(72.dp)) }
    }
}

/** An empty page: a heading and one line under it, centred. */
@Composable
fun EmptyNote(head: String, line: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 420.dp)) {
            T(head, Type.headline, align = androidx.compose.ui.text.style.TextAlign.Center)
            Gap(h = 8.dp)
            T(line, Type.body, color = G.inkDim, align = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

/** A chip as the TV draws them: white when chosen, a faint fill otherwise, with a chevron when it opens a list. */
@Composable
fun Chip(label: String, selected: Boolean = false, opens: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.heightIn(min = 36.dp).clip(shape).background(if (selected) G.ink else Color(0x1FFFFFFF)).border(1.dp, if (selected) Color.Transparent else Color(0x1FFFFFFF), shape)
            .clickable(role = Role.Button, onClick = onClick).semantics { this.selected = selected; contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(label, Type.meta, color = if (selected) Color.Black else G.ink, weight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        if (opens) { Gap(w = 4.dp); Icon(Icons.Filled.ExpandMore, null, Modifier.size(16.dp), tint = if (selected) Color.Black else G.ink) }
    }
}

/** A list to pick one from, rising from the bottom, as the TV's option panel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <K> ChoiceSheet(title: String?, options: List<Pair<K, String>>, current: K?, onPick: (K) -> Unit, onClose: () -> Unit) {
    if (title == null) return
    ModalBottomSheet(onDismissRequest = onClose, containerColor = G.surface) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
            T(title, Type.title, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                items(options, key = { it.second }) { (k, label) ->
                    val on = k == current
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { onPick(k); onClose() }.semantics { selected = on }.padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(label, Type.body, Modifier.weight(1f), color = if (on) G.ink else G.inkDim, weight = if (on) FontWeight.SemiBold else null)
                        if (on) Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = G.accent)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * A grid of titles under a filter, as the TV's browse page: its name, then Sort, Watched, Score,
 * Genre and Decade as chips that each open a list. A filter chip that is on reads as what it holds.
 */
@Composable
fun BrowseScreen(initial: BrowseFilter, width: Int) {
    val env = LocalEnv.current
    var f by remember(initial) { mutableStateOf(initial) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val facets = rememberLoad(f.type, env.demo) { env.catalog.facets(f.type?.takeIf { it != "video" }) }
    val pager = remember(f, env.demo) {
        Pager { cursor ->
            val p = env.catalog.query(f.toQuery(foreignApart = true).copy(cursor = cursor))
            p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
        }
    }
    val sortName = SORTS.firstOrNull { it.first == f.sort }?.second ?: "Added to server"
    val watchedNames = listOf("all" to "Any", "unwatched" to "Not watched", "inprogress" to "In progress", "watched" to "Watched")
    val genres = (facets.state as? Load.Done)?.value?.genres.orEmpty()
    val scoreName = SCORE_RANGES.firstOrNull { it.first == f.minImdb && it.second == f.maxImdb }?.third ?: "Any score"
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar(f.title ?: "Browse")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Sort: $sortName", opens = true) { open = "sort" }
            Chip(if (f.watched == "all") "Watched" else watchedNames.first { it.first == f.watched }.second, selected = f.watched != "all", opens = true) { open = "watched" }
            Chip(if (f.minImdb == null && f.maxImdb == null) "IMDb score" else "IMDb $scoreName", selected = f.minImdb != null || f.maxImdb != null, opens = true) { open = "score" }
            if (genres.isNotEmpty() && initial.genre == null) Chip(f.genre ?: "Genre", selected = f.genre != null, opens = true) { open = "genre" }
            if (initial.decade == null) Chip(f.decade?.let { "${it}s" } ?: "Decade", selected = f.decade != null, opens = true) { open = "decade" }
        }
        PagedGrid(pager, width, rememberLazyGridState(), caption = { gridCaption(it, f.sort) },
            empty = "Nothing matches" to "No titles on your server fit these filters. Take one off to see more.")
    } }
    ChoiceSheet(if (open == "sort") "Sort by" else null, SORTS, f.sort, { f = f.copy(sort = it) }) { open = null }
    ChoiceSheet(if (open == "watched") "Watched" else null, watchedNames, f.watched, { f = f.copy(watched = it) }) { open = null }
    ChoiceSheet(if (open == "score") "IMDb score" else null, SCORE_RANGES.map { (it.first to it.second) to it.third }, f.minImdb to f.maxImdb,
        { (a, b) -> f = f.copy(minImdb = a, maxImdb = b) }) { open = null }
    ChoiceSheet(if (open == "genre") "Genre" else null, listOf<String?>(null).map { it to "Every genre" } + genres.map { it to it }, f.genre, { f = f.copy(genre = it) }) { open = null }
    ChoiceSheet(if (open == "decade") "Decade" else null, listOf<Int?>(null).map { it to "Every decade" } + (2020 downTo 1920 step 10).map { it to "${it}s" }, f.decade, { f = f.copy(decade = it) }) { open = null }
}
