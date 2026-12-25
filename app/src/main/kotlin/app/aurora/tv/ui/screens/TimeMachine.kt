package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Item
import app.aurora.silo.lounge.TimeMachine
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.PosterCard
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import android.view.KeyEvent as AKey

private val Amber = Color(0xFFF2B36B)

private class YearShelves(val premieres: List<Item>, val shelf: List<Item>, val tv: List<Item>)

/**
 * The library as it stood in one year. Left and right turn the dial; the rows below show
 * what was new in cinemas that year, what the video shop had from the five years before,
 * and what was on television.
 */
@Composable
fun TimeMachineScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val last = Today.date.year
    var year by rememberSaveable { mutableIntStateOf(0) }
    /** Years the library holds films from: OK on the dial jumps to one of them. */
    var years by remember { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(Unit) {
        val films = runCatching { graph.lounge.films() }.getOrDefault(emptyList())
        years = films.mapNotNull { it.year }.filter { it in TimeMachine.FIRST..last }.distinct().sorted()
        if (year == 0) year = TimeMachine.busiest(films, last - 20).coerceAtMost(last)
    }
    // The rows wait until the dial rests, so a run of presses asks Silo once.
    var settled by rememberSaveable { mutableIntStateOf(year) }
    LaunchedEffect(year) { if (year != settled) { delay(350); settled = year } }
    val shelves = rememberLoader(Triple("time-machine", settled, graph.store.profile?.id to graph.demo)) {
        if (settled == 0) null else {
            suspend fun read(q: app.aurora.silo.CatalogQuery) = runCatching { graph.catalog.query(q).items }.getOrDefault(emptyList())
            YearShelves(read(TimeMachine.premieres(settled)), read(TimeMachine.shelf(settled)), read(TimeMachine.onTv(settled)))
        }
    }.load.value
    val dial = remember { FocusRequester() }
    var jumps by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<Item?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Amber.copy(alpha = 0.2f), Color.Transparent), center = Offset(960f, 0f), radius = 1100f)))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = G.safeTop + 8.dp, bottom = 32.dp)) {
            MarqueeText("Time Machine", 40.sp, Modifier.padding(start = G.contentX))
            T("Pick a year and see your library as it stood then.", Type.body, Modifier.padding(start = G.contentX))
            Gap(h = 16.dp)
            if (year == 0) Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { Spinner(36.dp) }
            else {
                Focusable(
                    onClick = {
                        // OK lands on another year the library holds films from, a new one each press.
                        val pool = years.filter { it != year }
                        if (pool.isNotEmpty()) { jumps++; year = pool.shuffled(kotlin.random.Random(year * 31L + jumps)).first() }
                    },
                    modifier = Modifier.padding(start = G.contentX, end = G.safeX).fillMaxWidth().height(144.dp).onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val step = when (ev.key.nativeKeyCode) {
                            AKey.KEYCODE_DPAD_RIGHT -> 1
                            AKey.KEYCODE_DPAD_LEFT -> -1
                            AKey.KEYCODE_MEDIA_FAST_FORWARD -> 10
                            AKey.KEYCODE_MEDIA_REWIND -> -10
                            else -> 0
                        }
                        val to = TimeMachine.move(year, step, last)
                        // At either end the press passes on: left from the first year opens the side bar.
                        if (step == 0 || to == year) false else { year = to; true }
                    },
                    shape = RoundedCornerShape(G.rCard), scale = 1.02f, focusRequester = dial, label = "Year $year. Left and right change the year.",
                ) { f ->
                    Row(Modifier.fillMaxSize().background(if (f) G.fill(0.16f) else G.fill(0.07f)), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        listOf(-2, -1, 0, 1, 2).forEach { d ->
                            val y = year + d
                            val shown = y in TimeMachine.FIRST..last
                            MarqueeText(if (shown) y.toString() else "", if (d == 0) 84.sp else if (d == -1 || d == 1) 40.sp else 28.sp,
                                Modifier.width(if (d == 0) 190.dp else 120.dp), color = when { d == 0 -> if (f) Color.White else Amber; d == -1 || d == 1 -> G.inkDim; else -> G.muted.copy(alpha = 0.6f) }, align = TextAlign.Center)
                        }
                    }
                }
                Gap(h = 8.dp)
                T(when {
                    shelves == null || settled != year -> "Travelling to $year"
                    else -> TimeMachine.headline(shelves.premieres)
                }, Type.title, Modifier.padding(start = G.contentX, end = G.safeX), maxLines = 1)
                T("Left and right turn the dial. Rewind and fast-forward jump ten years. OK picks a year for you.", Type.caption, Modifier.padding(start = G.contentX, end = G.safeX), maxLines = 1)
                Gap(h = 12.dp)
                if (shelves != null) {
                    val onMenu: (Item) -> Unit = { menu = it }
                    Shelf("New in cinemas, $settled", shelves.premieres, onMenu)
                    Shelf("On the video shop shelf, ${settled - 5} to ${settled - 1}", shelves.shelf, onMenu)
                    Shelf("On television", shelves.tv, onMenu)
                }
            }
        }
    }
    app.aurora.tv.ui.components.ActionPanel(menu, menu?.let { app.aurora.tv.ui.components.cardActions(it, null, graph.catalog, nav, scope, hide = {}, refresh = {}, canClearProgress = graph.features.clearProgress) }.orEmpty()) { menu = null }
    LaunchedEffect(year != 0) { if (year != 0) dial.focusSoon() }
}

@Composable
private fun Shelf(title: String, items: List<Item>, onMenu: (Item) -> Unit) {
    if (items.isEmpty()) return
    val graph = LocalGraph.current
    val nav = LocalNav.current
    RowHeading(title)
    CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
        items(items, key = { it.id }) { item -> PosterCard(item, { openItem(nav, item, graph.settings.okAction == "play") }, onMenu = { onMenu(item) }) }
    }
    Gap(h = 8.dp)
}
