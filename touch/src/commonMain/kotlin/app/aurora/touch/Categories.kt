package app.aurora.touch

import app.aurora.touch.design.left
import app.aurora.touch.design.melts
import app.aurora.touch.design.Headed
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.SectionTab
import androidx.compose.foundation.background
import app.aurora.touch.design.Chip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.CatalogQuery
import app.aurora.silo.Item
import app.aurora.silo.discover.ListGroup
import app.aurora.silo.discover.ListQueries
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.MicroGenres
import app.aurora.silo.discover.SERIES
import app.aurora.silo.discover.Saga
import app.aurora.silo.discover.Sagas
import app.aurora.silo.discover.TitleList
import app.aurora.touch.design.G
import app.aurora.touch.design.Icons
import androidx.compose.material3.Icon
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.tap
import app.aurora.silo.discover.newDate
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.GRID_PAGE
import app.aurora.touch.library.Shelves
import app.aurora.touch.library.Way
import app.aurora.touch.library.englishOnly
import app.aurora.touch.library.filter
import app.aurora.touch.library.matchesKind
import app.aurora.touch.library.shortDate
import app.aurora.touch.library.sortDescending
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A tile: its name, a small line under it, and the grid it opens. */
private class Tile(val name: String, val tag: String, val filter: BrowseFilter, val form: Form = Form())

/**
 * What a wide tile is told by when nobody reads its name. A library is a whole picture. A genre is a cut of one beside its own colour. A
 * decade, a year and a language stand on their figures or letters ([sign]), a prize on its cup ([mark]).
 */
private class Form(val sign: String? = null, val mark: androidx.compose.ui.graphics.vector.ImageVector? = null, val tint: Long? = null)

/**
 * Every list in the library, Films or Series, grouped, as on the TV: libraries, studios or
 * channels, prizes, the best of each year, Netflix-style categories, genres, decades and
 * languages, then the lists built from your library. Each opens a grid.
 */
@Composable
fun CategoriesScreen(start: String, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    var kind by rememberSaveable { mutableStateOf(if (start == SERIES) SERIES else MOVIES) }
    val type = if (kind == MOVIES) "movie" else "series"
    val word = if (kind == MOVIES) "Films" else "Series"
    val profile = env.store.profile?.id
    val films = kind == MOVIES
    val facets by produceState<app.aurora.silo.Facets?>(null, type, env.demo) { value = runCatching { env.catalog.facets(type) }.getOrNull() }
    val libraries by produceState<List<app.aurora.silo.Library>?>(null, env.demo) {
        value = runCatching { env.catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }.sortedBy { it.sortOrder } }.getOrDefault(emptyList())
    }
    val makers by produceState(emptyList<app.aurora.silo.discover.NetworkTile>(), kind, env.demo, profile) {
        value = runCatching { if (films) Shelves.studios(env.catalog, profile) else Shelves.networks(env.catalog, profile) }.getOrDefault(emptyList())
    }
    val lists = rememberLoad(kind, env.demo, profile, Prefs.foreignApart) { Shelves.discovery(env.catalog, profile, Prefs.foreignApart).let { d -> d to d.lists(kind) } }
    val awards = remember(kind, env.demo) { env.catalog.awards().filter { a -> a.titles.any { it.series == !films } } }
    val years = remember(kind, env.demo) { env.catalog.bestOfYears().filter { a -> a.titles.any { it.series == !films } } }
    val micro = remember(kind, facets) {
        val f = facets ?: return@remember emptyList()
        MicroGenres.available(kind, f.genres).map { s -> s.title to s.items.map { m -> Tile(m.title, word, BrowseFilter(type = type, title = m.title, preset = m.id, sort = m.sort ?: "added_at")) } }
    }
    val server = remember(kind, facets) { facetRows(kind, facets) }
    val libraryTiles = remember(kind, libraries) {
        buildList {
            libraries.orEmpty().forEach { l -> add(Tile(l.name, if (matchesKind(l.type, MOVIES)) "Film library" else "Series library", BrowseFilter(title = l.name, libraryId = l.id))) }
            add(Tile("All films", "Every film", BrowseFilter(type = "movie", title = "All films")))
            add(Tile("All series", "Every series", BrowseFilter(type = "series", title = "All series")))
            add(Tile("Kids and family", word, BrowseFilter(type = type, genre = "Family", title = "Kids and family")))
            add(Tile("Animation", word, BrowseFilter(type = type, genre = "Animation", title = "Animation")))
        }
    }
    SkyBox { Headed("Categories") { Column(Modifier.fillMaxSize()) {
        ChipRow {
            SectionTab("Films", films) { kind = MOVIES }
            SectionTab("Series", !films) { kind = SERIES }
            app.aurora.touch.design.TabLink("Filter everything") { nav.open(Page.Browse(BrowseFilter(type = type, title = "All ${word.lowercase()}"))) }
        }
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(Modifier.weight(1f).fillMaxWidth().melts { list.left() }, list) {
            // Drawn once the server's libraries are in: tiles added in front later would leave the row scrolled past them.
            item(key = "libraries") { if (libraries == null) Spacer(Modifier.height(170.dp)) else TileRow("Libraries", libraryTiles) }
            if (makers.isNotEmpty()) item(key = "makers-$kind") {
                MakerStrip(if (films) "Studios" else "Networks", makers, onAll = { nav.go(if (films) Way.Studios else Way.Networks) }) { nav.open(Page.Brand(it.filter())) }
            }
            // A prize or two would leave a tablet's line bare: they open the row of the years.
            val few = isWide(width) && awards.size in 1..2 && years.isNotEmpty()
            if (few) item(key = "awards-$kind") { AwardsRow("Awards and the best of each year", awards + years) }
            if (!few && awards.isNotEmpty()) item(key = "awards-$kind") { AwardsRow("Awards", awards) }
            if (!few && years.isNotEmpty()) item(key = "years-$kind") { AwardsRow("The best of each year", years) }
            items(micro + server, key = { "server-$kind-${it.first}" }) { (title, tiles) -> TileRow(title, tiles) }
            when (val s = lists.state) {
                Load.Waiting -> item(key = "wait") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Waiting() } }
                is Load.Failed -> item(key = "fail") { Problem(s.message, onRetry = lists::retry) }
                is Load.Done -> {
                    val (d, all) = s.value
                    val groups = all.groupBy { it.group }.toList().filter { makers.isEmpty() || it.first != ListGroup.Services }
                    if (groups.isEmpty()) item(key = "none") { EmptyNote("Nothing here yet", "Add a ${if (films) "film" else "series"} library in Silo to fill this page.") }
                    items(groups, key = { "$kind-${it.first}" }) { (group, lists) ->
                        TileStrip(if (films) group.films else group.series, lists, { it.id }) { list ->
                            ListTile(list, whole = ListQueries.of(list.id, d.library) != null) { nav.open(Page.List(kind, list.id)) }
                        }
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(foot(32))) }
        }
    } } }
}

