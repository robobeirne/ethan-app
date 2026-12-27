package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.cutAbove
import app.aurora.tv.ui.components.CardRow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusProperties
import app.aurora.tv.ui.components.cardActions
import app.aurora.tv.ui.components.ActionPanel
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.TitleCard
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Letter grid on the left; results on the right, grouped the way people
 * search: titles, then people, then genres. Results follow each key press.
 * An empty result says so, and offers what comes close. Back goes from the results to the keys, then
 * leaves. A result keeps the word and its place for the way back, and a fresh visit starts empty: Recent searches has the word.
 */
@Composable
fun SearchTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf(graph.pendingSearch?.also { graph.pendingSearch = null } ?: "") }
    val firstKey = remember { FocusRequester() }
    var results by remember { mutableStateOf(SearchMemo.results.takeIf { SearchMemo.query == query && query.isNotBlank() }) }
    // A voice search that arrives while this page is already open replaces the query.
    graph.pendingSearch?.let { spoken -> LaunchedEffect(spoken) { query = spoken; graph.pendingSearch = null } }
    // Back from anything on the page lands on it again, not on the keyboard: "title|id", "person|name", "box|id".
    var lastId by rememberSaveable { mutableStateOf<String?>(null) }
    var touched by remember { mutableStateOf(false) }
    // Search chosen again from the menu of another page is a fresh visit too.
    LaunchedEffect(nav.newSearch) { if (nav.newSearch) { nav.newSearch = false; if (graph.pendingSearch == null) { query = ""; lastId = null; touched = false; firstKey.focusSoon() } } }
    // Titles a card's menu has taken away.
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val back = remember { FocusRequester() }
    var menu by remember { mutableStateOf<Item?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var suggestions by remember { mutableStateOf<List<Item>>(emptyList()) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var attempt by remember { mutableStateOf(0) }
    // The words searched for lately, and the one in focus. Menu takes that one away, with an Undo like any other card's.
    var searched by remember { mutableStateOf(graph.settings.recentSearches) }
    var onRecent by remember { mutableStateOf<String?>(null) }
    var wordMenu by remember { mutableStateOf<String?>(null) }
    fun forget(word: String) {
        val was = graph.settings.recentSearches
        firstKey.focusSoonIn(scope)
        graph.settings.forgetSearch(word); searched = graph.settings.recentSearches; onRecent = null
        app.aurora.tv.ui.components.Undo.after("“$word” is off the list") { graph.settings.recentSearches = was; searched = was }
    }
    var requestsOn by remember { mutableStateOf(false) }
    // Why a missing title has no request button here, in a line. Null while requests work or the answer is not in.
    var requestsWhy by remember { mutableStateOf<String?>(null) }
    var requestable by remember { mutableStateOf<List<app.aurora.silo.RequestMedia>>(emptyList()) }
    // The request service gave no answer for this word. Said on the page, with a way to ask again.
    var lookupFailed by remember { mutableStateOf(false) }
    var near by remember { mutableStateOf<List<Item>>(emptyList()) }
    // [near] holds titles a slip or two away, not only ones that begin alike.
    var meant by remember { mutableStateOf(false) }
    var boxSets by remember { mutableStateOf<List<app.aurora.silo.BoxSet>>(emptyList()) }
    var serverPeople by remember { mutableStateOf<List<CastMember>>(emptyList()) }
    // The words the people and box sets on the page answer to. Until then nobody says a name is not there.
    var askedFor by remember { mutableStateOf("") }
    // Box sets and Silo's own people search: best effort, a little after the titles.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { boxSets = emptyList(); serverPeople = emptyList(); askedFor = q; return@LaunchedEffect }
        delay(320)
        coroutineScope {
            val sets = async { withTimeoutOrNull(EXTRAS_MS) { runCatching { graph.catalog.searchBoxSets(q) }.getOrNull() }.orEmpty() }
            serverPeople = withTimeoutOrNull(EXTRAS_MS) { runCatching { graph.catalog.searchPeople(q, 12).map { CastMember(it.name, "", it.photoUrl, it.id) } }.getOrNull() }.orEmpty()
            boxSets = sets.await()
        }
        askedFor = q
    }
    var open by remember { mutableStateOf<app.aurora.silo.RequestMedia?>(null) }
    var requestTick by remember { mutableStateOf(0) }
    // With nothing typed: what's trending and popular that the server doesn't have, from Silo's request service.
    var discover by remember { mutableStateOf<List<app.aurora.silo.DiscoverRow>>(emptyList()) }
    LaunchedEffect(requestsOn, requestTick) {
        if (!requestsOn) { discover = emptyList(); return@LaunchedEffect }
        discover = graph.catalog.requestDiscover()
            .map { r -> r.copy(results = r.results.filter { !it.onServer }) }
            .filter { it.results.isNotEmpty() }.take(6)
    }

    LaunchedEffect(Unit) {
        // What was opened last may come with a later answer (people, box sets): the keys hold focus until then, or until a key is pressed.
        if (lastId == null || !back.focusSoon()) {
            firstKey.focusSoon()
            if (lastId != null) scope.launch { repeat(40) { delay(100); if (touched || runCatching { back.requestFocus() }.getOrDefault(false)) return@launch } }
        }
        suggestions = runCatching { featuredRow(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.cachedHome() } ?: graph.catalog.home()) }.getOrDefault(emptyList())
        genres = runCatching { graph.catalog.facets(null).genres }.getOrDefault(emptyList())
        val status = runCatching { graph.catalog.requestStatus() }.getOrNull()
        requestsOn = status?.usable == true
        requestsWhy = requestsOffLine(status)
    }
    // Titles the server could fetch, from Silo's request service. Asked after the library search, a little later.
    LaunchedEffect(query, requestsOn, requestTick) {
        val q = query.trim()
        lookupFailed = false
        if (!requestsOn || q.length < 2) { requestable = emptyList(); return@LaunchedEffect }
        delay(500)
        try { requestable = graph.catalog.searchRequests(q).filter { !it.onServer } } catch (c: CancellationException) { throw c } catch (e: Exception) { requestable = emptyList(); lookupFailed = true }
    }
    LaunchedEffect(query, attempt) {
        val q = query.trim()
        if (q.isEmpty()) { results = null; near = emptyList(); busy = false; error = null; return@LaunchedEffect }
        if (SearchMemo.query != q) busy = true
        delay(260) // wait for a pause in typing before asking the server
        busy = true
        if (SearchMemo.query == q && SearchMemo.results != null && results != null) { busy = false; return@LaunchedEffect }
        try { results = graph.catalog.search(q); SearchMemo.query = q; SearchMemo.results = results; error = null
            // Nothing under that spelling: a title one slip away is what was meant, or one that starts the same way.
            near = if (results.orEmpty().isEmpty() && q.length > 2) coroutineScope {
                // The slip is in one half of the word: the other half still finds it. What Home shows is looked through as well.
                val halves = listOf(q.take(maxOf(2, q.length / 2)), q.takeLast(maxOf(2, q.length / 2))).distinct().map { h -> async { try { graph.catalog.search(h) } catch (c: CancellationException) { throw c } catch (e: Exception) { emptyList() } } }.awaitAll()
                val pool = halves.flatten() + (graph.memoryHome().orEmpty().flatMap { it.items } + suggestions).map { if (it.isEpisode) null else it }.filterNotNull()
                app.aurora.silo.discover.Near.titles(q, pool).also { meant = it.isNotEmpty() }.ifEmpty { halves.first().take(3) }
            } else emptyList()
        } catch (c: CancellationException) { throw c } catch (e: Exception) { error = e }
        busy = false
    }

    val q = query.trim().lowercase()
    val people: List<CastMember> = remember(results, q, serverPeople) {
        if (q.length < 2) emptyList()
        else (serverPeople + results.orEmpty().flatMap { it.cast + it.crew.map { c -> CastMember(c.name, c.job, c.photoUrl, c.personId) } }
            .filter { it.name.lowercase().split(' ').any { w -> w.startsWith(q) } || it.name.lowercase().startsWith(q) })
            .distinctBy { it.personId ?: it.name.lowercase() }.take(12)
    }
    val genreHits = if (q.isEmpty()) genres else genres.filter { it.lowercase().contains(q) }

    // Play on the remote goes from the keys straight to the first result: two letters, Play, OK.
    val firstResult = remember { FocusRequester() }
    var onKeys by remember { mutableStateOf(false) }
    var onDelete by remember { mutableStateOf(false) }
    var inResults by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = inResults && menu == null && open == null && app.aurora.tv.ui.components.FocusTrail.panels == 0) {
        firstKey.focusSoonIn(scope)
    }
    Row(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp).onPreviewKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown) touched = true
        if (!onKeys || e.key != Key.MediaPlayPause && e.key != Key.MediaPlay ) false
        else { if (e.type == KeyEventType.KeyDown) scope.launch {
            // The answer to the last letter may still be on its way: wait for it, up to three seconds.
            repeat(30) { if (!busy && runCatching { firstResult.requestFocus() }.getOrDefault(false)) return@launch; delay(100) }
        }; true }
    }) {
        Column(Modifier.padding(start = G.contentX).width(260.dp).onFocusChanged { onKeys = it.hasFocus }) {
            SearchField(query, "Titles, people, genres")
            Gap(h = 12.dp)
            SearchKeys(onKey = { if (query.length < 60) query += it }, onDelete = { query = query.dropLast(1) }, onClear = { query = "" }, first = firstKey, onDeleteFocus = { onDelete = it })
            Gap(h = 12.dp)
            val speech = rememberSpeech { query = it }
            PhoneTyping { query = it }
            // Only where this TV takes speech.
            if (speech != null) { Gap(h = 8.dp); app.aurora.tv.ui.components.PillButton("Say it", Icons.mic, onClick = speech) }
            Gap(h = 12.dp)
            // The one line of help says what the key in focus does more than it shows.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (onDelete) Icons.backspace else Icons.play, 12.dp, G.muted); Gap(w = 8.dp)
                T(if (onDelete) "Hold OK to clear it all" else "Play goes to the first result", Type.caption, color = G.muted, maxLines = 1)
            }
        }
        Box(Modifier.weight(1f).fillMaxSize().onFocusChanged { inResults = it.hasFocus }) {
            val shown = results
            // A search which only names a person has that person first, and what they are in under them. The people come after the titles, so the page goes back to its top for them.
            val named = people.isNotEmpty() && shown.orEmpty().none { q in it.title.lowercase() || q in it.seriesTitle.orEmpty().lowercase() }
            // A list keeps its place when something comes in above, and box sets, people and titles come in one after the other: the
            // first result then stood out of sight over the top. From a letter typed until the results have the focus, it stays at its top.
            val top = remember { object { var word = query; var held = lastId == null } }
            // Read here, so that whichever of them changes, this runs before the list is laid out again.
            val parts = listOf(query, shown, people, boxSets, requestable, genreHits, near, suggestions, discover, askedFor, lookupFailed, searched)
            androidx.compose.runtime.SideEffect {
                if (top.word != query) { top.word = query; top.held = true }
                if (inResults) top.held = false
                if (top.held && parts.isNotEmpty()) listState.requestScrollToItem(0)
            }
            when {
                error != null -> app.aurora.tv.ui.components.ErrorPanel(error!!, { error = null; busy = true; attempt++; scope.launch { firstKey.focusSoon() } }, Modifier.align(Alignment.Center), grab = false)
                shown == null && query.isNotBlank() -> Box(Modifier.padding(start = 32.dp, top = 8.dp)) { Spinner(28.dp) }
                else -> KeepInSight(above = 72.dp, below = 56.dp) { LazyColumn(state = listState, contentPadding = PaddingValues(start = 32.dp, end = G.safeX, bottom = 72.dp), verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.softly(listState)) {
                    val titles = (if (query.isBlank()) suggestions else shown.orEmpty()).filter { "*|${it.detailTarget}" !in hidden }
                    fun spot(key: String): Modifier = (if (key == lastId) Modifier.focusRequester(back) else Modifier).onFocusChanged { if (it.hasFocus) lastId = key }
                    val bare = query.isNotBlank() && titles.isEmpty() && people.isEmpty() && boxSets.isEmpty() && genreHits.isEmpty() && !busy
                    val nothing = bare && askedFor == query.trim()
                    if (bare && !nothing) item { Box(Modifier.padding(top = 8.dp)) { Spinner(28.dp) } }
                    if (nothing) item {
                        Column(Modifier.width(500.dp)) {
                            T("“${query.trim()}” isn’t on your server", Type.title)
                            Gap(h = 4.dp)
                            // Only what is on the page is promised.
                            T(if (requestable.isNotEmpty()) "Your server can fetch these. Press one to ask for it." else "Try another spelling, an actor or a genre.", Type.body)
                            Gap(h = 8.dp)
                            if (!requestsOn) requestsWhy?.let { Gap(h = 4.dp); T(it, Type.meta, maxLines = 2) }
                        }
                    }
                    if (lookupFailed && query.isNotBlank()) item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            T("Couldn’t ask what your server can fetch.", Type.meta)
                            Chip("Try again", icon = Icons.restart) { requestTick++; firstKey.focusSoonIn(scope) }
                        }
                    }
                    if (nothing && near.isNotEmpty()) {
                        item(key = head("Close to it")) { Heading(if (meant) "Did you mean" else "Close to it", listState) }
                        item { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { near.forEach { n -> TitleCard(n, onClick = { openItem(nav, n, graph.settings.okAction == "play") }, width = 168.dp, modifier = spot("near|${n.id}"), onMenu = { menu = n }) } } }
                    } else if (nothing && requestable.isEmpty() && suggestions.isNotEmpty()) {
                        item(key = head("Top picks for you")) { Heading("Top picks for you", listState) }
                        item { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { suggestions.take(3).forEach { n -> TitleCard(n, onClick = { openItem(nav, n, graph.settings.okAction == "play") }, width = 168.dp, modifier = spot("near|${n.id}"), onMenu = { menu = n }) } } }
                    }
                    if (nothing && genres.isNotEmpty()) {
                        item(key = head("Browse by genre")) { Heading("Browse by genre", listState) }
                        item { GenreChips(genres.take(8), ::spot, CLEAR_FOOT) { g -> nav.go(Route.Browse(BrowseFilter(genre = g))) } }
                    }
                    val recent = searched.lines().filter { it.isNotBlank() }
                    if (query.isBlank() && recent.isNotEmpty()) item {
                        Column {
                            T("Recent searches", Type.heading)
                            Gap(h = 8.dp)
                            Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                recent.take(4).forEach { r ->
                                    Box(Modifier.onFocusChanged { onRecent = if (it.hasFocus) r else if (onRecent == r) null else onRecent }.onPreviewKeyEvent { e ->
                                        if (e.key != Key.Menu) false else { if (e.type == KeyEventType.KeyDown) wordMenu = r; true }
                                    }) { Chip(r, icon = Icons.search, onLong = { wordMenu = r }) { query = r } }
                                }
                            }
                            // The room is kept, so nothing moves when the line comes.
                            Box(Modifier.padding(top = 8.dp).heightIn(min = 20.dp)) { if (onRecent != null) T("Menu takes it off the list", Type.caption, color = G.muted, maxLines = 1) }
                        }
                    }
                    if (query.isNotBlank() && boxSets.isNotEmpty()) {
                        item(key = head("Box sets")) { Heading("Box sets", listState) }
                        item(key = "boxes") {
                            CardRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(boxSets, key = { it.id }) { b ->
                                    app.aurora.tv.ui.components.CollectionCard(app.aurora.silo.Collection(b.id, b.title, posterUrl = b.posterUrl, backdropUrl = b.backdropUrl, itemCount = b.movieCount), spot("box|${b.id}").size(168.dp, 95.dp)) {
                                        graph.settings.rememberSearch(query); nav.go(Route.BoxSet(b.id, b.libraryId, b.title))
                                    }
                                }
                            }
                        }
                    }
                    fun peopleRow() {
                        if (people.isNotEmpty()) {
                            item(key = head("People")) { Heading("People", listState) }
                            item(key = "people") {
                                CardRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    items(people) { p -> PersonChip(p, spot("person|${p.name}")) { graph.settings.rememberSearch(query); p.personId?.let { nav.go(Route.Person(it, p.name)) } } }
                                }
                            }
                        }
                    }
                    if (named) peopleRow()
                    if (titles.isNotEmpty()) {
                        item(key = head(if (query.isBlank()) "Top picks for you" else "Titles")) { Heading(if (query.isBlank()) "Top picks for you" else "Titles", listState) }
                        titles.chunked(3).forEachIndexed { line, row ->
                            // By name: box sets and people come in above a moment later, and a row known by its place alone would lose the focus it holds.
                            item(key = "titles|$line") {
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    row.forEach { item ->
                                        // Three titles can share a name. The one in focus says which it is, in room kept for it.
                                        var here by remember { mutableStateOf(false) }
                                        Column(Modifier.width(168.dp)) {
                                            Box((if (line == 0 && item === row.first()) Modifier.focusRequester(firstResult) else Modifier).then(spot("title|${item.id}"))) {
                                                TitleCard(item, onClick = { graph.settings.rememberSearch(query); openItem(nav, item, graph.settings.okAction == "play") }, width = 168.dp, onMenu = { menu = item }, onFocus = { here = it })
                                            }
                                            Box(Modifier.padding(top = 8.dp).heightIn(min = 20.dp)) { if (here) T(whyFound(item, query) ?: whichOne(item), Type.caption, color = G.inkDim, maxLines = 1) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!named) peopleRow()
                    if (requestable.isNotEmpty()) {
                        item(key = head("Not on your server")) { Heading("Not on your server", listState) }
                        item {
                            CardRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(requestable, key = { it.mediaType + it.tmdbId }) { r ->
                                    RequestCard(r.title, r.posterUrl, r.active?.takeIf { it.outcome == "active" }?.cardText, r.active?.download?.percent?.let { it / 100f }, { open = r })
                                }
                            }
                        }
                    }
                    if (genreHits.isNotEmpty()) {
                        item(key = head(if (query.isBlank()) "Browse by genre" else "Genres")) { Heading(if (query.isBlank()) "Browse by genre" else "Genres", listState) }
                        item {
                            GenreChips(genreHits.take(18), ::spot, CLEAR_FOOT) { g -> nav.go(Route.Browse(BrowseFilter(genre = g))) }
                        }
                    }
                    if (query.isBlank() && discover.isNotEmpty()) {
                        item(key = head("Not on your server yet")) {
                            Column(Modifier.whole(head("Not on your server yet"), listState)) {
                                T("Not on your server yet", Type.heading)
                                Gap(h = 4.dp)
                                T("Press one to ask your server for it.", Type.meta)
                            }
                        }
                        discover.forEach { row ->
                            item(key = "discover-" + row.key) {
                                Column {
                                    T(row.title, Type.label, color = G.inkDim)
                                    Gap(h = 8.dp)
                                    CardRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        items(row.results, key = { it.mediaType + it.tmdbId }) { r ->
                                            RequestCard(r.title, r.posterUrl, r.active?.takeIf { it.outcome == "active" }?.cardText, r.active?.download?.percent?.let { it / 100f }, { open = r })
                                        }
                                    }
                                }
                            }
                        }
                    }
                } }
            }
            if (busy && shown != null) Box(Modifier.align(Alignment.TopEnd).padding(end = G.safeX)) { Spinner(20.dp, G.muted) }
        }
    }
    RequestPanel(open, onClose = { open = null }, onChanged = { requestTick++ })
    ActionPanel(menu, menu?.let { cardActions(it, null, graph.catalog, nav, scope, 
        // What the menu did shows at once: the card leaves and the next one takes focus, or the server is asked again and the tick appears.
        hide = { key ->
            val near = results.orEmpty().ifEmpty { suggestions }.filter { r -> "*|${r.detailTarget}" !in hidden }
            val at = near.indexOfFirst { r -> r.id == it.id }
            val next = if (at < 0) null else near.getOrNull(at + 1) ?: near.getOrNull(at - 1)
            hidden = hidden + key
            lastId = next?.let { n -> "title|${n.id}" }
            scope.launch { delay(160); if (next == null || !back.focusSoon()) firstKey.focusSoon() }
        },
        unhide = { key -> hidden = hidden - key },
        refresh = {
            SearchMemo.results = null
            if (query.isBlank()) scope.launch { runCatching { featuredRow(graph.catalog.home()) }.onSuccess { suggestions = it } } else attempt++
        }, canClearProgress = graph.features.clearProgress) }.orEmpty()) { menu = null }
    WordMenu(wordMenu, ::forget) { wordMenu = null }
}

