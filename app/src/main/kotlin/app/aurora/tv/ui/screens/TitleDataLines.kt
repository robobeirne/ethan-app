package app.aurora.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.aurora.silo.Item
import app.aurora.silo.KeyAnswer
import app.aurora.silo.titles.Barcode
import app.aurora.silo.titles.Concern
import app.aurora.silo.titles.TitleWarnings
import app.aurora.silo.titles.TopicVotes
import app.aurora.tv.Graph
import app.aurora.tv.LocalGraph
import app.aurora.tv.PhoneKeys
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Keyboard
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.QrCode
import app.aurora.tv.ui.components.Side
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.fillHere
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.inkDimHere
import app.aurora.tv.ui.components.inkHere
import app.aurora.tv.ui.components.modal
import app.aurora.tv.ui.components.sideIn
import app.aurora.tv.ui.components.sideOut
import app.aurora.tv.ui.components.turned
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/**
 * A film's colours from first scene to last, as thin bands side by side. [at], 0 to 1, draws a playhead on it.
 * Drawn once: the bands are 160 rectangles, and nothing here changes while the page stands.
 */
@Composable
internal fun BarcodeStrip(code: Barcode, modifier: Modifier = Modifier, at: Float? = null) {
    val head = G.onArt
    Canvas(modifier.clip(RoundedCornerShape(G.rSmall)).clearAndSetSemantics { contentDescription = "The film’s colours, start to end" }) {
        val n = code.size
        val w = size.width / n
        // Each band runs a hair into the next, so no seam of the ground shows between two of them.
        for (i in 0 until n) drawRect(Color(0xFF000000.toInt() or code.bands[i]), Offset(i * w, 0f), Size(w + 1f, size.height))
        if (at != null) {
            val x = (size.width * at.coerceIn(0f, 1f)).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawRect(Color(0xB3000000), Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
            drawRect(head, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}

/** The barcode this TV holds for [item], looked up again when a new one has been made. Null with the setting off. */
@Composable
internal fun rememberBarcode(item: Item?): Barcode? {
    val graph = LocalGraph.current
    val book = graph.dataBook
    val made by book.data.barcodes.kept.collectAsState()
    val on = book.barcode
    val code by produceState<Barcode?>(null, item?.id, made, on, book.invented) { value = if (on && item != null && !item.isSeries) book.data.barcodeOf(item, book.invented) else null }
    return code
}

/** True when [item]'s page asks Does the Dog Die: a key is set, topics are ticked, and no child is watching. A page not yet known of is taken for a film's. */
internal fun warningsAsked(graph: Graph, item: Item?): Boolean {
    val book = graph.dataBook
    return book.dogKey.isNotEmpty() && book.concerns.isNotEmpty() && !graph.kids && graph.store.profile?.isChild != true && (item == null || app.aurora.silo.titles.DogDie.keyOf(item) != null)
}

/** The height of the warnings line, which stands on a page from the start so that nothing moves when the answer comes. */
private val WARN_HIGH = 36.dp
/** The room the page keeps for it: the title's lettering knows from this where it will stand. */
internal fun warningsRoom(graph: Graph, item: Item?): androidx.compose.ui.unit.Dp = if (warningsAsked(graph, item)) WARN_HIGH + 8.dp else 0.dp

/**
 * What a title page gains between its words and its buttons: the content warnings for the topics this profile
 * ticked, and the film's barcode once this Fire TV has made one. The warnings may give the plot away, so the line
 * says only how many there are until OK opens it. OK again shows the votes. The barcode lies in the air over the
 * buttons and takes no room, so a page stands the same with it and without.
 */
@Composable
internal fun TitleDataLines(item: Item, modifier: Modifier = Modifier, /** Where Down goes from the warnings: the page's first button. */ below: FocusRequester? = null) {
    val graph = LocalGraph.current
    val code = rememberBarcode(item)
    val asked = warningsAsked(graph, item)
    if (code == null && !asked) return
    Column(modifier) {
        if (asked) WarningsLine(item, below)
        if (code != null) BarcodeStrip(code, Modifier.layout { m, c ->
            val p = m.measure(c.copy(minHeight = 0))
            layout(p.width, 0) { p.place(0, 8.dp.roundToPx()) }
        }.size(320.dp, 8.dp))
    }
}

@Composable
private fun WarningsLine(item: Item, below: FocusRequester?) {
    val graph = LocalGraph.current
    val book = graph.dataBook
    val key = book.dogKey
    val mine = book.concerns
    // First: whether the answer is in. Second: the answer, null for a title the site does not list.
    val answer by produceState<Pair<Boolean, TitleWarnings?>>(false to null, item.id, item.tmdbId, item.imdbId, key, mine, book.invented) { value = true to book.data.warningsOf(item, key, book.invented) }
    val about = answer.second?.about(mine).orEmpty()
    val warned = about.filter { it.happens }
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    var votes by remember { mutableStateOf(false) }
    val line = remember { FocusRequester() }
    val said = when {
        !answer.first -> "Warnings: asking…"
        answer.second == null -> "Warnings: not listed"
        about.isEmpty() -> "Warnings: no votes on your topics"
        open -> TitleWarnings.opened(warned)
        else -> TitleWarnings.folded(warned.size)
    }
    val folded = !open && warned.isNotEmpty()
    Gap(h = 8.dp)
    if (about.isEmpty()) Row(Modifier.heightIn(min = WARN_HIGH), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.flag, 16.dp, inkDimHere()); Gap(w = 8.dp)
        T(said, Type.meta, color = inkDimHere(), maxLines = 1)
    } else Focusable({ if (folded) open = true else votes = true }, if (below != null) Modifier.focusProperties { down = below } else Modifier, shape = RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = line,
        label = "$said. ${if (folded) "Press OK to show them. They may give the plot away." else "Press OK for the votes."} ${TitleWarnings.CREDIT}") { f ->
        Column(Modifier.turned(if (f) G.focus else fillHere(0.08f)).padding(horizontal = 12.dp)) {
            Row(Modifier.heightIn(min = WARN_HIGH), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.flag, 16.dp, if (f) G.onFocus else inkHere()); Gap(w = 8.dp)
                T(said, Type.meta, Modifier.weight(1f, fill = false), color = if (f) G.onFocus else inkHere(), maxLines = 2)
                Gap(w = 12.dp)
                T(if (folded) "Show" else "Votes", Type.label, color = if (f) G.onFocus else inkHere(), maxLines = 1)
                // The site asks for these words wherever its answers show.
                if (!open) { Gap(w = 16.dp); T(TitleWarnings.CREDIT, Type.caption, color = if (f) G.onFocusDim else inkDimHere(), maxLines = 1) }
            }
            // Opened, the line is full of its topics: the site's name goes under them.
            if (open) { T(TitleWarnings.CREDIT, Type.caption, color = if (f) G.onFocusDim else inkDimHere(), maxLines = 1); Gap(h = 8.dp) }
        }
    }
    VotesPanel(about.takeIf { votes && it.isNotEmpty() }, item.title) { votes = false; runCatching { line.requestFocus() } }
}

/** The film's barcode on the pause card, with the place the film stands at. Nothing until this Fire TV has made one. */
@Composable
internal fun PauseBarcode(w: Item, at: Float) {
    val code = rememberBarcode(w) ?: return
    BarcodeStrip(code, Modifier.size(400.dp, 16.dp), at)
}

/** The votes behind the warnings, in a side panel. Up and Down scroll it; OK or Back closes it. */
@Composable
private fun VotesPanel(about: List<TopicVotes>?, title: String, onClose: () -> Unit) = Side.Panel {
    Side.Ground(about != null, 470.dp)
    AnimatedVisibility(about != null, Modifier.fillMaxSize(), enter = sideIn(), exit = sideOut()) {
        val all = about ?: return@AnimatedVisibility
        val close = remember { FocusRequester() }
        val scroll = rememberScrollState()
        val scope = rememberCoroutineScope()
        BackHandler { onClose() }
        Row(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxHeight().width(470.dp).padding(top = G.safeTop + 8.dp, start = 32.dp, end = G.safeX, bottom = G.safeBottom).modal()
                .onPreviewKeyEvent { e ->
                    val step = when (e.key) { Key.DirectionDown -> 150f; Key.DirectionUp -> -150f; else -> return@onPreviewKeyEvent false }
                    if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                    true
                }) {
                T("Warnings", Type.title, maxLines = 1)
                T(title, Type.meta, maxLines = 1)
                Gap(h = 12.dp)
                Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val (yes, no) = all.partition { it.happens }
                    if (yes.isNotEmpty()) T("Viewers say it happens", Type.caption)
                    yes.forEach { VoteLine(it) }
                    if (no.isNotEmpty()) { if (yes.isNotEmpty()) Gap(h = 8.dp); T("Viewers say it does not", Type.caption) }
                    no.forEach { VoteLine(it) }
                    Gap(h = 8.dp)
                    T("Votes by viewers of doesthedogdie.com, for the topics ticked in Settings, Content warnings. A film may hold more than they have listed.", Type.caption, maxLines = 4)
                    T(TitleWarnings.CREDIT, Type.caption, color = G.ink, maxLines = 1)
                }
                Gap(h = 12.dp)
                PillButton("Close", onClick = onClose, focusRequester = close)
            }
        }
        LaunchedEffect(Unit) { close.focusSoon() }
    }
}

