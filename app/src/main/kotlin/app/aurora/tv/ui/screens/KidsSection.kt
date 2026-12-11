package app.aurora.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.QueryRule
import app.aurora.silo.Rules
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.silo.discover.KidsTile
import app.aurora.tv.Graph
import app.aurora.tv.KidsMakers
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.loaderDispatcher
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Where the "See all" tile of a Kids section row goes: the filter the row is the first page of.
 * Kept while the app runs, as the rows are.
 */
object KidsRows {
    private val filters = java.util.concurrent.ConcurrentHashMap<String, BrowseFilter>()
    fun filter(id: String): BrowseFilter? = filters[id]
    fun put(id: String, filter: BrowseFilter) { filters[id] = filter }
}

/** One half of the Kids section, films or series: its makers and its rows. */
class KidsPage(val makers: KidsMakers, val rows: List<HomeSection>)

/**
 * A row the page asks the server for. [filter] is the whole of what the row shows the start of.
 * [extra] rules narrow the row in a way no filter page can: such a row has no grid behind it.
 */
class KidsShelfRow(val id: String, val title: String, val filter: BrowseFilter, val extra: List<QueryRule> = emptyList(), val sectionType: String = "")

/** The server's spelling of the first of [names] it files titles under. */
private fun spelled(genres: List<String>, vararg names: String): String? = names.firstNotNullOfOrNull { n -> genres.firstOrNull { it.equals(n, true) } }

/**
 * The rows of one half of the section, in page order, before any is asked for. A row is left
 * out when the server has no genre or certificate to ask it by.
 */
fun kidsShelfRows(type: String, makers: KidsMakers): List<KidsShelfRow> {
    val films = type == "movie"
    val word = if (films) "Films" else "Series"
    val base = makers.base
    val g = makers.genres
    fun row(id: String, title: String, sort: String, genre: String? = null, preset: app.aurora.silo.discover.KidsPreset = base, extra: List<QueryRule> = emptyList(), kind: String = "") =
        KidsShelfRow("kids-$type-$id", title, BrowseFilter(type = type, genre = genre, sort = sort, title = "Kids: $title", preset = preset.encode()), extra, kind)
    val little = Kids.allowed(KidsLevel.Little, makers.ratings)
    return buildList {
        if (films) {
            add(row("added", "Just Added", "added_at", kind = "recently_added"))
            add(row("released", "Newest Releases", "release_date", kind = "recently_released"))
        } else {
            add(row("aired", "Just Aired on TV", "last_air_date", kind = "recently_released"))
            add(row("episodes", "New Episodes on Your Server", "latest_episode_added", kind = "recently_added"))
            add(row("added", "New Series on Your Server", "added_at", kind = "recently_added"))
        }
        spelled(g, "Animation")?.let { add(row("animated", if (films) "Animated Favourites" else "Cartoon Favourites", "rating_imdb", it)) }
        add(row("live", "Live-Action Family $word", "rating_imdb", preset = base.copy(liveAction = true)))
        if (little.isNotEmpty()) add(row("little", "For Little Ones", "rating_imdb", preset = base.copy(ratings = little)))
        spelled(g, "Adventure", "Action & Adventure")?.let { add(row("adventure", "Adventures", "rating_imdb", it)) }
        spelled(g, "Comedy")?.let { add(row("funny", "Funny $word", "rating_imdb", it)) }
        spelled(g, "Fantasy", "Sci-Fi & Fantasy")?.let { add(row("magic", "Magic and Make-Believe", "rating_imdb", it)) }
        if (films) spelled(g, "Music", "Musical")?.let { add(row("music", "Sing Along", "rating_imdb", it)) }
        add(row("classic", "Classics from Before 2000", "rating_imdb", extra = listOf(Rules.years(1900, 1999))))
    }
}

/**
 * Builds one half of the Kids section. Each row is the first page of a grid, asked of the
 * server, so a library too big to hold in memory still fills every row. The biggest makers
 * get a row each from the titles their tile was found with. Rows under [MIN_ROW] titles are left out.
 */
