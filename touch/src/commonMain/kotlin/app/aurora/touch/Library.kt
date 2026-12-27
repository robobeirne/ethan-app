package app.aurora.touch

import androidx.compose.foundation.layout.BoxWithConstraints
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.SectionTab
import app.aurora.touch.design.Headed
import app.aurora.touch.design.OverHead
import app.aurora.touch.design.PicturePage
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.ink
import app.aurora.silo.discover.Continue
import app.aurora.touch.design.Arrive
import app.aurora.touch.design.Chip
import app.aurora.touch.design.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import app.aurora.touch.design.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.tap
import androidx.compose.foundation.layout.aspectRatio
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.silo.Item
import app.aurora.touch.library.BrowseFilter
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
 * Featured holds the billboard, the genres, the rows and the strips of networks, studios, directors,
 * sagas and decades; All, Continue, For you and Best of open in place under the strip; Sagas and
 * Networks open their own pages.
 */
@Composable
fun LibraryScreen(kind: String, width: Int) {
    val nav = LocalNav.current
    val word = if (kind == MOVIES) "Films" else "Series"
    // "All films", not "All": the tab says what it holds, so the page needs no second button for it.
    val tabs = remember(kind) { LibraryTabs.of(kind, kids = false).map { when (it.id) { LibraryTabs.ALL -> it.copy(label = "All ${word.lowercase()}"); LibraryTabs.HOME -> it.copy(label = "Featured"); else -> it } } }
    var tab by rememberSaveable(kind) { mutableStateOf(LibraryTabs.HOME) }
    LaunchedEffect(nav.libraryTab) { nav.libraryTab?.let { want -> if (tabs.any { it.id == want }) { tab = want; nav.libraryTab = null } } }
    val choose: (LibraryTabs.Tab) -> Unit = { t ->
        when (t.opens) {
            LibraryTabs.Opens.Page -> nav.go(if (t.id == LibraryTabs.NETWORKS) Way.Networks else Way.Sagas)
            else -> tab = t.id
        }
    }
    val parts: @Composable () -> Unit = { FittingTabs(tabs, tab, choose) }
    SystemBack(tab != LibraryTabs.HOME && nav.pages.isEmpty(), remember { BackDrag() }) { tab = LibraryTabs.HOME }
    SkyBox(follow = tab == LibraryTabs.HOME) {
        if (tab == LibraryTabs.HOME) LibraryHome(kind, word, width) { OverHead(word, parts) }
        else Headed(word, back = false, tabs = parts) { Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    LibraryTabs.ALL -> AllGrid(kind, width)
                    LibraryTabs.FOR_YOU -> ForYouGrid(kind, width)
                    else -> TabGrid(kind, tab, width)
                }
            }
        } }
    }
}

/** How many of [widths], each with [gap] after it, stand in [room] beside a last one of [more]. All of them where all fit. */
internal fun fitting(widths: List<Float>, gap: Float, room: Float, more: Float): Int {
    if (widths.sum() + gap * (widths.size - 1) <= room) return widths.size
    var used = more; var n = 0
    for (w in widths) { if (used + w + gap > room) break; used += w + gap; n++ }
    return n.coerceAtLeast(1)
}

/** The parts of a library page. Where they do not all fit, those that do stand on the line and the others behind More, which says the open one's name when it is among them. */
@Composable
private fun FittingTabs(tabs: List<LibraryTabs.Tab>, tab: String, choose: (LibraryTabs.Tab) -> Unit) {
    val (doors, own) = remember(tabs) { tabs.partition { it.opens == LibraryTabs.Opens.Page } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val say = androidx.compose.ui.text.rememberTextMeasurer(); val d = androidx.compose.ui.platform.LocalDensity.current; val style = Type.title
        // Large words leave room for one or two: the line then scrolls, and no part of the page hides behind More.
        val scrolls = d.fontScale >= PLAIN
        val room = with(d) { maxWidth.toPx() - G.gutter.toPx() * 2 }
        val all = own + doors
        fun wide(s: String, extra: Int) = say.measure(s, style, maxLines = 1).size.width + with(d) { extra.dp.toPx() }
        val n = remember(all, room, style, d) { if (scrolls) all.size else fitting(all.map { wide(it.label, if (it in doors) 36 else 8) }, with(d) { 4.dp.toPx() }, room, wide(own.maxBy { it.label.length }.label, 32)) }
        var open by remember { mutableStateOf(false) }
        val rest = all.drop(n)
        ChipRow(gap = 4) {
            all.take(n).forEach { t -> if (t in doors) app.aurora.touch.design.TabLink(t.label) { choose(t) } else SectionTab(t.label, t.id == tab) { choose(t) } }
            if (rest.isNotEmpty()) SectionTab(rest.firstOrNull { it.id == tab }?.label ?: "More", rest.any { it.id == tab }, opens = true) { open = true }
        }
        ChoiceSheet(if (open) "More" else null, rest.map { it to it.label }, rest.firstOrNull { it.id == tab }, choose, icon = null) { open = false }
    }
}