@Composable
private fun VoteLine(t: TopicVotes) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    T(t.short.replaceFirstChar { it.uppercase() }, Type.label, Modifier.weight(1f), color = G.ink, maxLines = 2)
    Gap(w = 12.dp)
    T(t.figures, Type.meta, maxLines = 1)
}

/** What the page says of an answer to a key. Null: the key is good and is kept. */
internal fun dogKeyTrouble(a: KeyAnswer): String? = when (a) {
    is KeyAnswer.Good, KeyAnswer.SpentToday -> null
    KeyAnswer.Refused -> "Does the Dog Die does not know this key. Copy it from your profile page there once more."
    KeyAnswer.NoAnswer -> "Does the Dog Die gives no answer. The key is not saved. Try again in a minute."
}

/** What a good key is told, with what is left of its month where the site says so. */
internal fun dogKeyGood(a: KeyAnswer): String = when (a) {
    is KeyAnswer.Good -> "The key works." + (a.left?.let { left -> " $left of ${a.perDay ?: "its"} requests are left this month." } ?: "")
    KeyAnswer.SpentToday -> "The key works, and has no requests left for now. Warnings come back when the site allows more."
    KeyAnswer.Refused -> "Does the Dog Die does not know this key any more."
    KeyAnswer.NoAnswer -> "Does the Dog Die gives no answer. Try again in a minute."
}

