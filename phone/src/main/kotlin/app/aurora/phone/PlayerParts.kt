package app.aurora.phone

import app.aurora.touch.design.LocalStill
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import app.aurora.touch.design.Motion
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.BoxScope
import app.aurora.touch.design.Icons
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.blur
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
    /** Louder voices, on or off. Null where the device has no such effect. */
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
    /** What plays now and the other sizes. Null for a title kept on this device. */
    val quality: QualityDesk? = null,
    /** Everything about a title, for its page inside the player. */
    val about: suspend (Item) -> Item = { it },
    val listed: (Item) -> Boolean = { it.userState?.inWatchlist == true },
    val list: suspend (Item, Boolean) -> Unit = { _, _ -> },
    /** Moments and Find a line. */
    val places: PlacesDesk? = null,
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
        Got.Wait -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(32.dp), color = G.accent, strokeWidth = 3.dp) }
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
            if (seasons.size > 1) androidx.compose.foundation.lazy.LazyRow(
                Modifier.padding(start = 8.dp, bottom = 8.dp), rememberLazyListState((seasons.indexOfFirst { it.number == at } - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(seasons.size) { i -> val s = seasons[i]; Pick(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }, s.number == at) { at = s.number } }
                item { Pick("More to watch", at == OTHERS) { at = OTHERS } }
            } else Row(Modifier.padding(start = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pick(seasons.firstOrNull()?.title?.ifBlank { null } ?: "This series", at != OTHERS) { at = seasons.firstOrNull()?.number ?: 1 }
                Pick("More to watch", at == OTHERS) { at = OTHERS }
            }
            key(at) {
                if (at == OTHERS) OthersPanel(desk, onDone)
                else Reading(at, { desk.episodes(at) }) { list ->
                    val here = list.indexOfFirst { it.id == now?.id }
                    if (list.isEmpty()) T("No episodes on your server in this season.", Type.body, Modifier.padding(8.dp))
                    val rows = rememberLazyListState(initialFirstVisibleItemIndex = here.coerceAtLeast(0))
                    LazyColumn(Modifier.footFades(rows), state = rows, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(list, key = { _, e -> e.id }) { i, e -> StillRow(e, desk, here = i == here, veiled = app.aurora.touch.Roaming.hideEpisodeImages && i != here && !e.played && e.progress == null, name = e.title, under = listOfNotNull(e.episodeLabel, (e.totalSeconds / 60).toInt().takeIf { it > 0 }?.let { "$it min" }).joinToString("  ·  ")) { if (i != here) desk.play(e); onDone() } }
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
    if (list.isEmpty()) T("Nothing else begun. Films and series you start show here.", Type.body, Modifier.padding(8.dp))
    val rows = rememberLazyListState()
    LazyColumn(Modifier.footFades(rows), state = rows, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(list, key = { _, e -> e.id }) { _, e ->
            StillRow(e, desk, false, name = if (e.isEpisode) e.seriesTitle ?: e.title else e.title, under = e.episodeLabel?.takeIf { e.isEpisode } ?: listOfNotNull(e.year?.toString(), if (e.isSeries) "Series" else "Film").joinToString("  ·  ")) { desk.play(e); onDone() }
        }
    }
}

/** A still, a name and a line. The one that plays is lit. */
@Composable
private fun StillRow(e: Item, desk: PlayerDesk, here: Boolean, name: String, under: String, veiled: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).background(if (here) Color(0x24FFFFFF) else Color.Transparent).clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = listOfNotNull("$under, $name", "playing now".takeIf { here }, "watched".takeIf { e.played }).joinToString(", "); role = Role.Button; selected = here; onClick { onClick(); true } }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
            Art(desk.image(e.stillUrl ?: e.backdropUrl ?: e.seriesBackdropUrl ?: e.posterUrl), name, if (veiled) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize())
            // Bars that move say that it plays; the triangle says "tap to play" everywhere else.
            if (here) Box(Modifier.size(32.dp).clip(CircleShape).background(Color(0xB3101012)), contentAlignment = Alignment.Center) { Bars() }
            e.progress?.let { ProgressLine(it, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            T(if (here) "Playing now  ·  $under" else under, Type.caption, color = if (here) G.accent else G.muted, maxLines = 1)
            T(name, Type.label, color = G.ink, maxLines = 2)
        }
        if (e.played) Icon(Icons.check, null, Modifier.size(20.dp), tint = G.inkDim)
    }
}

/** Three bars that rise and fall. With less movement asked for they stand at three heights. */
@Composable
private fun Bars() {
    val still = LocalStill.current
    var at by remember { mutableStateOf(0f) }
    if (!still) LaunchedEffect(Unit) { val from = androidx.compose.runtime.withFrameMillis { it }; while (true) { delay(60); androidx.compose.runtime.withFrameMillis { at = (it - from) / 1000f } } }
    androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
        val w = 3.5.dp.toPx(); val gap = (size.width - w * 3) / 2
        for (i in 0..2) {
            val k = if (still) listOf(0.55f, 1f, 0.75f)[i] else 0.35f + 0.65f * ((kotlin.math.sin(at * (5.2f + i * 1.3f) + i * 2.1f) + 1f) / 2f)
            drawRoundRect(Color.White, androidx.compose.ui.geometry.Offset(i * (w + gap), size.height * (1f - k)), androidx.compose.ui.geometry.Size(w, size.height * k), androidx.compose.ui.geometry.CornerRadius(w / 2))
        }
    }
}

@Composable
private fun Pick(text: String, on: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Tab) { haptic.notch(); onClick() }.semantics { selected = on; contentDescription = text }.padding(vertical = 4.dp)
            .clip(CircleShape).background(if (on) Color(0x33FFFFFF) else Color(0x1FFFFFFF)).border(1.5.dp, if (on) G.ink else Color.Transparent, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.label, color = G.ink, maxLines = 1) }
}

