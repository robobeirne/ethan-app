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
import androidx.compose.foundation.shape.CircleShape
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
import okio.ByteString.Companion.encodeUtf8

/** Simple mode's lock, as on the TV: a four-digit PIN kept as a hash on this device. It is no vault. */
object SimpleLock {
    const val DIGITS = 4
    fun hash(pin: String): String = "simple|$pin".encodeUtf8().sha256().hex()
    fun opens(saved: String, pin: String): Boolean = saved.isNotEmpty() && pin.length == DIGITS && hash(pin) == saved
}

/** The three choices of Simple mode. */
private enum class Easy(val word: String) { CarryOn("Carry on"), Films("Films"), Series("Series") }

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
    var asking by remember { mutableStateOf(false) }
    val leave = rememberSignOut()
    val load = rememberLoad(env.store.profile?.id, env.demo, plays, memo = "simple:${env.demo}:${env.store.profile?.id}") { tidyHome(env.catalog.home()) }
    SkyBox { Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            when (val s = load.state) {
                Load.Waiting -> Waiting()
                is Load.Failed -> Problem(s.message, onRetry = load::retry)
                is Load.Done -> {
                    val items = remember(s.value, at) { easyItems(s.value, at) }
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
                            if (items.isEmpty()) item(key = "none", span = whole) { T(if (at == Easy.CarryOn) "Nothing begun yet. Tap Films or Series below." else "Nothing here yet.", Type.headline) }
                            items(items, key = { it.id }) { EasyCard(it) }
                            item(key = "leave", span = whole) {
                                Row(Modifier.heightIn(min = 56.dp).clickable(role = Role.Button) { asking = true }.semantics { contentDescription = "Grown-ups" }.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.lock, null, Modifier.size(22.dp), tint = G.muted)
                                    Gap(w = 8.dp)
                                    T("Grown-ups", Type.lead, color = G.muted)
                                }
                            }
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
    if (asking) PadSheet("Grown-ups", "Enter the PIN to leave Simple mode", SimpleLock.DIGITS, hide = true, guard = "simple", forgot = { forgotPin { leave() } }, onClose = { asking = false }) { pin ->
        if (!SimpleLock.opens(Prefs.simplePin, pin)) "Wrong PIN. Try again."
        else { asking = false; Prefs.chooseSimple(false); Notice.show("Simple mode is off. Settings turns it on again."); null }
    }
}

/** What one of the three choices shows: each title once, few enough to take in. */
private fun easyItems(rows: List<app.aurora.silo.HomeSection>, at: Easy): List<Item> {
    val resume = rows.filter { it.id == CW_FILMS || it.id == CW_SERIES }.flatMap { it.items }
    return when (at) {
        Easy.CarryOn -> resume.sortedByDescending { it.progressUpdatedAt.orEmpty() }
        else -> rows.filter { it.id != CW_FILMS && it.id != CW_SERIES }.flatMap { it.items }.filter { if (at == Easy.Films) !it.isEpisode && !it.isSeries else it.isEpisode || it.isSeries }
    }.distinctBy { it.seriesId ?: it.id }.take(EASY_CARDS)
}

@Composable
private fun EasyCard(item: Item) {
    val env = LocalEnv.current
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    Column(Modifier.fillMaxWidth().tap("Play $name" + (item.episodeLabel?.let { ", $it" } ?: ""), null) { env.start(item, PlayRequest(item.playTarget)) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rPanel))) {
            Art(env.catalog.imageUrl((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl), name, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center).size(72.dp).clip(CircleShape).background(G.main), contentAlignment = Alignment.Center) { Icon(Icons.play, null, Modifier.size(44.dp), tint = G.onMain) }
            item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth(), height = 7.dp) }
        }
        Gap(h = 12.dp)
        T(name, Type.headline, maxLines = 2)
        item.episodeLabel?.takeIf { item.isEpisode }?.let { T(it, Type.lead, color = G.inkDim, maxLines = 1) }
    }
}