/** The key page over Settings, while [app.aurora.tv.DataBook.keyPage] says so. */
@Composable
internal fun WarningsKeyHost() {
    val book = LocalGraph.current.dataBook
    if (book.keyPage) Dialog({ book.keyPage = false }, DialogProperties(usePlatformDefaultWidth = false)) { WarningsKeyPage { book.keyPage = false } }
}

/** The viewer's own Does the Dog Die key: pasted on a phone, which sends it here encrypted, or typed with the remote. */
@Composable
internal fun WarningsKeyPage(onClose: () -> Unit) {
    val graph = LocalGraph.current
    val book = graph.dataBook
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val letters = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }

    fun take(key: String) {
        val k = key.trim()
        if (asking || k.isEmpty()) return
        asking = true; trouble = null
        scope.launch {
            val a = book.data.warnings.check(k)
            asking = false
            trouble = dogKeyTrouble(a)
            if (trouble != null) return@launch
            book.dogKey = k; book.keySaid = ""
            Toast.show("Content warnings are on. " + dogKeyGood(a))
            onClose()
        }
    }

    val phone = remember { PhoneKeys(signIn = true, secretName = "Does the Dog Die key") }
    val url = remember { phone.start() }
    DisposableEffect(Unit) { onDispose { phone.stop() } }
    LaunchedEffect(phone) { phone.login.collect { l -> if (l != null) take(l.second) } }

    Box(Modifier.fillMaxSize().background(G.ground), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(400.dp)) {
                T("Does the Dog Die key", Type.title)
                Gap(h = 12.dp)
                T("1.  On your phone, sign in at doesthedogdie.com. An account is free.", Type.body, maxLines = 3)
                Gap(h = 8.dp)
                T("2.  Open your profile page there and copy the API key.", Type.body, maxLines = 3)
                Gap(h = 8.dp)
                T(if (typing) "3.  Type the key and choose Save." else if (url != null) "3.  Scan this code, paste the key and press Send. Your phone needs the same Wi-Fi as this Fire TV." else "3.  Type the key with the remote. This Fire TV is on no home network, so a phone can’t reach it.", Type.body, maxLines = 4)
                Gap(h = 16.dp)
                T(if (asking) "Asking Does the Dog Die…" else trouble.orEmpty(), Type.label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 3)
                Gap(h = 16.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (typing) PillButton("Save", Icons.check, onClick = { take(typed) })
                    else PillButton("Type it here", onClick = { typing = true }, focusRequester = first)
                    if (book.dogKey.isNotEmpty()) PillButton("Remove the key", Icons.close, onClick = {
                        book.dogKey = ""; book.keySaid = ""
                        scope.launch { book.data.warnings.forget(); Toast.show("The key is gone, and so are its warnings."); onClose() }
                    })
                    PillButton("Close", onClick = onClose)
                }
            }
            if (typing) Column(Modifier.width(320.dp)) {
                T(typed.ifEmpty { "The key" }, Type.label, color = if (typed.isEmpty()) G.muted else G.ink, maxLines = 2)
                Gap(h = 12.dp)
                Keyboard(onKey = { if (typed.length < 80) typed += it }, onBackspace = { typed = typed.dropLast(1) }, extended = true, firstKey = letters, onClear = { typed = "" })
                LaunchedEffect(Unit) { letters.focusSoon() }
            } else if (url != null) Box(Modifier.padding(8.dp)) { QrCode(url, Modifier.size(220.dp)) }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

