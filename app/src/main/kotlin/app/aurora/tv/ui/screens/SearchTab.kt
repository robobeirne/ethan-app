package app.aurora.tv.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import app.aurora.tv.ui.components.Keyboard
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Letter grid on the left; results on the right, grouped the way people
 * search: titles, then people, then genres. Results follow each key press.
 * An empty result says so plainly instead of padding the page.
 */
@Composable
fun SearchTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    var query by rememberSaveable { mutableStateOf(graph.pendingSearch?.also { graph.pendingSearch = null } ?: "") }
    var results by remember { mutableStateOf(SearchMemo.results.takeIf { SearchMemo.query == query && query.isNotBlank() }) }
    // A voice search that arrives while this page is already open replaces the query.
    graph.pendingSearch?.let { spoken -> LaunchedEffect(spoken) { query = spoken; graph.pendingSearch = null } }
    // Back from a result lands on that result, not on the keyboard.
    var lastId by rememberSaveable { mutableStateOf<String?>(null) }
    val back = remember { FocusRequester() }
    var menu by remember { mutableStateOf<Item?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var suggestions by remember { mutableStateOf<List<Item>>(emptyList()) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Exception?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val firstKey = remember { FocusRequester() }
    var requestsOn by remember { mutableStateOf(false) }
    // Why a missing title has no request button here, in a line. Null while requests work or the answer is not in.
    var requestsWhy by remember { mutableStateOf<String?>(null) }
    var requestable by remember { mutableStateOf<List<app.aurora.silo.RequestMedia>>(emptyList()) }
    var boxSets by remember { mutableStateOf<List<app.aurora.silo.BoxSet>>(emptyList()) }
    var serverPeople by remember { mutableStateOf<List<CastMember>>(emptyList()) }
    // Box sets and Silo's own people search: best effort, a little after the titles.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { boxSets = emptyList(); serverPeople = emptyList(); return@LaunchedEffect }
        delay(320)
        boxSets = runCatching { graph.catalog.searchBoxSets(q) }.getOrDefault(emptyList())
        serverPeople = runCatching { graph.catalog.searchPeople(q, 12).map { CastMember(it.name, "", it.photoUrl, it.id) } }.getOrDefault(emptyList())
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
        if (lastId != null && results?.any { it.id == lastId } == true) back.focusSoon() else firstKey.focusSoon()
        suggestions = runCatching { featuredRow(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.cachedHome() } ?: graph.catalog.home()) }.getOrDefault(emptyList())
        genres = runCatching { graph.catalog.facets(null).genres }.getOrDefault(emptyList())
        val status = runCatching { graph.catalog.requestStatus() }.getOrNull()
        requestsOn = status?.usable == true
        requestsWhy = requestsOffLine(status)
    }
    // Titles the server could fetch, from Silo's request service. Asked after the library search, a little later.
    LaunchedEffect(query, requestsOn, requestTick) {
        val q = query.trim()
        if (!requestsOn || q.length < 2) { requestable = emptyList(); return@LaunchedEffect }
        delay(500)
        requestable = runCatching { graph.catalog.searchRequests(q).filter { !it.onServer } }.getOrDefault(emptyList())
    }
    LaunchedEffect(query, attempt) {
        val q = query.trim()
        if (q.isEmpty()) { results = null; busy = false; error = null; return@LaunchedEffect }
        if (SearchMemo.query != q) busy = true
        delay(260) // wait for a pause in typing before asking the server
        busy = true
        if (SearchMemo.query == q && SearchMemo.results != null && results != null) { busy = false; return@LaunchedEffect }
        try { results = graph.catalog.search(q); SearchMemo.query = q; SearchMemo.results = results; error = null } catch (c: CancellationException) { throw c } catch (e: Exception) { error = e }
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
    Row(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp).onPreviewKeyEvent { e ->
        if (!onKeys || e.key != Key.MediaPlayPause && e.key != Key.MediaPlay ) false
        else { if (e.type == KeyEventType.KeyDown) scope.launch {
            // The answer to the last letter may still be on its way: wait for it, up to three seconds.
            repeat(30) { if (!busy && runCatching { firstResult.requestFocus() }.getOrDefault(false)) return@launch; delay(100) }
        }; true }
    }) {
        Column(Modifier.padding(start = G.contentX).width(260.dp).onFocusChanged { onKeys = it.hasFocus }) {
            SearchField(query, "Titles, people, genres")
            Gap(h = 12.dp)
            Keyboard(onKey = { if (query.length < 60) query += it }, onBackspace = { query = query.dropLast(1) }, firstKey = firstKey, onClear = { query = "" })
            Gap(h = 12.dp)
            PhoneTyping { query = it }
            Gap(h = 12.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.play, 12.dp, G.muted); Gap(w = 8.dp)
                T("Play goes to the first result", Type.caption, color = G.muted, maxLines = 1)
            }
        }
        Box(Modifier.weight(1f).fillMaxSize()) {
            val shown = results
            when {
                error != null -> app.aurora.tv.ui.components.ErrorPanel(error!!, { error = null; busy = true; attempt++; scope.launch { firstKey.focusSoon() } }, Modifier.align(Alignment.Center), grab = false)
                shown == null && query.isNotBlank() -> Box(Modifier.padding(start = 32.dp, top = 8.dp)) { Spinner(28.dp) }
                else -> LazyColumn(contentPadding = PaddingValues(start = 32.dp, end = G.safeX, bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val titles = if (query.isBlank()) suggestions else shown.orEmpty()
                    if (query.isNotBlank() && titles.isEmpty() && people.isEmpty() && genreHits.isEmpty() && !busy) item {
                        Column(Modifier.width(440.dp)) {
                            T("“${query.trim()}” isn't on your server", Type.title)
                            Gap(h = 8.dp)
                            T(if (requestsOn) "Titles your server can fetch are below. Press one to request it." else "Try another spelling, an actor or a genre.", Type.body)
                            if (!requestsOn) requestsWhy?.let { Gap(h = 8.dp); T(it, Type.meta) }
                        }
                    }
                    val recent = graph.settings.recentSearches.lines().filter { it.isNotBlank() }
                    if (query.isBlank() && recent.isNotEmpty()) item {
                        Column {
                            T("Recent searches", Type.title)
                            Gap(h = 8.dp)
                            Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                recent.take(4).forEach { r -> Chip(r, icon = Icons.search) { query = r } }
                            }
                        }
                    }
                    if (query.isNotBlank() && boxSets.isNotEmpty()) {
                        item { T("Box sets", Type.title) }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(boxSets, key = { it.id }) { b ->
                                    app.aurora.tv.ui.components.CollectionCard(app.aurora.silo.Collection(b.id, b.title, posterUrl = b.posterUrl, backdropUrl = b.backdropUrl, itemCount = b.movieCount)) {
                                        graph.settings.rememberSearch(query); nav.go(Route.BoxSet(b.id, b.libraryId, b.title))
                                    }
                                }
                            }
                        }
                    }
                    if (titles.isNotEmpty()) {
                        item { T(if (query.isBlank()) "Top picks for you" else "Titles", Type.title) }
                        titles.chunked(3).forEachIndexed { line, row ->
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                                    row.forEach { item ->
                                        Box((if (line == 0 && item === row.first()) Modifier.focusRequester(firstResult) else Modifier).onFocusChanged { if (it.hasFocus) lastId = item.id }) {
                                            TitleCard(item, onClick = { graph.settings.rememberSearch(query); openItem(nav, item, graph.settings.okAction == "play") }, width = 168.dp,
                                                modifier = if (item.id == lastId) Modifier.focusRequester(back) else Modifier, onMenu = { menu = item })
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (people.isNotEmpty()) {
                        item { T("People", Type.title) }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(people) { p -> PersonChip(p) { graph.settings.rememberSearch(query); p.personId?.let { nav.go(Route.Person(it, p.name)) } } }
                            }
                        }
                    }
                    if (requestable.isNotEmpty()) {
                        item { T("Not on your server", Type.title) }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(requestable, key = { it.mediaType + it.tmdbId }) { r ->
                                    RequestCard(r.title, r.posterUrl, r.active?.takeIf { it.outcome == "active" }?.cardText, r.active?.download?.percent?.let { it / 100f }, { open = r })
                                }
                            }
                        }
                    }
                    if (genreHits.isNotEmpty()) {
                        item { T(if (query.isBlank()) "Browse by genre" else "Genres", Type.title) }
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                genreHits.take(18).forEach { g -> Chip(g) { nav.go(Route.Browse(BrowseFilter(genre = g))) } }
                            }
                        }
                    }
                    if (query.isBlank() && discover.isNotEmpty()) {
                        item {
                            Column {
                                T("Not on your server yet", Type.title)
                                Gap(h = 4.dp)
                                T("Press one to ask your server for it.", Type.meta)
                            }
                        }
                        discover.forEach { row ->
                            item(key = "discover-" + row.key) {
                                Column {
                                    T(row.title, Type.label, color = G.inkDim)
                                    Gap(h = 8.dp)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        items(row.results, key = { it.mediaType + it.tmdbId }) { r ->
                                            RequestCard(r.title, r.posterUrl, r.active?.takeIf { it.outcome == "active" }?.cardText, r.active?.download?.percent?.let { it / 100f }, { open = r })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (busy && shown != null) Box(Modifier.align(Alignment.TopEnd).padding(end = G.safeX)) { Spinner(20.dp, G.muted) }
        }
    }
    RequestPanel(open, onClose = { open = null }, onChanged = { requestTick++ })
    ActionPanel(menu, menu?.let { cardActions(it, null, graph.catalog, nav, scope, hide = {}, refresh = { SearchMemo.results = null }, canClearProgress = graph.features.clearProgress) }.orEmpty()) { menu = null }
}

/** The last search and its titles, so Back from a result shows them at once. */
object SearchMemo { var query = ""; var results: List<Item>? = null }

/** What is typed so far, in a box over the keys. [hint] says what to type. */
@Composable
internal fun SearchField(query: String, hint: String) {
    Row(
        Modifier.width(260.dp).height(40.dp).clip(RoundedCornerShape(G.rSmall)).background(G.fill(0.12f)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.search, 16.dp, G.muted)
        Gap(w = 8.dp)
        T(query.ifEmpty { hint }, Type.label, color = if (query.isEmpty()) G.muted else G.ink, maxLines = 1)
    }
}

/** A round photo with a name and a role. Opens the person's page. */
@Composable
fun PersonChip(p: CastMember, onClick: () -> Unit) {
    Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Focusable(onClick, Modifier.size(80.dp), shape = CircleShape, label = listOf(p.name, p.character).filter { it.isNotBlank() }.joinToString(", ")) {
            Art(p.photoUrl, Modifier.fillMaxSize().clip(CircleShape))
            if (p.photoUrl == null) T(p.name.split(' ').mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""), Type.title, Modifier.align(Alignment.Center), color = G.inkDim)
        }
        Gap(h = 8.dp)
        T(p.name, Type.meta, color = G.ink, maxLines = 1, align = TextAlign.Center)
        if (p.character.isNotBlank()) T(p.character, Type.caption, maxLines = 1, align = TextAlign.Center)
    }
}

private fun featuredRow(sections: List<app.aurora.silo.HomeSection>): List<Item> =
    (sections.firstOrNull { it.featured } ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() })?.items.orEmpty().take(9)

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
            T("Scan with your phone's camera. Your phone needs the same Wi-Fi as this Fire TV.", Type.caption, maxLines = 3)
        } else T("This Fire TV is on no home network, so a phone can't reach it.", Type.caption, maxLines = 3)
        Gap(h = 8.dp)
        app.aurora.tv.ui.components.PillButton("Done", Icons.check, onClick = { on = false }, focusRequester = done)
    }
    LaunchedEffect(Unit) { done.focusSoon() }
}
