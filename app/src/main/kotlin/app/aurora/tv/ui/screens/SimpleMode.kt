package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.Brand
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.EmptyPage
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
    var forgot by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Back never leaves the app from here: it returns to the top of the page.
    BackHandler(enabled = !asking && !forgot) { scope.launch { list.animateScrollToItem(0); first.focusSoon() } }

    // The light of the film you stand on lies on the page, as on Home.
    app.aurora.tv.ui.theme.SkyBox(follow = true) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner(40.dp) }
            // The way back to the full app stands on every state of the page: an error here was a trap.
            is Load.Failed -> Centered {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ErrorPanel(l.error, loader::retry, grab = !asking && !forgot)
                    Gap(h = 16.dp)
                    PillButton("Grown-ups", Icons.lock, onClick = { asking = true })
                }
            }
            is Load.Ready -> {
                val rows = remember(l.value) { simpleRows(l.value) }
                if (rows.isEmpty()) Box(Modifier.fillMaxSize().padding(start = G.titleX), contentAlignment = Alignment.CenterStart) {
                    EmptyPage("Nothing to watch yet", "Films and series show up here once they are on the server.", Icons.film, "Look again", focusRequester = first, onClick = loader::retry)
                    Box(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom)) { PillButton("Grown-ups", Icons.lock, onClick = { asking = true }) }
                }
                else LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = G.safeTop + 8.dp, bottom = 90.dp)) {
                    item(key = "head") {
                        Row(Modifier.fillMaxWidth().padding(start = G.titleX, end = G.safeX, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(graph.store.profile?.name?.let { "Hello, $it" } ?: "Hello", Type.page, Modifier.weight(1f))
                            T("Press the big round button to watch", Type.meta)
                        }
                    }
                    rows.forEachIndexed { ri, s ->
                        item(key = "row:${s.id}") {
                            Column(Modifier.padding(bottom = 16.dp)) {
                                T(if (s.isResumeRow) "Carry on watching" else s.title, Type.headline, Modifier.padding(start = G.titleX, bottom = 8.dp), maxLines = 1)
                                CardRow(contentPadding = PaddingValues(start = G.titleX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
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
                        Row(Modifier.padding(start = G.titleX, top = 8.dp)) {
                            PillButton("Grown-ups", Icons.lock, onClick = { asking = true })
                        }
                    }
                }
                LaunchedEffect(rows.isEmpty()) { if (last == null) first.focusSoon() }
            }
        }
        fun leave() {
            asking = false; forgot = false
            graph.settings.simpleMode = false
            Toast.show("Simple mode is off. Settings, Profiles and kids turns it on again.")
            nav.reset(Route.Main())
        }
        if (forgot) ServerCheck(onCancel = { forgot = false }) { graph.settings.pinTries = ""; leave() }
        else if (asking) SimplePinPad("Enter the PIN to leave Simple mode", onCancel = { asking = false }, guard = graph.settings, reset = { forgot = true }) { pin ->
            if (!SimpleLock.opens(graph.settings.simplePin, pin)) return@SimplePinPad "Wrong PIN. Try again."
            leave()
            null
        }
    }
}

/** A card three across, with its name in large type under it and a thick border in focus. */
@Composable
private fun SimpleCard(item: Item, modifier: Modifier, onFocus: (Boolean) -> Unit, onClick: () -> Unit) {
    // Three fill the page from margin to margin.
    val w = (960.dp - G.titleX - G.safeX - 48.dp) / 3
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val under = when {
        item.isEpisode -> listOfNotNull(item.episodeLabel, item.title.takeIf { it != name }).joinToString(" · ")
        else -> listOfNotNull(item.year?.toString(), if (item.isSeries) "Series" else "Film").joinToString(" · ")
    }
    var focused by remember { mutableStateOf(false) }
    var mood by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(focused, mood) { if (focused) mood?.let { delay(140); app.aurora.tv.ui.theme.Aura.take(it) } }
    Column(Modifier.width(w)) {
        val shape = RoundedCornerShape(G.rCard)
        Focusable(onClick, modifier.size(w, w * 9 / 16), shape = shape, scale = 1.04f, ring = false, onPlay = app.aurora.tv.ui.components.playKey(item),
            onFocus = { focused = it; onFocus(it) }, label = "Play $name" + if (under.isNotEmpty()) ", $under" else "") { f ->
            Art((item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl, Modifier.fillMaxSize(), onColor = { mood = it })
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to G.artShade.copy(alpha = 0.7f))))
            if (f) Box(Modifier.align(Alignment.Center).size(54.dp).clip(CircleShape).background(G.focus), contentAlignment = Alignment.Center) {
                Icon(Icons.play, 24.dp, G.onFocus)
            }
            item.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(5.dp)) }
            if (f) Box(Modifier.fillMaxSize().border(5.dp, G.focus, shape))
        }
        Gap(h = 12.dp)
        T(name, Type.title, size = 20.sp, maxLines = 1, color = if (focused) G.ink else G.inkDim)
        if (under.isNotEmpty()) T(under, Type.meta, maxLines = 1)
    }
}

