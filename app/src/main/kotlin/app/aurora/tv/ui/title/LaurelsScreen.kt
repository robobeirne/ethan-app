package app.aurora.tv.ui.title

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.discover.Laurels
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyPage
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Tab
import app.aurora.tv.ui.screens.PosterGrid
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.SkyBox
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/** Under a poster on these pages: what the film did. */
internal fun laurelCaption(row: String, item: Item): String? = Laurels.of(item)?.let { l ->
    when {
        row == Laurels.NOMINEES -> if (l.bestPicture) "Won Best Picture" else "Nominated"
        l.wins == l.nominations -> "Won ${l.wins}"
        else -> "Won ${l.wins} of ${l.nominations}"
    }
}

/**
 * "Oscar winners on your shelf" and "Nominated for Best Picture": the films on this server the Academy honoured,
 * as a grid. The winners stand with the most prizes first, the nominees newest first.
 */
@Composable
internal fun LaurelsScreen(id: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val title = Laurels.title(id)
    val loader = rememberLoader(listOf(id, graph.demo, graph.kids)) { TitleBook.laurelRow(graph, id) }
    val first = remember { FocusRequester() }
    SkyBox {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(36.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> if (l.value.isEmpty()) Box(Modifier.fillMaxSize().padding(start = G.contentX, top = G.safeTop + 8.dp)) {
                Column {
                    T(title, Type.page)
                    EmptyPage("None on your server yet", "A film the Academy honoured shows here once your server holds it.", Icons.film, "Go to Films", Modifier.padding(top = 48.dp)) { nav.home(Tab.Films) }
                }
            } else {
                val n = l.value.size
                PosterGrid(title, l.value, loader::retry, firstFocus = first, subtitle = (if (n == 1) "1 film" else "$n films") + ", counted up to the ceremony of March 2026", caption = { laurelCaption(id, it) })
                LaunchedEffect(Unit) { first.focusSoon() }
            }
        }
    }
}