/** Rows Silo answers for the whole library, whatever its size: genres, decades and original languages. */
private fun facetRows(kind: String, facets: app.aurora.silo.Facets?): List<Pair<String, List<Tile>>> {
    val type = if (kind == MOVIES) "movie" else "series"
    val word = if (kind == MOVIES) "Films" else "Series"
    val rows = mutableListOf<Pair<String, List<Tile>>>()
    facets?.genres?.takeIf { it.isNotEmpty() }?.let { g -> rows += "Genres" to g.mapIndexed { i, it -> Tile(it, word, BrowseFilter(type = type, genre = it, title = "$it $word"), Form(tint = app.aurora.touch.library.genreTint(it, i))) } }
    rows += "Decades" to (2020 downTo 1950 step 10).map { Tile("${it}s", word, BrowseFilter(type = type, decade = it, title = "${it}s $word"), Form(sign = "’${(it % 100).toString().padStart(2, '0')}s")) }
    facets?.originalLanguages?.takeIf { it.size > 1 }?.let { langs ->
        rows += "Languages" to langs.take(24).map { c -> val n = app.aurora.silo.languageName(c).ifBlank { c }; Tile(n, word, BrowseFilter(type = type, language = c, title = "$n $word"), Form(sign = c.uppercase())) }
    }
    return rows
}

/** Each tile's artwork, kept while the app runs, at most four asked at once. */
private object TileArt {
    val found = androidx.compose.runtime.mutableStateMapOf<String, Item?>()
    val gate = Semaphore(4)
}

/** The top title of a tile's grid, asked once. Null until known; a tile with none holds an empty marker. */
@Composable
private fun tileTop(key: String, ask: suspend () -> List<Item>): Pair<Boolean, Item?> {
    val known = TileArt.found.containsKey(key)
    val state by produceState(known to TileArt.found[key], key) {
        if (!known) {
            delay(150)
            val asked = TileArt.gate.withPermit { runCatching { ask() } }
            // No answer is not "none": the tile stays, and asks again next time.
            // Two tiles side by side never wear the same picture while the grid holds another.
            val worn = TileArt.found.values.mapNotNullTo(HashSet()) { it?.id }
            val top = asked.getOrNull()?.let { all -> all.firstOrNull { it.id !in worn && it.backdropUrl != null } ?: all.firstOrNull() }
            if (asked.isSuccess) TileArt.found[key] = top
            value = true to top
        }
    }
    return state
}