/** Asks the TV's own speech page for a search in words. Null where the TV has none, as on most Fire TVs, and in Kids mode, which that page would leave. */
@Composable
private fun rememberSpeech(onText: (String) -> Unit): (() -> Unit)? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ask = remember { android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH) }
    val here = remember { ask.resolveActivity(context.packageManager) != null }
    if (!here || LocalGraph.current.kids) return null
    val page = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let(onText)
    }
    return { runCatching { page.launch(ask) }.onFailure { app.aurora.tv.ui.components.Toast.show("Speech is not answering here. Type it instead.") } }
}

/** The menu of a recent search: Undo while there is something to undo, and the way off the list. */
@Composable
private fun WordMenu(word: String?, onForget: (String) -> Unit, onClose: () -> Unit) {
    val undo = remember(word) { app.aurora.tv.ui.components.Undo.line() }
    app.aurora.tv.ui.components.OptionPanel(word?.let { "“$it”" }, listOfNotNull(undo?.let { "undo" to it }, "off" to "Take it off the list"), null, ticks = false,
        onPick = { v -> if (v == "undo") app.aurora.tv.ui.components.Undo.take() else word?.let(onForget) }, onClose = onClose)
}

/** The last search and its titles, so Back from a result shows them at once. */
object SearchMemo {
    var query = ""
    var results: List<Item>? = null
    fun clear() { query = ""; results = null }
}

