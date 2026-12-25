package app.aurora.tv.ui.player

import app.aurora.tv.ui.components.CardRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import app.aurora.tv.ui.components.Art
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.silo.CastMember
import app.aurora.silo.Item
import app.aurora.silo.StartedPlayback
import app.aurora.silo.SubtitleStyle
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.lounge.PictureFit
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SpeedBook
import app.aurora.silo.lounge.TrackFocus
import app.aurora.silo.lounge.TrackNames
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.TitleCard
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.screens.COLOURS
import app.aurora.tv.ui.screens.SIZES
import app.aurora.tv.ui.screens.label
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * The player's sheets. Each one stands on the foot of the screen and leaves the film in view above it,
 * playing, so a change of size, colour, speed or picture is seen and heard as it is made.
 */

/** How far a row's white stands out past its words. A sheet of rows moves out by as much, so the words keep the margin. */
internal val ROW_BLEED = 12.dp

/** The share of the screen a sheet covers. Subtitles are drawn clear of it. */
internal const val SHEET_SHARE = 0.66f

/** From a quarter down the screen to its foot. */
private val SHEET_SHADE = 390.dp
/** Dark soon enough for the headings of a sheet and still without an edge: it starts at nothing, and so does its slope. */
private fun sheetShade(c: Color, steps: Int = 24): Brush = Brush.verticalGradient(*Array(steps + 1) { i ->
    val t = i / steps.toFloat()
    val x = (1f - t).let { 1f - it * it * it * it }
    t to c.copy(alpha = 0.97f * x * x * (3 - 2 * x))
})

@Composable
internal fun PlayerSheet(height: Dp? = null, bleed: Dp = 0.dp, lift: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // One fall of the light from the middle of the film to its foot, with no line anywhere in it.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(SHEET_SHADE).background(sheetShade(G.ground)))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (height != null) Modifier.height(height) else Modifier)
            .padding(start = G.contentX - bleed, end = G.safeX - bleed, bottom = G.safeBottom + lift), content = content)
    }
}

/** A list which goes on past its foot melts there, so no row is ever cut through its letters. */
internal fun Modifier.meltsAtFoot(state: LazyListState): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    if (state.canScrollForward) { val h = 28.dp.toPx(); drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height), blendMode = BlendMode.DstIn) }
}

/**
 * The one row of the player's sheets: bare at rest and white in focus, its words on the left and what it stands at on
 * the right. A tick for the one in use, a value for a row which opens a short list, an arrow for one which leads on.
 */
@Composable
internal fun SheetRow(
    label: String, detail: String = "", chosen: Boolean = false, value: String? = null, opens: Boolean = false, icon: ImageVector? = null,
    /** Its choices stand beside it: it stays marked while the focus is among them. */
    open: Boolean = false,
    fr: FocusRequester? = null, spoken: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Focusable(onClick, modifier.fillMaxWidth(), RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, label = spoken) { f ->
        // The first line of every row stands at one height, and a row of two lines is one step and a half: columns side by side keep one set of lines.
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else if (open) G.fill(0.16f) else Color.Transparent).heightIn(min = if (detail.isEmpty()) ROW_H else ROW_TWO).padding(horizontal = ROW_BLEED)) {
            Column(Modifier.weight(1f)) {
                Box(Modifier.heightIn(min = ROW_H).padding(vertical = 4.dp), contentAlignment = Alignment.CenterStart) { T(label, Type.label, color = if (f) G.onFocus else G.ink, maxLines = if (detail.isEmpty()) 2 else 1) }
                if (detail.isNotEmpty()) T(detail, Type.caption, Modifier.offset(y = (-8).dp), color = if (f) G.onFocusDim else G.inkDim, maxLines = 1)
            }
            Row(Modifier.height(ROW_H), verticalAlignment = Alignment.CenterVertically) {
                val ink = if (f) G.onFocus else G.ink
                if (value != null) { Gap(w = 16.dp); T(value, Type.label, color = if (f) G.onFocusDim else G.inkDim, maxLines = 1) }
                if (chosen) { Gap(w = 12.dp); Icon(Icons.check, 18.dp, ink) }
                if (icon != null) { Gap(w = 12.dp); Icon(icon, 16.dp, if (f) G.onFocusDim else G.inkDim) }
                if (opens) { Gap(w = 8.dp); Icon(Icons.chevronRight, 14.dp, if (f) G.onFocusDim else G.muted) }
            }
        }
    }
}
/** One step of a sheet is a row and its gap of 2, 42 in all. Two lines take 63. */
private val ROW_H = 40.dp
private val ROW_TWO = 61.dp

