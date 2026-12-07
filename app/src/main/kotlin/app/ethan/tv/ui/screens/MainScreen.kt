package app.ethan.tv.ui.screens

import app.ethan.tv.ui.components.focusSoon
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.ethan.silo.BrowseQuery
import app.ethan.silo.HomeSection
import app.ethan.silo.Item
import app.ethan.silo.PlayRequest
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Backdrop
import app.ethan.tv.ui.components.Centered
import app.ethan.tv.ui.components.EmptyNote
import app.ethan.tv.ui.components.ErrorPanel
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.HeroInfo
import app.ethan.tv.ui.components.Icon
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Load
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.PivotSpec
import app.ethan.tv.ui.components.ProgressLine
import app.ethan.tv.ui.components.RowHeading
import app.ethan.tv.ui.components.Skeleton
import app.ethan.tv.ui.components.TitleCard
import app.ethan.tv.ui.components.remainingText
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.nav.Tab
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val NAV_H = 52.dp
private val ROWS_TOP = 272.dp

/** Home, Films, Series, My List and Search under one top bar. */
@Composable
fun MainScreen(start: Tab) {
    var tab by rememberSaveable { mutableStateOf(start) }
    var navVisible by remember { mutableStateOf(true) }
    val navAlpha by animateFloatAsState(if (navVisible) 1f else 0f, tween(G.normal), label = "nav-alpha")
    val tabFocus = remember { Tab.entries.associateWith { FocusRequester() } }

    BackHandler(enabled = tab != Tab.Home) { tab = Tab.Home; navVisible = true }

    Box(Modifier.fillMaxSize().background(G.ground)) {
        when (tab) {
            Tab.Home -> HomeTab(onTop = { navVisible = it })
            Tab.Films -> LibraryTab("movies", onTop = { navVisible = it })
            Tab.Series -> LibraryTab("series", onTop = { navVisible = it })
            Tab.MyList -> MyListTab(onTop = { navVisible = it })
            Tab.Search -> SearchTab(onTop = { navVisible = it })
        }
        TopNav(tab, tabFocus, Modifier.alpha(navAlpha)) { tab = it; navVisible = true }
    }
}

