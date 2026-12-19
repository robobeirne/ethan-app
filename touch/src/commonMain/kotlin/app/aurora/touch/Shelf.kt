package app.aurora.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.BrowseQuery
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The orders the Films and Series pages offer, as Silo names them. */
enum class Order(val label: String, val sort: String, val desc: Boolean) {
    Added("Recently added", "added_at", true),
    Title("A to Z", "title", false),
    Released("Newest", "release_date", true),
    Rated("Top rated", "rating_imdb", true),
}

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
}

/** Films or Series: every title of that kind, in the order picked. */
@Composable
fun ShelfScreen(type: String, width: Int) {
    val env = LocalEnv.current
    var order by rememberSaveable(type) { mutableStateOf(Order.Added) }
    val pager = remember(type, order, env.demo, env.store.profile?.id) {
        Pager { cursor ->
            val p = env.catalog.query(CatalogQuery(type = type, sort = order.sort, desc = order.desc, cursor = cursor, limit = 60, skipTotal = true))
            p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
        }
    }
    app.aurora.touch.design.SkyBox { Column(Modifier.fillMaxSize()) {
        app.aurora.touch.design.T(
            if (type == "movie") "Films" else "Series", app.aurora.touch.design.Type.page,
            Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 16.dp, top = 12.dp, end = 16.dp),
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Order.entries.forEach { o -> FilterChip(selected = o == order, onClick = { order = o }, label = { Text(o.label) }) }
        }
        PagedGrid(pager, width, rememberLazyGridState())
    } }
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
    Column(Modifier.fillMaxSize()) {
        BackBar(name)
        PagedGrid(pager, width, rememberLazyGridState())
    }
}

@Composable
fun PagedGrid(pager: Pager, width: Int, state: LazyGridState, header: (@Composable () -> Unit)? = null) {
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
        when {
            pager.error != null -> Problem(pager.error!!, onRetry = { scope.launch { pager.more() } })
            pager.done -> Problem("No titles here.")
            else -> Waiting()
        }
        return
    }
    LazyVerticalGrid(
        GridCells.Fixed(posterColumns(width)), state = state, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        items(pager.items, key = { it.id }) { item -> PosterCard(item, env.catalog) { nav.open(Page.Title(item.detailTarget, item.title)) } }
        pager.error?.let { e -> item(span = { GridItemSpan(maxLineSpan) }) { Text(e, color = MaterialTheme.colorScheme.error) } }
    }
}
