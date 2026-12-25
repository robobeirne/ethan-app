package app.aurora.phone

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.silo.Season
import app.aurora.silo.SubtitleResult
import app.aurora.silo.SubtitleSearch
import app.aurora.silo.Trickplay
import app.aurora.silo.TrickplaySheet
import app.aurora.silo.languageName
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.silo.lounge.SubtitleLanguages
import app.aurora.touch.Art
import app.aurora.touch.Avatar
import app.aurora.touch.Prefs
import app.aurora.touch.SUB_COLOURS
import app.aurora.touch.SUB_GROUNDS
import app.aurora.touch.SUB_HEIGHTS
import app.aurora.touch.SUB_SIZES
import app.aurora.touch.SwitchMark
import app.aurora.touch.design.G
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.ProgressLine
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.choice
import app.aurora.touch.design.flick
import app.aurora.touch.design.notch
import app.aurora.touch.failureText
import app.aurora.touch.subColour
import app.aurora.touch.subSizeWord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the player's sheets read and do beyond the player itself. The activity fills it in; a test may leave it empty. */
class PlayerDesk(
    /** What plays now. */
    val item: Item? = null,
    /** Louder voices, on or off. Null where the phone has no such effect. */
    val louder: Boolean? = null,
    val setLouder: (Boolean) -> Unit = {},
    /** How much later the subtitles show than their file says. Negative is earlier. */
    val delayMs: Int = 0,
    val setDelay: (Int) -> Unit = {},
    /** Minutes, -1 for the end of this title, null for off. */
    val sleep: Int? = null,
    val setSleep: (Int?) -> Unit = {},
    val seasons: suspend () -> List<Season> = { emptyList() },
    val episodes: suspend (Int) -> List<Item> = { emptyList() },
    val others: suspend () -> List<Item> = { emptyList() },
    val play: (Item) -> Unit = {},
    val canFind: Boolean = false,
    val find: suspend (String) -> SubtitleSearch = { SubtitleSearch() },
    val fetch: suspend (SubtitleResult) -> Unit = {},
    /** The other titles of a person on the server. */
    val titlesOf: suspend (String) -> List<Item> = { emptyList() },
    val image: (String?) -> String? = { it },
)

/** A list still on its way, arrived, or failed with its words. */
private sealed interface Got<out T> {
    data object Wait : Got<Nothing>
    class Done<T>(val value: T) : Got<T>
    class Failed(val why: String) : Got<Nothing>
}

/** Reads once per [k]; Try again reads anew. */
@Composable
private fun <T> Reading(k: Any?, read: suspend () -> T, show: @Composable (T) -> Unit) {
    var got by remember(k) { mutableStateOf<Got<T>>(Got.Wait) }
    var round by remember(k) { mutableStateOf(0) }
    LaunchedEffect(k, round) {
        got = Got.Wait
        got = try { Got.Done(read()) } catch (c: CancellationException) { throw c } catch (e: Throwable) { Got.Failed(failureText(e)) }
    }
    when (val g = got) {
        Got.Wait -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), color = G.accent, strokeWidth = 3.dp) }
        is Got.Failed -> Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T(g.why, Type.body, color = G.inkDim)
            PillButton("Try again", onClick = { round++ })
        }
        is Got.Done -> show(g.value)
    }
}

/** The series in the player: its seasons, and the chosen one's episodes from the one that plays. */
@Composable
internal fun EpisodesPanel(desk: PlayerDesk, onDone: () -> Unit) {
    val now = desk.item
    Column {
        Reading("seasons", desk.seasons) { seasons ->
            var at by remember { mutableStateOf(now?.seasonNumber ?: seasons.firstOrNull()?.number ?: 1) }
            if (seasons.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                seasons.forEach { s -> Pick(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }, s.number == at) { at = s.number } }
                Pick("More to watch", at == OTHERS) { at = OTHERS }
            } else Row(Modifier.padding(start = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pick(seasons.firstOrNull()?.title?.ifBlank { null } ?: "This series", at != OTHERS) { at = seasons.firstOrNull()?.number ?: 1 }
                Pick("More to watch", at == OTHERS) { at = OTHERS }
            }
            key(at) {
                if (at == OTHERS) OthersPanel(desk, onDone)
                else Reading(at, { desk.episodes(at) }) { list ->
                    val here = list.indexOfFirst { it.id == now?.id }
                    if (list.isEmpty()) T("No episodes on your server in this season.", Type.body, Modifier.padding(10.dp))
                    LazyColumn(state = rememberLazyListState(initialFirstVisibleItemIndex = here.coerceAtLeast(0)), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(list, key = { _, e -> e.id }) { i, e -> StillRow(e, desk, here = i == here, name = e.title, under = listOfNotNull(e.episodeLabel, (e.totalSeconds / 60).toInt().takeIf { it > 0 }?.let { "$it min" }).joinToString("  ·  ")) { if (i != here) desk.play(e); onDone() } }
                    }
                }
            }
        }
    }
}

