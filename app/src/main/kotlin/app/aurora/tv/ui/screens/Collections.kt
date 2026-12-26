package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.CollectionCapabilities
import app.aurora.silo.MdbListAccountList
import app.aurora.silo.PersonalCollection
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyNote
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.startShuffle
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** Personal collections and what the profile's MDBList account offers to add. */
class CollectionsState(val collections: List<PersonalCollection>, val caps: CollectionCapabilities, val account: List<MdbListAccountList>) {
    /** Account lists not yet synced here, matched on the list page Silo stores. */
    val importable: List<MdbListAccountList> get() {
        val have = collections.mapTo(HashSet()) { it.sourceUrl.trimEnd('/').lowercase() }
        return account.filter { it.url.trimEnd('/').lowercase() !in have }
    }
}

/** The tile that adds a list. */
private const val ADD = "add"

/** Loads collections, capabilities and, when MDBList is connected, the account's lists. Never fails as a whole. */
suspend fun loadCollections(catalog: app.aurora.silo.Catalog): CollectionsState {
    val caps = runCatching { catalog.collectionCapabilities() }.getOrDefault(CollectionCapabilities())
    val mine = catalog.personalCollections()
    val account = if (caps.mdbListAccountLists) runCatching { catalog.myMdbListLists() }.getOrDefault(emptyList()) else emptyList()
    return CollectionsState(mine, caps, account)
}

/**
 * The Collections view of My List: one tile per collection, then a tile that
 * adds a list from the profile's MDBList account. Silo keeps each imported
 * list in sync, so the TV only reads it.
 */
@Composable
fun CollectionsGrid(state: CollectionsState, onChanged: () -> Unit) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    val spot = app.aurora.tv.ui.components.rememberSpot()
    val importable = state.importable
    val canAdd = state.caps.mdbListAccountLists && importable.isNotEmpty()

    if (state.collections.isEmpty() && !canAdd) {
        app.aurora.tv.ui.components.EmptySpot(
            "No collections yet",
            if (state.caps.mdbListConnectable) "Connect MDBList in Silo’s Watch Providers settings, then add your lists here."
            else "Make a collection in Silo’s web app and it shows here.",
            app.aurora.tv.ui.components.Icons.bookmark, grab = false,
        )
        return
    }
    spot.open(state.collections.map { it.id } + ADD)
    LazyVerticalGrid(
        GridCells.FixedSize(240.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(state.collections.size) { i ->
            val c = state.collections[i]
            CollectionTile(c, null, spot.here(c.id)) { nav.go(Route.Collection(c.id, c.name)) }
        }
        if (canAdd) item {
            Focusable({ picking = true }, spot.here(ADD).size(TILE_W, TILE_H), scale = 1.04f,
                label = "Add a list from MDBList") { f ->
                Box(Modifier.fillMaxSize().background(app.aurora.tv.ui.components.turning(if (f) G.focus else G.surface).value))
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (busy != null) Spinner(24.dp, if (f) G.onFocus else G.ink) else Icon(Icons.plus, 28.dp, if (f) G.onFocus else G.ink)
                    Gap(h = 8.dp)
                    T(if (busy != null) "Adding $busy" else "Add from MDBList", Type.label, color = if (f) G.onFocus else G.ink, weight = FontWeight.Bold)
                    T("${importable.size} more on your account", Type.caption, color = if (f) G.onFocusDim else G.inkDim)
                }
            }
        }
    }
    LaunchedEffect(Unit) { spot.focus.focusSoon() }
    OptionPanel(
        if (picking) "Add from MDBList" else null,
        importable.map { it.url to accountListLabel(it) },
        null,
        // Nothing here is chosen yet: no tick on the first list.
        ticks = false,
        onPick = { url ->
            val list = importable.firstOrNull { it.url == url } ?: return@OptionPanel
            if (busy != null) return@OptionPanel
            busy = list.name
            scope.launch {
                runCatching { graph.catalog.importMdbList(list) }
                    .onSuccess { c ->
                        Toast.show(if (c.itemCount > 0) "${c.name} added: ${titlesLabel(c.itemCount)} on your server." else "${c.name} added. Silo is matching its titles.")
                        onChanged()
                    }
                    .onFailure { Toast.show("Couldn’t add ${list.name}. Try again.") }
                busy = null
            }
        },
        onClose = { picking = false },
    )
}

/** "Weekend picks · 42 films · private". */
fun accountListLabel(l: MdbListAccountList): String {
    val size = when {
        "movie" in l.mediaTypes && "show" in l.mediaTypes -> titlesLabel(l.items)
        "show" in l.mediaTypes -> "${l.items} series"
        else -> if (l.items == 1) "1 film" else "${l.items} films"
    }
    return listOfNotNull(l.name, size, "private".takeIf { l.private }, "liked".takeIf { !l.owned }).joinToString(" · ")
}

