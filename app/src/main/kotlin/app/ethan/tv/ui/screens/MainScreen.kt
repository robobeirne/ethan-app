package app.ethan.tv.ui.screens

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import app.ethan.silo.CatalogQuery
import app.ethan.tv.ui.components.Spinner
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ethan.silo.BrowseQuery
import app.ethan.silo.HomeSection
import app.ethan.silo.Item
import app.ethan.silo.PlayRequest
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.ActionPanel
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
import app.ethan.tv.ui.components.LocalTopTen
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.PivotSpec
import app.ethan.tv.ui.components.PosterCard
import app.ethan.tv.ui.components.ProgressLine
import app.ethan.tv.ui.components.RowHeading
import app.ethan.tv.ui.components.Skeleton
import app.ethan.tv.ui.components.TitleCard
import app.ethan.tv.ui.components.TopTenCard
import app.ethan.tv.ui.components.cardActions
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.remainingText
import app.ethan.tv.ui.components.rememberLoader
import app.ethan.tv.ui.nav.BrowseFilter
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Navigator
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.nav.Tab
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Moves focus to the side rail. Pages call it when Back has nothing left to do. */
val LocalRail = staticCompositionLocalOf<() -> Unit> { {} }

private val ROWS_TOP = 300.dp

/**
 * Every top-level page under one left rail. The rail sits collapsed as icons
 * and opens to labels when focus enters it, the pattern that kept TV
 * navigation to one or two presses.
 */
@Composable
fun MainScreen(start: Tab) {
    val graph = LocalGraph.current
    var tab by rememberSaveable(start) { mutableStateOf(start) }
    var railOpen by remember { mutableStateOf(false) }
    val railFocus = remember { Tab.entries.associateWith { FocusRequester() } }
    val scope = rememberCoroutineScope()
    val focusRail: () -> Unit = { scope.launch { railFocus[tab]!!.focusSoon() } }
    val contentFocus = remember { FocusRequester() }
    var contentFocused by remember { mutableStateOf(false) }
    // A page that sets no focus of its own still gets it, so the remote never lands nowhere.
    LaunchedEffect(tab) {
        delay(900)
        if (!contentFocused && !railOpen) runCatching { contentFocus.requestFocus() }
    }

    // Back from a page opens the rail; Back on the rail returns Home, then leaves the app.
    BackHandler(enabled = !railOpen) { focusRail() }
    BackHandler(enabled = railOpen && tab != Tab.Home) { tab = Tab.Home; scope.launch { railFocus[Tab.Home]!!.focusSoon() } }

    CompositionLocalProvider(LocalRail provides focusRail) {
        Box(Modifier.fillMaxSize().background(G.ground)) {
            Box(Modifier.fillMaxSize().onFocusChanged { contentFocused = it.hasFocus }.focusRequester(contentFocus).focusGroup()) {
                when (tab) {
                    Tab.Home -> HomeTab()
                    Tab.Films -> LibraryTab("movies")
                    Tab.Series -> LibraryTab("series")
                    Tab.Browse -> BrowsePage(BrowseFilter.decode(graph.settings.browseFilter) ?: BrowseFilter(), persist = true)
                    Tab.MyList -> MyListTab()
                    Tab.Search -> SearchTab()
                    Tab.Settings -> SettingsTab()
                }
            }
            SideRail(tab, railFocus, onOpen = { railOpen = it }) { t ->
                if (t == tab) return@SideRail
                tab = t
            }
        }
    }
}