/** The Home tab of Films or Series: billboard, genres, rows, then strips of tiles. */
@Composable
private fun LibraryHome(kind: String, word: String, width: Int, header: @Composable () -> Unit) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val plays by env.playbacks.collectAsState()
    val profile = env.store.profile?.id
    val load = rememberLoad(kind, env.demo, profile, plays, Prefs.foreignApart, memo = "lib:$kind:${env.demo}") {
        val apart = Prefs.foreignApart
        coroutineScope {
            val fresh = async { serverRows(env.catalog, kind, apart) }
            val doors = async { runCatching { libraryDoors(env.catalog, typeOf(kind), apart) }.getOrNull() }
            val d = runCatching { Shelves.discovery(env.catalog, profile, apart) }.getOrNull()
            val book = async { Continue.book(env.catalog) }
            val rows = libraryHomeRows(d?.library.orEmpty(), kind, fresh.await(), apart, book = book.await())
            LibraryPage(rows, doors.await()).sure(env.catalog) { rows.none { it.items.isNotEmpty() } }
        }
    }
    val waysKey = "ways:$kind:${env.demo}:$profile"
    val ways by produceState(Books.now<LibraryWays>(waysKey, waysKey) ?: LibraryWays(), waysKey) {
        runCatching { Books.get(waysKey, waysKey) { libraryWays(env.catalog, profile, kind) } }.onSuccess { value = it }
    }
    val list = rememberLazyListState()
    ToTop { list.animateScrollToItem(0) }
    val open: (Door) -> Unit = { d -> d.way?.let(nav::go) ?: d.filter?.let { nav.open(Page.Browse(it)) } }
    Arrive(load.state, { it::class }) { s -> when (s) {
        Load.Waiting -> Box(Modifier.fillMaxSize()) { Waiting(bones = app.aurora.touch.design.Bones.Home); header() }
        is Load.Failed -> Column(Modifier.fillMaxSize()) { header(); Problem(s.message, onRetry = load::retry) }
        is Load.Done -> {
            val rows = s.value.rows.filter { it.items.isNotEmpty() }
            if (rows.isEmpty()) {
                Column(Modifier.fillMaxSize()) {
                    header()
                    EmptyNote(if (kind == MOVIES) "No films yet" else "No series yet", "Add a ${if (kind == MOVIES) "film" else "series"} library in Silo to fill this page.")
                }
                return@Arrive
            }
            val featured = remember(rows) { featuredOf(rows) }
            val shelf = remember(rows) { shelfRow(rows) }
            val card = cardWidthDp(width).dp
            CompositionLocalProvider(LocalTopTen provides emptyMap()) {
                PicturePage(word, list) { m -> LazyColumn(m, state = list) {
                    item(key = "billboard") {
                        HeadOver(featured, width, if (app.aurora.touch.design.LocalRoomy.current) 160.dp else 136.dp, header)
                    }
                    s.value.doors?.genres?.takeIf { it.isNotEmpty() }?.let { g -> item(key = "genres") { DoorStrip("Genres", g, word, open) } }
                    items(rows, key = { it.id }) { sec -> SectionRow(sec, sec.id == shelf, card) }
                    libraryStrips(kind, word, s.value.doors?.decades.orEmpty(), ways, rows.flatMap { it.items }.filter { i -> featured?.id != i.id }, open)
                    item(key = "end") { Spacer(Modifier.height(foot(32))) }
                } }
            }
        }
    } }
}

