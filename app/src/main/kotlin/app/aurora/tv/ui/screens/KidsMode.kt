package app.aurora.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.discover.Kids
import app.aurora.silo.discover.KidsLevel
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.modal
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Rounded
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Kids mode's own look: a night-sky ground, a sunny focus ring and round, friendly type. */
object KidsLook {
    val sky = Brush.verticalGradient(listOf(Color(0xFF2A1B7A), Color(0xFF1B2470), Color(0xFF0C2A55)))
    val sun = Color(0xFFFFD23F)
    val head = TextStyle(fontFamily = Rounded, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 38.sp)
    val row = TextStyle(fontFamily = Rounded, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp)
    val name = TextStyle(fontFamily = Rounded, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 18.sp)
    /** One colour per row, in turn, for the dot beside its name. */
    val dots = listOf(Color(0xFFFF6B6B), Color(0xFFFFD23F), Color(0xFF4ECDC4), Color(0xFF7BD389), Color(0xFFFF9F1C), Color(0xFFB388FF), Color(0xFF64B5F6))
}

/** One row of the Kids Home. [wide] rows hold landscape cards: what the child was watching. */
data class KidsRow(val id: String, val title: String, val items: List<Item>, val wide: Boolean = false)

/**
 * The rows of the Kids Home, asked of the server now. "Carry on watching" comes from Home's
 * own resume rows; the rest are [Kids.homeRows]. Every title has been through Kids mode's check,
 * because the catalog itself is the Kids one. A title shows in one row only, and a row needs
 * three titles to appear.
 */
suspend fun kidsRows(graph: Graph): List<KidsRow> = coroutineScope {
    val catalog = graph.catalog
    val resume = async {
        runCatching { mergeResumeRows(catalog.home()).firstOrNull { it.isResumeRow }?.items.orEmpty() }.getOrDefault(emptyList())
    }
    val asked = Kids.homeRows().map { r -> async { r to runCatching { catalog.query(r.query).items }.getOrDefault(emptyList()) } }
    val seen = HashSet<String>()
    val out = ArrayList<KidsRow>()
    resume.await().takeIf { it.isNotEmpty() }?.let { out += KidsRow("resume", "Carry on watching", it.take(12), wide = true) }
    for ((row, items) in asked.awaitAll()) {
        val fresh = items.filter { seen.add(it.id) }.take(18)
        if (fresh.size >= 3) out += KidsRow(row.id, row.title, fresh)
    }
    out
}

/**
 * Home in Kids mode. Rows of big posters on a night sky, each title already checked against
 * the child's age band: nothing scary reaches this page. OK opens a title's page. The side bar
 * holds Search, Films, Series and My List, and "Grown-ups" behind a sum.
 */
@Composable
fun KidsHome() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val key = Triple(graph.store.profile?.id, graph.demo, graph.settings.kidsLevel)
    androidx.compose.runtime.DisposableEffect(key) { onDispose { RowsMemo.seen("kids:$key") } }
    val loader = rememberLoader("kids-home" to key, initial = RowsMemo.get<List<KidsRow>>("kids:$key") ?: RowsMemo.last("kids:$key")) { kidsRows(graph).also { RowsMemo.put("kids:$key", it) } }
    LaunchedEffect(graph.homeTick) { if (graph.homeTick > 0) loader.retry() }
    // Settings opened by a grown-up close again once the child is back on Home.
    LaunchedEffect(Unit) { graph.grownUp = false }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val list = rememberLazyListState()

    Box(Modifier.fillMaxSize().background(KidsLook.sky)) {
        KidsSky()
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(40.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val rows = l.value
                if (rows.isEmpty()) Centered {
                    Column(Modifier.width(520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        T("Nothing here yet", KidsLook.head)
                        Gap(h = 8.dp)
                        T("Kids mode shows films and series rated for ${Kids.level(graph.settings.kidsLevel).label.lowercase()}. A grown-up can change the age band under Grown-ups in the side bar.", Type.body, color = Color(0xFFE3E0FF))
                    }
                } else LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = G.safeTop + 2.dp, bottom = 70.dp)) {
                    item(key = "head") { KidsHeader(graph.store.profile?.name) }
                    rows.forEachIndexed { ri, row ->
                        item(key = "row:${row.id}") {
                            Column(Modifier.padding(bottom = 14.dp)) {
                                Row(Modifier.padding(start = G.contentX, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(12.dp).clip(CircleShape).background(KidsLook.dots[ri % KidsLook.dots.size]))
                                    Gap(w = 10.dp)
                                    T(row.title, KidsLook.row, maxLines = 1)
                                }
                                LazyRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 10.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    itemsIndexed(row.items, key = { _, it -> it.id }) { i, item ->
                                        val k = "${row.id}|${item.id}"
                                        val fr = remember { FocusRequester() }
                                        KidsCard(item, row.wide, if (ri == 0 && i == 0) Modifier.focusRequester(first).focusRequester(fr) else Modifier.focusRequester(fr), onFocus = { if (it) last = k }) {
                                            // What was being watched carries on at once; anything else opens its page, where a series shows its episodes.
                                            openItem(nav, item, row.wide)
                                        }
                                        if (k == last) LaunchedEffect(Unit) { delay(60); fr.focusSoon() }
                                    }
                                }
                            }
                        }
                    }
                }
                LaunchedEffect(rows.isEmpty()) { if (last == null && rows.isNotEmpty()) first.focusSoon() }
            }
        }
    }
}