@Composable
private fun SheetHead(text: String) { T(text, Type.title, Modifier.padding(start = ROW_BLEED), maxLines = 1); Gap(h = 8.dp) }

/**
 * Subtitles, sound, and how subtitles look, side by side under the film. The arrows only ever move. OK picks, and a
 * pick shows on the film at once and leaves the sheet where it is. Size, colour and what stands behind the words open
 * as a short list in their own column: [list] says which. Back closes that list, and then the sheet.
 */
@Composable
internal fun AudioSubtitlePanel(
    started: StartedPlayback?, current: SubtitleTrack?, demoSubs: Boolean = false, online: Boolean = false, audioPick: Int? = null, onFind: () -> Unit = {},
    demoAudio: List<app.aurora.silo.AudioTrack> = emptyList(),
    onTiming: (() -> Unit)? = null,
    /** The subtitle language picked last here, and the one the profile asks for: the row to stand on when none is on. */
    lastLanguage: String? = null, myLanguage: String? = null,
    style: SubtitleStyle = SubtitleStyle(), onStyle: (SubtitleStyle) -> Unit = {},
    list: String? = null, onList: (String?) -> Unit = {}, onLook: (Boolean) -> Unit = {},
    onAudio: (Int) -> Unit, onSubtitle: (SubtitleTrack?) -> Unit,
) {
    val fr = remember { FocusRequester() }
    // The tracks of the file which plays. Silo sometimes plays another version than the one asked for, and the
    // list of the asked one then had no row at the plan's index: no row took the focus and no key did anything.
    val audio = started?.playing?.audioTracks ?: demoAudio
    val activeAudio = TrackFocus.active(audioPick ?: started?.plan?.selectedTracks?.audio?.index ?: started?.playing?.effectiveAudioTrackIndex, audio.indexOfFirst { it.default }, audio.size)
    val subs = started?.plan?.subtitle?.inventory.orEmpty().ifEmpty {
        if (demoSubs) listOf(SubtitleTrack("demo-en", 1, "srt", "en", "English"), SubtitleTrack("demo-fr", 2, "srt", "fr", "French"), SubtitleTrack("demo-sdh", 3, "srt", "en", "English SDH", hearingImpaired = true)) else emptyList()
    }
    // The track in use stands right under Off, or with none on, the language used last: either way it is one press to change.
    // The order holds while the sheet is open, so no row moves away from under the focus.
    val lead = remember(subs) { subs.firstOrNull { it.trackId == current?.trackId } ?: likelySubtitle(subs, lastLanguage, myLanguage) }
    val rows = remember(subs, lead) { (listOfNotNull(lead) + subs.filter { it.trackId != lead?.trackId }).let { l -> l.zip(plainNames(l)) } }
    // Each column is entered on the row in use, and again on the row it was left from.
    val heard = remember { FocusRequester() }
    val audioList = rememberLazyListState((activeAudio - 3).coerceAtLeast(0))
    val subList = rememberLazyListState()
    // Fetching something new from the net is a grown-up's business.
    val child = app.aurora.tv.LocalGraph.current.kids
    // Three equal columns. The words of each stand on one line with its heading.
    PlayerSheet(SHEET_H, bleed = ROW_BLEED) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().focusRestorer(fr).focusGroup()) {
                SheetHead("Subtitles")
                val of = rows.size + 1
                SheetRow("Off", chosen = current == null, fr = if (lead == null) fr else null, spoken = spokenChoice("Off", current == null, 0, of)) { onSubtitle(null) }
                LazyColumn(Modifier.weight(1f, fill = false).meltsAtFoot(subList), state = subList, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(top = 2.dp)) {
                    items(rows.size) { i ->
                        val (s, name) = rows[i]
                        val on = current?.trackId == s.trackId
                        val plainly = subtitlePlainly(s)
                        SheetRow(name, plainly, on, fr = if (i == 0) fr else null, spoken = spokenChoice(listOf(name, plainly).filter { it.isNotEmpty() }.joinToString(", "), on, i + 1, of)) { onSubtitle(s) }
                    }
                }
                // Always in sight under the list, however many languages stand above it.
                if (child) Unit
                else if (online || demoSubs) { Gap(h = 2.dp); SheetRow("Find subtitles online", icon = Icons.search, onClick = onFind) }
                // Why there is nothing more to find: the server, not the TV, fetches subtitles (0.47).
                else if (!child) T(MORE_SUBS_OFF, Type.caption, Modifier.padding(top = 8.dp, start = ROW_BLEED, end = ROW_BLEED), color = G.inkDim, maxLines = 3)
            }
            Column(Modifier.weight(1f).focusRestorer(heard).focusGroup()) {
                SheetHead("Sound")
                if (audio.isEmpty()) T("Original", Type.meta, Modifier.padding(start = ROW_BLEED))
                LazyColumn(Modifier.meltsAtFoot(audioList), state = audioList, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(audio.size) { i ->
                        val a = audio[i]
                        val described = listOfNotNull(a.title).any { t -> AUDIO_DESCRIPTION.containsMatchIn(t) }
                        val original = started?.watch?.originalLanguage?.let { o -> a.language?.let { l -> sameLang(o, l) } } == true
                        val label = listOfNotNull(langName(a.language).takeIf { described } ?: TrackNames.plainTitle(a.title) ?: langName(a.language), "Original".takeIf { original && !described }, "Audio description".takeIf { described }).joinToString(" · ").ifBlank { "Track ${i + 1}" }
                        val plainly = audioPlainly(a)
                        SheetRow(label, plainly, i == activeAudio, fr = if (i == activeAudio) heard else null, spoken = spokenChoice(listOf(label, plainly).filter { it.isNotEmpty() }.joinToString(", "), i == activeAudio, i, audio.size)) { if (i != activeAudio) onAudio(i) }
                    }
                }
            }
            // While this column has the focus the film shows a line in this look, so each pick is seen where it counts.
            val looks = remember { Look.entries.associateWith { FocusRequester() } }
            val here = remember { FocusRequester() }
            val open = Look.entries.firstOrNull { it.name == list }
            Column(Modifier.weight(1f).onFocusChanged { onLook(it.hasFocus) }.focusRestorer(if (open == null) looks.getValue(Look.Size) else here).focusGroup()) {
                /** The list which was open last: its row takes the focus back. */
                var from by remember { mutableStateOf<Look?>(null) }
                SheetHead(open?.label ?: "How subtitles look")
                if (open == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Look.entries.forEach { l ->
                            val now = l.options.label(l.of(style))
                            SheetRow(l.label, value = now, opens = true, fr = looks.getValue(l), spoken = "${l.label}, $now") { from = l; onList(l.name) }
                        }
                        if (onTiming != null) SheetRow("Too early or too late?", opens = true, onClick = onTiming)
                    }
                    LaunchedEffect(Unit) { from?.let { looks.getValue(it).focusSoon() }; from = null }
                } else {
                    val at = open.options.indexOfFirst { it.first.equals(open.of(style), true) }.coerceAtLeast(0)
                    val state = rememberLazyListState((at - 3).coerceAtLeast(0))
                    LazyColumn(Modifier.meltsAtFoot(state), state = state, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(open.options.size) { i ->
                            val (key, name) = open.options[i]
                            SheetRow(name, chosen = i == at, fr = if (i == at) here else null, spoken = spokenChoice(name, i == at, i, open.options.size)) { onStyle(open.to(style, key)) }
                        }
                    }
                    LaunchedEffect(open) { here.focusSoon() }
                }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
    DisposableEffect(Unit) { onDispose { onLook(false) } }
}