/**
 * The strips under the rows, in the TV's order: networks on Series, decades, then studios,
 * directors and sagas on Films, then More ways in.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.libraryStrips(kind: String, word: String, decades: List<Door>, ways: LibraryWays, shown: List<Item>, open: (Door) -> Unit) {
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
    val more = pictured(moreDoors(kind), shown, decades.mapNotNull { it.art }.toSet())
    if (more.isNotEmpty()) item(key = "more") { DoorStrip("More ways in", more, word, open) }
}

/** [doors] with a picture each: of a title on this page, a different one for each and none in [used], as the strips above have. The best scored one hangs on Best Picture. */
internal fun pictured(doors: List<Door>, shown: List<Item>, used: Set<String> = emptySet()): List<Door> {
    val art = shown.sortedByDescending { it.ratingImdb ?: it.ratingTmdb ?: 0.0 }.mapNotNull { it.backdropUrl ?: it.seriesBackdropUrl }.filter { it.isNotBlank() }.distinct()
    val left = (art.filter { it !in used } + art.filter { it in used }).toMutableList()
    return doors.sortedBy { it.key != "more:bestpicture" }.associate { it.key to left.removeFirstOrNull() }.let { pick -> doors.map { it.wearing(pick[it.key]) } }
}

/** All: every title of the kind, in the order chosen, with the same filters as every other grid. From A to Z the letters stand at its right. */
@Composable
private fun AllGrid(kind: String, width: Int) {
    val env = LocalEnv.current
    val sorts = gridSorts(kind) + moreScoreSorts()
    var f by rememberSaveable(kind, stateSaver = FilterSaver) { mutableStateOf(BrowseFilter(type = typeOf(kind), sort = sorts.first().first)) }
    var letter by rememberSaveable(kind) { mutableStateOf<String?>(null) }
    val asked = f.toQuery(foreignApart = Prefs.foreignApart).copy(skipTotal = true)
    val letters by produceState(emptyList<app.aurora.silo.Letter>(), f, env.demo, Prefs.foreignApart) { value = if (f.sort != "title" || f.scores != null) emptyList() else runCatching { env.catalog.letters(asked) }.getOrDefault(emptyList()) }
    val start = letters.firstOrNull { it.letter == letter }?.position ?: 0
    val reading = remember(f) { mutableStateOf(0) }
    val pager = rememberPager("all", kind, f, start, Prefs.foreignApart, env.demo, env.store.profile?.id, Prefs.mdbKey.isNotEmpty()) { cursor ->
        val p = env.titles(asked.copy(cursor = cursor, seek = start.takeIf { it > 0 && cursor == null })) { reading.value = it }
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
    }.let { p -> if (start == 0) p else p.from(start) { from, count -> env.catalog.query(asked.copy(seek = from.takeIf { it > 0 }, limit = count)).items } }
    Column(Modifier.fillMaxSize()) {
        FilterChips(f, sorts, pager, reading.value) { if (it != f) letter = null; f = it }
        // The letters have a lane of their own: the page's margin and a little of the posters' room.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val strip = letters.size > 1
            Box(Modifier.fillMaxSize()) {
                PagedGrid(pager, width, androidx.compose.runtime.key(f, start) { rememberLazyGridState() }, lane = if (strip) LANE - G.gutter else 0.dp, caption = { scoreCaption(it, asked) ?: gridCaption(it, f.sort) ?: if (strip && width < 600) it.year?.toString().orEmpty() else null },
                    empty = if (f.activeCount > 0) "Nothing matches" to "No ${if (kind == MOVIES) "films" else "series"} on your server fit these filters. Take one off to see more." else "Nothing here" to "Silo returned no titles.")
            }
            if (strip) Box(Modifier.align(Alignment.CenterEnd)) { LetterStrip(letters, letter ?: letters.first().letter) { letter = it.letter } }
        }
    }
}

private const val OTHER = "tmdb:"

