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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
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
            runCatching { graph.catalog.query(internationalFilter(films).toQuery(apart).copy(limit = 6)) }.getOrNull()
        }
    }
    val pages = (faces.load as? Load.Ready)?.value
    var last by rememberSaveable { mutableStateOf(true) }
    val first = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().padding(start = G.contentX, end = G.safeX, top = G.safeTop + 8.dp)) {
        MarqueeText("International", 40.sp)
        T("Films and series in every language but English, newest to your server first.", Type.body)
        Gap(h = 24.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            listOf(true, false).forEachIndexed { i, films ->
                val page = pages?.getOrNull(i)
                WorldTile(if (films) "Films" else "Series", if (films) Icons.film else Icons.tv, page?.items.orEmpty(), page?.total,
                    if (films == last) first else null) { last = films; nav.go(Route.Browse(internationalFilter(films))) }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

@Composable
private fun WorldTile(name: String, icon: androidx.compose.ui.graphics.vector.ImageVector, items: List<Item>, total: Int?, fr: FocusRequester?, onClick: () -> Unit) {
    val art = items.firstNotNullOfOrNull { it.backdropUrl ?: it.seriesBackdropUrl }
    val count = total?.let { if (it == 1) "1 title" else "$it titles" }
    Focusable(onClick, Modifier.size(420.dp, 236.dp), shape = RoundedCornerShape(G.rCard), scale = 1.04f, focusRequester = fr,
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