suspend fun kidsPage(graph: Graph, type: String, foreignApart: Boolean): KidsPage = coroutineScope {
    val makers = graph.kidsBook.makers(type)
    val catalog = graph.catalog
    val gate = Semaphore(5)
    val asked = kidsShelfRows(type, makers).map { r ->
        async {
            gate.withPermit {
                r to runCatching { catalog.query(r.filter.toQuery(foreignApart).let { it.copy(rules = it.rules + r.extra, limit = ROW, skipTotal = true) }).items.take(ROW) }
            }
        }
    }.awaitAll()
    // A server that answered nothing at all is an error to show, not an empty section.
    if (makers.tiles.isEmpty() && asked.isNotEmpty() && asked.all { it.second.isFailure }) throw asked.first().second.exceptionOrNull()!!
    val rows = asked.mapNotNull { (r, got) ->
        val items = got.getOrNull().orEmpty()
        if (items.size < MIN_ROW) return@mapNotNull null
        val whole = r.extra.isEmpty()
        if (whole) KidsRows.put(r.id, r.filter)
        HomeSection(r.id, r.title, r.sectionType, items = items, hasMore = whole && items.size >= MORE_AT)
    }
    val word = if (type == "movie") "Films" else "Series"
    val makerRows = makers.tiles.mapNotNull { t ->
        val items = makers.samples[t.name].orEmpty()
        if (items.size < MAKER_ROW) return@mapNotNull null
        val id = "kids-$type-by-${t.name.lowercase().filter(Char::isLetterOrDigit)}"
        KidsRows.put(id, makerFilter(type, makers, t, word))
        HomeSection(id, t.name, items = items, hasMore = items.size >= MORE_AT)
    }.take(MAKER_ROWS)
    // Fresh rows lead. Then two makers, the page's own rows, and the other makers between them.
    val lead = rows.takeWhile { it.sectionType.isNotEmpty() }
    val rest = rows.drop(lead.size)
    val mixed = buildList {
        addAll(lead); addAll(rest.take(1)); addAll(makerRows.take(2)); addAll(rest.drop(1).take(2)); addAll(makerRows.drop(2).take(2)); addAll(rest.drop(3).take(3)); addAll(makerRows.drop(4)); addAll(rest.drop(6))
    }
    KidsPage(makers, mixed)
}

/** The grid behind one maker's tile: everything it made that the section holds, best first. */
fun makerFilter(type: String, makers: KidsMakers, tile: KidsTile, word: String) =
    BrowseFilter(type = type, sort = "rating_imdb", title = "${tile.name} $word", preset = makers.base.of(tile).encode())

private const val ROW = 24
private const val MIN_ROW = 3
private const val MORE_AT = 10
private const val MAKER_ROW = 4
private const val MAKER_ROWS = 6

/**
 * Kids: every animated, family and children's film and series on the server in one place.
 * Films and Series are its two halves. Each has a strip of makers (Disney, Pixar, Nickelodeon
 * and the rest) and rows to browse. A maker's tile opens everything it made.
 */