/** An in-place tab answered by Silo across the whole server: Continue, Best of, Unwatched, My List. */
@Composable
private fun TabGrid(kind: String, id: String, width: Int) {
    val env = LocalEnv.current
    val ask = LibraryTabs.ask(kind, id) ?: return
    val plays by env.playbacks.collectAsState()
    // Continue is asked again after each playback: what you watched last moves to the front.
    val pager = rememberPager("tab", kind, id, Prefs.foreignApart, env.demo, env.store.profile?.id, if (id == LibraryTabs.CONTINUE) plays else 0) { cursor ->
        if (id == LibraryTabs.CONTINUE) return@rememberPager Continue.cards(env.catalog, kind) to null
        val q = CatalogQuery(type = typeOf(kind), rules = ask.rules, sort = ask.sort, desc = ask.desc, limit = GRID_PAGE).let { if (ask.englishOnly) it.englishOnly(Prefs.foreignApart) else it }
        // Best of with no IMDb scores on the server asks by TMDB score instead, as the TV does. Its cursors say which was asked.
        val b = LibraryTabs.bestByTmdb(kind)
        val other = q.copy(rules = q.rules.filter { it.field != "rating_imdb" } + b.rules, sort = b.sort, desc = b.desc)
        var swapped = cursor?.startsWith(OTHER) == true
        var p = env.catalog.query((if (swapped) other else q).copy(cursor = cursor?.removePrefix(OTHER)))
        if (cursor == null && p.items.isEmpty() && id == LibraryTabs.BEST) { swapped = true; p = env.catalog.query(other) }
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }?.let { if (swapped) OTHER + it else it }
    }
    PagedGrid(pager, width, rememberLazyGridState(), caption = { tabCaption(it, id) }, empty = LibraryTabs.empty(kind, id), resume = id == LibraryTabs.CONTINUE, lead = if (id == LibraryTabs.BEST) "Best of all" else null)
}

/** For you: the titles your taste ranks highest, foreign-language titles apart. */
@Composable
private fun ForYouGrid(kind: String, width: Int) {
    val env = LocalEnv.current
    val profile = env.store.profile?.id
    val load = rememberLoad(kind, env.demo, profile, Prefs.foreignApart) {
        val apart = Prefs.foreignApart
        val d = Shelves.discovery(env.catalog, profile, apart)
        d.taste to d.taste.topPicks(kind, 60).filter { !apart || !it.isForeign }.sure(env.catalog) { it.isEmpty() }
    }
    Arrive(load.state, { it::class }) { s -> when (s) {
        Load.Waiting -> Waiting()
        is Load.Failed -> Problem(s.message, onRetry = load::retry)
        is Load.Done -> {
            val (taste, items) = s.value
            val pager = remember(items) { Pager.of(items) }
            PagedGrid(pager, width, rememberLazyGridState(), caption = { taste.match(it)?.let { m -> "$m% match" } }, empty = LibraryTabs.empty(kind, LibraryTabs.FOR_YOU))
        }
    } }
}

