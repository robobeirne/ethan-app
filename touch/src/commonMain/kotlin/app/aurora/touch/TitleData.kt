package app.aurora.touch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.aurora.silo.Item
import app.aurora.silo.KeyAnswer
import app.aurora.silo.StartedPlayback
import app.aurora.silo.titles.Barcode
import app.aurora.silo.titles.Concern
import app.aurora.silo.titles.CrowdRules
import app.aurora.silo.titles.DogDie
import app.aurora.silo.titles.TitleWarnings
import app.aurora.silo.titles.TopicVotes
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The settings of three things a title gains beyond what Silo says: the film barcode, content warnings from Does the
 * Dog Die with the viewer's own key, and skip marks from TheIntroDB. Kept on this device, for each profile its own,
 * but for the key: one serves everyone here.
 */
object DataPrefs {
    /** Read by what draws a setting, so a change shows at once. */
    private var tick by mutableIntStateOf(0)
    private fun mine(env: TouchEnv, name: String) = "prefs.${env.store.profile?.id ?: "none"}.$name"

    /** The film's colours as a strip behind the player's time bar and on the title page. */
    fun barcode(env: TouchEnv): Boolean { tick; return env.keep[mine(env, "barcode")] != "false" }
    fun chooseBarcode(env: TouchEnv, v: Boolean) { env.keep[mine(env, "barcode")] = v.toString(); tick++ }

    /** Skip marks from TheIntroDB where Silo has none. Off until the viewer asks for it: it tells the site what plays. */
    fun crowdMarks(env: TouchEnv): Boolean { tick; return env.keep[mine(env, "crowdMarks")] == "true" }
    fun chooseCrowdMarks(env: TouchEnv, v: Boolean) { env.keep[mine(env, "crowdMarks")] = v.toString(); tick++ }

    /** The viewer's own Does the Dog Die key. Empty: no question goes to the site. */
    fun dogKey(env: TouchEnv): String { tick; return env.keep["prefs.dogKey"].orEmpty() }
    fun chooseDogKey(env: TouchEnv, v: String) { env.keep["prefs.dogKey"] = v.trim().ifEmpty { null }; tick++ }

    /** What this profile wants to be warned about. */
    fun concerns(env: TouchEnv): Set<Concern> { tick; return Concern.chosen(env.keep[mine(env, "concerns")]) }
    fun chooseConcerns(env: TouchEnv, v: Set<Concern>) { env.keep[mine(env, "concerns")] = Concern.save(v); tick++ }

    /** Tests turn this on, to put their own stand-in for an outside service behind the demo library. */
    var asksInDemo = false
    /** True while answers are invented: the demo library asks nobody outside. */
    fun invented(env: TouchEnv): Boolean = env.demo && !asksInDemo

    /** The sheet for the key is open over Settings. */
    var keySheet by mutableStateOf(false)
    /** What the last test of the key said. */
    var keySaid by mutableStateOf("")
}

/**
 * A film's colours from first scene to last, as thin bands side by side. [at], 0 to 1, draws the playhead on it.
 * With [dim] the bands stand back, as the backdrop of a time bar.
 */
@Composable
fun BarcodeStrip(code: Barcode, modifier: Modifier = Modifier, at: Float? = null, dim: Float = 1f) {
    Canvas(modifier.clip(RoundedCornerShape(G.rSmall)).clearAndSetSemantics { contentDescription = "The film's colours, start to end" }) {
        val n = code.size
        val w = size.width / n
        // Each band runs a hair into the next, so no seam of the ground shows between two of them.
        for (i in 0 until n) drawRect(Color(0xFF000000.toInt() or code.bands[i]), Offset(i * w, 0f), Size(w + 1f, size.height), alpha = dim)
        if (at != null) {
            val x = (size.width * at.coerceIn(0f, 1f)).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawRect(Color.Black, Offset(x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height), alpha = 0.7f)
            drawRect(Color.White, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height))
        }
    }
}