@Composable
private fun SideRail(current: Tab, focus: Map<Tab, FocusRequester>, onOpen: (Boolean) -> Unit, onSelect: (Tab) -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var open by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (open) 236.dp else G.railW, tween(G.normal), label = "rail")
    val labels by animateFloatAsState(if (open) 1f else 0f, tween(G.normal), label = "rail-labels")
    val shade by animateFloatAsState(if (open) 1f else 0f, tween(G.normal), label = "rail-shade")

    Box(Modifier.fillMaxHeight().width(720.dp).alpha(shade).background(Brush.horizontalGradient(0f to Color(0xFA000000), 0.4f to Color(0xF0000000), 0.7f to Color(0xA0000000), 1f to Color.Transparent)))
    Column(
        Modifier.fillMaxHeight().width(width)
            .padding(start = 10.dp, top = G.safeTop, bottom = G.safeBottom)
            .onFocusChanged { open = it.hasFocus; onOpen(it.hasFocus) }
            .focusRestorer(focus[current]!!)
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val p = graph.store.profile
        Focusable({ nav.go(Route.Profiles) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false) { f ->
            Row(Modifier.fillMaxWidth().height(44.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).background(G.accent, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                    T(p?.name?.take(1)?.uppercase() ?: "?", Type.label, color = Color.White, weight = FontWeight.Bold)
                }
                Gap(w = 12.dp)
                Column(Modifier.alpha(labels)) {
                    T(p?.name ?: "Profile", Type.label, color = if (f) Color.Black else G.ink, maxLines = 1)
                    T("Switch profile", Type.caption, color = if (f) Color(0xFF555555) else G.muted, maxLines = 1)
                }
            }
        }
        if (graph.demo) T("DEMO", Type.caption, color = G.muted, size = 9.sp, weight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, top = 4.dp).width(28.dp), align = TextAlign.Center)
        Gap(h = if (graph.demo) 12.dp else 28.dp)
        val main = listOf(Tab.Search to Icons.search, Tab.Home to Icons.home, Tab.Films to Icons.film, Tab.Series to Icons.tv, Tab.Browse to Icons.grid, Tab.MyList to Icons.bookmark)
        main.forEach { (t, icon) -> RailItem(t, icon, t == current, labels, focus[t]!!) { onSelect(t) } }
        Spacer(Modifier.weight(1f))
        RailItem(Tab.Settings, Icons.gear, current == Tab.Settings, labels, focus[Tab.Settings]!!) { onSelect(Tab.Settings) }
    }
}

@Composable
private fun RailItem(t: Tab, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, labels: Float, fr: FocusRequester, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), scale = 1f, ring = false, focusRequester = fr) { f ->
        Row(Modifier.fillMaxWidth().height(40.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val c = when { f -> Color.Black; selected -> G.ink; else -> G.muted }
            Icon(icon, 20.dp, c)
            Gap(w = 16.dp)
            T(t.label, Type.label, color = c, weight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.alpha(labels))
        }
        if (selected && !f) Box(Modifier.align(Alignment.CenterStart).size(3.dp, 18.dp).background(G.accent, RoundedCornerShape(2.dp)))
    }
}

// ---------------------------------------------------------------- Rows page

/** OK on a card: resume rows play, others follow the profile's choice (details by default). */
fun openItem(nav: Navigator, item: Item, playDirect: Boolean) {
    if (playDirect) nav.go(Route.Player(PlayRequest(item.playTarget))) else nav.go(Route.Details(item.detailTarget))
}

fun isTopTen(s: HomeSection) = s.sectionType in setOf("trending_on_server", "most_watched", "top_10") || s.title.startsWith("Top 10", ignoreCase = true)

