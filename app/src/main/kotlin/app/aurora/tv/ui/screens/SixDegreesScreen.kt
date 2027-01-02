package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.silo.lounge.Billed
import app.aurora.silo.lounge.Degrees
import app.aurora.silo.lounge.Looked
import app.aurora.silo.lounge.SixDegrees
import app.aurora.silo.lounge.Star
import app.aurora.tv.LocalGraph
import app.aurora.tv.LoungeTwo
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Keyboard
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The daily puzzle on the Lounge's tile: "Link A to B in 3". Drawn from what this television has learnt, so it asks the server nothing. */
@Composable
fun sixDegreesTileLine(): String {
    val graph = LocalGraph.current
    val puzzle = rememberLoader("six-line" to Triple(graph.store.profile?.id, graph.demo to graph.kids, Today.date)) { listOfNotNull(graph.loungeTwo.puzzle()) }.load.value
    return puzzle?.firstOrNull()?.words ?: "Link two actors by their films"
}

private fun card(b: Billed) = Item(b.id, type = if (b.series) "series" else "movie", title = b.title, year = b.year, posterUrl = b.poster)
private fun member(s: Star) = CastMember(s.name, "", s.photo, s.id)

/**
 * Six degrees on your shelf: two actors, and the shortest chain of titles on this server between
 * them. The day's puzzle stands ready when the page opens, its answer one press away. The search
 * runs off the main thread, says how far it has looked, and stops when the page is left.
 */