/** My List: what the profile saved, as a grid with a sort that stays put. */
@Composable
fun MyListScreen(width: Int) {
    val env = LocalEnv.current
    var sort by rememberSaveable { mutableStateOf("added") }
    var shelf by rememberSaveable { mutableStateOf("saved") }
    var type by rememberSaveable { mutableStateOf<String?>(null) }
    var unseen by rememberSaveable { mutableStateOf(false) }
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
    // Page after page, however long the list is. A list a server keeps as a row of Home is read from that row.
    val pager = rememberPager("mylist", env.store.profile?.id, env.demo, plays) { cursor ->
        val (row, at) = if (cursor == null) null to null else cursor.substringBefore('|').ifEmpty { null } to cursor.substringAfter('|')
        val s = if (cursor != null) null else env.catalog.home().firstOrNull { it.sectionType.contains("watchlist") || it.title.equals("My List", true) || it.title.equals("Watchlist", true) }
        if (s != null && !s.hasMore) return@rememberPager s.items to null
        val from = row ?: s?.id
        val p = env.catalog.browse(app.aurora.silo.BrowseQuery(source = if (from == null) "watchlist" else "section", sectionId = from, sort = null, cursor = at, limit = 100))
        p.items to p.page?.nextCursor?.takeIf { p.page?.hasMore == true }?.let { "${from.orEmpty()}|$it" }
    }
    val sorts = listOf("added" to "Order added", "az" to "A to Z", "score" to "IMDb score", "tmdb" to "TMDB score")
    val parts = buildList {
        add("saved" to "Titles")
        if (extra?.collections == true) add("collections" to "Collections")
        if (extra?.requests == true) add("requests" to "Requests")
        if (extra?.titles == true) add("notonserver" to "Not on server")
    }
    SkyBox { Headed("My List", back = false) { Column(Modifier.fillMaxSize()) {
        // What was watched and what was hidden live on History; this page holds only what was saved and asked for.
        val tabs: @Composable RowScope.() -> Unit = { if (parts.size > 1) parts.forEach { (id, label) -> SectionTab(label, shelf == id) { shelf = id } } }
        val sift: @Composable RowScope.() -> Unit = {
            Chip("Sort: " + sorts.first { it.first == sort }.second, opens = true) { open = true }
            Chip("Films", selected = type == "movie") { type = if (type == "movie") null else "movie" }
            Chip("Series", selected = type == "series") { type = if (type == "series") null else "series" }
            Chip("Not watched", selected = unseen) { unseen = !unseen }
        }
        // One line where there is room. A phone's tabs fill theirs, and chips behind them would never be seen.
        if (width >= 600 || parts.size <= 1) ChipRow(gap = 4) {
            tabs()
            if (parts.size > 1) Gap(w = 8.dp)
            if (shelf == "saved") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { sift() }
        } else {
            ChipRow(gap = 4) { tabs() }
            if (shelf == "saved") ChipRow(Modifier.padding(bottom = 8.dp)) { sift() }
        }
        if (shelf == "collections") CollectionsGrid(width)
        else if (shelf == "requests") Arrive(requests.state, { it::class }) { l -> when (l) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(l.message, onRetry = requests::retry)
            is Load.Done -> RequestsGrid(l.value, width) { asking = it.asMedia() }
        } }
        else if (shelf == "notonserver") Arrive(savedTitles.state, { it::class }) { l -> when (l) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(l.message, onRetry = savedTitles::retry)
            is Load.Done -> SavedTitlesGrid(l.value, width) { asking = it.asRequest() }
        } }
        else {
            val chosen = type != null || unseen
            val key = Triple(sort, type, unseen)
            PagedGrid(pager, width, rememberLazyGridState(),
                caption = when (sort) { "score" -> { it -> it.ratingImdb?.let { r -> "$r IMDb" } }; "tmdb" -> { it -> it.ratingTmdb?.let { r -> "$r TMDB" } }; else -> null },
                lead = "Next on your list",
                empty = if (!chosen) "Your list is empty" to "Hold any title, or open its page, and press My List to save it here."
                    else "Nothing matches" to "No title on your list fits these choices. Take one off to see more.",
                keep = { Listed.of(it.detailTarget, true) },
                arrange = if (sort == "added" && !chosen) null else remember(key) { { l -> listOrder(l, sort, type, unseen) } })
        }
    } } }
    ChoiceSheet(if (open) "Sort My List by" else null, sorts, sort, { sort = it }) { open = false }
    RequestSheet(asking, onClose = { asking = null }, onChanged = { tick++ })
}

/** My List in the [sort] chosen, with only the [type] and only what is [unseen] where that is asked for. */
internal fun listOrder(all: List<Item>, sort: String, type: String?, unseen: Boolean): List<Item> {
    val some = all.filter { (type == null || (it.isSeries || it.isEpisode) == (type == "series")) && (!unseen || !Changed.played(it)) }
    return when (sort) {
        "az" -> some.sortedBy { it.title.removePrefix("The ").lowercase() }
        "score" -> some.sortedByDescending { it.ratingImdb ?: 0.0 }
        "tmdb" -> some.sortedByDescending { it.ratingTmdb ?: 0.0 }
        else -> some
    }
}

/** Which of My List's extra chips this server and profile have. */
private class ListExtras(val collections: Boolean, val requests: Boolean, val titles: Boolean)

