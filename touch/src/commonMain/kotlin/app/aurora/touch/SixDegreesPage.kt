package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aurora.silo.CastMember
import app.aurora.silo.lounge.Almanac
import app.aurora.silo.lounge.Billed
import app.aurora.silo.lounge.Degrees
import app.aurora.silo.lounge.Looked
import app.aurora.silo.lounge.SixDegrees
import app.aurora.silo.lounge.Star
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.clickable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val SixBlue = Color(0xFF56CCF2)

private fun member(s: Star) = CastMember(s.name, "", s.photo, s.id)

/** The daily puzzle on the Lounge's tile: "Link A to B in 3". Drawn from what this device has learnt, so it asks the server nothing. */
@Composable
internal fun sixDegreesTileLine(): String {
    val env = LocalEnv.current
    val puzzle = (rememberLoad(LoungeTwo.key(env), Almanac.today) {
        val index = LoungeTwo.cast(env)
        val day = Almanac.today.toEpochDays().toLong()
        withContext(Dispatchers.Default) { listOfNotNull(SixDegrees.daily(index, day)) }
    }.state as? Load.Done)?.value
    return puzzle?.firstOrNull()?.words ?: "Link two actors by their films"
}

/**
 * Six degrees on your shelf: two actors, and the shortest chain of titles on this server between
 * them. The day's puzzle stands ready when the page opens, its answer one tap away. The search
 * runs off the main thread, says how far it has looked, and stops when the page is left.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SixDegreesPage(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val held = LoungeTwo.six(env)
    val six = held.value
    // A first visit reads a few casts, so there are faces to offer. After that the index answers alone.
    val ready = (rememberLoad(LoungeTwo.key(env), Almanac.today) {
        LoungeTwo.warm(env)
        val index = LoungeTwo.cast(env)
        val day = Almanac.today.toEpochDays().toLong()
        withContext(Dispatchers.Default) { listOfNotNull(SixDegrees.daily(index, day)) to index.faces(20) }
    }.state as? Load.Done)?.value
    val today = ready?.first?.firstOrNull()
    LaunchedEffect(ready) { if (held.value == null && today != null) held.value = LoungeTwo.Six(today.a, today.b, puzzle = true) }

    var picking by rememberSaveable { mutableIntStateOf(-1) }
    var looking by remember { mutableStateOf<Looked?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var draws by rememberSaveable { mutableIntStateOf(0) }

    fun find() {
        val s = held.value ?: return
        val a = s.a ?: return
        val b = s.b ?: return
        job?.cancel()
        looking = Looked(0, 0, 0)
        val source = LoungeTwo.source(env)
        job = scope.launch {
            try {
                val index = LoungeTwo.cast(env)
                val r = withContext(Dispatchers.Default) { SixDegrees.search(a, b, index, source) { looking = it } }
                held.value = LoungeTwo.Six(a, b, r, r.looked, s.puzzle)
            } finally {
                looking = null
                // What was read is kept even when the page was left halfway.
                LoungeTwo.keepCast(env)
            }
        }
    }

    TwoPage("Six Degrees", "Two actors, and the shortest chain of titles on your shelf between them.", SixBlue) {
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActorSlot(six?.a, "First actor", Modifier.weight(1f)) { picking = 0 }
            ActorSlot(six?.b, "Second actor", Modifier.weight(1f)) { picking = 1 }
        }
        Gap(h = 12.dp)
        val none = six?.result as? Degrees.None
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(when {
                six?.puzzle == true && six.result == null -> "Show the answer"
                none != null && !none.exhausted -> "Carry on looking"
                else -> "Find the link"
            }, Icons.search, onClick = { if (six?.a == null) picking = 0 else if (six.b == null) picking = 1 else find() }, primary = true)
            PillButton("Another pair", Icons.shuffle, onClick = {
                job?.cancel()
                draws++
                val day = Almanac.today.toEpochDays().toLong() + draws * 7919L
                scope.launch {
                    val index = LoungeTwo.cast(env)
                    val p = withContext(Dispatchers.Default) { SixDegrees.daily(index, day) }
                    if (p != null) held.value = LoungeTwo.Six(p.a, p.b, puzzle = true) else Notice.show("This device knows too few casts yet. Pick two actors yourself.")
                }
            })
        }
        Gap(h = 12.dp)
        val result = six?.result
        val seen = looking
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            if (seen != null) { CircularProgressIndicator(Modifier.size(20.dp), color = G.ink, strokeWidth = 2.dp); Gap(w = 12.dp) }
            T(when {
                seen != null -> if (seen.titles + seen.people == 0) "Looking" else seen.words
                result is Degrees.Found && result.links.isEmpty() -> "One and the same. Pick two different actors."
                result is Degrees.Found -> (if (result.steps == 1) "Linked in 1 step. " else "Linked in ${result.steps} steps. ") + SixDegrees.sentence(result.links) +
                    if (result.whole) "" else " A shorter chain may exist: find again to look further."
                result is Degrees.None && result.exhausted -> SixDegrees.noneWords() + ". " + result.looked.words + "."
                result is Degrees.None -> "No link yet. " + result.looked.words + ", and the search stopped at its limit of ${SixDegrees.CAP} questions. What it read is kept."
                six?.puzzle == true && six.a != null && six.b != null -> "Today's puzzle: " + (today?.takeIf { it.a.id == six.a.id && it.b.id == six.b.id && draws == 0 }?.words ?: "link ${six.a.name} to ${six.b.name}") + ". Work it out, then show the answer."
                six?.a != null && six.b != null -> "Ready when you are."
                ready == null -> "Reading a few casts from your shelf"
                else -> "Pick two actors, or take another pair."
            }, Type.body, color = G.ink)
        }
        if (result is Degrees.Found && result.links.isNotEmpty() && seen == null) {
            Gap(h = 8.dp)
            // The chain from top to bottom: a face, the title they share with the next face, and so on.
            Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FaceLine(result.links.first().from) { nav.open(Page.Person(it.id, it.name)) }
                result.links.forEach { l ->
                    TitleLine(l.title) { nav.open(Page.Title(l.title.id, l.title.title)) }
                    FaceLine(l.to) { nav.open(Page.Person(it.id, it.name)) }
                }
            }
        } else if (seen == null) {
            // No chain on the page: the faces this device knows, one tap from a place of their own.
            val free = remember(ready, six?.a?.id, six?.b?.id) { ready?.second.orEmpty().filter { it.id != six?.a?.id && it.id != six?.b?.id }.take(12) }
            if (free.isNotEmpty()) {
                Gap(h = 8.dp)
                T(if (six?.a == null) "Start with a face this device knows" else "Or link ${six.a.name} to one of these", Type.meta, Modifier.semantics { heading() })
                Gap(h = 12.dp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(free, key = { it.id }) { s ->
                        PersonChip(member(s)) {
                            job?.cancel()
                            val now = held.value
                            held.value = if (now?.a == null) LoungeTwo.Six(s, now?.b) else LoungeTwo.Six(now.a, s)
                        }
                    }
                }
            }
        }
    }
    if (picking >= 0) ActorSheet(if (picking == 0) "Pick the first actor" else "Pick the second actor", ready?.second.orEmpty(), not = if (picking == 0) six?.b else six?.a, onClose = { picking = -1 }) { star ->
        job?.cancel()
        held.value = if (picking == 0) LoungeTwo.Six(star, six?.b) else LoungeTwo.Six(six?.a, star)
        picking = -1
    }
}

/** One of the two places: the actor's face and name, or an invitation to pick one. A tap opens the picker. */
@Composable
private fun ActorSlot(star: Star?, role: String, modifier: Modifier, onTap: () -> Unit) {
    val env = LocalEnv.current
    Row(
        modifier.heightIn(min = 64.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.10f)).clickable(role = Role.Button, onClick = onTap)
            .semantics { contentDescription = if (star == null) "$role. Nobody picked. Picks one." else "$role: ${star.name}. Picks another." }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (star != null) Avatar(star.name, star.photo?.let { env.catalog.imageUrl(it) }, 48)
        else Box(Modifier.size(48.dp).clip(G.pill).background(G.fill(0.14f)), contentAlignment = Alignment.Center) { Icon(Icons.person, null, Modifier.size(24.dp), tint = G.inkDim) }
        Gap(w = 8.dp)
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            T(star?.name ?: "Pick an actor", Type.title, maxLines = 2)
            T(role, Type.caption, color = G.inkDim, maxLines = 1)
        }
    }
}

