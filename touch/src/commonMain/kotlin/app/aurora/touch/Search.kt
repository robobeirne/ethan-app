package app.aurora.touch

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.BoxSet
import app.aurora.silo.CastMember
import app.aurora.silo.DiscoverRow
import app.aurora.silo.Item
import app.aurora.silo.RequestMedia
import app.aurora.touch.design.Chip
import app.aurora.touch.design.ChipRow
import app.aurora.touch.design.G
import app.aurora.touch.design.lifts
import app.aurora.touch.design.rememberLift
import app.aurora.touch.design.Lifted
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Headed
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.Door
import app.aurora.touch.library.openDoors
import app.aurora.touch.library.searchGenreDoors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Genre tiles before anything is typed. */
private const val TILES = 8

/** For a letter or two the titles that are just that lead, then those that begin with it as a word: "M" is not lost among thousands. */
internal fun exactFirst(found: List<Item>, q: String): List<Item> = if (q.length > 2) found else found.sortedBy { when { it.title.equals(q, true) -> 0; it.title.startsWith("$q ", true) -> 1; else -> 2 } }

/** Pause after the last key before asking the server, so each letter does not send a search. */
const val SEARCH_PAUSE_MS = 350L

/** The last few searches of each profile, newest first, kept on the device as the TV keeps them. Nobody sees another's, Kids mode has its own on the same profile, and signing out takes them all. */
object RecentSearches {
    /** Where they stood when the whole household shared them. */
    private const val OLD = "search.recent"
    private const val WHO = "search.recent.who"
    private fun who(env: TouchEnv) = (if (env.demo) "demo" else env.store.profile?.id.orEmpty()) + if (KidsMode.on) ".kids" else ""
    private fun key(id: String) = "$OLD.$id"
    fun all(env: TouchEnv): List<String> = env.keep[key(who(env))].orEmpty().lines().filter { it.isNotBlank() }
    fun set(env: TouchEnv, words: List<String>) {
        val id = who(env)
        env.keep[OLD] = null
        env.keep[key(id)] = words.joinToString("\n")
        env.keep[WHO] = (env.keep[WHO].orEmpty().lines() + id).filter { it.isNotBlank() }.distinct().joinToString("\n")
    }
    fun note(env: TouchEnv, text: String) {
        val t = text.trim().takeIf { it.length >= 2 } ?: return
        set(env, (listOf(t) + all(env).filter { !it.equals(t, true) }).take(8))
    }
    /** Every profile's, at sign-out. */
    fun forget(env: TouchEnv) {
        env.keep[WHO].orEmpty().lines().filter { it.isNotBlank() }.forEach { env.keep[key(it)] = null }
        env.keep[WHO] = null; env.keep[OLD] = null
    }
}

/** What a search shows: everything found, or one kind of it. */
private enum class Only(val word: String) { Films("Films"), Series("Series"), People("People") }

/**
 * The field to type in, for Search and for Settings: one round glass bar, 52 dp high, with a
 * cross that empties it. The keyboard's own microphone takes spoken words.
 */
@Composable
fun SearchField(text: String, hint: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}, focus: androidx.compose.ui.focus.FocusRequester? = null, onText: (String) -> Unit) {
    val shape = G.pill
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
        modifier = modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
    )
}

/**
 * The last search and its titles, so Back from a result shows them at once. They belong to one person
 * under one age limit, and to a minute or two: nobody else finds them, and a later search asks again.
 */
