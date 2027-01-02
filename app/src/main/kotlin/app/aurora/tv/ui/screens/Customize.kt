package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.Undo
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Focusable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.aurora.silo.SectionSetting
import app.aurora.silo.SubtitleStyle
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.OptionPanel
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/**
 * Hide and reorder the Home rows. OK picks a row up, Up and Down carry it, OK puts it down and Back puts it back.
 * Silo stores the result per profile, so the same order shows on every device the profile uses.
 */
@Composable
fun HomeRowsScreen() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) { homeRowsWithOwn(graph) }
    var rows by remember { mutableStateOf<List<SectionSetting>?>(null) }
    var open by remember { mutableStateOf<SectionSetting?>(null) }
    var saving by remember { mutableStateOf(false) }
    // The server's row gallery. Loads once; a server without one keeps the button away.
    val recipes = rememberLoader(graph.store.profile?.id to graph.demo) { runCatching { graph.catalog.rowRecipes() }.getOrDefault(emptyList()) }
    var gallery by remember { mutableStateOf(false) }
    // Rows the profile made itself. They live on this Fire TV and sit under Continue Watching.
    val nav = app.aurora.tv.ui.nav.LocalNav.current
    val own = app.aurora.tv.OwnRows.parse(graph.settings.ownRows)
    var ownOpen by remember { mutableStateOf<Int?>(null) }
    var ownLeft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val ownFocus = remember { FocusRequester() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    /** The row in hand, by its key in the list, and what puts everything back as it stood. */
    var held by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf<List<SectionSetting>>(emptyList()) }
    var ownBefore by remember { mutableStateOf("") }
    // The row carried last: the list keeps it in sight wherever it lands.
    var carried by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf(false) }

    fun reload() { graph.forgetHome(); loader.retry() }
    val first = remember { FocusRequester() }
    // Take each fresh load once. A reload keeps the old value until the new one lands, so compare identity.
    var taken by remember { mutableStateOf<List<SectionSetting>?>(null) }
    (loader.load as? Load.Ready)?.value?.let { if (it !== taken) { taken = it; rows = it } }


    // What the server holds. A change that can't be told goes back to this, and a line says so.
    var kept by remember { mutableStateOf<List<SectionSetting>?>(null) }
    (loader.load as? Load.Ready)?.value?.let { if (kept == null) kept = it }
    fun lost() = Toast.show("Couldn’t reach your server. Your rows are as they were.")

    fun save(next: List<SectionSetting>) {
        rows = next
        saving = true
        scope.launch {
            try { saveHomeRowsWithOwn(graph, next); kept = next; graph.forgetHome() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { rows = kept; lost() }
            saving = false
        }
    }

    /** Back to the server's own order, at once. For a few seconds Undo brings the profile's order back. */
    fun reset() {
        val before = rows.orEmpty()
        saving = true
        scope.launch {
            try {
                graph.catalog.resetHomeRows()
                kept = null; reload()
                Undo.after("Your rows follow the server’s layout again") {
                    Undo.scope.launch {
                        runCatching { saveHomeRowsWithOwn(graph, before) }
                            .onSuccess { kept = null; reload() }
                            .onFailure { Toast.show("Couldn’t reach your server. Its own layout stays.") }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { lost() }
            saving = false
        }
    }

    // Rules may be the same twice: the second of them has a name of its own.
    val ownKeys = own.mapIndexed { i, r -> "own-${r.hashCode()}-${own.take(i).count { it == r }}" }
    fun pickUp(key: String) { before = rows.orEmpty(); ownBefore = graph.settings.ownRows; carried = key; held = key }
    fun carry(by: Int) {
        val key = held ?: return
        // The list holds on to its first row by name: told to stay where it is, it does not run off with the row that moves.
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        val mine = ownKeys.indexOf(key)
        if (mine >= 0) {
            if (mine + by !in own.indices) return
            graph.settings.ownRows = app.aurora.tv.OwnRows.move(graph.settings.ownRows, mine, by)
        } else {
            val list = rows.orEmpty()
            val at = list.indexOfFirst { it.id == key }
            if (at < 0 || at + by !in list.indices) return
            rows = list.toMutableList().apply { add(at + by, removeAt(at)) }
        }
    }
    fun putDown() { held = null; if (rows != null && rows != before) save(rows.orEmpty()) }
    fun putBack() { held = null; rows = before; graph.settings.ownRows = ownBefore }
    BackHandler(enabled = held != null) { putBack() }

    app.aurora.tv.ui.theme.SkyBox {
        Box(Modifier.fillMaxSize().calm())
        Column(Modifier.padding(start = G.contentX - 16.dp, top = G.safeTop + 8.dp)) {
            Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.Bottom) {
                T("Home rows", Type.page)
                if (saving) { Gap(w = 16.dp); Spinner(18.dp, G.muted) }
            }
            Gap(h = 4.dp)
            T("What Home shows, and in which order. Saved to your profile on the server, so every screen matches." + if (graph.settings.onThisDay) " On this day keeps its place on this TV." else "", Type.meta, Modifier.padding(start = 16.dp))
            Gap(h = 16.dp)
            when (val l = loader.load) {
                Load.Loading -> Spinner(28.dp)
                is Load.Failed -> ErrorPanel(l.error, loader::retry)
                is Load.Ready -> {
                    val list = rows.orEmpty()
                    if (list.isEmpty()) T("This server doesn’t let profiles change its rows. Your own rows still work.", Type.body)
                    val sight = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                    LaunchedEffect(list.indexOfFirst { it.id == carried }, ownKeys.indexOf(carried)) { if (carried != null) { androidx.compose.runtime.withFrameNanos { }; runCatching { sight.bringIntoView() } } }
                    Row {
                    KeepInSight(above = 72.dp, below = 96.dp) { LazyColumn(
                        Modifier.width(600.dp).softEnds { listState.canScrollBackward }.onPreviewKeyEvent { e ->
                            // A row in hand has the arrows to itself.
                            if (held == null) return@onPreviewKeyEvent false
                            val by = when (e.key) { Key.DirectionUp -> -1; Key.DirectionDown -> 1; Key.DirectionLeft, Key.DirectionRight, Key.Menu -> 0; else -> return@onPreviewKeyEvent false }
                            if (e.type == KeyEventType.KeyDown && by != 0) carry(by)
                            true
                        },
                        state = listState, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 80.dp),
                    ) {
                        itemsIndexed(list, key = { _, r -> r.id }) { i, r ->
                            CarryRow(r.label, "${i + 1} of ${list.size}", place = i + 1, faint = r.hidden, held = held == r.id, aside = held != null,
                                Modifier.animateItem(null, Motion.brisk(), null).then(if (r.id == carried) Modifier.bringIntoViewRequester(sight) else Modifier).then(if (i == 0 && held == null) Modifier.focusRequester(first) else Modifier),
                                door = if (r.hidden) Icons.eyeOff else Icons.eye, doorSays = if (r.hidden) "Hidden. OK shows ${r.label}" else "Shown. OK hides ${r.label}",
                                onDoor = { save(list.map { if (it.id == r.id) r.copy(hidden = !r.hidden) else it }) }, onMenu = { open = r }) { if (held == r.id) putDown() else pickUp(r.id) }
                        }
                        item {
                            Gap(h = 16.dp)
                            T("Your own rows, under Continue Watching", Type.caption, Modifier.padding(start = 16.dp, bottom = 4.dp))
                        }
                        itemsIndexed(own, key = { i, _ -> ownKeys[i] }) { i, r ->
                            val key = ownKeys[i]
                            CarryRow(r.title(), "${i + 1} of ${own.size}", place = null, faint = false, held = held == key, aside = held != null,
                                Modifier.animateItem(null, Motion.brisk(), null).then(if (key == carried) Modifier.bringIntoViewRequester(sight) else Modifier),
                                door = Icons.gear, doorSays = "Change ${r.title()}", onDoor = { ownOpen = i }, onMenu = { ownOpen = i }) { if (held == key) putDown() else pickUp(key) }
                        }
                        item {
                            Box(Modifier.focusRequester(ownFocus)) {
                                if (own.size < app.aurora.tv.OwnRows.MAX) SettingRow("Make your own row", "Pick a kind, a genre, watched or not and an order. Unwatched comedies, top rated 1990s films, a mix of series.", "") {
                                    ownLeft = true; nav.go(app.aurora.tv.ui.nav.Route.RowMaker(own.size))
                                } else SettingRow("Make your own row", "You have ${app.aurora.tv.OwnRows.MAX} rows, the most Home holds. OK lists them, to delete one.", "") { full = true }
                            }
                            Gap(h = 16.dp)
                            if ((recipes.load as? Load.Ready)?.value?.isNotEmpty() == true)
                                SettingRow("Add a row", "Hidden gems, short films, a genre you love and more, from your server’s row gallery.", "") { gallery = true }
                            SettingRow("Reset to the server’s layout", "Shows every row in the order whoever runs your server set.", "") { if (!saving) reset() }
                        }
                    } }
                    Gap(w = 24.dp)
                    // What the keys do now, where the eye goes from the row. It changes as a row is picked up.
                    Column(Modifier.width(216.dp).padding(top = 8.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) {
                        SettingPicture(Pictured("rows-order", if (held != null) "held" else "", ""))
                        Gap(h = 16.dp)
                        T(if (held != null) "In your hand" else "Move a row", Type.title)
                        Gap(h = 8.dp)
                        T(if (held != null) "Up and Down carry it. OK puts it down. Back puts it back where it was." else "OK picks it up. Right of it, the eye hides it or shows it.", Type.body)
                    }
                    }
                    LaunchedEffect(Unit) {
                        // Back from the row maker lands on the rows it changed, not at the top of the page.
                        if (ownLeft) { ownLeft = false; listState.scrollToItem(list.size + own.size + 1); ownFocus.focusSoon() } else first.focusSoon()
                    }
                }
            }
        }
        val oi = ownOpen
        OptionPanel(oi?.let { own.getOrNull(it)?.title() }, buildList {
            if (oi != null) {
                add("change" to "Change its rules")
                add("delete" to "Delete this row")
            }
        }, null, ticks = false, onPick = { v ->
            val i = oi ?: return@OptionPanel
            val saved = graph.settings.ownRows
            when (v) {
                "change" -> { ownLeft = true; nav.go(app.aurora.tv.ui.nav.Route.RowMaker(i)) }
                "delete" -> {
                    val name = own[i].title()
                    graph.settings.ownRows = app.aurora.tv.OwnRows.remove(saved, i)
                    Undo.after("Deleted $name") { graph.settings.ownRows = saved }
                }
            }
        }) { ownOpen = null }
        // Home is full: the rows of yours, so one goes and the next has its place.
        OptionPanel(if (full) "Home holds ${app.aurora.tv.OwnRows.MAX} of your rows. Delete which?" else null, own.mapIndexed { i, r -> "$i" to r.title() }, null, ticks = false, onPick = { v ->
            val saved = graph.settings.ownRows
            val i = v.toInt()
            graph.settings.ownRows = app.aurora.tv.OwnRows.remove(saved, i)
            Undo.after("Deleted ${own[i].title()}") { graph.settings.ownRows = saved }
        }) { full = false }
        val o = open
        val list = rows.orEmpty()
        val at = o?.let { r -> list.indexOfFirst { it.id == r.id } } ?: -1
        val options = buildList {
            if (o != null) add("toggle" to if (o.hidden) "Show this row" else "Hide this row")
            if (at > 0) add("top" to "Move to the top")
            if (at in 0 until list.lastIndex) add("bottom" to "Move to the bottom")
            if (o?.isCustom == true) add("remove" to "Remove this row")
        }
        OptionPanel(o?.label, options, null, onPick = { v ->
            if (o == null || at < 0) return@OptionPanel
            if (v == "remove") {
                open = null
                val before = list
                rows = list.filter { it.id != o.id }
                Undo.later("Removed ${o.label}", back = { rows = before }, done = { kept = null; reload() }) { graph.catalog.removeHomeRow(o.id) }
                return@OptionPanel
            }
            val m = list.toMutableList()
            when (v) {
                "toggle" -> m[at] = o.copy(hidden = !o.hidden)
                "top" -> m.add(0, m.removeAt(at))
                "bottom" -> m.add(m.removeAt(at))
            }
            save(m)
        }) { open = null }
        val all = (recipes.load as? Load.Ready)?.value.orEmpty()
        OptionPanel(if (gallery) "Add a row" else null, all.map { it.key + "|" + it.type to it.name }, null, ticks = false, onPick = { v ->
            val r = all.firstOrNull { it.key + "|" + it.type == v } ?: return@OptionPanel
            gallery = false
            saving = true
            scope.launch {
                runCatching { graph.catalog.addHomeRow(r, rows.orEmpty().size) }
                    .onSuccess { Toast.show("Added ${r.name} to the bottom of Home") }.onFailure { Toast.show("Couldn’t add ${r.name}. Try again.") }
                saving = false
                reload()
            }
        }) { gallery = false }
    }
}

/**
 * One Home row in the list: OK picks it up or puts it down, and the small button right of it is for what else it does.
 * In the hand it is lit from edge to edge and wears the two arrows. [aside]: a row is in hand, so the small buttons go.
 */
@Composable
private fun CarryRow(
    name: String, at: String, place: Int?, faint: Boolean, held: Boolean, aside: Boolean, modifier: Modifier,
    door: androidx.compose.ui.graphics.vector.ImageVector, doorSays: String, onDoor: () -> Unit, onMenu: () -> Unit, onClick: () -> Unit,
) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Focusable(onClick, Modifier.weight(1f), RoundedCornerShape(G.rCard), scale = 1f, ring = false, onLongClick = onMenu.takeIf { !held },
        label = listOf(name, at, if (held) "in your hand" else if (faint) "hidden" else null).filterNotNull().joinToString(", ")) { f ->
        val ink = if (f) G.onFocus else if (faint) G.muted else G.ink
        Row(Modifier.fillMaxWidth().height(40.dp).background(if (f) G.focus else Color.Transparent).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (place != null) { T("$place", Type.label.copy(textAlign = TextAlign.End), Modifier.width(24.dp), color = if (f) G.onFocusDim else G.muted, maxLines = 1); Gap(w = 16.dp) }
            T(name, Type.label, Modifier.weight(1f), color = ink, maxLines = 1)
            if (held) { Gap(w = 12.dp); Icon(Icons.sort, 20.dp, ink) }
        }
    }
    Gap(w = 4.dp)
    Focusable(onDoor, Modifier.focusProperties { canFocus = !aside }.size(48.dp, 40.dp), RoundedCornerShape(G.rCard), scale = 1f, ring = false, onLongClick = onMenu, label = doorSays) { f ->
        Box(Modifier.fillMaxSize().background(if (f) G.focus else Color.Transparent), contentAlignment = Alignment.Center) {
            if (!aside) Icon(door, 20.dp, if (f) G.onFocus else if (faint) G.muted else G.inkDim)
        }
    }
}

internal val SIZES = listOf("small" to "Small", "medium" to "Medium", "large" to "Large", "xlarge" to "Extra large", "xxlarge" to "Largest")
private val FONTS = listOf("sans-serif" to "Sans serif", "serif" to "Serif", "monospace" to "Monospace")
internal val COLOURS = listOf("#ffffff" to "White", "#f5e663" to "Yellow", "#7fe0ff" to "Cyan", "#9be37f" to "Green", "#cccccc" to "Grey")
internal val BACKGROUNDS = listOf("box" to "Box behind the text", "shadow" to "Drop shadow", "outline" to "Outline", "none" to "None")
private val OPACITY = listOf("25" to "25%", "50" to "50%", "75" to "75%", "100" to "100%")
private val POSITIONS = listOf("bottom" to "Bottom", "lower-third" to "Higher, clear of on-screen text", "top" to "Top")

/**
 * Subtitle size, font, colour, background and position, with a live preview.
 * The style is Silo's shared one, so a change here shows in the web player too.
 */
@Composable
fun SubtitleStyleScreen() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) { graph.catalog.subtitleStyle() }
    var style by remember { mutableStateOf<SubtitleStyle?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    (loader.load as? Load.Ready)?.value?.let { if (style == null) style = it }

    // The preview changes at once. When the server can't be told, the last style it kept comes back and a line says so.
    var kept by remember { mutableStateOf<SubtitleStyle?>(null) }
    fun set(next: SubtitleStyle) {
        val last = kept ?: style
        style = next
        scope.launch {
            runCatching { graph.catalog.saveSubtitleStyle(next) }.onSuccess { kept = next }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (style == next) style = last; Toast.show("Couldn’t reach your server. The style is as it was.") }
        }
    }

    app.aurora.tv.ui.theme.SkyBox {
        val s = style
        if (s == null) {
            when (val l = loader.load) { is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }; else -> Centered { Spinner(28.dp) } }
            return@SkyBox
        }
        Box(Modifier.fillMaxSize().calm())
        Row(Modifier.padding(start = G.contentX - 16.dp, top = G.safeTop + 8.dp, end = G.safeX)) {
            Column(Modifier.width(404.dp)) {
                T("Subtitle style", Type.page, Modifier.padding(start = 16.dp))
                Gap(h = 4.dp)
                T("Applies to text subtitles on this Fire TV. Image subtitles from discs keep their own look.", Type.meta, Modifier.padding(start = 16.dp))
                Gap(h = 16.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.focusRequester(first)) { SettingRow("Size", "", SIZES.label(s.fontSize)) { open = "size" } }
                    SettingRow("Font", "", FONTS.label(s.fontFamily)) { open = "font" }
                    SettingRow("Text colour", "", COLOURS.label(s.fontColor)) { open = "colour" }
                    SettingRow("Background", "", BACKGROUNDS.label(s.backgroundStyle)) { open = "bg" }
                    if (s.backgroundStyle == "box") SettingRow("Background opacity", "", "${s.backgroundOpacity}%") { open = "opacity" }
                    SettingRow("Position", "", POSITIONS.label(s.position)) { open = "position" }
                    // Six choices go with one press, so one press brings them back.
                    SettingRow("Reset", "Large white text on a dark box.", "") {
                        if (s == SubtitleStyle()) Toast.show("Nothing to reset. This is the style subtitles start with.")
                        else { set(SubtitleStyle()); Undo.after("Subtitle style reset") { set(s) } }
                    }
                }
            }
            Gap(w = 32.dp)
            Box(Modifier.weight(1f).padding(top = 8.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard))) {
                Art("demo:still/23/Preview", Modifier.fillMaxSize())
                SubtitlePreview(s, "I said I’d come back for you.\nI never said when.", Modifier.fillMaxSize())
            }
        }
        LaunchedEffect(Unit) { first.focusSoon() }
        val (title, options, current) = when (open) {
            "size" -> Triple("Size", SIZES, s.fontSize)
            "font" -> Triple("Font", FONTS, s.fontFamily)
            "colour" -> Triple("Text colour", COLOURS, s.fontColor)
            "bg" -> Triple("Background", BACKGROUNDS, s.backgroundStyle)
            "opacity" -> Triple("Background opacity", OPACITY, s.backgroundOpacity.toString())
            "position" -> Triple("Position", POSITIONS, s.position)
            else -> Triple(null, emptyList(), null)
        }
        OptionPanel(title, options, current, onPick = { v ->
            set(when (open) {
                "size" -> s.copy(fontSize = v)
                "font" -> s.copy(fontFamily = v)
                "colour" -> s.copy(fontColor = v)
                "bg" -> s.copy(backgroundStyle = v, textOutline = v == "outline")
                "opacity" -> s.copy(backgroundOpacity = v.toInt())
                "position" -> s.copy(position = v)
                else -> s
            })
        }) { open = null }
    }
}

