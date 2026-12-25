package app.aurora.touch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import kotlinx.coroutines.launch
import okio.ByteString.Companion.encodeUtf8

/** Simple mode's lock, as on the TV: a four-digit PIN kept as a hash on this device. It is no vault. */
object SimpleLock {
    const val DIGITS = 4
    fun hash(pin: String): String = "simple|$pin".encodeUtf8().sha256().hex()
    fun opens(saved: String, pin: String): Boolean = saved.isNotEmpty() && pin.length == DIGITS && hash(pin) == saved
}

/** The three choices of Simple mode. */
private enum class Easy(val word: String) { CarryOn("Continue"), Films("Films"), Series("Series") }

private const val EASY_CARDS = 12

/**
 * The whole app in Simple mode, for someone who finds the full one too much: three big choices
 * at the foot, one large picture under another, and a tap plays. No menus and no settings.
 * "Grown-ups" at the end of the page asks for the PIN and brings the full app back.
 */
@Composable
fun SimpleShell() {
    val env = LocalEnv.current
    val plays by env.playbacks.collectAsState()
    var at by rememberSaveable { mutableStateOf(Easy.CarryOn) }
    // Back leads to the first page before it leaves the app.
    SystemBack(at != Easy.CarryOn, remember { BackDrag() }) { at = Easy.CarryOn }
    var asking by remember { mutableStateOf(false) }
    val forgot = rememberForgotPin(simple = true)
    val load = rememberLoad(env.store.profile?.id, env.demo, plays, memo = "simple:${env.demo}:${env.store.profile?.id}") { tidyHome(env.catalog.home()) }
    val ready = rememberOffline()?.ready.orEmpty()
    SkyBox { Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            // The way back to the full app stands on every page, also while nothing has come and when nothing does.
            val door: @Composable () -> Unit = { Leave(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp)) { asking = true } }
            when (val s = load.state) {
                Load.Waiting -> { Waiting(); door() }
                // What is on the device plays without the server: it comes first, and what went wrong after it.
                is Load.Failed -> if (ready.isEmpty()) Column(Modifier.fillMaxSize()) {
                    Problem(s.message, Modifier.weight(1f), onRetry = load::retry)
                    Leave(Modifier.padding(horizontal = 24.dp)) { asking = true }
                }
                else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.statusBars).padding(top = 16.dp, bottom = 32.dp)) {
                    EasyReady(24.dp)
                    Problem(s.message, Modifier.padding(top = 24.dp).height(420.dp), onRetry = load::retry)
                    Leave(Modifier.padding(horizontal = 24.dp)) { asking = true }
                }
                is Load.Done -> {
                    val first = remember(s.value, at) { easyItems(s.value, at) }
                    val further = remember(at, env.store.profile?.id) { Further() }
                    val items = first.take(further.shown) + further.found.filter { f -> first.none { (it.seriesId ?: it.id) == f.id } }
                    // Two to a line from a small tablet on: more than one choice, and every name above the bar.
                    val cols = if (windowWide() >= 600) 2 else 1
                    val whole: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
                    key(at) {
                        LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize().widthIn(max = 1200.dp), rememberLazyGridState(), horizontalArrangement = Arrangement.spacedBy(24.dp), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            item(key = "hello", span = whole) {
                                Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 16.dp)) {
                                    T(env.store.profile?.name?.let { "Hello, $it" } ?: "Hello", Type.display)
                                    T("Tap a picture to watch it.", Type.lead, color = G.inkDim)
                                }
                            }
                            if (at == Easy.CarryOn && ready.isNotEmpty()) item(key = "ready", span = whole) { EasyReady(0.dp) }
                            if (items.isEmpty()) item(key = "none", span = whole) { T(if (at == Easy.CarryOn) "Nothing begun yet. Tap Films or Series below." else "Nothing here yet.", Type.headline) }
                            items(items, key = { it.id }) { EasyCard(it) }
                            // Twelve are few enough to take in. More come at a tap, first from Home's rows, then from all there is.
                            val left = first.size - further.shown
                            if (left > 0 || at != Easy.CarryOn && !further.end) item(key = "more", span = whole) {
                                val scope = androidx.compose.runtime.rememberCoroutineScope()
                                WideButton(if (further.busy) "One moment…" else if (at == Easy.CarryOn) "Show $left more" else "More ${at.word.lowercase()}", Icons.plus) {
                                    if (left > 0) further.shown += EASY_CARDS else scope.launch { further.fetch(env, at == Easy.Films, first.map { it.seriesId ?: it.id }.toSet()) }
                                }
                            }
                            item(key = "leave", span = whole) { Leave { asking = true } }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(G.surface).windowInsetsPadding(WindowInsets.navigationBars).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Easy.entries.forEach { e ->
                val on = e == at
                Box(
                    Modifier.weight(1f).heightIn(min = 68.dp).clickable(role = Role.Tab) { at = e }.semantics { selected = on; contentDescription = e.word }
                        .clip(RoundedCornerShape(G.rPanel)).background(if (on) G.ink else G.fill(0.12f)).padding(horizontal = 8.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { T(e.word, Type.lead, color = if (on) G.ground else G.ink, weight = FontWeight.Bold, maxLines = 1) }
            }
        }
    } }
    if (asking) GrownUps.SimpleDoor("Enter the PIN to leave Simple mode", forgot, { asking = false }) { asking = false; Prefs.chooseSimple(false); Notice.show("Simple mode is off. Settings turns it on again.") }
}