private const val OTHERS = Int.MIN_VALUE

/** What else is on the go, so a change of mind needs no way back through the app. */
@Composable
internal fun OthersPanel(desk: PlayerDesk, onDone: () -> Unit) = Reading("others", desk.others) { list ->
    if (list.isEmpty()) T("Nothing else begun. Films and series you start show here.", Type.body, Modifier.padding(10.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(list, key = { _, e -> e.id }) { _, e ->
            StillRow(e, desk, false, name = if (e.isEpisode) e.seriesTitle ?: e.title else e.title, under = e.episodeLabel?.takeIf { e.isEpisode } ?: listOfNotNull(e.year?.toString(), if (e.isSeries) "Series" else "Film").joinToString("  ·  ")) { desk.play(e); onDone() }
        }
    }
}

/** A still, a name and a line. The one that plays is lit. */
@Composable
private fun StillRow(e: Item, desk: PlayerDesk, here: Boolean, name: String, under: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (here) Color(0x24FFFFFF) else Color.Transparent).clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = listOfNotNull("$under, $name", "playing now".takeIf { here }, "watched".takeIf { e.played }).joinToString(", "); role = Role.Button; selected = here; onClick { onClick(); true } }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Art(desk.image(e.stillUrl ?: e.backdropUrl ?: e.seriesBackdropUrl ?: e.posterUrl), name, Modifier.fillMaxSize())
            if (here) Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0xB3101012)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp), tint = G.ink) }
            e.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(6.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(under, Type.caption, color = if (here) G.accent else G.muted, maxLines = 1)
            T(name, Type.label, color = G.ink, maxLines = 2)
        }
        if (e.played) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = G.inkDim)
    }
}

@Composable
private fun Pick(text: String, on: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Tab) { haptic.notch(); onClick() }.semantics { selected = on; contentDescription = text }.padding(vertical = 5.dp)
            .clip(RoundedCornerShape(19.dp)).background(if (on) G.ink else Color(0x1FFFFFFF)).padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.label, color = if (on) Color.Black else G.ink, maxLines = 1) }
}

/** Off, the minutes, or the end of what plays. */
@Composable
internal fun SleepPanel(desk: PlayerDesk, onDone: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        T("The picture dims, then playback stops. Your place is saved.", Type.caption, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = G.muted)
        fun set(v: Int?) { desk.setSleep(v); onDone() }
        ChoiceRow("Off", desk.sleep == null, "Sleep timer") { set(null) }
        ChoiceRow(if (desk.item?.isEpisode == true) "At the end of this episode" else "At the end of this film", desk.sleep == -1, "Sleep timer") { set(-1) }
        SleepTimer.minutes.forEach { m -> ChoiceRow("$m minutes", desk.sleep == m, "Sleep timer") { set(m) } }
    }
}

/** Size, colour, ground and height, each a row of choices. The film shows every change at once. */
@Composable
internal fun LookPanel() {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
        Head("Size")
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            val at = SUB_SIZES.indexOf(Prefs.subSize).coerceAtLeast(0)
            StepButton("A", 15, "Smaller", at > 0) { Prefs.chooseSubSize(SUB_SIZES[at - 1]) }
            T(subSizeWord(Prefs.subSize), Type.title, color = G.ink)
            StepButton("A", 25, "Larger", at < SUB_SIZES.lastIndex) { Prefs.chooseSubSize(SUB_SIZES[at + 1]) }
        }
        Head("Colour")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SUB_COLOURS.forEach { (k, word) ->
                val on = Prefs.subColor == k
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { Prefs.chooseSubColor(k) }.semantics { contentDescription = "Colour: $word"; selected = on }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (on) 44.dp else 36.dp).clip(CircleShape).background(if (on) G.accent else Color(0x33FFFFFF)))
                    Box(Modifier.size(if (on) 36.dp else 34.dp).clip(CircleShape).background(subColour(k)), contentAlignment = Alignment.Center) { if (on) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = Color.Black) }
                }
            }
        }
        Head("Behind the letters")
        Choices(SUB_GROUNDS, Prefs.subGround, "Behind the letters") { Prefs.chooseSubGround(it) }
        Head("Height")
        Choices(SUB_HEIGHTS.map { (k, v) -> k to if (k == "middle") "Higher" else v }, Prefs.subHeight, "Height") { Prefs.chooseSubHeight(it) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Head(text: String) = T(text, Type.meta, Modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() }, color = G.muted)