@Composable
private fun TileRow(title: String, tiles: List<Tile>) {
    val nav = LocalNav.current
    val env = LocalEnv.current
    // A tile that proved empty steps out: a door to nothing is no door.
    val full = tiles.filterNot { t -> t.artKey(env).let { it in TileArt.found && TileArt.found[it] == null } }
    if (full.isNotEmpty()) TileStrip(title, full, { it.filter.hashCode().toString() + it.name }) { t -> CategoryTile(t) { nav.open(Page.Browse(t.filter)) } }
}

private fun Tile.artKey(env: TouchEnv) = "$filter|${env.demo}|${env.store.profile?.id}"

/** A grid as a wide tile, under the artwork of its top title. */
@Composable
private fun CategoryTile(t: Tile, onClick: () -> Unit) {
    val env = LocalEnv.current
    val (_, top) = tileTop(t.artKey(env)) {
        env.catalog.query(t.filter.toQuery(true).copy(limit = 8, skipTotal = true)).items
    }
    WideTile(t.name, t.tag, top?.backdropUrl ?: top?.posterUrl, form = t.form, onClick = onClick)
}

/** A list as a wide tile: the artwork of its top title, its name and size. */
@Composable
private fun ListTile(list: TitleList, whole: Boolean, onClick: () -> Unit) {
    val art = list.items.firstNotNullOfOrNull { it.backdropUrl ?: it.posterUrl }
    // A list Silo answers holds more on the server than the phone knows of: no count to mislead.
    WideTile(list.title, if (whole) "Whole server" else titlesLabel(list.items.size), art, onClick = onClick)
}

/** Prizes or years as a row: each opens its road. */
@Composable
private fun AwardsRow(title: String, roads: List<Saga>) {
    val nav = LocalNav.current
    TileStrip(title, roads, { it.id }) { r -> AwardTile(r) { nav.open(Page.Saga(r.id)) } }
}

@Composable
private fun AwardTile(road: Saga, onClick: () -> Unit) {
    val env = LocalEnv.current
    val (_, top) = tileTop("award|${road.id}|${env.demo}|${env.store.profile?.id}") {
        // The newest winners sit in a prize's last question; a year's best leads with its best scored.
        val asked = Sagas.queries(road).asReversed().map { if (road.best) it.copy(sort = "rating_imdb") else it }
        asked.firstNotNullOfOrNull { q -> runCatching { env.catalog.query(q.copy(desc = true, limit = 4)).items }.getOrNull()?.takeIf { it.isNotEmpty() } }.orEmpty()
    }
    val line = if (road.best) "${road.titles.size} ${if (road.titles.all { it.series }) "series" else "films"}, the critics' order" else "${road.titles.size} winners, oldest first"
    WideTile(road.name, line, top?.backdropUrl ?: top?.seriesBackdropUrl ?: top?.posterUrl, tint = Color(road.accent), form = if (road.best) Form(sign = Regex("\\d{4}").find(road.name)?.value) else Form(mark = Icons.trophy), onClick = onClick)
}

@Composable
private fun WideTile(name: String, line: String, art: String?, modifier: Modifier = Modifier, tint: Color? = null, form: Form = Form(), onClick: () -> Unit) {
    val env = LocalEnv.current
    val large = grown()
    val told = form.sign != null || form.mark != null
    val cut = form.tint?.let { lerp(Color.Black, G.kind(Color(it)), if (G.ranged) 0.72f else 0.56f) }
    Box(modifier.size(224.dp * large, 126.dp * large).clip(tileShape).background(G.surface).tap("$name, $line", null, onClick)) {
        if (cut != null) {
            Box(Modifier.fillMaxSize().background(cut))
            if (art != null) Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.66f)) {
                // As a genre's door on Films and Series is: its colour, and out of it a picture.
                Art(env.catalog.imageUrl(art) ?: art, name, Modifier.fillMaxSize(), placeholder = Color.Transparent)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to cut, 0.5f to cut.copy(alpha = 0.35f), 1f to cut.copy(alpha = 0f))))
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to cut.copy(alpha = 0f), 1f to cut.copy(alpha = 0.86f))))
        } else {
            if (art != null) Art(env.catalog.imageUrl(art) ?: art, name, Modifier.fillMaxSize())
            // Behind figures or a cup the picture stands back.
            val over = (tint?.let { lerp(Color.Black, it, 0.36f) } ?: Color.Black).copy(alpha = if (told) 0.56f else if (tint != null) 0.18f else 0.13f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.2f to over, 1f to Color(0xE6000000))))
        }
        val light = lerp(tint ?: Color.White, Color.White, 0.72f)
        // Figures are a picture here: they keep to their tile at any size of letters.
        if (form.sign != null) T(form.sign, Type.display, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp), color = light, size = (40f * large / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, maxLines = 1, shadow = true)
        else if (form.mark != null) Icon(form.mark, null, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp).size(40.dp), tint = light)
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            // One face for the name of every tile on the page: studios, libraries, prizes and lists.
            T(app.aurora.silo.look.RowNames.plain(name), Type.tile, color = Color.White, maxLines = 2, shadow = true)
            T(line, Type.caption, color = Color(0xCCFFFFFF), maxLines = 1)
        }
    }
}