private fun FocusRequester.focusSoonIn(scope: kotlinx.coroutines.CoroutineScope) { scope.launch { focusSoon() } }

private fun head(text: String) = "head|$text"

/** The name of a part of the page. */
@Composable
private fun Heading(text: String, list: androidx.compose.foundation.lazy.LazyListState) = T(text, Type.heading, Modifier.whole(head(text), list).semantics { heading() })

/** A heading shows whole or not at all: one that comes to rest in the soft foot of the list waits for the next row. */
private fun Modifier.whole(key: String, list: androidx.compose.foundation.lazy.LazyListState): Modifier = graphicsLayer {
    val i = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
    alpha = if (i == null) 1f else ((list.layoutInfo.viewportEndOffset - 44.dp.toPx() - (i.offset + i.size)) / 12.dp.toPx()).coerceIn(0f, 1f)
}

/** Lets a list run out softly at the screen's safe edge, and at its top by what has gone up past it, so no row and no heading is ever cut across. What has focus stays clear of both: see [KeepInSight]. */
private fun Modifier.softly(list: androidx.compose.foundation.lazy.LazyListState): Modifier = padding(bottom = G.safeBottom).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - 40.dp.toPx(), endY = size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    val gone = list.cutAbove(28.dp.toPx())
    if (gone > 0f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = gone), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
}