/** Soft, far-off lights on the sky: three still circles, so the ground is not flat. */
@Composable
private fun KidsSky() {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.offset(x = 620.dp, y = (-120).dp).size(420.dp).background(Brush.radialGradient(listOf(Color(0x40FF6BD6), Color.Transparent)), CircleShape))
        Box(Modifier.offset(x = (-80).dp, y = 300.dp).size(380.dp).background(Brush.radialGradient(listOf(Color(0x3340E0D0), Color.Transparent)), CircleShape))
        Box(Modifier.offset(x = 380.dp, y = 380.dp).size(300.dp).background(Brush.radialGradient(listOf(Color(0x26FFD23F), Color.Transparent)), CircleShape))
    }
}

@Composable
private fun KidsHeader(name: String?) {
    Row(Modifier.fillMaxWidth().padding(start = G.contentX, end = G.safeX, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(KidsLook.sun), contentAlignment = Alignment.Center) {
            T(name?.take(1)?.uppercase() ?: "?", KidsLook.row, color = Color(0xFF2A1B7A))
        }
        Gap(w = 14.dp)
        T(name?.let { "Hi, $it!" } ?: "Hi!", KidsLook.head, Modifier.weight(1f), maxLines = 1)
        T("What shall we watch?", KidsLook.name, color = Color(0xFFE3E0FF))
    }
}

/** A big, round-cornered card with a sunny border in focus and its name underneath in round type. */
@Composable
private fun KidsCard(item: Item, wide: Boolean, modifier: Modifier, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val w = if (wide) 232.dp else 128.dp
    val h = if (wide) 130.dp else 192.dp
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val under = if (item.isEpisode) item.episodeLabel else null
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.width(w)) {
        Focusable(onClick, modifier.size(w, h).border(4.dp, if (focused) KidsLook.sun else Color.Transparent, shape), shape = shape, scale = 1.07f, ring = false,
            onFocus = { focused = it; onFocus(it) }, label = name + (under?.let { ", $it" } ?: "") + if (item.isSeries) ", series" else "") { f ->
            val art = if (wide) (item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl else item.posterUrl ?: item.seriesPosterUrl
            Art(art, Modifier.fillMaxSize(), placeholder = Color(0xFF2F2A80))
            if (art == null) T(name, KidsLook.name, Modifier.align(Alignment.Center).padding(10.dp), maxLines = 4)
            if (wide) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xB0000000))))
                if (f) Box(Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(KidsLook.sun), contentAlignment = Alignment.Center) { Icon(Icons.play, 22.dp, Color(0xFF2A1B7A)) }
                item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().height(5.dp)) }
            }
        }
        Gap(h = 8.dp)
        T(name, KidsLook.name, color = if (focused) Color.White else Color(0xFFD6D2FF), maxLines = if (under == null) 2 else 1)
        if (under != null) T(under, KidsLook.name, color = Color(0xFFB8B3F0), size = 13.sp, maxLines = 1)
    }
}

/** A sum only a grown-up answers at a glance. The same two numbers for a whole visit, so a wrong guess teaches nothing new. */
class GrownUpSum(val a: Int, val b: Int) {
    val answer: Int get() = a * b
    val text: String get() = "$a × $b"
    companion object {
        /** Two numbers from 6 to 9, never a square: the answer always has two digits. */
        fun of(seed: Long): GrownUpSum {
            val pairs = listOf(6 to 7, 6 to 8, 6 to 9, 7 to 8, 7 to 9, 8 to 9)
            val (a, b) = pairs[((seed % pairs.size) + pairs.size).toInt() % pairs.size]
            return if (seed % 2 == 0L) GrownUpSum(a, b) else GrownUpSum(b, a)
        }
    }
}

/**
 * The door out of Kids mode: a times-table sum with a number pad. Right opens [onPass].
 * It keeps a young child on their side of the app. It is no lock against an older one:
 * a profile PIN in Silo is the lock.
 */