/** What of a subtitle's look is changed over the film. The rest waits in Settings. */
private enum class Look(val label: String, val options: List<Pair<String, String>>, val of: (SubtitleStyle) -> String, val to: (SubtitleStyle, String) -> SubtitleStyle) {
    Size("Size", SIZES, { it.fontSize }, { s, v -> s.copy(fontSize = v) }),
    Colour("Colour", COLOURS, { it.fontColor }, { s, v -> s.copy(fontColor = v) }),
    Behind("Behind the words", listOf("box" to "Dark box", "shadow" to "Shadow", "outline" to "Outline", "none" to "Nothing"), { it.backgroundStyle }, { s, v -> s.copy(backgroundStyle = v, textOutline = v == "outline") }),
}

internal val SHEET_H = 306.dp
/** Track titles that mark a described-video mix. Silo has no flag for it, so the name decides. */
private val AUDIO_DESCRIPTION = Regex("""\b(audio[ -]?descri|described video|descriptive|AD)\b""", RegexOption.IGNORE_CASE)

/** The time most people set, in minutes. */
private const val SLEEP_USUAL = 30

/** The parts of the Playback sheet, in the order they are listed. [asks] stands over the choices of each. */
enum class PlaybackPart(val label: String, val asks: String) {
    Speed("Speed", "How fast"), Sound("Voices", "How speech sounds"), Quality("Quality", "How sharp"), Picture("Picture", "How it fits the screen"), Version("Version", "Which file"),
    Next("Autoplay", "When the next one starts"), Chapters("Chapters", "Jump along it"), Sleep("Sleep timer", "When to stop"), Stream("Stream", "How it reaches you"), Report("Report", "Something wrong?")
}