/**
 * The billboard-and-rows layout shared by Home, Films and Series. The
 * billboard always describes the focused card, scores included; the focused
 * row pins under it. Hold OK or press Menu on any card for its actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RowsPage(
    sections: List<HomeSection>,
    featured: Item?,
    pageKey: String,
    refresh: () -> Unit,
    extraButton: (@Composable () -> Unit)? = null,
) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings = graph.settings
    val density = LocalDensity.current
    val list = rememberLazyListState()
    var focusKey by rememberSaveable(pageKey) { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf<Item?>(null) }
    var hero by remember { mutableStateOf(featured) }
    var restorePending by remember { mutableStateOf(true) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf<Pair<HomeSection?, Item>?>(null) }
    val playFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val atTop by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 8 } }
    val topTen = remember(sections) { sections.firstOrNull(::isTopTen)?.items?.take(10)?.mapIndexed { i, it -> it.detailTarget to i + 1 }?.toMap().orEmpty() }

    val rows = remember(sections, hidden, settings.hideWatched) {
        sections.map { s ->
            s.copy(items = s.items.filter { "${s.id}|${it.id}" !in hidden && "*|${it.detailTarget}" !in hidden && (!settings.hideWatched || s.isResumeRow || !it.played) })
        }.filter { it.items.isNotEmpty() }
    }

    // Short dwell before the billboard follows focus, so fast scrolling stays smooth.
    LaunchedEffect(Unit) { snapshotFlow { focused }.collectLatest { delay(140); hero = it ?: featured } }
    BackHandler(enabled = !atTop && menu == null) { scope.launch { list.animateScrollToItem(0); playFocus.focusSoon() } }

    CompositionLocalProvider(LocalTopTen provides topTen) {
        Box(Modifier.fillMaxSize()) {
            Backdrop(hero?.let { it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl })
            Box(Modifier.fillMaxWidth().height(ROWS_TOP - 12.dp).padding(start = G.contentX, top = G.safeTop), contentAlignment = Alignment.BottomStart) {
                HeroInfo(hero, showScores = settings.showScores) { item ->
                    remainingText(item)?.let { left ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProgressLine(item.progress ?: 0f, Modifier.size(120.dp, 3.dp)); Gap(w = 10.dp); T(left, Type.caption, color = G.inkDim)
                        }
                    }
                }
            }
            val pivotRows = remember(density) { PivotSpec(0f) }
            val pivotCards = remember(density) { PivotSpec(with(density) { G.contentX.toPx() }) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides pivotRows) {
                LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(top = ROWS_TOP), contentPadding = PaddingValues(bottom = 260.dp)) {
                    item(key = "billboard") {
                        Row(Modifier.padding(start = G.contentX, bottom = 20.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            val f = featured
                            if (f != null) {
                                PillButton(if (f.progress != null) "Resume" else "Play", Icons.play, onClick = { nav.go(Route.Player(PlayRequest(f.playTarget))) },
                                    focusRequester = playFocus, onFocus = { if (it) { focused = null; focusKey = null } })
                                PillButton("More info", Icons.info, onClick = { nav.go(Route.Details(f.detailTarget)) }, onFocus = { if (it) focused = null })
                                val inList = f.userState?.inWatchlist == true
                                PillButton(null, if (inList) Icons.check else Icons.plus, active = inList, onFocus = { if (it) focused = null }, onClick = {
                                    scope.launch { runCatching { graph.catalog.setWatchlist(f.detailTarget, !inList) }; refresh() }
                                })
                            }
                            extraButton?.invoke()
                        }
                    }
                    rows.forEach { s ->
                        item(key = "row:${s.id}") {
                            val top = isTopTen(s)
                            Column(Modifier.padding(bottom = if (top) 10.dp else 16.dp)) {
                                RowHeading(s.title)
                                CompositionLocalProvider(LocalBringIntoViewSpec provides pivotCards) {
                                    LazyRow(
                                        state = rememberLazyListState(),
                                        contentPadding = PaddingValues(start = G.contentX, end = 240.dp, top = 6.dp, bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(if (top) 4.dp else G.cardGap),
                                    ) {
                                        itemsIndexed(s.items, key = { _, it -> it.id }) { i, item ->
                                            val key = "${s.id}|${item.id}"
                                            val fr = remember { FocusRequester() }
                                            val onFocus: (Boolean) -> Unit = { if (it) { focused = item; focusKey = key } }
                                            val onMenu = { menu = s to item }
                                            val direct = s.isResumeRow || s.isNextUpRow || settings.okAction == "play"
                                            if (top && i < 10) TopTenCard(i + 1, item, { openItem(nav, item, direct) }, Modifier.focusRequester(fr), onFocus, onMenu)
                                            else TitleCard(
                                                item,
                                                onClick = { openItem(nav, item, direct) },
                                                showProgress = s.isResumeRow || item.progress != null,
                                                modifier = Modifier.focusRequester(fr),
                                                onFocus = onFocus, onMenu = onMenu,
                                                onPlay = { nav.go(Route.Player(PlayRequest(item.playTarget))) },
                                            )
                                            if (restorePending && key == focusKey) LaunchedEffect(Unit) { fr.focusSoon(); restorePending = false }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Cards slide under a soft edge on the left instead of being cut off.
            Box(Modifier.padding(top = ROWS_TOP).width(G.contentX - 8.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(G.ground, G.ground.copy(alpha = 0.7f), Color.Transparent))))
            val m = menu
            ActionPanel(m?.second, m?.let { (row, item) -> cardActions(item, row, graph.catalog, nav, scope, hide = { hidden = hidden + it }, refresh = refresh) }.orEmpty()) { menu = null }
        }
    }
    LaunchedEffect(Unit) { if (focusKey == null) { delay(16); playFocus.focusSoon(); restorePending = false } }
}

@Composable
private fun RowsSkeleton() {
    Column(Modifier.fillMaxSize().padding(top = ROWS_TOP - 190.dp, start = G.contentX)) {
        Skeleton(Modifier.size(300.dp, 70.dp))
        Gap(h = 14.dp)
        Skeleton(Modifier.size(260.dp, 14.dp))
        Gap(h = 10.dp)
        Skeleton(Modifier.size(380.dp, 14.dp))
        Gap(h = 8.dp)
        Skeleton(Modifier.size(340.dp, 14.dp))
        Gap(h = 64.dp)
        repeat(2) {
            Skeleton(Modifier.size(160.dp, 16.dp))
            Gap(h = 10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap)) { repeat(6) { Skeleton(Modifier.size(G.cardW, G.cardH)) } }
            Gap(h = 22.dp)
        }
    }
}

// ---------------------------------------------------------------- Tabs

@Composable
private fun HomeTab() {
    val graph = LocalGraph.current
    val loader = rememberLoader(graph.store.profile?.id to graph.demo, initial = graph.cachedHome()) {
        graph.catalog.home().also { graph.saveHome(it) }
    }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> {
            val merge = graph.settings.mergeRows
            val sections = remember(l.value, merge) { if (merge) mergeResumeRows(l.value) else l.value }
            val featured = remember(sections) { featuredOf(sections) }
            if (sections.all { it.items.isEmpty() }) Centered {
                EmptyNote("Nothing here yet", "Add films and series to Silo and they will show up here.")
            } else RowsPage(sections, featured, "home", loader::retry)
        }
    }
}

/**
 * Continue Watching and Next Up as one row in the first one's place: titles
 * in progress first, then next episodes, one card per series.
 */