private val ON_OFF = listOf("on" to "On", "off" to "Off")
private fun said(on: Boolean) = if (on) "on" else "off"

/** The rows these features add to the Settings page called [page]: Playback, Title pages, and Content warnings, a page of their own. */
internal fun titleDataRows(page: String, graph: Graph): List<SRow> = buildList {
    val book = graph.dataBook
    when (page) {
        "playback" -> add(SRow.Pick(Choice("crowd", "Skip markers from TheIntroDB",
            "Where your server marks no intro or no credits, this TV asks theintrodb.org, a free list kept by its users, and shows the same Skip buttons. The title’s TMDB number, its season, episode and length go to theintrodb.org. Nothing about you goes with them. Your server’s own marks always win.",
            ON_OFF, said(book.crowdMarks)) { book.crowdMarks = it == "on" }))
        "title-pages" -> add(SRow.Pick(Choice("barcode", "Film barcode",
            "A strip of the film’s colours from first scene to last, on the pause card and on its title page. This Fire TV makes it from the film’s seek pictures the first time the film plays here, and keeps it.",
            ON_OFF, said(book.barcode)) { book.barcode = it == "on" }))
        "warnings" -> {
            val key = book.dogKey
            add(SRow.Go("Does the Dog Die key", "Viewers of doesthedogdie.com vote on what happens in a film: a dog dies, flashing lights, needles. The site asks for a key of your own: free, on your profile page there, good for 5,000 requests a month. " +
                "With a key, this TV asks the site about each film or series whose page you open. Its IMDb number goes to doesthedogdie.com (its TMDB number where Silo has no IMDb number, its name where Silo has neither), and the answer is kept for a week. The site does not learn who you are on Silo. One key serves everyone on this TV.",
                if (key.isEmpty()) "Not set" else "Set", id = "dogkey") { book.keyPage = true })
            if (key.isNotEmpty()) add(SRow.Go("Test the key", "Asks Does the Dog Die whether the key still works, and how many requests are left this month.", book.keySaid, id = "dogtest") {
                book.keySaid = "Asking…"
                graph.scope.launch { val a = book.data.warnings.check(key); book.keySaid = when (a) { is KeyAnswer.Good -> "Works"; KeyAnswer.SpentToday -> "Spent"; KeyAnswer.Refused -> "Refused"; KeyAnswer.NoAnswer -> "No answer" }; Toast.show(dogKeyGood(a)) }
            })
            add(SRow.Fact("How it shows", "A title page says “Warnings: 2” and no more, since a warning can give the plot away. OK opens the line, and OK again shows the votes. Children’s profiles and Kids mode ask nothing."))
            add(SRow.Head("Warn me about"))
            val mine = book.concerns
            Concern.entries.forEach { c ->
                add(SRow.Pick(Choice("warn-${c.id}", c.label, if (key.isEmpty()) "Shows once a key is set." else "In the Warnings line of a title page when viewers say it happens. Kept for this profile.", ON_OFF, said(c in mine)) { v ->
                    book.concerns = if (v == "on") mine + c else mine - c
                }))
            }
        }
    }
}