@Composable
fun KidsTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var films by rememberSaveable { mutableStateOf(true) }
    // The chip that brought the other half up keeps focus once it shows.
    var switched by remember { mutableStateOf(false) }
    val chip = remember { FocusRequester() }
    val type = if (films) "movie" else "series"
    val word = if (films) "Films" else "Series"
    val apart = graph.settings.foreignApart
    fun memo(t: String) = "kids|$t|${graph.demo}|${graph.store.profile?.id}|$apart|${graph.kids}|${graph.settings.kidsLevel}"
    val memoKey = memo(type)
    val loader = rememberLoader(memoKey, initial = RowsMemo.get<KidsPage>(memoKey)) {
        RowsMemo.get<KidsPage>(memoKey) ?: kidsPage(graph, type, apart).also { RowsMemo.put(memoKey, it) }
    }
    val ready = loader.load is Load.Ready
    // The other half is built while this one is read, so the chip switches at once.
    val otherType = if (films) "series" else "movie"
    val otherKey = memo(otherType)
    LaunchedEffect(otherKey, ready) {
        if (ready && RowsMemo.get<KidsPage>(otherKey) == null) {
            runCatching { withContext(loaderDispatcher) { kidsPage(graph, otherType, apart) } }.onSuccess { RowsMemo.put(otherKey, it) }
        }
    }
    val chips: @Composable () -> Unit = {
        Chip("Films", selected = films, focusRequester = if (films) chip else null) { if (!films) { switched = true; films = true } }
        Chip("Series", selected = !films, focusRequester = if (!films) chip else null) { if (films) { switched = true; films = false } }
    }
    Box(Modifier.fillMaxSize()) {
        when (val l = loader.load) {
            Load.Loading -> RowsSkeleton()
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val page = l.value
                val tiles = page.makers.tiles
                val open: (KidsTile) -> Unit = { nav.go(Route.Browse(makerFilter(type, page.makers, it, word))) }
                if (page.rows.isEmpty()) Column(Modifier.fillMaxSize().padding(top = G.safeTop + 2.dp)) {
                    Row(Modifier.padding(start = G.contentX), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("Kids", Type.page, size = 24.sp, shadow = true); chips()
                    }
                    Gap(h = 48.dp)
                    if (tiles.isEmpty()) EmptyNote(
                        if (films) "No kids films yet" else "No kids series yet",
                        "Animated, family and children's ${if (films) "films" else "series"} on your server show here.",
                        Modifier.padding(start = G.contentX - G.safeX),
                    ) else MakerStrip(tiles, films, null, {}, open)
                    LaunchedEffect(films) { if (switched) { chip.focusSoon(); switched = false } }
                } else key(films) {
                    RowsPage(
                        page.rows, featuredOf(page.rows), "kids:$type", { RowsMemo.clear(); loader.retry() }, pageTitle = "Kids",
                        browse = {
                            chips()
                            ChipRule()
                            Chip("All Kids $word", icon = Icons.grid) {
                                nav.go(Route.Browse(BrowseFilter(type = type, title = "All Kids $word", preset = page.makers.base.encode())))
                            }
                        },
                        strip = if (tiles.isEmpty()) null else { restore, onTile -> MakerStrip(tiles, films, restore, onTile, open) },
                        startFocus = chip.takeIf { switched },
                    )
                    LaunchedEffect(Unit) { kotlinx.coroutines.delay(400); switched = false }
                }
            }
        }
    }
}

/**
 * The makers as a row of tiles. [restore] names the tile Back returns to. [onTile] tells the
 * page which tile focus is on, so the page knows where to come back to.
 */
@Composable
private fun MakerStrip(tiles: List<KidsTile>, films: Boolean, restore: String?, onTile: (String) -> Unit, onOpen: (KidsTile) -> Unit) {
    val back = remember { FocusRequester() }
    val at = remember(tiles) { tiles.indexOfFirst { it.name == restore }.coerceAtLeast(0) }
    val state = rememberLazyListState(at)
    val caption = if (films) "Films" else "Series"
    Column(Modifier.padding(bottom = 16.dp)) {
        RowHeading("Studios and Channels", count = tiles.size)
        LazyRow(state = state, contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 2.dp)) {
            items(tiles, key = { it.name }) { t ->
                BrandCard(
                    t.name, t.tint, caption, if (films) Icons.film else Icons.tv, Modifier.size(172.dp, 86.dp),
                    fr = if (t.name == restore) back else null, nameSize = 20, spoken = "${t.name}, $caption",
                    onFocus = { if (it) onTile(t.name) },
                ) { onOpen(t) }
            }
        }
    }
    LaunchedEffect(restore) { if (restore != null && tiles.any { it.name == restore }) back.focusSoon() }
}
