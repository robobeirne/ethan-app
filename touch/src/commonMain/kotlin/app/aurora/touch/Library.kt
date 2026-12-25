package app.aurora.touch

import app.aurora.silo.discover.Continue
import app.aurora.touch.design.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.CatalogQuery
import app.aurora.silo.HomeSection
import app.aurora.silo.discover.LibraryTabs
import app.aurora.silo.discover.MOVIES
import app.aurora.silo.discover.isForeign
import androidx.compose.foundation.relocation.bringIntoViewRequester
import app.aurora.touch.design.G
import app.aurora.touch.design.notch
import app.aurora.touch.design.Gap
import app.aurora.touch.design.tap
import androidx.compose.foundation.layout.aspectRatio
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.Books
import app.aurora.touch.library.Door
import app.aurora.touch.library.GRID_PAGE
import app.aurora.touch.library.LibraryDoors
import app.aurora.touch.library.LibraryWays
import app.aurora.touch.library.Shelves
import app.aurora.touch.library.Way
import app.aurora.touch.library.englishOnly
import app.aurora.touch.library.filter
import app.aurora.touch.library.gridCaption
import app.aurora.touch.library.gridSorts
import app.aurora.touch.library.libraryDoors
import app.aurora.touch.library.libraryHomeRows
import app.aurora.touch.library.libraryWays
import app.aurora.touch.library.moreDoors
import app.aurora.touch.library.serverRows
import app.aurora.touch.library.sortDescending
import app.aurora.touch.library.tabCaption
import app.aurora.touch.library.typeOf
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** One built page of Films or Series: its rows, and the genre and decade strips. */
class LibraryPage(val rows: List<HomeSection>, val doors: LibraryDoors?)

/**
 * Films or Series as the TV builds them: the page's name and a strip of tabs across the top.
 * Home holds the billboard, the genres, the rows and the strips of networks, studios, directors,
 * sagas and decades; All, Continue, For you and Best of open in place under the strip; Sagas and
 * Networks open their own pages.
 */
@Composable
fun LibraryScreen(kind: String, width: Int) {
    val nav = LocalNav.current
    val word = if (kind == MOVIES) "Films" else "Series"
    // "All films", not "All": the tab says what it holds, so the page needs no second button for it.
    val tabs = remember(kind) { LibraryTabs.of(kind, kids = false).map { if (it.id == LibraryTabs.ALL) it.copy(label = "All ${word.lowercase()}") else it } }
    var tab by rememberSaveable(kind) { mutableStateOf(LibraryTabs.HOME) }
    LaunchedEffect(nav.libraryTab) { nav.libraryTab?.let { want -> if (tabs.any { it.id == want }) { tab = want; nav.libraryTab = null } } }
    val choose: (LibraryTabs.Tab) -> Unit = { t ->
        when (t.opens) {
            LibraryTabs.Opens.Page -> nav.go(if (t.id == LibraryTabs.NETWORKS) Way.Networks else Way.Sagas)
            else -> tab = t.id
        }
    }
    val header: @Composable () -> Unit = {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, bottom = 8.dp)) {
            T(word, Type.display, Modifier.padding(horizontal = G.gutter))
            Spacer(Modifier.height(8.dp))
            TabStrip(tabs, tab, choose)
        }
    }
    SystemBack(tab != LibraryTabs.HOME && nav.pages.isEmpty(), remember { BackDrag() }) { tab = LibraryTabs.HOME }
    SkyBox(follow = tab == LibraryTabs.HOME) {
        if (tab == LibraryTabs.HOME) LibraryHome(kind, word, width, header)
        else Column(Modifier.fillMaxSize()) {
            header()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    LibraryTabs.ALL -> AllGrid(kind, width)
                    LibraryTabs.FOR_YOU -> ForYouGrid(kind, width)
                    else -> TabGrid(kind, tab, width)
                }
            }
        }
    }
}

