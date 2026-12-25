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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import app.aurora.tv.ui.components.PillButton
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

@Composable
internal fun PlayerSheet(height: Dp? = null, bleed: Dp = 0.dp, lift: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // The film's foot darkens into the sheet, so its edge is a fold in the light and not a line.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((height ?: 260.dp) + 56.dp).background(Brush.verticalGradient(0f to G.ground.copy(alpha = 0f), 0.05f to G.ground.copy(alpha = 0.10f), 0.12f to G.ground.copy(alpha = 0.44f), 0.20f to G.ground.copy(alpha = 0.78f), 0.32f to G.ground.copy(alpha = 0.92f), 1f to G.ground.copy(alpha = 0.98f))))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (height != null) Modifier.height(height) else Modifier)
            .padding(start = G.safeX - bleed, end = G.safeX - bleed, bottom = G.safeBottom + lift), content = content)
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
    fr: FocusRequester? = null, spoken: String? = null, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Focusable(onClick, modifier.fillMaxWidth(), RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, label = spoken) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color.Transparent).heightIn(min = 40.dp).padding(horizontal = ROW_BLEED, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(label, Type.label, color = if (f) G.onFocus else G.ink, maxLines = if (detail.isEmpty()) 2 else 1)
                if (detail.isNotEmpty()) T(detail, Type.caption, color = if (f) G.onFocusDim else G.inkDim, maxLines = 1)
            }
            val ink = if (f) G.onFocus else G.ink
            if (value != null) { Gap(w = 16.dp); T(value, Type.label, color = if (f) G.onFocusDim else G.inkDim, maxLines = 1) }
            if (chosen) { Gap(w = 12.dp); Icon(Icons.check, 18.dp, ink) }
            if (icon != null) { Gap(w = 12.dp); Icon(icon, 16.dp, if (f) G.onFocusDim else G.inkDim) }
            if (opens) { Gap(w = 8.dp); Icon(Icons.chevronRight, 14.dp, if (f) G.onFocusDim else G.muted) }
        }
    }
}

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
                if (online || demoSubs) { Gap(h = 2.dp); SheetRow("Find subtitles online", icon = Icons.search, onClick = onFind) }
                // Why there is nothing more to find: the server, not the TV, fetches subtitles (0.47).
                else T(MORE_SUBS_OFF, Type.caption, Modifier.padding(top = 8.dp, start = ROW_BLEED, end = ROW_BLEED), color = G.inkDim, maxLines = 3)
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
                SheetHead(open?.label ?: "How they look")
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

/** The parts of the Playback sheet, in the order they are listed. */
/** The time most people set, in minutes. */
private const val SLEEP_USUAL = 30

enum class PlaybackPart(val label: String) {
    Speed("Speed"), Sound("Voices"), Quality("Quality"), Picture("Picture"), Version("Version"), Next("Autoplay"), Sleep("Sleep timer"), Stream("Stream"), Report("Report")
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
    PlaybackPart.Report -> ""
}