/** How far over the soft foot of the list a small thing in focus comes to stand. */
private val CLEAR_FOOT = 56.dp

/** In focus the list scrolls until this stands whole, with [room] free under it and a heading's height over it. */
@Composable
private fun Modifier.standsClear(room: androidx.compose.ui.unit.Dp): Modifier {
    val ask = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    return bringIntoViewRequester(ask).onSizeChanged { size = it }.onFocusChanged {
        if (it.hasFocus) scope.launch { delay(40); val r = with(density) { room.toPx() }; ask.bringIntoView(androidx.compose.ui.geometry.Rect(0f, -r, size.width.toFloat(), size.height + r)) }
    }
}

/** Why a title came up when its name does not hold what was typed: "With Mei Tan", "Directed by Ola Berg". Null when the name says it. */
internal fun whyFound(item: Item, query: String): String? {
    val q = query.trim().lowercase()
    if (q.length < 2 || q in item.title.lowercase() || q in item.seriesTitle.orEmpty().lowercase()) return null
    fun named(n: String) = n.lowercase().let { it.startsWith(q) || it.split(' ').any { w -> w.startsWith(q) } || (' ' in q && q in it) }
    item.crew.firstOrNull { it.job.equals("Director", true) && named(it.name) }?.let { return "Directed by ${it.name}" }
    item.cast.firstOrNull { named(it.name) }?.let { return "With ${it.name}" }
    item.crew.firstOrNull { named(it.name) }?.let { return listOf(it.job, it.name).filter { s -> s.isNotBlank() }.joinToString(": ") }
    return item.genres.firstOrNull { named(it) }?.let { "Genre: $it" }
}