/**
 * The tabs in one dark pill, the open tab lit, as on the TV. Where they do not fit the width (six tabs
 * on a phone) they wrap to a second line: a strip that runs off the screen edge hides tabs and leaves a
 * sliver of the last one as a tap target far under 44pt.
 */
@Composable
fun TabStrip(tabs: List<LibraryTabs.Tab>, current: String, onPick: (LibraryTabs.Tab) -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // One line that slides: two lines of tabs stood over the picture's best part.
    Row(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEach { t ->
            val on = t.id == current
            val seen = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
            LaunchedEffect(on) { if (on) runCatching { seen.bringIntoView() } }
            Box(
                Modifier.bringIntoViewRequester(seen).heightIn(min = 48.dp).clickable(role = Role.Tab) { haptic.notch(); onPick(t) }.semantics { selected = on; contentDescription = t.label }
                    .padding(vertical = 4.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) G.ink else G.fill(0.10f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { T(t.label, Type.meta, color = if (on) G.ground else G.ink, weight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1) }
        }
    }
}

/** The Home tab of Films or Series: billboard, genres, rows, then strips of tiles. */
@Composable
private fun LibraryHome(kind: String, word: String, width: Int, header: @Composable () -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val profile = env.store.profile?.id
    val load = rememberLoad(kind, env.demo, profile, plays, memo = "lib:$kind:${env.demo}") {
        coroutineScope {
            val fresh = async { serverRows(env.catalog, kind) }
            val doors = async { runCatching { libraryDoors(env.catalog, typeOf(kind), true) }.getOrNull() }
            val d = runCatching { Shelves.discovery(env.catalog, profile, true) }.getOrNull()
            val book = async { Continue.book(env.catalog) }
            val rows = libraryHomeRows(d?.library.orEmpty(), kind, fresh.await(), book = book.await())
            LibraryPage(rows, doors.await()).sure(env.catalog) { rows.none { it.items.isNotEmpty() } }
        }
    }
    val waysKey = "ways:$kind:${env.demo}:$profile"
    val ways by produceState(Books.now<LibraryWays>(waysKey, waysKey) ?: LibraryWays(), waysKey) {
        runCatching { Books.get(waysKey, waysKey) { libraryWays(env.catalog, profile, kind) } }.onSuccess { value = it }
    }
    val list = rememberLazyListState()
    val open: (Door) -> Unit = { d -> d.way?.let(nav::go) ?: d.filter?.let { nav.open(Page.Browse(it)) } }
    when (val s = load.state) {
        Load.Waiting -> Column(Modifier.fillMaxSize()) { header(); Waiting() }
        is Load.Failed -> Column(Modifier.fillMaxSize()) { header(); Problem(s.message, onRetry = load::retry) }
        is Load.Done -> {
            val rows = s.value.rows.filter { it.items.isNotEmpty() }
            if (rows.isEmpty()) {
                Column(Modifier.fillMaxSize()) {
                    header()
                    EmptyNote(if (kind == MOVIES) "No films yet" else "No series yet", "Add a ${if (kind == MOVIES) "film" else "series"} library in Silo to fill this page.")
                }
                return
            }
            val featured = remember(rows) { featuredOf(rows) }
            val shelf = remember(rows) { shelfRow(rows) }
            val card = cardWidthDp(width).dp
            CompositionLocalProvider(LocalTopTen provides emptyMap()) {
                LazyColumn(Modifier.fillMaxSize(), state = list) {
                    item(key = "billboard") {
                        Box {
                            if (featured != null) Billboard(featured, width, head = 136.dp) else Spacer(Modifier.height(120.dp))
                            header()
                        }
                    }
                    s.value.doors?.genres?.takeIf { it.isNotEmpty() }?.let { g -> item(key = "genres") { DoorStrip("Genres", g, word, open) } }
                    items(rows, key = { it.id }) { sec -> SectionRow(sec, sec.id == shelf, card) }
                    libraryStrips(kind, word, s.value.doors?.decades.orEmpty(), ways, open)
                    item(key = "end") { Spacer(Modifier.height(foot(32))) }
                }
            }
        }
    }
}

/**
 * The strips under the rows, in the TV's order: networks on Series, decades, then studios,
 * directors and sagas on Films, then More ways in.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.libraryStrips(kind: String, word: String, decades: List<Door>, ways: LibraryWays, open: (Door) -> Unit) {
    val films = kind == MOVIES
    if (!films && ways.makers.isNotEmpty()) item(key = "networks") {
        val nav = LocalNav.current
        MakerStrip("Networks", ways.makers, onAll = { nav.go(Way.Networks) }) { nav.open(Page.Brand(it.filter())) }
    }
    if (decades.isNotEmpty()) item(key = "decades") { DoorStrip("Decades", decades, word, open) }
    if (films && ways.makers.isNotEmpty()) item(key = "studios") {
        val nav = LocalNav.current
        MakerStrip("Studios", ways.makers, onAll = { nav.go(Way.Studios) }) { nav.open(Page.Brand(it.filter())) }
    }
    if (films && ways.directors.isNotEmpty()) item(key = "directors") {
        val nav = LocalNav.current
        SagaStrip("Directors", ways.directors, onAll = { nav.go(Way.Directors) }) { nav.open(Page.Saga(it.saga.id)) }
    }
    if (films && ways.sagas.isNotEmpty()) item(key = "sagas") {
        val nav = LocalNav.current
        SagaStrip("Sagas", ways.sagas, onAll = { nav.go(Way.Sagas) }) { nav.open(Page.Saga(it.saga.id)) }
    }
    val more = moreDoors(kind)
    if (more.isNotEmpty()) item(key = "more") { DoorStrip("More ways in", more, word, open) }
}

/** All: every title of the kind, in the order chosen. */
@Composable
private fun AllGrid(kind: String, width: Int) {
    val env = LocalEnv.current
    val sorts = remember(kind) { gridSorts(kind) }
    var sort by rememberSaveable(kind) { mutableStateOf(sorts.first().first) }
    var open by remember { mutableStateOf(false) }
    val pager = remember(kind, sort, env.demo, env.store.profile?.id) {
        Pager { cursor ->
            val q = CatalogQuery(type = typeOf(kind), sort = sort, desc = sortDescending(sort), cursor = cursor, limit = GRID_PAGE, skipTotal = true).englishOnly()
            val p = env.catalog.query(q)
            p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = G.gutter, vertical = 4.dp)) {
            Chip("Sort: " + (sorts.firstOrNull { it.first == sort }?.second ?: ""), opens = true) { open = true }
        }
        PagedGrid(pager, width, rememberLazyGridState(), caption = { gridCaption(it, sort) })
    }
    ChoiceSheet(if (open) "Sort ${if (kind == MOVIES) "films" else "series"} by" else null, sorts, sort, { sort = it }) { open = false }
}

/** An in-place tab answered by Silo across the whole server: Continue, Best of, Unwatched, My List. */
@Composable
private fun TabGrid(kind: String, id: String, width: Int) {
    val env = LocalEnv.current
    val ask = LibraryTabs.ask(kind, id) ?: return
    val plays by env.playbacks.collectAsState()
    // Continue is asked again after each playback: what you watched last moves to the front.
    val pager = remember(kind, id, env.demo, env.store.profile?.id, if (id == LibraryTabs.CONTINUE) plays else 0) {
        if (id == LibraryTabs.CONTINUE) return@remember Pager { Continue.titles(env.catalog, kind) to null }
        var q = CatalogQuery(type = typeOf(kind), rules = ask.rules, sort = ask.sort, desc = ask.desc, limit = GRID_PAGE).let { if (ask.englishOnly) it.englishOnly() else it }
        var first = true
        Pager { cursor ->
            var p = env.catalog.query(q.copy(cursor = cursor))
            // Best of with no IMDb scores on the server asks by TMDB score instead, as the TV does.
            if (first && p.items.isEmpty() && id == LibraryTabs.BEST) {
                val b = LibraryTabs.bestByTmdb(kind)
                q = q.copy(rules = q.rules.filter { it.field != "rating_imdb" } + b.rules, sort = b.sort, desc = b.desc)
                p = env.catalog.query(q)
            }
            first = false
            p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
        }
    }
    PagedGrid(pager, width, rememberLazyGridState(), caption = { tabCaption(it, id) }, empty = LibraryTabs.empty(kind, id))
}

/** For you: the titles your taste ranks highest, foreign-language titles apart. */
@Composable
private fun ForYouGrid(kind: String, width: Int) {
    val env = LocalEnv.current
    val profile = env.store.profile?.id
    val load = rememberLoad(kind, env.demo, profile) {
        val d = Shelves.discovery(env.catalog, profile, true)
        d.taste to d.taste.topPicks(kind, 60).filter { !it.isForeign }.sure(env.catalog) { it.isEmpty() }
    }
    when (val s = load.state) {
        Load.Waiting -> Waiting()
        is Load.Failed -> Problem(s.message, onRetry = load::retry)
        is Load.Done -> {
            val (taste, items) = s.value
            val pager = remember(items) { Pager.of(items) }
            PagedGrid(pager, width, rememberLazyGridState(), caption = { taste.match(it)?.let { m -> "$m% match" } }, empty = LibraryTabs.empty(kind, LibraryTabs.FOR_YOU))
        }
    }
}

/** My List: what the profile saved, as a grid with a sort that stays put. */
@Composable
fun MyListScreen(width: Int) {
    val env = LocalEnv.current
    var sort by rememberSaveable { mutableStateOf("added") }
    var shelf by rememberSaveable { mutableStateOf("saved") }
    var open by remember { mutableStateOf(false) }
    val plays by env.playbacks.collectAsState()
    var tick by remember { mutableStateOf(0) }
    var asking by remember { mutableStateOf<app.aurora.silo.RequestMedia?>(null) }
    val extras = rememberLoad(env.store.profile?.id, env.demo) {
        ListExtras(
            runCatching { env.catalog.personalCollections().isNotEmpty() }.getOrDefault(false),
            runCatching { env.catalog.requestStatus().usable }.getOrDefault(false),
            runCatching { env.catalog.watchlistTitlesOn() }.getOrDefault(false),
        )
    }
    val extra = (extras.state as? Load.Done)?.value
    val requests = rememberLoad(env.demo, tick, shelf == "requests") { if (shelf == "requests") env.catalog.myRequests() else emptyList() }
    val savedTitles = rememberLoad(env.demo, tick, shelf == "notonserver") { if (shelf == "notonserver") env.catalog.watchlistTitles() else emptyList() }
    val load = rememberLoad(env.store.profile?.id, env.demo, plays) {
        val home = env.catalog.home()
        val s = home.firstOrNull { it.sectionType.contains("watchlist") || it.title.equals("My List", true) || it.title.equals("Watchlist", true) }
        when {
            s == null -> env.catalog.browse(app.aurora.silo.BrowseQuery(source = "watchlist", sort = null)).items
            s.hasMore -> env.catalog.browse(app.aurora.silo.BrowseQuery(source = "section", sectionId = s.id, sort = null, limit = 200)).items
            else -> s.items
        }
    }
    val sorts = listOf("added" to "Order added", "az" to "A to Z", "score" to "IMDb score", "tmdb" to "TMDB score", "unwatched" to "Not watched")
    SkyBox { Column(Modifier.fillMaxSize()) {
        PlaceHead("My List")
        // The TV's chips: the saved titles with their order, then what was watched and what was hidden.
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = G.gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Saved", selected = shelf == "saved") { shelf = "saved" }
            if (extra?.collections == true) Chip("Collections", selected = shelf == "collections") { shelf = "collections" }
            Chip("Watched", selected = shelf == "watched") { shelf = "watched" }
            Chip("Hidden", selected = shelf == "hidden") { shelf = "hidden" }
            if (extra?.requests == true) Chip("Requests", selected = shelf == "requests") { shelf = "requests" }
            if (extra?.titles == true) Chip("Not on server", selected = shelf == "notonserver") { shelf = "notonserver" }
            if (shelf == "saved") Chip("Sort: " + sorts.first { it.first == sort }.second, opens = true) { open = true }
        }
        if (shelf == "watched") WatchedGrid(width)
        else if (shelf == "hidden") HiddenGrid(width)
        else if (shelf == "collections") CollectionsGrid(width)
        else if (shelf == "requests") when (val l = requests.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(l.message, onRetry = requests::retry)
            is Load.Done -> RequestsGrid(l.value, width) { asking = it.asMedia() }
        }
        else if (shelf == "notonserver") when (val l = savedTitles.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(l.message, onRetry = savedTitles::retry)
            is Load.Done -> SavedTitlesGrid(l.value, width) { asking = it.asRequest() }
        }
        else when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> {
                val all = s.value.filter { Listed.of(it.detailTarget, true) }
                val items = when (sort) {
                    "az" -> all.sortedBy { it.title.removePrefix("The ").lowercase() }
                    "score" -> all.sortedByDescending { it.ratingImdb ?: 0.0 }
                    "tmdb" -> all.sortedByDescending { it.ratingTmdb ?: 0.0 }
                    "unwatched" -> all.filter { !it.played }
                    else -> all
                }
                val pager = remember(items) { Pager.of(items) }
                PagedGrid(pager, width, rememberLazyGridState(),
                    caption = when (sort) { "score" -> { it -> it.ratingImdb?.let { r -> "IMDb $r" } }; "tmdb" -> { it -> it.ratingTmdb?.let { r -> "TMDB $r" } }; else -> null },
                    empty = if (all.isEmpty()) "Your list is empty" to "Hold any title, or open its page, and press My List to save it here."
                        else "Everything here is watched" to "Choose Order added to see your whole list.")
            }
        }
    } }
    ChoiceSheet(if (open) "Sort My List by" else null, sorts, sort, { sort = it }) { open = false }
    RequestSheet(asking, onClose = { asking = null }, onChanged = { tick++ })
}