fun mergeResumeRows(sections: List<HomeSection>): List<HomeSection> {
    val cw = sections.firstOrNull { it.isResumeRow && !it.isNextUpRow } ?: return sections
    val nu = sections.firstOrNull { it.isNextUpRow } ?: return sections
    val items = (cw.items.sortedByDescending { it.progressUpdatedAt.orEmpty() } + nu.items).distinctBy { it.seriesId ?: it.id }
    val merged = cw.copy(id = app.ethan.tv.ui.components.MERGED_ROW, title = cw.title.ifBlank { "Continue Watching" }, items = items)
    return sections.mapNotNull { s -> when (s) { cw -> merged; nu -> null; else -> s } }
}

fun featuredOf(sections: List<HomeSection>): Item? =
    sections.firstOrNull { it.featured && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() }?.items?.first()
        ?: sections.firstOrNull { it.items.isNotEmpty() }?.items?.first()

/** Films or Series: rows built from the library's own genres, moods, decades and scores, plus a Genres button. */
@Composable
private fun LibraryTab(kind: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val word = if (kind == "movies") "Films" else "Series"
    val type = if (kind == "movies") "movie" else "series"
    // Two views of one library: rows to browse like Home, or every title in a grid with a sort.
    var grid by rememberSaveable(kind) { mutableStateOf(false) }
    if (grid) { LibraryGrid(kind) { grid = false }; return }
    val window = graph.settings.newWindowDays
    val loader = rememberLoader(Triple(kind, graph.demo, window)) {
        val libs = graph.catalog.libraries().filter { matchesKind(it.type, kind) }
        val all = libs.flatMap { graph.catalog.browse(BrowseQuery(libraryId = it.id, sort = "-added_at", limit = 1000)).items }.distinctBy { it.id }
        buildRows(all, kind, cutoffDate(window), collectionRows(graph.catalog, libs.map { it.id }))
    }
    when (val l = loader.load) {
        Load.Loading -> RowsSkeleton()
        is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
        is Load.Ready -> if (l.value.isEmpty()) Centered {
            EmptyNote(if (kind == "movies") "No films yet" else "No series yet", "Add a ${if (kind == "movies") "film" else "series"} library in Silo to fill this page.")
        } else RowsPage(l.value, featuredOf(l.value), "lib:$kind", loader::retry) {
            PillButton("All $word", Icons.grid, onClick = { grid = true })
            PillButton("Genres", Icons.chevronDown, onClick = { nav.go(Route.Browse(BrowseFilter(type = type))) })
        }
    }
}