@Composable
private fun Choices(options: List<Pair<String, String>>, now: String, group: String, onPick: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x1AFFFFFF)).padding(3.dp)) {
        options.forEach { (k, word) ->
            val on = k == now
            Box(
                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(if (on) G.ink else Color.Transparent).clickable(role = Role.RadioButton) { haptic.notch(); onPick(k) }
                    .semantics { contentDescription = "$group: $word"; selected = on },
                contentAlignment = Alignment.Center,
            ) { T(word, Type.label, color = if (on) Color.Black else G.ink, maxLines = 1) }
        }
    }
}

@Composable
private fun StepButton(text: String, size: Int, name: String, on: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.size(72.dp, 52.dp).clip(RoundedCornerShape(26.dp)).background(Color(0x1FFFFFFF)).clickable(enabled = on, role = Role.Button) { haptic.notch(); onClick() }.semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { T(text, Type.title.copy(fontSize = androidx.compose.ui.unit.TextUnit(size.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)), color = if (on) G.ink else G.muted) }
}

/** Earlier and later, in tenths and whole seconds. The film goes on, so the ear and the eye judge. */
@Composable
internal fun TimingPanel(desk: PlayerDesk) {
    val haptic = LocalHapticFeedback.current
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T(SubtitleDelay.text(desk.delayMs), Type.headline, color = G.ink)
        T("Words before the speech? Move them later. Words after the speech? Move them earlier.", Type.caption, color = G.inkDim)
        SubtitleDelay.steps.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { by ->
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color(0x1FFFFFFF)).clickable(role = Role.Button) { haptic.notch(); desk.setDelay(SubtitleDelay.step(desk.delayMs, by)) },
                        contentAlignment = Alignment.Center,
                    ) { T(SubtitleDelay.stepLabel(by), Type.label, color = G.ink, maxLines = 1) }
                }
            }
        }
        if (desk.delayMs != 0) PillButton("Back to original timing", onClick = { desk.setDelay(0) })
    }
}

/** A language, then what was found for it. A tap fetches it to the server and shows it. */
@Composable
internal fun FindPanel(desk: PlayerDesk, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var language by remember { mutableStateOf<String?>(null) }
    var all by remember { mutableStateOf(false) }
    var getting by remember { mutableStateOf<String?>(null) }
    var fault by remember { mutableStateOf<String?>(null) }
    val first = remember { SubtitleLanguages.first(java.util.Locale.getDefault().language.ifBlank { null }, desk.item?.originalLanguage) }
    val l = language
    if (l == null) Column(Modifier.verticalScroll(rememberScrollState())) {
        T("Which language?", Type.meta, Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp), color = G.muted)
        first.forEach { c -> LeadRow(languageName(c).ifBlank { c }, null) { language = c } }
        if (!all) LeadRow("More languages", null) { all = true }
        else SubtitleLanguages.rest(first) { languageName(it) }.forEach { c -> LeadRow(languageName(c).ifBlank { c }, null) { language = c } }
    } else Column {
        LeadRow("${languageName(l)}. Change language", null) { language = null; fault = null }
        fault?.let { T(it, Type.caption, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = G.alert) }
        Reading(l, { desk.find(l) }) { found ->
            if (found.results.isEmpty()) T(found.warnings.firstOrNull() ?: "Nothing found in this language. Try another one.", Type.body, Modifier.padding(10.dp))
            LazyColumn {
                itemsIndexed(found.results, key = { i, r -> r.provider + r.id + i }) { _, r ->
                    LeadRow(r.releaseName.ifBlank { languageName(l) }, if (getting == r.id) "On its way…" else listOfNotNull(r.provider.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }, "for the hard of hearing".takeIf { r.hearingImpaired }, r.downloads.takeIf { it > 0 }?.let { "fetched $it times" }).joinToString("  ·  "), arrow = false) {
                        if (getting != null) return@LeadRow
                        getting = r.id; fault = null
                        scope.launch {
                            try { desk.fetch(r); onDone() } catch (c: CancellationException) { throw c } catch (e: Throwable) { fault = failureText(e) }
                            getting = null
                        }
                    }
                }
            }
        }
    }
}

