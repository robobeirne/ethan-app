package app.aurora.tv.ui.player

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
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
import app.aurora.tv.ui.screens.BACKGROUNDS
import app.aurora.tv.ui.screens.COLOURS
import app.aurora.tv.ui.screens.PersonChip
import app.aurora.tv.ui.screens.SIZES
import app.aurora.tv.ui.screens.SubtitleSample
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

/** The share of the screen a sheet covers. Subtitles are drawn clear of it. */
internal const val SHEET_SHARE = 0.60f

@Composable
internal fun PlayerSheet(height: Dp? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // The film's foot darkens into the sheet, so its edge is a fold in the light and not a line.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((height ?: 260.dp) + 80.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.32f to G.ground.copy(alpha = 0.85f), 1f to G.ground.copy(alpha = 0.98f))))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (height != null) Modifier.height(height) else Modifier)
            .padding(start = G.safeX, end = G.safeX, bottom = G.safeBottom), content = content)
    }
}

/** A row that steps through its values: OK moves to the next one, and the film shows the change at once. */
@Composable
internal fun StepRow(label: String, value: String, fr: FocusRequester? = null, arrow: Boolean = false, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, label = "$label, $value") { f ->
        Row(Modifier.fillMaxWidth().height(38.dp).background(if (f) G.focus else Color(0x1AFFFFFF)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            T(label, Type.label, Modifier.weight(1f), color = if (f) G.onFocus else G.ink, maxLines = 1)
            T(value, Type.meta, color = if (f) G.onFocusDim else G.inkDim, maxLines = 1)
            Gap(w = 8.dp)
            Icon(if (arrow) Icons.chevronRight else Icons.restart, 14.dp, if (f) G.onFocusDim else G.muted)
        }
    }
}