@Composable
private fun FaceLine(star: Star, onTap: (Star) -> Unit) {
    val env = LocalEnv.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button) { onTap(star) }.semantics { contentDescription = "${star.name}. Opens their page." },
        verticalAlignment = Alignment.CenterVertically) {
        Avatar(star.name, star.photo?.let { env.catalog.imageUrl(it) }, 48)
        Gap(w = 12.dp)
        T(star.name, Type.title, Modifier.weight(1f).clearAndSetSemantics { }, maxLines = 2)
    }
}

@Composable
private fun TitleLine(title: Billed, onTap: () -> Unit) {
    val env = LocalEnv.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(G.rCard)).background(G.fill(0.08f)).clickable(role = Role.Button, onClick = onTap)
        .semantics { contentDescription = "was in ${title.title}" + (title.year?.let { ", $it" } ?: "") + ", with. Opens the title." }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(48.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(G.rSmall)).background(G.fill(0.14f))) {
            Art(env.catalog.imageUrl(title.poster), title.title, Modifier.matchParentSize())
        }
        Gap(w = 12.dp)
        Column(Modifier.weight(1f).clearAndSetSemantics { }) {
            T("was in", Type.caption, color = G.inkDim, maxLines = 1)
            T(title.title + (title.year?.let { " ($it)" } ?: ""), Type.title, maxLines = 2)
            T("with", Type.caption, color = G.inkDim, maxLines = 1)
        }
    }
}