/** The people in this title. A tap lists what else of theirs is on the server. */
@Composable
internal fun CastPanel(faces: List<CastMember>, desk: PlayerDesk) {
    var who by remember { mutableStateOf<CastMember?>(null) }
    val w = who
    if (w == null) LazyColumn {
        itemsIndexed(faces) { _, f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = f.personId != null, role = Role.Button) { who = f }.semantics(mergeDescendants = true) {}.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Avatar(f.name, desk.image(f.photoUrl), 52)
                Column(Modifier.weight(1f)) {
                    T(f.name, Type.title, color = G.ink, maxLines = 1)
                    if (f.character.isNotBlank()) T(f.character, Type.meta, color = G.inkDim, maxLines = 1)
                }
                if (f.personId != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = G.muted)
            }
        }
    } else Column {
        LeadRow("Everyone in it", null) { who = null }
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(w.name, desk.image(w.photoUrl), 64)
            Column { T(w.name, Type.lead, color = G.ink, maxLines = 1); if (w.character.isNotBlank()) T("Here as ${w.character}", Type.meta, color = G.inkDim, maxLines = 2) }
        }
        Reading(w.personId, { desk.titlesOf(w.personId.orEmpty()).filter { it.id != desk.item?.id && it.id != desk.item?.seriesId } }) { list ->
            T(if (list.isEmpty()) "Nothing else of theirs is on your server." else "Also on your server", Type.meta, Modifier.padding(start = 10.dp, top = 6.dp, bottom = 4.dp), color = G.muted)
            LazyColumn { itemsIndexed(list, key = { _, t -> t.id }) { _, t ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Art(desk.image(t.posterUrl), t.title, Modifier.size(40.dp, 60.dp).clip(RoundedCornerShape(6.dp)))
                    Column { T(t.title, Type.label, color = G.ink, maxLines = 2); T(listOfNotNull(t.year?.toString(), if (t.isSeries) "Series" else "Film").joinToString("  ·  "), Type.caption, maxLines = 1) }
                }
            } }
        }
    }
}

/** A line that leads somewhere, with an optional second line. */
@Composable
internal fun LeadRow(text: String, under: String?, arrow: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            T(text, Type.label, color = G.ink, maxLines = 2)
            if (!under.isNullOrBlank()) T(under, Type.caption, color = G.muted, maxLines = 2)
        }
        if (arrow) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = G.muted)
    }
}

@Composable
internal fun SwitchRow(text: String, under: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).toggleable(on, role = Role.Switch) { haptic.flick(it); onChange(it) }.heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) { T(text, Type.label, color = G.ink, maxLines = 1); T(under, Type.caption, color = G.muted, maxLines = 2) }
        SwitchMark(on)
    }
}

/** How wide the small picture over the time bar is. */
internal val TRICK_W: Dp = 176.dp

/** One small picture, cut out of its sheet by moving the sheet behind a window. */
@Composable
internal fun TrickThumb(t: Trickplay, at: Triple<TrickplaySheet, Int, Int>, modifier: Modifier = Modifier, url: (String) -> String? = { it }) {
    val w = TRICK_W
    val h = w * (t.height.toFloat() / t.width.coerceAtLeast(1))
    Box(modifier.size(w, h).background(Color(0xFF17181C))) {
        Box(Modifier.size(w, h).wrapContentSize(Alignment.TopStart, unbounded = true)) {
            coil3.compose.AsyncImage(
                url(at.first.url), null, contentScale = ContentScale.FillBounds,
                modifier = Modifier.offset(x = -w * at.second, y = -h * at.third).requiredSize(w * t.columns, h * t.rows),
            )
        }
    }
}

/** How light or loud, as a tall bar at the side the finger is not on. */
@Composable
fun LevelBar(light: Boolean, level: Float, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xB3101012)).padding(horizontal = 12.dp, vertical = 14.dp).semantics { contentDescription = (if (light) "Brightness " else "Volume ") + "${(level * 100).toInt()} percent" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp, 120.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x40FFFFFF)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(level.coerceIn(0f, 1f)).background(G.ink))
        }
        Icon(if (light) Icons.Rounded.BrightnessMedium else Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(22.dp), tint = G.ink)
    }
}

/**
 * The locked screen: nothing answers a touch but the one button that unlocks, which shows for a
 * few seconds after a tap. For a child's hands, or a pocket.
 */
@Composable
fun LockLayer(onUnlock: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var shown by remember { mutableStateOf(true) }
    var taps by remember { mutableStateOf(0) }
    LaunchedEffect(taps) { shown = true; delay(3_000); shown = false }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { taps++ } }.semantics { contentDescription = "Locked"; onClick("Show the unlock button") { taps++; true } }) {
        val up by animateDpAsState(if (shown) 0.dp else 120.dp, label = "unlock")
        if (shown || up < 110.dp) Row(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 36.dp).offset(y = up).clip(RoundedCornerShape(28.dp)).background(G.ink)
                .clickable(role = Role.Button) { haptic.choice(); onUnlock() }.semantics { contentDescription = "Unlock the screen" }.padding(horizontal = 24.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.LockOpen, null, Modifier.size(22.dp), tint = Color.Black)
            T("Unlock", Type.title, color = Color.Black)
        }
    }
}