@Composable
private fun GenreChips(names: List<String>, spot: (String) -> Modifier, clear: androidx.compose.ui.unit.Dp, onPick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    names.forEach { g -> Box(spot("genre|$g").standsClear(clear)) { Chip(g) { onPick(g) } } }
}

/**
 * The letters of the search page, six to a row, with Delete and Space standing tall at their right: from
 * any letter both are in the same direction and never more than six presses off. Up from the first row
 * comes round to the last. Holding Delete clears the word.
 */
@Composable
internal fun SearchKeys(onKey: (String) -> Unit, onDelete: () -> Unit, onClear: () -> Unit, first: FocusRequester, onDeleteFocus: (Boolean) -> Unit = {}) {
    // The keys are come back to where they were left: on the letter pressed last, not at the top left.
    var last by rememberSaveable { mutableStateOf("a") }
    val rows = remember { (('a'..'z').map { "$it" } + ('1'..'9').map { "$it" } + "0").chunked(6) }
    val foot = remember { List(6) { FocusRequester() } }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEachIndexed { r, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEachIndexed { c, k ->
                        SearchKey(k, null, k, Modifier.size(34.dp, 40.dp).then(if (r == 0) Modifier.focusProperties { up = foot[c] } else Modifier).then(if (r == rows.lastIndex) Modifier.focusRequester(foot[c]) else Modifier), if (k == last) first else null) { last = k; onKey(k) }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SearchKey(null, Icons.backspace, "Delete", Modifier.size(32.dp, 128.dp).onFocusChanged { onDeleteFocus(it.hasFocus) }, if (last == "del") first else null, onLong = { last = "del"; onClear() }, onClick = { last = "del"; onDelete() })
            SearchKey(null, Icons.space, "Space", Modifier.size(32.dp, 128.dp), if (last == " ") first else null) { last = " "; onKey(" ") }
        }
    }
}

