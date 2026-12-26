package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.ActionPanel
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.ui.components.TitleCard
import app.aurora.tv.ui.components.cardActions
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.BrowseFilter
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/** The preset behind the International grids: every title whose language is not English. */
const val INTERNATIONAL = "international:all"

/** The grid one International tile opens: all of them, newest to the server first. */
fun internationalFilter(films: Boolean) =
    BrowseFilter(type = if (films) "movie" else "series", sort = "added_at", title = if (films) "International films" else "International series", preset = INTERNATIONAL)

/**
 * International (0.47): films and series not in English, kept apart from the English pages, as two
 * tiles. Each opens every such title, newest to the server first, with the usual sorts and filters.
 */
@Composable
fun InternationalTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val apart = graph.settings.foreignApart
    val faces = rememberLoader("international" to (graph.demo to graph.store.profile?.id)) {
        listOf(true, false).map { films ->
            runCatching { graph.catalog.query(internationalFilter(films).toQuery(apart).copy(limit = 12)) }.getOrNull()
        }
    }
    val pages = (faces.load as? Load.Ready)?.value
    // "films", "series", or the title that was opened from the row under them.
    var last by rememberSaveable { mutableStateOf("films") }
    var menu by remember { mutableStateOf<Item?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val first = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().padding(top = G.safeTop + 8.dp)) {
        T("International", Type.page, Modifier.padding(start = G.contentX))
        Gap(h = 4.dp)
        T("Films and series in every language but English, newest to your server first.", Type.body, Modifier.padding(start = G.contentX))
        Gap(h = 24.dp)
        Row(Modifier.padding(start = G.contentX), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf(true, false).forEachIndexed { i, films ->
                val page = pages?.getOrNull(i)
                WorldTile(if (films) "Films" else "Series", if (films) Icons.film else Icons.tv, page?.items.orEmpty(), page?.total,
                    if (last == (if (films) "films" else "series")) first else null) { last = if (films) "films" else "series"; nav.go(Route.Browse(internationalFilter(films))) }
            }
        }
        // The newest of both, straight away: the page holds titles and not only doors.
        val fresh = remember(pages, hidden) { val l = pages.orEmpty().map { it?.items.orEmpty() }; (0 until 12).flatMap { i -> l.mapNotNull { it.getOrNull(i) } }.distinctBy { it.id }.filter { "*|${it.detailTarget}" !in hidden } }
        if (fresh.isNotEmpty()) {
            Gap(h = 24.dp)
            T("New on your server", Type.heading, Modifier.padding(start = G.contentX))
            CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 12.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                items(fresh.size, key = { fresh[it].id }) { i ->
                    val item = fresh[i]
                    TitleCard(item, onClick = { last = item.id; nav.go(Route.Details(item.detailTarget)) }, modifier = if (last == item.id) Modifier.focusRequester(first) else Modifier, onMenu = { menu = item })
                }
            }
        }
    }
    ActionPanel(menu, menu?.let { cardActions(it, null, graph.catalog, nav, scope, hide = { k -> hidden = hidden + k }, refresh = {}, unhide = { k -> hidden = hidden - k }) }.orEmpty()) { menu = null }
    LaunchedEffect(pages != null) { first.focusSoon() }
}

@Composable
private fun WorldTile(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, items: List<Item>, total: Int?, fr: FocusRequester?, onClick: () -> Unit) {
    val art = items.firstNotNullOfOrNull { it.backdropUrl ?: it.seriesBackdropUrl }
    val count = total?.let { if (it == 1) "1 title" else "$it titles" }
    Focusable(onClick, Modifier.size(402.dp, 204.dp), shape = RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = fr,
        label = listOfNotNull("International $name", count).joinToString(", "), aura = art) {
        Box(Modifier.fillMaxSize().background(G.surface))
        if (art != null) Art(art, Modifier.fillMaxSize(), placeholder = Color.Transparent)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Icon(icon, 26.dp, Color.White)
            Gap(h = 8.dp)
            MarqueeText(name, 40.sp, color = Color.White, shadow = true)
            if (count != null) T(count, Type.meta, color = Color(0xD9FFFFFF))
        }
    }
}