/** What each part of the sheet stands at now, said in a word or two under its name. */
internal fun playbackValue(
    part: PlaybackPart, speed: Float, quality: String, lowered: Boolean, fit: String, version: String?, sleep: Int?, sleepLeft: Long?, episode: Boolean, night: Boolean, delivery: String?,
    voices: Int = 0, countdown: Int = 0,
): String = when (part) {
    PlaybackPart.Speed -> if (abs(speed - 1f) < 0.01f) "Normal" else "${fmtSpeed(speed)}×"
    PlaybackPart.Quality -> when { lowered -> "Auto (lowered)"; quality == "auto" -> "Auto"; else -> quality }
    PlaybackPart.Picture -> fit
    PlaybackPart.Version -> version.orEmpty()
    PlaybackPart.Next -> if (countdown > 0) "On" else "Off"
    PlaybackPart.Sleep -> when {
        sleep == -1 -> if (episode) "End of episode" else "End of film"
        sleepLeft != null -> SleepTimer.label(sleepLeft)
        sleep != null -> "$sleep min"
        else -> "Off"
    }
    PlaybackPart.Sound -> when { voices > 0 -> VoiceShape.names[voices]; night -> "Night mode"; else -> "As mixed" }
    PlaybackPart.Stream -> delivery.orEmpty()
    PlaybackPart.Report, PlaybackPart.Chapters -> ""
}