/**
 * Collections an admin built in Silo for these libraries, such as Oscar
 * winners or IMDb Top 250, each as a row. Missing or failing ones drop out.
 */
private suspend fun collectionRows(catalog: app.ethan.silo.Catalog, libraryIds: List<String>): List<HomeSection> {
    val cards = runCatching { catalog.serverCollections().libraries }.getOrDefault(emptyList())
        .filter { it.libraryId in libraryIds }.flatMap { it.collections }.distinctBy { it.id }
        .sortedByDescending { it.featured }.take(8)
    return kotlinx.coroutines.coroutineScope {
        cards.map { c ->
            async { runCatching { HomeSection("col-${c.id}", c.title, "collection", items = catalog.collectionItems(c.id)) }.getOrNull() }
        }.awaitAll()
    }.filterNotNull().filter { it.items.size >= 3 }
}

/** Every film or series in one grid, with sorts such as Latest episode. Back returns to the rows. */
@Composable
private fun LibraryGrid(kind: String, onBack: () -> Unit) {
    val graph = LocalGraph.current
    val s = graph.settings
    val word = if (kind == "movies") "Films" else "Series"
    val sorts = gridSorts(kind)
    var sort by remember { mutableStateOf((if (kind == "movies") s.filmsSort else s.seriesSort).takeIf { v -> sorts.any { it.first == v } } ?: sorts.first().first) }
    val fr = remember { FocusRequester() }
    androidx.activity.compose.BackHandler(onBack = onBack)
    val loader = rememberLoader(Triple(kind, sort, graph.demo)) {
        graph.catalog.query(CatalogQuery(type = if (kind == "movies") "movie" else "series", sort = sort, desc = sortDescending(sort), limit = 1000)).items
    }
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
        Row(Modifier.padding(start = G.contentX, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
            T("All $word", Type.headline)
            (loader.load as? Load.Ready)?.let { Gap(w = 12.dp); T("${it.value.size} titles", Type.meta, Modifier.padding(bottom = 4.dp)) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 6.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sorts.forEach { (k, label) ->
                Chip(label, selected = sort == k, focusRequester = if (k == sort) fr else null) {
                    sort = k
                    if (kind == "movies") s.filmsSort = k else s.seriesSort = k
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val l = loader.load) {
                Load.Loading -> Centered { Spinner(36.dp) }
                is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
                is Load.Ready -> PosterGrid(null, l.value, loader::retry, topPad = 0.dp, caption = { gridCaption(it, sort) })
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

/** The line under a grid poster: what the chosen sort is about. */
private fun gridCaption(item: Item, sort: String): String? = when (sort) {
    "last_air_date", "latest_episode_added" -> (item.lastAirDate ?: item.firstAirDate)?.let { "Latest " + shortDate(it) }
    "release_date" -> (item.releaseDate ?: item.firstAirDate)?.let(::shortDate)
    "added_at" -> item.addedAt?.let { "Added " + shortDate(it) }
    "rating_imdb" -> item.ratingImdb?.let { "IMDb $it" }
    "rating_rt_critic" -> item.ratingRtCritic?.let { "$it%" }
    "runtime" -> item.runtime?.let { "${it / 60}h ${it % 60}m".removePrefix("0h ") }
    else -> null
}

/** 2026-12-03 as "3 Dec", or "3 Dec 2024" when it isn't this year. */
fun shortDate(iso: String): String {
    val d = iso.take(10).split('-')
    if (d.size != 3) return iso
    val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").getOrNull((d[1].toIntOrNull() ?: 0) - 1) ?: return iso
    val thisYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()
    return "${d[2].toIntOrNull() ?: d[2]} $month" + if (d[0] != thisYear) " ${d[0]}" else ""
}

fun matchesKind(type: String, kind: String): Boolean = when (kind) {
    "movies" -> type.contains("movie", true) || type.contains("film", true)
    else -> type.contains("series", true) || type.contains("show", true) || type.contains("tv", true)
}

/**
 * Turns a flat library into browsable rows using the metadata Silo already
 * holds: real genres, keyword moods, decades, languages and outside scores.
 */
fun buildRows(all: List<Item>, kind: String, cutoff: String = cutoffDate(90), collections: List<HomeSection> = emptyList()): List<HomeSection> {
    if (all.isEmpty()) return emptyList()
    val word = if (kind == "movies") "Films" else "Series"
    val rows = mutableListOf<HomeSection>()
    fun add(id: String, title: String, items: List<Item>, min: Int = 4, type: String = "genre") {
        if (items.size >= min) rows += HomeSection("$id-$kind", title, type, items = items.take(30))
    }
    add("cw", "Continue Watching", all.filter { it.progress != null }, 1, "continue_watching")
    rows += HomeSection("new-$kind", "New on Your Server", "recently_added", featured = true, items = all.take(20))
    newRow(all, kind, cutoff)?.let { rows += it }
    val (fresh, brands) = brandRows(all, kind, cutoff)
    rows += fresh
    rows += collections
    add("acc", "Critically Acclaimed $word", all.filter { (it.ratingRtCritic ?: 0) >= 90 || (it.ratingImdb ?: 0.0) >= 8.0 }.sortedByDescending { it.ratingRtCritic ?: ((it.ratingImdb ?: 0.0) * 10).toInt() })
    add("gem", "Hidden Gems You Haven't Seen", all.filter { !it.played && (it.ratingImdb ?: 0.0) >= 7.2 }.sortedBy { it.addedAt })
    val genres = all.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    genres.take(8).forEach { (g, _) -> add("g-$g", "$g $word".replace("Science Fiction", "Sci-Fi"), all.filter { g in it.genres }) }
    val moods = all.flatMap { it.keywords }.filter { it.length in 4..18 && it != "franchise" }.groupingBy { it }.eachCount().entries.filter { it.value >= 3 }.sortedByDescending { it.value }
    moods.take(4).forEach { (k, _) -> add("k-$k", k.split(' ').joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) } + " " + word, all.filter { k in it.keywords }, 3) }
    rows += brands
    add("intl", "International $word", all.filter { it.originalLanguage != null && it.originalLanguage != "en" }, 3)
    if (kind == "movies") add("short", "Under 100 Minutes", all.filter { (it.runtime ?: 999) < 100 })
    all.mapNotNull { it.year?.let { y -> y / 10 * 10 } }.groupingBy { it }.eachCount().entries.filter { it.value >= 5 }.sortedByDescending { it.key }.take(2)
        .forEach { (d, _) -> add("d-$d", "$word from the ${d}s", all.filter { (it.year ?: 0) / 10 * 10 == d }) }
    add("unseen", "Not Seen Yet", all.filter { !it.played && it.progress == null }.shuffled(kotlin.random.Random(all.size)), 6, "unwatched")
    rows += HomeSection("az-$kind", "All $word A to Z", "library", items = all.sortedBy { it.title.removePrefix("The ").lowercase() })
    return rows
}

/** My List as a dense poster grid with a sort that stays put. */
@Composable
private fun MyListTab() {
    val graph = LocalGraph.current
    var sort by rememberSaveable { mutableStateOf("added") }
    var tick by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<app.ethan.silo.RequestMedia?>(null) }
    val requestsOn = rememberLoader(graph.demo) { runCatching { graph.catalog.requestStatus().usable }.getOrDefault(false) }
    val showRequests = sort == "requests"
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) {
        val home = graph.catalog.home()
        val s = home.firstOrNull { it.sectionType.contains("watchlist") || it.title.equals("My List", true) || it.title.equals("Watchlist", true) }
        when {
            s == null -> graph.catalog.browse(BrowseQuery(source = "watchlist", sort = null)).items
            s.hasMore -> graph.catalog.browse(BrowseQuery(source = "section", sectionId = s.id, sort = null, limit = 200)).items
            else -> s.items
        }
    }
    val requests = rememberLoader(Triple(graph.demo, tick, showRequests)) { if (showRequests) graph.catalog.myRequests() else emptyList() }
    val chips: @Composable () -> Unit = {
        listOf("added" to "Order added", "az" to "A to Z", "score" to "Highest rated", "unwatched" to "Not watched").forEach { (k, label) ->
            Chip(label, selected = sort == k) { sort = k }
        }
        if ((requestsOn.load as? Load.Ready)?.value == true) Chip("Requests", selected = showRequests) { sort = "requests" }
    }
    // Heading and chips stay put while the grid below changes, so focus never drops to the rail.
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
            T("My List", Type.headline, Modifier.padding(start = G.contentX, bottom = 10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 6.dp).focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (showRequests) when (val l = requests.load) {
                    Load.Loading -> RowsSkeleton()
                    is Load.Failed -> Centered { ErrorPanel(l.error, requests::retry) }
                    is Load.Ready -> RequestsGrid(l.value, 0.dp, onOpen = { open = it.asMedia() }, chips = null)
                } else when (val l = loader.load) {
                    Load.Loading -> RowsSkeleton()
                    is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
                    is Load.Ready -> if (l.value.isEmpty()) {
                        Centered { EmptyNote("Your list is empty", "Hold OK on any title, or press My List on its page, to save it here.") }
                    } else {
                        val items = when (sort) {
                            "az" -> l.value.sortedBy { it.title.removePrefix("The ").lowercase() }
                            "score" -> l.value.sortedByDescending { it.ratingImdb ?: 0.0 }
                            "unwatched" -> l.value.filter { !it.played }
                            else -> l.value
                        }
                        PosterGrid(null, items, loader::retry, topPad = 0.dp)
                    }
                }
            }
        }
        RequestPanel(open, onClose = { open = null }, onChanged = { tick++ })
    }
}