/** Subtitles, sound, and how subtitles look, side by side under the film. */
@Composable
internal fun AudioSubtitlePanel(
    started: StartedPlayback?, current: SubtitleTrack?, demoSubs: Boolean = false, online: Boolean = false, audioPick: Int? = null, onFind: () -> Unit = {},
    demoAudio: List<app.aurora.silo.AudioTrack> = emptyList(),
    onTiming: (() -> Unit)? = null,
    style: SubtitleStyle = SubtitleStyle(), onStyle: (SubtitleStyle) -> Unit = {},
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
    // Lists scroll: a Blu-ray with 30 subtitle tracks keeps Off and the heading on screen.
    val subIndex = subs.indexOfFirst { it.trackId == current?.trackId }
    val audioList = rememberLazyListState((activeAudio - 3).coerceAtLeast(0))
    val subList = rememberLazyListState((subIndex - 2).coerceAtLeast(0))
    PlayerSheet(SHEET_H) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.width(276.dp)) {
                T("Subtitles", Type.title); Gap(h = 8.dp)
                OptionRow("Off", current == null, if (subIndex < 0) fr else null) { onSubtitle(null) }
                LazyColumn(state = subList, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp)) {
                    items(subs.size) { i ->
                        val s = subs[i]
                        TrackRow(subtitleName(s), TrackNames.subtitleDetail(s, subs.size > 1), current?.trackId == s.trackId, if (i == subIndex) fr else null) { onSubtitle(s) }
                    }
                    if (online || demoSubs) item { OptionRow("Find subtitles online", false, null, onClick = onFind) }
                    // Why there is nothing more to find: the server, not the TV, fetches subtitles (0.47).
                    else item { Gap(h = 8.dp); T(MORE_SUBS_OFF, Type.caption, color = G.inkDim, maxLines = 4) }
                }
            }
            Column(Modifier.width(276.dp)) {
                T("Sound", Type.title); Gap(h = 8.dp)
                if (audio.isEmpty()) T("Original", Type.meta)
                LazyColumn(state = audioList, verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(audio.size) { i ->
                        val a = audio[i]
                        val described = listOfNotNull(a.title).any { t -> AUDIO_DESCRIPTION.containsMatchIn(t) }
                        val original = started?.watch?.originalLanguage?.let { o -> a.language?.let { l -> sameLang(o, l) } } == true
                        val label = listOfNotNull(langName(a.language).takeIf { described } ?: TrackNames.plainTitle(a.title) ?: langName(a.language), "Original".takeIf { original && !described }, "Audio description".takeIf { described }).joinToString(" · ")
                        TrackRow(label.ifBlank { "Track ${i + 1}" }, TrackNames.audioDetail(a, audio.size > 1), i == activeAudio, null) { if (i != activeAudio) onAudio(i) }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T("How they look", Type.title)
                // The style itself, at the size the film shows it.
                Box(Modifier.fillMaxWidth().height(58.dp).background(Color(0xFF33404A), RoundedCornerShape(G.rCard)), contentAlignment = Alignment.Center) {
                    SubtitleSample(style, "Like this")
                }
                StepRow("Size", SIZES.label(style.fontSize)) { onStyle(style.copy(fontSize = SIZES.after(style.fontSize))) }
                StepRow("Colour", COLOURS.label(style.fontColor)) { onStyle(style.copy(fontColor = COLOURS.after(style.fontColor))) }
                StepRow("Behind", BEHIND.label(style.backgroundStyle)) { BEHIND.after(style.backgroundStyle).let { b -> onStyle(style.copy(backgroundStyle = b, textOutline = b == "outline")) } }
                if (onTiming != null) StepRow("Early or late?", "Adjust", arrow = true, onClick = onTiming)
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

internal val SHEET_H = 306.dp
private val BEHIND = listOf("box" to "Dark box", "shadow" to "Shadow", "outline" to "Outline", "none" to "Nothing")
private fun List<Pair<String, String>>.after(v: String): String = this[(indexOfFirst { it.first.equals(v, true) } + 1).mod(size)].first

/** Track titles that mark a described-video mix. Silo has no flag for it, so the name decides. */
private val AUDIO_DESCRIPTION = Regex("""\b(audio[ -]?descri|described video|descriptive|AD)\b""", RegexOption.IGNORE_CASE)

/** The parts of the Playback sheet, in the order they are listed. */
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
    part: PlaybackPart = PlaybackPart.Speed, onPart: (PlaybackPart) -> Unit = {},
) {
    // The choice in use, in whichever part is open: focus starts there, and Down from the parts lands there.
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
    PlayerSheet {
        LazyRow(Modifier.focusProperties { down = choice }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(parts.size) { i ->
                val p = parts[i]
                val value = playbackValue(p, current, quality, lowered, fit.label, versions.firstOrNull { it.fileId == fileId }?.let { app.aurora.tv.ui.screens.versionLabel(it, short = true) },
                    sleep, sleepLeft, episode, e.nightMode, plan?.deliveryLabel, e.voices, countdown ?: 0)
                PartTab(p.label, value, p == open, tabs.getValue(p), onFocus = { onPart(p) }) { onPart(p); scope.launch { choice.focusSoon() } }
            }
        }
        Gap(h = 12.dp)
        // Up goes back to the open part's name. No other way leads out.
        Column(Modifier.fillMaxWidth().height(if (open == PlaybackPart.Stream) 190.dp else 104.dp).focusProperties {
            onExit = { if (requestedFocusDirection == FocusDirection.Up) tabs.getValue(open).requestFocus() else cancelFocusChange() }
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
                        PillButton(if (e.nightMode) "Night mode on" else "Night mode", Icons.moon, active = e.nightMode, onClick = onNight)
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
                    LazyRow(state = rememberLazyListState(at), horizontalArrangement = gap) {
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
                        PillButton("Off", active = sleep == null, onClick = { onSleep(null) }, focusRequester = if (sleep == null || (sleep != -1 && sleep !in SleepTimer.minutes)) choice else null)
                        SleepTimer.minutes.forEach { m -> PillButton("$m min", active = sleep == m, onClick = { onSleep(m) }, focusRequester = if (sleep == m) choice else null) }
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
                                        T(k, Type.meta, Modifier.width(110.dp), color = G.inkDim)
                                        T(v, Type.meta, color = G.ink, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                    Gap(h = 8.dp)
                    OptionRow("Keep live stream figures in the corner while you watch", live, choice, toggle = true, onClick = onLive)
                }
                PlaybackPart.Report -> {
                    PillButton("Report a problem with this title", Icons.flag, onClick = { onReport?.invoke() }, focusRequester = choice)
                    note("Sends your server owner what's wrong, the moment and how this Fire TV plays it.")
                }
            }
        }
    }
    LaunchedEffect(Unit) { choice.focusSoon() }
}

/** A part of the Playback sheet: its name over what it stands at. */
@Composable
private fun PartTab(label: String, value: String, open: Boolean, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier, RoundedCornerShape(G.rCard), scale = 1f, ring = false, focusRequester = fr, onFocus = { if (it) onFocus() }) { f ->
        Column(Modifier.background(when { f -> G.focus; open -> Color(0x33FFFFFF); else -> Color.Transparent }).padding(horizontal = 16.dp).height(48.dp), verticalArrangement = Arrangement.Center) {
            T(label, Type.label, color = if (f) Color.Black else if (open) G.ink else G.inkDim, maxLines = 1)
            if (value.isNotEmpty()) T(value, Type.caption, color = if (f) Color(0xB3000000) else G.muted, maxLines = 1)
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
            LazyRow(contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 2.dp)) {
                itemsIndexed(carryOn, key = { _, it -> it.id }) { i, it ->
                    Box(if (i == 0) Modifier.focusRequester(first) else Modifier) { TitleCard(it, onClick = { onItem(it) }) }
                }
            }
        }
        if (cast.isNotEmpty()) {
            Gap(h = 8.dp); T("Cast", Type.title); Gap(h = 4.dp)
            LazyRow(contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(cast, key = { i, p -> "${p.personId ?: p.name}-$i" }) { i, p ->
                    Box(if (i == 0 && carryOn.isEmpty()) Modifier.focusRequester(first) else Modifier) { PersonChip(p) { onPerson(p) } }
                }
            }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}