/**
 * Speed, voices, quality, picture, sleep timer and what the stream is doing, under the film, in the three columns of
 * the subtitles sheet: the parts with what each stands at, the choices of the part in focus, and what they do.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaybackPanel(
    e: Engine, started: StartedPlayback?, modeNote: String?, dvNote: String?, onSpeed: (Float) -> Unit, onNight: () -> Unit, onVoices: (Int) -> Unit = {}, onReport: (() -> Unit)? = null,
    quality: String = "auto", lowered: Boolean = false, onQuality: ((String) -> Unit)? = null,
    sleep: Int? = null, sleepLeft: Long? = null, episode: Boolean = false, onSleep: (Int?) -> Unit = {},
    fit: PictureFit = PictureFit.Fit, onFit: (PictureFit) -> Unit = {}, live: Boolean = false, onLive: () -> Unit = {},
    versions: List<app.aurora.silo.Version> = emptyList(), fileId: String? = null, onVersion: (app.aurora.silo.Version) -> Unit = {},
    countdown: Int? = null, onCountdown: (Int) -> Unit = {},
    /** What the stream carries, in the names on the box. */
    formats: List<String> = emptyList(),
    part: PlaybackPart = PlaybackPart.Speed, onPart: (PlaybackPart) -> Unit = {},
    /** Focus starts on [part]'s choices, for whoever asked for them by name. Else it starts on the parts, on [part]. */
    atChoice: Boolean = false,
    /** Opens the chapters over the film. Null where the film has none, or where the bar itself names them. */
    onChapters: (() -> Unit)? = null,
    /** Something was chosen in this part, as opposed to looked at on the way past. */
    onUsed: (PlaybackPart) -> Unit = {},
) {
    // The choice in use, in whichever part is open: Down from the parts lands there.
    val choice = remember { FocusRequester() }
    val tabs = remember { PlaybackPart.entries.associateWith { FocusRequester() } }
    val scope = rememberCoroutineScope()
    val current = e.speed
    val plan = started?.plan
    val rungs = plan?.qualities.orEmpty()
    val parts = PlaybackPart.entries.filter {
        when (it) {
            PlaybackPart.Quality -> onQuality != null && rungs.isNotEmpty()
            PlaybackPart.Version -> versions.size > 1
            PlaybackPart.Next -> countdown != null
            PlaybackPart.Report -> onReport != null
            PlaybackPart.Chapters -> onChapters != null
            else -> true
        }
    }
    val open = part.takeIf { it in parts } ?: PlaybackPart.Speed
    // Higher by a line, so what a pick answers at the foot of the screen covers none of its words.
    PlayerSheet(SHEET_H + 20.dp, bleed = ROW_BLEED, lift = 20.dp) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val partList = rememberLazyListState((parts.indexOf(open) - 3).coerceAtLeast(0))
            // Right, or OK, goes to the choices of the part in focus. No other way leads out.
            Column(Modifier.weight(1f).focusProperties {
                onExit = { if (requestedFocusDirection == FocusDirection.Right) choice.requestFocus() else cancelFocusChange() }
            }.focusGroup()) {
                SheetHead("Playback")
                LazyColumn(Modifier.weight(1f, fill = false).meltsAtFoot(partList), state = partList, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(parts.size) { i ->
                        val p = parts[i]
                        val value = playbackValue(p, current, quality, lowered, fit.label, versions.firstOrNull { it.fileId == fileId }?.let { app.aurora.tv.ui.screens.versionLabel(it, short = true) },
                            sleep, sleepLeft, episode, e.nightMode, plan?.deliveryLabel?.takeIf { it.isNotBlank() } ?: formats.lastOrNull(), e.voices, countdown ?: 0)
                        SheetRow(p.label, value = value.ifEmpty { null }, opens = true, open = p == open, fr = tabs.getValue(p), spoken = listOf(p.label, value).filter { it.isNotEmpty() }.joinToString(", "),
                            modifier = Modifier.onFocusChanged { if (it.hasFocus) onPart(p) }) { if (p == PlaybackPart.Chapters) onChapters?.invoke() else { onPart(p); scope.launch { choice.focusSoon() } } }
                    }
                }
            }
            // Left goes back to the part these belong to.
            Column(Modifier.weight(if (open == PlaybackPart.Stream) 2f else 1f).focusProperties {
                onExit = { if (requestedFocusDirection == FocusDirection.Left) tabs.getValue(open).requestFocus() else cancelFocusChange() }
            }.onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter) && open != PlaybackPart.Stream && open != PlaybackPart.Report && open != PlaybackPart.Chapters) onUsed(open)
                false
            }.focusGroup()) {
                SheetHead(open.asks)
                when (open) {
                    PlaybackPart.Speed -> {
                        // A speed off the list (2× while OK is held) still leaves focus somewhere: on its nearest neighbour.
                        val at = SpeedBook.speeds.indices.minByOrNull { abs(SpeedBook.speeds[it] - current) } ?: 0
                        Choices(open, SpeedBook.speeds.map { if (it == 1f) "Normal" else "${fmtSpeed(it)}×" }, at.takeIf { abs(SpeedBook.speeds[it] - current) < 0.01f }, at, choice) { onSpeed(SpeedBook.speeds[it]) }
                    }
                    PlaybackPart.Sound -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        VoiceShape.names.forEachIndexed { i, n -> SheetRow(n, chosen = e.voices == i, fr = if (e.voices == i) choice else null, spoken = spokenChoice(n, e.voices == i, i, VoiceShape.names.size)) { onVoices(i) } }
                        Gap(h = 4.dp)
                        SheetRow("Night mode", value = if (e.nightMode) "On" else "Off", spoken = "Night mode, ${if (e.nightMode) "on" else "off"}", onClick = onNight)
                    }
                    PlaybackPart.Quality -> {
                        val now = plan?.effectiveRecipe?.height?.let { "${it}p" }
                        val at = rungs.indexOfFirst { it.label == quality } + 1
                        val auto = when { lowered -> "Auto (lowered)"; quality == "auto" && now != null -> "Auto · $now"; else -> "Auto" }
                        Choices(open, listOf(auto) + rungs.map { it.name }, at.takeIf { quality == "auto" || it > 0 }, at, choice) { onQuality?.invoke(if (it == 0) "auto" else rungs[it - 1].label) }
                    }
                    PlaybackPart.Picture -> PictureFit.entries.indexOf(fit).let { at -> Choices(open, PictureFit.entries.map { it.label }, at, at, choice) { onFit(PictureFit.entries[it]) } }
                    PlaybackPart.Version -> {
                        val at = versions.indexOfFirst { it.fileId == fileId }
                        Choices(open, versions.map { app.aurora.tv.ui.screens.versionLabel(it) }, at.takeIf { it >= 0 }, at.coerceAtLeast(0), choice) { if (it != at) onVersion(versions[it]) }
                    }
                    PlaybackPart.Next -> {
                        val at = AUTOPLAY.indexOfFirst { it.first == countdown }.coerceAtLeast(0)
                        Choices(open, AUTOPLAY.map { it.second }, at, at, choice) { onCountdown(AUTOPLAY[it].first) }
                    }
                    PlaybackPart.Sleep -> {
                        // Off already, nobody comes here to press Off: focus lands on the time most people choose.
                        val set = listOf<Int?>(null, -1) + SleepTimer.minutes
                        val at = set.indexOf(sleep).takeIf { it >= 0 }
                        Choices(open, set.map { m -> when (m) { null -> "Off"; -1 -> if (episode) "End of episode" else "End of film"; else -> "$m min" } }, at, if (sleep == null) set.indexOf(SLEEP_USUAL) else at ?: 0, choice) { onSleep(set[it]) }
                    }
                    PlaybackPart.Chapters -> SheetRow("Show them over the film", fr = choice) { onChapters?.invoke() }
                    PlaybackPart.Stream -> {
                        StreamFacts(e, started, modeNote, dvNote, formats)
                        Gap(h = 8.dp)
                        SheetRow("Keep live stream figures in the corner while you watch", value = if (live) "On" else "Off", fr = choice, spoken = "Live stream figures, ${if (live) "on" else "off"}", onClick = onLive)
                    }
                    PlaybackPart.Report -> SheetRow("Report a problem with this title", icon = Icons.flag, fr = choice) { onReport?.invoke() }
                }
            }
            // What the choice does and how long it holds, beside it, as the page of a setting tells it.
            if (open != PlaybackPart.Stream) Column(Modifier.weight(1f).padding(horizontal = ROW_BLEED)) {
                T("What it does", Type.title, maxLines = 1); Gap(h = 12.dp)
                T(when (open) {
                    PlaybackPart.Speed -> if (e.speedLocked) SPEED_LOCKED else (if (episode) "Kept for every episode of this series. " else "") + "While watching, hold OK for 2× until you let go."
                    PlaybackPart.Sound -> if (e.speedLocked) nightModeHelp(true) else "Raises speech over music and effects. Night mode softens loud moments. Both last until you leave this title."
                    PlaybackPart.Quality -> if (lowered) "Lowered after buffering. Auto restores the full quality." else "Auto picks the best your Fire TV and connection carry. A pick lasts for this film or episode."
                    PlaybackPart.Picture -> fit.note
                    PlaybackPart.Version -> "Another cut or file of this title. Playback carries on from the same minute."
                    PlaybackPart.Next -> if (countdown == 0) "The next episode waits for you to press Play." else "The next episode starts by itself when the credits roll. Watch credits stops it."
                    PlaybackPart.Sleep -> when {
                        sleep == -1 -> "Playback stops when this ${if (episode) "episode" else "film"} ends. Nothing plays after it."
                        sleepLeft != null -> "Playback stops in ${SleepTimer.label(sleepLeft)}. The picture dims for the last 45 seconds, and any button keeps it going."
                        else -> "Stops playback after a set time and keeps your place."
                    }
                    else -> "Sends your server owner what’s wrong, the moment and how this Fire TV plays it."
                }, Type.body, color = if (e.speedLocked && (open == PlaybackPart.Speed || open == PlaybackPart.Sound)) G.fair else G.inkDim, maxLines = 7)
            }
        }
    }
    LaunchedEffect(Unit) { if (atChoice) choice.focusSoon() else tabs.getValue(open).focusSoon() }
}