/** A dense grid of posters, seven across, with a heading and an optional chip bar. Hold OK for actions. */
@Composable
fun PosterGrid(
    title: String?,
    items: List<Item>,
    refresh: () -> Unit,
    modifier: Modifier = Modifier,
    topPad: Dp = G.safeTop + 6.dp,
    firstFocus: FocusRequester? = null,
    subtitle: String? = null,
    chips: (@Composable () -> Unit)? = null,
    caption: ((Item) -> String?)? = null,
) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf<Item?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val shown = items.filter { "*|${it.detailTarget}" !in hidden }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = topPad)) {
            if (title != null) Row(Modifier.padding(start = G.contentX, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                T(title, Type.headline)
                if (subtitle != null) { Gap(w = 12.dp); T(subtitle, Type.meta, Modifier.padding(bottom = 4.dp)) }
            }
            if (chips != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = G.contentX, end = G.safeX, bottom = 6.dp).focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
            LazyVerticalGrid(
                GridCells.Adaptive(G.posterW + 14.dp),
                contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 10.dp, bottom = 60.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(shown, key = { _, it -> it.id }) { i, item ->
                    Column {
                        PosterCard(item, onClick = { nav.go(Route.Details(item.detailTarget)) },
                            modifier = if (i == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier,
                            onMenu = { menu = item })
                        caption?.invoke(item)?.let { Gap(h = 6.dp); T(it, Type.caption, maxLines = 1) }
                    }
                }
            }
        }
        ActionPanel(menu, menu?.let { cardActions(it, null, graph.catalog, nav, scope, hide = { k -> hidden = hidden + k }, refresh = refresh) }.orEmpty()) { menu = null }
    }
}

