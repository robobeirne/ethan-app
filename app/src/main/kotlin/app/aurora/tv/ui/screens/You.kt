package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.CardRow
import kotlinx.datetime.toKotlinLocalDate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import app.aurora.tv.ui.components.ActionPanel
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Avatar
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.ProgressLine
import app.aurora.tv.ui.components.cardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Profile
import app.aurora.silo.lounge.Advent
import app.aurora.tv.LocalGraph
import androidx.compose.ui.focus.focusProperties
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.Graph
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.RowHeading
import app.aurora.tv.ui.components.TitleCard
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.components.value
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Today
import app.aurora.tv.ui.theme.Type
import java.time.ZoneId

/** One door on the profile's page: a name, where the profile stands, and where it leads. */
class YouDoor(val key: String, val name: String, val line: String, val route: Route)

/** The door the profile last went through, so Back lands on it. A new profile starts on the first. */
object YouMemo {
    var last: String? = null
    var profile: String? = null
}

/**
 * The doors on the profile's page, in order, under the household's faces. Notifications show only
 * where the server sends them.
 */
fun youDoors(unread: Int, notifications: Boolean, coming: String?, adventLine: String?): List<YouDoor> = buildList {
    if (notifications) add(YouDoor("inbox", "Notifications", when (unread) { 0 -> "Nothing new."; 1 -> "1 unread."; else -> "$unread unread." }, Route.Inbox))
    add(YouDoor("coming", "Coming Up", coming?.let { "Next: $it." } ?: "New episodes and home releases.", Route.Coming))
    add(YouDoor("lounge", "The Lounge", adventLine ?: "Channels, film nights and a quiz.", Route.Lounge))
}

/** What a switch with no Undo says: who is watching, and how the one before comes back. */
internal fun wayBack(now: Profile, was: Profile?, door: Boolean): String = "${now.name} is watching now." + when {
    door -> " “Grown-ups” in the menu leads back."
    was?.hasPin == true -> " ${was.name} comes back with the PIN."
    else -> ""
}

/** The way from one profile to another, the same from every place that offers it: a PIN where there is one, and Undo where nothing else leads back. */
internal class ProfileMoves {
    private var offer by mutableStateOf<Profile?>(null)
    private var pinFor by mutableStateOf<Profile?>(null)
    /** A question stands on the way. */
    val asks get() = offer != null || pinFor != null

    fun to(graph: Graph, nav: Navigator, who: Profile) { if (offersPin(graph, who)) offer = who else open(graph, nav, who) }

    private fun open(graph: Graph, nav: Navigator, who: Profile) {
        offer = null
        if (who.hasPin) { pinFor = who; return }
        // One press is enough to change who is watching, so what follows takes it back.
        // Into a profile with a PIN, or out of a child's, there is a door instead: the line says which.
        val was = graph.store.profile; val token = graph.store.profileToken
        SwitchProfile.moved = true
        become(graph, nav, who)
        // A child's page has one way out, and a grown-up opens it.
        val door = graph.kids || graph.settings.simpleMode
        if (was != null && !was.hasPin && !door) app.aurora.tv.ui.components.Undo.after("${who.name} is watching now") { become(graph, nav, was, token) }
        else app.aurora.tv.ui.components.Toast.show(wayBack(who, was, door))
    }

    /** What is asked on the way. The first time a child's profile opens, a grown-up may set the PIN that leads back out. */
    @Composable
    fun Host() {
        val graph = LocalGraph.current
        val nav = LocalNav.current
        PinOffer(offer, onStay = { offer = null }) { open(graph, nav, it) }
        pinFor?.let { who -> ProfilePin(who, onCancel = { pinFor = null }) { token -> SwitchProfile.moved = true; pinFor = null; become(graph, nav, who, token) } }
    }
}

/** The rest of the household in a side panel, over any page: the Menu key in the side menu. */
object SwitchProfile {
    private var asked by mutableStateOf(false)
    private val moves = ProfileMoves()
    /** The panel, or a question it leads to, is on the screen. */
    val up get() = asked || moves.asks
    /** Somebody else is watching since it opened. */
    var moved = false
    fun ask() { moved = false; asked = true }

    @Composable
    fun Host() {
        val graph = LocalGraph.current
        val nav = LocalNav.current
        var all by remember { mutableStateOf<List<Profile>>(emptyList()) }
        LaunchedEffect(asked) {
            if (!asked) return@LaunchedEffect
            all = graph.store.household.ifEmpty { runCatching { graph.household() }.getOrDefault(emptyList()) }
            if (all.none { it.id != graph.store.profile?.id }) { asked = false; app.aurora.tv.ui.components.Toast.show("Nobody else has a profile here.") }
        }
        val others = all.filter { it.id != graph.store.profile?.id }
        val undo = remember(asked) { app.aurora.tv.ui.components.Undo.line() }
        app.aurora.tv.ui.components.OptionPanel(if (asked && others.isNotEmpty()) "Switch profile" else null, listOfNotNull(undo?.let { "undo" to it }) + others.map { it.id to it.name }, null, ticks = false,
            notes = others.filter { it.hasPin || it.isChild }.associate { it.id to if (it.hasPin) "Asks for a PIN" else "A child’s profile" },
            onPick = { v -> if (v == "undo") app.aurora.tv.ui.components.Undo.take() else others.firstOrNull { it.id == v }?.let { moves.to(graph, nav, it) } }) { asked = false }
        moves.Host()
    }
}

