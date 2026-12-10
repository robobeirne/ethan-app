package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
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
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Simple mode's lock. The PIN is four digits, kept as a hash with the profile's settings on
 * this Fire TV. It keeps a child or a confused hand out of the full app. It is no vault.
 */
object SimpleLock {
    const val DIGITS = 4
    fun hash(pin: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest("${Brand.KEY}-simple|$pin".toByteArray()).joinToString("") { "%02x".format(it) }
    fun valid(pin: String): Boolean = pin.length == DIGITS && pin.all(Char::isDigit)
    fun opens(saved: String, pin: String): Boolean = saved.isNotEmpty() && valid(pin) && hash(pin) == saved
}

/** Rows and cards Simple mode shows: few enough to take in at a glance. */
const val SIMPLE_ROWS = 6
const val SIMPLE_CARDS = 12

/**
 * Home for Simple mode: Continue Watching first, then the first rows of Home, with nothing
 * else to choose. Shuffled or empty rows and rows of collections are left out.
 */
fun simpleRows(sections: List<HomeSection>): List<HomeSection> {
    val merged = mergeResumeRows(sections)
    val seen = HashSet<String>()
    return merged.filter { it.items.isNotEmpty() }.take(SIMPLE_ROWS).mapNotNull { s ->
        // One card per title across the page: the same film in three rows reads as three films.
        val items = s.items.filter { seen.add(it.seriesId ?: it.id) }.take(SIMPLE_CARDS)
        if (items.isEmpty()) null else s.copy(items = items)
    }
}

/**
 * The whole app in Simple mode: large cards, a thick white border on the one in focus, and
 * OK plays at once. No side bar, no menus, no settings. When playback ends the player
 * comes back here. "Grown-ups" asks for the PIN and returns the full app.
 */
@Composable
fun SimpleHome() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val homeKey = graph.store.profile?.id to graph.demo
    val loader = rememberLoader("simple" to homeKey, initial = graph.memoryHome()) { graph.catalog.home().also { graph.saveHome(it) } }
    LaunchedEffect(graph.homeTick) { if (graph.homeTick > 0) loader.retry() }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Back never leaves the app from here: it returns to the top of the page.
    BackHandler(enabled = !asking) { scope.launch { list.animateScrollToItem(0); first.focusSoon() } }

    Box(Modifier.fillMaxSize().background(G.ground)) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(40.dp) }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val rows = remember(l.value) { simpleRows(l.value) }
                if (rows.isEmpty()) Centered { EmptyNote("Nothing to watch yet", "Films and series show up here once they are on the server.") }
                else LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = G.safeTop + 4.dp, bottom = 90.dp)) {
                    item(key = "head") {
                        Row(Modifier.fillMaxWidth().padding(start = G.safeX, end = G.safeX, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(graph.store.profile?.name?.let { "Hello, $it" } ?: "Hello", Type.page, Modifier.weight(1f))
                            T("Press the big round button to watch", Type.meta)
                        }
                    }
                    rows.forEachIndexed { ri, s ->
                        item(key = "row:${s.id}") {
                            Column(Modifier.padding(bottom = 18.dp)) {
                                T(if (s.isResumeRow) "Carry on watching" else s.title, Type.headline, Modifier.padding(start = G.safeX, bottom = 8.dp), maxLines = 1)
                                LazyRow(contentPadding = PaddingValues(start = G.safeX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                    itemsIndexed(s.items, key = { _, it -> it.id }) { i, item ->
                                        val key = "${s.id}|${item.id}"
                                        val fr = remember { FocusRequester() }
                                        SimpleCard(item, if (ri == 0 && i == 0) Modifier.focusRequester(first).focusRequester(fr) else Modifier.focusRequester(fr), onFocus = { if (it) last = key }) {
                                            nav.go(Route.Player(PlayRequest(item.playTarget)))
                                        }
                                        if (key == last) LaunchedEffect(Unit) { delay(60); fr.focusSoon() }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "leave") {
                        Row(Modifier.padding(start = G.safeX, top = 6.dp)) {
                            PillButton("Grown-ups", Icons.lock, onClick = { asking = true })
                        }
                    }
                }
                LaunchedEffect(rows.isEmpty()) { if (last == null) first.focusSoon() }
            }
        }
        if (asking) SimplePinPad("Enter the PIN to leave Simple mode", onCancel = { asking = false }) { pin ->
            if (!SimpleLock.opens(graph.settings.simplePin, pin)) return@SimplePinPad "Wrong PIN. Try again."
            asking = false
            graph.settings.simpleMode = false
            Toast.show("Simple mode is off. Turn it on again in Settings, under Interface.")
            nav.reset(Route.Main())
            null
        }
    }
}

/** A card three across, with its name in large type under it and a thick border in focus. */
@Composable
private fun SimpleCard(item: Item, modifier: Modifier, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    val w = 268.dp
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val under = when {
        item.isEpisode -> listOfNotNull(item.episodeLabel, item.title.takeIf { it != name }).joinToString(" · ")
        else -> listOfNotNull(item.year?.toString(), if (item.isSeries) "Series" else "Film").joinToString(" · ")
    }
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.width(w)) {
        val shape = RoundedCornerShape(10.dp)
        Focusable(onClick, modifier.size(w, w * 9 / 16).border(5.dp, if (focused) G.focus else Color.Transparent, shape), shape = shape, scale = 1.04f, ring = false,
            onFocus = { focused = it; onFocus(it) }, label = "Play $name" + if (under.isNotEmpty()) ", $under" else "") { f ->
            Art((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xB0000000))))
            if (f) Box(Modifier.align(Alignment.Center).size(54.dp).clip(CircleShape).background(Color(0xE6FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(Icons.play, 26.dp, Color.Black)
            }
            item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 10.dp).fillMaxWidth().height(5.dp)) }
        }
        Gap(h = 10.dp)
        T(name, Type.title, size = 20.sp, maxLines = 1, color = if (focused) G.ink else G.inkDim)
        if (under.isNotEmpty()) T(under, Type.meta, maxLines = 1)
    }
}