/** The barcode this device holds for [item], looked up again when a new one has been made. Null with the setting off. */
@Composable
fun rememberBarcode(item: Item?, env: TouchEnv = LocalEnv.current): Barcode? {
    val data = env.titleData?.takeIf { it.makesBarcodes } ?: return null
    val made by data.barcodes.kept.collectAsState()
    val on = DataPrefs.barcode(env)
    val code by produceState<Barcode?>(null, item?.id, made, on, env.demo) { value = if (on && item != null && !item.isSeries) data.barcodeOf(item, DataPrefs.invented(env)) else null }
    return code
}

/** True when [item]'s page asks Does the Dog Die: a key is set, topics are ticked, and no child is watching. */
internal fun warningsAsked(env: TouchEnv, item: Item): Boolean =
    env.titleData != null && DataPrefs.dogKey(env).isNotEmpty() && DataPrefs.concerns(env).isNotEmpty() && !KidsMode.on && env.store.profile?.isChild != true && DogDie.keyOf(item) != null

/**
 * What a title page gains under its scores: the content warnings for the topics this profile ticked, and the film's
 * barcode once this device has made one. The warnings may give the plot away, so the line says only how many there
 * are until a tap opens it. A second tap shows the votes.
 */
@Composable
internal fun TitleDataLines(item: Item, modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val code = rememberBarcode(item)
    val asked = warningsAsked(env, item)
    if (code == null && !asked) return
    Column(modifier.widthIn(max = 560.dp)) {
        if (asked) WarningsLine(item)
        if (code != null) { if (asked) Gap(h = 12.dp); BarcodeStrip(code, Modifier.fillMaxWidth().height(12.dp)) }
    }
}

@Composable
private fun WarningsLine(item: Item) {
    val env = LocalEnv.current
    val data = env.titleData ?: return
    val key = DataPrefs.dogKey(env)
    val mine = DataPrefs.concerns(env)
    // First: whether the answer is in. Second: the answer, null for a title the site does not list.
    val answer by produceState<Pair<Boolean, TitleWarnings?>>(false to null, item.id, item.tmdbId, item.imdbId, key, mine, env.demo) { value = true to data.warningsOf(item, key, DataPrefs.invented(env)) }
    val about = answer.second?.about(mine).orEmpty()
    val warned = about.filter { it.happens }
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    var votes by remember { mutableStateOf(false) }
    val said = when {
        !answer.first -> "Warnings: asking…"
        answer.second == null -> "Warnings: not listed"
        about.isEmpty() -> "Warnings: no votes on your topics"
        open -> TitleWarnings.opened(warned)
        else -> TitleWarnings.folded(warned.size)
    }
    val folded = !open && warned.isNotEmpty()
    val tap = if (about.isEmpty()) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = if (folded) "Show them. They may give the plot away" else "Show the votes") { if (folded) open = true else votes = true }
    // The line stands on the page from the start, so nothing under it moves when the answer comes.
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).background(G.fill(0.08f)).then(tap).padding(horizontal = 12.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.flag, null, Modifier.size(16.dp), tint = if (about.isEmpty()) G.inkDim else G.ink)
            Gap(w = 8.dp)
            T(said, Type.meta, Modifier.weight(1f), color = if (about.isEmpty()) G.inkDim else G.ink, maxLines = 3)
            if (about.isNotEmpty()) { Gap(w = 12.dp); T(if (folded) "Show" else "Votes", Type.label, color = G.ink, maxLines = 1) }
        }
        // The site asks for these words wherever its answers show.
        if (answer.second != null) { T(TitleWarnings.CREDIT, Type.caption, maxLines = 1); Gap(h = 12.dp) }
    }
    if (votes && about.isNotEmpty()) VotesSheet(about, item.title) { votes = false }
}

