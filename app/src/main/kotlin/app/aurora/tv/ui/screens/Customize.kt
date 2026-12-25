package app.aurora.tv.ui.screens

import app.aurora.tv.ui.components.Undo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.sp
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
 * Hide and reorder the Home rows. Silo stores the result per profile, so the
 * same order shows on every device the profile uses.
 */
@Composable
fun HomeRowsScreen() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader(graph.store.profile?.id to graph.demo) { graph.catalog.homeRowSettings() }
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

    fun reload() { graph.forgetHome(); loader.retry() }
    val first = remember { FocusRequester() }
    // Take each fresh load once. A reload keeps the old value until the new one lands, so compare identity.
    var taken by remember { mutableStateOf<List<SectionSetting>?>(null) }
    (loader.load as? Load.Ready)?.value?.let { if (it !== taken) { taken = it; rows = it } }


    // What the server holds. A change that can't be told goes back to this, and a line says so.
    var kept by remember { mutableStateOf<List<SectionSetting>?>(null) }
    (loader.load as? Load.Ready)?.value?.let { if (kept == null) kept = it }
    fun lost() = Toast.show("Couldn’t reach your server. Your rows are as they were.", 4000L)

    fun save(next: List<SectionSetting>) {
        rows = next
        saving = true
        scope.launch {
            try { graph.catalog.saveHomeRows(next); kept = next; graph.forgetHome() }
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
                        runCatching { graph.catalog.saveHomeRows(before) }
                            .onSuccess { kept = null; reload() }
                            .onFailure { Toast.show("Couldn’t reach your server. Its own layout stays.", 4000L) }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { lost() }
            saving = false
        }
    }

    app.aurora.tv.ui.theme.SkyBox {
        Box(Modifier.fillMaxSize().calm())
        Column(Modifier.padding(start = G.contentX - 16.dp, top = G.safeTop + 8.dp)) {
            Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.Bottom) {
                T("Home rows", Type.page)
                if (saving) { Gap(w = 16.dp); Spinner(18.dp, G.muted) }
            }
            Gap(h = 4.dp)
            T("Press OK on a row to hide it or move it. Saved to your profile on the server, so every screen matches.", Type.meta, Modifier.padding(start = 16.dp))
            Gap(h = 16.dp)
            when (val l = loader.load) {
                Load.Loading -> Spinner(28.dp)
                is Load.Failed -> ErrorPanel(l.error, loader::retry)
                is Load.Ready -> {
                    val list = rows.orEmpty()
                    if (list.isEmpty()) T("This server doesn’t let profiles change its rows. Your own rows still work.", Type.body)
                    KeepInSight(above = 72.dp, below = 96.dp) { LazyColumn(Modifier.width(640.dp).softEnds { listState.canScrollBackward }, state = listState, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                        itemsIndexed(list, key = { _, r -> r.id }) { i, r ->
                            Box(if (i == 0) Modifier.focusRequester(first) else Modifier) {
                                SettingRow(r.label, "", if (r.hidden) "Hidden" else "Shown", place = i + 1, ticked = !r.hidden) { open = r }
                            }
                        }
                        item {
                            Gap(h = 16.dp)
                            T("Your own rows", Type.caption, Modifier.padding(start = 16.dp, bottom = 4.dp))
                        }
                        itemsIndexed(own, key = { i, _ -> "own-$i" }) { i, r ->
                            SettingRow(r.title(), "Made by you. Sits under Continue Watching.", "Change") { ownOpen = i }
                        }
                        item {
                            Box(Modifier.focusRequester(ownFocus)) {
                                if (own.size < app.aurora.tv.OwnRows.MAX) SettingRow("Make your own row", "Pick a kind, a genre, watched or not and an order. Unwatched comedies, top rated 1990s films, a mix of series.", "") {
                                    ownLeft = true; nav.go(app.aurora.tv.ui.nav.Route.RowMaker(own.size))
                                } else SettingRow("Make your own row", "You have ${app.aurora.tv.OwnRows.MAX} rows, the most Home holds. Delete one to make another.", "") { }
                            }
                            Gap(h = 16.dp)
                            if ((recipes.load as? Load.Ready)?.value?.isNotEmpty() == true)
                                SettingRow("Add a row", "Hidden gems, short films, a genre you love and more, from your server’s row gallery.", "") { gallery = true }
                            SettingRow("Reset to the server’s layout", "Shows every row in the order whoever runs your server set.", "") { if (!saving) reset() }
                        }
                    } }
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
                if (oi > 0) add("up" to "Move up")
                if (oi < own.lastIndex) add("down" to "Move down")
                add("delete" to "Delete this row")
            }
        }, null, ticks = false, onPick = { v ->
            val i = oi ?: return@OptionPanel
            val saved = graph.settings.ownRows
            when (v) {
                "change" -> { ownLeft = true; nav.go(app.aurora.tv.ui.nav.Route.RowMaker(i)) }
                "up" -> graph.settings.ownRows = app.aurora.tv.OwnRows.move(saved, i, -1)
                "down" -> graph.settings.ownRows = app.aurora.tv.OwnRows.move(saved, i, 1)
                "delete" -> {
                    val name = own[i].title()
                    graph.settings.ownRows = app.aurora.tv.OwnRows.remove(saved, i)
                    Undo.after("Deleted $name") { graph.settings.ownRows = saved }
                }
            }
        }) { ownOpen = null }
        val o = open
        val list = rows.orEmpty()
        val at = o?.let { r -> list.indexOfFirst { it.id == r.id } } ?: -1
        val options = buildList {
            if (o != null) add("toggle" to if (o.hidden) "Show this row" else "Hide this row")
            if (at > 0) { add("up" to "Move up"); add("top" to "Move to the top") }
            if (at in 0 until list.lastIndex) { add("down" to "Move down"); add("bottom" to "Move to the bottom") }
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
                "up" -> m.add(at - 1, m.removeAt(at))
                "down" -> m.add(at + 1, m.removeAt(at))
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
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (style == next) style = last; Toast.show("Couldn’t reach your server. The style is as it was.", 4000L) }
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
                    SettingRow("Reset", "Large white text on a dark box.", "") { set(SubtitleStyle()) }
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
    val family = when (s.fontFamily) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> FontFamily.SansSerif }
    val base = TextStyle(color = parseHex(s.fontColor, s.textOpacity / 100f), fontSize = px.sp, lineHeight = (px * 1.25f).sp, fontFamily = family, fontWeight = FontWeight.SemiBold,
        shadow = if (s.backgroundStyle == "shadow") Shadow(Color(0xE6000000), Offset(2f, 2f), 6f) else null)
    Box(Modifier.background(if (s.backgroundStyle == "box") parseHex(s.backgroundColor, s.backgroundOpacity / 100f) else Color.Transparent, RoundedCornerShape(BOX_CORNER)).padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (s.backgroundStyle == "outline" || s.textOutline) BasicText(text, style = base.copy(color = parseHex(s.textOutlineColor), drawStyle = Stroke(width = px * 0.18f)))
        BasicText(text, style = base)
    }
}