/** Picks one actor: the faces this device knows, or whoever the server finds for what is typed. */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ActorSheet(title: String, faces: List<Star>, not: Star?, onClose: () -> Unit, onPick: (Star) -> Unit) {
    val env = LocalEnv.current
    // Each opening starts with an empty field: the name typed for the first actor is not the second's.
    var query by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Star>?>(null) }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { found = null; return@LaunchedEffect }
        delay(320)
        found = withTimeoutOrNull(6_000) { runCatching { env.catalog.searchPeople(q, 12).map { Star(it.id, it.name, it.photoUrl) } }.onFailure { if (it is CancellationException) throw it }.getOrNull() }.orEmpty()
    }
    val q = query.trim()
    // Faces already known answer at once; the server's answer follows.
    val shown = (if (q.isEmpty()) faces else faces.filter { it.name.contains(q, ignoreCase = true) } + found.orEmpty()).filter { it.id != not?.id }.distinctBy { it.id }.take(18)
    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 16.dp)) {
            T(title, Type.sheet, Modifier.semantics { heading() })
            Gap(h = 12.dp)
            SearchField(query, "An actor's name") { query = it }
            Gap(h = 12.dp)
            T(when {
                q.isEmpty() && shown.isEmpty() -> "Type a name to find an actor on your server."
                q.isEmpty() -> "Faces from the casts this device has read"
                shown.isEmpty() && found == null -> "Looking"
                shown.isEmpty() -> "Nobody by that name plays on your shelf."
                else -> "Pick one"
            }, Type.meta)
            Gap(h = 12.dp)
            Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    shown.forEach { s -> PersonChip(member(s)) { onPick(s) } }
                }
            }
        }
    }
}