internal object SearchMemo {
    private var who = ""
    private var query = ""
    private var results: List<Item>? = null
    private var since: kotlin.time.TimeMark? = null
    /** Tests set their own clock. */
    var clock: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic
    private fun of(env: TouchEnv) = "${env.demo}|${env.store.profile?.id}|${KidsMode.on}|${Prefs.kidsLevel}"
    fun get(env: TouchEnv, q: String): List<Item>? = results?.takeIf { query == q && who == of(env) && (since?.elapsedNow()?.inWholeSeconds ?: Long.MAX_VALUE) < KEEP_S }
    fun put(env: TouchEnv, q: String, found: List<Item>) { who = of(env); query = q; results = found; since = clock.markNow() }
    fun clear() { who = ""; query = ""; results = null; since = null }
    private const val KEEP_S = 120
}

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
    /** The words [results] are the answer to. Other words in the field have no answer yet. */
    var answered by remember { mutableStateOf<String?>(null) }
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
    /** What the server gave no answer for, in words: people, box sets or both. */
    var sideLost by remember { mutableStateOf<String?>(null) }
    val field = remember { androidx.compose.ui.focus.FocusRequester() }
    var open by remember { mutableStateOf<RequestMedia?>(null) }
    var tick by remember { mutableStateOf(0) }
    var recent by remember { mutableStateOf(RecentSearches.all(env)) }
    var only by rememberSaveable { mutableStateOf<Only?>(null) }
    fun choose(k: Only?) { only = k }
    fun keep() { RecentSearches.note(env, text); recent = RecentSearches.all(env) }
    // One letter is on its way to a word, so it asks nothing by itself. The search key says it is all of it: "M", "X".
    var letter by rememberSaveable { mutableStateOf("") }
    fun short(q: String) = q.length < 2 && (q.isEmpty() || !q.equals(letter, true))

    LaunchedEffect(nav.searchText) { nav.searchText?.let { text = it; nav.searchText = null } }
    LaunchedEffect(env.demo) {
        suggestions = runCatching { env.catalog.home().let { s -> (s.firstOrNull { it.featured } ?: s.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() })?.items.orEmpty().take(12) } }.getOrDefault(emptyList())
        genres = runCatching { env.catalog.facets(null).genres }.getOrDefault(emptyList()).let { g ->
            // A child is offered what Kids mode has titles of, and no more.
            if (KidsMode.on) app.aurora.silo.discover.KidsShelf.genres(g).filter { it in g } else g
        }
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
    LaunchedEffect(text, env.demo, again, letter) {
        val q = text.trim()
        if (short(q)) { results = null; return@LaunchedEffect }
        SearchMemo.get(env, q)?.let { results = Load.Done(it); answered = q; return@LaunchedEffect }
        delay(SEARCH_PAUSE_MS)
        if (results !is Load.Done) results = Load.Waiting
        results = try { Load.Done(exactFirst(env.catalog.search(q), q).also { SearchMemo.put(env, q, it) }) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Load.Failed(failureText(e)) }
        answered = q
    }
    // Box sets and Silo's own people search, a little after the titles. One that gets no answer says so in its place.
    LaunchedEffect(text, env.demo, again, letter) {
        val q = text.trim()
        sideLost = null
        if (short(q)) { boxSets = emptyList(); serverPeople = emptyList(); return@LaunchedEffect }
        delay(SEARCH_PAUSE_MS)
        val sets = runCatching { env.catalog.searchBoxSets(q) }.onFailure { if (it is CancellationException) throw it }
        boxSets = sets.getOrDefault(emptyList())
        val faces = runCatching { env.catalog.searchPeople(q, 12).map { CastMember(it.name, "", it.photoUrl, it.id) } }.onFailure { if (it is CancellationException) throw it }
        serverPeople = faces.getOrDefault(emptyList())
        // A server from before either answers 404: it has none, and that is no fault to tell.
        fun lost(r: Result<*>) = r.exceptionOrNull()?.let { (it as? app.aurora.silo.SiloException)?.status != 404 } == true
        sideLost = when { lost(sets) && lost(faces) -> "People and box sets did not load."; lost(faces) -> "People did not load."; lost(sets) -> "Box sets did not load."; else -> null }
    }
    // Titles the server could fetch, asked after the library search, a little later.
    LaunchedEffect(text, requestsOn, tick, letter) {
        val q = text.trim()
        if (!requestsOn || short(q)) { requestable = emptyList(); asked = null; return@LaunchedEffect }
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
    // Beside large words a poster in a narrow column cuts its facts short: results are then rows, one to a line.
    val rows = !short(q) && androidx.compose.ui.platform.LocalDensity.current.fontScale >= PLAIN
    val cols = if (rows) (if (isWide(width)) 2 else 1) else posterColumns(width)
    // One width for every poster on the page: what is not on the server stands in the columns of what is.
    val cardWidth = if (rows) (if (isWide(width)) 140.dp else 112.dp) else ((width - 32f - 8f * (cols - 1)) / cols).dp

    // The tiles arrive after the first rows. A list keeps its place when something comes in above, which
    // would leave them out of sight: until a finger has moved the list, it stays at its top.
    val list = rememberLazyListState()
    LaunchedEffect(tiles.isNotEmpty(), recent.isNotEmpty()) { if (short(q) && !list.isScrollInProgress && list.firstVisibleItemIndex <= 6 && !moved.value) list.requestScrollToItem(0) }
    LaunchedEffect(list) { androidx.compose.runtime.snapshotFlow { list.isScrollInProgress }.collect { if (it) moved.value = true } }
    // From words to an empty field, or back, the page is another one: it stands at its top, where the recent searches and the genres are.
    val empty = short(q)
    val was = remember { mutableStateOf(empty) }
    LaunchedEffect(empty) { if (was.value != empty) { was.value = empty; moved.value = false; if (empty) only = null; list.requestScrollToItem(0) } }
    // So it is with every other letter: titles, people and box sets come in one after the other, some of them above what is in view.
    // Until a finger moves the list the best answer stands at its top, under the field.
    val word = remember { mutableStateOf(q) }
    if (word.value != q) { word.value = q; moved.value = false }
    val parts = listOf(results, boxSets, serverPeople, requestable, genres, only, answered)
    androidx.compose.runtime.SideEffect { if (!short(q) && !moved.value && parts.isNotEmpty()) list.requestScrollToItem(0) }

    // A second tap on the tab goes to the top and puts the keyboard up.
    ToTop { list.animateScrollToItem(0); runCatching { field.requestFocus() }; keyboard?.show() }
    // The first tap does one thing for everyone, whether they searched before or not: the page comes, with the field at its top,
    // and the keyboard waits for a tap in the field.
    LaunchedEffect(Unit) { nav.chosen = null }

    SkyBox { Headed("Search", back = false) { Column(Modifier.fillMaxSize()) {
        // The search key keeps the words and puts the keyboard away, so every result can be seen and tapped.
        SearchField(text, "Titles, people, genres", Modifier.padding(horizontal = G.gutter, vertical = 8.dp), onDone = { if (text.trim().length == 1) letter = text.trim(); keep(); keyboard?.hide(); focus.clearFocus() }, focus = field) { text = it }
        val r = results
        val typed = !short(q)
        when {
            typed && (r == null || r == Load.Waiting) -> Waiting(bones = app.aurora.touch.design.Bones.Grid)
            r is Load.Failed -> Problem(r.message, onRetry = { results = Load.Waiting; again++ })
            else -> Column(Modifier.fillMaxSize()) {
                // Films, series or people alone. A kind nothing was found of is not offered.
                val kinds = if (!typed) emptyList() else listOfNotNull(
                    Only.Films.takeIf { found.orEmpty().any { !it.isSeries && !it.isEpisode } || boxSets.isNotEmpty() || requestable.any { it.mediaType == "movie" } },
                    Only.Series.takeIf { found.orEmpty().any { it.isSeries || it.isEpisode } || requestable.any { it.mediaType != "movie" } },
                    Only.People.takeIf { people.isNotEmpty() })
                val only = only.takeIf { it in kinds && kinds.size > 1 }
                if (kinds.size > 1) ChipRow(Modifier.padding(bottom = 4.dp)) { kinds.forEach { k -> Chip(k.word, selected = only == k) { choose(if (only == k) null else k) } } }
                // What was found for the words before stands on, quieter, until the answer to these is here.
                val late = typed && answered != text.trim()
                val quiet by androidx.compose.animation.core.animateFloatAsState(if (late) 0.55f else 1f, androidx.compose.animation.core.tween(app.aurora.touch.design.Motion.QUICK), label = "late")
                LazyColumn(Modifier.fillMaxSize().graphicsLayer { alpha = quiet }, list, contentPadding = PaddingValues(bottom = foot(32))) {
                val titles = if (!typed) suggestions else found.orEmpty().filter { only == null || only == Only.Films && !it.isSeries && !it.isEpisode || only == Only.Series && (it.isSeries || it.isEpisode) }
                if (typed && only == null && titles.isEmpty() && people.isEmpty() && genreHits.isEmpty() && boxSets.isEmpty()) if (late) item(key = "wait") { app.aurora.touch.design.Skeleton(app.aurora.touch.design.Bones.Grid, Modifier.height(420.dp)) } else item(key = "none") {
                    Column(Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) {
                        T("“${text.trim()}” isn't on your server", Type.lead)
                        Gap(h = 8.dp)
                        T(when {
                            !requestsOn -> "Try another spelling, an actor, or a genre."
                            requestable.isNotEmpty() && asked == true -> "Your server can fetch these. Tap one to ask for it."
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
                            }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T("Clear", Type.label, color = G.ink) }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent.take(8).forEach { s ->
                                RecentChip(s, onRemove = {
                                    val before = recent
                                    recent = before - s
                                    RecentSearches.set(env, recent)
                                    Notice.undoable("“$s” removed", undo = { recent = before; RecentSearches.set(env, before) }, commit = null)
                                }) { text = s }
                            }
                        }
                    }
                }
                // Nothing found is no dead end: the genres stand under the words.
                val none = typed && only == null && titles.isEmpty() && people.isEmpty() && genreHits.isEmpty() && boxSets.isEmpty() && requestable.isEmpty()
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
                if (typed && boxSets.isNotEmpty() && (only == null || only == Only.Films)) item(key = "boxsets") {
                    Column(Modifier.padding(top = 16.dp)) {
                        T("Box sets", Type.lead, Modifier.padding(horizontal = G.gutter))
                        Gap(h = 8.dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                            boxSets.forEach { b ->
                                Column(Modifier.width(cardWidth * 1.6f).tap("${b.title}, box set", null) { keep(); nav.open(Page.BoxSet(b.id, b.libraryId, b.title)) }) {
                                    Art(b.backdropUrl ?: b.posterUrl, b.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rSmall)))
                                    Gap(h = 4.dp)
                                    T(b.title, Type.label, maxLines = 2)
                                    if (b.movieCount > 0) T("${b.movieCount} films", Type.caption, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (typed && only == null) sideLost?.let { words -> item(key = "side-lost") { LostLine(words, Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) { again++ } } }
                if (titles.isNotEmpty()) {
                    item(key = "titles-head") { T(if (!typed) "Top picks for you" else "Titles", Type.lead, Modifier.padding(start = G.gutter, end = G.gutter, top = 16.dp, bottom = 4.dp)) }
                    titles.chunked(cols).forEachIndexed { i, row ->
                        item(key = "titles-$i") {
                            Row(Modifier.padding(horizontal = G.gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { item -> if (typed) Found(item, q, Modifier.weight(1f), rows) { keep(); nav.open(Page.Title(item.detailTarget, item.title)) } else PosterCard(item, env.catalog, Modifier.weight(1f)) { keep(); nav.open(Page.Title(item.detailTarget, item.title)) } }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                if (people.isNotEmpty() && (only == null || only == Only.People)) item(key = "people") {
                    Column(Modifier.padding(top = 16.dp)) {
                        T("People", Type.lead, Modifier.padding(horizontal = G.gutter))
                        Gap(h = 8.dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            people.forEach { p -> PersonChip(p) { keep(); p.personId?.let { nav.open(Page.Person(it, p.name)) } } }
                        }
                    }
                }
                val fetch = requestable.filter { only == null || only == Only.Films && it.mediaType == "movie" || only == Only.Series && it.mediaType != "movie" }
                if (fetch.isNotEmpty()) item(key = "requestable") {
                    RequestRow("Not on your server", null, fetch, cardWidth) { open = it }
                }
                // With other results on the page the request service failing is one line, not the page's own words.
                else if (typed && !none && titles.isNotEmpty() && requestsOn && asked == false) item(key = "requestable-lost") {
                    LostLine("What your server can fetch did not load.", Modifier.padding(horizontal = G.gutter, vertical = 8.dp)) { tick++ }
                }
                if (typed && genreHits.isNotEmpty() && only == null) item(key = "genres") {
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
            } }
        }
    } } }
    RequestSheet(open, onClose = { open = null }, onChanged = { tick++ })
}

/** One line for a part of a page that did not load, with its own way to ask again. The rest of the page stays. */
@Composable
fun LostLine(words: String, modifier: Modifier = Modifier, onRetry: () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        T(words, Type.body, Modifier.weight(1f), color = G.inkDim)
        Gap(w = 12.dp)
        PillButton("Try again", onClick = onRetry)
    }
}

/** A search made before: a tap makes it again, its cross takes it off the list. */
@Composable
private fun RecentChip(words: String, onRemove: () -> Unit, onTap: () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { Box(Modifier.fillMaxWidth().height(36.dp).clip(G.pill).background(G.fill(0.10f))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.heightIn(min = 48.dp).tap(words, null, "Search", onTap).padding(start = 16.dp), contentAlignment = Alignment.Center) { T(words, Type.meta, color = G.ink, weight = FontWeight.Medium, maxLines = 1) }
            Box(Modifier.size(44.dp, 48.dp).tap("Remove $words", null, "Remove", onRemove), contentAlignment = Alignment.Center) { Icon(Icons.close, null, Modifier.size(16.dp), tint = G.inkDim) }
        }
    }
}

/** A round face with a name and a role. Opens the person's page. */
@Composable
fun PersonChip(p: CastMember, onTap: () -> Unit) {
    val env = LocalEnv.current
    val lift = rememberLift()
    Column(Modifier.width(84.dp).lifts(lift).tap(listOfNotNull(p.name, p.character.takeIf { it.isNotBlank() }).joinToString(", "), null, onTap), horizontalAlignment = Alignment.CenterHorizontally) {
        Lifted(lift, Modifier.size(72.dp), androidx.compose.foundation.shape.CircleShape) { Avatar(p.name, p.photoUrl?.let { env.catalog.imageUrl(it) }, 72) }
        Gap(h = 8.dp)
        T(p.name, Type.caption, color = G.ink, maxLines = 2, align = TextAlign.Center)
        if (p.character.isNotBlank()) T(p.character, Type.caption, maxLines = 2, align = TextAlign.Center)
    }
}

/** Why a title is among the finds when its name does not hold the words: who is in it, who made it, or its kind. Null when the name says it. */
internal fun whyFound(item: Item, typed: String): String? {
    fun plain(s: String) = app.aurora.silo.foldAccents(s).lowercase().trim()
    val q = plain(typed)
    fun has(s: String?) = s != null && plain(s).contains(q)
    if (q.isEmpty() || has(item.title) || has(item.seriesTitle)) return null
    item.cast.firstOrNull { has(it.name) }?.let { return "With ${it.name}" }
    item.crew.firstOrNull { has(it.name) }?.let { c -> return if (c.job.equals("Director", true)) "Directed by ${c.name}" else c.job.ifBlank { null }?.let { "$it: ${c.name}" } ?: "By ${c.name}" }
    item.cast.firstOrNull { has(it.character) }?.let { return "${it.name} as ${it.character}" }
    item.originalTitle?.takeIf { has(it) }?.let { return it }
    return (item.genres + item.studios + item.networks).firstOrNull { has(it) }
}

/** The name with the typed letters bold. */
internal fun typedIn(name: String, typed: String, ink: Color): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(name)
    val at = if (typed.isBlank()) -1 else name.indexOf(typed.trim(), ignoreCase = true)
    if (at >= 0) addStyle(androidx.compose.ui.text.SpanStyle(color = ink, fontWeight = FontWeight.Bold), at, at + typed.trim().length)
}

/** A find: its picture, its name in type with the typed letters bold, and one quiet line, why it is here or else its year. */
@Composable
private fun Found(item: Item, typed: String, modifier: Modifier, row: Boolean, onTap: () -> Unit) {
    val env = LocalEnv.current
    val why = remember(item, typed) { whyFound(item, typed) }
    val quiet = why ?: posterLine(item).takeIf { it != item.title && !KidsMode.on }
    // The words stand under the poster, so its menu shows there too. A child's cards keep to the picture and the name.
    val dots = LocalDots.current || !row && !KidsMode.on
    val ink = G.ink
    // The words belong to the poster: a finger on them opens the title too.
    val opens = Modifier.pointerInput(item.id) { detectTapGestures { onTap() } }
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m.then(opens)) {
            androidx.compose.foundation.text.BasicText(remember(item.title, typed, ink) { typedIn(item.title, typed, ink) }, Modifier.padding(top = if (dots || row) 0.dp else 8.dp),
                style = Type.meta.copy(color = G.inkDim), maxLines = if (row) 3 else 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (!dots || row) quiet?.let { T(it, Type.caption, color = G.inkDim, maxLines = if (row) 3 else if (why != null) 2 else 1) }
        }
    }
    if (row) Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PosterCard(item, env.catalog, Modifier.width(96.dp), named = false, onTap = onTap)
        Gap(w = 16.dp)
        words(Modifier.weight(1f))
        if (!KidsMode.on) MoreDots("Options for ${item.title}", bare = true) { CardMenu.open(item) }
    }
    else Column(modifier) {
        if (dots) PosterCard(item, env.catalog, line = quiet ?: "", onTap = onTap)
        else PosterCard(item, env.catalog, named = false, onTap = onTap)
        words(Modifier.fillMaxWidth())
    }
}