@Composable
private fun TopNav(current: Tab, focus: Map<Tab, FocusRequester>, modifier: Modifier, onSelect: (Tab) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    Box(modifier.fillMaxWidth().height(NAV_H + 20.dp).background(Brush.verticalGradient(listOf(Color(0xCC0B0A09), Color.Transparent)))) {
        Row(Modifier.padding(start = G.safeX, end = G.safeX, top = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Tab.entries.forEach { t ->
                Focusable({ onSelect(t) }, Modifier.padding(end = 6.dp), shape = RoundedCornerShape(16.dp), scale = 1f, ring = false, focusRequester = focus[t]) { f ->
                    val on = t == current
                    Row(
                        Modifier.background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val c = when { f -> Color.Black; on -> G.ink; else -> G.inkDim.copy(alpha = 0.8f) }
                        if (t == Tab.Search) Icon(Icons.search, 18.dp, c) else T(t.label, Type.label, color = c, maxLines = 1)
                    }
                    if (on && !f) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp).size(16.dp, 2.dp).background(G.ink))
                }
            }
            Spacer(Modifier.weight(1f))
            if (graph.demo) T("DEMO", Type.caption, color = G.accent, modifier = Modifier.padding(end = 12.dp))
            val p = graph.store.profile
            Focusable({ nav.go(Route.Profiles) }, Modifier.size(30.dp), shape = RoundedCornerShape(5.dp), scale = 1.1f) {
                Box(Modifier.fillMaxSize().background(G.accent), contentAlignment = Alignment.Center) {
                    T(p?.name?.take(1)?.uppercase() ?: "?", Type.label, color = Color.White)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Rows page

/** Opens a card the way people expect: resume rows play, everything else shows the details page. */
fun openItem(nav: app.ethan.tv.ui.nav.Navigator, item: Item, playDirect: Boolean) {
    if (playDirect) nav.go(Route.Player(PlayRequest(item.playTarget))) else nav.go(Route.Details(item.detailTarget))
}

/**
 * The billboard-and-rows layout every tab with rows shares. The info panel at
 * the top always describes the focused card; the focused row pins below it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowsPage(
    sections: List<HomeSection>,
    featured: Item?,
    onTop: (Boolean) -> Unit,
    pageKey: String,
) {
    val nav = LocalNav.current
    val density = LocalDensity.current
    val list = rememberLazyListState()
    var focusKey by rememberSaveable(pageKey) { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf<Item?>(null) }
    var hero by remember { mutableStateOf(featured) }
    var restorePending by remember { mutableStateOf(true) }
    val playFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val atTop by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 8 } }

    LaunchedEffect(atTop) { onTop(atTop) }
    // Short dwell before the billboard follows focus, so fast scrolling stays smooth.
    LaunchedEffect(Unit) {
        snapshotFlow { focused }.collectLatest { delay(140); hero = it ?: featured }
    }
    BackHandler(enabled = !atTop) {
        scope.launch { list.animateScrollToItem(0); playFocus.focusSoon() }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop(hero?.let { it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl })
        // The info block grows upward from just above the rows, so long text never runs into them.
        Box(Modifier.fillMaxWidth().height(ROWS_TOP - 14.dp).padding(start = G.safeX, top = NAV_H + 8.dp), contentAlignment = Alignment.BottomStart) {
            HeroInfo(hero) { item ->
                remainingText(item)?.let { left ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressLine(item.progress ?: 0f, Modifier.size(120.dp, 3.dp))
                        Gap(w = 10.dp)
                        T(left, Type.caption, color = G.inkDim)
                    }
                }
            }
        }
        val pivotRows = remember(density) { PivotSpec(with(density) { 44.dp.toPx() }) }
        val pivotCards = remember(density) { PivotSpec(with(density) { G.safeX.toPx() }) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides pivotRows) {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().padding(top = ROWS_TOP),
                contentPadding = PaddingValues(bottom = 200.dp),
            ) {
                item(key = "billboard") {
                    Row(Modifier.padding(start = G.safeX, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val f = featured
                        if (f != null) {
                            PillButton(if (f.progress != null) "Resume" else "Play", Icons.play, onClick = { nav.go(Route.Player(PlayRequest(f.playTarget))) },
                                focusRequester = playFocus, onFocus = { if (it) { focused = null; focusKey = null } })
                            PillButton("More info", Icons.info, onClick = { nav.go(Route.Details(f.detailTarget)) }, onFocus = { if (it) focused = null })
                        }
                    }
                }
                sections.forEach { s ->
                    if (s.items.isEmpty()) return@forEach
                    item(key = "row:${s.id}") {
                        Column(Modifier.padding(bottom = 14.dp)) {
                            RowHeading(s.title)
                            val rowState = rememberLazyListState()
                            CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) {
                                LazyRow(
                                    state = rowState,
                                    contentPadding = PaddingValues(start = G.safeX, end = 200.dp, top = 6.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(G.cardGap),
                                ) {
                                    itemsIndexed(s.items, key = { _, it -> it.id }) { _, item ->
                                        val key = "${s.id}|${item.id}"
                                        val fr = remember { FocusRequester() }
                                        TitleCard(
                                            item,
                                            onClick = { openItem(nav, item, s.isResumeRow) },
                                            showProgress = s.isResumeRow || item.progress != null,
                                            modifier = Modifier.focusRequester(fr),
                                            onFocus = { if (it) { focused = item; focusKey = key } },
                                        )
                                        if (restorePending && key == focusKey) LaunchedEffect(Unit) {
                                            fr.focusSoon(); restorePending = false
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(top = ROWS_TOP).width(G.safeX - 12.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(G.ground, G.ground.copy(alpha = 0.6f), Color.Transparent))))
    }
    LaunchedEffect(Unit) {
        if (focusKey == null) { delay(16); playFocus.focusSoon(); restorePending = false }
    }
}

/** A requester on a card's outer box reaches the focusable inside it. */
private fun Modifier.focusRequesterIf(fr: FocusRequester, on: Boolean): Modifier = if (on) this.focusRequester(fr) else this

@Composable
private fun RowsSkeleton() {
    Column(Modifier.fillMaxSize().padding(top = ROWS_TOP - 160.dp, start = G.safeX)) {
        Skeleton(Modifier.size(300.dp, 64.dp))
        Gap(h = 14.dp)
        Skeleton(Modifier.size(380.dp, 14.dp))
        Gap(h = 8.dp)
        Skeleton(Modifier.size(340.dp, 14.dp))
        Gap(h = 58.dp)
        repeat(2) {
            Skeleton(Modifier.size(160.dp, 16.dp))
            Gap(h = 10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) { repeat(5) { Skeleton(Modifier.size(G.cardW, G.cardH)) } }
            Gap(h = 22.dp)
        }
    }
}

// ---------------------------------------------------------------- Tabs

@Composable
private fun HomeTab(onTop: (Boolean) -> Unit) {
    val graph = LocalGraph.current
    val loader = rememberLoader(graph.store.profile?.id to graph.demo, initial = graph.cachedHome()) {
        graph.catalog.home().also { graph.saveHome(it) }
    }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            val sections = l.value
            val featured = remember(sections) { featuredOf(sections) }
            if (sections.all { it.items.isEmpty() }) Centered {
                EmptyNote("Nothing here yet", "Add films and series to Silo and they will show up here.")
            } else RowsPage(sections, featured, onTop, "home")
        }
    }
}

fun featuredOf(sections: List<HomeSection>): Item? =
    sections.firstOrNull { it.featured && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { it.items.isNotEmpty() }?.items?.first()

/** Films or Series: recent, best rated, then one row per genre, built from the matching libraries. */
@Composable
private fun LibraryTab(kind: String, onTop: (Boolean) -> Unit) {
    val graph = LocalGraph.current
    val loader = rememberLoader(kind to graph.demo) {
        val libs = graph.catalog.libraries().filter { matchesKind(it.type, kind) }
        val all = libs.flatMap { graph.catalog.browse(BrowseQuery(libraryId = it.id, sort = "-added_at", limit = 300)).items }
            .distinctBy { it.id }
        buildRows(all, kind)
    }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.isEmpty()) Centered {
            EmptyNote(if (kind == "movies") "No films yet" else "No series yet", "Add a ${if (kind == "movies") "film" else "series"} library in Silo to fill this page.")
        } else RowsPage(l.value, featuredOf(l.value), onTop, "lib:$kind")
    }
}

fun matchesKind(type: String, kind: String): Boolean = when (kind) {
    "movies" -> type.contains("movie", true) || type.contains("film", true)
    else -> type.contains("series", true) || type.contains("show", true) || type.contains("tv", true)
}

fun buildRows(all: List<Item>, kind: String): List<HomeSection> {
    if (all.isEmpty()) return emptyList()
    val word = if (kind == "movies") "Films" else "Series"
    val rows = mutableListOf<HomeSection>()
    all.filter { it.progress != null }.takeIf { it.isNotEmpty() }?.let { rows += HomeSection("cw-$kind", "Continue Watching", "continue_watching", items = it.take(20)) }
    rows += HomeSection("new-$kind", "New on Your Server", "recently_added", featured = true, items = all.take(20))
    all.filter { (it.ratingTmdb ?: it.ratingImdb ?: 0.0) > 0 }.sortedByDescending { it.ratingTmdb ?: it.ratingImdb }.take(20)
        .takeIf { it.size >= 4 }?.let { rows += HomeSection("top-$kind", "Highly Rated $word", "rated", items = it) }
    all.filter { !it.played && it.progress == null }.shuffled(kotlin.random.Random(all.size)).take(20)
        .takeIf { it.size >= 6 }?.let { rows += HomeSection("unseen-$kind", "Not Seen Yet", "unwatched", items = it) }
    all.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(10).forEach { (g, n) ->
        if (n >= 3) rows += HomeSection("g-$kind-$g", g, "genre", items = all.filter { g in it.genres }.take(30))
    }
    rows += HomeSection("az-$kind", "All $word A to Z", "library", items = all.sortedBy { it.title.removePrefix("The ") })
    return rows
}

@Composable
private fun MyListTab(onTop: (Boolean) -> Unit) {
    val graph = LocalGraph.current
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) {
        val home = graph.catalog.home()
        val s = home.firstOrNull { it.sectionType.contains("watchlist") || it.title.equals("My List", true) || it.title.equals("Watchlist", true) }
        when {
            s == null -> graph.catalog.browse(BrowseQuery(source = "watchlist", sort = null)).items
            s.hasMore -> graph.catalog.browse(BrowseQuery(source = "section", sectionId = s.id, sort = null, limit = 200)).items
            else -> s.items
        }
    }
    LaunchedEffect(Unit) { onTop(true) }
    when (val l = loader.load) {
        Load.Loading -> Centered { app.ethan.tv.ui.components.Spinner() }
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.isEmpty()) Centered {
            EmptyNote("Your list is empty", "Press My List on any title to save it here for later.")
        } else CardGrid("My List", l.value, onTop)
    }
}

/** A grid of landscape cards, four across, for My List and search results. */
@Composable
fun CardGrid(title: String?, items: List<Item>, onTop: (Boolean) -> Unit, modifier: Modifier = Modifier, columns: Int = 4, topPad: androidx.compose.ui.unit.Dp = NAV_H + 24.dp, firstFocus: FocusRequester? = null) {
    val nav = LocalNav.current
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val atTop by remember { derivedStateOf { state.firstVisibleItemIndex < columns } }
    LaunchedEffect(atTop) { onTop(atTop) }
    Column(modifier.fillMaxSize().padding(top = topPad)) {
        if (title != null) T(title, Type.headline, Modifier.padding(start = G.safeX, bottom = 14.dp))
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            state = state,
            contentPadding = PaddingValues(start = G.safeX, end = G.safeX, top = 8.dp, bottom = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(G.cardGap + 6.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
                TitleCard(item, onClick = { nav.go(Route.Details(item.detailTarget)) },
                    modifier = if (i == 0 && firstFocus != null) Modifier.focusRequesterIf(firstFocus, true) else Modifier)
            }
        }
    }
}