/** The downloads at Simple mode's own size. A tap plays, a series its next episode. */
@Composable
private fun EasyReady(edge: Dp) = ReadyRow(card = 280.dp, edge = edge) { T(READY, Type.headline, Modifier.padding(horizontal = edge).semantics { heading() }) }

/** The way back to the full app. */
@Composable
private fun Leave(modifier: Modifier = Modifier, onTap: () -> Unit) = Row(modifier.heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onTap).semantics { contentDescription = "Grown-ups" }.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.lock, null, Modifier.size(22.dp), tint = G.muted)
    Gap(w = 8.dp)
    T("Grown-ups", Type.lead, color = G.muted)
}

/** What stands under the first pictures of a page once more were asked for. */
private class Further {
    var shown by mutableStateOf(EASY_CARDS)
    var found by mutableStateOf(emptyList<Item>())
    var busy by mutableStateOf(false)
    var end by mutableStateOf(false)
    private var cursor: String? = null

    /** The next page of all films or series, newest first. One that brings nothing but what stands here already, [seen], is no answer: the page after it is asked for. */
    suspend fun fetch(env: TouchEnv, films: Boolean, seen: Set<String>) {
        if (busy || end) return
        busy = true
        try { do {
            val before = found.count { it.id !in seen }
            val p = env.catalog.query(app.aurora.touch.library.BrowseFilter(type = if (films) "movie" else "series", sort = "added_at").toQuery(foreignApart = Prefs.foreignApart).copy(cursor = cursor, limit = EASY_CARDS * 2, skipTotal = true))
            found = (found + p.items).distinctBy { it.id }
            cursor = p.page?.nextCursor?.takeIf { p.page?.hasMore == true }
            end = cursor == null
        } while (!end && found.count { it.id !in seen } == before) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Notice.show(NO_REACH) } finally { busy = false }
    }
}

/** What one of the three choices shows: each title once. */
private fun easyItems(rows: List<app.aurora.silo.HomeSection>, at: Easy): List<Item> {
    val resume = rows.filter { it.id == CW_FILMS || it.id == CW_SERIES }.flatMap { it.items }
    return when (at) {
        Easy.CarryOn -> resume.sortedByDescending { it.progressUpdatedAt.orEmpty() }
        else -> rows.filter { it.id != CW_FILMS && it.id != CW_SERIES }.flatMap { it.items }.filter { if (at == Easy.Films) !it.isEpisode && !it.isSeries else it.isEpisode || it.isSeries }
    }.distinctBy { it.seriesId ?: it.id }
}

@Composable
private fun EasyCard(item: Item) {
    val env = LocalEnv.current
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    Column(Modifier.fillMaxWidth().tap("Play $name" + (item.episodeLabel?.let { ", $it" } ?: ""), null) { env.start(item, PlayRequest(item.playTarget)) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rPanel))) {
            Art(env.catalog.imageUrl((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl), name, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).size(72.dp).clip(G.pill).background(G.main), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(44.dp), tint = G.onMain) }
            item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth(), height = 7.dp) }
        }
        Gap(h = 12.dp)
        T(name, Type.headline, maxLines = 2)
        item.episodeLabel?.takeIf { item.isEpisode }?.let { T(it, Type.lead, color = G.inkDim, maxLines = 1) }
    }
}