/** A grid of landscape cards for search results and More Like This. */
@Composable
fun CardGrid(title: String?, items: List<Item>, modifier: Modifier = Modifier, columns: Int = 4, topPad: Dp = G.safeTop + 6.dp, firstFocus: FocusRequester? = null) {
    val nav = LocalNav.current
    Column(modifier.fillMaxSize().padding(top = topPad)) {
        if (title != null) T(title, Type.title, Modifier.padding(start = G.contentX, bottom = 10.dp))
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 6.dp, bottom = 60.dp),
            horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.id }) { i, item ->
                TitleCard(item, onClick = { nav.go(Route.Details(item.detailTarget)) },
                    modifier = if (i == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier)
            }
        }
    }
}

/** A small pill used for sorts and filters. */
@Composable
fun Chip(label: String, selected: Boolean = false, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, focusRequester: FocusRequester? = null, onClick: () -> Unit) {
    Focusable(onClick, shape = RoundedCornerShape(16.dp), scale = 1.04f, ring = false, focusRequester = focusRequester) { f ->
        Row(
            Modifier.background(when { f -> G.focus; selected -> Color(0x40F5F5F2); else -> Color(0x1AF5F5F2) }).padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val c = if (f) Color.Black else if (selected) G.ink else G.inkDim
            T(label, Type.meta, color = c, weight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            if (icon != null) { Gap(w = 6.dp); Icon(icon, 14.dp, c) }
        }
    }
}