@Composable
fun SixDegreesScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val two = graph.loungeTwo
    val scope = rememberCoroutineScope()
    val house = Triple(graph.store.profile?.id, graph.demo to graph.kids, Today.date)
    // A first visit reads a few casts, so there are faces to offer. After that the index answers alone.
    val ready = rememberLoader("six" to house) { two.warm(); listOfNotNull(two.puzzle()) to two.cast().faces(20) }
    val faces = ready.load.value?.second.orEmpty()
    val six = two.sixNow()
    LaunchedEffect(ready.load) { val p = ready.load.value?.first?.firstOrNull(); if (two.sixNow() == null && p != null) two.six(LoungeTwo.Six(p.a, p.b, puzzle = true)) }

    var picking by rememberSaveable { mutableIntStateOf(-1) }
    var looking by remember { mutableStateOf<Looked?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var draws by rememberSaveable { mutableIntStateOf(0) }
    var picks by remember { mutableIntStateOf(0) }
    // What held focus last: Back from a title's page or a person's lands where it left.
    var last by rememberSaveable { mutableStateOf("go") }
    val spots = remember { HashMap<String, FocusRequester>() }
    fun spot(key: String) = spots.getOrPut(key) { FocusRequester() }

    fun find() {
        val s = two.sixNow() ?: return
        val a = s.a ?: return
        val b = s.b ?: return
        job?.cancel()
        looking = Looked(0, 0, 0)
        job = scope.launch {
            try {
                val index = two.cast()
                val r = withContext(Dispatchers.Default) { SixDegrees.search(a, b, index, two.source) { looking = it } }
                two.six(LoungeTwo.Six(a, b, r, r.looked, s.puzzle))
            } finally {
                looking = null
                // What was read is kept even when the page was left halfway.
                graph.scope.launch { two.keepCast() }
            }
        }
    }

    app.aurora.tv.ui.theme.SkyBox {
        if (picking >= 0) {
            ActorPicker(if (picking == 0) "Pick the first actor" else "Pick the second actor", faces, not = if (picking == 0) six?.b else six?.a) { star ->
                job?.cancel()
                two.six(if (picking == 0) LoungeTwo.Six(star, six?.b) else LoungeTwo.Six(six?.a, star))
                last = if (two.sixNow()?.let { it.a != null && it.b != null } == true) "go" else if (picking == 0) "slot1" else "slot0"
                picking = -1
            }
            androidx.activity.compose.BackHandler(enabled = app.aurora.tv.ui.components.FocusTrail.panels == 0) { last = "slot$picking"; picking = -1 }
        } else {
            Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
                MarqueeText("Six Degrees", 40.sp, Modifier.padding(start = G.contentX))
                T("Two actors, and the shortest chain of titles on your shelf between them.", Type.body, Modifier.padding(start = G.contentX, end = G.safeX), maxLines = 1)
                Gap(h = 12.dp)
                Row(Modifier.padding(start = G.contentX, end = G.safeX), verticalAlignment = Alignment.CenterVertically) {
                    ActorSlot(six?.a, "First actor", spot("slot0"), { if (it) last = "slot0" }) { picking = 0 }
                    Gap(w = 8.dp)
                    Icon(Icons.arrowRight, 20.dp, G.muted)
                    Gap(w = 8.dp)
                    ActorSlot(six?.b, "Second actor", spot("slot1"), { if (it) last = "slot1" }) { picking = 1 }
                    Gap(w = 12.dp)
                    val none = six?.result as? Degrees.None
                    PillButton(when {
                        six?.puzzle == true && six.result == null -> "Show the answer"
                        none != null && !none.exhausted -> "Carry on looking"
                        else -> "Find the link"
                    }, Icons.search, onClick = { if (six?.a == null) picking = 0 else if (six.b == null) picking = 1 else find() }, focusRequester = spot("go"), onFocus = { if (it) last = "go" }, lead = true)
                    Gap(w = 8.dp)
                    PillButton("Another pair", Icons.shuffle, onClick = {
                        job?.cancel()
                        draws++
                        scope.launch {
                            val p = withContext(Dispatchers.Default) { SixDegrees.daily(two.cast(), Today.date.toEpochDay() + draws * 7919L) }
                            if (p != null) two.six(LoungeTwo.Six(p.a, p.b, puzzle = true)) else app.aurora.tv.ui.components.Toast.show("This television knows too few casts yet. Pick two actors yourself.")
                        }
                    }, focusRequester = spot("another"), onFocus = { if (it) last = "another" })
                }
                Gap(h = 16.dp)
                val result = six?.result
                val seen = looking
                Row(Modifier.padding(start = G.contentX, end = G.safeX).fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (seen != null) { Spinner(20.dp); Gap(w = 12.dp) }
                    T(when {
                        seen != null -> if (seen.titles + seen.people == 0) "Looking" else seen.words
                        result is Degrees.Found && result.links.isEmpty() -> "One and the same. Pick two different actors."
                        result is Degrees.Found -> (if (result.steps == 1) "Linked in 1 step. " else "Linked in ${result.steps} steps. ") + SixDegrees.sentence(result.links) +
                            if (result.whole) "" else " A shorter chain may exist: find again to look further."
                        result is Degrees.None && result.exhausted -> SixDegrees.noneWords() + ". " + result.looked.words + "."
                        result is Degrees.None -> "No link yet. " + result.looked.words + ", and the search stopped at its limit of ${SixDegrees.CAP} questions. What it read is kept."
                        six?.puzzle == true && six.a != null && six.b != null -> "Today’s puzzle: " + (ready.load.value?.first?.firstOrNull()?.takeIf { it.a.id == six.a.id && it.b.id == six.b.id && draws == 0 }?.words
                            ?: "link ${six.a.name} to ${six.b.name}") + ". Work it out, then show the answer."
                        six?.a != null && six.b != null -> "Ready when you are."
                        ready.load.value == null -> "Reading a few casts from your shelf"
                        else -> "Pick two actors, or take another pair."
                    }, Type.meta, color = G.ink, maxLines = 2)
                }
                Gap(h = 8.dp)
                if (result is Degrees.Found && result.links.isNotEmpty() && seen == null) {
                    val chain = remember(result) { listOf<Any>(result.links.first().from) + result.links.flatMap { listOf(it.title, it.to) } }
                    CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(chain.size, key = { it }) { i ->
                            val key = "chain:$i"
                            when (val e = chain[i]) {
                                is Star -> Box(Modifier.height(144.dp), contentAlignment = Alignment.Center) {
                                    Box(Modifier.focusRequester(spot(key))) { PersonChip(member(e), Modifier) { last = key; nav.go(Route.Person(e.id, e.name)) } }
                                }
                                is Billed -> PosterCard(card(e), { last = key; nav.go(Route.Details(e.id)) }, Modifier.width(96.dp), focusRequester = spot(key), onFocus = { if (it) last = key }, score = false, news = false)
                            }
                        }
                    }
                } else if (seen == null) {
                    // No chain on the page: the faces this television knows, one press from a place of their own.
                    val free = remember(faces, six?.a?.id, six?.b?.id) { faces.filter { it.id != six?.a?.id && it.id != six?.b?.id }.take(12) }
                    if (free.isNotEmpty()) {
                        RowHeading(if (six?.a == null) "Start with a face this television knows" else "Or link ${six.a.name} to one of these")
                        CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(free, key = { it.id }) { s ->
                                PersonChip(member(s), Modifier) {
                                    val now = two.sixNow()
                                    two.six(if (now?.a == null) LoungeTwo.Six(s, now?.b) else LoungeTwo.Six(now.a, s))
                                    last = if (two.sixNow()?.b == null) "slot1" else "go"
                                    picks++
                                }
                            }
                        }
                    }
                }
            }
            LaunchedEffect(picking, ready.load.value != null, picks) {
                if (spots[last]?.focusSoon() != true) spot("go").focusSoon()
            }
        }
    }
}