/** Off, the minutes, or the end of what plays. */
@Composable
internal fun SleepPanel(desk: PlayerDesk, wide: Boolean = false, onDone: () -> Unit) {
    fun set(v: Int?) { desk.setSleep(v); onDone() }
    val rows = listOf<Pair<Int?, String>>(null to "Off", -1 to if (desk.item?.isEpisode == true) "At the end of this episode" else "At the end of this film") + SleepTimer.minutes.map { it to "$it minutes" }
    Column(Modifier.rolls()) {
        T("The picture dims, then playback stops. Your place is saved.", Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = G.muted)
        // Low and wide, all of it stands in view in two columns.
        TwoUp(wide, rows.chunked(if (wide) (rows.size + 1) / 2 else rows.size)) { part -> part.forEach { (v, word) -> ChoiceRow(word, desk.sleep == v, "Sleep timer") { set(v) } } }
    }
}

/** The parts of a panel under each other, or side by side when it is [wide]. */
@Composable
private fun <P> TwoUp(wide: Boolean, parts: List<P>, part: @Composable (P) -> Unit) {
    if (wide) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) { parts.forEach { p -> Column(Modifier.weight(1f)) { part(p) } } }
    else Column { parts.forEach { part(it) } }
}

/** Size, colour, ground and height, each a row of choices. The film shows every change at once. */
@Composable
internal fun LookPanel(wide: Boolean = false) {
    Column(Modifier.rolls()) { TwoUp(wide, listOf(0, 1)) { half ->
        if (half == 0) {
        Head("Size", first = true)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            val at = SUB_SIZES.indexOf(Prefs.subSize).coerceAtLeast(0)
            StepButton("A", 15, "Smaller", at > 0) { Prefs.chooseSubSize(SUB_SIZES[at - 1]) }
            T(subSizeWord(Prefs.subSize), Type.title, color = G.ink)
            StepButton("A", 25, "Larger", at < SUB_SIZES.lastIndex) { Prefs.chooseSubSize(SUB_SIZES[at + 1]) }
        }
        Head("Colour")
        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SUB_COLOURS.forEach { (k, word) ->
                val on = Prefs.subColor == k
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { Prefs.chooseSubColor(k) }.semantics { contentDescription = "Colour: $word"; selected = on }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(if (on) 44.dp else 36.dp).clip(CircleShape).background(if (on) G.accent else Color(0x33FFFFFF)))
                    Box(Modifier.size(if (on) 36.dp else 34.dp).clip(CircleShape).background(subColour(k)), contentAlignment = Alignment.Center) { if (on) Icon(Icons.check, null, Modifier.size(20.dp), tint = Color.Black) }
                }
            }
        }
        } else {
        Head("Behind the letters", first = wide)
        Choices(SUB_GROUNDS, Prefs.subGround, "Behind the letters") { Prefs.chooseSubGround(it) }
        Head("Height")
        Choices(SUB_HEIGHTS, Prefs.subHeight, "Height") { Prefs.chooseSubHeight(it) }
        Spacer(Modifier.height(12.dp))
        }
    } }
}