internal fun List<Pair<String, String>>.label(v: String) = firstOrNull { it.first.equals(v, true) }?.second ?: v

fun parseHex(hex: String, alpha: Float = 1f): Color = runCatching {
    val c = android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
    Color(c).copy(alpha = alpha)
}.getOrDefault(Color.White.copy(alpha = alpha))

/** The box behind a subtitle: corners no rounder than its padding, so no letter meets one. */
private val BOX_CORNER = 8.dp

/** One line in the chosen style, at the size a 540 dp high picture shows it. */
@Composable
fun SubtitleSample(s: SubtitleStyle, text: String) {
    val px = (540 * s.heightFraction).coerceAtMost(40f)
    val family = when (s.fontFamily) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> app.aurora.tv.ui.theme.Letters }
    val base = TextStyle(color = parseHex(s.fontColor, s.textOpacity / 100f), fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { px.dp.toSp() }, lineHeight = 1.25.em, fontFamily = family, fontWeight = FontWeight.SemiBold,
        shadow = if (s.backgroundStyle == "shadow") Shadow(Color(0xE6000000), Offset(2f, 2f), 6f) else null)
    Box(Modifier.background(if (s.backgroundStyle == "box") parseHex(s.backgroundColor, s.backgroundOpacity / 100f) else Color.Transparent, RoundedCornerShape(BOX_CORNER)).padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (s.backgroundStyle == "outline" || s.textOutline) BasicText(text, style = base.copy(color = parseHex(s.textOutlineColor), drawStyle = Stroke(width = px * 0.18f)))
        BasicText(text, style = base)
    }
}

