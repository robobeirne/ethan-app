package app.ethan.tv.ui.screens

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
import androidx.compose.ui.unit.dp
import app.ethan.silo.CastMember
import app.ethan.silo.Item
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icon
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.Keyboard
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.TitleCard
import app.ethan.tv.ui.components.focusSoon
import app.ethan.tv.ui.components.friendly
import app.ethan.tv.ui.nav.BrowseFilter
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.nav.Route
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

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
    var results by remember { mutableStateOf<List<Item>?>(null) }
    var suggestions by remember { mutableStateOf<List<Item>>(emptyList()) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val firstKey = remember { FocusRequester() }
    var requestsOn by remember { mutableStateOf(false) }
    var requestable by remember { mutableStateOf<List<app.ethan.silo.RequestMedia>>(emptyList()) }
    var open by remember { mutableStateOf<app.ethan.silo.RequestMedia?>(null) }
    var requestTick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        firstKey.focusSoon()
        suggestions = runCatching { featuredRow(graph.cachedHome() ?: graph.catalog.home()) }.getOrDefault(emptyList())
        genres = runCatching { graph.catalog.facets(null).genres }.getOrDefault(emptyList())
        requestsOn = runCatching { graph.catalog.requestStatus().usable }.getOrDefault(false)
    }
    // Titles the server could fetch, from Silo's request service. Asked after the library search, a little later.
    LaunchedEffect(query, requestsOn, requestTick) {
        val q = query.trim()
        if (!requestsOn || q.length < 2) { requestable = emptyList(); return@LaunchedEffect }
        delay(500)
        requestable = runCatching { graph.catalog.searchRequests(q).filter { !it.onServer } }.getOrDefault(emptyList())
    }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { results = null; busy = false; error = null; return@LaunchedEffect }
        delay(260) // wait for a pause in typing before asking the server
        busy = true
        try { results = graph.catalog.search(q); error = null } catch (c: CancellationException) { throw c } catch (e: Exception) { error = friendly(e) }
        busy = false
    }

    val q = query.trim().lowercase()
    val people: List<CastMember> = remember(results, q) {
        if (q.length < 2) emptyList()
        else results.orEmpty().flatMap { it.cast + it.crew.map { c -> CastMember(c.name, c.job, c.photoUrl, c.personId) } }
            .filter { it.name.lowercase().split(' ').any { w -> w.startsWith(q) } || it.name.lowercase().startsWith(q) }
            .distinctBy { it.personId ?: it.name }.take(8)
    }
    val genreHits = if (q.isEmpty()) genres else genres.filter { it.lowercase().contains(q) }

    Row(Modifier.fillMaxSize().padding(top = G.safeTop + 6.dp)) {
        Column(Modifier.padding(start = G.contentX).width(260.dp)) {
            Row(
                Modifier.width(260.dp).height(40.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x1FF5F5F2)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.search, 16.dp, G.muted)
                Gap(w = 8.dp)
                T(query.ifEmpty { "Titles, people, genres, moods" }, Type.label, color = if (query.isEmpty()) G.muted else G.ink, maxLines = 1)
            }
            Gap(h = 12.dp)
            Keyboard(onKey = { if (query.length < 60) query += it }, onBackspace = { query = query.dropLast(1) }, firstKey = firstKey)
        }
        Box(Modifier.weight(1f).fillMaxSize()) {
            val shown = results
            when {
                error != null -> T(error!!, Type.body, Modifier.padding(start = 32.dp, top = 8.dp))
                shown == null && query.isNotBlank() -> Box(Modifier.padding(start = 32.dp, top = 8.dp)) { Spinner(28.dp) }
                else -> LazyColumn(contentPadding = PaddingValues(start = 28.dp, end = G.safeX, bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    val titles = if (query.isBlank()) suggestions else shown.orEmpty()
                    if (query.isNotBlank() && titles.isEmpty() && people.isEmpty() && genreHits.isEmpty() && !busy) item {
                        Column(Modifier.width(440.dp)) {
                            T("“${query.trim()}” isn't on your server", Type.title)
                            Gap(h = 6.dp)
                            T(if (requestsOn) "Titles your server can fetch are below. Press one to request it." else "Try another spelling, an actor, or a mood such as slow burn.", Type.body)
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
                    if (titles.isNotEmpty()) {
                        item { T(if (query.isBlank()) "Top picks for you" else "Titles", Type.title) }
                        titles.chunked(3).forEach { row ->
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                                    row.forEach { TitleCard(it, onClick = { graph.settings.rememberSearch(query); nav.go(Route.Details(it.detailTarget)) }, width = 176.dp) }
                                }
                            }
                        }
                    }
                    if (people.isNotEmpty()) {
                        item { T("People", Type.title) }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(people) { p -> PersonChip(p) { p.personId?.let { nav.go(Route.Person(it, p.name)) } } }
                            }
                        }
                    }
                    if (requestable.isNotEmpty()) {
                        item { T("Not on your server", Type.title) }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(requestable, key = { it.mediaType + it.tmdbId }) { r ->
                                    RequestCard(r.title, r.posterUrl, r.request?.takeIf { it.outcome == "active" }?.statusText, r.request?.download?.percent?.let { it / 100f }, { open = r })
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
                }
            }
            if (busy && shown != null) Box(Modifier.align(Alignment.TopEnd).padding(end = G.safeX)) { Spinner(20.dp, G.muted) }
        }
    }
    RequestPanel(open, onClose = { open = null }, onChanged = { requestTick++ })
}

/** A round photo with a name and a role. Opens the person's page. */
@Composable
fun PersonChip(p: CastMember, onClick: () -> Unit) {
    Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Focusable(onClick, Modifier.size(80.dp), shape = CircleShape, label = listOf(p.name, p.character).filter { it.isNotBlank() }.joinToString(", ")) {
            Art(p.photoUrl, Modifier.fillMaxSize().clip(CircleShape))
            if (p.photoUrl == null) T(p.name.split(' ').mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""), Type.title, Modifier.align(Alignment.Center), color = G.inkDim)
        }
        Gap(h = 6.dp)
        T(p.name, Type.meta, color = G.ink, maxLines = 1, align = TextAlign.Center)
        if (p.character.isNotBlank()) T(p.character, Type.caption, maxLines = 1, align = TextAlign.Center)
    }
}

private fun featuredRow(sections: List<app.ethan.silo.HomeSection>): List<Item> =
    (sections.firstOrNull { it.featured } ?: sections.firstOrNull { !it.isResumeRow && it.items.isNotEmpty() })?.items.orEmpty().take(9)