private fun titlesLabel(n: Int) = if (n == 1) "1 title" else "$n titles"

/** One list as a grid. "Best for you" keeps the recommender's order; a list Silo answers sorts across the whole server. */
@Composable
fun ListScreen(kind: String, id: String, width: Int) {
    val env = LocalEnv.current
    val profile = env.store.profile?.id
    val load = rememberLoad(kind, id, env.demo, profile, Prefs.foreignApart) { Shelves.discovery(env.catalog, profile, Prefs.foreignApart) }
    var sort by rememberSaveable(id) { mutableStateOf("foryou") }
    var choosing by remember { mutableStateOf(false) }
    val title = (load.state as? Load.Done)?.value?.list(kind, id)?.title?.let(app.aurora.silo.look.RowNames::plain).orEmpty()
    SkyBox { Headed(title) { app.aurora.touch.design.Arrive(load.state, { it::class }) { s -> Column(Modifier.fillMaxSize()) {
        when (s) {
            Load.Waiting -> Waiting(bones = app.aurora.touch.design.Bones.Grid)
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> {
                val d = s.value
                val list = d.list(kind, id)
                if (list == null) { EmptyNote("This list is empty now", "Its titles may have left the server."); return@Column }
                val sorts = listOf("foryou" to "Best for you", "new" to if (kind == MOVIES) "Newest" else "Latest episode", "added" to "Recently added",
                    "title" to "A to Z", "imdb" to "IMDb score", "tmdb" to "TMDB score")
                val asked = remember(id, d) { ListQueries.of(id, d.library, true) }
                val field = when (sort) {
                    "new" -> if (kind == MOVIES) "release_date" else "last_air_date"
                    "added" -> "added_at"; "title" -> "title"; "imdb" -> "rating_imdb"; "tmdb" -> "rating_tmdb"
                    else -> null
                }
                val pager = remember(id, sort, env.demo, profile) {
                    if (asked != null && field != null) {
                        val q = CatalogQuery(type = if (kind == MOVIES) "movie" else "series", rules = asked.all, anyOf = asked.any, sort = field, desc = sortDescending(field), limit = GRID_PAGE, skipTotal = true)
                        Pager { cursor -> val p = env.catalog.query(q.copy(cursor = cursor)); p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true } }
                    } else Pager.of(when (sort) {
                        "new" -> list.items.sortedByDescending { it.newDate ?: "" }
                        "added" -> list.items.sortedByDescending { it.addedAt ?: "" }
                        "title" -> list.items.sortedBy { it.title.removePrefix("The ").lowercase() }
                        "imdb" -> list.items.sortedByDescending { it.ratingImdb ?: 0.0 }
                        "tmdb" -> list.items.sortedByDescending { it.ratingTmdb ?: 0.0 }
                        else -> list.items
                    })
                }
                Column(Modifier.padding(horizontal = G.gutter)) {
                    listOfNotNull(if (asked != null) "Whole server" else titlesLabel(list.items.size), list.blurb).joinToString("  ·  ").let { T(it, Type.meta, color = G.inkDim, maxLines = 2) }
                }
                Row(Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) {
                    Chip("Sort: " + (sorts.firstOrNull { it.first == sort }?.second ?: ""), opens = true) { choosing = true }
                }
                PagedGrid(pager, width, rememberLazyGridState(), caption = { listCaption(it, sort, d) })
                ChoiceSheet(if (choosing) "Sort by" else null, sorts, sort, { sort = it }) { choosing = false }
            }
        }
    } } } }
}

private fun listCaption(item: Item, sort: String, d: app.aurora.touch.library.Discovery): String? = when (sort) {
    "foryou" -> d.taste.match(item)?.let { "$it% match" } ?: if (item.played) "Watched" else null
    "new" -> item.newDate?.let(::shortDate)
    "added" -> item.addedAt?.let { "Added " + shortDate(it) }
    "imdb" -> item.ratingImdb?.let { "$it IMDb" }
    "tmdb" -> item.ratingTmdb?.let { "$it TMDB" }
    else -> null
}
