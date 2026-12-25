package app.aurora.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.silo.discover.Networks
import app.aurora.touch.design.G
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.Shelves
import app.aurora.touch.library.brandRows
import app.aurora.touch.library.filter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Networks or Studios: every channel and service the server holds series from, or every film
 * company it holds films from, on shelves as the TV groups them. Each tile opens that maker's page.
 */
@Composable
fun MakersScreen(studios: Boolean, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val profile = env.store.profile?.id
    val load = rememberLoad(studios, env.demo, profile) { if (studios) Shelves.studios(env.catalog, profile) else Shelves.networks(env.catalog, profile) }
    val word = if (studios) "Studios" else "Networks"
    val columns = when { width >= 840 -> 4; width >= 600 -> 3; else -> 2 }
    SkyBox { Column(Modifier.fillMaxSize()) {
        BackBar(word)
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.isEmpty()) {
                if (studios) EmptyNote("No studios yet", "Studios show once your server holds a film with a studio on record.")
                else EmptyNote("No networks yet", "Networks show once your server holds a series with a channel on record.")
            } else {
                val shelves = remember(s.value) { Networks.shelves(s.value) }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = G.gutter, end = G.gutter, bottom = foot(32))) {
                    item(key = "blurb") {
                        T(if (studios) "Every studio your server holds films from. ${s.value.size} in all." else "Every channel and streaming service your server holds series from. ${s.value.size} in all.",
                            Type.body, color = G.inkDim)
                    }
                    shelves.forEach { (shelf, list) ->
                        item(key = "head-${shelf.name}") { ShelfHeading(shelf.title, list.size) }
                        itemsIndexed(list.chunked(columns), key = { i, _ -> "${shelf.name}-$i" }) { _, row ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { t -> NetworkCard(t, Modifier.weight(1f).height(84.dp)) { nav.open(Page.Brand(t.filter())) } }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    } }
}

/**
 * One network or studio as rows: what reached the server last, the newest, the best, and a
 * button to every title it has here, as on the TV.
 */
@Composable
fun BrandScreen(filter: BrowseFilter, width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val films = filter.type == "movie"
    val word = if (films) "films" else "series"
    val load = rememberLoad(filter, env.demo) {
        coroutineScope {
            brandRows(films).map { (id, heading, sort) ->
                async {
                    val items = runCatching { env.catalog.query(filter.copy(sort = sort).toQuery(foreignApart = true).copy(limit = 30, skipTotal = true)).items }.getOrDefault(emptyList())
                    HomeSection("brand-$id", heading, id, items = items)
                }
            }.awaitAll().filter { it.items.isNotEmpty() }
        }
    }
    SkyBox(follow = true) { Column(Modifier.fillMaxSize()) {
        BackBar(filter.title ?: "")
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> if (s.value.isEmpty()) EmptyNote("Nothing here yet", "Your server holds no $word from ${filter.title ?: "here"}.") else {
                val card = cardWidthDp(width).dp
                LazyColumn(Modifier.fillMaxSize()) {
                    item(key = "all") {
                        Row(Modifier.padding(horizontal = G.gutter, vertical = 4.dp)) {
                            PillButton("All ${filter.title.orEmpty()} $word".replace("  ", " "), Icons.Filled.GridView, onClick = { nav.open(Page.Browse(filter)) })
                        }
                    }
                    items(s.value, key = { it.id }) { sec -> SectionRow(sec, shelf = false, card = card) }
                    item(key = "end") { Spacer(Modifier.height(foot(32))) }
                }
            }
        }
    } }
}