/** Which of My List's extra chips this server and profile have. */
private class ListExtras(val collections: Boolean, val requests: Boolean, val titles: Boolean)

/** My List's Collections view: the profile's own collections and those shared with it, as tiles. */
@Composable
private fun CollectionsGrid(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad(env.store.profile?.id, env.demo) { env.catalog.personalCollections() }
    when (val s = load.state) {
        Load.Waiting -> Waiting()
        is Load.Failed -> Problem(s.message, onRetry = load::retry)
        is Load.Done -> if (s.value.isEmpty()) EmptyNote("No collections yet", "Open a title, then tap More, then Add to a collection.")
        else androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            androidx.compose.foundation.lazy.grid.GridCells.Fixed(if (isWide(width)) 4 else 2), Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24)),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(s.value.size) { i ->
                val c = s.value[i]
                Column(Modifier.tap("${c.name}, ${c.itemCount} titles", null) { nav.open(Page.Collection(c.id, c.name, server = false)) }) {
                    // No picture of its own: the first title in it lends one. The name stands below, once.
                    val own = c.posterUrl.takeIf { it.isNotBlank() }?.let { env.catalog.imageUrl(it) }
                    val lent by androidx.compose.runtime.produceState<String?>(null, c.id) {
                        if (own == null) value = runCatching { env.catalog.personalCollectionItems(c.id, null, 1).items.firstOrNull()?.let { it.backdropUrl ?: it.posterUrl } }.getOrNull()
                    }
                    Art(own ?: env.catalog.imageUrl(lent), c.name, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(androidx.compose.foundation.shape.RoundedCornerShape(G.rCard)), placeholder = G.surface)
                    Gap(h = 4.dp)
                    T(c.name, Type.label, maxLines = 1)
                    T(listOfNotNull("${c.itemCount} titles", "MDBList".takeIf { c.fromMdbList }, "Shared".takeIf { c.shared }).joinToString(" · "), Type.caption, maxLines = 1)
                }
            }
        }
    }
}