/** Draws one subtitle the way the player will, sized to the box it sits in. */
@Composable
fun SubtitlePreview(s: SubtitleStyle, text: String, modifier: Modifier, covered: Float = 0f, widest: Dp = Dp.Unspecified) {
    BoxWithConstraints(modifier) {
        val px = maxHeight.value * s.heightFraction
        val family = when (s.fontFamily) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> app.aurora.tv.ui.theme.Letters }
        val ink = parseHex(s.fontColor, s.textOpacity / 100f)
        val base = TextStyle(color = ink, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { px.dp.toSp() }, lineHeight = 1.25.em, fontFamily = family, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            shadow = if (s.backgroundStyle == "shadow") Shadow(Color(0xE6000000), Offset(2f, 2f), 6f) else null)
        val align = when (s.position) { "top" -> Alignment.TopCenter; else -> Alignment.BottomCenter }
        val pad: Dp = when (s.position) { "lower-third" -> maxHeight * maxOf(0.22f, covered); "top" -> maxHeight * 0.07f; else -> maxHeight * maxOf(0.07f, covered) }
        Box(Modifier.fillMaxSize().padding(top = if (s.position == "top") pad else 0.dp, bottom = if (s.position != "top") pad else 0.dp), contentAlignment = align) {
            val boxBg = if (s.backgroundStyle == "box") parseHex(s.backgroundColor, s.backgroundOpacity / 100f) else Color.Transparent
            Box(Modifier.widthIn(max = widest).background(boxBg, RoundedCornerShape(BOX_CORNER)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                if (s.backgroundStyle == "outline" || s.textOutline) BasicText(text, style = base.copy(color = parseHex(s.textOutlineColor), drawStyle = Stroke(width = px / 7f), shadow = null))
                BasicText(text, style = base)
            }
        }
    }
}