/** What a collection shows of itself: its own picture, else the one of the first title in it. */
@Composable
private fun rememberCover(c: app.aurora.silo.PersonalCollection): String? {
    val env = LocalEnv.current
    val own = c.posterUrl.takeIf { it.isNotBlank() }?.let { env.catalog.imageUrl(it) }
    val lent by androidx.compose.runtime.produceState<String?>(null, c.id) {
        if (own == null) value = runCatching { env.catalog.personalCollectionItems(c.id, null, 1).items.firstOrNull()?.let { it.backdropUrl ?: it.posterUrl } }.getOrNull()
    }
    return own ?: env.catalog.imageUrl(lent)
}

private fun saidOf(c: app.aurora.silo.PersonalCollection) = listOfNotNull("${c.itemCount} titles", "From MDBList, a list site".takeIf { c.fromMdbList }, "Shared".takeIf { c.shared }).joinToString(" · ")

/** One of a few collections on a tablet: its picture across the page, its name on the calm side of it. */
@Composable
private fun WideCollection(c: app.aurora.silo.PersonalCollection, modifier: Modifier) {
    val nav = LocalNav.current
    val lift = rememberLift()
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(G.rPanel)
    Box(modifier.lifts(lift).tap("${c.name}, ${c.itemCount} titles", null) { nav.open(Page.Collection(c.id, c.name, server = false)) }) {
        Lifted(lift, Modifier.fillMaxSize().background(G.surface, shape), shape) {
            app.aurora.touch.design.HeroArt(rememberCover(c), c.name, Modifier.fillMaxSize(), androidx.compose.ui.geometry.Rect(0.56f, 0.2f, 0.9f, 0.7f), app.aurora.touch.design.Melt(left = 0.36f), grey = G.mono, words = app.aurora.touch.design.Words(0.40f, 0.4f))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.42f).padding(24.dp)) {
                T(c.name, Type.page, maxLines = 2)
                T(saidOf(c), Type.meta, Modifier.padding(top = 4.dp), maxLines = 2)
            }
        }
    }
}

/** My List's Collections view: the profile's own collections and those shared with it, as tiles. */
@Composable
private fun CollectionsGrid(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad(env.store.profile?.id, env.demo) { env.catalog.personalCollections() }
    Arrive(load.state, { it::class }) { s -> when (s) {
        Load.Waiting -> Waiting()
        is Load.Failed -> Problem(s.message, onRetry = load::retry)
        is Load.Done -> if (s.value.isEmpty()) {
            var naming by remember { mutableStateOf(false) }
            EmptyNote("No collections yet", "Make one here, then fill it from any title: More, then Add to a collection.") {
                Gap(h = 24.dp)
                PillButton("New collection", Icons.plus, primary = true, onClick = { naming = true })
            }
            if (naming) NewCollection({ naming = false }) { load.retry() }
        }
        // Two or three on a tablet share the page's height, each a picture as wide as the page.
        else if (width >= 840 && windowHigh() >= 600 && s.value.size <= 3) Column(Modifier.fillMaxSize().padding(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24)), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            s.value.forEach { c -> WideCollection(c, Modifier.weight(1f).fillMaxWidth()) }
        }
        else androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            androidx.compose.foundation.lazy.grid.GridCells.Fixed(if (isWide(width)) evenColumns(4, s.value.size) else 2), Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = G.gutter, end = G.gutter, top = 8.dp, bottom = foot(24)),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(s.value.size) { i ->
                val c = s.value[i]
                val lift = rememberLift()
                Column(Modifier.lifts(lift).tap("${c.name}, ${c.itemCount} titles", null) { nav.open(Page.Collection(c.id, c.name, server = false)) }) {
                    Lifted(lift, Modifier.fillMaxWidth().aspectRatio(16f / 9f), androidx.compose.foundation.shape.RoundedCornerShape(G.rCard)) { Art(rememberCover(c), c.name, Modifier.fillMaxSize().ink(lift), placeholder = G.surface, grey = false) }
                    Gap(h = 8.dp)
                    T(c.name, Type.title, maxLines = 2)
                    T(saidOf(c), Type.caption, maxLines = 1)
                }
            }
        }
    } }
}