/** Settings, Profiles and kids, Simple mode: what it does, and the PIN that leaves it. */
@Composable
fun SimpleSetupScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings = graph.settings
    // "new" asks for a PIN and "again" for it a second time. "off" asks for it to turn the mode off, "forgot" for the account's password.
    var step by remember { mutableStateOf<String?>(null) }
    var chosen by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    fun off(said: String) { settings.simpleMode = false; settings.pinTries = ""; step = null; Toast.show(said) }
    app.aurora.tv.ui.theme.SkyBox {
        val films = remember { graph.memoryHome().orEmpty().flatMap { it.items }.distinctBy { it.seriesId ?: it.id }.take(6) }
        val who = graph.store.profile?.name ?: "this profile"
        Column(Modifier.padding(start = G.contentX, top = G.safeTop + 8.dp).width(828.dp)) {
            T("Simple mode", Type.page)
            Gap(h = 8.dp)
            T("What $who sees on this Fire TV.", Type.body)
            Gap(h = 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ChoiceTile("The full app", if (settings.simpleMode) "Your PIN brings it back." else "What $who has now.", "", Modifier.weight(1f), if (settings.simpleMode) first else null, on = !settings.simpleMode,
                    says = if (settings.simpleMode) "The full app, turn off Simple mode" else "The full app, on now",
                    onClick = { if (settings.simpleMode) step = "off" else nav.back() }) { AppPicture(films) }
                ChoiceTile("Simple mode", if (settings.simpleMode) "On now." else "Large cards, and OK plays at once. No menus, no search.", "", Modifier.weight(1f), if (settings.simpleMode) null else first, on = settings.simpleMode,
                    says = if (settings.simpleMode) "Simple mode, on now" else "Simple mode, choose a PIN and turn it on. Large cards, and OK plays at once. No menus, no search.",
                    onClick = { if (settings.simpleMode) nav.back() else step = "new" }) { SimplePicture() }
            }
            Gap(h = 24.dp)
            T("For a young child, or anyone who wants less. A PIN of yours turns it off.", Type.body, maxLines = 1)
        }
        when (step) {
            "off" -> SimplePinPad("Enter the PIN to turn it off", onCancel = { step = null }, guard = settings, reset = { step = "forgot" }) { pin ->
                if (!SimpleLock.opens(settings.simplePin, pin)) return@SimplePinPad "Wrong PIN. Try again."
                off("Simple mode is off")
                null
            }
            "forgot" -> ServerCheck(onCancel = { step = null }) { off("The PIN is cleared and Simple mode is off") }
            else -> ChoosePin(step, chosen, onStep = { st, pin -> step = st; chosen = pin }) { pin ->
                settings.simplePin = SimpleLock.hash(pin); settings.pinTries = ""
                settings.simpleMode = true
                Toast.show("Simple mode is on. Grown-ups at the foot of the page leaves it.")
                nav.reset(Route.Main())
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** Simple mode in small, with this profile's own films: the greeting, a row's name and three large cards, the first in focus. */
@Composable
private fun BoxScope.SimplePicture() {
    val graph = LocalGraph.current
    val rows = remember { graph.memoryHome()?.let(::simpleRows).orEmpty() }
    val cards = remember(rows) { rows.firstOrNull { it.items.size >= 3 }?.items?.take(3) ?: rows.flatMap { it.items }.take(3) }
    val shape = RoundedCornerShape(G.rSmall)
    Box(Modifier.fillMaxSize().background(G.ground))
    Column(
        Modifier.align(Alignment.Center).width(336.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        T(graph.store.profile?.name?.let { "Hello, $it" } ?: "Hello", Type.title, maxLines = 1)
        Column {
            T("Carry on watching", Type.label, maxLines = 1)
            Gap(h = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { i ->
                    val item = cards.getOrNull(i)
                    Box(Modifier.size(96.dp, 54.dp).then(if (i == 0) Modifier.border(3.dp, G.focus, shape) else Modifier).padding(if (i == 0) 3.dp else 0.dp).clip(shape), contentAlignment = Alignment.Center) {
                        Art(item?.let { (it.seriesBackdropUrl.takeIf { _ -> it.isEpisode } ?: it.backdropUrl) ?: it.posterUrl } ?: "demo:still/${23 + i}/Preview", Modifier.fillMaxSize())
                        if (i == 0) Box(Modifier.size(24.dp).clip(CircleShape).background(G.focus), contentAlignment = Alignment.Center) { Icon(Icons.play, 12.dp, G.onFocus) }
                    }
                }
            }
        }
        cards.firstOrNull()?.let { T(if (it.isEpisode) it.seriesTitle ?: it.title else it.title, Type.label, maxLines = 1) }
    }
}