@Composable
private fun SearchKey(text: String?, icon: androidx.compose.ui.graphics.vector.ImageVector?, said: String, modifier: Modifier, fr: FocusRequester?, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Focusable(onClick, modifier, shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, onLongClick = onLong, label = said) { f ->
        Box(Modifier.fillMaxSize().background(app.aurora.tv.ui.components.turning(if (f) G.focus else G.fill(0.12f)).value), contentAlignment = Alignment.Center) {
            val c = if (f) G.onFocus else G.ink
            if (text != null) T(text, Type.label, color = c)
            if (icon != null) Icon(icon, 18.dp, c)
        }
    }
}

/** What is typed so far, in a box over the keys. [hint] says what to type. */
@Composable
internal fun SearchField(query: String, hint: String) {
    Row(
        Modifier.width(260.dp).height(40.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.12f)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.search, 16.dp, G.muted)
        Gap(w = 8.dp)
        T(query.ifEmpty { hint }, Type.label, color = if (query.isEmpty()) G.muted else G.ink, maxLines = 1)
    }
}

/** A round photo with a name and a role. Opens the person's page. Someone without a page stands there and takes no focus. */
@Composable
fun PersonChip(p: CastMember, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val face: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
            Art(p.photoUrl, Modifier.fillMaxSize().clip(CircleShape))
            if (p.photoUrl == null) T(p.name.split(' ').mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""), Type.title, Modifier.align(Alignment.Center), color = G.inkDim)
        }
        if (p.personId == null) Box(Modifier.size(80.dp), content = face)
        else Focusable(onClick, Modifier.size(80.dp), shape = CircleShape, label = listOf(p.name, p.character).filter { it.isNotBlank() }.joinToString(", ")) { face() }
        Gap(h = 8.dp)
        T(p.name, Type.meta, color = G.ink, maxLines = 1, align = TextAlign.Center)
        if (p.character.isNotBlank()) T(p.character, Type.caption, maxLines = 1, align = TextAlign.Center)
    }
}

