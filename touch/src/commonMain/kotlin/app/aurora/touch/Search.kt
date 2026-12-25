package app.aurora.touch

import app.aurora.touch.design.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import app.aurora.touch.library.Door
import app.aurora.touch.library.openDoors
import app.aurora.touch.library.searchGenreDoors
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.BoxSet
import app.aurora.silo.CastMember
import app.aurora.silo.DiscoverRow
import app.aurora.silo.Item
import app.aurora.silo.RequestMedia
import app.aurora.touch.design.G
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.Gap
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.BrowseFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Genre tiles before anything is typed. */
private const val TILES = 8

/** Pause after the last key before asking the server, so each letter does not send a search. */
const val SEARCH_PAUSE_MS = 350L

/** The last few searches, newest first, kept on the device as the TV keeps them. */
object RecentSearches {
    private const val KEY = "search.recent"
    fun all(env: TouchEnv): List<String> = env.keep[KEY].orEmpty().lines().filter { it.isNotBlank() }
    fun set(env: TouchEnv, words: List<String>) { env.keep[KEY] = words.joinToString("\n") }
    fun note(env: TouchEnv, text: String) {
        val t = text.trim().takeIf { it.length >= 2 } ?: return
        env.keep[KEY] = (listOf(t) + all(env).filter { !it.equals(t, true) }).take(8).joinToString("\n")
    }
}

/**
 * The field to type in, for Search and for Settings: one round glass bar, 52 dp high, with a
 * cross that empties it. The keyboard's own microphone takes spoken words.
 */
@Composable
fun SearchField(text: String, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}, onText: (String) -> Unit) {
    val shape = CircleShape
    TextField(
        text, onText, singleLine = true, placeholder = { T(hint, Type.body, color = G.muted, maxLines = 1) }, textStyle = Type.body.copy(color = G.ink, fontSize = 16.sp),
        leadingIcon = { Icon(Icons.search, null, tint = G.inkDim) },
        trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { onText("") }) { Icon(Icons.close, contentDescription = "Clear", tint = G.inkDim) } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onDone() }),
        shape = shape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = G.surfaceHi, unfocusedContainerColor = G.surface, cursorColor = G.accent, focusedTextColor = G.ink, unfocusedTextColor = G.ink,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The last search and its titles, so Back from a result shows them at once. */
private object SearchMemo { var query = ""; var results: List<Item>? = null }