@Composable
fun GrownUpGate(sum: GrownUpSum, onCancel: () -> Unit, onPass: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    BackHandler { onCancel() }
    fun press(d: String) {
        wrong = false
        typed += d
        if (typed.length == 2) { if (typed.toIntOrNull() == sum.answer) onPass() else { wrong = true; typed = "" } }
    }
    Box(Modifier.fillMaxSize().background(Color(0xF20B0A1E)), contentAlignment = Alignment.Center) {
        Column(Modifier.modal(), horizontalAlignment = Alignment.CenterHorizontally) {
            T("Grown-ups only", Type.headline)
            Gap(h = 6.dp)
            T(if (wrong) "Not quite. What is ${sum.text}?" else "What is ${sum.text}?", Type.title, color = if (wrong) G.accent else G.inkDim)
            Gap(h = 18.dp)
            Row(Modifier.height(40.dp).semantics { contentDescription = "${typed.length} of 2 digits entered" }, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(2) { i ->
                    Box(Modifier.size(44.dp, 40.dp).background(Color(0x1FF3EFE9), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        T(typed.getOrNull(i)?.toString() ?: "", Type.title, size = 22.sp)
                    }
                }
            }
            Gap(h = 20.dp)
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✕").chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val label = when (k) { "⌫" -> "Delete"; "✕" -> "Cancel"; else -> k }
                        Focusable(
                            { when (k) { "⌫" -> { typed = typed.dropLast(1); wrong = false }; "✕" -> onCancel(); else -> press(k) } },
                            Modifier.size(64.dp, 48.dp).semantics { contentDescription = label },
                            RoundedCornerShape(8.dp), scale = 1f, ring = false, focusRequester = if (k == "1") first else null,
                        ) { f ->
                            Box(Modifier.fillMaxSize().background(if (f) G.focus else Color(0x1FF3EFE9)), contentAlignment = Alignment.Center) {
                                when (k) {
                                    "⌫" -> Icon(Icons.backspace, 20.dp, if (f) Color.Black else G.ink)
                                    "✕" -> Icon(Icons.close, 18.dp, if (f) Color.Black else G.ink)
                                    else -> T(k, Type.title, color = if (f) Color.Black else G.ink, size = 20.sp)
                                }
                            }
                        }
                    }
                }
                Gap(h = 8.dp)
            }
            Gap(h = 8.dp)
            T("Two digits. Back cancels.", Type.caption)
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** What each choice of Kids mode means, for the settings row and this page. */
val KIDS_MODES = listOf("auto" to "On for kids profiles", "on" to "On", "off" to "Off")

/**
 * Grown-ups: Kids mode for this profile on this Fire TV. Whether it is on, the age band, and
 * the way to the full settings. Reached through [GrownUpGate] from Kids mode, or from
 * Settings, Interface in the full app.
 */
@Composable
fun KidsSetupScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val s = graph.settings
    val name = graph.store.profile?.name ?: "this profile"
    var panel by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    val level = Kids.level(s.kidsLevel)
    Box(Modifier.fillMaxSize().background(G.ground)) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp).width(640.dp)) {
            T("Kids mode", Type.page)
            Gap(h = 6.dp)
            T("A Home made for a child, and a check on every list in the app. It applies to $name on this Fire TV.", Type.body)
            Gap(h = 14.dp)
            listOf(
                "Home shows only titles rated for the age band below. Horror never shows.",
                "Search, Films, Series, My List and every row of suggestions go through the same check.",
                "A title with no rating shows only when it is filed as Family or Kids.",
                "Requests for titles the server does not hold are closed.",
                "The side bar holds Search, Home, Films, Series and My List. Settings sit behind a sum.",
            ).forEach { line ->
                Row(Modifier.padding(bottom = 6.dp)) {
                    Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(G.muted))
                    Gap(w = 10.dp)
                    T(line, Type.body, color = G.ink)
                }
            }
            Gap(h = 12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Kids mode: " + (KIDS_MODES.firstOrNull { it.first == s.kidsMode }?.second ?: "On for kids profiles"), Icons.lock, onClick = { panel = "mode" }, focusRequester = first)
                PillButton("Age band: ${level.label}", Icons.chevronDown, onClick = { panel = "level" })
            }
            Gap(h = 10.dp)
            T(level.note, Type.caption)
            if (graph.kids) {
                Gap(h = 16.dp)
                PillButton("Open the full settings", Icons.gear, onClick = { graph.grownUp = true; nav.home(app.aurora.tv.ui.nav.Tab.Settings) })
                Gap(h = 8.dp)
                T("They close again when you go back to Home.", Type.caption)
            }
            Gap(h = 14.dp)
            T("This is a filter in the app, not a lock. For a hard limit, set a rating ceiling on the profile in Silo's web app: the server then holds titles back itself.", Type.caption)
        }
        OptionPanel(
            when (panel) { "mode" -> "Kids mode for $name"; "level" -> "Age band"; else -> null },
            if (panel == "level") KidsLevel.entries.map { it.key to "${it.label}: ${it.note}" } else KIDS_MODES,
            if (panel == "level") level.key else s.kidsMode,
            onPick = { v ->
                if (panel == "level") { s.kidsLevel = v; panel = null; graph.kidsChanged() }
                else {
                    val was = graph.kids
                    s.kidsMode = v
                    panel = null
                    if (graph.kids != was) {
                        graph.kidsChanged()
                        Toast.show(if (graph.kids) "Kids mode is on" else "Kids mode is off")
                        nav.reset(Route.Main())
                    }
                }
            },
        ) { panel = null }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}
