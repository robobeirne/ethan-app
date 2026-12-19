package app.aurora.touch

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.aurora.silo.HomeSection
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalTopTen
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.tap
import app.aurora.silo.discover.newDate
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.library.BrowseFilter
import app.aurora.touch.library.Door
import app.aurora.touch.library.KidsCut
import app.aurora.touch.library.KidsPage
import app.aurora.touch.library.kidsPage
import app.aurora.touch.library.makerFilter

/**
 * Kids: every animated, family and children's film and series on the server in one place, as
 * on the TV. Films and Series are its two halves, Animated and Live action cut either. Makers
 * lead, then genres and decades, then rows, with characters, ages and languages between them.
 */
@Composable
fun KidsScreen(width: Int) {
    val env = LocalEnv.current
    val nav = LocalNav.current
    var films by rememberSaveable { mutableStateOf(true) }
    var cut by rememberSaveable { mutableStateOf(KidsCut.All) }
    val type = if (films) "movie" else "series"
    val word = if (films) "Films" else "Series"
    val profile = env.store.profile?.id
    val load = rememberLoad(type, cut, env.demo, profile, memo = "kids:$type:$cut:${env.demo}:$profile") { kidsPage(env.catalog, profile, type, cut) }
    val open: (Door) -> Unit = { d -> d.way?.let(nav::go) ?: d.filter?.let { nav.open(Page.Browse(it)) } }
    val header: @Composable () -> Unit = {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, bottom = 6.dp)) {
            T("Kids", Type.page, Modifier.padding(horizontal = G.gutter), shadow = true)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = G.gutter), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Films", selected = films) { films = true }
                Chip("Series", selected = !films) { films = false }
                Spacer(Modifier.width(4.dp))
                // Cartoons apart from titles with people in them. A second press shows both again.
                for (c in listOf(KidsCut.Animated, KidsCut.Live)) Chip(c.chip, selected = cut == c) { cut = if (cut == c) KidsCut.All else c }
            }
        }
    }
    SkyBox {
        when (val s = load.state) {
            Load.Waiting -> Column(Modifier.fillMaxSize()) { header(); Waiting() }
            is Load.Failed -> Column(Modifier.fillMaxSize()) { header(); Problem(s.message, onRetry = load::retry) }
            is Load.Done -> KidsBody(s.value, type, word, cut, width, header, open)
        }
    }
}

@Composable
private fun KidsBody(page: KidsPage, type: String, word: String, cut: KidsCut, width: Int, header: @Composable () -> Unit, open: (Door) -> Unit) {
    val nav = LocalNav.current
    val rows = page.rows.filter { it.items.isNotEmpty() }
    val tiles = page.makers.tiles
    if (rows.isEmpty() && tiles.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            header()
            EmptyNote(
                "No ${cut.word.lowercase()}kids ${word.lowercase()} yet",
                if (cut == KidsCut.All) "Animated, family and children's ${word.lowercase()} on your server show here."
                else "Press ${cut.chip} again to see every kids ${if (type == "movie") "film" else "series"}.",
            )
        }
        return
    }
    val featured = remember(rows) { featuredOf(rows) }
    val card = cardWidthDp(width).dp
    val allTitle = "All ${cut.word}Kids $word"
    CompositionLocalProvider(LocalTopTen provides emptyMap()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "billboard") {
                Box {
                    if (featured != null) Billboard(featured, width) else Spacer(Modifier.height(140.dp))
                    header()
                }
            }
            item(key = "all") {
                Row(Modifier.padding(horizontal = G.gutter, vertical = 4.dp)) {
                    PillButton(allTitle, Icons.Filled.GridView, onClick = { nav.open(Page.Browse(BrowseFilter(type = type, title = allTitle, preset = page.makers.base.encode()))) })
                }
            }
            if (tiles.isNotEmpty()) item(key = "makers") {
                TileStrip("Studios and Channels", tiles, { it.name }) { t ->
                    BrandCard(t.name, t.tint, word, if (type == "movie") Icons.Filled.Movie else Icons.Filled.Tv, Modifier.size(160.dp, 90.dp), "${t.name}, $word") {
                        nav.open(Page.Browse(makerFilter(type, page.makers, t)))
                    }
                }
            }
            if (page.genres.isNotEmpty()) item(key = "genres") { DoorStrip("Genres", page.genres, word, open) }
            if (page.decades.isNotEmpty()) item(key = "decades") { DoorStrip("Decades", page.decades, word, open) }
            val mids = listOfNotNull(
                page.worlds.takeIf { it.isNotEmpty() }?.let { Triple(2, "Characters and Worlds", it) },
                page.ages.takeIf { it.isNotEmpty() }?.let { Triple(4, "Ages", it) },
                page.languages.takeIf { it.isNotEmpty() }?.let { Triple(6, "Languages", it) },
            )
            kidsRows(rows, mids, word, card, open)
            item(key = "end") { Spacer(Modifier.height(32.dp)) }
        }
    }
}

/** The rows, with each mid strip after the row it names. A page with fewer rows puts the rest at the end. */
private fun LazyListScope.kidsRows(rows: List<HomeSection>, mids: List<Triple<Int, String, List<Door>>>, word: String, card: androidx.compose.ui.unit.Dp, open: (Door) -> Unit) {
    rows.forEachIndexed { i, sec ->
        item(key = sec.id) { SectionRow(sec, false, card) }
        mids.filter { it.first == i + 1 }.forEach { (_, title, doors) -> item(key = "mid-$title") { DoorStrip(title, doors, word, open) } }
    }
    mids.filter { it.first > rows.size }.forEach { (_, title, doors) -> item(key = "mid-$title") { DoorStrip(title, doors, word, open) } }
}