/**
 * Search as on the TV: with nothing typed, recent searches, top picks, genres and what the
 * server could fetch. Typed, the titles, box sets, people, genres and titles not on the server.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(width: Int) {
    val env = LocalEnv.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val nav = LocalNav.current
    var text by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<Load<List<Item>>?>(null) }
    var suggestions by remember { mutableStateOf<List<Item>>(emptyList()) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var tiles by remember { mutableStateOf<List<Door>>(emptyList()) }
    var again by remember { mutableStateOf(0) }
    var requestsOn by remember { mutableStateOf(false) }
    var requestsWhy by remember { mutableStateOf<String?>(null) }
    var requestable by remember { mutableStateOf<List<RequestMedia>>(emptyList()) }
    /** Whether the request service answered for these words: null while it is asked, false when it failed. */
    var asked by remember { mutableStateOf<Boolean?>(null) }
    var discover by remember { mutableStateOf<List<DiscoverRow>>(emptyList()) }
    var boxSets by remember { mutableStateOf<List<BoxSet>>(emptyList()) }
    var serverPeople by remember { mutableStateOf<List<CastMember>>(emptyList()) }
    var open by remember { mutableStateOf<RequestMedia?>(null) }
    var tick by remember { mutableStateOf(0) }
    var recent by remember { mutableStateOf(RecentSearches.all(env)) }
    fun keep() { RecentSearches.note(env, text); recent = RecentSearches.all(env) }

    LaunchedEffect(nav.searchText) { nav.searchText?.let { text = it; nav.searchText = null } }
    LaunchedEffect(env.demo) {
        suggestions = runCatching { env.catalog.home().let { s -> (s.firstOrNull { it.featured } ?: s.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() })?.items.orEmpty().take(12) } }.getOrDefault(emptyList())
        genres = runCatching { env.catalog.facets(null).genres }.getOrDefault(emptyList())
        // The tiles stand at once in their colours; each takes the picture of its best title when that is known.
        tiles = searchGenreDoors(genres).take(TILES)
        if (genres.isNotEmpty()) runCatching { app.aurora.touch.library.Books.get("search-tiles", "${env.demo}:${env.store.profile?.id}:${KidsMode.on}") { openDoors(env.catalog, searchGenreDoors(genres).take(TILES + 4), foreignApart = false) } }
            .getOrNull()?.takeIf { it.size >= 4 }?.let { tiles = it.take(TILES) }
        val status = runCatching { env.catalog.requestStatus() }.getOrNull()
        requestsOn = status?.usable == true
        requestsWhy = requestsOffLine(status)
    }
    // With nothing typed: what's trending and popular that the server doesn't have.
    LaunchedEffect(requestsOn, tick, env.demo) {
        discover = if (!requestsOn) emptyList() else runCatching { env.catalog.requestDiscover() }.getOrDefault(emptyList())
            .map { r -> r.copy(results = r.results.filter { !it.onServer }) }.filter { it.results.isNotEmpty() }.take(6)
    }
    LaunchedEffect(text, env.demo, again) {
        val q = text.trim()
        if (q.length < 2) { results = null; return@LaunchedEffect }
        SearchMemo.results?.takeIf { SearchMemo.query == q }?.let { results = Load.Done(it); return@LaunchedEffect }
        delay(SEARCH_PAUSE_MS)
        if (results !is Load.Done) results = Load.Waiting
        results = try { Load.Done(env.catalog.search(q).also { SearchMemo.query = q; SearchMemo.results = it }) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Load.Failed(failureText(e)) }
    }
    // Box sets and Silo's own people search: best effort, a little after the titles.
    LaunchedEffect(text, env.demo) {
        val q = text.trim()
        if (q.length < 2) { boxSets = emptyList(); serverPeople = emptyList(); return@LaunchedEffect }
        delay(SEARCH_PAUSE_MS)
        boxSets = runCatching { env.catalog.searchBoxSets(q) }.getOrDefault(emptyList())
        serverPeople = runCatching { env.catalog.searchPeople(q, 12).map { CastMember(it.name, "", it.photoUrl, it.id) } }.getOrDefault(emptyList())
    }
    // Titles the server could fetch, asked after the library search, a little later.
    LaunchedEffect(text, requestsOn, tick) {
        val q = text.trim()
        if (!requestsOn || q.length < 2) { requestable = emptyList(); asked = null; return@LaunchedEffect }
        asked = null
        delay(SEARCH_PAUSE_MS + 150)
        runCatching { env.catalog.searchRequests(q).filter { !it.onServer } }
            .onSuccess { requestable = it; asked = true }
            .onFailure { if (it is CancellationException) throw it; requestable = emptyList(); asked = false }
    }

    val moved = rememberSaveable { mutableStateOf(false) }
    val q = text.trim().lowercase()
    val found = (results as? Load.Done)?.value
    val people = remember(found, q, serverPeople) {
        if (q.length < 2) emptyList()
        else (serverPeople + found.orEmpty().flatMap { it.cast + it.crew.map { c -> CastMember(c.name, c.job, c.photoUrl, c.personId) } }
            .filter { it.name.lowercase().split(' ').any { w -> w.startsWith(q) } || it.name.lowercase().startsWith(q) })
            .filter { it.personId != null }.distinctBy { it.personId }.take(12)
    }
    val genreHits = if (q.isEmpty()) genres else genres.filter { it.lowercase().contains(q) }
    val cols = posterColumns(width)
    val cardWidth = if (isWide(width)) 140.dp else 112.dp

    // The tiles arrive after the first rows. A list keeps its place when something comes in above, which
    // would leave them out of sight: until a finger has moved the list, it stays at its top.
    val list = rememberLazyListState()
    LaunchedEffect(tiles.isNotEmpty(), recent.isNotEmpty()) { if (q.length < 2 && !list.isScrollInProgress && list.firstVisibleItemIndex <= 6 && !moved.value) list.scrollToItem(0) }
    LaunchedEffect(list) { androidx.compose.runtime.snapshotFlow { list.isScrollInProgress }.collect { if (it) moved.value = true } }

    SkyBox { Column(Modifier.fillMaxSize()) {
        T("Search", Type.display, Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = G.gutter, top = 12.dp, end = G.gutter).semantics { heading() })
        // The search key keeps the words and puts the keyboard away, so every result can be seen and tapped.
        SearchField(text, "Titles, people, genres", Modifier.padding(horizontal = G.gutter, vertical = 8.dp), onDone = { keep(); keyboard?.hide(); focus.clearFocus() }) { text = it }
        val r = results
        val typed = q.length >= 2
        when {
            typed && (r == null || r == Load.Waiting) -> Waiting()
            r is Load.Failed -> Problem(r.message, onRetry = { results = Load.Waiting; again++ })
            else -> LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = foot(32))) {
                val titles = if (!typed) suggestions else found.orEmpty()
                if (typed && titles.isEmpty() && people.isEmpty() && genreHits.isEmpty() && boxSets.isEmpty()) item(key = "none") {
                    Column(Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) {
                        T("“${text.trim()}” isn't on your server", Type.lead)
                        Gap(h = 8.dp)
                        T(when {
                            !requestsOn -> "Try another spelling, an actor, or a genre."
                            requestable.isNotEmpty() -> "Your server can fetch these. Tap one to ask for it."
                            asked == null -> "Asking what your server can fetch…"
                            asked == false -> "Couldn't ask what your server can fetch."
                            else -> "Your server can't fetch it either. Try another spelling, an actor, or a genre."
                        }, Type.body)
                        if (requestsOn && asked == false) { Gap(h = 16.dp); PillButton("Try again", Icons.restart, onClick = { tick++ }) }
                        if (!requestsOn) requestsWhy?.let { Gap(h = 8.dp); T(it, Type.meta) }
                    }
                }
                if (!typed && recent.isNotEmpty()) item(key = "recent") {
                    Column(Modifier.padding(top = 2.dp)) {
                        Row(Modifier.fillMaxWidth().padding(start = G.gutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            T("Recent searches", Type.lead, Modifier.weight(1f).semantics { heading() })
                            Box(Modifier.heightIn(min = 48.dp).tap("Clear recent searches", null) {
                                val before = recent
                                recent = emptyList()
                                RecentSearches.set(env, emptyList())
                                Notice.undoable("Recent searches cleared", undo = { recent = before; RecentSearches.set(env, before) }, commit = null)
                            }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T("Clear", Type.label, color = G.accent) }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent.take(8).forEach { s -> Chip(s) { text = s } }
                        }
                    }
                }
                // Nothing found is no dead end: the genres stand under the words.
                val none = typed && titles.isEmpty() && people.isEmpty() && genreHits.isEmpty() && boxSets.isEmpty() && requestable.isEmpty()
                if ((!typed || none) && tiles.isNotEmpty()) {
                    item(key = "genre-head") { T("Browse by genre", Type.lead, Modifier.padding(start = G.gutter, end = G.gutter, top = 16.dp, bottom = 8.dp).semantics { heading() }) }
                    val across = if (isWide(width)) 4 else 2
                    tiles.chunked(across).forEachIndexed { i, line ->
                        item(key = "genre-$i") {
                            Row(Modifier.padding(horizontal = G.gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                line.forEach { d -> DoorTile(d, "genre", Modifier.weight(1f).height(if (isWide(width)) 104.dp else 84.dp)) { d.filter?.let { nav.open(Page.Browse(it)) } } }
                                repeat(across - line.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                if (typed && boxSets.isNotEmpty()) item(key = "boxsets") {
                    Column(Modifier.padding(top = 16.dp)) {
                        T("Box sets", Type.lead, Modifier.padding(horizontal = G.gutter))
                        Gap(h = 8.dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                            boxSets.forEach { b ->
                                Column(Modifier.width(cardWidth * 1.6f).tap("${b.title}, box set", null) { keep(); nav.open(Page.BoxSet(b.id, b.libraryId, b.title)) }) {
                                    Art(b.backdropUrl ?: b.posterUrl, b.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rSmall)))
                                    Gap(h = 4.dp)
                                    T(b.title, Type.label, maxLines = 1)
                                    if (b.movieCount > 0) T("${b.movieCount} films", Type.caption, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (titles.isNotEmpty()) {
                    item(key = "titles-head") { T(if (!typed) "Top picks for you" else "Titles", Type.lead, Modifier.padding(start = G.gutter, end = G.gutter, top = 16.dp, bottom = 4.dp)) }
                    titles.chunked(cols).forEachIndexed { i, row ->
                        item(key = "titles-$i") {
                            Row(Modifier.padding(horizontal = G.gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { item -> PosterCard(item, env.catalog, Modifier.weight(1f)) { keep(); nav.open(Page.Title(item.detailTarget, item.title)) } }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                if (people.isNotEmpty()) item(key = "people") {
                    Column(Modifier.padding(top = 16.dp)) {
                        T("People", Type.lead, Modifier.padding(horizontal = G.gutter))
                        Gap(h = 8.dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            people.forEach { p -> PersonChip(p) { keep(); p.personId?.let { nav.open(Page.Person(it, p.name)) } } }
                        }
                    }
                }
                if (requestable.isNotEmpty()) item(key = "requestable") {
                    RequestRow("Not on your server", null, requestable, cardWidth) { open = it }
                }
                if (typed && genreHits.isNotEmpty()) item(key = "genres") {
                    Column(Modifier.padding(start = G.gutter, end = G.gutter, top = 16.dp)) {
                        T("Genres", Type.lead)
                        Gap(h = 8.dp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            genreHits.take(18).forEach { g -> Chip(g) { keep(); nav.open(Page.Browse(BrowseFilter(genre = g, title = g))) } }
                        }
                    }
                }
                if (!typed && discover.isNotEmpty()) {
                    item(key = "discover-head") {
                        Column(Modifier.padding(start = G.gutter, end = G.gutter, top = 24.dp)) {
                            T("Not on your server yet", Type.lead)
                            T("Tap one to ask your server for it.", Type.meta)
                        }
                    }
                    discover.forEach { row -> item(key = "discover-" + row.key) { RequestRow(row.title, null, row.results, cardWidth) { open = it } } }
                }
            }
        }
    } }
    RequestSheet(open, onClose = { open = null }, onChanged = { tick++ })
}

/** A round face with a name and a role. Opens the person's page. */
@Composable
fun PersonChip(p: CastMember, onTap: () -> Unit) {
    val env = LocalEnv.current
    Column(Modifier.width(84.dp).tap(listOfNotNull(p.name, p.character.takeIf { it.isNotBlank() }).joinToString(", "), null, onTap), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(p.name, p.photoUrl?.let { env.catalog.imageUrl(it) }, 72)
        Gap(h = 8.dp)
        T(p.name, Type.caption, color = G.ink, maxLines = 1, align = TextAlign.Center)
        if (p.character.isNotBlank()) T(p.character, Type.caption, maxLines = 1, align = TextAlign.Center)
    }
}