/**
 * Speed, voices, quality, picture, sleep timer and what the stream is doing, under the film. The parts run
 * along the top with what each stands at, so the whole sheet reads at a glance. The part in focus shows its
 * choices below it.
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
            else -> true
        }
    }
    val open = part.takeIf { it in parts } ?: PlaybackPart.Speed
    val gap = Arrangement.spacedBy(8.dp)
    // Higher by a line, so what a pick answers at the foot of the screen covers none of its words.
    PlayerSheet(lift = 20.dp) {
        CardRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(parts.size) { i ->
                val p = parts[i]
                val value = playbackValue(p, current, quality, lowered, fit.label, versions.firstOrNull { it.fileId == fileId }?.let { app.aurora.tv.ui.screens.versionLabel(it, short = true) },
                    sleep, sleepLeft, episode, e.nightMode, plan?.deliveryLabel?.takeIf { it.isNotBlank() } ?: formats.lastOrNull(), e.voices, countdown ?: 0)
                PartTab(p.label, value, p == open, tabs.getValue(p), choice, onFocus = { onPart(p) }) { onPart(p); scope.launch { choice.focusSoon() } }
            }
        }
        Gap(h = 12.dp)
        // Up goes back to the open part's name. No other way leads out.
        Column(Modifier.fillMaxWidth().height(if (open == PlaybackPart.Stream) 190.dp else 104.dp).focusProperties {
            onExit = { if (requestedFocusDirection == FocusDirection.Up) tabs.getValue(open).requestFocus() else cancelFocusChange() }
        }.onPreviewKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter) && open != PlaybackPart.Stream && open != PlaybackPart.Report) onUsed(open)
            false
        }.focusGroup()) {
            @Composable fun note(text: String, color: Color = G.inkDim) = T(text, Type.meta, color = color, modifier = Modifier.padding(top = 8.dp), maxLines = 2)
            when (open) {
                PlaybackPart.Speed -> {
                    FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                        // A speed off the list (2× while OK is held) still leaves focus somewhere: on its nearest neighbour.
                        val nearest = SpeedBook.speeds.minByOrNull { abs(it - current) }
                        SpeedBook.speeds.forEach { s ->
                            PillButton(if (s == 1f) "Normal" else "${fmtSpeed(s)}×", active = abs(s - current) < 0.01f, onClick = { onSpeed(s) },
                                focusRequester = if (s == nearest) choice else null)
                        }
                    }
                    note(when {
                        e.speedLocked -> SPEED_LOCKED
                        episode -> "Kept for every episode of this series. While watching, hold OK for 2× until you let go."
                        else -> "While watching, hold OK for 2× until you let go."
                    }, if (e.speedLocked) G.fair else G.inkDim)
                }
                PlaybackPart.Sound -> {
                    Row(horizontalArrangement = gap) {
                        VoiceShape.names.forEachIndexed { i, n -> PillButton(n, active = e.voices == i, onClick = { onVoices(i) }, focusRequester = if (e.voices == i) choice else null) }
                        PillButton(if (e.nightMode) "Night mode on" else "Night mode", Icons.moon.takeIf { !e.nightMode }, active = e.nightMode, onClick = onNight)
                    }
                    note(if (e.speedLocked) nightModeHelp(true) else "Raises speech over music and effects. Night mode softens loud moments. Both last until you leave this title.")
                }
                PlaybackPart.Quality -> {
                    val now = plan?.effectiveRecipe?.height?.let { "${it}p" }
                    FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                        PillButton(when { lowered -> "Auto (lowered)"; quality == "auto" && now != null -> "Auto · $now"; else -> "Auto" },
                            active = quality == "auto", onClick = { onQuality?.invoke("auto") }, focusRequester = if (quality == "auto" || rungs.none { it.label == quality }) choice else null)
                        rungs.forEach { q -> PillButton(q.name, active = quality == q.label, onClick = { onQuality?.invoke(q.label) }, focusRequester = if (quality == q.label) choice else null) }
                    }
                    note(if (lowered) "Lowered after buffering. Auto restores the full quality." else "Auto picks the best your Fire TV and connection carry. A pick lasts for this film or episode.")
                }
                PlaybackPart.Picture -> {
                    Row(horizontalArrangement = gap) {
                        PictureFit.entries.forEach { f -> PillButton(f.label, active = f == fit, onClick = { onFit(f) }, focusRequester = if (f == fit) choice else null) }
                    }
                    note(fit.note)
                }
                PlaybackPart.Version -> {
                    val at = versions.indexOfFirst { it.fileId == fileId }.coerceAtLeast(0)
                    CardRow(state = rememberLazyListState(at), horizontalArrangement = gap) {
                        items(versions.size) { i -> val v = versions[i]
                            PillButton(app.aurora.tv.ui.screens.versionLabel(v), active = v.fileId == fileId, onClick = { if (v.fileId != fileId) onVersion(v) }, focusRequester = if (i == at) choice else null)
                        }
                    }
                    note("Another cut or file of this title. Playback carries on from the same minute.")
                }
                PlaybackPart.Next -> {
                    Row(horizontalArrangement = gap) {
                        listOf(0 to "Off", 5 to "After 5 seconds", 10 to "After 10 seconds", 20 to "After 20 seconds").forEach { (s, n) ->
                            PillButton(n, active = countdown == s, onClick = { onCountdown(s) }, focusRequester = if (countdown == s || (s == 0 && countdown !in listOf(5, 10, 20))) choice else null)
                        }
                    }
                    note(if (countdown == 0) "The next episode waits for you to press Play." else "The next episode starts by itself when the credits roll. Watch credits stops it.")
                }
                PlaybackPart.Sleep -> {
                    FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                        // Off already, nobody comes here to press Off: focus lands on the time most people choose.
                        val at = sleep?.takeIf { it == -1 || it in SleepTimer.minutes } ?: if (sleep == null) SLEEP_USUAL else 0
                        PillButton("Off", active = sleep == null, onClick = { onSleep(null) }, focusRequester = if (at == 0) choice else null)
                        SleepTimer.minutes.forEach { m -> PillButton("$m min", active = sleep == m, onClick = { onSleep(m) }, focusRequester = if (at == m) choice else null) }
                        PillButton(if (episode) "End of episode" else "End of film", active = sleep == -1, onClick = { onSleep(-1) }, focusRequester = if (sleep == -1) choice else null)
                    }
                    note(when {
                        sleep == -1 -> "Playback stops when this ${if (episode) "episode" else "film"} ends. Nothing plays after it."
                        sleepLeft != null -> "Playback stops in ${SleepTimer.label(sleepLeft)}. The picture dims for the last 45 seconds, and any button keeps it going."
                        else -> "Stops playback after a set time and keeps your place."
                    })
                }
                PlaybackPart.Stream -> {
                    val st = e.stats
                    val facts = listOfNotNull(
                        // How it plays stands on the tab already.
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
                        "Dropped frames" to st.droppedFrames.toString(),
                    )
                    // Two columns, so the picture above keeps its room.
                    Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        facts.chunked((facts.size + 1) / 2).forEach { side ->
                            Column(Modifier.weight(1f)) {
                                side.forEach { (k, v) ->
                                    Row(Modifier.padding(vertical = 2.dp)) {
                                        T(k, Type.meta, Modifier.width(136.dp), color = G.inkDim, maxLines = 1)
                                        T(v, Type.meta, color = G.ink, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                    Gap(h = 8.dp)
                    Box(Modifier.runsOut(ROW_BLEED)) { OptionRow("Keep live stream figures in the corner while you watch", live, choice, toggle = true, onClick = onLive) }
                }
                PlaybackPart.Report -> {
                    PillButton("Report a problem with this title", Icons.flag, onClick = { onReport?.invoke() }, focusRequester = choice)
                    note("Sends your server owner what’s wrong, the moment and how this Fire TV plays it.")
                }
            }
        }
    }
    LaunchedEffect(Unit) { if (atChoice) choice.focusSoon() else tabs.getValue(open).focusSoon() }
}

/** A part of the Playback sheet: its name over what it stands at. */
@Composable
private fun PartTab(label: String, value: String, open: Boolean, fr: FocusRequester, choice: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    // Down is the tab's own rule: on the row it would sit outside the row's focus group and never be asked.
    Focusable(onClick, Modifier.focusProperties { down = choice }, CircleShape, scale = 1f, ring = false, focusRequester = fr, onFocus = { if (it) onFocus() }) { f ->
        Column(Modifier.background(when { f -> G.focus; open -> G.fill(0.2f); else -> Color.Transparent }).padding(horizontal = 16.dp).height(48.dp), verticalArrangement = Arrangement.Center) {
            T(label, Type.label, color = if (f) G.onFocus else if (open) G.ink else G.inkDim, maxLines = 1)
            if (value.isNotEmpty()) T(value, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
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
            CardRow(Modifier.runsOut(), contentPadding = PaddingValues(vertical = 8.dp, horizontal = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                itemsIndexed(carryOn, key = { _, it -> it.id }) { i, it ->
                    Box(if (i == 0) Modifier.focusRequester(first) else Modifier) { TitleCard(it, onClick = { onItem(it) }) }
                }
            }
        }
        if (cast.isNotEmpty()) {
            Gap(h = 8.dp); T("Cast", Type.title); Gap(h = 4.dp)
            CardRow(Modifier.runsOut(), contentPadding = PaddingValues(vertical = 8.dp, horizontal = G.safeX), horizontalArrangement = Arrangement.spacedBy(G.cardGap)) {
                itemsIndexed(cast, key = { i, p -> "${p.personId ?: p.name}-$i" }) { i, p -> Face(p, if (i == 0 && carryOn.isEmpty()) first else null) { onPerson(p) } }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/** A row inside a sheet's margins which runs on past both of them: to the edges of the screen, or by [by]. */
private fun Modifier.runsOut(by: Dp = G.safeX): Modifier = layout { m, c ->
    val out = by.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + out * 2, maxWidth = c.maxWidth + out * 2))
    layout(c.maxWidth, p.height) { p.place(-out, 0) }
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