/** Whether the next one starts by itself, and after how long. */
private val AUTOPLAY = listOf(0 to "Off", 5 to "After 5 seconds", 10 to "After 10 seconds", 20 to "After 20 seconds")

/** The choices of one part as a list: a tick on the one in use, and the focus on [stand] when the list is entered. */
@Composable
private fun Choices(of: PlaybackPart, names: List<String>, used: Int?, stand: Int, choice: FocusRequester, onPick: (Int) -> Unit) = androidx.compose.runtime.key(of) {
    val state = rememberLazyListState((stand - 3).coerceAtLeast(0))
    LazyColumn(Modifier.meltsAtFoot(state), state = state, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(names.size) { i -> SheetRow(names[i], chosen = i == used, fr = if (i == stand) choice else null, spoken = spokenChoice(names[i], i == used, i, names.size)) { onPick(i) } }
    }
}

/** What the stream is made of and how it reaches this Fire TV, in two columns. */
@Composable
private fun StreamFacts(e: Engine, started: StartedPlayback?, modeNote: String?, dvNote: String?, formats: List<String>) {
    val plan = started?.plan
    val st = e.stats
    val facts = listOfNotNull(
        // How it plays stands beside the part's name already.
        formats.filter { it != "Direct play" }.takeIf { it.isNotEmpty() }?.let { "Carries" to it.joinToString(" · ") },
        plan?.let { "Delivery" to it.deliveryLabel },
        started?.takeIf { it.swapped }?.let { "Version" to app.aurora.silo.lounge.PickedFile.note(app.aurora.tv.ui.screens.versionLabel(it.version, length = false), app.aurora.tv.ui.screens.versionLabel(it.playing, length = false), it.pickRefused) },
        plan?.decisionReason?.takeIf { it.isNotBlank() }?.let { "Why" to reasonText(it) },
        plan?.source?.let { src -> "Source" to listOfNotNull(src.videoCodec, src.dynamicRange, src.height?.let { "${it}p" }, src.audioCodec, src.bitrateKbps?.let { "${it / 1000} Mbps" }).joinToString(" · ") },
        st.video?.let { "Video" to it + (st.videoDecoder?.let { d -> "  ($d)" } ?: "") },
        st.audio?.let { "Audio" to it + (app.aurora.silo.lounge.OwnSound.label(st.audioDecoder)?.let { d -> "  ($d)" } ?: "") },
        started?.let { stereoNote(it, st.audioChannels) }?.let { "Sound" to it },
        dvNote?.let { "HDR" to it },
        modeNote?.let { "Display" to it },
        "Dropped" to st.droppedFrames.toString(),
    )
    Row(Modifier.padding(horizontal = ROW_BLEED), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        facts.chunked((facts.size + 1) / 2).forEach { side ->
            Column(Modifier.weight(1f)) {
                side.forEach { (k, v) ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        T(k, Type.meta, Modifier.width(96.dp), color = G.inkDim, maxLines = 1)
                        T(v, Type.meta, color = G.ink, maxLines = 2)
                    }
                }
            }
        }
    }
}