/** One of the two places: the actor's face and name, or an invitation to pick one. OK opens the picker. */
@Composable
private fun ActorSlot(star: Star?, role: String, fr: FocusRequester, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.size(196.dp, 64.dp), shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = fr, onFocus = onFocus,
        label = if (star == null) "$role. Nobody picked. OK picks one." else "$role: ${star.name}. OK picks another.") { f ->
        Row(Modifier.fillMaxSize().background(if (f) G.fill(0.18f) else G.fill(0.08f)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(G.fill(0.14f)), contentAlignment = Alignment.Center) {
                if (star?.photo != null) Art(star.photo, Modifier.fillMaxSize())
                else if (star != null) T(star.name.split(' ').mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""), Type.label, color = G.inkDim)
                else Icon(Icons.person, 20.dp, G.muted)
            }
            Gap(w = 12.dp)
            Column(Modifier.weight(1f)) {
                T(star?.name ?: "Pick an actor", Type.label, maxLines = 1, color = G.ink)
                T(role, Type.caption, maxLines = 1)
            }
        }
    }
}

/**
 * Picks one actor: the faces this television knows, or whoever the server finds for what is typed.
 * The keys and the search box are Search's own.
 */
@Composable
private fun ActorPicker(title: String, faces: List<Star>, not: Star?, onPick: (Star) -> Unit) {
    val graph = LocalGraph.current
    var query by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Star>?>(null) }
    val keys = remember { FocusRequester() }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { found = null; return@LaunchedEffect }
        delay(320)
        found = withTimeoutOrNull(6_000) { runCatching { graph.catalog.searchPeople(q, 12).map { Star(it.id, it.name, it.photoUrl) } }.getOrNull() }.orEmpty()
    }
    val q = query.trim()
    // Faces already known answer at once; the server's answer follows.
    val shown = (if (q.isEmpty()) faces else faces.filter { it.name.contains(q, ignoreCase = true) } + found.orEmpty()).filter { it.id != not?.id }.distinctBy { it.id }.take(15)
    Row(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
        Column(Modifier.width(280.dp)) {
            MarqueeText(title, 28.sp)
            Gap(h = 12.dp)
            SearchField(query, "An actor’s name")
            Gap(h = 12.dp)
            Keyboard(onKey = { query += it }, onBackspace = { query = query.dropLast(1) }, firstKey = keys, onClear = { query = "" })
            Gap(h = 12.dp)
            PhoneTyping { query = it }
        }
        Gap(w = 32.dp)
        Column(Modifier.weight(1f)) {
            T(when {
                q.isEmpty() && shown.isEmpty() -> "Type a name to find an actor on your server."
                q.isEmpty() -> "Faces from the casts this television has read"
                shown.isEmpty() && found == null -> "Looking"
                shown.isEmpty() -> "Nobody by that name plays on your shelf."
                else -> "Pick one"
            }, Type.body, maxLines = 1)
            Gap(h = 16.dp)
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                shown.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { s -> PersonChip(member(s)) { onPick(s) } } }
                }
            }
        }
    }
    LaunchedEffect(Unit) { keys.focusSoon() }
}