/**
 * A four-digit PIN pad over the page. [onPin] gets each full PIN and answers with a line to
 * show (wrong PIN, the next step) or null once it has dealt with the PIN itself.
 */
@Composable
fun SimplePinPad(title: String, onCancel: () -> Unit, onPin: (String) -> String?) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    BackHandler { onCancel() }
    fun press(d: String) {
        if (pin.length >= SimpleLock.DIGITS) return
        pin += d
        if (pin.length == SimpleLock.DIGITS) { message = onPin(pin); pin = "" }
    }
    Box(Modifier.fillMaxSize().background(Color(0xF20B0A09)), contentAlignment = Alignment.Center) {
        Column(Modifier.modal(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(message ?: title, Type.headline, color = if (message?.startsWith("Wrong") == true || message?.startsWith("Those") == true) G.accent else G.ink)
            Gap(h = 22.dp)
            Row(Modifier.height(16.dp).semantics { contentDescription = "${pin.length} of ${SimpleLock.DIGITS} digits entered" }, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(SimpleLock.DIGITS) { i -> Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < pin.length) G.ink else Color(0x33F3EFE9))) }
            }
            Gap(h = 26.dp)
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✕").chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val label = when (k) { "⌫" -> "Delete"; "✕" -> "Cancel"; else -> k }
                        Focusable(
                            { when (k) { "⌫" -> { pin = pin.dropLast(1); message = null }; "✕" -> onCancel(); else -> press(k) } },
                            Modifier.size(64.dp, 48.dp).semantics { contentDescription = label },
                            RoundedCornerShape(6.dp), scale = 1f, ring = false, focusRequester = if (k == "1") first else null,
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
            Gap(h = 10.dp)
            T("Four digits. Back cancels.", Type.caption)
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** Settings, Interface, Simple mode: what it does, and the PIN that leaves it. */
@Composable
fun SimpleSetupScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings = graph.settings
    // "new" asks for a PIN, "again" asks for it a second time, "off" asks for it to turn the mode off.
    var step by remember { mutableStateOf<String?>(null) }
    var chosen by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(G.ground)) {
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 6.dp).width(620.dp)) {
            T("Simple mode", Type.page)
            Gap(h = 6.dp)
            T("For a young child, or for someone who finds the full app too much. It applies to ${graph.store.profile?.name ?: "this profile"} on this Fire TV.", Type.body)
            Gap(h = 16.dp)
            listOf(
                "Large cards, three across, with a thick white border on the one in focus.",
                "OK plays at once. No title pages, no menus.",
                "No side bar, no search and no settings.",
                "When a film or an episode ends, the screen comes back to Home.",
                "Back never leaves the app.",
                "\"Grown-ups\" at the foot of the page asks for your PIN and brings the full app back.",
            ).forEach { line ->
                Row(Modifier.padding(bottom = 6.dp)) {
                    Box(Modifier.padding(top = 8.dp).size(5.dp).clip(CircleShape).background(G.muted))
                    Gap(w = 10.dp)
                    T(line, Type.body, color = G.ink)
                }
            }
            Gap(h = 14.dp)
            if (settings.simpleMode) PillButton("Turn off Simple mode", Icons.lock, onClick = { step = "off" }, focusRequester = first)
            else PillButton("Choose a PIN and turn it on", Icons.lock, onClick = { step = "new" }, focusRequester = first)
            Gap(h = 12.dp)
            T("Forgot the PIN? Clear ${Brand.NAME}'s data in the Fire TV's own settings, then sign in again.", Type.caption)
        }
        when (step) {
            "new" -> SimplePinPad("Choose a 4-digit PIN", onCancel = { step = null }) { pin -> chosen = pin; step = "again"; null }
            "again" -> SimplePinPad("Enter the PIN once more", onCancel = { step = null }) { pin ->
                if (pin != chosen) { step = "new"; return@SimplePinPad null.also { Toast.show("Those two PINs differ. Start again.") } }
                settings.simplePin = SimpleLock.hash(pin)
                settings.simpleMode = true
                step = null
                Toast.show("Simple mode is on. Grown-ups at the foot of the page leaves it.")
                nav.reset(Route.Main())
                null
            }
            "off" -> SimplePinPad("Enter the PIN to turn it off", onCancel = { step = null }) { pin ->
                if (!SimpleLock.opens(settings.simplePin, pin)) return@SimplePinPad "Wrong PIN. Try again."
                settings.simpleMode = false
                step = null
                Toast.show("Simple mode is off")
                null
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}