private fun featuredRow(sections: List<app.aurora.silo.HomeSection>): List<Item> =
    (sections.firstOrNull { it.featured } ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() })?.items.orEmpty().let { it.take(wholeRows(it.size)) }

/**
 * Why Search offers no request for a missing title, said so a viewer knows where the switch is.
 * Null while requests work, and while the server has not answered.
 */
internal fun requestsOffLine(status: app.aurora.silo.FeatureState?): String? = when {
    status == null || status.usable -> null
    status.state == "available" && !status.allowed -> "This profile may not request titles. Whoever runs your server can change that in Silo."
    status.state == "unsupported" -> "This server has no request service, so a missing title cannot be asked for here."
    else -> "Requests are switched off on this server, so a missing title cannot be asked for here. Whoever runs it can turn them on in Silo."
}

/**
 * Type on your phone (0.47): a button under the keyboard. Pressed, it shows a QR code; the phone's
 * camera opens a page served by this Fire TV on the home network, and each letter typed there
 * reaches the search box. The page stops when the code is put away or Search closes.
 */
@Composable
fun PhoneTyping(onText: (String) -> Unit) {
    var on by rememberSaveable { mutableStateOf(false) }
    if (!on) {
        app.aurora.tv.ui.components.PillButton("Type on your phone", Icons.phone, onClick = { on = true })
        return
    }
    val keys = remember { app.aurora.tv.PhoneKeys() }
    val url = remember { keys.start() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { keys.stop() } }
    LaunchedEffect(keys) { keys.text.collect { t -> if (t != null) onText(t) } }
    val done = remember { FocusRequester() }
    Column {
        if (url != null) {
            app.aurora.tv.ui.components.QrCode(url, Modifier.size(150.dp))
            Gap(h = 8.dp)
            T("Scan with your phone’s camera. Your phone needs the same Wi-Fi as this Fire TV.", Type.caption, maxLines = 3)
        } else T("This Fire TV is on no home network, so a phone can’t reach it.", Type.caption, maxLines = 3)
        Gap(h = 8.dp)
        app.aurora.tv.ui.components.PillButton("Done", Icons.check, onClick = { on = false }, focusRequester = done)
    }
    LaunchedEffect(Unit) { done.focusSoon() }
}

/** How many of [n] picks fill rows of three: nine, six or three, never one left over. Fewer than three all show. */
internal fun wholeRows(n: Int): Int = if (n < 3) n else minOf(9, n - n % 3)

/** What tells one title from another of the same name: the year, what it is, and how long. */
internal fun whichOne(item: Item): String = listOfNotNull(
    item.year?.toString(), when { item.isSeries -> "Series"; item.isEpisode -> item.episodeLabel; else -> "Film" },
    app.aurora.tv.ui.components.runtimeText(item.totalSeconds).takeIf { it.isNotBlank() && !item.isSeries },
).joinToString(" · ")

/** People and box sets are an extra: a server slow to answer for them holds the page no longer than this. */
private const val EXTRAS_MS = 4_000L