/** Draws one subtitle the way the player will, sized to the box it sits in. */
@Composable
fun SubtitlePreview(s: SubtitleStyle, text: String, modifier: Modifier, covered: Float = 0f) {
    BoxWithConstraints(modifier) {
        val px = maxHeight.value * s.heightFraction
        val family = when (s.fontFamily) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> FontFamily.SansSerif }
        val ink = parseHex(s.fontColor, s.textOpacity / 100f)
        val base = TextStyle(color = ink, fontSize = px.sp, lineHeight = (px * 1.25f).sp, fontFamily = family, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            shadow = if (s.backgroundStyle == "shadow") Shadow(Color(0xE6000000), Offset(2f, 2f), 6f) else null)
        val align = when (s.position) { "top" -> Alignment.TopCenter; else -> Alignment.BottomCenter }
        val pad: Dp = when (s.position) { "lower-third" -> maxHeight * maxOf(0.22f, covered); "top" -> maxHeight * 0.07f; else -> maxHeight * maxOf(0.07f, covered) }
        Box(Modifier.fillMaxSize().padding(top = if (s.position == "top") pad else 0.dp, bottom = if (s.position != "top") pad else 0.dp), contentAlignment = align) {
            val boxBg = if (s.backgroundStyle == "box") parseHex(s.backgroundColor, s.backgroundOpacity / 100f) else Color.Transparent
            Box(Modifier.background(boxBg, RoundedCornerShape(BOX_CORNER)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                if (s.backgroundStyle == "outline" || s.textOutline) BasicText(text, style = base.copy(color = parseHex(s.textOutlineColor), drawStyle = Stroke(width = px / 7f), shadow = null))
                BasicText(text, style = base)
            }
        }
    }
}