/**
 * The profile's own page, opened from the top of the side rail: its face and what it is in the middle
 * of, the rest of the household, what is new, what is on the way, and the Lounge. One press on a face
 * changes who is watching.
 */
@Composable
fun YouTab() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val p = graph.store.profile
    val today = Today.date
    val zone = remember { ZoneId.systemDefault().id }
    val days = rememberLoader("you-coming" to (p?.id to graph.demo)) {
        graph.catalog.calendar(today.toString(), today.plusDays(30).toString(), "following", zone)
    }.load.value
    val household = rememberLoader("you-faces" to graph.demo) { graph.household() }.load.value
    val seen = rememberLoader("you-seen" to (p?.id to graph.demo)) { graph.catalog.watchHistory(limit = 12).items }.load.value.orEmpty()
    // What this profile is in the middle of: the title Home would carry on with.
    val now = rememberLoader("you-now" to (p?.id to graph.demo)) { mergeResumeRows(graph.memoryHome() ?: graph.catalog.home()).firstOrNull { it.isResumeRow }?.items?.firstOrNull()?.let(::listOf).orEmpty() }.load.value?.firstOrNull()
    var menu by remember { mutableStateOf<app.aurora.silo.Item?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Once a key has been pressed the page never moves focus by itself: a late answer would put another face under the hand.
    var touched by remember { mutableStateOf(false) }
    val festive = festive(graph)
    val adventLine = if (festive) {
        val day = Advent.openUpTo(today.toKotlinLocalDate())
        if (day !in Advent.opened(graph.settings.adventOpened, today.year)) "Advent: door $day is ready." else null
    } else null
    val doors = youDoors(graph.unread, graph.features.notifications, days?.let { nextUpLine(it, today) }, adventLine)
    if (YouMemo.profile != p?.id) { YouMemo.profile = p?.id; YouMemo.last = null }
    val moves = remember { ProfileMoves() }
    val other = remember { FocusRequester() }
    val back = remember { FocusRequester() }
    val start = remember { YouMemo.last }
    // Until the household has answered, this profile's own face stands alone.
    val faces = household?.takeIf { it.isNotEmpty() } ?: listOfNotNull(p)
    // Focus waits on the first door: the notifications the side bar's badge speaks of, or what is on the way. The other
    // faces stand one press Up, so nobody changes who is watching by pressing OK twice.
    val first = start == null
    val art = shareArt(listOf(days.orEmpty().firstOrNull { it.items.isNotEmpty() }?.items?.first()?.target?.let { id -> seen.firstOrNull { it.seriesId == id || it.id == id } }?.let { it.seriesBackdropUrl ?: it.backdropUrl }) + List(doors.size - 1) { null }, seen.mapNotNull { it.seriesBackdropUrl ?: it.backdropUrl })
    LazyColumn(Modifier.fillMaxSize().onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) touched = true; false }, contentPadding = PaddingValues(top = G.safeTop + 8.dp, bottom = 48.dp)) {
        // One lead: the face of whoever is watching, large, and what they are in the middle of. The others stand small between them.
        item(key = "faces") {
            Row(Modifier.fillMaxWidth().height(LEAD_H).padding(start = G.contentX, end = G.safeX), verticalAlignment = Alignment.CenterVertically) {
                if (p != null) {
                    val more = faces.size > 1
                    var lit by remember { mutableStateOf(false) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Focusable({ nav.go(Route.Profiles) }, Modifier.size(FACE), shape = CircleShape, scale = 1.05f, focusRequester = if (first && doors.isEmpty()) back else null,
                            onFocus = { lit = it; if (it) YouMemo.last = null }, onLongClick = { nav.go(Route.Faces) }, label = "${p.name}, watching now" + (if (more) ". Switch profile" else "") + ". Hold OK to change your picture") { Avatar(p, FACE) }
                        if (more) { Gap(h = 12.dp); T("Switch profile", Type.label, color = if (lit) G.ink else G.inkDim, maxLines = 1) }
                    }
                    Gap(w = 24.dp)
                }
                Column(Modifier.weight(1f)) {
                    T(Today.greeting() + ",", Type.label, color = G.inkDim, maxLines = 1)
                    app.aurora.tv.ui.components.FitLine(p?.name ?: "you", Type.marquee, listOf(40.sp, 28.sp), plain = Type.page)
                    val others = faces.filter { it.id != p?.id }
                    if (others.isNotEmpty()) {
                        Gap(h = 8.dp)
                        // A tile is 8 dp wider than its face: the row starts 4 dp early, so the first face stands under the name's first letter.
                        CardRow(Modifier.offset(x = (-4).dp), contentPadding = PaddingValues(top = 4.dp, bottom = 2.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(others.size, key = { others[it].id }) { i ->
                                val who = others[i]
                                ProfileTile(who, if (i == 0) other else null, size = 52.dp, onFocus = { YouMemo.last = null }) {
                                    moves.to(graph, nav, who)
                                }
                            }
                        }
                    }
                }
                if (now != null) { Gap(w = 24.dp); NowWatching(now, if (start == NOW) back else null, onFocus = { YouMemo.last = NOW }, onMenu = { menu = now }) { YouMemo.last = NOW; openItem(nav, now, true) } }
            }
            Gap(h = 24.dp)
        }
        item(key = "doors") {
            Row(Modifier.fillMaxWidth().padding(start = G.contentX, end = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                doors.forEachIndexed { i, d ->
                    LoungeTile(d.name, d.line, art.getOrNull(i), Modifier.weight(1f).height(124.dp).then(if (i == 0 && faces.size > 1) Modifier.focusProperties { up = other } else Modifier), if (d.key == start || first && i == 0) back else null, onFocus = { YouMemo.last = d.key }) { YouMemo.last = d.key; nav.go(d.route) }
                }
            }
        }
        val watched = seen.filter { "*|${it.detailTarget}" !in hidden && it.id !in hidden && it.detailTarget != now?.detailTarget }
        if (watched.isNotEmpty()) item(key = "seen") {
            Column {
                Gap(h = 24.dp)
                RowHeading("Watched lately")
                CardRow(contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                    items(watched.size, key = { "${watched[it].id}|$it" }) { i ->
                        val item = watched[i]
                        val key = "seen|${item.id}"
                        TitleCard(item, onClick = { YouMemo.last = key; nav.go(Route.Details(item.detailTarget)) }, modifier = if (key == start) Modifier.focusRequester(back) else Modifier, onMenu = { menu = item }, onFocus = { if (it) YouMemo.last = key })
                    }
                }
            }
        }
    }
    moves.Host()
    ActionPanel(menu, menu?.let { m ->
        cardActions(m, null, graph.catalog, nav, scope, hide = { hidden = hidden + it }, refresh = {}, unhide = { hidden = hidden - it }) +
            if (m.id == now?.id) emptyList() else listOf(removeAction(m, { hidden = hidden + m.id }, { hidden = hidden - m.id }, graph.catalog))
    }.orEmpty()) { menu = null }
    LaunchedEffect(faces.size, now == null) { if (!touched && (start == null || YouMemo.last == start)) back.focusSoon() }
}

private const val NOW = "now"
private val FACE = 136.dp
private val LEAD_H = 184.dp

/** The title in progress, large: its picture, its name and how long is left. OK carries on. */
@Composable
private fun NowWatching(item: app.aurora.silo.Item, fr: FocusRequester?, onFocus: () -> Unit, onMenu: () -> Unit, onClick: () -> Unit) {
    val name = if (item.isEpisode) item.seriesTitle ?: item.title else item.title
    val line = listOfNotNull(item.episodeLabel.takeIf { item.isEpisode }, app.aurora.tv.ui.components.remainingText(item)).joinToString(" · ")
    val art = (item.seriesBackdropUrl.takeIf { item.isEpisode } ?: item.backdropUrl) ?: item.posterUrl
    Focusable(onClick, Modifier.size(320.dp, 180.dp), shape = RoundedCornerShape(G.rCard), scale = 1.03f, focusRequester = fr, onFocus = { if (it) onFocus() }, onLongClick = onMenu, onPlay = onClick,
        label = listOf("Carry on watching $name", line).filter { it.isNotBlank() }.joinToString(", "), aura = art) {
        Art(art, Modifier.fillMaxSize())
        // Words on the dark foot alone, whatever the picture holds: the shade is full where the lettering starts.
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.28f to Color.Transparent, 0.62f to G.artShade.copy(alpha = 0.66f), 1f to G.artShade.copy(alpha = 0.94f))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            app.aurora.tv.ui.components.TitleArt(item, maxWidth = 200.dp, height = 40.dp)
            Gap(h = 8.dp)
            T(listOf("Carry on", line).filter { it.isNotBlank() }.joinToString(" · "), Type.meta, color = G.onArt, maxLines = app.aurora.tv.ui.theme.TextSize.shortLines)
            item.progress?.let { Gap(h = 8.dp); ProgressLine(it, Modifier.fillMaxWidth().height(4.dp), color = app.aurora.tv.ui.components.filmLine(item)) }
        }
    }
}