@Composable
private fun CollectionTile(c: PersonalCollection, fr: FocusRequester?, modifier: Modifier, onClick: () -> Unit) {
    val graph = LocalGraph.current
    // Silo composes a poster collage for a collection without art; the demo and older servers fall back to the first title.
    val art = rememberLoader("col-art" to c.id) {
        c.posterUrl.ifEmpty { null } ?: runCatching { graph.catalog.personalCollectionItems(c.id, limit = 1).items.firstOrNull() }.getOrNull()
            ?.let { it.backdropUrl ?: it.posterUrl }
    }
    val url = (art.load as? Load.Ready)?.value
    Focusable(onClick, modifier.size(TILE_W, TILE_H), scale = 1.04f, focusRequester = fr, label = "${c.name}, ${titlesLabel(c.itemCount)}") {
        Box(Modifier.fillMaxSize().background(G.surface))
        if (url != null) Art(graph.catalog.imageUrl(url) ?: url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x22000000), 1f to Color(0xE6000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            TileName(c.name)
            T(listOfNotNull(titlesLabel(c.itemCount), "MDBList".takeIf { c.fromMdbList }, "Shared".takeIf { c.shared }).joinToString(" · "), Type.caption, color = Color(0xCCFFFFFF))
        }
    }
}

/** One personal collection as a poster grid, in the collection's own order, read from Silo in pages. */
@Composable
fun CollectionScreen(id: String, name: String, server: Boolean = false) {
    val graph = LocalGraph.current
    val fetch: suspend (String?) -> app.aurora.silo.ItemPage = { c ->
        if (server) graph.catalog.serverCollectionItems(id, cursor = c, limit = 60) else graph.catalog.personalCollectionItems(id, cursor = c, limit = 60)
    }
    val loader = rememberLoader(id to graph.demo) { fetch(null) }
    val first = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.items.isEmpty()) {
                app.aurora.tv.ui.components.EmptySpot("Nothing here on your server", "$name has no titles Silo could match to your libraries yet.", app.aurora.tv.ui.components.Icons.film)
            } else {
                val paged = rememberPaged("collection|$id", l.value) { c -> fetch(c) }
                val kind = if (server) "library_collection" else "user_collection"
                val nav = app.aurora.tv.ui.nav.LocalNav.current
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                PosterGrid(name, paged.items, loader::retry, firstFocus = first, subtitle = titlesLabel(l.value.total ?: paged.items.size), onNearEnd = paged::more,
                    chips = if (kind in graph.features.shuffle && !graph.kids) ({ Chip("Shuffle", icon = Icons.shuffle) { startShuffle(graph.catalog, nav, scope, kind, id) } }) else null)
                LaunchedEffect(Unit) { first.focusSoon() }
            }
        }
    }
}

/** "3 of 8 watched", or nothing before the first. */
fun boxSetProgress(box: app.aurora.silo.BoxSet): String? {
    val total = box.movieCount.takeIf { it > 0 } ?: box.items.size
    val played = box.playedCount.takeIf { box.movieCount > 0 } ?: box.items.count { it.played }
    return when {
        total == 0 || played == 0 -> null
        played >= total -> "All $total watched"
        else -> "$played of $total watched"
    }
}

/**
 * A film franchise from search: its films in release order, how many you've seen, and
 * Play next, which starts the first film not yet finished.
 */
@Composable
fun BoxSetScreen(id: String, libraryId: String?, name: String) {
    val graph = LocalGraph.current
    val nav = app.aurora.tv.ui.nav.LocalNav.current
    val loader = rememberLoader(Triple(id, libraryId, graph.demo)) { graph.catalog.boxSetById(id, libraryId) }
    val first = remember { FocusRequester() }
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val box = l.value
                if (box == null || box.items.isEmpty()) app.aurora.tv.ui.components.EmptySpot("Nothing here on your server", "$name has no films you can watch on this profile.", app.aurora.tv.ui.components.Icons.film)
                else {
                    val years = listOfNotNull(box.firstYear, box.lastYear).distinct().joinToString("–")
                    val sub = listOfNotNull(titlesLabel(box.items.size), years.ifEmpty { null }, boxSetProgress(box)).joinToString(" · ")
                    val next = box.items.firstOrNull { !it.played } ?: box.items.first()
                    PosterGrid(box.title.ifEmpty { name }, box.items, loader::retry, firstFocus = first, subtitle = sub,
                        chips = { Chip(if (next.positionSeconds != null) "Resume ${next.title}" else "Play ${next.title}", icon = Icons.play) { openItem(nav, next, true) } })
                    LaunchedEffect(Unit) { first.focusSoon() }
                }
            }
        }
    }
}