/**
 * Down from the player's buttons: who is in the title, and the other things this profile is part-way
 * through. Changing over keeps the place in this one.
 */
@Composable
internal fun MoreSheet(cast: List<CastMember>, carryOn: List<Item>, onPerson: (CastMember) -> Unit, onItem: (Item) -> Unit) {
    val first = remember { FocusRequester() }
    PlayerSheet {
        if (carryOn.isNotEmpty()) {
            T("Continue Watching", Type.title); Gap(h = 4.dp)
            CardRow(Modifier.runsOut(), contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                itemsIndexed(carryOn, key = { _, it -> it.id }) { i, it ->
                    Box(if (i == 0) Modifier.focusRequester(first) else Modifier) { TitleCard(it, onClick = { onItem(it) }) }
                }
            }
        }
        if (cast.isNotEmpty()) {
            Gap(h = 8.dp); T("Cast", Type.title); Gap(h = 4.dp)
            CardRow(Modifier.runsOut(), contentPadding = PaddingValues(start = G.contentX, end = G.safeX, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                itemsIndexed(cast, key = { i, p -> "${p.personId ?: p.name}-$i" }) { i, p -> Face(p, if (i == 0 && carryOn.isEmpty()) first else null) { onPerson(p) } }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** A row inside a sheet's margins which runs on past both of them, to the edges of the screen. */
private fun Modifier.runsOut(): Modifier = layout { m, c ->
    val left = G.contentX.roundToPx(); val w = c.maxWidth + left + G.safeX.roundToPx()
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-left, 0) }
}

/** One of the cast: the face on the heading's own edge, and the whole name under it, on two lines where it needs them. */
@Composable
private fun Face(p: CastMember, fr: FocusRequester?, onClick: () -> Unit) {
    Column(Modifier.width(112.dp)) {
        Focusable(onClick, Modifier.size(72.dp), CircleShape, scale = 1f, focusRequester = fr, label = listOf(p.name, p.character).filter { it.isNotBlank() }.joinToString(", ")) {
            Box(Modifier.fillMaxSize().background(G.fill(0.14f)), contentAlignment = Alignment.Center) {
                if (p.photoUrl != null) Art(p.photoUrl, Modifier.fillMaxSize(), placeholder = Color.Transparent)
                else T(p.name.split(' ').mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), Type.title, color = G.ink)
            }
        }
        Gap(h = 8.dp)
        T(p.name, Type.label, color = G.ink, maxLines = 2)
        if (p.character.isNotBlank()) T(p.character, Type.caption, color = G.inkDim, maxLines = 1)
    }
}