/** The votes behind the warnings. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun VotesSheet(about: List<TopicVotes>, title: String, onClose: () -> Unit) {
    val browser = LocalUriHandler.current
    LowSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = G.gutter).padding(top = 32.dp, bottom = 24.dp)) {
            T("Warnings", Type.sheet, Modifier.semantics { heading() })
            T(title, Type.meta, maxLines = 2)
            val (yes, no) = about.partition { it.happens }
            if (yes.isNotEmpty()) { Gap(h = 16.dp); T("Viewers say it happens", Type.caption) }
            yes.forEach { VoteLine(it) }
            if (no.isNotEmpty()) { Gap(h = 16.dp); T("Viewers say it does not", Type.caption) }
            no.forEach { VoteLine(it) }
            Gap(h = 16.dp)
            T("Votes by viewers of doesthedogdie.com, for the topics ticked in Settings, Content warnings. A film may hold more than they have listed.", Type.caption)
            Gap(h = 16.dp)
            // The site's own words, and the way to it.
            WideButton(TitleWarnings.CREDIT) { runCatching { browser.openUri("https://www.doesthedogdie.com") }.onFailure { Notice.show("No browser opened.") } }
        }
    }
}

@Composable
private fun VoteLine(t: TopicVotes) = Row(Modifier.fillMaxWidth().padding(top = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
    T(t.short.replaceFirstChar { it.uppercase() }, Type.label, Modifier.weight(1f), color = G.ink, maxLines = 3)
    Gap(w = 12.dp)
    T(t.figures, Type.meta, maxLines = 1)
}

/** What a good key is told, with what is left of its month where the site says so. */
internal fun dogKeySaid(a: KeyAnswer): String = when (a) {
    is KeyAnswer.Good -> "The key works." + (a.left?.let { left -> " $left of ${a.perDay ?: "its"} requests are left this month." } ?: "")
    KeyAnswer.SpentToday -> "The key works, and has no requests left for now."
    KeyAnswer.Refused -> "Does the Dog Die does not know this key. Copy it once more."
    KeyAnswer.NoAnswer -> "Does the Dog Die gives no answer. Try again in a minute."
}

/** The key's sheet over Settings, while [DataPrefs.keySheet] says so. */
@Composable
internal fun WarningsKeyHost() { if (DataPrefs.keySheet) WarningsKeySheet { DataPrefs.keySheet = false } }

