package app.ethan.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.ethan.silo.Item
import app.ethan.silo.discover.ListGroup
import app.ethan.silo.discover.MOVIES
import app.ethan.silo.discover.SERIES
import app.ethan.silo.discover.TitleList
import app.ethan.silo.discover.newDate
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.EmptyNote
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.nav.BrowseFilter
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.launch
import app.ethan.tv.ui.components.OptionPanel

/**
 * Every list in the library, Films or Series, grouped: channels and studios,
 * genres, stories, countries, critics, decades and more. Each opens a grid.
 */
@Composable
fun CategoriesTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var kind by rememberSaveable { mutableStateOf(MOVIES) }
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) { graph.discovery() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var jump by remember { mutableStateOf(false) }
    val groups = (loader.load as? Load.Ready)?.value?.lists(kind)?.groupBy { it.group }?.toList().orEmpty()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
        T("Categories", Type.headline, Modifier.padding(start = G.contentX, bottom = 10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 8.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Films", selected = kind == MOVIES) { kind = MOVIES }
            Chip("Series", selected = kind == SERIES) { kind = SERIES }
            // Long pages: jump straight to Genres, Decades or Countries.
            if (groups.size > 2) Chip("Jump to", icon = Icons.chevronDown) { jump = true }
            Chip("Filter everything", icon = Icons.grid) { nav.go(Route.Browse(BrowseFilter.decode(graph.settings.browseFilter) ?: BrowseFilter())) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val l = loader.load) {
                // Libraries come straight from Silo, so they work while the lists below are still being built.
                Load.Loading -> Column(Modifier.fillMaxSize().padding(top = 6.dp)) {
                    LibrariesRow(kind)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Centered { Column(horizontalAlignment = Alignment.CenterHorizontally) { Spinner(36.dp); Gap(h = 16.dp); LibraryProgress() } }
                    }
                }
                is Load.Failed -> Column(Modifier.fillMaxSize().padding(top = 6.dp)) {
                    LibrariesRow(kind)
                    Box(Modifier.weight(1f).fillMaxWidth()) { Centered { ErrorPanel(l.error, loader::retry) } }
                }
                is Load.Ready -> {
                    LazyColumn(state = listState, contentPadding = PaddingValues(top = 6.dp, bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        item(key = "libraries") { LibrariesRow(kind) }
                        if (groups.isEmpty()) item(key = "empty") {
                            EmptyNote("Nothing here yet", "Add a ${if (kind == MOVIES) "film" else "series"} library in Silo to fill this page.", Modifier.padding(start = G.contentX - G.safeX))
                        }
                        items(groups, key = { "$kind-${it.first}" }) { (group, lists) ->
                            Column {
                                Row(Modifier.padding(start = G.contentX, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                                    T(group.label(kind), Type.title)
                                    Gap(w = 10.dp)
                                    T("${lists.size}", Type.meta, Modifier.padding(bottom = 2.dp))
                                }
                                LazyRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                                    items(lists, key = { it.id }) { list -> ListTile(list) { nav.go(Route.Lists(kind, list.id)) } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    OptionPanel(if (jump) "Jump to" else null, groups.mapIndexed { i, (g, _) -> i.toString() to g.label(kind) }, null, onPick = { v ->
        scope.launch { listState.scrollToItem(v.toInt() + 1) }
    }) { jump = false }
    }
}

/**
 * Quick ways in, as the Silo web app has them: every Silo library (Movies - 4K,
 * Anime, Kids and so on), then all films, all series and family picks. Each
 * opens a server-paged grid, so none of them waits for the whole library.
 */
@Composable
private fun LibrariesRow(kind: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val libs = rememberLoader("libraries" to graph.demo) {
        graph.catalog.libraries().filter { matchesKind(it.type, MOVIES) || matchesKind(it.type, SERIES) }.sortedBy { it.sortOrder }
    }
    val type = if (kind == MOVIES) "movie" else "series"
    val word = if (kind == MOVIES) "Films" else "Series"
    val tiles = buildList {
        (libs.load as? Load.Ready)?.value?.forEach { l ->
            add(Triple(l.name, if (matchesKind(l.type, MOVIES)) "Films" else "Series", BrowseFilter(title = l.name, libraryId = l.id)))
        }
        add(Triple("All films", "Everything", BrowseFilter(type = "movie", title = "All films")))
        add(Triple("All series", "Everything", BrowseFilter(type = "series", title = "All series")))
        add(Triple("Kids and family", word, BrowseFilter(type = type, genre = "Family", title = "Kids and family")))
        add(Triple("Animation", word, BrowseFilter(type = type, genre = "Animation", title = "Animation")))
    }
    Column {
        Row(Modifier.padding(start = G.contentX, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
            T("Libraries", Type.title)
            Gap(w = 10.dp)
            T(if (libs.load is Load.Loading) "Loading" else "${tiles.size}", Type.meta, Modifier.padding(bottom = 2.dp))
        }
        // Drawn once the library list is in: tiles added in front later would leave the row scrolled past them.
        if (libs.load is Load.Loading) Box(Modifier.fillMaxWidth().height(153.dp))
        else LazyRow(contentPadding = PaddingValues(horizontal = G.contentX), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
            items(tiles, key = { it.third.encode() }) { (name, tag, filter) -> LibraryTile(name, tag, filter) { nav.go(Route.Browse(filter)) } }
        }
    }
}

/** A library as a wide tile, with the artwork of its newest title. */
@Composable
private fun LibraryTile(name: String, tag: String, filter: BrowseFilter, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val art = rememberLoader("lib-art" to filter.encode() to graph.demo) {
        runCatching { graph.catalog.query(filter.toQuery().copy(limit = 1)).items.firstOrNull() }.getOrNull()
    }
    val top = (art.load as? Load.Ready)?.value
    val url = top?.backdropUrl ?: top?.posterUrl
    Focusable(onClick, Modifier.size(272.dp, 153.dp), scale = 1.04f, label = name) {
        Box(Modifier.fillMaxSize().background(G.surface))
        if (url != null) Art(graph.catalog.imageUrl(url) ?: url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x22000000), 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            T(name, Type.label, color = Color.White, weight = FontWeight.Bold, maxLines = 2)
            T(tag, Type.caption, color = Color(0xCCFFFFFF))
        }
    }
}

/** A list as a wide tile: the artwork of its top title, its name and size. */
@Composable
private fun ListTile(list: TitleList, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val art = list.items.firstNotNullOfOrNull { it.backdropUrl ?: it.posterUrl }
    Focusable(onClick, Modifier.size(272.dp, 153.dp), scale = 1.04f, label = list.title) {
        Art(graph.catalog.imageUrl(art) ?: art, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x22000000), 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            T(list.title, Type.label, color = Color.White, weight = FontWeight.Bold, maxLines = 2)
            T(titlesLabel(list.items.size), Type.caption, color = Color(0xCCFFFFFF))
        }
    }
}

/** One list as a grid. "For you" keeps the recommender's order. */
@Composable
fun ListScreen(kind: String, id: String) {
    val graph = LocalGraph.current
    val loader = rememberLoader(Triple(kind, id, graph.demo)) { graph.discovery() }
    var sort by rememberSaveable(id) { mutableStateOf("foryou") }
    val fr = remember { FocusRequester() }
    when (val l = loader.load) {
        Load.Loading -> Centered { Spinner(36.dp) }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            val d = l.value
            val list = d.list(kind, id)
            if (list == null) { Centered { EmptyNote("This list is empty now", "Its titles may have left the server.") }; return }
            val sorts = listOf(
                "foryou" to "Best for you",
                "new" to if (kind == MOVIES) "Newest" else "Latest episode",
                "added" to "Recently added",
                "title" to "A to Z",
                "imdb" to "IMDb score",
                "critics" to "Tomatometer",
            )
            val items: List<Item> = when (sort) {
                "new" -> list.items.sortedByDescending { it.newDate ?: "" }
                "added" -> list.items.sortedByDescending { it.addedAt ?: "" }
                "title" -> list.items.sortedBy { it.title.removePrefix("The ").lowercase() }
                "imdb" -> list.items.sortedByDescending { it.ratingImdb ?: 0.0 }
                "critics" -> list.items.sortedByDescending { it.ratingRtCritic ?: -1 }
                else -> list.items
            }
            Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
                Row(Modifier.padding(start = G.contentX, bottom = 10.dp, end = G.safeX), verticalAlignment = Alignment.Bottom) {
                    T(list.title, Type.headline, maxLines = 1)
                    Gap(w = 12.dp)
                    T(listOfNotNull(titlesLabel(list.items.size), list.blurb).joinToString("  ·  "), Type.meta, Modifier.padding(bottom = 4.dp), maxLines = 1)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 6.dp).focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sorts.forEach { (k, label) -> Chip(label, selected = sort == k, focusRequester = if (k == sort) fr else null) { sort = k } }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PosterGrid(null, items, { graph.forgetDiscovery(); loader.retry() }, topPad = 0.dp, caption = { listCaption(it, sort, d.taste) })
                }
            }
            LaunchedEffect(Unit) { fr.focusSoon() }
        }
    }
}

private fun listCaption(item: Item, sort: String, taste: app.ethan.silo.discover.Recommender): String? = when (sort) {
    "foryou" -> taste.match(item)?.let { "$it% match" } ?: if (item.played) "Watched" else null
    "new" -> item.newDate?.let(::shortDate)
    "added" -> item.addedAt?.let { "Added " + shortDate(it) }
    "imdb" -> item.ratingImdb?.let { "IMDb $it" }
    "critics" -> item.ratingRtCritic?.let { "$it%" }
    else -> null
}