@Composable
private fun Choices(options: List<Pair<String, String>>, now: String, group: String, onPick: (String) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).background(Color(0x1AFFFFFF)).padding(4.dp)) {
        options.forEach { (k, word) ->
            val on = k == now
            Box(
                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(G.rCard)).background(if (on) G.ink else Color.Transparent).clickable(role = Role.RadioButton) { haptic.notch(); onPick(k) }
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
        Modifier.size(72.dp, 52.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(enabled = on, role = Role.Button) { haptic.notch(); onClick() }.semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { T(text, Type.title.copy(fontSize = androidx.compose.ui.unit.TextUnit(size.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)), color = if (on) G.ink else G.muted) }
}

/** Earlier and later, in tenths and whole seconds. The film goes on, so the ear and the eye judge. */
@Composable
internal fun TimingPanel(desk: PlayerDesk) {
    val haptic = LocalHapticFeedback.current
    Column(Modifier.rolls().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T(SubtitleDelay.text(desk.delayMs), Type.headline, color = G.ink)
        T("Words before the speech? Move them later. Words after the speech? Move them earlier.", Type.caption, color = G.inkDim)
        SubtitleDelay.steps.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { by ->
                    Box(
                        Modifier.weight(1f).height(52.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(role = Role.Button) { haptic.notch(); desk.setDelay(SubtitleDelay.step(desk.delayMs, by)) },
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
    if (l == null) Column(Modifier.rolls()) {
        T("Which language?", Type.meta, Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp), color = G.muted)
        first.forEach { c -> LeadRow(languageName(c).ifBlank { c }, null) { language = c } }
        if (!all) LeadRow("More languages", null) { all = true }
        else SubtitleLanguages.rest(first) { languageName(it) }.forEach { c -> LeadRow(languageName(c).ifBlank { c }, null) { language = c } }
    } else Column {
        LeadRow("${languageName(l)}. Change language", null) { language = null; fault = null }
        fault?.let { T(it, Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = G.alert) }
        Reading(l, { desk.find(l) }) { found ->
            if (found.results.isEmpty()) T(found.warnings.firstOrNull() ?: "Nothing found in this language. Try another one.", Type.body, Modifier.padding(8.dp))
            LazyColumn {
                itemsIndexed(found.results, key = { i, r -> r.provider + r.id + i }) { _, r ->
                    LeadRow(r.releaseName.ifBlank { languageName(l) }, if (getting == r.id) "On its way…" else listOfNotNull(r.provider.takeIf { it.isNotBlank() }?.let { if (it == "opensubtitles") "OpenSubtitles" else it }?.replaceFirstChar { it.uppercase() }, "for the hard of hearing".takeIf { r.hearingImpaired }, r.downloads.takeIf { it > 0 }?.let { "fetched $it times" }).joinToString("  ·  "), arrow = false) {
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

/** The people in this title. A tap lists what else of theirs is on the server; a title there opens a short page of its own. */
@Composable
internal fun CastPanel(faces: List<CastMember>, desk: PlayerDesk, onDone: () -> Unit) {
    var who by remember { mutableStateOf<CastMember?>(null) }
    var what by remember { mutableStateOf<Item?>(null) }
    val w = who
    val t = what
    if (t != null && w != null) AboutTitle(t, w.name, desk, onBack = { what = null }, onDone = onDone)
    else if (w == null) LazyColumn {
        itemsIndexed(faces) { _, f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).clickable(enabled = f.personId != null, role = Role.Button) { who = f }.semantics(mergeDescendants = true) {}.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Avatar(f.name, desk.image(f.photoUrl), 52)
                Column(Modifier.weight(1f)) {
                    T(f.name, Type.title, color = G.ink, maxLines = 1)
                    if (f.character.isNotBlank()) T(f.character, Type.meta, color = G.inkDim, maxLines = 1)
                    app.aurora.touch.title.SeenNote(f, desk.item, desk.titlesOf)
                }
                if (f.personId != null) Icon(Icons.chevronRight, null, Modifier.size(22.dp), tint = G.muted)
            }
        }
    } else Column {
        LeadRow("Everyone in it", null, back = true) { who = null }
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Avatar(w.name, desk.image(w.photoUrl), 64)
            Column { T(w.name, Type.lead, color = G.ink, maxLines = 1); if (w.character.isNotBlank()) T("Here as ${w.character}", Type.meta, color = G.inkDim, maxLines = 2) }
        }
        Reading(w.personId, { desk.titlesOf(w.personId.orEmpty()).filter { it.id != desk.item?.id && it.id != desk.item?.seriesId } }) { list ->
            Column {
                T(if (list.isEmpty()) "Nothing else of theirs is on your server." else "Also on your server", Type.meta, Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp), color = G.muted)
                LazyColumn { itemsIndexed(list, key = { _, i -> i.id }) { _, i ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button) { what = i }.padding(horizontal = 8.dp, vertical = 8.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Art(desk.image(i.posterUrl), i.title, Modifier.size(40.dp, 60.dp).clip(RoundedCornerShape(G.rSmall)))
                        Column(Modifier.weight(1f)) { T(i.title, Type.label, color = G.ink, maxLines = 2); T(kindLine(i), Type.caption, maxLines = 1) }
                        Icon(Icons.chevronRight, null, Modifier.size(22.dp), tint = G.muted)
                    }
                } }
            }
        }
    }
}

private fun kindLine(i: Item) = listOfNotNull(i.year?.toString(), if (i.isSeries) "Series" else "Film").joinToString("  ·  ")

/** A title met in the player: what it is, and Play. The film that runs goes on until then. */
@Composable
private fun AboutTitle(first: Item, from: String, desk: PlayerDesk, onBack: () -> Unit, onDone: () -> Unit) = Column(Modifier.rolls()) {
    // The words in the list are on screen at once; the plot and the length follow.
    var i by remember(first.id) { mutableStateOf(first) }
    var listed by remember(first.id) { mutableStateOf(desk.listed(first)) }
    var fault by remember(first.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(first.id) { try { i = desk.about(first); listed = desk.listed(i) } catch (c: CancellationException) { throw c } catch (_: Throwable) { } }
    LeadRow(from, null, back = true, onClick = onBack)
    Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Art(desk.image(i.posterUrl), i.title, Modifier.size(96.dp, 144.dp).clip(RoundedCornerShape(G.rCard)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T(i.title, Type.lead, color = G.ink, maxLines = 2)
            app.aurora.touch.design.FactsLine(i)
            if (i.genres.isNotEmpty()) T(i.genres.take(3).joinToString(", "), Type.caption, color = G.inkDim, maxLines = 1)
        }
    }
    fault?.let { T(it, Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = G.alert) }
    Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PillButton("Play", Icons.play, primary = true, label = "Play ${i.title}", onClick = { desk.play(i); onDone() })
        PillButton("My List", if (listed) Icons.check else Icons.plus, label = if (listed) "Remove from My List" else "Add to My List", onClick = {
            val to = !listed
            listed = to; fault = null
            scope.launch { try { desk.list(i, to) } catch (c: CancellationException) { throw c } catch (e: Throwable) { listed = !to; fault = failureText(e) } }
        })
    }
    i.overview?.takeIf { it.isNotBlank() }?.let { T(it, Type.body, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), maxLines = 4) }
}

/** A line that leads somewhere, with an optional second line. */
@Composable
internal fun LeadRow(text: String, under: String?, arrow: Boolean = true, back: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (back) Icon(Icons.back, null, Modifier.size(22.dp), tint = G.ink)
        Column(Modifier.weight(1f)) {
            T(text, Type.label, color = G.ink, maxLines = 2)
            if (!under.isNullOrBlank()) T(under, Type.caption, color = G.muted, maxLines = 2)
        }
        if (arrow && !back) Icon(Icons.chevronRight, null, Modifier.size(22.dp), tint = G.muted)
    }
}

@Composable
internal fun SwitchRow(text: String, under: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(G.rCard)).toggleable(on, role = Role.Switch) { haptic.flick(it); onChange(it) }.heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp),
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
internal fun BoxScope.LevelSide(level: Pair<Boolean, Float>?, modifier: Modifier) {
    val still = LocalStill.current
    // The side it stands at and how full it is stay as they were while it leaves.
    var last by remember { mutableStateOf(level) }
    if (level != null && last != level) last = level
    listOf(true, false).forEach { left ->
        val away = if (left) 1 else -1
        androidx.compose.animation.AnimatedVisibility(
            level?.first == left, modifier.align(if (left) Alignment.CenterEnd else Alignment.CenterStart),
            enter = fadeIn(tween(120)) + if (still) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.slideInHorizontally(tween(220)) { it / 5 * away },
            exit = fadeOut(tween(600)) + if (still) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.slideOutHorizontally(tween(600)) { it / 5 * away },
        ) { last?.let { (side, v) -> if (side == left) LevelBar(left, v, Modifier) } }
    }
}

@Composable
fun LevelBar(light: Boolean, level: Float, modifier: Modifier) {
    Column(
        modifier.filmGlass(RoundedCornerShape(G.rPanel)).padding(horizontal = 12.dp, vertical = 16.dp).semantics { contentDescription = (if (light) "Brightness " else "Volume ") + "${(level * 100).toInt()} percent" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp, 120.dp).clip(RoundedCornerShape(G.rSmall)).background(Color(0x40FFFFFF)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(level.coerceIn(0f, 1f)).background(G.ink))
        }
        Icon(if (light) Icons.sun else Icons.sound, null, Modifier.size(22.dp), tint = G.ink)
    }
}

/**
 * The locked screen: nothing answers a touch but the one button that unlocks, which shows for a
 * few seconds after a tap. It wants to be held while a ring runs round it, so a child's hand or a
 * pocket does not open it by chance. A screen reader opens it with its plain double tap.
 */
@Composable
fun LockLayer(onUnlock: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var shown by remember { mutableStateOf(true) }
    var taps by remember { mutableStateOf(0) }
    var held by remember { mutableStateOf(false) }
    val full = remember { androidx.compose.animation.core.Animatable(0f) }
    val open by androidx.compose.runtime.rememberUpdatedState(onUnlock)
    LaunchedEffect(taps, held) { shown = true; if (!held) { delay(3_000); shown = false } }
    LaunchedEffect(held) {
        if (held) { full.animateTo(1f, tween(((1f - full.value) * HOLD_MS).toInt(), easing = androidx.compose.animation.core.LinearEasing)); haptic.choice(); open() }
        else full.animateTo(0f, tween(Motion.QUICK))
    }
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { taps++ } }.semantics { contentDescription = "Locked"; onClick("Show the unlock button") { taps++; true } }) {
        val up by animateDpAsState(if (shown) 0.dp else 120.dp, label = "unlock")
        if (shown || up < 110.dp) Row(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 32.dp).offset(y = up).clip(CircleShape).background(G.ink)
                .pointerInput(Unit) { detectTapGestures(onPress = { held = true; taps++; tryAwaitRelease(); held = false }) }
                .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "Unlock the screen"; onClick("Unlock") { haptic.choice(); open(); true } }.padding(start = 12.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(44.dp).drawBehind {
                val line = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round); val at = androidx.compose.ui.geometry.Offset(2.dp.toPx(), 2.dp.toPx())
                val round = androidx.compose.ui.geometry.Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx())
                drawArc(Color(0x29000000), 0f, 360f, false, at, round, style = line)
                if (full.value > 0f) drawArc(Color.Black, -90f, 360f * full.value, false, at, round, style = line)
            }, contentAlignment = Alignment.Center) { Icon(if (full.value < 1f) Icons.lock else Icons.unlock, null, Modifier.size(20.dp), tint = Color.Black) }
            T("Hold to unlock", Type.title, color = Color.Black, maxLines = 1)
        }
    }
}

/** How long the button of the locked screen is held. */
internal const val HOLD_MS = 900