/** Where the viewer's own Does the Dog Die key goes in, and out again. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun WarningsKeySheet(onClose: () -> Unit) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    var typed by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf("") }
    fun save() {
        val k = typed.trim(); val site = env.titleData?.warnings
        if (asking || k.isEmpty() || site == null) return
        asking = true; trouble = ""
        scope.launch {
            val a = site.check(k)
            asking = false
            when (a) {
                KeyAnswer.Refused -> trouble = dogKeySaid(a)
                KeyAnswer.NoAnswer -> trouble = "Does the Dog Die gives no answer. The key is not saved. Try again in a minute."
                is KeyAnswer.Good, KeyAnswer.SpentToday -> { DataPrefs.chooseDogKey(env, k); DataPrefs.keySaid = ""; Notice.show("Content warnings are on."); onClose() }
            }
        }
    }
    LowSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = G.gutter).padding(top = 32.dp, bottom = 24.dp)) {
            T("Does the Dog Die key", Type.sheet, Modifier.semantics { heading() })
            Gap(h = 8.dp)
            T("Sign in at doesthedogdie.com and open your profile page. Your API key is there. An account is free. Paste the key here.", Type.body)
            Gap(h = 16.dp)
            SignField(typed, { typed = it.take(80) }, "Your key", Modifier, KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done), KeyboardActions(onDone = { save() }))
            val says = if (asking) "Asking Does the Dog Die…" else trouble
            if (says.isNotEmpty()) T(says, Type.label, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Gap(h = 16.dp)
            WideButton("Save", primary = true) { save() }
            Gap(h = 8.dp)
            WideButton("Open doesthedogdie.com") { runCatching { browser.openUri("https://www.doesthedogdie.com/profile") }.onFailure { Notice.show("No browser opened.") } }
            if (DataPrefs.dogKey(env).isNotEmpty()) {
                Gap(h = 8.dp)
                WideButton("Remove the key", danger = true) { DataPrefs.chooseDogKey(env, ""); DataPrefs.keySaid = ""; scope.launch { env.titleData?.warnings?.forget(); Notice.show("The key is gone, and so are its warnings."); onClose() } }
            }
        }
    }
}

internal const val DOG_KEY = "Does the Dog Die key"
internal const val CROWD_MARKS = "Skip markers from TheIntroDB"
internal const val FILM_BARCODE = "Film barcode"
private val ON_OFF = listOf("on" to "On", "off" to "Off")
private fun said(on: Boolean) = if (on) "on" else "off"

/** The rows these features add to the Settings page called [page]: Playback, Cards and title pages, and Content warnings, a page of their own. */
internal fun titleDataRows(page: String, env: TouchEnv, scope: CoroutineScope): List<SRow> = buildList {
    val data = env.titleData ?: return@buildList
    when (page) {
        "playback" -> add(SRow.Pick(CROWD_MARKS,
            "Sends the title's TMDB number, season, episode and length to theintrodb.org, to show Skip buttons where your server marks no intro or credits. TheIntroDB is a free list kept by its users. Nothing about you goes with the question, and the answer is kept on this device for a month. Your server's own marks always win.",
            ON_OFF, said(DataPrefs.crowdMarks(env))) { DataPrefs.chooseCrowdMarks(env, it == "on") })
        "title-pages" -> add(if (data.makesBarcodes) SRow.Pick(FILM_BARCODE,
            "A strip of the film's colours from first scene to last, behind the player's time bar and on its title page. This device makes it from the film's seek pictures the first time the film plays here, and keeps it.",
            ON_OFF, said(DataPrefs.barcode(env))) { DataPrefs.chooseBarcode(env, it == "on") }
            else SRow.Go(FILM_BARCODE, "Not on this device yet: its player has no seek pictures to make the strip of a film's colours from."))
        "warnings" -> {
            val key = DataPrefs.dogKey(env)
            add(SRow.Go(DOG_KEY, "With a key of your own, this device sends the IMDb number of each film or series whose page you open to doesthedogdie.com: its TMDB number where Silo has no IMDb number, its name where Silo has neither. " +
                "Its viewers vote on what happens in a film: a dog dies, flashing lights, needles. The key is free, on your profile page there, and good for 5,000 requests a month. Answers are kept for a week. The site does not learn who you are on Silo. One key serves everyone on this device.",
                if (key.isEmpty()) "Not set" else "Set") { DataPrefs.keySheet = true })
            if (key.isNotEmpty()) add(SRow.Go("Test the key", "Asks Does the Dog Die whether the key still works, and how many requests are left this month.", DataPrefs.keySaid) {
                DataPrefs.keySaid = "Asking…"
                scope.launch { val a = data.warnings.check(key); DataPrefs.keySaid = when (a) { is KeyAnswer.Good -> "Works"; KeyAnswer.SpentToday -> "Spent"; KeyAnswer.Refused -> "Refused"; KeyAnswer.NoAnswer -> "No answer" }; Notice.show(dogKeySaid(a)) }
            })
            add(SRow.Go("How it shows", "A title page says “Warnings: 2” and no more, since a warning can give the plot away. A tap opens the line, and a second tap shows the votes. Children's profiles and Kids mode ask nothing."))
            add(SRow.Head("Warn me about"))
            val mine = DataPrefs.concerns(env)
            Concern.entries.forEach { c -> add(SRow.Pick(c.label, "", ON_OFF, said(c in mine)) { v -> DataPrefs.chooseConcerns(env, if (v == "on") mine + c else mine - c) }) }
        }
    }
}

/**
 * The crowd's skip marks for what [st] plays, as the marks both touch players follow. Null when the setting is off,
 * Silo left no gap, or TheIntroDB knows nothing: then the marks stay as Silo gave them.
 */
suspend fun crowdMarksFor(env: TouchEnv, st: StartedPlayback): PlayMarks? {
    val data = env.titleData ?: return null
    if (!DataPrefs.crowdMarks(env)) return null
    val own = PlayMarks(st).segments
    val credits = st.playing.credits ?: st.watch.credits
    val seconds = st.plan.source?.durationSeconds ?: st.playing.durationSeconds ?: st.watch.totalSeconds
    val got = try { data.crowdMarks(env.catalog, st.watch, own, credits, seconds, DataPrefs.invented(env)) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (_: Exception) { emptyList() }
    val added = CrowdRules.added(own, credits, got)
    if (added.isEmpty()) return null
    // The playback log: where these marks are from.
    println("player: markers: $added from TheIntroDB, where Silo has none")
    return PlayMarks(st, got)
}
